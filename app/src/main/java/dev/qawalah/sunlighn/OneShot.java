package dev.qawalah.sunlighn;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * Describe it (6.3, owner: "an AI single shot mode that takes my options as described only, no buttons, and finds
 * everything; the sun between two known subjects; the moon and sun together along with my subject"). What Claude read
 * from the words ({@link Want}) and the app's own sums for the two arrangements Find the spot cannot do. Plain Java,
 * tested; meant for a background thread. Claude's half is {@link OneShotClaude}.
 */
final class OneShot {
    private OneShot() {}

    /** One subject (Find the spot), the body in the gap between two, the sun and the moon in one frame with a subject. */
    static final int SUBJECT = 0, BETWEEN = 1, TOGETHER = 2, STREET = 3;

    /** The lens stops tried, full-frame mm. */
    static final double[] STOPS = {14, 16, 20, 24, 28, 35, 48, 50, 72, 85, 105, 120, 135, 200, 240, 300, 400};
    /** Two subjects closer than this across the view stand behind each other: no gap. */
    static final double LEAST_GAP = 20;
    /** The nearest spot offered (metres from the subject, or from the gap). */
    static final double NEAREST = 40;

    /** A subject named in the words, placed on the map. */
    static final class Thing {
        String name = "", wiki = "";
        double lat, lon, height = 30;
        int kind = 3;
        String heightFrom = "estimate";
    }

    /** The shot as Claude read it. */
    static final class Want {
        int mode = SUBJECT;
        List<Thing> things = new ArrayList<>();
        boolean moon;              // the body behind the subject (for TOGETHER: the anchor; the other is in the frame)
        boolean behindYou, drone;
        int sits = Spots.HORIZON;  // Spots.HORIZON, MIDDLE, ON_TOP, HEIGHT
        int light = Spots.ANY;     // Spots.ANY, SETS, RISES
        double lo = 0, hi = 6;     // the body's heights, degrees
        double lensLo = 14, lensHi = 400;
        int full;                  // 6.12: the moon's lit share asked, an index of Spots.FULL_LIT
        int sky;                   // 6.12: the sky a moon shot asks for, an index of Spots.SKY_SUN
        boolean beside;            // 6.12: the body beside the subject (its top, middle or foot), not right behind it
        long from;                 // the first day looked at
        int days = 365;
        String said = "";          // one line: what Claude understood
        double[] ends;             // 6.39, STREET: its two ends from the map (Street.ends), or null

        double maxDist() { return drone ? Spots.FARTHEST : Planner.ON_FOOT_MAX; }

        /** The moon's least lit share for this shot (a moon must at least show: 2%). */
        double minLit() { return Math.max(0.02, Spots.FULL_LIT[full]); }
    }

    /** One day's answer. */
    static final class Found {
        long timeMs;
        double alt, bodyAz;            // the body behind the subject (or in the gap)
        double youLat, youLon;
        double subLat, subLon;         // the subject, or the point halfway between the two
        double dist, focal, pan;       // how far, the lens, the framing turned off the subject (degrees)
        boolean rises;
        double otherAz = Double.NaN, otherAlt = Double.NaN, lit = 1;   // TOGETHER: the other body; the moon's lit share
    }

    /** The stops within the range, the longest first. */
    private static List<Double> stops(Want w) {
        List<Double> s = new ArrayList<>();
        for (int i = STOPS.length - 1; i >= 0; i--) if (STOPS[i] >= w.lensLo - 0.5 && STOPS[i] <= w.lensHi + 0.5) s.add(STOPS[i]);
        if (s.isEmpty()) s.add(Math.max(14, Math.min(400, (w.lensLo + w.lensHi) / 2)));
        return s;
    }

    private static Spots.Ask ask(Want w, double height, double lo, double hi) {
        Spots.Ask a = new Spots.Ask();
        a.sits = w.sits;
        a.behindYou = w.behindYou;
        a.height = height;
        a.lo = lo;
        a.hi = hi;
        a.dMin = NEAREST;
        a.dMax = w.maxDist();
        a.sunBelow = w.mode == TOGETHER ? 90 : Spots.SKY_SUN[w.sky];   // the sun and the moon together: the sun is up
        return a;
    }

    /**
     * The body in the gap between {@code a} and {@code b}: each day, the body at a height in the range behind the point
     * halfway between them; you stand on the line from the body through that point, far enough back that the gap (as
     * seen across the view) fills about half the picture with the longest lens that keeps you within reach.
     */
    static List<Found> between(Want w, Thing a, Thing b, boolean rises, long from, int days) {
        List<Found> out = new ArrayList<>();
        double mLat = (a.lat + b.lat) / 2, mLon = (a.lon + b.lon) / 2;
        double sep = Astro.distance(a.lat, a.lon, b.lat, b.lon), ab = Astro.bearing(a.lat, a.lon, b.lat, b.lon);
        Spots.Ask ask = ask(w, Math.max(a.height, b.height), w.lo, w.hi);
        ask.sits = Spots.HEIGHT;                 // the height range alone: the gap sets the distance
        ask.behindYou = false;
        for (Spots.Spot s : Spots.find(w.moon, mLat, mLon, ask, rises, from, days, w.moon ? w.minLit() : 0)) {
            double across = sep * Math.abs(Math.sin(Math.toRadians(ab - s.bodyAz)));
            if (across < LEAST_GAP) continue;
            for (double f : stops(w)) {
                double d = across / (2 * Math.tan(Math.toRadians(FrameMath.fovH(f, false) / 4)));
                if (d < NEAREST || d > w.maxDist()) continue;
                double[] at = Astro.destination(mLat, mLon, Astro.norm360(s.bodyAz + 180), d);
                Found x = new Found();
                x.timeMs = s.timeMs;
                x.alt = s.alt;
                x.bodyAz = s.bodyAz;
                x.youLat = at[0];
                x.youLon = at[1];
                x.subLat = mLat;
                x.subLon = mLon;
                x.dist = d;
                x.focal = f;
                x.rises = rises;
                x.lit = s.lit;
                out.add(x);
                break;
            }
        }
        return out;
    }

    /**
     * The sun and the moon in one frame with the subject: each day, the anchor body behind the subject at each height in
     * the range, kept when the other body is up, can be seen (the moon at least 2% lit) and fits in the picture with it
     * using a lens in the range; the longest such lens, the framing turned half the gap so both are in it.
     */
    static List<Found> together(Want w, Thing s, boolean rises, long from, int days) {
        double[] hs = w.hi - w.lo < 0.05 ? new double[]{(w.lo + w.hi) / 2} : new double[5];
        if (hs.length == 5) for (int i = 0; i < 5; i++) hs[i] = w.lo + (w.hi - w.lo) * i / 4;
        Found[] best = new Found[days];
        List<Double> stops = stops(w);
        for (double h : hs) {
            Spots.Ask ask = ask(w, s.height, h, h);
            for (Spots.Spot sp : Spots.find(w.moon, s.lat, s.lon, ask, rises, from, days, w.moon ? w.minLit() : 0)) {
                int k = (int) ((sp.timeMs - from) / Spots.DAY);
                if (k < 0 || k >= days) continue;
                double[] o = w.moon ? Astro.sun(sp.timeMs, s.lat, s.lon) : Astro.moon(sp.timeMs, s.lat, s.lon);
                double lit = w.moon ? sp.lit : Astro.moonLit(sp.timeMs);
                if (o[1] <= 0.5 || lit < w.minLit()) continue;
                double across = Math.abs(FrameMath.diff(o[0], sp.bodyAz)), up = Math.abs(o[1] - sp.alt);
                double focal = 0;
                for (double f : stops) {
                    if (across <= 0.8 * FrameMath.fovH(f, false) && up <= 0.8 * FrameMath.fovV(f, false)) { focal = f; break; }
                }
                if (focal == 0) continue;
                if (best[k] != null && best[k].focal >= focal) continue;   // the bigger the pair in the picture, the better
                double d = ask.heightSetsDistance() ? sp.dist
                        : Math.max(NEAREST, Math.min(w.maxDist(), Spots.distanceForLens(s.height, focal, false)));
                double bearing = w.behindYou ? sp.bodyAz : Astro.norm360(sp.bodyAz + 180);
                double[] at = Astro.destination(s.lat, s.lon, bearing, d);
                Found x = new Found();
                x.timeMs = sp.timeMs;
                x.alt = sp.alt;
                x.bodyAz = sp.bodyAz;
                x.youLat = at[0];
                x.youLon = at[1];
                x.subLat = s.lat;
                x.subLon = s.lon;
                x.dist = d;
                x.focal = focal;
                x.pan = FrameMath.diff(o[0], sp.bodyAz) / 2;
                x.rises = rises;
                x.otherAz = o[0];
                x.otherAlt = o[1];
                x.lit = lit;
                best[k] = x;
            }
        }
        List<Found> out = new ArrayList<>();
        for (Found x : best) if (x != null) out.add(x);
        return out;
    }

    /** The answers for the light asked: both sides of the day when Any, the soonest first. */
    static List<Found> find(Want w, long from) {
        List<Found> out = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            boolean rises = side == 1;
            if (w.light == Spots.SETS && rises || w.light == Spots.RISES && !rises) continue;
            if (w.mode == BETWEEN && w.things.size() >= 2) out.addAll(between(w, w.things.get(0), w.things.get(1), rises, from, w.days));
            else if (w.mode == TOGETHER && !w.things.isEmpty()) out.addAll(together(w, w.things.get(0), rises, from, w.days));
        }
        out.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        return out;
    }

    /**
     * Days in a row on the same side of the day, their spots within 150 m of the run's first, never across a month; the
     * runs in time order.
     */
    static List<List<Found>> runs(List<Found> found, TimeZone tz) {
        List<List<Found>> out = new ArrayList<>();
        Calendar c = Calendar.getInstance(tz);
        for (int side = 0; side < 2; side++) {
            List<Found> cur = null;
            int lastMonth = -1;
            long lastDay = Long.MIN_VALUE;
            for (Found f : found) {
                if (f.rises != (side == 1)) continue;
                c.setTimeInMillis(f.timeMs);
                int month = c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH);
                long day = c.get(Calendar.YEAR) * 400L + c.get(Calendar.DAY_OF_YEAR);
                boolean joins = cur != null && month == lastMonth && day - lastDay <= 1
                        && Astro.distance(cur.get(0).youLat, cur.get(0).youLon, f.youLat, f.youLon) < 150;
                if (!joins) {
                    cur = new ArrayList<>();
                    out.add(cur);
                }
                cur.add(f);
                lastMonth = month;
                lastDay = day;
            }
        }
        out.sort((a, b) -> Long.compare(a.get(0).timeMs, b.get(0).timeMs));
        return out;
    }
}
