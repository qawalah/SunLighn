package dev.qawalah.sunlighn;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Locale;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finding a place by name: OpenStreetMap's Nominatim (free, no key). Its rules: one search per press, never while
 * typing, and say who is asking. Coordinates typed as "51.5, -0.12" are understood without the network.
 */
final class Places {
    private Places() {}

    static final class Place {
        final String name, detail;
        final double lat, lon;
        int kind = -1;        // what it is, into FrameMath.KINDS, from the map's own type; -1 not known (3.25, B-05)
        double height;        // metres, from the map's height tag; 0 not known
        double ele = Double.NaN;  // 6.58: a peak's mapped top above the sea (its ele tag)
        String iso = "";      // 6.43: the country's two letters ("fr"), for its time zone when none can be asked
        String city = "", country = "";   // 5.11: the results are grouped by them
        String type = "";     // "mall", "tower": the map's own word, shown on the row
        int order;            // 5.11: its place in the answers (Wikipedia's, then Nominatim's, then Photon's)
        boolean wiki;         // from Wikipedia: its city and country are taken from the map's places beside it
        boolean road;         // 6.37: a street, road or path (the map's highway)
        final List<double[]> stretches = new ArrayList<>();   // 6.39: a street's own line, {lat, lon, lat, lon} a stretch
        int parts = 1;        // 6.37: the map's stretches of one street, one row (Ali: "Oxford Street" five times)
        Place(String name, String detail, double lat, double lon) {
            this.name = name;
            this.detail = detail;
            this.lat = lat;
            this.lon = lon;
        }
    }

    interface Callback {
        /** {@code places} is null when the search could not be made (no network). */
        void done(List<Place> places);
    }

    private static final Pattern COORDS = Pattern.compile("^\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*[,;\\s]\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*$");

    /** "51.5, -0.12" as a place, or null if the text is not a pair of coordinates. */
    static Place coordinates(String text) {
        Matcher m = COORDS.matcher(text);
        if (!m.matches()) return null;
        double lat = Double.parseDouble(m.group(1)), lon = Double.parseDouble(m.group(2));
        if (Math.abs(lat) > 85 || Math.abs(lon) > 180) return null;
        return new Place(m.group(1) + ", " + m.group(2), "Coordinates", lat, lon);
    }

    static void search(String query, Callback cb) { search(query, null, cb); }

    /** Searches by name, places near {lat, lon} first (the map's middle): "London Eye" in London before Albania. */
    static void search(String query, double[] near, Callback cb) { search(query, near, false, cb); }

