package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * 5.12 (owner: "it should be more clear to set dates limits in manual planning"): the days Find the spot and Build the
 * shot look in, each its own setting, said where it is chosen: the next 2 or 6 weeks, the coming year, a trip's days, or
 * days of your own. Kept as "w2", "w6", "" (the year), "trip:ID" or "dates:START:DAYS".
 */
final class Window {
    private Window() {}

    static final String FIND = "days_find", BUILD = "days_build";   // each tool its own, as before: the year, 6 weeks
    static final int MAX_DAYS = 366;

    static String get(Context c, String key) { return prefs(c).getString(key, key.equals(BUILD) ? "w6" : ""); }

    static void set(Context c, String key, String v) { prefs(c).edit().putString(key, v).apply(); }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    /** {from, days, end}: the days looked in, from now on; days 0 when they are all past. */
    static long[] of(Context c, String v, long now) {
        long end;
        long start;
        if (v.startsWith("trip:")) {
            Trip.TripDef t = trip(c, v.substring(5));
            if (t == null) return of(c, "w6", now);
            start = t.start;
            end = t.start + t.days * Spots.DAY;
        } else if (v.startsWith("dates:")) {
            String[] a = v.split(":");
            try {
                start = Long.parseLong(a[1]);
                end = start + Integer.parseInt(a[2]) * Spots.DAY;
            } catch (RuntimeException e) {
                return of(c, "w6", now);
            }
        } else {
            int n = v.equals("w2") ? 14 : v.equals("w6") ? 42 : 366;
            return new long[]{now, n, now + n * Spots.DAY};
        }
        long from = Math.max(start, now);
        if (end <= from) return new long[]{from, 0, end};
        return new long[]{from, Math.min(MAX_DAYS, (end - from + Spots.DAY - 1) / Spots.DAY), end};
    }

    static Trip.TripDef trip(Context c, String id) {
        for (Trip.TripDef t : Trip.loadTrips(c)) if (t.id.equals(id)) return t;
        return null;
    }

    /** The choice in words: "Next 6 weeks", "Casablanca, Jan 1 to 5", "Jan 3 to 9". */
    static String label(Context c, String v, TimeZone tz) {
        if (v.equals("w2")) return "Next 2 weeks";
        if (v.equals("w6")) return "Next 6 weeks";
        if (v.startsWith("trip:")) {
            Trip.TripDef t = trip(c, v.substring(5));
            if (t != null) return t.name + " · " + Fmt.days(c, t.start, t.start + (t.days - 1) * Spots.DAY, tz);
        }
        if (v.startsWith("dates:")) {
            long[] w = of(c, v, 0);
            return Fmt.days(c, w[0], w[2] - Spots.DAY, tz);
        }
        return "The coming year";
    }

    /** The list a Days dropdown offers: the three spans, each trip not yet over, the dates chosen, Pick the days…. */
    static List<String> values(Context c, String current) {
        List<String> out = new ArrayList<>();
        out.add("w2");
        out.add("w6");
        out.add("");
        long now = System.currentTimeMillis();
        for (Trip.TripDef t : Trip.loadTrips(c)) if (t.start + t.days * Spots.DAY > now) out.add("trip:" + t.id);
        if (current.startsWith("dates:")) out.add(current);
        return out;
    }

    static final String PICK = "Pick the days…";

    /** The Days dropdown: a pick is kept and {@code changed} runs; Pick the days… asks the first day, then the last. */
    static android.widget.LinearLayout dropdown(Context c, Ui.Palette p, String key, TimeZone tz, Runnable changed) {
        String cur = get(c, key);
        List<String> vals = values(c, cur);
        if (!vals.contains(cur)) vals.add(cur);
        String[] names = new String[vals.size() + 1];
        for (int i = 0; i < vals.size(); i++) names[i] = label(c, vals.get(i), tz);
        names[vals.size()] = PICK;
        android.widget.LinearLayout d = Ui.dropdown(c, p, "Days", names, vals.indexOf(cur), k -> {
            if (k < vals.size()) {
                set(c, key, vals.get(k));
                changed.run();
            } else pickDays(c, key, tz, changed);
        });
        return d;
    }

    private static void pickDays(Context c, String key, TimeZone tz, Runnable changed) {
        java.util.Calendar k = java.util.Calendar.getInstance(tz);
        long today = Planner.midnight(System.currentTimeMillis(), tz);
        k.setTimeInMillis(today);
        android.app.DatePickerDialog first = new android.app.DatePickerDialog(c, (v, y, mo, dd) -> {
            java.util.Calendar a = java.util.Calendar.getInstance(tz);
            a.clear();
            a.set(y, mo, dd, 0, 0, 0);
            long start = a.getTimeInMillis();
            android.app.DatePickerDialog last = new android.app.DatePickerDialog(c, (v2, y2, mo2, dd2) -> {
                java.util.Calendar b = java.util.Calendar.getInstance(tz);
                b.clear();
                b.set(y2, mo2, dd2, 0, 0, 0);
                int n = (int) Math.max(1, Math.round((b.getTimeInMillis() - start) / (double) Spots.DAY) + 1);
                set(c, key, "dates:" + start + ":" + Math.min(MAX_DAYS, n));
                changed.run();
            }, y, mo, dd);
            last.getDatePicker().setMinDate(start);
            last.getDatePicker().setMaxDate(start + (MAX_DAYS - 1) * Spots.DAY);
            last.setTitle("The last day");
            last.show();
        }, k.get(java.util.Calendar.YEAR), k.get(java.util.Calendar.MONTH), k.get(java.util.Calendar.DAY_OF_MONTH));
        first.getDatePicker().setMinDate(today);
        first.setTitle("The first day");
        first.show();
    }
}
