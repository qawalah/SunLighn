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
import java.util.regex.Pattern;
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

    private static final android.util.LruCache<String, Bitmap> THUMBS = new android.util.LruCache<>(48);

    /**
     * 6.27 (audit: Saved decoded each row's whole photo on the main thread at every rebuild): a small copy of the kept
     * photo (a quarter of its size), read once and kept in memory; null when there is none.
     */
    static Bitmap keptThumb(Context c, String name, double lat, double lon) {
        if (name == null || name.isEmpty()) return null;
        String k = key(name, lat, lon);
        Bitmap b = THUMBS.get(k);
        if (b != null) return b;
        File jpg = new File(new File(c.getFilesDir(), "landmarks"), k + ".jpg");
        if (!jpg.isFile()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 4;
        b = BitmapFactory.decodeFile(jpg.getPath(), o);
        if (b != null) THUMBS.put(k, b);
        return b;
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

    /**
     * 5.20 (owner, of the feed's pictures: "the pictures pulled are shit"): a landmark's photo for People's feed, only
     * from a Wikipedia article whose title names it and that stands near it (its lead picture is curated); never a
     * Commons file found by place or by words, which can be any photo taken there (a cloudy sky). Kept apart from the
     * planner's photos. {@code done} runs on the main thread, with null when there is none.
     */
    static void strict(Context c, String name, String city, double lat, double lon, Consumer<Photo> done) {
        final Context app = c.getApplicationContext();
        final String k = "s_" + key(name, lat, lon);
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        synchronized (MEMORY) {
            if (MEMORY.containsKey(k)) {
                Photo ph = MEMORY.get(k);
                main.post(() -> done.accept(ph));
                return;
            }
            List<Consumer<Photo>> w = WAITING.get(k);
            if (w != null) {
                w.add(done);
                return;
            }
            w = new ArrayList<>();
            w.add(done);
            WAITING.put(k, w);
        }
        WORK.execute(() -> {
            Photo ph = null;
            try {
                ph = load(app, k, name, null, city, lat, lon, true);
            } catch (Throwable e) {
                CrashLog.caught(app, "feed photo", e instanceof Exception ? (Exception) e : new RuntimeException(e));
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
        return load(c, k, name, wiki, city, lat, lon, false);
    }

    private static Photo load(Context c, String k, String name, String wiki, String city, double lat, double lon,
                              boolean strictOnly) throws Exception {
        File dir = new File(c.getFilesDir(), "landmarks");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        refreshOnce(dir);
        File jpg = new File(dir, k + ".jpg"), txt = new File(dir, k + ".txt"), none = new File(dir, k + ".none");
        if (jpg.exists()) {
            Bitmap b = BitmapFactory.decodeFile(jpg.getPath());
            if (b != null) return new Photo(b, txt.exists() ? new String(java.nio.file.Files.readAllBytes(txt.toPath()), StandardCharsets.UTF_8) : "");
        }
        if (!enabled) return null;
        if (none.exists() && System.currentTimeMillis() - none.lastModified() < NONE_FOR) return null;
        Found f = strictOnly ? findArticle(name, city, lat, lon) : find(name, wiki, city, lat, lon);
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
        write(new File(dir, k + ".src"), f.file);
        return new Photo(out, f.credit);
    }

    private static void write(File f, String words) {
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(words.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException ignored) {
        }
    }

    private static String read(File f) {
        try {
            return f.isFile() ? new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim() : "";
        } catch (java.io.IOException e) {
            return "";
        }
    }

    // ---- 5.25: another photo, asked for by a press and hold on one ----

    /** What {@link #another} found: the new photo, or null and the words that say why there is none. */
    interface Another { void got(Photo photo, String why); }

    /**
     * 5.25 (owner: "allow me to request new photos for the attractions when I long press their photos"): the landmark's
     * next photo, passing over every one shown before (kept per landmark, {@code <key>.skip}); the sources are the
     * planner's (articles, then Commons photos named after it), also for the feed's, since it is asked for by hand. When
     * all have been turned down the first comes round again; with only one, says so. The new photo replaces the kept one
     * (the planner's, the trip's and Saved's read it). {@code done} runs on the main thread.
     */
    static void another(Context c, String name, String wiki, String city, double lat, double lon, boolean feed, Another done) {
        final Context app = c.getApplicationContext();
        final String k = (feed ? "s_" : "") + key(name, lat, lon);
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        if (!enabled || !online(app)) {
            main.post(() -> done.got(null, "Another photo needs a network."));
            return;
        }
        WORK.execute(() -> {
            Photo out = null;
            String why = null;
            try {
                File dir = new File(app.getFilesDir(), "landmarks");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File skipFile = new File(dir, k + ".skip");
                java.util.LinkedHashSet<String> skip = new java.util.LinkedHashSet<>();
                for (String line : read(skipFile).split("\n")) if (!line.trim().isEmpty()) skip.add(line.trim());
                String shown = read(new File(dir, k + ".src"));
                if (shown.isEmpty() && new File(dir, k + ".jpg").isFile()) {
                    // a photo kept before 5.25 says not which it was: the search gives the same first, so that is it
                    Found first = feed ? findArticle(name, city, lat, lon) : find(name, wiki, city, lat, lon);
                    if (first != null) shown = first.file;
                }
                if (!shown.isEmpty()) skip.add(shown);
                Found f = find(name, wiki, city, lat, lon, skip);
                if (f == null && !shown.isEmpty() && skip.size() > 1) {
                    skip.clear();                            // every one turned down: round again, from the first
                    skip.add(shown);
                    f = find(name, wiki, city, lat, lon, skip);
                }
                if (f == null) why = "No other photo of " + name + " was found.";
                else {
                    byte[] data = fetch(f.url);
                    Bitmap raw = data == null ? null : BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (raw == null) why = "The photo could not be fetched. Try again.";
                    else {
                        Bitmap b = grade(raw);
                        raw.recycle();
                        try (OutputStream o = new FileOutputStream(new File(dir, k + ".jpg"))) {
                            b.compress(Bitmap.CompressFormat.JPEG, 86, o);
                        }
                        THUMBS.remove(k);   // another photo: Saved's small copy goes with the old one
                        write(new File(dir, k + ".txt"), f.credit);
                        write(new File(dir, k + ".src"), f.file);
                        //noinspection ResultOfMethodCallIgnored
                        new File(dir, k + ".none").delete();
                        write(skipFile, String.join("\n", skip));
                        out = new Photo(b, f.credit);
                        synchronized (MEMORY) {
                            MEMORY.put(k, out);
                        }
                    }
                }
            } catch (Throwable e) {
                CrashLog.caught(app, "another photo", e instanceof Exception ? (Exception) e : new RuntimeException(e));
                why = "Another photo could not be found. Try again.";
            }
            final Photo got = out;
            final String words = why;
            main.post(() -> done.got(got, words));
        });
    }

    /**
     * The press and hold on a landmark's photo (5.25): a small list, "Find another photo"; while it looks the bar says so,
     * then {@code shown} gets the new photo, or the bar says why there is none.
     */
    static void offerAnother(android.app.Activity a, Ui.Palette p, String name, String wiki, String city, double lat, double lon,
                             boolean feed, java.util.function.Consumer<String> say, java.util.function.Consumer<Photo> shown) {
        if (name == null || name.trim().isEmpty()) return;
        PickSheet.open(a, p, "Photo of " + name, new String[]{"Find another photo"}, null,
                new Ui.Icon[]{Ui.Icon.PHOTO}, new int[]{p.text}, -1, which -> {
                    say.accept("Looking for another photo of " + name + "…");
                    another(a, name, wiki, city, lat, lon, feed, (ph, why) -> {
                        if (ph == null) say.accept(why);
                        else {
                            shown.accept(ph);
                            say.accept("Another photo of " + name + ". Hold it again for the next.");
                        }
                    });
                });
    }

    /** 4.20: photos found by the old rules (some of another place) are found again once. */
    private static void refreshOnce(File dir) {
        File mark = new File(dir, "rules-2");
        if (mark.exists()) return;
        File[] all = dir.listFiles();
        if (all != null) for (File f : all) //noinspection ResultOfMethodCallIgnored
            f.delete();
        try {
            new FileOutputStream(mark).close();
        } catch (java.io.IOException ignored) {
        }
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

    /** 4.20: how far from the landmark an article's or a photo's own place may be. */
    static final double NEAR = 3000;

    /**
     * 4.20 (owner: "some pictures don't match the subject, some places have none"): a photo that is of the landmark. An
     * article or a file counts only when its title shares a word of the landmark's own name (not the city's, not a word
     * like "mosque") and, when it has a place, stands within 3 km; the nearest wins, never the search's order (a search
     * for a station in Madinah put "Medina" and "Hejaz railway" first: the Prophet's Mosque and Damascus). Tried in turn:
     * the article Claude named; Wikipedia articles placed within 1 km; a Wikipedia search; Commons photos taken within
     * 1 km; a Commons search. An article whose lead picture is not a photo gives its Wikidata picture instead.
     */
    static Found find(String name, String wiki, String city, double lat, double lon) throws Exception {
        return find(name, wiki, city, lat, lon, java.util.Collections.emptySet());
    }

    /** 5.25: the same, passing over the photos in {@code skip} (file names already shown and turned down). */
    static Found find(String name, String wiki, String city, double lat, double lon, java.util.Set<String> skip) throws Exception {
        String props = "&prop=pageimages|coordinates|pageprops&ppprop=wikibase_item&piprop=name&redirects=1";
        if (wiki != null && !wiki.isEmpty()) {
            Found f = article(json(WP + props + "&titles=" + enc(wiki)), name, city, lat, lon, true, skip);
            if (f != null) return f;
        }
        Found f = article(json(WP + "&generator=geosearch&ggsradius=1000&ggslimit=30&ggscoord=" + lat + "%7C" + lon + props),
                name, city, lat, lon, false, skip);
        if (f != null) return f;
        f = article(json(WP + "&generator=search&gsrlimit=10&gsrsearch=" + enc(name + (city == null || city.isEmpty() ? "" : " " + city))
                + props), name, city, lat, lon, false, skip);
        if (f != null) return f;
        String files = "&prop=imageinfo|coordinates&iiprop=url|extmetadata&iiurlwidth=" + W;
        f = pickCommons(json(COMMONS + "&generator=geosearch&ggsradius=1000&ggsnamespace=6&ggslimit=50&ggscoord=" + lat + "%7C" + lon
                + files), name, city, lat, lon, skip);
        if (f != null) return f;
        return pickCommons(json(COMMONS + "&generator=search&gsrnamespace=6&gsrlimit=30&gsrsearch="
                + enc(name + (city == null || city.isEmpty() ? "" : " " + city)) + files), name, city, lat, lon, skip);
    }

    /** 5.20: Wikipedia articles only, by place and by name; each must name the landmark and stand near it. */
    static Found findArticle(String name, String city, double lat, double lon) throws Exception {
        String props = "&prop=pageimages|coordinates|pageprops&ppprop=wikibase_item&piprop=name&redirects=1";
        Found f = article(json(WP + "&generator=geosearch&ggsradius=1000&ggslimit=30&ggscoord=" + lat + "%7C" + lon + props),
                name, city, lat, lon, false, java.util.Collections.emptySet());
        if (f != null) return f;
        return article(json(WP + "&generator=search&gsrlimit=10&gsrsearch=" + enc(name + (city == null || city.isEmpty() ? "" : " " + city))
                + props), name, city, lat, lon, false, java.util.Collections.emptySet());
    }

    /**
     * The photo of the best article in an answer (see {@link #pickArticles}), its Wikidata picture when its own is not one.
     * 5.25: a photo in {@code skip} passes to the article's other picture, then to the next article.
     */
    private static Found article(JSONObject o, String name, String city, double lat, double lon, boolean named,
                                 java.util.Set<String> skip) {
        if (o == null) return null;
        for (JSONObject page : pickArticles(o, name, city, lat, lon, named)) {
            List<String> files = new ArrayList<>();
            String lead = page.optString("pageimage", "");
            if (isPhoto(lead)) files.add(lead);
            if (files.isEmpty() || skip.contains(lead)) {
                JSONObject pp = page.optJSONObject("pageprops");
                String wd = pp == null ? null : wikidataPicture(pp.optString("wikibase_item", ""));
                if (wd != null && isPhoto(wd) && !files.contains(wd)) files.add(wd);
            }
            for (String file : files) {
                if (skip.contains(file)) continue;
                try {
                    JSONObject info = json(COMMONS + "&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=" + W + "&titles=" + enc("File:" + file));
                    Found f = info == null ? null : imageInfo(firstPage(info), file);
                    if (f != null) return f;
                } catch (Exception ignored) {
                }
            }
            if (skip.isEmpty()) return null;         // as before 5.25: the best article's photo or none
        }
        return null;
    }

    /** The picture (P18) of a Wikidata item, a Commons file name, or null. */
    private static String wikidataPicture(String item) {
        if (item == null || !item.matches("Q\\d+")) return null;
        JSONObject o = json("https://www.wikidata.org/w/api.php?format=json&action=wbgetclaims&property=P18&entity=" + item);
        JSONArray p18 = o == null || o.optJSONObject("claims") == null ? null : o.optJSONObject("claims").optJSONArray("P18");
        if (p18 == null || p18.length() == 0) return null;
        JSONObject snak = p18.optJSONObject(0).optJSONObject("mainsnak");
        JSONObject dv = snak == null ? null : snak.optJSONObject("datavalue");
        String f = dv == null ? "" : dv.optString("value", "");
        return f.isEmpty() ? null : f.replace(' ', '_');
    }

    /**
     * The best article: its title shares a word of the landmark's own name, and it stands within {@link #NEAR} (the
     * nearest wins). One with no place is taken only when Claude named it, and only when no placed one fits. Its lead
     * picture or Wikidata item is read by {@link #article}.
     */
    static JSONObject pickArticle(JSONObject o, String name, String city, double lat, double lon, boolean named) {
        List<JSONObject> all = pickArticles(o, name, city, lat, lon, named);
        return all.isEmpty() ? null : all.get(0);
    }

    /** 5.25: every article that fits, the nearest first, then (when Claude named it) the one with no place. */
    static List<JSONObject> pickArticles(JSONObject o, String name, String city, double lat, double lon, boolean named) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray pages = o.optJSONObject("query") == null ? null : o.optJSONObject("query").optJSONArray("pages");
        if (pages == null) return out;
        List<double[]> placed = new ArrayList<>();
        JSONObject unplaced = null;
        for (int i = 0; i < pages.length(); i++) {
            JSONObject p = pages.optJSONObject(i);
            if (p == null || p.optBoolean("missing", false)) continue;
            if (!named && !sharesWord(p.optString("title", ""), name, city)) continue;
            if (p.optString("pageimage", "").isEmpty() && p.optJSONObject("pageprops") == null) continue;
            JSONArray co = p.optJSONArray("coordinates");
            if (co != null && co.length() > 0) {
                JSONObject c0 = co.optJSONObject(0);
                double d = Astro.distance(lat, lon, c0.optDouble("lat"), c0.optDouble("lon"));
                if (d <= NEAR) placed.add(new double[]{d, i});
            } else if (named && unplaced == null) unplaced = p;
        }
        placed.sort((a, b) -> Double.compare(a[0], b[0]));
        for (double[] d : placed) out.add(pages.optJSONObject((int) d[1]));
        if (unplaced != null) out.add(unplaced);
        return out;
    }

    /** The nearest Commons photo whose file name shares a word of the landmark's own name, within {@link #NEAR} when placed. */
    static Found pickCommons(JSONObject o, String name, String city, double lat, double lon) {
        return pickCommons(o, name, city, lat, lon, java.util.Collections.emptySet());
    }

    static Found pickCommons(JSONObject o, String name, String city, double lat, double lon, java.util.Set<String> skip) {
        JSONArray pages = o == null || o.optJSONObject("query") == null ? null : o.optJSONObject("query").optJSONArray("pages");
        if (pages == null) return null;
        Found best = null;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < pages.length(); i++) {
            JSONObject p = pages.optJSONObject(i);
            if (p == null) continue;
            String title = p.optString("title", "").replaceFirst("^File:", "");
            if (!isPhoto(title) || indoors(title) || !sharesWord(title, name, city) || skip.contains(title)) continue;
            double d = NEAR;                                   // a file with no place ranks after the placed ones
            JSONArray co = p.optJSONArray("coordinates");
            if (co != null && co.length() > 0) {
                d = Astro.distance(lat, lon, co.optJSONObject(0).optDouble("lat"), co.optJSONObject(0).optDouble("lon"));
                if (d > NEAR) continue;
            }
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

    private static final Pattern INDOORS = Pattern.compile("(?i)\\b(interior|interieur|intérieur|inside|room|rooms|salle|salon|"
            + "apartments?|appartements?|chandeliers?|ceiling|plafond|galler(y|ies)|galerie|painting|paintings|sculpture|"
            + "statue|exhibits?|exhibition|collection|staircase|escalier|stairs|vitrine|artefacts?|artifacts?|detail|nave|"
            + "altar|crypt)\\b");

    /**
     * 6.37 (Ali, 6.36.0: the Louvre's card showed a room of chandeliers): a Commons file named for an inside, a work of
     * art or a detail is not the landmark seen from outside, where a shot of the sun or the moon is taken.
     */
    static boolean indoors(String file) {
        return file != null && INDOORS.matcher(file.replace('_', ' ')).find();
    }

    /** Do the two share a word of four letters or more (not "the", "park", "tower" alone)? */
    static boolean sharesWord(String a, String b) { return sharesWord(a, b, null); }

    /** 4.20: the same, leaving out the city's own words ("Madinah" in "Hejaz Railway Station (Madinah)" is not the station). */
    static boolean sharesWord(String a, String b, String city) {
        Set<String> generic = new HashSet<>(java.util.Arrays.asList("park", "tower", "towers", "palace", "house", "museum",
                "mosque", "church", "street", "road", "beach", "city", "with", "from", "view", "rocks", "building", "bridge",
                "garden", "gardens", "station", "square", "centre", "center", "great", "grand", "old", "new", "saint",
                "national", "central", "minaret", "minarets", "mount", "lake", "river", "gate", "market", "souq", "fort",
                "castle", "cathedral", "temple", "monument", "plaza", "hotel", "district", "historic", "island"));
        if (city != null) for (String w : city.toLowerCase(Locale.ROOT).split("[^\\p{L}0-9]+")) generic.add(w);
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
