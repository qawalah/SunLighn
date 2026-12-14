package dev.qawalah.sunlighn;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The owner's map edits. 3.18: buildings the map lacks, added as boxes. 6.23 (owner: "adding 3d buildings by drawing
 * them, and adjusting existing map buildings' heights"): a building of your own is any outline, drawn corner by corner;
 * and a mapped building can be given its true height, or hidden. Kept on this phone only; they count in the sums like the
 * mapped ones (merged into every {@link Buildings.Area} handed out), stand up on the 3D map and are drawn on the flat one.
 */
final class UserBuildings {
    private UserBuildings() {}

    /** A building of your own: its outline in degrees and its height. {@code lat}, {@code lon} are its middle. */
    static final class Mine {
        final double[] la, lo;
        final double lat, lon, height;
        Mine(double[] la, double[] lo, double height) {
            this.la = la;
            this.lo = lo;
            this.height = height;
            double a = 0, b = 0;
            for (int i = 0; i < la.length; i++) {
                a += la[i] / la.length;
                b += lo[i] / lo.length;
            }
            lat = a;
            lon = b;
        }
        /** 3.18's box: a place, a width and a depth (metres), a turn clockwise from north (degrees), a height. */
        Mine(double lat, double lon, double width, double depth, double turn, double height) {
            this(box(lat, lon, width, depth, turn)[0], box(lat, lon, width, depth, turn)[1], height);
        }
        Mine withHeight(double h) { return new Mine(la, lo, h); }
    }

    /**
     * A mapped building changed (6.23): the tile's id (0 when the tile gives none), a point inside it, its outline (to
     * draw it and stand it up), and its new height, or hidden.
     */
    static final class Edit {
        final long id;
        final double lat, lon;
        final double[] la, lo;
        final double height, was;
        final boolean hidden, wasGuessed;
        Edit(long id, double lat, double lon, double[] la, double[] lo, double height, boolean hidden, double was, boolean wasGuessed) {
            this.id = id;
            this.lat = lat;
            this.lon = lon;
            this.la = la;
            this.lo = lo;
            this.height = height;
            this.hidden = hidden;
            this.was = was;
            this.wasGuessed = wasGuessed;
        }
    }

    private static final List<Mine> LIST = new ArrayList<>();
    private static final List<Edit> EDITS = new ArrayList<>();
    private static int version;
    /** Far ones are left out of a merge: the areas reach 5 km. */
    static final double REACH = 5000;

    static synchronized List<Mine> all() { return new ArrayList<>(LIST); }

    static synchronized List<Edit> edits() { return new ArrayList<>(EDITS); }

    static synchronized boolean empty() { return LIST.isEmpty() && EDITS.isEmpty(); }

    static synchronized int version() { return version; }

    static synchronized void load(Context c) {
        LIST.clear();
        EDITS.clear();
        android.content.SharedPreferences sp = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(sp.getString("my_buildings", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.has("pts")) {
                    double[][] p = points(o.getJSONArray("pts"));
                    if (p[0].length >= 3) LIST.add(new Mine(p[0], p[1], o.getDouble("h")));
                } else {
                    LIST.add(new Mine(o.getDouble("lat"), o.getDouble("lon"), o.getDouble("w"), o.getDouble("d"),
                            o.getDouble("t"), o.getDouble("h")));
                }
            }
        } catch (JSONException ignored) {
        }
        try {
            JSONArray a = new JSONArray(sp.getString("building_edits", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                double[][] p = points(o.getJSONArray("pts"));
                EDITS.add(new Edit(o.optLong("id"), o.getDouble("lat"), o.getDouble("lon"), p[0], p[1], o.optDouble("h", 0),
                        o.optBoolean("hide"), o.optDouble("was", Buildings.GUESS), o.optBoolean("wasg")));
            }
        } catch (JSONException ignored) {
        }
        version++;
    }

    private static double[][] points(JSONArray a) throws JSONException {
        int k = a.length() / 2;
        double[] la = new double[k], lo = new double[k];
        for (int i = 0; i < k; i++) {
            la[i] = a.getDouble(2 * i);
            lo[i] = a.getDouble(2 * i + 1);
        }
        return new double[][]{la, lo};
    }

