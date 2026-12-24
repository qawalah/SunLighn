package dev.qawalah.sunlighn;

import android.content.Context;
import android.text.format.DateFormat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Words for times, days and distances. Times are always said in the time zone of the place, not the phone. */
final class Fmt {
    private Fmt() {}

    static SimpleDateFormat format(Context c, String skeleton, TimeZone tz) {
        SimpleDateFormat f = new SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton),
                Locale.getDefault());
        f.setTimeZone(tz);
        return f;
    }

    static SimpleDateFormat timeFormat(Context c, TimeZone tz) {
        return format(c, DateFormat.is24HourFormat(c) ? "Hm" : "jm", tz);
    }

    static String time(Context c, long ms, TimeZone tz) {
        return timeFormat(c, tz).format(new Date(ms));
    }

    /** "Today", "Tomorrow" or "Sunday, Nov 22": the weekday in full, so "Sun" never reads as the sun (3.3). */
    static String day(Context c, long ms, TimeZone tz) {
        String near = near(ms, tz);
        return near != null ? near : format(c, far(ms) ? "EEEEMMMdy" : "EEEEMMMd", tz).format(new Date(ms));
    }

    /** 6.41: "Sunday, Nov 22", never "Today": for words read on another day (a shared picture, a message). */
    static String date(Context c, long ms, TimeZone tz) {
        return format(c, far(ms) ? "EEEEMMMdy" : "EEEEMMMd", tz).format(new Date(ms));
    }

    /** 6.41: "Nov 22", never "Today". */
    static String shortDate(Context c, long ms, TimeZone tz) {
        return format(c, far(ms) ? "MMMdy" : "MMMd", tz).format(new Date(ms));
    }

    /** "west", "north-east": the eight points in words, for a sentence (6.39). */
    static String compassWord(double bearing) {
        String[] n = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        return n[(int) Math.round((((bearing % 360) + 360) % 360) / 45) % 8];
    }

    /** "Today", "Tomorrow" or "Nov 22": where a line is short (the viewfinder's headline). */
    static String dayShort(Context c, long ms, TimeZone tz) {
        String near = near(ms, tz);
        return near != null ? near : format(c, far(ms) ? "MMMdy" : "MMMd", tz).format(new Date(ms));
    }

    static String when(Context c, long ms, TimeZone tz) {
        return day(c, ms, tz) + " · " + time(c, ms, tz);
    }

    /** "Monday" for a day with a name to say (not Today, Tomorrow or Yesterday), else "". */
    static String weekday(Context c, long ms, TimeZone tz) {
        if (near(ms, tz) != null) return "";
        Calendar k = Calendar.getInstance(tz);
        k.setTimeInMillis(ms);
        return k.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.getDefault());
    }

    /** "Nov 22 · 4:11 PM". */
    static String whenShort(Context c, long ms, TimeZone tz) {
        return dayShort(c, ms, tz) + " · " + time(c, ms, tz);
    }

    private static String near(long ms, TimeZone tz) {
        Calendar now = Calendar.getInstance(tz), t = Calendar.getInstance(tz);
        t.setTimeInMillis(ms);
        if (sameDay(t, now)) return "Today";
        now.add(Calendar.DAY_OF_YEAR, 1);
        if (sameDay(t, now)) return "Tomorrow";
        now.add(Calendar.DAY_OF_YEAR, -2);
        if (sameDay(t, now)) return "Yesterday";
        return null;
    }

    /** The year only when the day is far off (over 300 days). */
    private static boolean far(long ms) {
        return Math.abs(ms - System.currentTimeMillis()) > 300L * 24 * 3600 * 1000;
    }

    static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    static long midnight(long ms, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** "in 40 min", "in 5 h", "in 3 days"; empty for the past. */
    static String until(long ms, long now) {
        if (ms < now) return "";
        long min = (ms - now) / 60000;
        if (min < 1) return "now";
        if (min < 90) return "in\u00a0" + min + "\u00a0min";
        if (min < 36 * 60) return "in\u00a0" + Math.round(min / 60.0) + "\u00a0h";
        return "in\u00a0" + Math.round(min / 1440.0) + "\u00a0days";
    }

    static String distance(double metres) {
        // 6.40 (audit: "1000 m" beside "1.0 km"): rounded first, then the unit
        long m = metres < 500 ? Math.round(metres) : Math.round(metres / 10) * 10;
        if (m < 1000) return m + " m";
        return String.format(Locale.US, metres < 9950 ? "%.1f km" : "%.0f km", metres / 1000);
    }

    /** "London time" from Europe/London; the phone's own zone needs no name. */
    static String zoneName(TimeZone tz) {
        String id = tz.getID();
        // 6.14 (Ali: "5:36 PM (UTC time)"): a zone with no city ("UTC", "Etc/GMT-3") is said by its short name alone
        if (id.indexOf('/') < 0 || id.startsWith("Etc/"))
            return tz.getDisplayName(tz.inDaylightTime(new java.util.Date()), TimeZone.SHORT, Locale.US);
        int i = id.lastIndexOf('/');
        String city = (i >= 0 ? id.substring(i + 1) : id).replace('_', ' ');
        return city + " time";
    }

    static String height(double m) {
        return m >= 10 ? Math.round(m) + " m" : String.format(Locale.US, "%.1f m", m);
    }

    /**
     * One day in full; a run as "Nov 18 to 20", "Nov 30 to Dec 2", "18 to 20 Nov" where the day comes first, with the
     * year once when far off; "Tomorrow to Nov 20" from today or tomorrow. No weekdays in a run.
     */
    static String days(Context c, long first, long last, TimeZone tz) {
        Calendar a = Calendar.getInstance(tz), b = Calendar.getInstance(tz);
        a.setTimeInMillis(first);
        b.setTimeInMillis(last);
        if (sameDay(a, b)) return day(c, first, tz);
        String near = near(first, tz);
        if (near != null) return near + " to " + dayShort(c, last, tz);
        return range(c, first, last, tz);
    }

    private static String range(Context c, long first, long last, TimeZone tz) {
        Calendar a = Calendar.getInstance(tz), b = Calendar.getInstance(tz);
        a.setTimeInMillis(first);
        b.setTimeInMillis(last);
        b.set(Calendar.HOUR_OF_DAY, 12);        // 6.41 (two blind runs: a 3-day plan said "Dec 28 to 29"): a range ending at midnight loses its last day
        last = b.getTimeInMillis();
        if (a.get(Calendar.YEAR) != b.get(Calendar.YEAR) && !far(last)) {   // 6.41: "Dec 23 to Jan 4", no years
            SimpleDateFormat f = format(c, "MMMd", tz);
            return f.format(new Date(first)) + " to " + f.format(new Date(last));
        }
        int flags = android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_ABBREV_MONTH
                | (far(last) ? android.text.format.DateUtils.FORMAT_SHOW_YEAR : android.text.format.DateUtils.FORMAT_NO_YEAR);
        String r = android.text.format.DateUtils.formatDateRange(c, new java.util.Formatter(new StringBuilder(), Locale.getDefault()),
                first, last, flags, tz.getID()).toString();
        return r.replaceAll("[\\s\\u2009\\u202F\\u00A0]*[\\u2013\\u2014-][\\s\\u2009\\u202F\\u00A0]*", " to ");
    }

    /** 6.41: a trip's days always as dates ("Dec 23 to 25"), never "Today to Dec 25": the plan is read for weeks. */
    static String dates(Context c, long first, long last, TimeZone tz) {
        Calendar a = Calendar.getInstance(tz), b = Calendar.getInstance(tz);
        a.setTimeInMillis(first);
        b.setTimeInMillis(last);
        if (sameDay(a, b)) return format(c, far(first) ? "MMMdy" : "MMMd", tz).format(new Date(first));
        return range(c, first, last, tz);
    }

    /** "16:24 to 16:26" for a run of days whose time drifts, or the one time. */
    static String times(Context c, long first, long last, TimeZone tz) {
        long[] o = byClock(first, last, tz);
        String a = time(c, o[0], tz), b = time(c, o[1], tz);
        return a.equals(b) ? a : a + " to " + b;
    }

    /** The two moments ordered by the time of day they fall at, earliest first (the days do not matter). */
    static long[] byClock(long a, long b, TimeZone tz) {
        long ma = (a + tz.getOffset(a)) % 86400000L, mb = (b + tz.getOffset(b)) % 86400000L;
        return ma <= mb ? new long[]{a, b} : new long[]{b, a};
    }

    /**
     * 4.28.4 (audit: at exactly 6° the card said "Going up" and the edit page "Sunrise"): one rule for every screen, on the
     * height as it is shown (rounded): Sunset / Sunrise at 6° or less, going down / up above.
     */
    static boolean low(double alt) { return alt < 6.5; }        // 6.40: the height itself, so no caller rounds it first

    /** 4.30 (owner: "all recommendations": one answer card): the side of the day, said the same on Your shot, a plan's
     *  card and a trip's card: Sunset / Sunrise (Moonset / Moonrise) when low, else "Sun" or "Moon" (6.43). */
    static String side(boolean moon, boolean rising, double alt) {
        if (low(alt)) return moon ? (rising ? "Moonrise" : "Moonset") : (rising ? "Sunrise" : "Sunset");
        return moon ? "Moon" : "Sun";      // 6.43 ("Sun going down · 1:43 PM" read as a sunset at lunch): the time says which way
    }

    /** 6.44 (a blind run: a card saying only "Sun", beside "Sunrise" and "Sunset"): above 6° its height is what it says, "Sun 9° up". */
    static String sideCard(boolean moon, boolean rising, double alt) {
        return side(moon, rising, alt) + (low(alt) ? "" : " " + up(alt));
    }

    /** 4.30: "2°\u00A0up", or "on the horizon" under half a degree. 6.40 (audit): no "low" or "medium" before the degrees. */
    static String up(double alt) { return alt < 0.5 ? "on the horizon" : Math.round(alt) + "°\u00A0up"; }

    /** 6.40 (audit: Your shot's distance fell off the end of its line): where to stand first, "Distance 209 m \u00b7 Sun 8°\u00A0up". */
    static String standLine(boolean moon, double alt, double lit, double dist) {
        return "Distance " + distance(dist) + " · " + (moon ? "Moon " : "Sun ") + up(alt) + (moon ? " · " + Math.round(lit * 100) + "% lit" : "");
    }

    /**
     * 6.43 (a blind run: "6° off the line" read as a fault): where the body is when it is not behind the subject: "6° to the
     * right of Eiffel Tower"; "" under 1.5°, which nobody sees. diff: its bearing less the line's.
     */
    static String beside(double diff, String of) {
        if (Math.abs(diff) < 1.5) return "";
        return Math.round(Math.abs(diff)) + "° to the " + (diff > 0 ? "right" : "left") + (of == null || of.isEmpty() ? "" : " of " + of);
    }

    /** 6.40: the side of the day under it: "Sunset behind Big Ben", "Moon behind Big Ben" (at: "behind Big Ben", or ""). */
    static String sideLine(boolean moon, boolean rising, double alt, String at) {
        return side(moon, rising, alt) + (at.isEmpty() ? "" : " " + at);
    }

    /**
     * 5.0 (owner: "implement all": heights in plain words): low (golden light, up to 6° as {@link #low}), medium (to 20°),
     * high; the degrees stay beside them, small.
     */
    static String heightWord(double alt) {
        if (alt < 0.5) return "on the horizon";
        if (low(alt)) return "low";
        return Math.round(alt) <= 20 ? "medium" : "high";
    }

    /** 5.0: a range of heights: "Low · 3° to 6°", "Low to medium · 3° to 15°", "Medium · 12°". */
    static String heights(double lo, double hi) {
        String a = heightWord(lo), b = heightWord(hi);
        if (!a.equals(b) && a.equals("on the horizon")) a = "low";   // 6.37: "On the horizon to low" read as two places
        String word = a.equals(b) ? a : a + " to " + b;
        word = Character.toUpperCase(word.charAt(0)) + word.substring(1);
        long l = Math.round(lo), h = Math.round(hi);
        return word + " · " + (l == h ? l + "°" : l + "° to " + h + "°");
    }

    /**
     * 4.30: one shot in one line, the same words everywhere. 6.40 (audit): the distance first, so it is never the part cut:
     * "Distance 452 m \u00b7 Sunset at Big Ben, 2°\u00A0up \u00b7 44% lit"; higher up, "Distance 600 m \u00b7 Going down, 57°\u00A0up"
     * (at: " at Big Ben", or ""; dist 0: not said).
     */
    static String shotLine(boolean moon, boolean rising, double alt, double lit, double dist, String at) {
        String way = low(alt) ? side(moon, rising, alt) : rising ? "Going up" : "Going down";
        return (dist > 0 ? "Distance " + distance(dist) + " · " : "") + way + at + ", " + up(alt)
                + (moon ? " · " + Math.round(lit * 100) + "% lit" : "");
    }
}
