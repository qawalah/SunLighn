package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 5.8 (owner: "I want it to self learn from user planned shots in the future"): what the photographer plans by hand,
 * said to Claude with every new plan so its ideas lean their way. Nothing is trained or sent anywhere else: the shots
 * they saved from the three tools (not the planner's own, which carry its idea), the newest first, as lines of words:
 * the subject, sun or moon, the side of the day, how high, how far, which tool. Shots in the plan's own city come
 * first. Only on this phone, and only in the request to Claude the planner already makes.
 */
final class Taste {
    private Taste() {}

    /** At most this many shots are said. */
    static final int MAX = 12;

    /** The words for Claude, or "" when they have planned nothing by hand yet. */
    static String words(Context c, double lat, double lon) {
        SharedPreferences prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        List<Trip.Line> own = new ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c)) {
            if (l.timeMs <= 0 || l.todo) continue;
            if (prefs.contains("plan_idea_" + l.id)) continue;          // the planner's own shot: not theirs to learn from
            own.add(l);
        }
        return words(own, lat, lon);
    }

    /** The same from a list of shots (tested). */
    static String words(List<Trip.Line> own, double lat, double lon) {
        List<Trip.Line> near = new ArrayList<>(), far = new ArrayList<>();
        for (int k = own.size() - 1; k >= 0; k--) {                     // saved last first
            Trip.Line l = own.get(k);
            (Astro.distance(lat, lon, l.subLat, l.subLon) < 30000 ? near : far).add(l);
        }
        near.addAll(far);
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (Trip.Line l : near) {
            if (n++ >= MAX) break;
            b.append("- ").append(line(l)).append('\n');
        }
        return b.toString();
    }

    /** "Big Ben (building, 96 m), London: sun, sunset, 3°\u00A0up, behind the subject, 450 m away (Find the spot)". */
    static String line(Trip.Line l) {
        double[] at = l.moon ? Astro.moon(l.timeMs, l.subLat, l.subLon) : Astro.sun(l.timeMs, l.subLat, l.subLon);
        double[] later = l.moon ? Astro.moon(l.timeMs + 600000, l.subLat, l.subLon) : Astro.sun(l.timeMs + 600000, l.subLat, l.subLon);
        boolean rising = later[1] > at[1];
        String name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name;
        int kind = Math.max(0, Math.min(Planner.KIND_WORDS.length - 1, l.kind));
        String what = l.tool == Flow.LINE ? "a street's line"
                : Planner.KIND_WORDS[kind] + (l.height > 0 ? String.format(Locale.US, ", %.0f m", l.height) : "");
        String side = (l.moon ? "moon" : "sun") + ", " + (at[1] <= 6.4 ? (l.moon ? (rising ? "moonrise" : "moonset")
                : (rising ? "sunrise" : "sunset")) : (rising ? "going up" : "going down"));
        String tool = l.tool == Flow.LINE ? "Line up a street" : l.tool == Flow.BUILD ? "Build the shot" : "Find the spot";
        return String.format(Locale.US, "%s (%s)%s: %s, %.0f°\u00A0up, %s, %s away (%s)", name, what,
                l.city == null || l.city.isEmpty() ? "" : ", " + l.city, side, Math.max(0, at[1]),
                l.mode == 1 ? "the body behind them" : "the body behind the subject",
                Fmt.distance(Astro.distance(l.youLat, l.youLon, l.subLat, l.subLon)), tool);
    }
}
