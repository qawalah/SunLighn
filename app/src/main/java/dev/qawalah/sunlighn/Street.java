package dev.qawalah.sunlighn;

import java.util.ArrayList;
import java.util.List;

/**
 * Line up a street (3.24, owner 2026-11-22: "tells the user where to stand along that line and when"). Once the line
 * and the sun's height are fixed, the time hardly depends on where along the street you stand; what changes is what
 * hides the far end: the buildings there stand higher the closer you are. This works out, for points along the line,
 * where the sun or moon at a height clears them. Plain Java, tested.
 */
final class Street {
    private Street() {}

    /** 6.39: how far a street's line may bend from straight, how long a straight stretch must be, and the longest used. */
    static final double BEND = 12, SHORTEST = 80, LONGEST = 1200;

    /**
     * 6.39: the two ends of the longest straight stretch of a street through a point, from the map's own line for it
     * ({lat, lon, lat, lon} a stretch, in any order): {west lat, lon, east lat, lon}, or null when the map gave none, or
     * none straight. So a street picked by name needs no guess at where it points or where to stand on it.
     */
    static double[] ends(List<double[]> stretches, double lat, double lon) {
        if (stretches == null || stretches.isEmpty()) return null;
        double kx = 111320 * Math.cos(Math.toRadians(lat)), ky = 110540;
        List<double[]> pts = new ArrayList<>();
        for (double[] s : stretches) {
            pts.add(new double[]{(s[1] - lon) * kx, (s[0] - lat) * ky});
            pts.add(new double[]{(s[3] - lon) * kx, (s[2] - lat) * ky});
        }
        if (pts.size() > 240) pts = pts.subList(0, 240);
        double best = SHORTEST;
        double[] a = null, b = null;
        for (int i = 0; i < pts.size(); i++) for (int j = i + 1; j < pts.size(); j++) {
            double[] u = pts.get(i), v = pts.get(j);
            double dx = v[0] - u[0], dy = v[1] - u[1], len = Math.hypot(dx, dy);
            if (len <= best || len > LONGEST) continue;
            dx /= len;
            dy /= len;
            // the point picked is on this stretch, and every corner of the street between its ends lies along it
            double at = -u[0] * dx - u[1] * dy, off = Math.abs(u[0] * dy - u[1] * dx);
            if (off > 2 * BEND || at < -BEND || at > len + BEND) continue;
            boolean straight = true;
            for (double[] q : pts) {
                double t = (q[0] - u[0]) * dx + (q[1] - u[1]) * dy;
                if (t < 0 || t > len) continue;
                if (Math.abs((q[0] - u[0]) * dy - (q[1] - u[1]) * dx) > BEND) { straight = false; break; }
            }
            if (!straight) continue;
            best = len;
            a = u;
            b = v;
        }
        if (a == null) return null;
        if (a[0] > b[0]) { double[] t = a; a = b; b = t; }
        return new double[]{lat + a[1] / ky, lon + a[0] / kx, lat + b[1] / ky, lon + b[0] / kx};
    }

    /** How far behind you (away from the far end) the street is looked at, and how far apart the points are. */
    static final double BEHIND = 280, STEP = 20;

    /**
     * The points looked at, as metres from you towards the far end (negative: away from it): from {@code back} metres
     * behind you to {@code ahead} metres on, every {@link #STEP}, always with you (0) among them.
     */
    static double[] offsets(double back, double ahead) {
        List<Double> out = new ArrayList<>();
        for (double s = -Math.floor(back / STEP) * STEP; s <= ahead + 1e-6; s += STEP) out.add(s);
        double[] a = new double[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        return a;
    }

    /** The stretches [from, to] of the offsets where what hides the far end stands lower than {@code alt}. */
    static List<double[]> clear(double[] off, double[] hides, double alt) {
        List<double[]> out = new ArrayList<>();
        double[] cur = null;
        for (int i = 0; i < off.length; i++) {
            boolean ok = hides[i] < alt;
            if (ok && cur == null) {
                cur = new double[]{off[i], off[i]};
                out.add(cur);
            } else if (ok) {
                cur[1] = off[i];
            } else {
                cur = null;
            }
        }
        return out;
    }

    /** The stretch you (offset 0) stand in, or null. */
    static double[] around(List<double[]> stretches) {
        for (double[] s : stretches) if (s[0] <= 0 && s[1] >= 0) return s;
        return null;
    }

    /** The clear offset nearest you, or NaN when nowhere along the street is clear. */
    static double nearest(List<double[]> stretches) {
        double best = Double.NaN;
        for (double[] s : stretches) {
            double near = s[0] > 0 ? s[0] : s[1] < 0 ? s[1] : 0;
            if (Double.isNaN(best) || Math.abs(near) < Math.abs(best)) best = near;
        }
        return best;
    }

    /** "120 m towards the far end", "40 m away from it", "where you stand". */
    static String words(double offset) {
        long m = Math.round(Math.abs(offset));
        if (m < 5) return "where you stand";
        return Fmt.distance(m) + (offset > 0 ? " towards the far end" : " away from the far end");
    }
}
