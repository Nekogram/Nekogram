package org.telegram.ui.Stars;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

/**
 * The profile's gifts as drops on three tilted rings round the avatar, and their physics: the drops keep formation (one
 * speed for all, each its equal share of the circle, one knocked out of place catches up), a finger spins the rings or
 * takes a drop, which grows on a jelly spring, follows the finger on a tether and, thrown, flies back to its ring knocking
 * the others on its way and going round the avatar. The liquid lags the drop's motion (its pull) and a knock dents it.
 * Units are dp, the screen's y down; times in seconds.
 */
public final class ProfileGiftOrbit {

    /** A gift's ring: tilted towards the viewer, an ellipse on the screen, its near half below the middle. */
    public static final class Ring {
        /** The major semi-axis, the ring's plane against the view ray (0 edge-on, 90 face-on), its turn in the screen's plane. */
        final double radius, tilt, roll;
        /** A drop's radius at rest on it. */
        final double size;

        Ring(double radius, double tiltDegrees, double rollDegrees, double size) {
            this.radius = radius;
            this.tilt = Math.toRadians(tiltDegrees);
            this.roll = Math.toRadians(rollDegrees);
            this.size = size;
        }
    }

    /** How much a held drop grows: the gift's picture is a small bitmap and blurs past about this. */
    static final double HELD_SCALE = 2;

    /** Inner, middle, outer: they never cross, and their far halves go behind the avatar. */
    static final Ring[] RINGS = {
        new Ring(96, 30, 14, 30),
        new Ring(138, 26, -10, 26),
        new Ring(176, 22, 6, 22)
    };

    /** The first gift on the middle ring, the second inner, the third outer, then around: three apart share a ring. */
    static int ringIndex(int gift) {
        return gift % 3 == 0 ? 1 : gift % 3 == 1 ? 0 : 2;
    }

    public static final int EVENT_NONE = 0, EVENT_GRABBED = 1, EVENT_SPIN_STARTED = 2, EVENT_RELEASED = 3, EVENT_TAPPED = 4;

    public static final class Satellite {
        public final long id;
        int index;
        final Ring ring;
        public final int ringIndex;
        double angle;
        /** Along the ring, rad/s. */
        double speed;
        /** Away from the ring, and its velocity. */
        double ox, oy, oz, ovx, ovy, ovz;
        /** 0 at rest, 1 {@link #HELD_SCALE} times as large: a spring, a little past both. */
        public double grow;
        double growVelocity;
        /** A tap's pop start, NaN when none. */
        double pop = Double.NaN;
        /** The liquid lagging the motion. */
        public double pullX, pullY;
        double pullVX, pullVY;
        double vx, vy, lastX, lastY;
        boolean hasLast;
        /** A knock's dent, its direction and depth. */
        public double squashX, squashY;
        /** Where it is: x, y on the screen, z towards the viewer (below 0 behind the avatar). */
        public double x, y, z;
        /** Its radius this frame, the tap's pop included. */
        public double radius;
        double restRadius;
        public boolean held;
        /** The beat's wobble, a spring after the throb. */
        double jelly, jellyVelocity;
        /** Inner light with the beat, 0…1. */
        public double glow;
        /** 1 as usual, more with the bass and the beat. */
        public double liquid = 1;
        /** Thrown and not yet back on its ring: only it knocks others. */
        boolean launched;
        /** 0 gone, 1 here: a new drop springs in past 1, a removed one shrinks out. */
        public double presence;
        double presenceVelocity;
        boolean leaving;

        Satellite(long id, int index, double angle, double speed) {
            this.id = id;
            this.index = index;
            this.ringIndex = ProfileGiftOrbit.ringIndex(index);
            this.ring = RINGS[ringIndex];
            this.angle = angle;
            this.speed = speed;
        }

        /** Depth for drawing order: the held drop in front of everything. */
        public double order() {
            return z + (held ? 500 : 0);
        }
    }

