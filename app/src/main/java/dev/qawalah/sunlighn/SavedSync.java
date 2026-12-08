package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The saved shots and trips kept in the account too (5.18, server 0.5; owner, 2026-12-08: "Does my shots save to my
 * account?" "Do it"). Each shot and trip carries the time it last changed ({@code u}); a shot or trip removed leaves its
 * id and the time in {@code saved_gone}, so a removal reaches the other phones instead of coming back from them. Each
 * pass of the outbox brings the account's copy down, merges it with this phone's (the newer of the two wins, a removal
 * newer than a change wins), keeps the result here and puts it back. Offline first: nothing waits for the network.
 * Not in it: the photos, the city covers, the reminders (each phone sets its own).
 */
final class SavedSync {
    private SavedSync() {}

    static final String LINES = "trip_lines", TRIPS = "trips", GONE = "saved_gone", DIRTY = "saved_dirty";
    /** Removals older than this are forgotten (a phone away longer than that could bring a removed shot back). */
    static final long KEEP_GONE = 400L * 86_400_000L;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    /**
     * Called with what is about to be written under {@code key}: each item that changed (or is new) gets the time now,
     * an unchanged one keeps its time, and an id that is no longer there is written down as removed. Returns the array to
     * write; marks the account's copy out of date when anything changed.
     */
    static JSONArray stamp(Context c, String key, JSONArray fresh) {
        SharedPreferences sp = prefs(c);
        long now = System.currentTimeMillis();
        Map<String, JSONObject> old = byId(parse(sp.getString(key, "[]")));
        boolean changed = false;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < fresh.length(); i++) {
            JSONObject o = fresh.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id");
            seen.add(id);
            JSONObject was = old.get(id);
            long u = was == null ? 0 : was.optLong("u", 0);
            if (was == null || !same(was, o)) { u = now; changed = true; }
            try {
                if (u > 0) o.put("u", u);
            } catch (JSONException ignored) {
            }
        }
        JSONObject gone = obj(sp.getString(GONE, "{}"));
        for (String id : old.keySet()) {
            if (seen.contains(id)) continue;
            try {
                gone.put(id, now);
            } catch (JSONException ignored) {
            }
            changed = true;
        }
        if (changed) sp.edit().putString(GONE, gone.toString()).putBoolean(DIRTY, true).apply();
        return fresh;
    }

    /** One pass: bring the account's copy down, merge, keep, put back. True when this phone's shots or trips changed. */
    static boolean sync(Context c, String token) throws java.io.IOException {
        SharedPreferences sp = prefs(c);
        Social.Reply r = Social.call(c, "GET", "/api/me/saved", token, null, null);
        if (r.status == 404) return false;                                  // an older server: nothing to keep it in yet
        if (r.status != 200) return false;
        String linesWas = sp.getString(LINES, "[]"), tripsWas = sp.getString(TRIPS, "[]"), goneWas = sp.getString(GONE, "{}");
        JSONObject local = doc(parse(linesWas), parse(tripsWas), obj(goneWas));
        JSONObject server = obj(r.text());
        JSONObject merged = merge(local, server, System.currentTimeMillis());
        boolean here = !signature(merged).equals(signature(local));
        if (here) {
            synchronized (SavedSync.class) {
                // Saved meanwhile on this phone: keep what it saved, merge again on the next pass.
                if (!linesWas.equals(sp.getString(LINES, "[]")) || !tripsWas.equals(sp.getString(TRIPS, "[]"))) {
                    sp.edit().putBoolean(DIRTY, true).apply();
                    return false;
                }
                sp.edit().putString(LINES, merged.optJSONArray("lines").toString())
                        .putString(TRIPS, merged.optJSONArray("trips").toString())
                        .putString(GONE, merged.optJSONObject("gone").toString()).commit();
            }
        }
        if (!signature(merged).equals(signature(server)) || sp.getBoolean(DIRTY, false)) {
            Social.Reply p = Social.call(c, "PUT", "/api/me/saved", token,
                    merged.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), "application/json");
            if (p.status >= 200 && p.status < 300) sp.edit().putBoolean(DIRTY, false).apply();
        } else sp.edit().putBoolean(DIRTY, false).apply();
        return here;
    }

    /**
     * Two copies made one: every id in either, the newer by {@code u} (this phone's on a tie), in this phone's order with
     * the account's new ones after; a removal at or after an item's time removes it. Removals older than {@link #KEEP_GONE}
     * are forgotten.
     */
    static JSONObject merge(JSONObject local, JSONObject server, long now) {
        JSONObject gone = new JSONObject();
        for (JSONObject g : new JSONObject[]{local.optJSONObject("gone"), server.optJSONObject("gone")}) {
            if (g == null) continue;
            for (Iterator<String> it = g.keys(); it.hasNext(); ) {
                String id = it.next();
                long t = g.optLong(id, 0);
                if (now - t > KEEP_GONE) continue;
                try {
                    if (t > gone.optLong(id, 0)) gone.put(id, t);
                } catch (JSONException ignored) {
                }
            }
        }
        return doc(mergeList(local.optJSONArray("lines"), server.optJSONArray("lines"), gone),
                mergeList(local.optJSONArray("trips"), server.optJSONArray("trips"), gone), gone);
    }

    private static JSONArray mergeList(JSONArray mine, JSONArray theirs, JSONObject gone) {
        Map<String, JSONObject> other = byId(theirs == null ? new JSONArray() : theirs);
        Map<String, JSONObject> out = new LinkedHashMap<>();
        JSONArray a = mine == null ? new JSONArray() : mine;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            JSONObject t = other.get(o.optString("id"));
            out.put(o.optString("id"), t != null && t.optLong("u", 0) > o.optLong("u", 0) ? t : o);
        }
        for (Map.Entry<String, JSONObject> e : other.entrySet()) if (!out.containsKey(e.getKey())) out.put(e.getKey(), e.getValue());
        JSONArray res = new JSONArray();
        for (Map.Entry<String, JSONObject> e : out.entrySet()) {
            long removed = gone.optLong(e.getKey(), -1);
            if (removed >= 0 && removed >= e.getValue().optLong("u", 0)) continue;
            res.put(e.getValue());
        }
        return res;
    }

    /** What decides whether two copies differ: the ids, their times and order, and the removals. */
    static String signature(JSONObject d) {
        StringBuilder b = new StringBuilder();
        for (String k : new String[]{"lines", "trips"}) {
            JSONArray a = d.optJSONArray(k);
            b.append(k).append(':');
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) b.append(o.optString("id")).append('@').append(o.optLong("u", 0)).append(',');
            }
            b.append(';');
        }
        JSONObject g = d.optJSONObject("gone");
        java.util.TreeMap<String, Long> sorted = new java.util.TreeMap<>();
        if (g != null) for (Iterator<String> it = g.keys(); it.hasNext(); ) { String id = it.next(); sorted.put(id, g.optLong(id)); }
        return b.append(sorted).toString();
    }

    private static boolean same(JSONObject a, JSONObject b) {
        return strip(a).equals(strip(b));
    }

    private static String strip(JSONObject raw) {
        JSONObject o;                                          // as written and read back: 0.0 and 0 are the same
        try {
            o = new JSONObject(raw.toString());
        } catch (JSONException e) {
            o = raw;
        }
        java.util.TreeMap<String, String> m = new java.util.TreeMap<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            if (!k.equals("u")) m.put(k, String.valueOf(o.opt(k)));
        }
        return m.toString();
    }

    private static JSONObject doc(JSONArray lines, JSONArray trips, JSONObject gone) {
        try {
            return new JSONObject().put("lines", lines).put("trips", trips).put("gone", gone);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, JSONObject> byId(JSONArray a) {
        Map<String, JSONObject> m = new HashMap<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) m.put(o.optString("id"), o);
        }
        return m;
    }

    private static JSONArray parse(String s) {
        try {
            return new JSONArray(s);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static JSONObject obj(String s) {
        try {
            return new JSONObject(s);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }
}
