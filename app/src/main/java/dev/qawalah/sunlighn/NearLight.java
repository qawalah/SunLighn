package dev.qawalah.sunlighn;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * 6.40 (Explore was everyone's newest, wherever they were): what Explore opens with, worked out on the phone. The guides on
 * a trip you have coming; else the guides near you, each with the next day its light comes back; else the landmarks near you
 * nobody has made a guide of, with the soonest sunset behind each. The server is only asked for every guide's place, never
 * told where you are. Wikipedia is asked for the landmarks of a square about 11 km wide, once a day.
 */
final class NearLight {
    static final int TRIP = 0, NEAR = 1, FIRST = 2;
    static final double TRIP_KM = 40, NEAR_KM = 100, OWN_M = 400;
    static String wiki = "https://en.wikipedia.org";      // (the tests put a stub here)

    /** One tile: a guide with the day its light is next there, or a landmark with no guide yet. */
    static final class Tile {
        JSONObject guide;           // whole, or null
        String name = "";
        Trip.Line next;             // its shot at the next day it works, or null
        double metres;              // from you; 0 when not known
        Places.Place place;         // a landmark without a guide
    }

    static final class Strip {
        int kind;
        String title = "", words = "";
        final List<Tile> tiles = new ArrayList<>();
    }

    private NearLight() {}

    static boolean mayLocate(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** Where the phone last was, as it already knows (nothing is switched on for it); null when not known or not allowed. */
    static double[] lastKnown(Context c) {
        if (!mayLocate(c)) return null;
        android.location.LocationManager lm = (android.location.LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        android.location.Location best = null;
        try {
            for (String prov : lm.getProviders(true)) {
                android.location.Location l = lm.getLastKnownLocation(prov);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException e) {
            return null;
        }
        return best == null ? null : new double[]{best.getLatitude(), best.getLongitude()};
    }

    /** Keeps where the phone is while the app is open (on this phone only): in the background it may not be asked. */
    static void keep(Context c) {
        double[] at = lastKnown(c);
        android.content.SharedPreferences.Editor e = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit();
        if (at != null) e.putString("near_last", at[0] + "," + at[1]).apply();
        else if (!mayLocate(c)) e.remove("near_last").apply();
    }

    /** Where the phone is, or was when the app was last open; null when not known or no longer allowed. */
    static double[] lastSeen(Context c) {
        if (!mayLocate(c)) return null;
        double[] at = lastKnown(c);
        if (at != null) return at;
        String[] k = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("near_last", "").split(",");
        return k.length == 2 ? new double[]{Double.parseDouble(k[0]), Double.parseDouble(k[1])} : null;
    }

    /** The one strip Explore opens with, or null. On a worker thread. {@code here}: where you are, or null. */
    static Strip find(Context c, double[] here, long now) {
        JSONArray places = places(c);
        if (places == null) return null;
        String me = Social.handle(c);
        for (Trip.TripDef t : Trip.loadTrips(c)) {
            long end = t.start + t.days * 86_400_000L;
            if (end < now) continue;
            double[] at = tripPlace(c, t.id);
            if (at == null) continue;
            Strip s = new Strip();
            s.kind = TRIP;
            s.title = "On your trip";
            s.words = Trip.shownName(t.name) + " · " + Fmt.days(c, t.start, end - 1, TimeZone.getDefault());
            fill(c, s, nearest(places, at[0], at[1], TRIP_KM * 1000, 8), me, Math.max(now, t.start), end, false);
            if (!s.tiles.isEmpty()) return s;
        }
        if (here == null) return null;
        Strip s = new Strip();
        s.kind = NEAR;
        s.title = "Near you";
        s.words = "";                                // 6.41: each card says how far it is
        fill(c, s, nearest(places, here[0], here[1], NEAR_KM * 1000, 8), me, now, now + 14 * 86_400_000L, true);
        if (!s.tiles.isEmpty()) return s;
        s = new Strip();
        s.kind = FIRST;
        s.title = "Be the first near you";
        s.words = "Landmarks with no guide yet.";
        s.tiles.addAll(unclaimed(landmarks(c, here, now), places, here, now));
        return s.tiles.isEmpty() ? null : s;
    }

    private static void fill(Context c, Strip s, List<Object[]> near, String me, long from, long to, boolean say) {
        for (Object[] o : near) {
            JSONObject row = (JSONObject) o[0];
            JSONObject g = row.optJSONObject("guide");
            if (g == null) g = (JSONObject) Social.fetch(c, "/api/guides/" + Social.enc(row.optString("id")));
            if (g == null || g.optString("authorHandle").equals(me) && !me.isEmpty()) continue;
            Tile t = new Tile();
            t.guide = g;
            t.name = Trip.shownName(g.optString("title"));
            if (say) t.metres = (Double) o[1];
            for (Trip.Line l : FeedMedia.shots(g)) {
                Trip.Line n = next(l, from, to);
                if (n != null && (t.next == null || n.timeMs < t.next.timeMs)) t.next = n;
            }
            s.tiles.add(t);
        }
    }

    /** The middle of a trip's own shots, or null when it has none. */
    static double[] tripPlace(Context c, String tripId) {
        double lat = 0, lon = 0;
        int n = 0;
        for (Trip.Line l : Trip.loadLines(c)) {
            if (!tripId.equals(l.trip)) continue;
            lat += l.subLat;
            lon += l.subLon;
            n++;
        }
        return n == 0 ? null : new double[]{lat / n, lon / n};
    }

    /** Every public guide's place: {id, lat, lon, ...}; from a server without them, the newest guides' own shots. */
    private static JSONArray places(Context c) {
        Object all = Social.fetch(c, "/api/places");
        if (all instanceof JSONArray) return (JSONArray) all;
        JSONArray out = new JSONArray();
        JSONObject last = null;
        boolean any = false;
        for (int page = 0; page < 5; page++) {
            Object got = Social.fetch(c, Social.feedPath(true, last));
            if (!(got instanceof JSONArray)) break;
            any = true;
            JSONArray a = (JSONArray) got;
            for (int i = 0; i < a.length(); i++) {
                last = a.optJSONObject(i);
                List<Trip.Line> shots = FeedMedia.shots(last);
                if (shots.isEmpty()) continue;
                try {
                    out.put(new JSONObject().put("id", last.optString("id")).put("lat", shots.get(0).subLat)
                            .put("lon", shots.get(0).subLon).put("guide", last));
                } catch (org.json.JSONException ignored) {
                }
            }
            if (a.length() < 20) break;
        }
        return any ? out : null;
    }

    /** The rows within {@code within} metres, {row, metres}, the nearest first. */
    static List<Object[]> nearest(JSONArray places, double lat, double lon, double within, int most) {
        List<Object[]> out = new ArrayList<>();
        for (int i = 0; i < places.length(); i++) {
            JSONObject o = places.optJSONObject(i);
            if (o == null || !o.has("lat")) continue;
            double d = Astro.distance(lat, lon, o.optDouble("lat"), o.optDouble("lon"));
            if (d <= within) out.add(new Object[]{o, d});
        }
        out.sort((a, b) -> Double.compare((Double) a[1], (Double) b[1]));
        return out.size() > most ? new ArrayList<>(out.subList(0, most)) : out;
    }

    /** The shot on the first day in these days that gives the same picture, or null. */
    static Trip.Line next(Trip.Line l, long from, long to) {
        if (l.timeMs <= 0) return null;
        if (l.timeMs > from && l.timeMs < to) return l;
        try {
            for (Reschedule.Option o : Reschedule.options(l, from, (int) Math.max(1, Math.ceil((to - from) / 86_400_000.0)), 0, 0))
                if (o.timeMs > from && o.timeMs < to) return Reschedule.moved(l, o);
        } catch (RuntimeException ignored) {                // a shot nobody can work out again: no day said
        }
        return null;
    }

    /** Wikipedia's landmarks near you (a day's answer is kept): the square you are in is asked for, not your place. */
    private static List<Places.Place> landmarks(Context c, double[] here, long now) {
        double la = Math.round(here[0] * 10) / 10.0, lo = Math.round(here[1] * 10) / 10.0;
        File f = new File(c.getCacheDir(), "near.json");
        android.content.SharedPreferences prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        String key = la + "," + lo + "," + now / 86_400_000L;
        String json = null;
        try {
            if (key.equals(prefs.getString("near_key", "")) && f.exists())
                try (java.io.InputStream in = new java.io.FileInputStream(f)) {
                    json = Places.read(in);
                }
            if (json == null) {
                java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(wiki
                        + "/w/api.php?action=query&format=json&formatversion=2&generator=geosearch&ggsradius=10000&ggslimit=50"
                        + "&prop=coordinates%7Cdescription&colimit=50&ggscoord=" + la + "%7C" + lo).openConnection();
                h.setRequestProperty("User-Agent", Places.USER_AGENT);
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                try (java.io.InputStream in = h.getInputStream()) {
                    json = Places.read(in);
                }
                try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                }
                prefs.edit().putString("near_key", key).apply();
            }
            return Places.parseWiki(json);
        } catch (java.io.IOException | org.json.JSONException e) {
            return new ArrayList<>();
        }
    }

    /** Up to three landmarks no guide is about, the nearest first, each with its soonest sunset in two weeks. */
    static List<Tile> unclaimed(List<Places.Place> marks, JSONArray guides, double[] here, long now) {
        List<Places.Place> list = new ArrayList<>();
        for (Places.Place pl : marks)                           // things that stand up: a building, a tower, a peak
            if (pl.kind >= 3 && Astro.distance(here[0], here[1], pl.lat, pl.lon) < 15_000
                    && nearest(guides, pl.lat, pl.lon, OWN_M * 2.5, 1).isEmpty()) list.add(pl);      // (a guide's place is rounded to about 1 km)
        list.sort((a, b) -> Double.compare(Astro.distance(here[0], here[1], a.lat, a.lon), Astro.distance(here[0], here[1], b.lat, b.lon)));
        List<Tile> out = new ArrayList<>();
        for (Places.Place pl : list) {
            double height = pl.height > 0 ? pl.height : FrameMath.KIND_HEIGHTS[pl.kind];
            double dist = Math.max(100, Math.min(1500, Spots.distanceFor(Spots.ON_TOP, height, 5)));
            List<Spots.Spot> found = Spots.find(false, pl.lat, pl.lon, 5, dist, false, false, now, 14, 0);
            if (found.isEmpty()) continue;
            Spots.Spot s = found.get(0);
            Tile t = new Tile();
            t.name = pl.name;
            t.place = pl;
            t.metres = dist;
            t.next = new Trip.Line("", pl.name, s.lat, s.lon, pl.lat, pl.lon, 0);
            t.next.timeMs = s.timeMs;
            t.next.kind = pl.kind;
            t.next.subjectName = pl.name;
            out.add(t);
            if (out.size() == 3) break;
        }
        return out;
    }
}