    private static final double MAX_SPEED = 8;
    /** The ring a spin is measured on: every ring turns by the same angle. */
    private static final double REFERENCE = 138;
    /** A touch within this many drop radii takes the drop. */
    private static final double REACH = 1.1;
    /** A release this soon and this still is a tap. */
    private static final double TAP_DURATION = 0.5;
    private static final double PRESENCE_STIFFNESS = 160, PRESENCE_DAMPING = 9.5;

    public double centerX, centerY, avatarRadius = 60;
    /** The rings' and drops' size against the design's. */
    public double scale = 1;
    /** Where a held drop may go: the header. */
    public double minX, minY, maxX = 400, maxY = 400;
    /** rad/s: a turn in about 18 s; 0 when animations are off. */
    private double cruise = 0.35;
    private double direction = 1;
    private double crowd = 1;
    /** The music's extra turn, rad/s, and its beat eased. */
    private double groove, throb;
    /** The beat, eased over 80 ms. */
    public double throb() {
        return throb;
    }

    public final ArrayList<Satellite> satellites = new ArrayList<>();

    private static final int TOUCH_NONE = 0, TOUCH_SPIN = 1, TOUCH_HOLD = 2;
    private int touch = TOUCH_NONE;
    private Satellite holding;
    private double holdSince;
    private double translationX, translationY, lastTranslationX;

    private final double[] point = new double[3];
    private final HashMap<Satellite, Double> lag = new HashMap<>();
    private final HashMap<Satellite, double[]> dents = new HashMap<>();
    private final ArrayList<Satellite> order = new ArrayList<>();

    public void setCruise(double cruise) {
        if (this.cruise == cruise) {
            return;
        }
        this.cruise = cruise;
        for (Satellite s : satellites) {
            s.speed = cruise * direction;
        }
    }

    /** Smaller drops the more there are: 1 up to three, then 0.92 at four, on by 0.06 a gift down to 0.5. */
    static double crowdScale(int count) {
        return count <= 3 ? 1 : Math.max(0.5, 0.92 - 0.06 * (count - 4));
    }

    /** The ring's point at `angle`: nearest the viewer at π/2, where the ring is below the middle. */
    private void ringPoint(Ring ring, double angle, double[] out) {
        final double r = ring.radius * scale;
        final double x = Math.cos(angle) * r;
        final double y = Math.sin(angle) * r * Math.sin(ring.tilt);
        final double z = Math.sin(angle) * r * Math.cos(ring.tilt);
        out[0] = centerX + x * Math.cos(ring.roll) - y * Math.sin(ring.roll);
        out[1] = centerY + x * Math.sin(ring.roll) + y * Math.cos(ring.roll);
        out[2] = z;
    }

