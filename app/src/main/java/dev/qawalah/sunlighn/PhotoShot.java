package dev.qawalah.sunlighn;

import java.util.Locale;
import java.util.TimeZone;
import java.util.function.UnaryOperator;

/**
 * 6.52 (owner: "recalculate the shot based on the photo I have taken, so it fetches location, time, orientation, etc. to
 * re-engineer the shot"): what a photo says about itself (its EXIF), and the sums that turn it into a shot: which way the
 * camera looked, from the phone's compass or, better, from the sun or the moon seen in the picture; and which building
 * stands where the subject is. What the photo does not say is asked for. Plain Java, tested.
 */
final class PhotoShot {
    // ---- what the photo says ----

    double youLat = Double.NaN, youLon = Double.NaN;
    /** The moment, 0: not known. {@code zoneGuessed}: the photo names no time zone, so the place's is used. */
    long timeMs;
    boolean zoneGuessed;
    /** The clock time as the camera wrote it, as if it were UTC; 0: none. */
    private long clock;
    /** The compass bearing the phone wrote, true north; NaN: none (many phones write none). */
    double compass = Double.NaN;
    /** The lens in full-frame millimetres; 0: not said. */
    double lens;

    // ---- the picture, upright ----
    int width = 4, height = 3;

    // ---- what is marked or picked ----

    boolean moon;                                     // the body the shot is of
    double sunX = Double.NaN, sunY;                   // the body in the picture, 0..1 from the top left
    double topX = Double.NaN, topY;                   // the subject's top
    double subLat = Double.NaN, subLon = Double.NaN, subHeight;
    String subName;
    boolean subPicked;                                // tapped on the map (not found by the app)

    static final double USUAL_LENS = 26;              // a phone's main camera

    boolean hasYou() { return !Double.isNaN(youLat); }
    boolean hasSubject() { return !Double.isNaN(subLat); }
    boolean hasSun() { return !Double.isNaN(sunX); }
    boolean hasTop() { return !Double.isNaN(topX); }
    boolean portrait() { return height > width; }
    double lensUsed() { return lens > 0 ? lens : USUAL_LENS; }

    // ---- reading ----

    /** {@code tag}: the photo's tag by its EXIF name, or null. The compass is still as written (see {@link #declination}). */
    static PhotoShot read(UnaryOperator<String> tag) {
        PhotoShot s = new PhotoShot();
        double la = degrees(tag.apply("GPSLatitude")), lo = degrees(tag.apply("GPSLongitude"));
        if (!Double.isNaN(la) && !Double.isNaN(lo) && Math.abs(la) <= 90 && Math.abs(lo) <= 180 && (la != 0 || lo != 0)) {
            s.youLat = is(tag.apply("GPSLatitudeRef"), "S") ? -la : la;       // 0, 0 is what a camera with no fix writes
            s.youLon = is(tag.apply("GPSLongitudeRef"), "W") ? -lo : lo;
        }
        String taken = tag.apply("DateTimeOriginal");
        if (stamp(taken) == 0) taken = tag.apply("DateTime");
        s.clock = stamp(taken);
        String offset = tag.apply("OffsetTimeOriginal");
        if (offset == null) offset = tag.apply("OffsetTime");
        String day = tag.apply("GPSDateStamp"), hour = tag.apply("GPSTimeStamp");
        s.resolve(offset(offset), day == null || hour == null ? 0 : stamp(day + " " + hour));
        double way = number(tag.apply("GPSImgDirection"));
        if (way >= 0 && way <= 360) {
            s.compass = Astro.norm360(way);
            s.magnetic = is(tag.apply("GPSImgDirectionRef"), "M");
        }
        double f = number(tag.apply("FocalLengthIn35mmFilm"));
        if (f >= 4 && f <= 3000) s.lens = f;
        return s;
    }

    private boolean magnetic;

    /** The compass was magnetic: how far magnetic north lies east of true north there, degrees. */
    void declination(double east) {
        if (!magnetic || Double.isNaN(compass)) return;
        compass = Astro.norm360(compass + east);
        magnetic = false;
    }