    private static JSONArray points(double[] la, double[] lo) throws JSONException {
        JSONArray a = new JSONArray();
        for (int i = 0; i < la.length; i++) a.put(Math.round(la[i] * 1e7) / 1e7).put(Math.round(lo[i] * 1e7) / 1e7);
        return a;
    }

    private static void save(Context c) {
        JSONArray a = new JSONArray(), b = new JSONArray();
        try {
            for (Mine m : LIST) a.put(new JSONObject().put("pts", points(m.la, m.lo)).put("h", m.height));
            for (Edit e : EDITS) {
                b.put(new JSONObject().put("id", e.id).put("lat", e.lat).put("lon", e.lon).put("pts", points(e.la, e.lo))
                        .put("h", e.height).put("hide", e.hidden).put("was", e.was).put("wasg", e.wasGuessed));
            }
        } catch (JSONException ignored) {
        }
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("my_buildings", a.toString())
                .putString("building_edits", b.toString()).apply();
    }

    static synchronized void add(Context c, Mine m) {
        LIST.add(m);
        version++;
        save(c);
    }

    static synchronized void remove(Context c, Mine m) {
        if (LIST.remove(m)) {
            version++;
            save(c);
        }
    }

    /** Replaces one building of your own by another (a new height), in its place in the list. */
    static synchronized void replace(Context c, Mine old, Mine now) {
        int i = LIST.indexOf(old);
        if (i < 0) LIST.add(now); else LIST.set(i, now);
        version++;
        save(c);
    }

    /** Sets (or, with null, takes off) the edit of the mapped building this one is about. */
    static synchronized void setEdit(Context c, Edit was, Edit now) {
        if (was != null) EDITS.remove(was);
        if (now != null) {
            Edit same = editOf(now.id, now.lat, now.lon);
            if (same != null) EDITS.remove(same);
            EDITS.add(now);
        }
        version++;
        save(c);
    }

    /**
     * The edit of a mapped building whose outline holds this point. 6.23.1: never by the tile's id: OpenFreeMap packs many
     * buildings of a tile into one feature under one id, so an id stood for a whole block of buildings.
     */
    static synchronized Edit editOf(long id, double lat, double lon) {
        for (Edit e : EDITS) if (contains(e.la, e.lo, lat, lon, 0)) return e;
        return null;
    }

    /** The edit whose outline holds this point (within {@code slack} m), or null. */
    static Edit editAt(double lat, double lon, double slack) {
        for (Edit e : edits()) if (contains(e.la, e.lo, lat, lon, slack)) return e;
        return null;
    }

    /** The corners of a box as {lat[], lon[]}. */
    static double[][] box(double lat, double lon, double width, double depth, double turn) {
        double t = Math.toRadians(turn), cos = Math.cos(t), sin = Math.sin(t);
        double[] xs = {-width / 2, width / 2, width / 2, -width / 2}, ys = {-depth / 2, -depth / 2, depth / 2, depth / 2};
        double mLat = Math.toRadians(1) * FrameMath.EARTH_R, mLon = mLat * Math.cos(Math.toRadians(lat));
        double[] la = new double[4], lo = new double[4];
        for (int i = 0; i < 4; i++) {
            double e = xs[i] * cos + ys[i] * sin, n = -xs[i] * sin + ys[i] * cos;
            la[i] = lat + n / mLat;
            lo[i] = lon + e / mLon;
        }
        return new double[][]{la, lo};
    }

    /** The outline as {lat, lon} pairs, for drawing. */
    static double[][] outline(Mine m) {
        double[][] out = new double[m.la.length][];
        for (int i = 0; i < m.la.length; i++) out[i] = new double[]{m.la[i], m.lo[i]};
        return out;
    }

    /** Is the point inside the outline, or within {@code slack} metres of it? */
    static boolean contains(double[] la, double[] lo, double lat, double lon, double slack) {
        int k = la.length;
        if (k < 3) return false;
        double mLat = Math.toRadians(1) * FrameMath.EARTH_R, mLon = mLat * Math.cos(Math.toRadians(lat));
        double[] e = new double[k], n = new double[k];
        for (int i = 0; i < k; i++) {
            e[i] = (lo[i] - lon) * mLon;
            n[i] = (la[i] - lat) * mLat;
        }
        Buildings.B b = new Buildings.B(e, n, 0, false);
        return Buildings.inside(b, 0, 0) || (slack > 0 && Buildings.distanceTo(b, 0, 0) <= slack);
    }

