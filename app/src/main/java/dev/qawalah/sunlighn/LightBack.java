package dev.qawalah.sunlighn;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * 6.40: the light is back at a guide you saved: the evening before, at 18:00, at most once a week, and only for a place
 * within reach of where the phone last was, or on a trip's days near where that trip goes.
 */
final class LightBack {
    static final double REACH_M = 150_000;
    private static final long DAY = 86_400_000L;

    static final class Due {
        long at;                // when it is said
        JSONObject guide;
        Trip.Line shot;         // on the day it works
        double metres;          // from where the phone last was; 0 on a trip
    }

    /** A place to be, between two times: a trip. */
    static final class Stay {
        final double lat, lon;
        final long from, to;
        Stay(double lat, double lon, long from, long to) {
            this.lat = lat;
            this.lon = lon;
            this.from = from;
            this.to = to;
        }
    }

    private LightBack() {}

    static boolean on(Context c) { return Notes.prefs(c).getBoolean("light_on", true); }

    /** The soonest evening from {@code from} on to speak of a saved guide's light, or null. */
    static Due next(List<JSONObject> guides, double[] last, List<Stay> stays, long from) {
        Due best = null;
        for (JSONObject g : guides) {
            for (Trip.Line l : FeedMedia.shots(g)) {
                double d = last == null ? Double.MAX_VALUE : Astro.distance(last[0], last[1], l.subLat, l.subLon);
                Trip.Line n = d <= REACH_M ? NearLight.next(l, eve(from) + 6 * 3_600_000L, from + 9 * DAY) : null;
                double metres = n == null ? 0 : d;
                if (n == null) for (Stay s : stays)
                    if (Astro.distance(s.lat, s.lon, l.subLat, l.subLon) <= REACH_M && s.to > from && s.from < from + 9 * DAY)
                        n = NearLight.next(l, Math.max(s.from, eve(from) + 6 * 3_600_000L), Math.min(s.to, from + 9 * DAY));
                if (n == null) continue;
                long at = eve(n.timeMs - DAY);
                if (at < from) continue;
                if (best == null || at < best.at) {
                    best = new Due();
                    best.at = at;
                    best.guide = g;
                    best.shot = n;
                    best.metres = metres;
                }
            }
        }
        return best;
    }

    /** 18:00 of that day, by the phone. */
    static long eve(long ms) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(ms);
        k.set(Calendar.HOUR_OF_DAY, 18);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    private static Due due(Context c, long from) {
        List<JSONObject> guides = GuideSaves.list(c);
        if (!on(c) || !Notes.may(c) || guides.isEmpty()) return null;
        double[] here = NearLight.lastSeen(c);                 // stays on the phone
        List<Stay> stays = new ArrayList<>();
        for (Trip.TripDef t : Trip.loadTrips(c)) {
            if (t.start + t.days * DAY < from) continue;
            double[] at = NearLight.tripPlace(c, t.id);
            if (at != null) stays.add(new Stay(at[0], at[1], t.start, t.start + t.days * DAY));
        }
        return next(guides.size() > 40 ? guides.subList(0, 40) : guides, here, stays, from);
    }

    static void plan(Context c, long now) {
        long week = Notes.prefs(c).getLong("light_last", 0) + 7 * DAY;
        Due d = due(c, Math.max(now, week));
        Notes.alarm(c, Notes.LIGHT, d == null ? 0 : d.at);
    }

    static void fire(Context c, long now) {
        if (!Notes.may(c) || Notes.toldToday(c, now) || now < Notes.prefs(c).getLong("light_last", 0) + 6 * DAY) return;
        Due d = due(c, eve(now));
        if (d == null || d.at > now + 3_600_000L || now > d.at + 5 * 3_600_000L) return;      // said the same evening, or not at all
        TimeZone tz = Zones.of(c, d.shot.subLat, d.shot.subLon);
        Notes.show(c, Notes.LIGHT, "Tomorrow " + Fmt.time(c, d.shot.timeMs, tz) + ": " + Trip.shownName(d.guide.optString("title")),
                "The " + (d.shot.moon ? "moon" : "sun") + " is back there" + (d.metres > 0 ? ", " + Fmt.distance(d.metres) + " from you." : " on your trip."),
                "guide", d.guide.optString("id"));
        Notes.prefs(c).edit().putLong("light_last", now).apply();
        Notes.told(c, now);
    }
}
