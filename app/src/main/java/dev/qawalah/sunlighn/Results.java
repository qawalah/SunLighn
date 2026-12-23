package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 6.40: "I shot this": your photo under someone's guide. Like everything published it waits on the phone (words in the
 * preferences, the cleaned photo in files/results) and goes up when there is a network.
 */
final class Results {
    private static final String OUT = "results_out";

    private Results() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    private static File file(Context c, String id) { return new File(new File(c.getFilesDir(), "results"), id + ".jpg"); }

    /** Keeps the photo, cleaned of where and when it was taken, and lines it up to go; null when it cannot be read. */
    static String add(Context c, InputStream photo, String guide, int shot, String words) {
        byte[] jpeg = Photos.clean(photo);
        if (jpeg == null) return null;
        String id = UUID.randomUUID().toString().replace("-", "");
        File f = file(c, id);
        //noinspection ResultOfMethodCallIgnored
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(jpeg);
        } catch (IOException e) {
            return null;
        }
        synchronized (Results.class) {
            try {
                JSONArray a = new JSONArray(prefs(c).getString(OUT, "[]"));
                a.put(new JSONObject().put("id", id).put("guide", guide).put("shot", shot).put("words", words)
                        .put("taken", System.currentTimeMillis() / 1000L));
                prefs(c).edit().putString(OUT, a.toString()).apply();
            } catch (JSONException e) {
                return null;
            }
        }
        return id;
    }

    static synchronized boolean waiting(Context c, String id) { return prefs(c).getString(OUT, "[]").contains("\"" + id + "\""); }

    /** It stays, and goes later: not signed in (that is said), too many at once, or the server is not well. */
    private static boolean hold(int status) {
        if (status == 401) Social.lastError = Social.SIGN_IN_AGAIN;
        return status == 401 || status == 429 || status >= 500;
    }

    /** What waits goes up, on this thread. What the server refuses is let go, and why is said ({@link Social#lastError}). */
    static void sync(Context c, String token) throws IOException {
        JSONArray a;
        try {
            a = new JSONArray(prefs(c).getString(OUT, "[]"));
        } catch (JSONException e) {
            return;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            String id = o.optString("id"), path = "/api/results/" + Social.enc(id);
            JSONObject b = new JSONObject();
            try {
                b.put("guide", o.optString("guide")).put("shot", o.optInt("shot", 1)).put("words", o.optString("words")).put("taken", o.optLong("taken"));
            } catch (JSONException ignored) {
            }
            Social.Reply r = Social.call(c, "PUT", path, token, b.toString().getBytes(StandardCharsets.UTF_8), "application/json");
            if (hold(r.status)) return;
            if (r.status < 300) {
                File f = file(c, id);
                byte[] jpeg = new byte[(int) f.length()];
                try (InputStream in = new FileInputStream(f)) {
                    int at = 0;
                    for (int n; at < jpeg.length && (n = in.read(jpeg, at, jpeg.length - at)) > 0; ) at += n;
                } catch (java.io.FileNotFoundException e) {
                    jpeg = null;
                }
                if (jpeg != null) r = Social.call(c, "PUT", path + "/photo", token, jpeg, "image/jpeg");
                if (hold(r.status)) return;
            }
            if (r.status >= 300) Social.refuse(id, r.error("Your photo could not be added. Try again."));
            synchronized (Results.class) {
                try {
                    JSONArray now = new JSONArray(prefs(c).getString(OUT, "[]")), left = new JSONArray();
                    for (int k = 0; k < now.length(); k++) if (!now.getJSONObject(k).optString("id").equals(id)) left.put(now.get(k));
                    prefs(c).edit().putString(OUT, left.toString()).apply();
                } catch (JSONException ignored) {
                }
            }
            //noinspection ResultOfMethodCallIgnored
            file(c, id).delete();
        }
    }
}
