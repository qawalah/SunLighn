package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The time zone of a place. Looked up once per place on Open-Meteo (free, no key) and remembered; until the answer
 * comes, or without a network, the phone's own zone is used.
 */
final class Zones {
    private Zones() {}

    private static String key(double lat, double lon) {
        return "tz_" + Math.round(lat * 5) + "_" + Math.round(lon * 5);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    static boolean known(Context c, double lat, double lon) {
        return prefs(c).contains(key(lat, lon));
    }

    static TimeZone of(Context c, double lat, double lon) {
        String id = prefs(c).getString(key(lat, lon), null);
        return id == null ? TimeZone.getDefault() : TimeZone.getTimeZone(id);
    }

    /** 6.16: a zone already known for a place (the Trip planner's city) kept for a point in it, so its shots say the same. */
    static void remember(Context c, double lat, double lon, TimeZone tz) {
        if (tz == null || known(c, lat, lon)) return;
        prefs(c).edit().putString(key(lat, lon), tz.getID()).apply();
    }

    /** Asks for the zone if it is not known yet; {@code done} runs on the main thread only when a new answer came. */
    static void fetch(Context c, double lat, double lon, Runnable done) {
        if (known(c, lat, lon)) return;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            if (fetchNow(app, lat, lon) != null) new Handler(Looper.getMainLooper()).post(done);
        }).start();
    }

    /**
     * The place's zone on this thread (4.2, the AI planner works on one): the one known, else asked; null without a
     * network (the phone's zone then, as before). Never on the main thread.
     */
    static TimeZone fetchNow(Context c, double lat, double lon) {
        String k = key(lat, lon);
        if (known(c, lat, lon)) return of(c, lat, lon);
        TimeZone got = askOnce(c, k, lat, lon);
        if (got != null || !Covers.online(c)) return got;
        // 6.42 (a blind run: "times are in this phone's time zone", an hour off, for one request that failed): once more
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        return askOnce(c, k, lat, lon);
    }

    /**
     * 6.43 (two blind runs: a plan's times moved by an hour once saved, because the city's zone could not be asked): the zone of
     * a country that keeps one time, from the phone's own table; null for a country with several, or none given.
     */
    static TimeZone ofCountry(String iso) {
        if (iso == null || iso.length() != 2) return null;
        java.util.Set<String> ids = android.icu.util.TimeZone.getAvailableIDs(
                android.icu.util.TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, iso.toUpperCase(Locale.ROOT), null);
        TimeZone one = null;
        long now = System.currentTimeMillis();
        for (String id : ids) {
            TimeZone z = TimeZone.getTimeZone(id);
            if (one == null) one = z;
            else for (long t = now; t < now + 366L * 86_400_000L; t += 15L * 86_400_000L) if (z.getOffset(t) != one.getOffset(t)) return null;
        }
        return one;
    }

    private static TimeZone askOnce(Context c, String k, double lat, double lon) {
        try {
            URL u = new URL(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=is_day&timezone=auto", lat, lon));
            HttpURLConnection h = (HttpURLConnection) u.openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            String id;
            try (InputStream in = h.getInputStream()) {
                id = new JSONObject(Places.read(in)).optString("timezone", "");
            }
            if (id.isEmpty() || "GMT".equals(TimeZone.getTimeZone(id).getID()) && !id.equals("GMT")) return null;
            prefs(c).edit().putString(k, id).apply();
            return TimeZone.getTimeZone(id);
        } catch (Exception ignored) {
            return null;            // No network: the phone's zone stays, and the card says so.
        }
    }
}
