package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 6.40 (a guide you liked was gone down the feed): guides kept with the bookmark. Kept whole on this phone, so they open
 * without a network and need no account; with one, they are sent up (the author sees that it was saved) when there is a
 * network and the server knows how.
 */
final class GuideSaves {
    private static final String KEPT = "guide_saves", OUT = "guide_saves_out";
    static final int MOST = 100;

    private GuideSaves() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    /** The guides kept, the newest first. */
    static synchronized List<JSONObject> list(Context c) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString(KEPT, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (JSONException ignored) {
        }
        return out;
    }

    static boolean has(Context c, String id) {
        for (JSONObject g : list(c)) if (g.optString("id").equals(id)) return true;
        return false;
    }

    /** Keeps the guide, or lets it go; {@code trip}: made into a trip (the author sees it as one). */
    static synchronized void set(Context c, JSONObject g, boolean on, boolean trip) {
        String id = g.optString("id");
        List<JSONObject> l = list(c);
        l.removeIf(o -> o.optString("id").equals(id));
        if (on) l.add(0, g);
        while (l.size() > MOST) l.remove(l.size() - 1);
        try {
            JSONObject out = new JSONObject(prefs(c).getString(OUT, "{}")).put(id, on ? (trip ? "trip" : "save") : "drop");
            prefs(c).edit().putString(KEPT, new JSONArray(l).toString()).putString(OUT, out.toString()).apply();
        } catch (JSONException ignored) {
        }
        Social.sync(c, null);
    }

    /** What waits goes up, on this thread. A server that does not know how is asked again tomorrow. */
    static void sync(Context c, String token) throws IOException {
        JSONObject out;
        long today = System.currentTimeMillis() / 86_400_000L;
        try {
            out = new JSONObject(prefs(c).getString(OUT, "{}"));
        } catch (JSONException e) {
            return;
        }
        if (out.length() == 0 || prefs(c).getLong("guide_saves_no", 0) == today) return;
        List<String> ids = new ArrayList<>();
        for (Iterator<String> i = out.keys(); i.hasNext(); ) ids.add(i.next());
        for (String id : ids) {
            String what = out.optString(id);
            byte[] body = what.equals("trip") ? "{\"trip\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8) : null;
            Social.Reply r = Social.call(c, what.equals("drop") ? "DELETE" : "POST", "/api/guides/" + Social.enc(id) + "/save", token,
                    body, body == null ? null : "application/json");
            if (r.status == 401 || r.status == 429 || r.status >= 500) return;
            if (r.status == 404 && !Social.newer(c)) {
                prefs(c).edit().putLong("guide_saves_no", today).apply();
                return;
            }
            synchronized (GuideSaves.class) {
                try {
                    JSONObject now = new JSONObject(prefs(c).getString(OUT, "{}"));
                    if (what.equals(now.optString(id))) now.remove(id);          // changed meanwhile: that goes next
                    prefs(c).edit().putString(OUT, now.toString()).apply();
                } catch (JSONException ignored) {
                }
            }
        }
    }

    /** The account's own list, on a phone that has not all of it. True when something came in. */
    static synchronized boolean merge(Context c, JSONArray account) {
        List<JSONObject> l = list(c);
        JSONObject out;
        try {
            out = new JSONObject(prefs(c).getString(OUT, "{}"));
        } catch (JSONException e) {
            out = new JSONObject();
        }
        boolean more = false;
        for (int i = 0; i < account.length(); i++) {
            JSONObject g = account.optJSONObject(i);
            if (g == null || out.has(g.optString("id"))) continue;
            boolean have = false;
            for (int k = 0; k < l.size(); k++) if (l.get(k).optString("id").equals(g.optString("id"))) {
                l.set(k, g);                                  // as it is now
                have = true;
            }
            if (!have && l.size() < MOST) {
                l.add(g);
                more = true;
            }
        }
        prefs(c).edit().putString(KEPT, new JSONArray(l).toString()).apply();
        return more;
    }

    // ---- the shots made from someone's guide ----

    static synchronized void made(Context c, String lineId, String guide) {
        try {
            prefs(c).edit().putString("from_guide", new JSONObject(prefs(c).getString("from_guide", "{}")).put(lineId, guide).toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    /** The guide a saved shot was planned from, or null. */
    static String from(Context c, String lineId) {
        try {
            return new JSONObject(prefs(c).getString("from_guide", "{}")).optString(lineId, null);
        } catch (JSONException e) {
            return null;
        }
    }
}
