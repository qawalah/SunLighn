package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * A real photo of each planned landmark (4.11, owner: "I want each shot to show the landmark, from a real picture, but I
 * want the pictures to be somewhat consistent"). Free photos only, from Wikipedia and Wikimedia Commons (no key):
 * <ol>
 *   <li>the landmark's own Wikipedia article (Claude names it, {@code Idea.wiki}): its lead photo;</li>
 *   <li>else a Wikipedia search of the name and the city, kept only when the article stands within 5 km of the landmark;</li>
 *   <li>else a Commons photo taken within 400 m whose name shares a word with the landmark's.</li>
 * </ol>
 * Only photographs (JPEG) are taken: a drawing, a map or a logo is not the landmark. Every photo is made alike: cut to
 * 16:9 (a little above the middle, where a building's top is), toned down and warmed to the same matte grade, so a plan
 * reads as one set. Kept in {@code files/landmarks} with its credit (author and licence, as the licences ask); a search
 * that found nothing is not repeated for a week. Only the landmark's name, the city and the landmark's own place are
 * sent, never where you are.
 */
final class Landmarks {
    private Landmarks() {}

    /** Off in the tests on a computer (no network there), as {@code Heights.enabled}. */
    static boolean enabled = true;

    static final int W = 960, H = 540;
    private static final String UA = "SunWhere/4.11 (https://github.com/qawalah/SunLighn; Android)";
    private static final long NONE_FOR = 7 * 86400000L;

    /** A photo found: where to fetch it and whom to credit. */
    static final class Found {
        final String file, url, credit;
        Found(String file, String url, String credit) {
            this.file = file;
            this.url = url;
            this.credit = credit;
        }
    }

    /** A photo on the phone: the picture and its credit. */
    static final class Photo {
        final Bitmap bitmap;
        final String credit;
        Photo(Bitmap bitmap, String credit) {
            this.bitmap = bitmap;
            this.credit = credit;
        }
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Map<String, Photo> MEMORY = new HashMap<>();
    /** 4.11.1: everyone waiting for a photo under way (two cards of one landmark, or a card rebuilt while it comes). */
    private static final Map<String, List<Consumer<Photo>>> WAITING = new HashMap<>();

    static String key(Planner.Idea i) { return key(i.name, i.lat, i.lon); }

    static String key(String name, double lat, double lon) {
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\p{L}]+", "-");
        if (n.length() > 40) n = n.substring(0, 40);
        return n + "_" + Math.round(lat * 1000) + "_" + Math.round(lon * 1000);
    }

    /** 4.12: the photo kept on the phone for a landmark (a saved shot's subject), or null; reads a file. */
    static Bitmap kept(Context c, String name, double lat, double lon) {
        if (name == null || name.isEmpty()) return null;
        File jpg = new File(new File(c.getFilesDir(), "landmarks"), key(name, lat, lon) + ".jpg");
        return jpg.isFile() ? BitmapFactory.decodeFile(jpg.getPath()) : null;
    }

    /** The photo when it is already here (memory or the phone); null otherwise. Cheap enough for the main thread once read. */
    static Photo now(Context c, Planner.Idea i) {
        String k = key(i);
        synchronized (MEMORY) {
            if (MEMORY.containsKey(k)) return MEMORY.get(k);
        }
        return null;
    }

    /**
     * The photo, read from the phone or found online, on a worker; {@code done} runs on the main thread with the photo, or
     * with null when there is none. Nothing happens offline or with the tests' network off but the null.
     */
    static void get(Context c, Planner.Idea i, String city, Consumer<Photo> done) {
        final Context app = c.getApplicationContext();
        final String k = key(i);
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        synchronized (MEMORY) {
            if (MEMORY.containsKey(k)) {
                Photo ph = MEMORY.get(k);
                main.post(() -> done.accept(ph));
                return;
            }
            List<Consumer<Photo>> w = WAITING.get(k);
            if (w != null) {                          // under way: told with the others when it comes
                w.add(done);
                return;
            }
            w = new ArrayList<>();
            w.add(done);
            WAITING.put(k, w);
        }
        final String name = i.name, wiki = i.wiki;
        final double lat = i.lat, lon = i.lon;
        WORK.execute(() -> {
            Photo ph = null;
            try {
                ph = load(app, k, name, wiki, city, lat, lon);
            } catch (Throwable e) {                   // a photo must never take the plan down
                CrashLog.caught(app, "landmark photo", e instanceof Exception ? (Exception) e : new RuntimeException(e));
            }
            final Photo out = ph;
            final List<Consumer<Photo>> told;
            synchronized (MEMORY) {
                told = WAITING.remove(k);
                if (out != null || !enabled) MEMORY.put(k, out);
            }
            main.post(() -> { if (told != null) for (Consumer<Photo> d : told) d.accept(out); });
        });
    }

    private static Photo load(Context c, String k, String name, String wiki, String city, double lat, double lon) throws Exception {
        File dir = new File(c.getFilesDir(), "landmarks");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File jpg = new File(dir, k + ".jpg"), txt = new File(dir, k + ".txt"), none = new File(dir, k + ".none");
        if (jpg.exists()) {
            Bitmap b = BitmapFactory.decodeFile(jpg.getPath());
            if (b != null) return new Photo(b, txt.exists() ? new String(java.nio.file.Files.readAllBytes(txt.toPath()), StandardCharsets.UTF_8) : "");
        }
        if (!enabled) return null;
        if (none.exists() && System.currentTimeMillis() - none.lastModified() < NONE_FOR) return null;
        Found f = find(name, wiki, city, lat, lon);
        if (f == null) {
            if (online(c)) new FileOutputStream(none).close();   // offline is not "no photo"
            return null;
        }
        byte[] data = fetch(f.url);
        Bitmap raw = data == null ? null : BitmapFactory.decodeByteArray(data, 0, data.length);
        if (raw == null) return null;
        Bitmap out = grade(raw);
        raw.recycle();
        try (OutputStream o = new FileOutputStream(jpg)) {
            out.compress(Bitmap.CompressFormat.JPEG, 86, o);
        }
        try (OutputStream o = new FileOutputStream(txt)) {
            o.write(f.credit.getBytes(StandardCharsets.UTF_8));
        }
        return new Photo(out, f.credit);
    }

    private static boolean online(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo n = cm == null ? null : cm.getActiveNetworkInfo();
            return n != null && n.isConnected();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---- finding it ----

    private static final String WP = "https://en.wikipedia.org/w/api.php?format=json&formatversion=2&action=query";
    private static final String COMMONS = "https://commons.wikimedia.org/w/api.php?format=json&formatversion=2&action=query";

    static Found find(String name, String wiki, String city, double lat, double lon) throws Exception {
        String file = null;
        if (wiki != null && !wiki.isEmpty()) {
            JSONObject o = json(WP + "&prop=pageimages|coordinates&piprop=name&redirects=1&titles=" + enc(wiki));
            if (o != null) file = pickArticle(o, name, lat, lon, false);
        }
        if (file == null) {
            JSONObject o = json(WP + "&generator=search&gsrlimit=5&prop=pageimages|coordinates&piprop=name&redirects=1&gsrsearch="
                    + enc(name + (city == null || city.isEmpty() ? "" : " " + city)));
            if (o != null) file = pickArticle(o, name, lat, lon, true);
        }
        if (file != null) {
            JSONObject o = json(WP + "&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=" + W + "&titles=" + enc("File:" + file));
            Found f = o == null ? null : imageInfo(firstPage(o), file);
            if (f != null) return f;
        }
        JSONObject o = json(COMMONS + "&generator=geosearch&ggsradius=400&ggsnamespace=6&ggslimit=30&ggscoord=" + lat + "%7C" + lon
                + "&prop=imageinfo|coordinates&iiprop=url|extmetadata&iiurlwidth=" + W);
        return o == null ? null : pickCommons(o, name, lat, lon);
    }

    /**
     * The lead photo of the best article: one whose photo is a JPEG and that stands within 5 km of the landmark (an
     * article with no place is taken only when its title shares a word with the name, and for a search only then).
     */
    static String pickArticle(JSONObject o, String name, double lat, double lon, boolean search) {
        JSONArray pages = o.optJSONObject("query") == null ? null : o.optJSONObject("query").optJSONArray("pages");
        if (pages == null) return null;
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < pages.length(); i++) list.add(pages.optJSONObject(i));
        list.sort((a, b) -> Integer.compare(a.optInt("index", 0), b.optInt("index", 0)));
        for (JSONObject p : list) {
            if (p == null || p.optBoolean("missing", false)) continue;
            String img = p.optString("pageimage", "");
            if (!isPhoto(img)) continue;
            JSONArray co = p.optJSONArray("coordinates");
            if (co != null && co.length() > 0) {
                JSONObject c0 = co.optJSONObject(0);
                if (Astro.distance(lat, lon, c0.optDouble("lat"), c0.optDouble("lon")) > 5000) continue;
            } else if (search && !sharesWord(p.optString("title", ""), name)) continue;
            return img;
        }
        return null;
    }

    /** The nearest Commons photo within the radius whose file name shares a word with the landmark's. */
    static Found pickCommons(JSONObject o, String name, double lat, double lon) {
        JSONArray pages = o.optJSONObject("query") == null ? null : o.optJSONObject("query").optJSONArray("pages");
        if (pages == null) return null;
        Found best = null;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < pages.length(); i++) {
            JSONObject p = pages.optJSONObject(i);
            if (p == null) continue;
            String title = p.optString("title", "").replaceFirst("^File:", "");
            if (!isPhoto(title) || !sharesWord(title, name)) continue;
            double d = 0;
            JSONArray co = p.optJSONArray("coordinates");
            if (co != null && co.length() > 0) d = Astro.distance(lat, lon, co.optJSONObject(0).optDouble("lat"), co.optJSONObject(0).optDouble("lon"));
            Found f = imageInfo(p, title);
            if (f != null && d < bestD) {
                best = f;
                bestD = d;
            }
        }
        return best;
    }

    /** The picture's address at our width and its credit: "Photo: Jane Doe · CC BY-SA 4.0 · Wikimedia Commons". */
    static Found imageInfo(JSONObject page, String file) {
        if (page == null) return null;
        JSONArray ii = page.optJSONArray("imageinfo");
        if (ii == null || ii.length() == 0) return null;
        JSONObject info = ii.optJSONObject(0);
        String url = info.optString("thumburl", info.optString("url", ""));
        if (url.isEmpty()) return null;
        JSONObject meta = info.optJSONObject("extmetadata");
        String artist = meta == null ? "" : plain(meta.optJSONObject("Artist") == null ? "" : meta.optJSONObject("Artist").optString("value", ""));
        String licence = meta == null || meta.optJSONObject("LicenseShortName") == null ? "" : meta.optJSONObject("LicenseShortName").optString("value", "");
        StringBuilder b = new StringBuilder("Photo");
        if (!artist.isEmpty()) b.append(": ").append(artist.length() > 40 ? artist.substring(0, 40) + "…" : artist);
        if (!licence.isEmpty()) b.append(" · ").append(licence);
        b.append(" · Wikimedia Commons");
        return new Found(file, url, b.toString());
    }

    /** A photograph, not a drawing, a map or a logo (those are SVG or PNG on Wikimedia). */
    static boolean isPhoto(String file) {
        String f = file == null ? "" : file.toLowerCase(Locale.ROOT);
        return (f.endsWith(".jpg") || f.endsWith(".jpeg")) && !f.contains("map") && !f.contains("logo") && !f.contains("flag");
    }

    /** Do the two share a word of four letters or more (not "the", "park", "tower" alone)? */
    static boolean sharesWord(String a, String b) {
        Set<String> generic = new HashSet<>(java.util.Arrays.asList("park", "tower", "palace", "house", "museum", "mosque",
                "church", "street", "road", "beach", "city", "with", "from", "view", "rocks", "building", "bridge", "garden"));
        Set<String> wa = new HashSet<>();
        for (String w : a.toLowerCase(Locale.ROOT).split("[^\\p{L}0-9]+")) if (w.length() >= 4 && !generic.contains(w)) wa.add(w);
        for (String w : b.toLowerCase(Locale.ROOT).split("[^\\p{L}0-9]+")) if (wa.contains(w)) return true;
        return false;
    }

    private static String plain(String html) {
        return html.replaceAll("<[^>]*>", "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replaceAll("\\s+", " ").trim();
    }

    private static JSONObject firstPage(JSONObject o) {
        JSONArray pages = o.optJSONObject("query") == null ? null : o.optJSONObject("query").optJSONArray("pages");
        return pages == null || pages.length() == 0 ? null : pages.optJSONObject(0);
    }

    private static String enc(String s) throws java.io.UnsupportedEncodingException { return URLEncoder.encode(s, "UTF-8"); }

    private static JSONObject json(String url) {
        byte[] b = fetch(url);
        if (b == null) return null;
        try {
            return new JSONObject(new String(b, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] fetch(String url) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            h.setRequestProperty("User-Agent", UA);
            h.setConnectTimeout(10000);
            h.setReadTimeout(20000);
            if (h.getResponseCode() != 200) return null;
            try (InputStream in = h.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 8 * 1024 * 1024) return null;
                }
                return out.toByteArray();
            }
        } catch (Exception e) {
            return null;
        }
    }

    // ---- making them alike ----

    /** Where the 16:9 cut sits in a picture of w x h: a little above the middle, where a landmark's top usually is. */
    static Rect crop(int w, int h) {
        double want = W / (double) H;
        if (w / (double) h > want) {                     // wider: cut the sides
            int cw = (int) Math.round(h * want);
            int x = (w - cw) / 2;
            return new Rect(x, 0, x + cw, h);
        }
        int ch = (int) Math.round(w / want);
        int y = (int) Math.round((h - ch) * 0.4);
        return new Rect(0, y, w, y + ch);
    }

    /** One grade for every photo: toned down, a little warm, matte (lifted blacks, softer whites). */
    static ColorMatrix gradeMatrix() {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0.72f);
        m.postConcat(new ColorMatrix(new float[]{
                0.90f, 0, 0, 0, 22,
                0, 0.88f, 0, 0, 18,
                0, 0, 0.82f, 0, 14,
                0, 0, 0, 1, 0}));
        return m;
    }

    static Bitmap grade(Bitmap src) {
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(gradeMatrix()));
        cv.drawBitmap(src, crop(src.getWidth(), src.getHeight()), new Rect(0, 0, W, H), paint);
        return out;
    }
}