    /** The building the owner added that holds this point (within {@code slack} metres of it), or null. */
    static Mine at(double lat, double lon, double slack) {
        for (Mine m : all()) if (contains(m.la, m.lo, lat, lon, slack)) return m;
        return null;
    }

    /** Hidden or changed: what the edits make of one mapped building (null: hidden). */
    static synchronized Buildings.Raw apply(Buildings.Raw r) {
        if (r == null || EDITS.isEmpty()) return r;
        Edit e = null;
        for (Edit x : EDITS) if (contains(r.lat, r.lon, x.lat, x.lon, 0)) { e = x; break; }
        if (e == null) return r;
        if (e.hidden) return null;
        return new Buildings.Raw(r.lat, r.lon, e.height, false, r.id);
    }

    private static double centre(double[] v) {
        double s = 0;
        for (double x : v) s += x / v.length;
        return s;
    }

    private static Buildings.Area lastBase, lastMerged;
    private static int lastVersion = -1;

    /** The area with the edits in it (the same object while nothing changed, so callers can compare). */
    static synchronized Buildings.Area merge(Buildings.Area a) {
        if (a == null || (LIST.isEmpty() && EDITS.isEmpty())) return a;
        if (a == lastBase && lastVersion == version) return lastMerged;
        List<Buildings.B> l = new ArrayList<>();
        for (Buildings.B b : a.list) {
            Edit e = EDITS.isEmpty() ? null : editFor(a, b);
            if (e == null) l.add(b);
            else if (!e.hidden) l.add(new Buildings.B(b.e, b.n, e.height, false, b.id));
        }
        for (Mine m : LIST) {
            if (Astro.distance(a.lat, a.lon, m.lat, m.lon) > REACH) continue;
            int k = m.la.length;
            double[] e = new double[k], n = new double[k];
            for (int i = 0; i < k; i++) {
                e[i] = a.east(m.lo[i]);
                n[i] = a.north(m.la[i]);
            }
            l.add(new Buildings.B(e, n, m.height, false));
        }
        lastBase = a;
        lastVersion = version;
        lastMerged = new Buildings.Area(a.lat, a.lon, a.bearing, l);
        return lastMerged;
    }

    /** The edit that is about this building of an area: by id, else its middle inside the edit's outline. */
    private static Edit editFor(Buildings.Area a, Buildings.B b) {
        for (Edit e : EDITS) if (Buildings.inside(b, a.east(e.lon), a.north(e.lat))) return e;
        return null;
    }

    /**
     * The edits as GeoJSON for the 3D map: every building of your own, and (6.23.1) the map's own buildings round each edit
     * ({@code mapped}: the tiles' buildings whose feature is left out of the map's layer, an edit applied to each), as
     * polygons with a height "h" and a "k" (0 yours, 1 changed, 2 as mapped).
     */
    static String geoJson(List<Buildings.Raw> mapped) {
        StringBuilder s = new StringBuilder("{\"type\":\"FeatureCollection\",\"features\":[");
        boolean first = true;
        for (Mine m : all()) first = feature(s, first, m.la, m.lo, m.height, 0);
        if (mapped != null) for (Buildings.Raw r : mapped) {
            Buildings.Raw e = apply(r);
            if (e != null) first = feature(s, first, e.lat, e.lon, e.height, e == r ? 2 : 1);
        }
        return s.append("]}").toString();
    }

    private static boolean feature(StringBuilder s, boolean first, double[] la, double[] lo, double h, int kind) {
        if (la.length < 3) return first;
        if (!first) s.append(',');
        s.append("{\"type\":\"Feature\",\"properties\":{\"h\":").append(h).append(",\"k\":").append(kind)
                .append("},\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[");
        for (int i = 0; i <= la.length; i++) {
            int j = i % la.length;
            if (i > 0) s.append(',');
            s.append('[').append(lo[j]).append(',').append(la[j]).append(']');
        }
        s.append("]]}}");
        return false;
    }
}
