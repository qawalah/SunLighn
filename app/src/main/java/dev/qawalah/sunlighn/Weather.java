package dev.qawalah.sunlighn;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 4.22 (owner: "add live weather forecast in the trip plan"): the forecast at a shot's hour, from Open-Meteo (free, no
 * key, the provider of the time zone and the ground's height): the clouds low, middle and high, the chance of rain, the
 * temperature. Up to 16 days ahead; beyond that there is none yet. Fetched again after an hour (live), kept per place
 * (about 5 km) in memory and the cache folder. Settings, Weather: Show / Hide.
 */
final class Weather {
    private Weather() {}

    /** False in the screen tests (no network). */
    static boolean enabled = true;
    /** How far ahead a forecast reaches. */
    static final long REACH = 16 * 86_400_000L;
    private static final long FRESH = 3_600_000L;

    static boolean on(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("weather", true); }

    static void set(Context c, boolean on) {
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putBoolean("weather", on).apply();
    }

    /** One hour of the forecast. Clouds and rain in percent, the temperature in °C, visibility in metres (-1: not known). */
    static final class Hour {
        long timeMs;
        int cloud, low, mid, high, rain, code;
        double temp, visibility = -1;
    }

    /** A place's forecast, hour by hour. */
    static final class Forecast {
        final List<Hour> hours = new ArrayList<>();
        long fetched;

        /** The hour nearest the moment, or null when the moment is outside the forecast. */
        Hour at(long ms) {
            Hour best = null;
            for (Hour h : hours) if (best == null || Math.abs(h.timeMs - ms) < Math.abs(best.timeMs - ms)) best = h;
            return best != null && Math.abs(best.timeMs - ms) <= 90 * 60_000L ? best : null;
        }
    }

    /** What the sky means for a sun or moon shot, in a few words, and whether it helps. */
    static final class Verdict {
        final String words;
        final int kind;           // 1 good, 0 neither, -1 likely spoils it
        Verdict(String words, int kind) {
            this.words = words;
            this.kind = kind;
        }
    }

    static Verdict verdict(Hour h, boolean moon) {
        // 6.43: no percentages, and the temperature with its unit (a bare "9°" beside "4° up" read as another height)
        String t = Math.round(h.temp) + "\u00a0°C";
        if (h.rain >= 50) return new Verdict("Rain likely · " + t, -1);
        if (h.code >= 45 && h.code <= 48 || h.visibility >= 0 && h.visibility < 2000) return new Verdict("Fog or haze · " + t, -1);
        if (h.low >= 70) return new Verdict("Low clouds: the " + (moon ? "moon" : "sun") + " may be hidden · " + t, -1);
        if (h.cloud <= 15) return new Verdict("Clear sky · " + t, 1);
        if (!moon && h.low < 40 && (h.high >= 30 || h.mid >= 30) && h.cloud <= 75)
            return new Verdict("High clouds: they may glow · " + t, 1);
        if (h.cloud >= 85) return new Verdict("Overcast · " + t, -1);
        return new Verdict("Partly cloudy" + (h.rain >= 20 ? ", some rain" : "") + " · " + t, 0);
    }

    /** Open-Meteo's hourly answer (unix times) as a forecast. */
    static Forecast parse(String json) throws org.json.JSONException {
        JSONObject hourly = new JSONObject(json).getJSONObject("hourly");
        JSONArray time = hourly.getJSONArray("time");
        Forecast f = new Forecast();
        for (int k = 0; k < time.length(); k++) {
            Hour h = new Hour();
            h.timeMs = time.getLong(k) * 1000L;
            h.cloud = val(hourly, "cloud_cover", k);
            h.low = val(hourly, "cloud_cover_low", k);
            h.mid = val(hourly, "cloud_cover_mid", k);
            h.high = val(hourly, "cloud_cover_high", k);
            h.rain = val(hourly, "precipitation_probability", k);
            h.code = val(hourly, "weather_code", k);
            JSONArray tt = hourly.optJSONArray("temperature_2m");
            h.temp = tt == null ? 0 : tt.optDouble(k, 0);
            JSONArray vv = hourly.optJSONArray("visibility");
            h.visibility = vv == null || vv.isNull(k) ? -1 : vv.optDouble(k, -1);
            f.hours.add(h);
        }
        return f;
    }