    /** The moment: by the photo's own offset, else by the satellites' clock beside it, else left for the place's zone. */
    private void resolve(long offset, long gps) {
        if (clock == 0) {
            timeMs = gps;
            return;
        }
        if (offset != Long.MIN_VALUE) {
            timeMs = clock - offset;
            return;
        }
        if (gps > 0) for (long part : new long[]{3_600_000L, 900_000L}) {     // whole hours apart, or quarters: that is the zone
            long d = Math.round((clock - gps) / (double) part) * part;
            if (Math.abs(d) <= 14 * 3_600_000L && Math.abs(clock - gps - d) < (part == 900_000L ? 2 : 6) * 60_000L) {
                timeMs = clock - d;
                return;
            }
        }
        zoneGuessed = true;
        timeMs = clock;
    }

    /** A time put in by hand: the place's own clock, whichever place that turns out to be. */
    void typed(int year, int month, int day, int hour, int minute) {
        java.util.Calendar k = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        k.clear();
        k.set(year, month, day, hour, minute, 0);
        clock = timeMs = k.getTimeInMillis();
        zoneGuessed = true;
    }

    /** The photo named no zone: its clock is the place's (or, until that is known, the phone's). */
    void zone(TimeZone tz) {
        if (!zoneGuessed || tz == null) return;
        timeMs = clock - tz.getOffset(clock - tz.getOffset(clock));
    }

    private static boolean is(String v, String what) { return v != null && v.trim().toUpperCase(Locale.ROOT).startsWith(what); }

    /** "51/1,30/1,2520/100" or "51,30,25.2": degrees; NaN when it is not one. */
    static double degrees(String v) {
        if (v == null) return Double.NaN;
        String[] a = v.split(",");
        double d = 0, unit = 1;
        for (int i = 0; i < a.length && i < 3; i++, unit *= 60) {
            double n = number(a[i]);
            if (n < 0) return Double.NaN;
            d += n / unit;
        }
        return a.length == 0 ? Double.NaN : d;
    }

