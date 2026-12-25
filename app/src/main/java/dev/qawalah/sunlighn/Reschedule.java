package dev.qawalah.sunlighn;

import java.util.ArrayList;
import java.util.List;

/**
 * Reschedule a saved shot (4.4, owner 2026-11-28: "add possibility to reschedule a shot in the plan"; both in the plan
 * and after saving). Another day keeps the picture the same:
 * <ul>
 *   <li>Line up a street: You stays where it is (a street does not move); the other days are the other times the body
 *   lines up with it.</li>
 *   <li>Find the spot and Build the shot: the subject, the distance, the body's height and the side of the day (going
 *   down or coming up) stay; each day the body passes that height at another bearing, so where you stand turns round
 *   the subject (Find the spot's own sums, {@link Spots#find}).</li>
 * </ul>
 * Plain Java, tested ({@code RescheduleTest}).
 */
final class Reschedule {
    private Reschedule() {}

    /** One other day: when, where you stand then, how high the body is, how lit (the moon), whether it is on the trip. */
    static final class Option {
        final long timeMs;
        final double lat, lon, alt, lit;
        boolean inTrip;
        Option(long timeMs, double lat, double lon, double alt, double lit) {
            this.timeMs = timeMs;
            this.lat = lat;
            this.lon = lon;
            this.alt = alt;
            this.lit = lit;
        }
    }

    /** Does the place you stand move with the day? (Not on a street: there the line is fixed.) */
    static boolean spotMoves(Trip.Line l) { return l.tool == Flow.FIND || l.tool == Flow.BUILD; }

    /** Is the body coming up at the shot's moment (a sunrise side), seen from where you stand? */
    static boolean rising(Trip.Line l) {
        double a = pos(l.moon, l.timeMs, l.youLat, l.youLon)[1], b = pos(l.moon, l.timeMs + 10 * 60000L, l.youLat, l.youLon)[1];
        return b > a;
    }

    /**
     * The other days from {@code from} for {@code days} days, soonest first, the shot's own day left out. Those between
     * {@code tripFrom} and {@code tripTo} are marked as on the trip.
     */
    static List<Option> options(Trip.Line l, long from, int days, long tripFrom, long tripTo) {
        List<Option> out = new ArrayList<>();
        long to = from + days * Spots.DAY;
        if (l.timeMs <= 0) return out;
        if (spotMoves(l)) {
            double alt = pos(l.moon, l.timeMs, l.youLat, l.youLon)[1];
            double dist = Astro.distance(l.subLat, l.subLon, l.youLat, l.youLon);
            // 6.52: a body beside the subject stays as far beside it (a photo read back, a shot composed off the line); one
            // well under the horizon (a photo in the blue hour) stays there
            double off = FrameMath.diff(pos(l.moon, l.timeMs, l.youLat, l.youLon)[0], Astro.bearing(l.youLat, l.youLon, l.subLat, l.subLon));
            double on = l.mode == 1 ? 180 : 0;
            boolean beside = Math.abs(FrameMath.diff(off, on)) >= 0.5;
            for (Spots.Spot s : Spots.find(l.moon, l.subLat, l.subLon, alt < -1 ? alt : Math.max(alt, FrameMath.LOWEST), dist, l.mode == 1,
                    rising(l), from, days, 0)) {
                double[] at = beside ? Astro.destination(l.subLat, l.subLon, Astro.norm360(s.bodyAz - off + 180), dist) : new double[]{s.lat, s.lon};
                out.add(new Option(s.timeMs, at[0], at[1], s.alt, s.lit));
            }
        } else {
            for (Astro.Hit h : Astro.searchAll(l.moon, l.youLat, l.youLon, l.bearing(), from, to)) {
                out.add(new Option(h.timeMs, l.youLat, l.youLon, h.alt, h.lit));
            }
        }
        List<Option> kept = new ArrayList<>();
        for (Option o : out) {
            if (Math.abs(o.timeMs - l.timeMs) < 12 * 3600000L) continue;      // the shot's own day
            o.inTrip = o.timeMs >= tripFrom && o.timeMs < tripTo;
            kept.add(o);
        }
        kept.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        return kept;
    }

    /** How near the body must come to where it was for the picture to be the same from the same spot, degrees. */
    private static final double SAME_PLACE = 1.2;

    /**
     * 6.52: the days the very same picture comes back from the very same spot: the body at the same height on the same side
     * of the day, within about two of its own widths of where it was. The shot's own day is left out.
     */
    static List<Option> sameSpot(Trip.Line l, long from, int days) {
        List<Option> out = new ArrayList<>();
        if (l.timeMs <= 0) return out;
        double[] was = pos(l.moon, l.timeMs, l.youLat, l.youLon);
        for (Spots.Spot s : Spots.find(l.moon, l.youLat, l.youLon, was[1], 1, false, rising(l), from, days, 0)) {
            if (Math.abs(FrameMath.diff(s.bodyAz, was[0])) * Math.cos(Math.toRadians(was[1])) > SAME_PLACE || Math.abs(s.timeMs - l.timeMs) < 12 * 3600000L) continue;
            out.add(new Option(s.timeMs, l.youLat, l.youLon, s.alt, s.lit));
        }
        return out;
    }

    /** The shot at another day: the same id, subject, kind, framing and city; the new moment and where you stand. */
    static Trip.Line moved(Trip.Line l, Option o) {
        Trip.Line m = new Trip.Line(l.id, l.name, o.lat, o.lon, l.subLat, l.subLon, l.mode);
        m.height = l.height;
        m.kind = l.kind;
        m.timeMs = o.timeMs;
        m.moon = l.moon;
        m.named = l.named;
        m.subjectName = l.subjectName;
        m.panDeg = l.panDeg;
        m.pitch = l.pitch;
        m.lens = l.lens;
        m.extras = l.extras;
        m.hide = l.hide;
        m.both = l.both;
        m.tool = l.tool;
        m.city = l.city;
        m.trip = l.trip;
        return m;
    }

    private static double[] pos(boolean moon, long t, double lat, double lon) {
        return moon ? Astro.moon(t, lat, lon) : Astro.sun(t, lat, lon);
    }
}