    private static int val(JSONObject o, String name, int k) {
        JSONArray a = o.optJSONArray(name);
        return a == null || a.isNull(k) ? 0 : (int) Math.round(a.optDouble(k, 0));
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Map<String, Forecast> MEMORY = new HashMap<>();
    private static final Map<String, List<Consumer<Forecast>>> WAITING = new HashMap<>();

    static String key(double lat, double lon) {
        return String.format(Locale.US, "%.2f_%.2f", Math.round(lat * 20) / 20.0, Math.round(lon * 20) / 20.0);
    }

    /** The forecast for a place now, when one fresh enough is in memory (cheap: the main thread may ask). */
    static Forecast now(double lat, double lon) {
        synchronized (MEMORY) {
            Forecast f = MEMORY.get(key(lat, lon));
            return f != null && System.currentTimeMillis() - f.fetched < FRESH ? f : null;
        }
    }

    /**
     * The place's forecast on a worker; {@code done} runs on the main thread with it, or with null (no network, the
     * tests, Weather hidden). A fresh one in memory or in the cache folder is used; else it is fetched.
     */
    static void get(Context c, double lat, double lon, Consumer<Forecast> done) {
        Handler main = new Handler(Looper.getMainLooper());
        if (!enabled || !on(c)) {
            main.post(() -> done.accept(null));
            return;
        }
        Forecast have = now(lat, lon);
        if (have != null) {
            main.post(() -> done.accept(have));
            return;
        }
        String k = key(lat, lon);
        synchronized (MEMORY) {
            List<Consumer<Forecast>> w = WAITING.get(k);
            if (w != null) {
                w.add(done);
                return;
            }
            w = new ArrayList<>();
            w.add(done);
            WAITING.put(k, w);
        }
        Context app = c.getApplicationContext();
        WORK.execute(() -> {
            Forecast f = null;
            try {
                f = load(app, k, lat, lon);
            } catch (Throwable ignored) {               // the weather never takes a page down
            }
            final Forecast out = f;
            List<Consumer<Forecast>> told;
            synchronized (MEMORY) {
                told = WAITING.remove(k);
                if (out != null) MEMORY.put(k, out);
            }
            main.post(() -> { if (told != null) for (Consumer<Forecast> d : told) d.accept(out); });
        });
    }

    /**
     * 5.0 (the planner picks the day with the better sky): the place's forecast on the caller's thread (a worker), from
     * memory, the cache folder or the network; null when Weather is hidden, in the tests, or with no answer.
     */
    static Forecast blocking(Context c, double lat, double lon) {
        if (!enabled || !on(c)) return null;
        Forecast have = now(lat, lon);
        if (have != null) return have;
        String k = key(lat, lon);
        try {
            Forecast f = load(c.getApplicationContext(), k, lat, lon);
            synchronized (MEMORY) { MEMORY.put(k, f); }
            return f;
        } catch (Throwable e) {
            return null;
        }
    }

    private static Forecast load(Context c, String k, double lat, double lon) throws Exception {
        java.io.File file = new java.io.File(c.getCacheDir(), "weather-" + k + ".json");
        if (file.isFile() && System.currentTimeMillis() - file.lastModified() < FRESH) {
            Forecast f = parse(new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            f.fetched = file.lastModified();
            return f;
        }
        URL u = new URL(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                + "&hourly=cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,precipitation_probability,"
                + "temperature_2m,weather_code,visibility&timeformat=unixtime&forecast_days=16&timezone=GMT", lat, lon));
        HttpURLConnection h = (HttpURLConnection) u.openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(10000);
        h.setRequestProperty("User-Agent", Places.USER_AGENT);
        String body;
        try (InputStream in = h.getInputStream()) {
            body = Places.read(in);
        }
        Forecast f = parse(body);
        f.fetched = System.currentTimeMillis();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(file)) {
            o.write(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return f;
    }

    /**
     * A one-line note for a shot's card: hidden until the forecast comes, then the sky at its hour in words, green when it
     * helps, red when it likely spoils the shot; "Forecast from Dec 3" when the moment is too far ahead; nothing offline.
     */
    static Ui.Note note(Context c, Ui.Palette p, double lat, double lon, long ms, java.util.TimeZone tz, boolean moon, int soft) {
        Ui.Note n = Ui.note(c, p, Ui.Icon.CLOUD, "");
        n.setVisibility(android.view.View.GONE);
        if (!on(c) || ms < System.currentTimeMillis() - 3_600_000L) return n;
        String far = beyond(c, ms, tz);
        if (far != null) {
            n.setText(far);
            n.color(soft);
            return n;
        }
        get(c, lat, lon, f -> {
            Hour h = f == null ? null : f.at(ms);
            if (h == null) return;
            Verdict v = verdict(h, moon);
            n.setText(v.words);
            n.color(v.kind > 0 ? 0xFF2E9E57 : v.kind < 0 ? p.bad : soft);
            n.setContentDescription("Weather at the shot: " + v.words);
        });
        return n;
    }

    /**
     * The words a shot's card shows for a moment, or null when there is nothing to say: hidden, or (with
     * {@code withReach}) "Forecast from Dec 3" when the moment is beyond the forecast's reach.
     */
    static String beyond(Context c, long ms, java.util.TimeZone tz) {
        long now = System.currentTimeMillis();
        if (ms < now - 3_600_000L || ms <= now + REACH) return null;
        return "Forecast from " + Fmt.dayShort(c, ms - REACH, tz);
    }
}