    /** "2315/10", "26" or "26.0"; -1 when it is none. */
    static double number(String v) {
        if (v == null) return -1;
        try {
            int s = v.indexOf('/');
            if (s < 0) return Double.parseDouble(v.trim());
            double over = Double.parseDouble(v.substring(s + 1).trim());
            return over == 0 ? -1 : Double.parseDouble(v.substring(0, s).trim()) / over;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** "2026:12:03 16:05:12" as if in UTC; 0 when it is no date. */
    static long stamp(String v) {
        if (v == null) return 0;
        String[] a = v.trim().split("[^0-9]+");
        if (a.length < 5) return 0;
        try {
            int y = Integer.parseInt(a[0]), mo = Integer.parseInt(a[1]), d = Integer.parseInt(a[2]);
            if (y < 1990 || mo < 1 || mo > 12 || d < 1 || d > 31) return 0;
            java.util.Calendar c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.ROOT);
            c.clear();
            c.set(y, mo - 1, d, Integer.parseInt(a[3]), Integer.parseInt(a[4]), a.length > 5 ? Integer.parseInt(a[5]) : 0);
            return c.getTimeInMillis();
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** "+03:00" in milliseconds; Long.MIN_VALUE when it is none. */
    static long offset(String v) {
        if (v == null) return Long.MIN_VALUE;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([+-])(\\d{1,2}):?(\\d{2})").matcher(v.trim());
        if (v.trim().equals("Z")) return 0;
        if (!m.matches()) return Long.MIN_VALUE;
        long ms = (Integer.parseInt(m.group(2)) * 60L + Integer.parseInt(m.group(3))) * 60_000L;
        return m.group(1).equals("-") ? -ms : ms;
    }

    // ---- the sky at that moment ----

    double[] body(boolean ofMoon) {
        return ofMoon ? Astro.moon(timeMs, youLat, youLon) : Astro.sun(timeMs, youLat, youLon);
    }

    boolean up(boolean ofMoon) { return hasYou() && timeMs > 0 && body(ofMoon)[1] > -1; }

    /** The body the shot is of when nothing was marked: the sun while it is up, else the moon, else the sun gone down. */
    void chooseBody() { moon = !up(false) && up(true); }

    // ---- which way the camera looked ----

    /** A place in the picture in focal lengths from its middle: {right, down}. A lens in full-frame mm is by the diagonal. */
    double[] inLens(double x, double y) {
        double px = lensUsed() / 43.267 * Math.hypot(width, height);
        return new double[]{(x - 0.5) * width / px, (y - 0.5) * height / px};
    }

    static final int NOT_KNOWN = 0, BY_SUN = 1, BY_COMPASS = 2, BY_MAP = 3;

    /** How the way it looked is known: by the body marked in the picture, by the subject on the map, or by the compass. */
    int wayBy() {
        if (hasSun() && hasYou() && timeMs > 0) return BY_SUN;
        if (hasYou() && hasSubject() && subPicked) return BY_MAP;
        return Double.isNaN(compass) ? NOT_KNOWN : BY_COMPASS;
    }

    /** {bearing, tilt} of the camera; the tilt is NaN unless the body was marked. Null: not known. */
    double[] camera() {
        switch (wayBy()) {
            case BY_SUN: {
                double[] at = inLens(sunX, sunY), b = body(moon);
                return aim(at[0], at[1], b[0], b[1]);
            }
            case BY_MAP: {
                double to = Astro.bearing(youLat, youLon, subLat, subLon);
                double off = hasTop() ? Math.toDegrees(Math.atan(inLens(topX, topY)[0])) : 0;
                return new double[]{Astro.norm360(to - off), Double.NaN};
            }
            case BY_COMPASS: return new double[]{compass, Double.NaN};
            default: return null;
        }
    }

    /**
     * The camera's {bearing, tilt} that puts something at bearing {@code az} and height {@code alt} at this place of the
     * picture (in focal lengths, right and down), the picture level.
     */
    static double[] aim(double x, double y, double az, double alt) {
        double n = Math.sqrt(x * x + y * y + 1), up = -y / n, ahead = 1 / n;
        double r = Math.hypot(up, ahead);
        double tilt = Math.asin(Math.max(-1, Math.min(1, Math.sin(Math.toRadians(alt)) / r))) - Math.atan2(up, ahead);
        double deep = ahead * Math.cos(tilt) - up * Math.sin(tilt);
        return new double[]{Astro.norm360(az - Math.toDegrees(Math.atan2(x / n, deep))), Math.toDegrees(tilt)};
    }

    /** {bearing, height} of the subject's top as seen: the height NaN when the tilt is not known. Null: no way known. */
    double[] top() {
        double[] c = camera();
        if (c == null) return null;
        if (!hasTop()) return new double[]{c[0], Double.NaN};
        double[] at = inLens(topX, topY);
        double[] q = FrameMath.unproject(at[0], at[1], c[0], Double.isNaN(c[1]) ? 0 : c[1]);
        return new double[]{q[0], Double.isNaN(c[1]) ? Double.NaN : q[1]};
    }

    /** Which way the subject is sure to be found, degrees either side: the sun is exact, a phone's compass is not. */
    double slack() { return wayBy() == BY_SUN ? 2 : 8; }

    // ---- the subject along that way ----

    static final class Thing {
        final double lat, lon, dist, height;
        final boolean guessed;
        Thing(double lat, double lon, double dist, double height, boolean guessed) {
            this.lat = lat;
            this.lon = lon;
            this.dist = dist;
            this.height = height;
            this.guessed = guessed;
        }
    }

    /**
     * The building this way that is most likely the subject: seen over what stands before it, its top at the height marked in
     * the picture when that is known, else the one that stands highest. Null: nothing that way, or nothing that fits.
     */
    static Thing along(Buildings.Area a, double lat, double lon, double bearing, double topAlt, double slack) {
        if (a == null) return null;
        double pe = a.east(lon), pn = a.north(lat);
        Buildings.B best = null;
        double bestScore = Double.MAX_VALUE, bestD = 0;
        for (double off : new double[]{0, -0.5, 0.5, -1, 1}) {
            double r = Math.toRadians(bearing + off * slack), de = Math.sin(r), dn = Math.cos(r);
            java.util.List<double[]> hits = new java.util.ArrayList<>();
            for (int i = 0; i < a.list.size(); i++) {
                Buildings.B b = a.list.get(i);
                if (b.floats() || Buildings.inside(b, pe, pn)) continue;
                double d = Buildings.rayHit(b, pe, pn, de, dn);
                if (!Double.isNaN(d) && d >= 8) hits.add(new double[]{d, i});
            }
            hits.sort((x, y) -> Double.compare(x[0], y[0]));
            double seen = -90;
            for (double[] h : hits) {
                Buildings.B b = a.list.get((int) h[1]);
                double alt = Buildings.topAlt(b.height, h[0]);
                if (alt <= seen) continue;                      // hidden behind something nearer
                seen = alt;
                double score;
                if (Double.isNaN(topAlt)) score = -alt + Math.abs(off) * 1.5;
                else {
                    double miss = Math.abs(alt - topAlt);
                    if (miss > Math.max(1, Math.abs(topAlt) * (b.guessed ? 0.6 : 0.3))) continue;
                    score = miss * (b.guessed ? 1.5 : 1) + Math.abs(off) * 0.4;
                }
                if (score < bestScore) {
                    bestScore = score;
                    best = b;
                    bestD = h[0];
                }
            }
        }
        if (best == null) return null;
        double e = 0, n = 0;
        for (int i = 0; i < best.e.length; i++) {
            e += best.e[i] / best.e.length;
            n += best.n[i] / best.n.length;
        }
        double[] at = Astro.destination(a.lat, a.lon, Astro.norm360(Math.toDegrees(Math.atan2(e, n))), Math.hypot(e, n));
        return new Thing(at[0], at[1], bestD, best.height, best.guessed);
    }

    /** How tall the subject is by its top in the picture and its distance on the map; 0 when that cannot be said. */
    double heightByPhoto() {
        double[] t = top();
        if (t == null || !hasTop() || !hasSubject() || Double.isNaN(t[1]) || t[1] <= 0) return 0;
        double h = Astro.distance(youLat, youLon, subLat, subLon) * Math.tan(Math.toRadians(t[1])) + FrameMath.EYE;
        return h < 1 || h > 3000 ? 0 : h < 20 ? Math.round(h * 2) / 2.0 : Math.round(h);
    }

    // ---- the shot ----

    /** What is still missing, in the words of what to do; null: nothing. */
    String missing() {
        if (!hasYou()) return "Tap the map where you stood.";
        if (timeMs <= 0) return "Set when you took it.";
        if (!hasSubject()) return "Tap your subject on the map.";
        return null;
    }

    /** The body's place beside the subject as seen, degrees to the right (left: negative). */
    double beside() { return FrameMath.diff(body(moon)[0], Astro.bearing(youLat, youLon, subLat, subLon)); }

    /** The shot this photo is, not saved; framed as the photo is. */
    Trip.Line line() {
        Trip.Line l = new Trip.Line(java.util.UUID.randomUUID().toString(), subName, youLat, youLon, subLat, subLon,
                Math.abs(beside()) > 120 ? 1 : 0);
        l.subjectName = subName;
        l.height = subHeight;
        l.kind = kind(subHeight);
        l.timeMs = timeMs;
        l.moon = moon;
        l.tool = Flow.BUILD;
        l.named = false;
        l.lens = Math.max(FrameMath.FOCAL_MIN, Math.min(FrameMath.FOCAL_MAX, lensUsed()));
        double[] c = camera();
        if (c != null) {
            double pan = FrameMath.diff(c[0], Astro.bearing(youLat, youLon, subLat, subLon));
            if (Math.abs(pan) < 60) l.panDeg = pan;            // farther off, the subject is not in the picture: centred on it
            l.pitch = c[1];
        }
        return l;
    }

    static int kind(double height) { return height >= 80 ? 4 : height >= 15 || height <= 0 ? 3 : 2; }
}
