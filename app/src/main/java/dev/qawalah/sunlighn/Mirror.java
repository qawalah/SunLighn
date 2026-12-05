package dev.qawalah.sunlighn;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 5.2.0 (owner, 2026-12-05: "make the server store cities generated graphics, and be the server for the satellite layout,
 * for faster connections, and pictures of monuments; fall back is online fetching"). The SunWhere server (server 0.4) as a
 * shared cache in front of three things the phone fetched by itself:
 * <ul>
 *   <li>the <b>Satellite</b> look's tiles ({@code /tiles/sat/z/x/y.jpg}, kept on the server, fetched from MapTiler once);</li>
 *   <li><b>city covers</b> Claude drew on any phone ({@code /api/covers/slug}): a city drawn once is drawn for everyone;</li>
 *   <li><b>landmark photos</b> as the app cuts and grades them, with their credit ({@code /api/landmarks/key}).</li>
 * </ul>
 * The server is asked first; when it is down, slow, or has nothing, the phone fetches online as before, and a cover or photo
 * it made is sent up for the others (only with an account: Settings, Sharing online). Whether the server serves tiles is
 * asked at start and every ten minutes ({@code /api/mirror}); until it answers, tiles come from MapTiler.
 */
final class Mirror {
    private Mirror() {}

    private static final long RECHECK = 10 * 60_000L, AFTER_FAIL = 2 * 60_000L;
    private static volatile long checkedAt, failedAt;
    private static volatile boolean satellite;
    private static volatile boolean checking;
    private static volatile Context app;
    /** Told (on the main thread) when the server starts or stops serving tiles, so the map can take the new address. */
    static volatile Runnable onChange;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** The tests' network switch (the screen tests turn the landmark photos off, and with them this). */
    private static boolean enabled() { return Landmarks.enabled; }

    /** True while the server serves the satellite tiles. */
    static boolean satellite() { return satellite && enabled(); }

    /** A satellite tile's address: the server's while it serves them, else MapTiler's ({@code direct}, a template). */
    static String satTile(String direct, int z, int x, int y) {
        Context c = app;
        String t = satellite() && c != null ? Social.base(c) + "/tiles/sat/{z}/{x}/{y}.jpg" : direct;
        return t.replace("{z}", "" + z).replace("{x}", "" + x).replace("{y}", "" + y);
    }

    /** The template for the 3D map (MapLibre), chosen when the look is applied. */
    static String satTemplate(String direct) {
        Context c = app;
        return satellite() && c != null ? Social.base(c) + "/tiles/sat/{z}/{x}/{y}.jpg" : direct;
    }

    /** Asks the server what it serves, unless asked lately; never on the main thread's time. */
    static void check(Context c) {
        app = c.getApplicationContext();
        long now = System.currentTimeMillis();
        if (!enabled() || checking || now - checkedAt < RECHECK || now - failedAt < AFTER_FAIL) return;
        checking = true;
        Thread t = new Thread(() -> {
            boolean was = satellite, sat = false;
            try {
                Reply r = call(app, "GET", "/api/mirror", null, null, null, 8000);
                if (r.status == 200) {
                    sat = new JSONObject(new String(r.body, StandardCharsets.UTF_8)).optBoolean("satellite", false);
                    checkedAt = System.currentTimeMillis();
                } else failedAt = System.currentTimeMillis();
            } catch (Throwable e) {                  // offline, or the server away: MapTiler as before
                failedAt = System.currentTimeMillis();
            } finally {
                checking = false;
            }
            satellite = sat;
            Runnable r = onChange;
            if (was != sat && r != null) MAIN.post(r);
        }, "mirror");
        t.setDaemon(true);
        t.start();
    }

    /** The server could not be reached: everything goes online by itself until the next check. */
    private static void away() {
        failedAt = System.currentTimeMillis();
        checkedAt = 0;
        boolean was = satellite;
        satellite = false;
        Runnable r = onChange;
        if (was && r != null) MAIN.post(r);
    }

    private static boolean reachable() {
        return enabled() && System.currentTimeMillis() - failedAt >= AFTER_FAIL;
    }

    // ------------------------------------------------------------------ covers (on a worker thread)

    /** The city's cover kept on the server (a PNG, already a banner), or null. */
    static byte[] cover(Context c, String slug) {
        if (!reachable()) return null;
        try {
            Reply r = call(c, "GET", "/api/covers/" + enc(slug), null, null, null, 6000);
            return r.status == 200 && r.body.length > 0 ? r.body : null;
        } catch (IOException e) {
            away();
            return null;
        }
    }

    /** Sends a cover drawn here up for the others (with an account; a cover someone else sent stays theirs). */
    static void putCover(Context c, String slug, byte[] png) {
        String token = Social.token(c);
        if (token.isEmpty() || !reachable()) return;
        try {
            call(c, "PUT", "/api/covers/" + enc(slug), token, png, null, 15000);
        } catch (IOException e) {
            away();
        }
    }

    // ------------------------------------------------------------------ landmark photos (on a worker thread)

    static final class Photo {
        final byte[] jpeg;
        final String credit;
        Photo(byte[] jpeg, String credit) {
            this.jpeg = jpeg;
            this.credit = credit;
        }
    }

    /** The landmark's photo kept on the server, cut and graded, with its credit; or null. */
    static Photo landmark(Context c, String key) {
        if (!reachable()) return null;
        try {
            Reply r = call(c, "GET", "/api/landmarks/" + enc(key), null, null, null, 6000);
            if (r.status != 200 || r.body.length == 0) return null;
            String credit = r.credit == null ? "" : URLDecoder.decode(r.credit, "UTF-8");
            return new Photo(r.body, credit);
        } catch (IOException e) {
            away();
            return null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Sends a photo found here up for the others (with an account; the first one sent is kept). */
    static void putLandmark(Context c, String key, byte[] jpeg, String credit) {
        String token = Social.token(c);
        if (token.isEmpty() || credit == null || credit.isEmpty() || !reachable()) return;
        try {
            call(c, "PUT", "/api/landmarks/" + enc(key), token, jpeg, URLEncoder.encode(credit, "UTF-8"), 15000);
        } catch (IOException e) {
            away();
        }
    }

    // ------------------------------------------------------------------ one request

    private static final class Reply {
        int status;
        byte[] body = new byte[0];
        String credit;
    }

    private static String enc(String s) throws IOException {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private static Reply call(Context c, String method, String path, String token, byte[] body, String credit, int timeout)
            throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(Social.base(c) + path).openConnection();
        h.setRequestMethod(method);
        h.setConnectTimeout(timeout);
        h.setReadTimeout(timeout + 4000);
        h.setRequestProperty("User-Agent", Places.USER_AGENT);
        if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
        if (credit != null) h.setRequestProperty("X-Credit", credit);
        if (body != null) {
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(body.length);
            h.setRequestProperty("Content-Type", "application/octet-stream");
            try (OutputStream o = h.getOutputStream()) {
                o.write(body);
            }
        }
        Reply r = new Reply();
        try {
            r.status = h.getResponseCode();
            r.credit = h.getHeaderField("X-Credit");
            InputStream in = r.status >= 400 ? h.getErrorStream() : h.getInputStream();
            if (in != null) {
                try (InputStream i = in) {
                    ByteArrayOutputStream o = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = i.read(buf)) > 0) o.write(buf, 0, n);
                    r.body = o.toByteArray();
                }
            }
        } finally {
            h.disconnect();
        }
        return r;
    }
}
