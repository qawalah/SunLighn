package dev.qawalah.sunwhere.server;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The pages' words for times, days, distances and light: the app's own (Fmt), in its US English. */
final class Say {
    private Say() {}

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm\u00a0a", Locale.US);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("EEEE, MMM\u00a0d, yyyy", Locale.US);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE, MMM\u00a0d", Locale.US);
    private static final DateTimeFormatter SHORT_YEAR = DateTimeFormatter.ofPattern("MMM\u00a0d, yyyy", Locale.US);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MMM\u00a0d", Locale.US);

    /** "4:12 PM"; with no zone known, "4:12 PM UTC": never a guess. */
    static String time(long ms, ZoneId z) {
        return TIME.format(Instant.ofEpochMilli(ms).atZone(z == null ? ZoneOffset.UTC : z)) + (z == null ? "\u00a0UTC" : "");
    }

    static LocalDate day(long ms, ZoneId z) { return Instant.ofEpochMilli(ms).atZone(z == null ? ZoneOffset.UTC : z).toLocalDate(); }

    static String full(LocalDate d) { return FULL.format(d); }

    /** "Saturday, Nov 28". */
    static String weekday(LocalDate d) { return WEEKDAY.format(d); }

    /** "Dec 29", "Dec 29 to 31", "Dec 29 to Jan 2". */
    static String days(LocalDate a, LocalDate b) {
        return a.equals(b) ? shortDay(a) : shortDay(a) + " to " + (a.getMonth() == b.getMonth() && a.getYear() == b.getYear() ? String.valueOf(b.getDayOfMonth()) : shortDay(b));
    }

    static String dated(LocalDate d) { return SHORT_YEAR.format(d); }

    static String shortDay(LocalDate d) { return SHORT.format(d); }

    /** "Rome time"; null when a zone has no city ("UTC"). */
    static String zone(ZoneId z) {
        if (z == null) return "UTC";
        String id = z.getId();
        int i = id.lastIndexOf('/');
        return i < 0 || id.startsWith("Etc/") ? id.substring(i + 1) : id.substring(i + 1).replace('_', ' ') + " time";
    }

    static String distance(double m) {
        if (m < 1000) {
            long r = m < 500 ? Math.round(m) : Math.round(m / 10) * 10;
            if (r < 1000) return r + "\u00a0m";
        }
        return String.format(Locale.US, m < 10000 ? "%.1f\u00a0km" : "%.0f\u00a0km", m / 1000);
    }

    /** "4° up", "on the horizon", "3° below the horizon". */
    static String up(double alt) {
        long a = Math.round(alt);
        return a > 0 ? a + "° up" : a == 0 ? "on the horizon" : -a + "° below the horizon";
    }

    /** The app's rule: Sunset and Sunrise up to 6°, above it which way the body goes. */
    static String side(boolean moon, double alt, boolean rising) {
        String b = moon ? "Moon" : "Sun";
        if (Math.round(alt) < 0) return rising ? "Before " + b.toLowerCase(Locale.ROOT) + "rise" : "After " + b.toLowerCase(Locale.ROOT) + "set";
        if (Math.round(alt) <= 6) return b + (rising ? "rise" : "set");
        return b + (rising ? " going up" : " going down");
    }

    static String count(int n, String one) { return n + " " + (n == 1 ? one : one + "s"); }

    static String count(int n, String one, String many) { return n + " " + (n == 1 ? one : many); }

    /** "just now", "5 h ago", "3 days ago", then the date. */
    static String ago(long seconds, long now) {
        long d = Math.max(0, now - seconds);
        if (d < 3600) return d < 120 ? "just now" : d / 60 + " min ago";
        if (d < 86400) return d / 3600 + " h ago";
        if (d < 14 * 86400) return count((int) (d / 86400), "day") + " ago";
        return dated(day(seconds * 1000, null));
    }
}
