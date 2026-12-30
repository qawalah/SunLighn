package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The ground's height above the sea, where you stand and where the subject stands. Asked of Open-Meteo's elevation
 * service (free, no key, a 90 m terrain model: the ground, not buildings), up to 100 points in one request, and
 * remembered per spot of about 11 m. Without a network, or until the answer comes, the ground is taken as level.
 */
final class Heights {
    private Heights() {}

    /** Off in the screen tests, so they do not depend on the network. */
    static boolean enabled = true;

    private static final Set<String> ASKING = new HashSet<>();

    private static String key(double lat, double lon) {
        return "el_" + Math.round(lat * 1e4) + "_" + Math.round(lon * 1e4);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    /** The ground's height at a point in metres, or NaN when it is not known (yet). */
    static double of(Context c, double lat, double lon) {
        String k = key(lat, lon);
        SharedPreferences p = prefs(c);
        return p.contains(k) ? p.getFloat(k, 0) : Double.NaN;
    }

    static boolean known(Context c, double lat, double lon) {
        return prefs(c).contains(key(lat, lon));
    }

    /**
     * How much higher the subject's foot is than your eye, in metres: the two grounds, less your eye height. With
     * either ground unknown both are taken as level, so it is minus the eye height.
     */
    static double rise(Context c, double youLat, double youLon, double subLat, double subLon) {
        double you = of(c, youLat, youLon), sub = of(c, subLat, subLon);
        if (Double.isNaN(you) || Double.isNaN(sub) || near(youLat, youLon, subLat, subLon)) return -FrameMath.EYE;
        return FrameMath.rise(sub, you);
    }

    /**
     * 6.58 (owner: "when I changed it to peak … it looked like shit cuz it was above sea level from point of standing"):
     * the terrain model at a peak's point is its top, so a peak's height is how far its foot lies below that, never added
     * on top of it. {@code peakHeight} > 0: the subject is a peak of that height; its top stands on the summit's ground.
     */
    static double rise(Context c, double youLat, double youLon, double subLat, double subLon, double peakHeight) {
        if (!(peakHeight > 0)) return rise(c, youLat, youLon, subLat, subLon);
        double you = of(c, youLat, youLon), sub = of(c, subLat, subLon);
        if (Double.isNaN(you) || Double.isNaN(sub)) return -FrameMath.EYE;       // the foot on your level until known
        return peakRise(sub, you, peakHeight);
    }

    /** A peak's foot from your eye: its top on the summit's ground, its foot its height below. */
    static double peakRise(double summit, double you, double peakHeight) {
        return summit - you - FrameMath.EYE - peakHeight;
    }

    /** Remembers a ground height known from elsewhere (a peak's mapped elevation, sharper than the 90 m model). */
    static void remember(Context c, double lat, double lon, double metres) {
        if (metres > -500 && metres < 9000) prefs(c).edit().putFloat(key(lat, lon), (float) metres).apply();
    }

    /** The points round a summit its height is read against: 12 ways, 1.5 km and 3 km out. */
    static double[][] ring(double lat, double lon) {
        double[] la = new double[25], lo = new double[25];
        la[0] = lat;
        lo[0] = lon;
        int n = 1;
        for (double d : new double[]{1500, 3000})
            for (int b = 0; b < 360; b += 30) {
                double[] q = Astro.destination(lat, lon, b, d);
                la[n] = q[0];
                lo[n++] = q[1];
            }
        return new double[][]{la, lo};
    }

    /**
     * How tall a peak stands over the land round it (6.58): its top less the lower half of the ground 1.5 and 3 km out
     * (the valleys it rises from, not the one lowest gully); NaN when the heights are not known.
     */
    static double prominence(double summit, double[] round) {
        if (Double.isNaN(summit) || round.length == 0) return Double.NaN;
        double[] r = round.clone();
        java.util.Arrays.sort(r);
        int half = Math.max(1, r.length / 2);
        double sum = 0;
        for (int i = 0; i < half; i++) sum += r[i];
        return summit - sum / half;
    }

    /** The same, read from the terrain model (asked if needed; waits: call it off the main thread). */
    static double prominence(Context c, double lat, double lon) {
        double[][] q = ring(lat, lon);
        fetchNow(c, q[0], q[1]);
        double summit = of(c, lat, lon);
        List<Double> round = new ArrayList<>();
        for (int i = 1; i < q[0].length; i++) {
            double h = of(c, q[0][i], q[1][i]);
            if (!Double.isNaN(h)) round.add(h);
        }
        if (round.size() < 6) return Double.NaN;
        double[] r = new double[round.size()];
        for (int i = 0; i < r.length; i++) r[i] = round.get(i);
        return prominence(summit, r);
    }

    /** The two grounds' difference (subject minus you), or NaN when not known (or too close to tell). */
    static double difference(Context c, double youLat, double youLon, double subLat, double subLon) {
        if (near(youLat, youLon, subLat, subLon)) return Double.NaN;
        return of(c, subLat, subLon) - of(c, youLat, youLon);
    }

    /**
     * Closer than this, the two grounds are taken as level (3.12.1, owner: "why is the building under the horizon?").
     * The model's cells are 90 m and it is a surface model: in a town a cell can hold a roof, so two points a few cells
     * apart can differ by a building's height that is not ground at all.
     */
    static final double LEVEL_WITHIN = 300;

    static boolean near(double aLat, double aLon, double bLat, double bLon) {
        return Astro.distance(aLat, aLon, bLat, bLon) < LEVEL_WITHIN;
    }

    /** Asks for the points not known yet, in the background; {@code done} runs on the main thread if any came. */
    static void fetch(Context c, double[] lats, double[] lons, Runnable done) {
        if (!enabled) return;
        final Context app = c.getApplicationContext();
        List<double[]> want = unknown(app, lats, lons);
        if (want.isEmpty()) return;
        synchronized (ASKING) {
            for (int i = want.size() - 1; i >= 0; i--) {
                if (!ASKING.add(key(want.get(i)[0], want.get(i)[1]))) want.remove(i);
            }
        }
        if (want.isEmpty()) return;
        new Thread(() -> {
            boolean got = ask(app, want);
            synchronized (ASKING) { for (double[] q : want) ASKING.remove(key(q[0], q[1])); }
            if (got && done != null) new Handler(Looper.getMainLooper()).post(done);
        }).start();
    }

    /** The same, waiting for the answer: for work that already runs on a background thread. */
    static void fetchNow(Context c, double[] lats, double[] lons) {
        if (!enabled) return;
        List<double[]> want = unknown(c.getApplicationContext(), lats, lons);
        if (!want.isEmpty()) ask(c.getApplicationContext(), want);
    }

    private static List<double[]> unknown(Context c, double[] lats, double[] lons) {
        List<double[]> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < lats.length; i++) {
            String k = key(lats[i], lons[i]);
            if (!known(c, lats[i], lons[i]) && seen.add(k)) out.add(new double[]{lats[i], lons[i]});
        }
        return out;
    }

