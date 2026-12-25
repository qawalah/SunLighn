package dev.qawalah.sunlighn;

import java.util.ArrayList;
import java.util.List;

/**
 * 6.53 (owner: "can I have the option to rotate the building manually, with the limitations for the time period set"): the
 * ways the subject can be seen in Compose it yourself. You stand opposite the sun (or moon), so the side you see is the day's:
 * each day in the days chosen the body passes the height asked at one bearing. Turning the building walks along these
 * days in the order of their bearing, and stops where the days end. Plain Java, tested.
 */
final class Turns {
    /** One day's way of looking: when, the body's bearing then, and the way the camera looks at the subject. */
    static final class Stop {
        final long ms;
        final double bodyAz, aim;
        final boolean rises;
        double at;              // where on the slider, 0 to 1
        int ground = Ground.UNKNOWN;   // on foot: what is there, once looked at
        Stop(long ms, double bodyAz, double aim, boolean rises) {
            this.ms = ms;
            this.bodyAz = bodyAz;
            this.aim = aim;
            this.rises = rises;
        }
    }

    /** Days whose bearings are this close show the same side: the soonest stands for them (March, not March and September in turn). */
    static final double SAME = 0.5;
    /** A gap no day fills (between the sunrises and the sunsets, a moon too thin) takes no more of the slider than this. */
    private static final double GAP = 4;

    final List<Stop> stops = new ArrayList<>();
    /** How far the building turns over these days, degrees, the gaps left out. */
    double span;

    /** The days in the order the building turns: soonest first for each side seen. */
    static Turns of(List<Stop> days) {
        Turns t = new Turns();
        if (days.isEmpty()) return t;
        double zero = start(days);
        List<Stop> all = new ArrayList<>(days);
        all.sort((a, b) -> Long.compare(a.ms, b.ms));
        for (Stop s : all) {
            boolean seen = false;
            for (Stop k : t.stops) if (Math.abs(FrameMath.diff(k.aim, s.aim)) < SAME) { seen = true; break; }
            if (!seen) t.stops.add(s);
        }
        t.stops.sort((a, b) -> Double.compare(Astro.norm360(a.aim - zero), Astro.norm360(b.aim - zero)));
        double run = 0;
        for (int i = 0; i < t.stops.size(); i++) {
            if (i > 0) {
                double d = Astro.norm360(t.stops.get(i).aim - t.stops.get(i - 1).aim);
                run += Math.min(d, GAP);
                if (d <= GAP) t.span += d;
            }
            t.stops.get(i).at = run;
        }
        for (Stop s : t.stops) s.at = run > 0 ? s.at / run : 0.5;
        return t;
    }

    /** The bearing the order begins at: after the widest gap, so a range over north is not cut in two. */
    private static double start(List<Stop> days) {
        double[] a = new double[days.size()];
        for (int i = 0; i < a.length; i++) a[i] = Astro.norm360(days.get(i).aim);
        java.util.Arrays.sort(a);
        double widest = a[0] + 360 - a[a.length - 1], from = a[0];
        for (int i = 1; i < a.length; i++) if (a[i] - a[i - 1] > widest) {
            widest = a[i] - a[i - 1];
            from = a[i];
        }
        return from;
    }

    /** Does a spot of this kind of ground rule it out? */
    static boolean bad(int ground) { return ground == Ground.WATER || ground == Ground.BUILDING; }

    /** The stop nearest to a place on the slider, 0 to 1. */
    Stop near(double at) {
        Stop best = null;
        for (Stop s : stops) if (best == null || Math.abs(s.at - at) < Math.abs(best.at - at)) best = s;
        return best;
    }

    /** The stop that shows the side seen when the camera looks this way. */
    Stop facing(double aim) {
        Stop best = null;
        for (Stop s : stops) if (best == null || Math.abs(FrameMath.diff(s.aim, aim)) < Math.abs(FrameMath.diff(best.aim, aim))) best = s;
        return best;
    }
}