    /** The angle on the near half nearest to (x, y). */
    private double nearestFront(Ring ring, double x, double y) {
        double best = Math.PI / 2, bestDistance = Double.MAX_VALUE;
        for (int step = 0; step <= 72; ++step) {
            final double a = Math.PI * (0.08 + 0.84 * step / 72.0);
            ringPoint(ring, a, point);
            final double distance = Math.hypot(point[0] - x, point[1] - y);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = a;
            }
        }
        return best;
    }

    /** The tangent at `angle`, screen dp per radian, into out[0..1]. */
    private void tangent(Ring ring, double angle, double[] out) {
        ringPoint(ring, angle + 0.001, point);
        final double ax = point[0], ay = point[1];
        ringPoint(ring, angle - 0.001, point);
        out[0] = (ax - point[0]) / 0.002;
        out[1] = (ay - point[1]) / 0.002;
    }

    /** The bounds of all the rings with their drops at rest, as (halfWidth, halfHeight) round the centre. */
    public void ringsExtent(float[] out) {
        double w = 0, h = 0;
        for (Ring ring : RINGS) {
            final double margin = ring.size * scale * 1.4;
            for (int step = 0; step < 36; ++step) {
                ringPoint(ring, Math.PI * 2 * step / 36, point);
                w = Math.max(w, Math.abs(point[0] - centerX) + margin);
                h = Math.max(h, Math.abs(point[1] - centerY) + margin);
            }
        }
        out[0] = (float) w;
        out[1] = (float) h;
    }

    /** The gifts on the orbits, in order: kept ones keep their place, new ones spring in, removed ones shrink out. */
    public void setIds(long[] ids, boolean appear) {
        final HashMap<Long, Integer> indices = new HashMap<>();
        for (int i = 0; i < ids.length; ++i) {
            if (!indices.containsKey(ids[i])) {
                indices.put(ids[i], i);
            }
        }
        for (Satellite s : satellites) {
            final Integer index = indices.get(s.id);
            if (index != null) {
                s.index = index;
                s.leaving = false;
            } else {
                s.leaving = true;
            }
        }
        double base = 0.6;
        Satellite first = null;
        for (Satellite s : satellites) {
            if (!s.leaving && (first == null || s.index == 0)) {
                first = s;
            }
        }
        if (first != null) {
            base = first.angle;
        }
        for (int index = 0; index < ids.length; ++index) {
            if (indices.get(ids[index]) != index || find(ids[index]) != null) {
                continue;
            }
            double angle = base + 2 * Math.PI / 3 * (index % 3);
            for (Satellite s : satellites) {
                if (!s.leaving && s.index == index - 3) {
                    angle = s.angle + Math.PI;
                    break;
                }
            }
            final Satellite s = new Satellite(ids[index], index, angle, cruise * direction);
            if (!appear) {
                s.presence = 1;
            }
            satellites.add(s);
        }
        if (holding != null && holding.leaving) {
            holding = null;
            touch = TOUCH_NONE;
        }
        Collections.sort(satellites, (a, b) -> a.leaving != b.leaving ? (a.leaving ? 1 : -1) : Integer.compare(a.index, b.index));
    }

    public Satellite find(long id) {
        for (int i = 0; i < satellites.size(); ++i) {
            if (satellites.get(i).id == id) {
                return satellites.get(i);
            }
        }
        return null;
    }

    /** A little past critical damping for a unit-mass spring of stiffness k. */
    private static double damping(double k) {
        return 2.2 * Math.sqrt(k);
    }

    /**
     * The music this frame: how much it is on (0…1), its beat, bass and energy, and its last beats (seconds since, accent)
     * for the ripple; pass on = 0 for silence.
     */
    public void step(double rawDt, double now, boolean reduceMotion, ProfileMusicPulseSource pulse) {
        // a long pause is no reason to fly half a turn at once
        final double dt = Math.min(Math.max(rawDt, 0), 1.0 / 30.0);
        formation();
        int members = 0;
        for (Satellite s : satellites) {
            if (!s.leaving) members++;
        }
        crowd += (crowdScale(Math.max(members, 1)) - crowd) * (1 - Math.exp(-dt / 0.4));
        final double on = pulse != null ? pulse.on : 0;
        final double beat = on > 0 ? pulse.music.beat : 0, bass = on > 0 ? pulse.music.bass : 0;
        final double energy = on > 0 ? pulse.music.energy : 0;
        groove += (cruise * direction * on * 0.35 * energy - groove) * (1 - Math.exp(-dt / 0.4));
        throb += (on * beat - throb) * (1 - Math.exp(-dt / 0.08));
        for (int i = 0; i < satellites.size(); ++i) {
            final Satellite s = satellites.get(i);
            s.held = s == holding;
            if (!s.held) {
                if (touch != TOUCH_SPIN) {
                    // back to the common speed, corrected towards its place in the formation; never to a stop
                    final Double l = lag.get(s);
                    final double correction = Math.min(Math.max(-0.6 * (l == null ? 0 : l), -0.55), 0.55);
                    final double target = cruise * direction * (1 + correction * (cruise > 0 ? 1 : 0));
                    s.speed += (target - s.speed) * (1 - Math.exp(-dt / 0.9));
                }
                s.speed = Math.min(Math.max(s.speed, -MAX_SPEED), MAX_SPEED);
                s.angle += (s.speed + groove) * dt;
            }
            // growing overshoots, like jelly; with reduced motion no spring does
            s.growVelocity += (200 * ((s.held ? 1 : 0) - s.grow) - (reduceMotion ? damping(200) : 15) * s.growVelocity) * dt;
            s.grow += s.growVelocity * dt;
            // arriving overshoots, leaving does not
            s.presenceVelocity += (PRESENCE_STIFFNESS * ((s.leaving ? 0 : 1) - s.presence) - (reduceMotion ? damping(PRESENCE_STIFFNESS) : (s.leaving ? 14 : PRESENCE_DAMPING)) * s.presenceVelocity) * dt;
            s.presence += s.presenceVelocity * dt;
            if (s.leaving) {
                s.presence = Math.max(s.presence, 0);
            }
            final double lift = Math.min(Math.max(s.grow, 0), 1);
            ringPoint(s.ring, s.angle, point);
            final double homeX = point[0], homeY = point[1], homeZ = point[2];
            // the held drop follows the finger on a tether, softly held at the header's edges; let go, it springs back
            double tx = 0, ty = 0, tz = 0;
            if (s.held) {
                final double margin = s.restRadius * 0.45;
                final double length = Math.hypot(translationX, translationY);
                final double k = length > 0.01 ? (length - 55 * Math.tanh(length / 110)) / length : 0;
                final double px = soften(homeX + translationX * k - 34 * lift, minX + margin, maxX - margin);
                final double py = soften(homeY + translationY * k - 46 * lift, minY + margin, maxY - margin);
                tx = px - homeX;
                ty = py - homeY;
                tz = Math.max(0, 40 - homeZ);
            }
            final double k = s.held ? 260 : 90;
            final double c = s.held ? (reduceMotion ? damping(260) : 26) : (reduceMotion ? damping(90) : 9);
            s.ovx += ((tx - s.ox) * k - s.ovx * c) * dt;
            s.ovy += ((ty - s.oy) * k - s.ovy * c) * dt;
            s.ovz += ((tz - s.oz) * k - s.ovz * c) * dt;
            s.ox += s.ovx * dt;
            s.oy += s.ovy * dt;
            s.oz += s.ovz * dt;
            s.x = homeX + s.ox;
            s.y = homeY + s.oy;
            s.z = homeZ + s.oz;
            final double beatPulse = !s.held && on > 0.001 ? pulse.ripple(Math.hypot(homeX - centerX, homeY - centerY) / 650) : 0;
            final double stiffness = 170 - 35 * s.ringIndex;
            s.jellyVelocity += (stiffness * (throb - s.jelly) - (reduceMotion ? damping(stiffness) : 12) * s.jellyVelocity) * dt;
            s.jelly += s.jellyVelocity * dt;
            s.glow = Math.min(0.25 * on * bass + 0.55 * throb, 1);
            s.liquid = Math.min(1 + 0.4 * on * bass + 0.5 * Math.abs(s.jelly), 1.5);
            // back on its ring: it knocks no more
            if (s.launched && Math.sqrt(s.ox * s.ox + s.oy * s.oy + s.oz * s.oz) < 3 && Math.sqrt(s.ovx * s.ovx + s.ovy * s.ovy + s.ovz * s.ovz) < 30) {
                s.launched = false;
            }
            // smaller behind the avatar, larger in front; none on the held drop
            final double depth = homeZ / (s.ring.radius * scale);
            final double perspective = 1 + 0.32 * depth * (1 - lift);
            s.restRadius = s.ring.size * scale * crowd * (1 + (HELD_SCALE - 1) * lift) * perspective * Math.max(s.presence, 0) * (1 + 0.12 * beatPulse + 0.02 * on * bass);
        }
        for (int i = satellites.size() - 1; i >= 0; --i) {
            final Satellite s = satellites.get(i);
            if (s.leaving && s.presence < 0.02) {
                satellites.remove(i);
            }
        }
        strike(dt);
        for (int i = 0; i < satellites.size(); ++i) {
            final Satellite s = satellites.get(i);
            // the screen velocity, smoothed over frames
            if (s.hasLast && dt > 0) {
                final double kv = 1 - Math.exp(-dt / 0.05);
                s.vx += ((s.x - s.lastX) / dt - s.vx) * kv;
                s.vy += ((s.y - s.lastY) / dt - s.vy) * kv;
            }
            s.lastX = s.x;
            s.lastY = s.y;
            s.hasLast = true;
            // the liquid lags: its pull springs towards minus the velocity; a held drop is also stretched home
            double lagX = -s.vx * 0.03, lagY = -s.vy * 0.03;
            if (s.held) {
                final double away = Math.hypot(s.ox, s.oy);
                if (away > 1) {
                    final double tension = Math.min(away / 220, 1) * s.restRadius * 0.4;
                    lagX -= s.ox / away * tension;
                    lagY -= s.oy / away * tension;
                }
            }
            final double pullDamping = reduceMotion ? damping(170) : 9;
            s.pullVX += (170 * (lagX - s.pullX) - pullDamping * s.pullVX) * dt;
            s.pullVY += (170 * (lagY - s.pullY) - pullDamping * s.pullVY) * dt;
            s.pullX += s.pullVX * dt;
            s.pullY += s.pullVY * dt;
            double bounce = 0;
            if (!Double.isNaN(s.pop)) {
                final double t = now - s.pop;
                bounce = Math.exp(-6 * t) * Math.sin(16 * t);
                if (t > 1.5) {
                    s.pop = Double.NaN;
                }
            }
            s.radius = s.restRadius * (1 + 0.1 * bounce);
        }
    }

    /** A coordinate softly held at [lo, hi]: no more than about 16 dp past them. */
    private static double soften(double v, double lo, double hi) {
        if (v < lo) {
            return lo - 16 * Math.tanh((lo - v) / 16);
        }
        if (v > hi) {
            return hi + 16 * Math.tanh((v - hi) / 16);
        }
        return v;
    }

    private static double wrap(double a) {
        double x = a % (2 * Math.PI);
        if (x > Math.PI) x -= 2 * Math.PI;
        if (x <= -Math.PI) x += 2 * Math.PI;
        return x;
    }

    /** How far each drop is from its place in the formation, radians, > 0 ahead along the motion. */
    private void formation() {
        lag.clear();
        order.clear();
        for (Satellite s : satellites) {
            if (!s.leaving) order.add(s);
        }
        final int n = order.size();
        if (n <= 1) {
            return;
        }
        final double share = 2 * Math.PI / n;
        Collections.sort(order, (a, b) -> Double.compare(wrap(a.angle), wrap(b.angle)));
        double sx = 0, sy = 0;
        for (int k = 0; k < n; ++k) {
            sx += Math.cos(order.get(k).angle - share * k);
            sy += Math.sin(order.get(k).angle - share * k);
        }
        final double phase = Math.atan2(sy, sx);
        for (int k = 0; k < n; ++k) {
            final Satellite s = order.get(k);
            lag.put(s, wrap(s.angle - phase - share * k) * direction);
        }
    }

    /** A thrown drop knocks others on its depth with a damped spring, and goes round the avatar. */
    private void strike(double dt) {
        if (dt <= 0) {
            return;
        }
        dents.clear();
        for (int i = 0; i < satellites.size(); ++i) {
            final Satellite a = satellites.get(i);
            if (!a.launched || a.held) continue;
            for (int j = 0; j < satellites.size(); ++j) {
                final Satellite b = satellites.get(j);
                if (b == a || b.held) continue;
                final double gap = a.restRadius + b.restRadius + 4;
                final double depth = 1 - Math.min(Math.abs(a.z - b.z) / (gap * 1.5), 1);
                if (depth <= 0) continue;
                double dx = b.x - a.x, dy = b.y - a.y;
                double distance = Math.hypot(dx, dy);
                if (distance < 0.01) {
                    dx = 1;
                    dy = 0;
                    distance = 0.01;
                }
                final double overlap = gap - distance;
                if (overlap <= 0) continue;
                final double nx = dx / distance, ny = dy / distance;
                final double closing = (b.ovx - a.ovx) * nx + (b.ovy - a.ovy) * ny;
                final double force = (260 * overlap - 40 * Math.min(closing, 0)) * depth;
                push(a, -nx * force * 0.5, -ny * force * 0.5, dt);
                push(b, nx * force * 0.5, ny * force * 0.5, dt);
                final double dent = Math.min(overlap / Math.max(Math.min(a.restRadius, b.restRadius), 1), 0.3);
                addDent(a, nx * dent, ny * dent);
                addDent(b, -nx * dent, -ny * dent);
            }
            if (Math.abs(a.z) >= avatarRadius) continue;
            final double dx = a.x - centerX, dy = a.y - centerY;
            final double distance = Math.max(Math.hypot(dx, dy), 0.01);
            final double overlap = avatarRadius + a.restRadius * 0.7 - distance;
            if (overlap > 0) {
                final double nx = dx / distance, ny = dy / distance;
                final double closing = a.ovx * nx + a.ovy * ny;
                final double force = 260 * overlap - 40 * Math.min(closing, 0);
                push(a, nx * force, ny * force, dt);
            }
        }
        // the dent springs, so it does not flicker at the touching point
        final double k = 1 - Math.exp(-dt / 0.08);
        for (Satellite s : satellites) {
            final double[] target = dents.get(s);
            s.squashX += ((target == null ? 0 : target[0]) - s.squashX) * k;
            s.squashY += ((target == null ? 0 : target[1]) - s.squashY) * k;
        }
    }

    private void addDent(Satellite s, double x, double y) {
        double[] d = dents.get(s);
        if (d == null) {
            dents.put(s, d = new double[2]);
        }
        d[0] += x;
        d[1] += y;
    }

    private final double[] rate = new double[2];

    /** A knock (dp/s²): half of its part along the ring goes into the drop's speed, the rest into its offset. */
    private void push(Satellite s, double fx, double fy, double dt) {
        tangent(s.ring, s.angle, rate);
        final double length = Math.max(Math.hypot(rate[0], rate[1]), 1);
        final double tx = rate[0] / length, ty = rate[1] / length;
        final double along = fx * tx + fy * ty;
        s.speed += along / length * 0.5 * dt;
        s.ovx += (fx - tx * along * 0.5) * dt;
        s.ovy += (fy - ty * along * 0.5) * dt;
    }

    /** The drop a touch at (x, y) takes: within reach, the nearest; the avatar covers the ones behind it. */
    public Satellite hit(double x, double y) {
        final boolean onAvatar = Math.hypot(x - centerX, y - centerY) < avatarRadius;
        Satellite best = null;
        for (Satellite s : satellites) {
            if (s.leaving || s.presence <= 0.5 || onAvatar && s.z < 0 || Math.hypot(x - s.x, y - s.y) >= s.restRadius * REACH) continue;
            if (best == null || s.z > best.z) {
                best = s;
            }
        }
        return best;
    }

    public void grab(Satellite s, double now) {
        touch = TOUCH_HOLD;
        holding = s;
        holdSince = now;
        s.speed = 0;
        s.launched = false;
        translationX = translationY = lastTranslationX = 0;
    }

    public void startSpin() {
        touch = TOUCH_SPIN;
        holding = null;
        for (Satellite s : satellites) {
            s.speed = 0;
        }
        translationX = translationY = lastTranslationX = 0;
    }

    /** The finger moved by (tx, ty) from where it went down: the held drop follows, or the near side of the rings. */
    public void drag(double tx, double ty) {
        translationX = tx;
        translationY = ty;
        if (touch == TOUCH_SPIN) {
            final double turn = (tx - lastTranslationX) / (REFERENCE * scale);
            for (Satellite s : satellites) {
                s.angle -= turn;
            }
        }
        lastTranslationX = tx;
    }

    /** The finger lifted, with its velocity (dp/s): a tap, a throw, or a spin's speed. */
    public int release(double tx, double ty, double vx, double vy, double now, boolean reduceMotion) {
        final int was = touch;
        final Satellite s = holding;
        touch = TOUCH_NONE;
        holding = null;
        if (was == TOUCH_HOLD && s != null) {
            final boolean tapSized = Math.hypot(tx, ty) < 8;
            // back to the nearest place on the near half, the offset recomputed from it so the drop does not jump
            s.angle = nearestFront(s.ring, s.x, s.y);
            ringPoint(s.ring, s.angle, point);
            s.ox = s.x - point[0];
            s.oy = s.y - point[1];
            s.oz = s.z - point[2];
            // the finger's velocity along the ring becomes the drop's speed; the rest a flight back to it
            tangent(s.ring, s.angle, rate);
            final double along = (vx * rate[0] + vy * rate[1]) / Math.max(rate[0] * rate[0] + rate[1] * rate[1], 1);
            s.speed = Math.min(Math.max(along, -MAX_SPEED), MAX_SPEED);
            double restX = vx - rate[0] * along, restY = vy - rate[1] * along;
            final double restSpeed = Math.hypot(restX, restY);
            if (restSpeed > 1500) {
                restX *= 1500 / restSpeed;
                restY *= 1500 / restSpeed;
            }
            s.ovx = restX;
            s.ovy = restY;
            s.ovz = 0;
            s.launched = true;
            if (now - holdSince < TAP_DURATION && tapSized) {
                if (!reduceMotion) {
                    s.pop = now;
                }
                return EVENT_TAPPED;
            }
            return EVENT_RELEASED;
        }
        if (was == TOUCH_SPIN) {
            final double speed = Math.min(Math.max(-vx / (REFERENCE * scale), -MAX_SPEED), MAX_SPEED);
            for (Satellite o : satellites) {
                o.speed = speed;
            }
            if (Math.abs(speed) > 0.25) {
                direction = speed > 0 ? 1 : -1;
            }
        }
        return EVENT_NONE;
    }

    /** The gesture ended without a release: a held drop goes back to the near half of its ring, a spin keeps its angles. */
    public void cancelTouch() {
        if (touch == TOUCH_HOLD && holding != null) {
            final Satellite s = holding;
            s.angle = nearestFront(s.ring, s.x, s.y);
            ringPoint(s.ring, s.angle, point);
            s.ox = s.x - point[0];
            s.oy = s.y - point[1];
            s.oz = s.z - point[2];
            s.ovx = s.ovy = s.ovz = 0;
            s.speed = 0;
        }
        holding = null;
        touch = TOUCH_NONE;
    }

    /** The drop the finger holds, if any. */
    public Satellite holding() {
        return holding;
    }

    public boolean hasTouch() {
        return touch != TOUCH_NONE;
    }

    public boolean isSpinning() {
        return touch == TOUCH_SPIN;
    }

    /** Whether anything still moves: a touch, a speed, a spring off its rest. With a cruise, always. */
    public boolean isMoving() {
        if (touch != TOUCH_NONE) {
            return true;
        }
        if (cruise != 0) {
            return !satellites.isEmpty();
        }
        for (Satellite s : satellites) {
            if (Math.abs(s.speed) > 1e-3 || Math.abs(s.ox) + Math.abs(s.oy) + Math.abs(s.oz) > 0.05 || Math.abs(s.ovx) + Math.abs(s.ovy) + Math.abs(s.ovz) > 0.5
                    || Math.abs(s.grow) > 1e-3 || Math.abs(s.growVelocity) > 1e-2 || Math.abs(s.presence - (s.leaving ? 0 : 1)) > 1e-3 || Math.abs(s.presenceVelocity) > 1e-2
                    || Math.hypot(s.pullX, s.pullY) > 0.05 || Math.hypot(s.pullVX, s.pullVY) > 0.5 || !Double.isNaN(s.pop) || Math.hypot(s.squashX, s.squashY) > 1e-3 || Math.abs(s.jelly) > 1e-3) {
                return true;
            }
        }
        return false;
    }
}