    /** One request per 100 points. True if any height came back. */
    private static boolean ask(Context c, List<double[]> points) {
        boolean got = false;
        for (int from = 0; from < points.size(); from += 100) {
            List<double[]> part = points.subList(from, Math.min(points.size(), from + 100));
            StringBuilder la = new StringBuilder(), lo = new StringBuilder();
            for (double[] q : part) {
                if (la.length() > 0) { la.append(','); lo.append(','); }
                la.append(String.format(Locale.US, "%.5f", q[0]));
                lo.append(String.format(Locale.US, "%.5f", q[1]));
            }
            try {
                HttpURLConnection h = (HttpURLConnection) new URL("https://api.open-meteo.com/v1/elevation?latitude="
                        + la + "&longitude=" + lo).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                JSONArray e;
                try (InputStream in = h.getInputStream()) {
                    e = new JSONObject(Places.read(in)).optJSONArray("elevation");
                }
                if (e == null || e.length() != part.size()) continue;
                SharedPreferences.Editor ed = prefs(c).edit();
                for (int i = 0; i < part.size(); i++) {
                    double m = e.optDouble(i, Double.NaN);
                    if (Double.isNaN(m) || m < -500 || m > 9000) continue;   // the sea answers 0; nonsense is skipped
                    ed.putFloat(key(part.get(i)[0], part.get(i)[1]), (float) m);
                    got = true;
                }
                ed.apply();
            } catch (Exception ignored) {
                // No network: the ground stays level, and Your shot does not claim otherwise.
            }
        }
        return got;
    }
}