    /**
     * 6.19.1 (owner, Where I'll stand: "Damac" listed Dubai first): {@code local} = {@code near} is a point already placed
     * (where you stand, or the subject), so the search looks round it: Nominatim only within about 110 km of it, Photon
     * biased to it, and the results are put in order of distance from it.
     */
    static void search(String query, double[] near, boolean local, Callback cb) {
        Place typed = coordinates(query);
        if (typed != null) {
            List<Place> one = new ArrayList<>();
            one.add(typed);
            cb.done(one);
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            final List<Place> result = searchBoth(query, near, local);
            main.post(() -> cb.done(result));
        }).start();
    }

    /** The same search on this thread (4.2, the AI planner); null when it could not be made. Never on the main thread. */
    /** 4.2: the planner's lookup: Nominatim alone (a loose match from Photon could move a landmark to the wrong place). */
    static List<Place> searchNow(String query, double[] near) {
        Place typed = coordinates(query);
        if (typed != null) return new ArrayList<>(java.util.Collections.singletonList(typed));
        return merge(nominatim(query, near, false));
    }

    // ---- 6.8 (owner: "open Google Maps links, and search by Google Maps addresses") ----

    /** What a Google Maps link (or a geo: address) says: its place, or words to search for, or a short link to follow. */
    static final class MapsLink {
        Place place;
        String query, shortUrl;
    }

    private static final Pattern SHORT = Pattern.compile("(https?://(?:maps\\.app\\.goo\\.gl|goo\\.gl/maps|g\\.co/kgs)/[^\\s]+)");
    private static final Pattern LONG = Pattern.compile("((?:https?://)?(?:[a-z]+\\.)?google\\.[a-z.]+/maps[^\\s]*|(?:https?://)?maps\\.google\\.[a-z.]+[^\\s]*|geo:[^\\n]+)", Pattern.CASE_INSENSITIVE);
    private static final String NUM = "(-?\\d{1,3}(?:\\.\\d+)?)";
    private static final Pattern PIN = Pattern.compile("!3d" + NUM + "!4d" + NUM);
    private static final Pattern AT = Pattern.compile("@" + NUM + "," + NUM);
    private static final Pattern PARAM = Pattern.compile("[?&;](?:q|query|ll|sll|center|destination|daddr)=(?:loc:)?" + NUM + "(?:,|%2C)\\s*\\+?" + NUM);
    private static final Pattern PATH = Pattern.compile("/(?:place|search|dir)/(?:[^/]*/)*?" + NUM + "(?:,|%2C)\\+?" + NUM);
    private static final Pattern GEO = Pattern.compile("^geo:" + NUM + "," + NUM);
    private static final Pattern NAME = Pattern.compile("/place/([^/@?]+)");
    private static final Pattern QTEXT = Pattern.compile("[?&](?:q|query)=([^&]+)");

    /** The Google Maps link (or geo: address) in a text, read without the network; null when there is none. */
    static MapsLink mapsLink(String text) {
        if (text == null) return null;
        MapsLink out = new MapsLink();
        Matcher sh = SHORT.matcher(text);
        Matcher lg = LONG.matcher(text);
        if (!lg.find()) {
            if (!sh.find()) return null;
            out.shortUrl = sh.group(1);
            return out;
        }
        String u = lg.group(1);
        String name = null;
        Matcher n = NAME.matcher(u);
        if (n.find()) name = decode(n.group(1));
        if (name != null && name.matches("-?[\\d.]+,\\s*-?[\\d.]+")) name = null;
        Matcher q = QTEXT.matcher(u);
        String qText = q.find() ? decode(q.group(1)) : null;
        if (u.toLowerCase(Locale.US).startsWith("geo:")) {                // geo:0,0?q=Riyadh or geo:24.7,46.6?q=24.7,46.6(Label)
            int at = u.indexOf("?q=");
            if (at >= 0) {
                String rest = decode(u.substring(at + 3));
                int open = rest.indexOf('(');
                if (open > 0 && rest.endsWith(")")) {
                    name = rest.substring(open + 1, rest.length() - 1);
                    rest = rest.substring(0, open);
                }
                qText = rest.trim();
            }
        }
        // The pin first (!3d!4d: the place itself), then coordinates asked for, then the path's, then the map's middle (@)
        double[] ll = null;
        for (Pattern pt : new Pattern[]{PIN, PARAM, PATH, GEO, AT}) {
            Matcher m = pt.matcher(u);
            if (pt == GEO && !u.toLowerCase(Locale.US).startsWith("geo:")) continue;
            if (m.find()) {
                double a = Double.parseDouble(m.group(1)), b = Double.parseDouble(m.group(2));
                if (Math.abs(a) <= 85 && Math.abs(b) <= 180 && !(a == 0 && b == 0)) {
                    ll = new double[]{a, b};
                    break;
                }
            }
        }
        if (ll == null && qText != null) {
            Place c = coordinates(qText);
            if (c != null) ll = new double[]{c.lat, c.lon};
        }
        if (ll != null) {
            String nm = name != null ? name : qText != null && coordinates(qText) == null ? qText
                    : String.format(Locale.US, "%.5f, %.5f", ll[0], ll[1]);
            out.place = new Place(nm, "From a Google Maps link", ll[0], ll[1]);
            return out;
        }
        if (qText != null && !qText.isEmpty()) out.query = qText;
        else if (name != null) out.query = name;
        else if (sh.find()) out.shortUrl = sh.group(1);
        else return null;
        return out;
    }

    private static String decode(String s) {
        try {
            return java.net.URLDecoder.decode(s.replace("+", "%20"), "UTF-8").trim();
        } catch (Exception e) {
            return s;
        }
    }

    /** A short link (maps.app.goo.gl) followed to the long one it stands for; null without a network. Never on the main thread. */
    static String follow(String url) {
        try {
            String at = url;
            for (int i = 0; i < 8; i++) {
                HttpURLConnection h = (HttpURLConnection) new URL(at).openConnection();
                h.setInstanceFollowRedirects(false);
                h.setRequestProperty("User-Agent", USER_AGENT);
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                int code = h.getResponseCode();
                String to = h.getHeaderField("Location");
                h.disconnect();
                if (code < 300 || code >= 400 || to == null) return at;
                to = new URL(new URL(at), to).toString();
                // Google's consent page holds the link it was going to
                Matcher c = Pattern.compile("[?&]continue=([^&]+)").matcher(to);
                if (to.contains("consent.google") && c.find()) return decode(c.group(1));
                MapsLink there = mapsLink(to);
                if (there != null && there.shortUrl == null && there.place != null) return to;
                at = to;
            }
            return at;
        } catch (Exception e) {
            return null;
        }
    }

    /** A link's place, the short link followed when it must be; null when it names none or could not be followed. */
    static Place fromLink(String text, double[] near) {
        MapsLink l = mapsLink(text);
        if (l == null) return null;
        if (l.shortUrl != null) {
            String longUrl = follow(l.shortUrl);
            MapsLink m = longUrl == null ? null : mapsLink(longUrl);
            if (m == null || m.shortUrl != null) return null;
            l = m;
        }
        if (l.place != null) return l.place;
        List<Place> found = searchBoth(l.query, near);
        return found == null || found.isEmpty() ? null : found.get(0);
    }

    /**
     * An address typed as Google Maps writes it ("3466 Al Qumraa Street, Ar Rahmaniyyah, RGRA6366, 6366, Riyadh 12342"):
     * the map does not know the house numbers, short codes or postcodes, so simpler forms of it to try in turn: the
     * street, district and city; the street and city; the district and city.
     */
    static List<String> addressTries(String q) {
        List<String> out = new ArrayList<>();
        if (q == null || q.indexOf(',') < 0) return out;
        List<String> parts = new ArrayList<>();
        for (String raw : q.split(",")) {
            String t = raw.trim();
            boolean first = parts.isEmpty();
            if (t.isEmpty()) continue;
            if (t.matches("\\d+")) continue;                              // a building number or postcode alone
            if (t.matches("[A-Za-z]{4}\\d{4}")) continue;                  // a Saudi short address (RGRA6366)
            if (t.matches("(?i)(po box|p\\.?o\\.? box|building|bldg|unit|apt|flat|floor)\\b.*")) continue;
            t = t.replaceAll("\\s+\\d{4,6}(-\\d{3,4})?$", "");             // "Riyadh 12342"
            if (!first) t = t.replaceAll("^\\d{4,6}\\s+(?=\\p{L})", "").trim();   // "12342 Riyadh" (the first is the street's number)
            if (!t.isEmpty()) parts.add(t);
        }
        if (parts.isEmpty()) return out;
        String first = parts.get(0).replaceAll("^\\d+[A-Za-z]?\\s+", "").trim();   // the house number off the street
        List<String> noNumber = new ArrayList<>(parts);
        noNumber.set(0, first);
        addTry(out, q, String.join(", ", parts));
        addTry(out, q, String.join(", ", noNumber));
        addTry(out, q, folded(String.join(", ", noNumber)));
        if (parts.size() >= 3) addTry(out, q, folded(first + ", " + parts.get(parts.size() - 1)));
        if (parts.size() >= 2) {
            String rest = String.join(", ", parts.subList(1, parts.size()));
            addTry(out, q, rest);
            addTry(out, q, folded(rest));
        }
        return out.size() > 6 ? new ArrayList<>(out.subList(0, 6)) : out;   // one request a second: at most six more
    }

    /**
     * Arabic names are spelt two ways in English: Google's "Ar Rahmaniyyah", "Al Qumraa" are the map's "Ar Rahmaniyah",
     * "Al Qumra". The doubled aa, ii, uu and yy made single ("Street" keeps its ee).
     */
    static String folded(String s) {
        return s.replaceAll("(?i)([aiuy])\\1", "$1");
    }

    private static void addTry(List<String> out, String q, String t) {
        if (t.isEmpty() || t.equalsIgnoreCase(q.trim()) || out.contains(t)) return;
        out.add(t);
    }

    /** 5.11: the search screen's: Nominatim and Photon together. */
    static List<Place> searchBoth(String query, double[] near) { return searchBoth(query, near, false); }

    static List<Place> searchBoth(String query, double[] near, boolean local) {
        Place typed = coordinates(query);
        if (typed != null) {
            List<Place> one = new ArrayList<>();
            one.add(typed);
            return one;
        }
        MapsLink link = mapsLink(query);                    // 6.8: a Google Maps link pasted into the search
        if (link != null) {
            Place got = fromLink(query, near);
            List<Place> one = new ArrayList<>();
            if (got != null) one.add(got);
            return link.shortUrl != null && got == null ? null : one;   // a short link not followed: most likely no network
        }
        List<Place> found = searchNames(query, near, local);
        if (found != null && found.isEmpty()) {             // 6.8: an address: try it simpler, one request a second
            for (String t : addressTries(query)) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    break;
                }
                List<Place> again = merge(nominatim(t, near, false), photon(t, near));
                if (again != null && !again.isEmpty()) {
                    for (Place pl : again) pl.type = "nearest to your address";
                    return again;
                }
            }
        }
        return found;
    }

    private static List<Place> searchNames(String query, double[] near, boolean local) {
        // 5.11 (owner: "search is shit … I was unable to find the subject"): two OpenStreetMap searches at once, one
        // request each per press. Nominatim knows the famous names; Photon (komoot) forgives a wrong or loose name
        // ("Riyadh, Kingdom Tower" is "Kingdom Centre" on the map, which Nominatim cannot find from those words).
        // And Wikipedia for the famous ones: "big ben" is Elizabeth Tower on the map, and neither map search finds it.
        final List<List<Place>> got = new ArrayList<>(java.util.Arrays.asList(null, null, null));
        Thread a = new Thread(() -> {
            // 6.43 (two blind runs: Wikipedia did not answer once, and "Big Ben" was a list of Australian peaks): asked twice
            List<Place> w = wikipedia(query);
            if (w == null) try {
                Thread.sleep(1500);
                w = wikipedia(query);
            } catch (InterruptedException ignored) {
            }
            got.set(0, w);
        });
        Thread b = new Thread(() -> got.set(1, nominatim(query, near, local)));
        Thread c = new Thread(() -> got.set(2, photon(query, near)));
        a.start();
        b.start();
        c.start();
        try {
            a.join(12000);
            b.join(12000);
            c.join(12000);
        } catch (InterruptedException ignored) {
        }
        List<Place> own = null;
        if (got.get(0) == null && got.get(1) != null && near == null && atHome(got.get(1)) == 0 && homeIso != null) try {
            // 6.44 (five blind runs with Wikipedia refusing: "Big Ben" was peaks in Australia): the phone's own country asked for
            // by itself; the map's London clock is in that answer
            Thread.sleep(1000);                    // one request a second
            own = nominatim(query, null, false, homeIso);
            if (own != null) own.sort((x, y) -> Boolean.compare(x.road, y.road));   // the clock before a cycleway in the Highlands
        } catch (InterruptedException ignored) {
        }
        return merge(own != null && !own.isEmpty() ? own : got.get(0), got.get(1), got.get(2));
    }

    private static int atHome(List<Place> places) {
        int n = 0;
        for (Place pl : places) if (home != null && home.equalsIgnoreCase(pl.country)) n++;
        return n;
    }

    private static final Pattern STREETS = Pattern.compile("(?i).*\\b(street|road|avenue|boulevard|thoroughfare|promenade|lane)\\b.*");

    /** 6.39: a street, by the map or by its article ("Major street in London"). */
    static boolean isStreet(Place pl) { return pl.road || (pl.wiki && STREETS.matcher(pl.type).matches()); }

    /** 6.39: a search for a street: the streets of that name first, then other streets, then the rest. */
    static void streetsFirst(List<Place> places, String query) {
        final String q = fold(query).split(",")[0].trim();
        places.sort((x, y) -> Integer.compare(streetRank(x, q), streetRank(y, q)));
        for (int i = 0; i < places.size(); i++) places.get(i).order = i;
    }

    private static int streetRank(Place pl, String q) { return !isStreet(pl) ? 2 : fold(pl.name).equals(q) ? 0 : 1; }

    static List<Place> lineForTest;               // the map's answer to streetLine, for the tests

    /** 6.39: the stretches of a street whose row came without its line (its article, or Photon alone); null: none. */
    static void streetLine(Place pl, Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            shapes = true;
            List<Place> got = lineForTest != null ? lineForTest : nominatim(pl.name, new double[]{pl.lat, pl.lon}, true);
            List<Place> same = new ArrayList<>();
            if (got != null) for (Place o : got)
                if (o.road && !o.stretches.isEmpty() && fold(o.name).equals(fold(pl.name))
                        && Astro.distance(pl.lat, pl.lon, o.lat, o.lon) < ROAD_PARTS) same.add(o);
            // the nearest first: its point is on the street, an article's may stand beside it
            same.sort((x, y) -> Double.compare(Astro.distance(pl.lat, pl.lon, x.lat, x.lon),
                    Astro.distance(pl.lat, pl.lon, y.lat, y.lon)));
            main.post(() -> cb.done(same.isEmpty() ? null : same));
        }).start();
    }

    /** 6.39: the search is for a street (A street's far end, Describe it's street), so the map's lines are asked for too. */
    static volatile boolean shapes;

    private static List<Place> nominatim(String query, double[] near, boolean local) { return nominatim(query, near, local, null); }

    private static List<Place> nominatim(String query, double[] near, boolean local, String iso) {
        try {
            double d = local ? 1.0 : 0.5;
            String box = near == null ? "" : String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f",
                    near[1] - d * 1.2, near[0] + d * 0.8, near[1] + d * 1.2, near[0] - d * 0.8)
                    + (local ? "&bounded=1" : "");   // a bias, not a limit; round a placed point, a limit
            URL u = new URL("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10&addressdetails=1"
                    + "&accept-language=en&q=" + URLEncoder.encode(query, "UTF-8") + box + "&extratags=1"
                    + (iso == null ? "" : "&countrycodes=" + iso)
                    + (shapes ? "&polygon_geojson=1&polygon_threshold=0.00005" : ""));   // 6.39: a street's line with it
            return parse(get(u));
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Place> photon(String query, double[] near) {
        try {
            String bias = near == null ? "" : String.format(Locale.US, "&lat=%.4f&lon=%.4f", near[0], near[1]);
            URL u = new URL("https://photon.komoot.io/api/?lang=en&limit=15&q=" + URLEncoder.encode(query, "UTF-8") + bias);
            return parsePhoton(get(u));
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Place> wikipedia(String query) {
        try {
            URL u = new URL("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search"
                    + "&gsrlimit=8&prop=coordinates%7Cdescription&gsrsearch=" + URLEncoder.encode(query, "UTF-8"));
            return parseWiki(get(u));
        } catch (Exception e) {
            return null;
        }
    }

    private static final Pattern WIKI_IN = Pattern.compile("^(.+?) in (?:the )?([^,]+)(?:, (.+))?$");

    /** Wikipedia's articles that have a place ("Skyscraper in Riyadh, Saudi Arabia"), in the search's order. */
    static List<Place> parseWiki(String json) throws org.json.JSONException {
        List<Place> out = new ArrayList<>();
        JSONObject q = new JSONObject(json).optJSONObject("query");
        JSONArray pages = q == null ? null : q.optJSONArray("pages");
        if (pages == null) return out;
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < pages.length(); i++) list.add(pages.getJSONObject(i));
        list.sort((x, y) -> Integer.compare(x.optInt("index"), y.optInt("index")));
        for (JSONObject pg : list) {
            JSONArray co = pg.optJSONArray("coordinates");
            String title = pg.optString("title", "");
            if (co == null || co.length() == 0 || title.startsWith("List of") || title.contains("(disambiguation)")) continue;
            JSONObject xy = co.getJSONObject(0);
            Place pl = new Place(title.replaceAll("\\s*\\(.*\\)$", ""), "", xy.getDouble("lat"), xy.getDouble("lon"));
            String desc = pg.optString("description", "");
            Matcher m = WIKI_IN.matcher(desc);
            if (m.matches()) {
                pl.type = m.group(1).toLowerCase(Locale.ROOT);
                if (m.group(3) != null) {
                    pl.city = m.group(2).trim();
                    pl.country = m.group(3).replaceAll(".*,\\s*", "").trim();
                } else pl.country = m.group(2).trim();
            }
            pl.kind = kindOf("", pl.type, null, 0);
            if (pl.kind < 0 && peakName(pl.name)) pl.kind = 5;
            pl.wiki = true;
            out.add(pl);
        }
        return out;
    }

    private static String get(URL u) throws java.io.IOException {
        HttpURLConnection h = (HttpURLConnection) u.openConnection();
        h.setRequestProperty("User-Agent", USER_AGENT);
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        try (InputStream in = h.getInputStream()) {
            return read(in);
        }
    }

    /** Photon's answer (GeoJSON) as places. */
    static List<Place> parsePhoton(String json) throws org.json.JSONException {
        List<Place> out = new ArrayList<>();
        JSONArray f = new JSONObject(json).optJSONArray("features");
        if (f == null) return out;
        for (int i = 0; i < f.length(); i++) {
            JSONObject o = f.getJSONObject(i), pr = o.optJSONObject("properties"), g = o.optJSONObject("geometry");
            if (pr == null || g == null) continue;
            JSONArray xy = g.optJSONArray("coordinates");
            String name = pr.optString("name", "");
            if (xy == null || name.isEmpty()) continue;
            String key = pr.optString("osm_key", ""), value = pr.optString("osm_value", "");
            if (value.matches("bus_stop|platform|stop_position|station_entrance")) continue;   // never a subject
            String near = first(pr, name, "district", "locality", "street");
            Place pl = new Place(name, near == null ? "" : near, xy.getDouble(1), xy.getDouble(0));
            pl.city = cleanCity(nz(first(pr, null, "city", "county", "state")));
            pl.country = pr.optString("country", "");
            pl.iso = pr.optString("countrycode", "");
            pl.type = value;
            pl.road = key.equals("highway");
            if (pl.road) pl.type = "street";
            pl.kind = kindOf(key, value, null, 0);
            if (pl.kind < 0 && peakName(pl.name)) pl.kind = 5;
            out.add(pl);
        }
        return out;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    /**
     * 5.11: Nominatim's places, then Photon's, each place once (the same name within 300 m, or anything within 30 m;
     * Nominatim's kept, since it carries the height tag). Null only when neither search could be made.
     */
    /** 6.37: stretches of a street with one name this close are one street. */
    static final double ROAD_PARTS = 4000;

    @SafeVarargs
    static List<Place> merge(List<Place>... lists) {
        boolean any = false;
        for (List<Place> l : lists) any |= l != null;
        if (!any) return null;
        List<Place> out = new ArrayList<>();
        int n = 0;
        for (List<Place> list : lists) {
            if (list == null) continue;
            outer:
            for (Place pl : list) {
                for (Place had : out) {
                    double d = Astro.distance(had.lat, had.lon, pl.lat, pl.lon);
                    boolean same = had.name.equalsIgnoreCase(pl.name);
                    if (same && (had.road || had.wiki) && pl.road && d < ROAD_PARTS) {   // 6.37: another stretch of the street
                        if (!had.road) { had.road = true; had.type = "street"; }
                        else had.parts++;
                        had.stretches.addAll(pl.stretches);        // 6.39: together, the street's whole line
                        if (had.city.isEmpty()) had.city = pl.city;
                        continue outer;
                    }
                    if (d < 30 || (d < 300 && same) || (had.wiki && d < 150 && pl.kind >= 0)) {
                        if (had.height <= 0 && pl.height > 0) had.height = pl.height;     // the map's tag, on the famous name
                        if (had.kind < 0) had.kind = pl.kind;
                        if (had.wiki && !pl.city.isEmpty()) {                          // the map says the city the same way
                            had.city = pl.city;
                            had.country = pl.country;
                        } else if (had.city.isEmpty()) {
                            had.city = pl.city;
                            if (had.country.isEmpty()) had.country = pl.country;
                        }
                        continue outer;
                    }
                }
                pl.order = n++;
                out.add(pl);
            }
        }
        // A Wikipedia place with no map place on it takes the city of the nearest one within 3 km, for one heading
        for (Place w : out) {
            if (!w.wiki) continue;
            Place best = null;
            double bd = 3000;
            for (Place o : out) {
                if (o.wiki || o.city.isEmpty()) continue;
                if (w.city.isEmpty() && o.city.equalsIgnoreCase(w.name)) { best = o; break; }   // the city's own article
                double d = Astro.distance(w.lat, w.lon, o.lat, o.lon);
                if (d < bd) { bd = d; best = o; }
            }
            if (best != null) {
                w.city = best.city;
                w.country = best.country;
            }
        }
        return out;
    }

    /**
     * 5.11: the places under "City, Country" headings. A city named in the words comes first, then a country named,
     * then each group by its best place's order. Within a group, the answers' order.
     */
    /** 6.38: the phone's own country, in English ("United Kingdom"), leaned to when nothing nearer is known; null: none. */
    static volatile String home;
    /** The same as its code ("gb"), for a search kept to it. */
    static volatile String homeIso;

    /** The country's English name from an ISO code ("gb" → "United Kingdom"); null when unknown. */
    static String countryName(String iso) {
        if (iso == null || iso.length() != 2) return null;
        String n = new java.util.Locale("", iso.toUpperCase(java.util.Locale.ROOT)).getDisplayCountry(java.util.Locale.ENGLISH);
        return n == null || n.isEmpty() || n.equalsIgnoreCase(iso) ? null : n;
    }

    static java.util.LinkedHashMap<String, List<Place>> grouped(List<Place> places, String query) {
        return grouped(places, query, null);
    }

    /**
     * 6.14 (Ali, a first-time user in London: "Tower Bridge" listed a village in Ireland above London's): a group with a
     * place within 300 km of {@code near} (the map's middle) comes before the others, after a city named in the words.
     */
    static java.util.LinkedHashMap<String, List<Place>> grouped(List<Place> places, String query, double[] near) {
        return grouped(places, query, near, false);
    }

    /**
     * 6.19.1: {@code local} (near is a point already placed): the groups in order of their nearest place to it, a city
     * named in the words still first, and in each group the nearest first.
     */
    static java.util.LinkedHashMap<String, List<Place>> grouped(List<Place> places, String query, double[] near,
                                                                 boolean local) {
        if (local && near != null) {
            String lq = " " + fold(query).replaceAll("[^\\p{L}\\p{N}]+", " ") + " ";
            java.util.Map<String, List<Place>> by = new java.util.HashMap<>();
            java.util.Map<String, Double> score = new java.util.HashMap<>();
            for (Place pl : places) {
                String key = heading(pl);
                double km = Astro.distance(near[0], near[1], pl.lat, pl.lon) / 1000.0;
                if (named(lq, pl.city, pl.name)) km -= 1e7;
                by.computeIfAbsent(key, k -> new ArrayList<>()).add(pl);
                score.merge(key, km, Math::min);
            }
            List<String> keys = new ArrayList<>(by.keySet());
            keys.sort((x, y) -> Double.compare(score.get(x), score.get(y)));
            java.util.LinkedHashMap<String, List<Place>> out = new java.util.LinkedHashMap<>();
            for (String k : keys) {
                List<Place> l = by.get(k);
                l.sort((x, y) -> Double.compare(Astro.distance(near[0], near[1], x.lat, x.lon),
                        Astro.distance(near[0], near[1], y.lat, y.lon)));
                out.put(k, l);
            }
            return out;
        }
        String q = " " + fold(query).replaceAll("[^\\p{L}\\p{N}]+", " ") + " ";
        java.util.Map<String, List<Place>> by = new java.util.HashMap<>();
        java.util.Map<String, Integer> score = new java.util.HashMap<>();
        // 6.28 (critique P3-12: "Riyadh, Kingdom Tower" listed London first): every place counts towards its group's
        // score, not only the first; the first was often the city's own article, which never counts as named
        for (Place pl : places) {
            String key = heading(pl);
            by.computeIfAbsent(key, k -> new ArrayList<>()).add(pl);
            boolean city = named(q, pl.city, pl.name);
            int s = pl.order;
            if (city) s -= 2000;
            else if (named(q, pl.country, pl.name)) s -= 1000;
            else if (near != null && Astro.distance(near[0], near[1], pl.lat, pl.lon) < 300_000) s -= 1500;
            // 6.38 (Ali in London: "Big Ben" listed peaks in Australia, the map zoomed out): the phone's own country next
            else if (home != null && !home.isEmpty() && home.equalsIgnoreCase(pl.country)) s -= 800;
            score.merge(key, s, Math::min);
        }
        List<String> keys = new ArrayList<>(by.keySet());
        keys.sort((x, y) -> Integer.compare(score.get(x), score.get(y)));
        java.util.LinkedHashMap<String, List<Place>> out = new java.util.LinkedHashMap<>();
        for (String k : keys) {
            List<Place> l = by.get(k);
            l.sort((x, y) -> Boolean.compare(x.name.equalsIgnoreCase(x.city), y.name.equalsIgnoreCase(y.city)));  // the city itself last
            out.put(k, l);
        }
        return out;
    }

    static String heading(Place pl) {
        if (pl.city.isEmpty() && pl.country.isEmpty()) return pl.detail.equals("Coordinates") ? "Coordinates" : "Other places";
        if (pl.city.isEmpty() || pl.city.equalsIgnoreCase(pl.country)) return pl.country;
        return pl.country.isEmpty() ? pl.city : pl.city + ", " + pl.country;
    }

    /**
     * The city or country is in the words. 6.14 (Ali: "Tower Bridge" named the Irish village of Tower): not when its words
     * are the place's own name's ("Tower" in "Tower Bridge").
     */
    private static boolean named(String q, String what, String name) {
        if (what == null || what.length() < 3) return false;
        String w = " " + fold(what).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
        if (!q.contains(w)) return false;
        String n = " " + fold(name == null ? "" : name).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
        return !n.contains(w) || q.replace(n.trim(), " ").contains(w);
    }

    private static String fold(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    static List<Place> parse(String json) throws org.json.JSONException {
        List<Place> out = new ArrayList<>();
        JSONArray a = new JSONArray(json);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String full = o.optString("display_name", "");
            String name = o.optString("name", "");
            if (name.isEmpty()) name = full.contains(",") ? full.substring(0, full.indexOf(',')) : full;
            String detail = full.startsWith(name + ", ") ? full.substring(name.length() + 2) : full;
            JSONObject ad = o.optJSONObject("address");
            if (ad != null) {                       // 5.11: short words for the row; the city and country head it
                String near = first(ad, name, "suburb", "neighbourhood", "quarter", "road", "village");
                detail = near == null ? "" : near;
            }
            Place pl = new Place(name, detail, o.getDouble("lat"), o.getDouble("lon"));
            if (ad != null) {
                pl.city = cleanCity(nz(first(ad, null, "city", "town", "village", "municipality", "county", "state")));
                pl.country = ad.optString("country", "");
                pl.iso = ad.optString("country_code", "");
            }
            pl.type = o.optString("type", "");
            pl.road = o.optString("category", o.optString("class", "")).equals("highway");
            if (pl.road) pl.type = "street";       // 6.37: "Primary", "Trunk" said nothing
            JSONObject shape = pl.road ? o.optJSONObject("geojson") : null;
            JSONArray line = shape == null || !"LineString".equals(shape.optString("type")) ? null : shape.optJSONArray("coordinates");
            for (int k = 1; line != null && k < line.length(); k++) {
                JSONArray a0 = line.optJSONArray(k - 1), b0 = line.optJSONArray(k);
                if (a0 != null && b0 != null && a0.length() > 1 && b0.length() > 1)
                    pl.stretches.add(new double[]{a0.getDouble(1), a0.getDouble(0), b0.getDouble(1), b0.getDouble(0)});
            }
            JSONObject x = o.optJSONObject("extratags");
            pl.height = x == null ? 0 : metres(x.optString("height", ""));
            if (bridge(pl.type) && pl.height < 15) pl.height = 0;
            pl.kind = kindOf(o.optString("category", o.optString("class", "")), o.optString("type", ""), x, pl.height);
            if (pl.kind == 5) {                     // 6.58: a peak's height tag is rarely its height over the land
                pl.ele = x == null ? Double.NaN : elevation(x.optString("ele", ""));
                if (pl.height > 0 && !Double.isNaN(pl.ele) && pl.height >= pl.ele - 1) pl.height = 0;   // ele given as height
            }
            out.add(pl);
        }
        return out;
    }

    /** 6.40 (blind run: Tower Bridge was "House, 9 m"): a bridge; a low height on one is its deck's or its clearance. */
    static boolean bridge(String type) {
        return type != null && type.toLowerCase(java.util.Locale.ROOT).matches(".*\\bbridge\\b.*");
    }

    /** 6.58: a name that says it is a mountain ("Mount Fuji", "Jabal Tuwaiq", "Monte Rosa", "Pico Duarte"…). */
    static boolean peakName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT);
        return n.matches("^(mount|mt\\.?|jabal|jebel|djebel|jbel|gebel|monte|mont|pico|pic|cerro|gunung|puncak|pizzo|piz|ben|sierra)\\s.*")
                || n.matches(".*\\s(mountain|peak|hill|berg|dagi|dağı|tepe|volcano)$")
                || n.matches("^(جبل|قمة|تل)\\s.*");
    }

    /** "2350", "2350 m", "2350.5": a top above the sea; NaN when it is not plain metres. */
    static double elevation(String v) {
        Matcher m = Pattern.compile("^\\s*(-?\\d{1,4}(?:\\.\\d+)?)\\s*(m)?\\s*$").matcher(v == null ? "" : v);
        return m.matches() ? Double.parseDouble(m.group(1)) : Double.NaN;
    }

    /** "330", "330 m", "324.5": metres; 0 when it is not a plain height (feet, ranges, words). */
    static double metres(String v) {
        Matcher m = Pattern.compile("^\\s*(\\d{1,4}(?:\\.\\d+)?)\\s*(m)?\\s*$").matcher(v);
        if (!m.matches()) return 0;
        double h = Double.parseDouble(m.group(1));
        return h >= 1 && h <= 2000 ? h : 0;
    }

    /**
     * What the place is, as one of the subject kinds (3.25, Ali and phase 3 B-05: every search pick was "a building
     * 30 m", the Eiffel Tower too): from the map's type, else from its height; -1 when neither says.
     */
    static int kindOf(String cls, String type, JSONObject extra, double height) {
        String manMade = extra == null ? "" : extra.optString("man_made", "");
        String t = type + "|" + manMade;
        if (bridge(t)) return 3;                        // the usual height of a building, with Change beside it
        if (t.matches(".*\\b(tower|mast|communications_tower|lighthouse|chimney|spire|minaret|obelisk|bell_tower|clock_tower)\\b.*")) return 4;
        // 6.58 (owner: "when selecting a mountain it assumed it was a tower"): Wikipedia says "mountain", "hill"… with no class
        if (cls.equals("natural") && type.matches("peak|volcano|hill|mountain_range|ridge|cliff|rock|saddle|massif")) return 5;
        if (type.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(mountain|mountains|mount|peak|summit|hill|hills|volcano|massif|ridge|mesa|butte|inselberg|monadnock)\\b.*")) return 5;
        if (cls.equals("natural") && type.equals("tree")) return 1;
        if (type.matches("house|detached|bungalow|hut|cabin")) return 2;
        if (type.matches(".*\\b(skyscraper|building|mosque|church|cathedral|palace|museum|hotel|stadium|castle|fort)\\b.*")) return 3;
        if (height > 0) {                               // the kind whose usual height is nearest, on a log scale
            int best = 0;
            for (int i = 0; i < FrameMath.KIND_HEIGHTS.length; i++)
                if (Math.abs(Math.log(height / FrameMath.KIND_HEIGHTS[i])) < Math.abs(Math.log(height / FrameMath.KIND_HEIGHTS[best]))) best = i;
            return best;
        }
        if (cls.equals("building") || cls.equals("amenity") || cls.equals("tourism") || cls.equals("historic")) return 3;
        return -1;
    }

    static String read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
        return b.toString("UTF-8");
    }

    /** "Al Shati, Jeddah": the neighbourhood and the city from a Nominatim reverse answer; null if it has neither. */
    static String placeName(String json) {
        try {
            org.json.JSONObject a = new org.json.JSONObject(json).optJSONObject("address");
            if (a == null) return null;
            String near = first(a, null, "suburb", "neighbourhood", "quarter", "village", "town", "hamlet");
            String city = first(a, near, "city", "town", "municipality", "county", "state");
            if (near == null) return city;
            return city == null ? near : near + ", " + city;
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** "Jeddah": the city (or town, village, county) alone, for grouping Saved by city (3.29); null if none. */
    static String cityName(String json) {
        try {
            org.json.JSONObject a = new org.json.JSONObject(json).optJSONObject("address");
            if (a == null) return null;
            return cleanCity(first(a, null, "city", "town", "village", "municipality", "county", "state"));
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** "Riyadh Governorate" reads "Riyadh" (3.33: a cover's name should fit). */
    static String cleanCity(String c) {
        if (c == null) return null;
        String s = c.replaceAll("(?i)\\s+(governorate|province|region|municipality|district|emirate)$", "")
                .replaceAll("^(محافظة|منطقة|أمانة)\\s+", "").trim();
        return s.isEmpty() ? c : s;
    }

    /** The first of these the address has, other than {@code not}. */
    private static String first(org.json.JSONObject o, String not, String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "");
            if (!v.isEmpty() && !v.equals(not)) return v;
        }
        return null;
    }

    /** The place's name and its city; both null on any failure, the city null when the answer names none. */
    interface Named { void name(String nameOrNull, String cityOrNull); }

    /** Names a point by its place: one request, answered on the main thread (null on any failure). */
    static final String USER_AGENT = "SunWhere/3.15 (Android; dev.qawalah.sunlighn)";

    static void reverse(double lat, double lon, Named cb) {
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            String name = null, city = null;
            boolean answered = false;
            try {
                java.net.URL url = new java.net.URL(String.format(java.util.Locale.US,
                        "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=14&accept-language=en&lat=%.6f&lon=%.6f", lat, lon));
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) url.openConnection();
                con.setRequestProperty("User-Agent", USER_AGENT);
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                if (con.getResponseCode() == 200) {
                    String json = read(con.getInputStream());
                    name = placeName(json);
                    city = cityName(json);
                    answered = true;
                }
                con.disconnect();
            } catch (java.io.IOException ignored) {
            }
            final String n = name, ci = answered && city == null ? "" : city;   // "": asked, and it names no city
            main.post(() -> cb.name(n, ci));
        }).start();
    }

    /**
     * 6.37 (Ali, 6.36.0: "Use my location" put You 2.1 km off Oxford Street and nothing said so): the street a point is
     * on, from Nominatim at street zoom; null when the answer names none.
     */
    static String roadName(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if ("highway".equals(o.optString("category", o.optString("class", "")))) {
                String n = o.optString("name", "");
                if (!n.isEmpty()) return n;
            }
            JSONObject ad = o.optJSONObject("address");
            String r = ad == null ? "" : ad.optString("road", "");
            return r.isEmpty() ? null : r;
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** 6.53: what stands at a point ("Big Ben"), from Nominatim at building zoom; null when it has no name of its own. */
    static String thingName(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String kind = o.optString("category", o.optString("class", ""));
            if (kind.equals("highway") || kind.equals("place") || kind.equals("boundary") || kind.equals("shop") || kind.equals("office")) return null;
            String n = o.optString("name", "");
            return n.isEmpty() || o.isNull("name") ? null : n;
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** One request, now (never on the main thread); null on any failure. */
    static String thingNow(double lat, double lon) {
        try {
            String json = get(new URL(String.format(java.util.Locale.US,
                    "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&accept-language=en&lat=%.6f&lon=%.6f", lat, lon)));
            return json == null ? null : thingName(json);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    interface Road { void road(String nameOrNull); }

    /** One request; answered on the main thread, null on any failure. */
    static void road(double lat, double lon, Road cb) {
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            String name = null;
            try {
                java.net.URL url = new java.net.URL(String.format(java.util.Locale.US,
                        "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=17&accept-language=en&lat=%.6f&lon=%.6f", lat, lon));
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) url.openConnection();
                con.setRequestProperty("User-Agent", USER_AGENT);
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                if (con.getResponseCode() == 200) name = roadName(read(con.getInputStream()));
                con.disconnect();
            } catch (java.io.IOException ignored) {
            }
            final String n = name;
            main.post(() -> cb.road(n));
        }).start();
    }

    /** 6.37: two street names are one street ("Oxford St" and "Oxford Street", accents and case aside). */
    static boolean sameRoad(String a, String b) {
        return roadKey(a).equals(roadKey(b));
    }

    private static String roadKey(String s) {
        String f = " " + fold(s).replaceAll("[^\\p{L}0-9 ]", " ") + " ";
        f = f.replace(" st ", " street ").replace(" rd ", " road ").replace(" ave ", " avenue ").replace(" blvd ", " boulevard ");
        return f.replaceAll("\\s+", " ").trim();
    }
}
