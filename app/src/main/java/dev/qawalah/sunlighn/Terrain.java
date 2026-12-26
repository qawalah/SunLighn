package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Terrain shadows (6.55): what the hills and mountains leave in the shade, from the ground's heights and where the sun
 * (or the moon) is. The heights are the open Terrain Tiles on AWS (Mapzen, Tilezen Joerd: free, no key), pictures whose
 * colour is a height. For every spot of a grid over the map, the ground is followed towards the body, the earth's curve
 * taken off, until something stands higher than the body does. The same sums say when the hills hide the body from one
 * spot ({@link Skyline}).
 */
final class Terrain {
    private Terrain() {}

    /** The credit the tiles' makers ask for, in full (Settings); the map's own credit line names Mapzen. */
    static final String CREDIT = "Mapzen. ArcticDEM: DigitalGlobe, Inc., funded under National Science Foundation awards "
            + "1043681, 1559691 and 1542736. Australia © Commonwealth of Australia (Geoscience Australia) 2017. Austria © offene "
            + "Daten Österreichs, Digitales Geländemodell. Canada: Open Government Licence, Canada. Europe: Copernicus data "
            + "funded by the European Union, EU-DEM. ETOPO1: U.S. National Oceanic and Atmospheric Administration. Mexico: INEGI, "
            + "Continental relief, 2016. New Zealand © 2011 Crown copyright, Land Information New Zealand and the New Zealand "
            + "Government. Norway © Kartverket. United Kingdom © Environment Agency 2015. 3DEP, GMTED2010 and SRTM courtesy of the "
            + "U.S. Geological Survey.";

    /** Off in the screen tests, so they do not depend on the network. */
    static volatile boolean enabled = true;

    /** Further out than this (osmdroid's zoom) the map shows countries, and a hill's shadow is smaller than a pixel. */
    static final double LEAST_ZOOM = 9;
    /** The finest tiles asked for: about 19 m a pixel at the equator, as fine as most of the world is measured. */
    private static final int FINEST = 13;
    /** How far a shadow is looked for, metres. */
    static final double REACH = 60000;
    /** Half the sun's (and the moon's) width, degrees: the soft edge of a shadow. */
    private static final double HALF_DISC = 0.27;
    /**
     * A rise of less than the first, metres, over the ground in question is not a hill: roofs and noise in the heights,
     * which would speckle a flat city at sunset. Full from the second.
     */
    private static final double RISE_NONE = 12, RISE_FULL = 30;

    /** One tile's 256 x 256 heights in metres, row by row from the north; null when it cannot be had. */
    interface Source { float[] tile(int z, int x, int y); }

    // ---- places as parts of the world's square (Web Mercator, 0 to 1, y down) ----

    static double wx(double lon) { return (lon + 180) / 360; }

    static double wy(double lat) {
        double s = Math.sin(Math.toRadians(Math.max(-85, Math.min(85, lat))));
        return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
    }

    static double lon(double wx) { return wx * 360 - 180; }

    static double lat(double wy) { return Math.toDegrees(2 * Math.atan(Math.exp((0.5 - wy) * 2 * Math.PI)) - Math.PI / 2); }

    /** Metres from one side of the world's square to the other, at a latitude. */
    static double metres(double lat) { return 2 * Math.PI * FrameMath.EARTH_R * Math.cos(Math.toRadians(lat)); }

    /** A piece of the world's square. */
    static final class Box {
        final double x0, y0, x1, y1;
        Box(double x0, double y0, double x1, double y1) { this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1; }
        Box grown(double by) { return new Box(x0 - by, Math.max(0, y0 - by), x1 + by, Math.min(1, y1 + by)); }
        boolean holds(Box b) { return b.x0 >= x0 && b.y0 >= y0 && b.x1 <= x1 && b.y1 <= y1; }
        double wide() { return x1 - x0; }
        double tall() { return y1 - y0; }
        String key() { return x0 + "," + y0 + "," + x1 + "," + y1; }
    }

    // ---- the ground ----

    /** The heights of one zoom over a box, joined into one sheet. */
    private static final class Field {
        final double scale;           // pixels across the world
        final int px0, py0, w, h;
        final float[] v;              // NaN where a tile could not be had
        final Box box;
        float highest = Float.NEGATIVE_INFINITY;
        boolean whole = true;

        Field(Source src, int z, Box b) {
            int n = 1 << z;
            int tx0 = (int) Math.floor(b.x0 * n), tx1 = (int) Math.floor(b.x1 * n);
            int ty0 = Math.max(0, (int) Math.floor(b.y0 * n)), ty1 = Math.min(n - 1, (int) Math.floor(b.y1 * n));
            scale = 256.0 * n;
            px0 = tx0 * 256;
            py0 = ty0 * 256;
            w = (tx1 - tx0 + 1) * 256;
            h = (ty1 - ty0 + 1) * 256;
            v = new float[w * h];
            box = b;
            for (int ty = ty0; ty <= ty1; ty++) {
                for (int tx = tx0; tx <= tx1; tx++) {
                    float[] t = src.tile(z, Math.floorMod(tx, n), ty);
                    int ox = (tx - tx0) * 256, oy = (ty - ty0) * 256;
                    if (t == null) whole = false;
                    for (int y = 0; y < 256; y++) {
                        int at = (oy + y) * w + ox;
                        if (t == null) Arrays.fill(v, at, at + 256, Float.NaN);
                        else System.arraycopy(t, y * 256, v, at, 256);
                    }
                    if (t != null) for (float f : t) if (f > highest) highest = f;
                }
            }
        }

        /** The height at a point of the world's square, between its four pixels; NaN outside or unknown. */
        float at(double x, double y) {
            double gx = x * scale - px0 - 0.5, gy = y * scale - py0 - 0.5;
            int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy);
            if (ix < 0) { ix = 0; gx = Math.max(gx, 0); if (x * scale < px0) return Float.NaN; }
            if (iy < 0) { iy = 0; gy = Math.max(gy, 0); if (y * scale < py0) return Float.NaN; }
            if (ix >= w - 1) { if (x * scale > px0 + w) return Float.NaN; ix = w - 2; gx = Math.min(gx, w - 1); }
            if (iy >= h - 1) { if (y * scale > py0 + h) return Float.NaN; iy = h - 2; gy = Math.min(gy, h - 1); }
            float fx = (float) (gx - ix), fy = (float) (gy - iy);
            int i = iy * w + ix;
            return (v[i] * (1 - fx) + v[i + 1] * fx) * (1 - fy) + (v[i + w] * (1 - fx) + v[i + w + 1] * fx) * fy;
        }
    }

    /**
     * The ground for a box: fine over the box itself, coarser 10 km round it, coarser still out to {@link #REACH}. A far
     * mountain's shadow needs its outline, not its rocks, and that keeps it to about a dozen small pictures.
     */
    static final class Land {
        private final Field[] f;      // the finest first
        private final double[] px;    // metres a pixel
        final float highest;
        final boolean whole;

        Land(Source src, Box b, double cell) {
            double m = metres(lat((b.y0 + b.y1) / 2));
            int z = (int) Math.floor(Math.log(1 / (cell * 256)) / Math.log(2) + 0.5);
            z = Math.max(5, Math.min(FINEST, z));
            List<Field> l = new ArrayList<>();
            l.add(new Field(src, z, b));
            int far = Math.max(5, Math.min(z - 1, 8));
            if (z - 3 > far) l.add(new Field(src, z - 3, b.grown(10000 / m)));
            l.add(new Field(src, far, b.grown(REACH / m)));
            f = l.toArray(new Field[0]);
            px = new double[f.length];
            float top = Float.NEGATIVE_INFINITY;
            boolean all = true;
            for (int i = 0; i < f.length; i++) {
                px[i] = m / f[i].scale;
                top = Math.max(top, f[i].highest);
                all &= f[i].whole;
            }
            highest = top;
            whole = all;
        }

        /** The height at a point, from the finest sheet that has it, not finer than a step of {@code step} metres needs. */
        float at(double x, double y, double step) {
            for (int i = 0; i < f.length; i++) {
                if (i + 1 < f.length && px[i + 1] < step * 0.7) continue;
                float h = f[i].at(x, y);
                if (!Float.isNaN(h)) return h;
            }
            return Float.NaN;
        }

        double finest() { return px[0]; }
    }

    // ---- the shade ----

    /** How much of each spot of the grid is in the shade, 0 to 255, row by row from the north-west; null: nothing known. */
    static byte[] shade(Land land, Box b, int w, int h, double az, double alt) {
        if (land.highest == Float.NEGATIVE_INFINITY) return null;
        byte[] out = new byte[w * h];
        java.util.stream.IntStream.range(0, h).parallel().forEach(y -> {
            double wy = b.y0 + b.tall() * (y + 0.5) / h, m = metres(lat(wy));
            for (int x = 0; x < w; x++) {
                double wx = b.x0 + b.wide() * (x + 0.5) / w;
                float g = land.at(wx, wy, 0);
                if (Float.isNaN(g)) continue;
                out[y * w + x] = (byte) Math.round(255 * hidden(land, wx, wy, g, m, az, alt));
            }
        });
        double cell = metres(lat((b.y0 + b.y1) / 2)) * b.wide() / w;
        clean(out, w, h, (int) (SPECK / (cell * cell)));
        return out;
    }

    /** A patch of shade smaller than this, square metres, is a tower's in the heights, not a hill's. */
    private static final double SPECK = 60000;

    /** Takes out the patches of fewer than {@code least} spots, but for those the box's edge cuts. */
    static void clean(byte[] s, int w, int h, int least) {
        if (least < 2) return;
        boolean[] seen = new boolean[s.length];
        int[] stack = new int[s.length];
        for (int i = 0; i < s.length; i++) {
            if (s[i] == 0 || seen[i]) continue;
            int n = 0, top = 0;                      // stack[0..n) is the patch, stack[top..n) still to look round
            boolean edge = false;
            stack[n++] = i;
            seen[i] = true;
            while (top < n) {
                int q = stack[top++], x = q % w, y = q / w;
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) { edge = true; }
                for (int k = 0; k < 4; k++) {
                    int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                    int j = ny * w + nx;
                    if (s[j] == 0 || seen[j]) continue;
                    seen[j] = true;
                    stack[n++] = j;
                }
            }
            if (!edge && n < least) for (int k = 0; k < n; k++) s[stack[k]] = 0;
        }
    }

    /** How much of the body the land hides from a spot, 0 to 1, its eye on the ground {@code g}. */
    private static double hidden(Land land, double wx, double wy, double g, double m, double az, double alt) {
        double sin = Math.sin(Math.toRadians(az)) / m, cos = Math.cos(Math.toRadians(az)) / m;
        double lo = Math.tan(Math.toRadians(alt - HALF_DISC)), hi = Math.tan(Math.toRadians(alt + HALF_DISC));
        double fine = land.finest(), worst = 0, most = 0, from = 0;
        for (double d = fine * 1.5; d <= REACH; d += Math.max(fine, d * STEP)) {
            double bend = d * d * CURVE;
            if ((land.highest - bend - g) < d * lo) break;             // nothing here is high enough so far out
            float t = land.at(wx + sin * d, wy - cos * d, d * STEP);
            if (Float.isNaN(t)) continue;
            double rise = t - bend - g;
            if (rise <= RISE_NONE) continue;
            worst = Math.max(worst, cut(rise, d, lo, hi));
            if (worst >= 1) return 1;
            if (rise / d > most) {
                most = rise / d;
                from = d;
            }
        }
        // The crest may stand between two steps: looked for round the highest one, or a shadow's tip comes out as a saw
        if (most > lo * 0.6) {
            double step = Math.max(fine, from * STEP);
            for (int i = -4; i <= 4 && worst < 1; i++) {
                double d = from + step * i / 5;
                float t = i == 0 || d <= 0 ? Float.NaN : land.at(wx + sin * d, wy - cos * d, d * STEP);
                if (!Float.isNaN(t)) worst = Math.max(worst, cut(t - d * d * CURVE - g, d, lo, hi));
            }
        }
        return worst;
    }

    /** Each step towards the body is this much of the way so far (never less than a pixel of the finest heights). */
    private static final double STEP = 0.04;

    /** How much of the body something {@code rise} metres over you and {@code d} metres away covers, 0 to 1. */
    private static double cut(double rise, double d, double lo, double hi) {
        if (rise <= RISE_NONE) return 0;
        return Math.max(0, Math.min(1, (rise / d - lo) / (hi - lo))) * Math.min(1, (rise - RISE_NONE) / (RISE_FULL - RISE_NONE));
    }

    private static final double CURVE = (1 - FrameMath.REFRACTION_K) / (2 * FrameMath.EARTH_R);

    /** How dark the shade is, 0 to 1: gone as the body sets, full from 2 degrees up; the moon's is faint. */
    static double strength(double alt, boolean moon) {
        double s = Math.max(0, Math.min(1, (alt + 0.3) / 2.3));
        return moon ? s * 0.45 : s;
    }

    /** How high the hills stand all round one spot, a degree at a time. */
    static final class Skyline {
        final double lat, lon;
        final double[] up = new double[360];

        Skyline(Land land, double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
            double x = wx(lon), y = wy(lat), m = metres(lat), g = land.at(x, y, 0), eye = g + FrameMath.EYE;
            for (int a = 0; a < 360; a++) {
                double sin = Math.sin(Math.toRadians(a)) / m, cos = Math.cos(Math.toRadians(a)) / m, best = 0;
                for (double d = 100; d <= REACH && !Double.isNaN(g); d += Math.max(land.finest(), d * 0.03)) {
                    double t = land.at(x + sin * d, y - cos * d, d * 0.03);
                    if (Double.isNaN(t)) continue;
                    double rise = t - d * d * CURVE - eye;
                    if (rise > (RISE_NONE + RISE_FULL) / 2) best = Math.max(best, Math.toDegrees(Math.atan2(rise, d)));
                }
                up[a] = best;
            }
        }

        double at(double az) {
            double a = ((az % 360) + 360) % 360;
            int i = (int) a;
            return up[i % 360] * (1 - (a - i)) + up[(i + 1) % 360] * (a - i);
        }

        /** Is a body there up, but behind the hills? */
        boolean hides(double az, double alt) { return alt > 0 && alt < at(az); }
    }

    // ---- fetching ----

    private static final int KEPT = 48;
    private static final Map<String, float[]> MEMORY = new LinkedHashMap<String, float[]>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, float[]> e) { return size() > KEPT; }
    };
    private static final Map<String, Long> FAILED = new HashMap<>();
    private static final long DISK = 60L * 1024 * 1024;
    /** For the tests: where the heights come from instead of the network. */
    static volatile Source testSource;

    static Source source(Context c) {
        if (testSource != null) return testSource;
        final File dir = new File(c.getCacheDir(), "terrain");
        return (z, x, y) -> tile(dir, z, x, y);
    }

    private static float[] tile(File dir, int z, int x, int y) {
        String k = z + "_" + x + "_" + y;
        synchronized (MEMORY) {
            float[] t = MEMORY.get(k);
            if (t != null) return t;
            Long f = FAILED.get(k);
            if (f != null && System.currentTimeMillis() - f < 60000) return null;
        }
        float[] t = null;
        File file = new File(dir, k + ".png");
        try {
            byte[] raw = file.isFile() ? bytes(new FileInputStream(file)) : null;
            if (raw != null) t = decode(raw, z, x, y);
            if (t == null) {
                HttpURLConnection h = (HttpURLConnection) new URL("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/"
                        + z + "/" + x + "/" + y + ".png").openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(12000);
                h.setRequestProperty("User-Agent", Places.USER_AGENT);
                raw = bytes(h.getInputStream());
                t = decode(raw, z, x, y);
                if (t != null) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                    File part = new File(dir, k + ".part");
                    try (FileOutputStream o = new FileOutputStream(part)) { o.write(raw); }
                    //noinspection ResultOfMethodCallIgnored
                    part.renameTo(file);
                }
            }
        } catch (Exception ignored) {
            // no network: no terrain shadows there, asked again in a minute
        }
        synchronized (MEMORY) {
            if (t == null) FAILED.put(k, System.currentTimeMillis());
            else { MEMORY.put(k, t); FAILED.remove(k); }
        }
        return t;
    }

    private static byte[] bytes(InputStream from) throws java.io.IOException {
        try (InputStream in = from) {
            ByteArrayOutputStream o = new ByteArrayOutputStream(140000);
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    private static float[] decode(byte[] raw, int z, int x, int y) {
        Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length);
        if (b == null || b.getWidth() != 256 || b.getHeight() != 256) return null;
        int[] px = new int[65536];
        b.getPixels(px, 0, 256, 0, 0, 256, 256);
        b.recycle();
        float[] t = new float[65536];
        for (int i = 0; i < t.length; i++) t[i] = height(px[i]);
        seaLevel(t, z, x, y);
        return t;
    }

    /** A pixel's height: red x 256 + green + blue / 256, less 32768 metres. */
    static float height(int rgb) { return ((rgb >> 16) & 255) * 256f + ((rgb >> 8) & 255) + (rgb & 255) / 256f - 32768f; }

    /** Land under the sea's level, {south, west, north, east}: the Dead Sea, Qattara, Danakil, Turpan, Salton, Death Valley. */
    private static final double[][] LOW = {{30.4, 35.0, 33.1, 35.8}, {28.4, 26.0, 30.6, 29.2}, {12.5, 40.0, 14.9, 41.0},
            {42.2, 88.0, 43.3, 90.5}, {32.4, -116.4, 33.9, -115.0}, {35.5, -117.4, 37.0, -116.3}};

    /** The tiles hold the sea's floor too; its shadows fall on the water, so the sea is level (land below it is kept). */
    static void seaLevel(float[] t, int z, int x, int y) {
        double n = 1 << z, west = lon(x / n), east = lon((x + 1) / n), north = lat(y / n), south = lat((y + 1) / n);
        double[] low = null;
        for (double[] l : LOW) if (north > l[0] && south < l[2] && east > l[1] && west < l[3]) low = l;
        for (int i = 0; i < t.length; i++) {
            if (t[i] >= 0) continue;
            if (low != null) {
                double la = lat((y + (i / 256 + 0.5) / 256) / n), lo = lon((x + (i % 256 + 0.5) / 256) / n);
                if (la > low[0] && la < low[2] && lo > low[1] && lo < low[3]) continue;
            }
            t[i] = 0;
        }
    }

    /** The oldest pictures go when the folder holds more than {@link #DISK}. */
    private static void tidy(Context c) {
        File[] all = new File(c.getCacheDir(), "terrain").listFiles();
        if (all == null) return;
        long sum = 0;
        for (File f : all) sum += f.length();
        if (sum <= DISK) return;
        Arrays.sort(all, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File f : all) {
            if (sum <= DISK * 3 / 4) break;
            sum -= f.length();
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** Several tiles at once, so a new place does not wait for them one after another. */
    static void warm(Source s, Box b, double cell) {
        final List<int[]> want = new ArrayList<>();
        new Land((z, x, y) -> { want.add(new int[]{z, x, y}); return null; }, b, cell);
        ExecutorService four = Executors.newFixedThreadPool(4);
        List<Future<?>> all = new ArrayList<>();
        for (int[] t : want) all.add(four.submit(() -> s.tile(t[0], t[1], t[2])));
        for (Future<?> f : all) {
            try {
                f.get();
            } catch (Exception ignored) { /* that tile is missing */ }
        }
        four.shutdown();
    }

    // ---- asked for by the map ----

    /** A picture of the shade over a box, asked for by the map. */
    static final class Ask {
        final Box box;
        final int w, h;
        final double az, alt;
        final Done done;
        Ask(Box box, int w, int h, double az, double alt, Done done) {
            this.box = box; this.w = w; this.h = h; this.az = az; this.alt = alt; this.done = done;
        }
    }

    /** On the main thread; null when no height is known there. */
    interface Done { void shaded(byte[] shade, Ask a); }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "terrain");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.setDaemon(true);
        return t;
    });
    private static final AtomicReference<Ask> NEXT = new AtomicReference<>();
    private static String landFor = "";              // the box the kept land is of (the worker's own)
    private static Land land;

    /** Only the last one asked for is worked out: while a time is dragged the ones between are passed over. */
    static void ask(Context c, Ask a) {
        if (!enabled) return;
        final Context app = c.getApplicationContext();
        NEXT.set(a);
        WORK.execute(() -> {
            Ask q = NEXT.getAndSet(null);
            if (q == null) return;
            byte[] s = null;
            try {
                s = shade(landOf(app, q.box), q.box, q.w, q.h, q.az, q.alt);
            } catch (Throwable t) {                  // a nicety: never the reason the app ends
                CrashLog.caught(app, "terrain", t);
            }
            final byte[] got = s;
            new Handler(Looper.getMainLooper()).post(() -> q.done.shaded(got, q));
        });
    }

    /** Forgets what is asked for (the shade is no longer wanted). */
    static void drop() { NEXT.set(null); }

    private static Land landOf(Context c, Box b) {
        String k = b.key();
        if (land != null && land.whole && k.equals(landFor)) return land;
        Source s = source(c);
        double cell = Math.max(b.wide(), b.tall()) / GRID;
        if (testSource == null) warm(s, b, cell);
        land = new Land(s, b, cell);
        landFor = k;
        if (testSource == null) tidy(c);
        return land;
    }

    /** The grid's longer side: full, and while the time is being dragged. */
    static final int GRID = 256, QUICK = 112;

    interface Seen { void seen(Skyline s); }

    /** The hills round a spot, in the background; not called when their heights cannot be had. */
    static void skyline(Context c, double lat, double lon, Seen seen) {
        if (!enabled) return;
        final Context app = c.getApplicationContext();
        WORK.execute(() -> {
            Skyline s = null;
            try {
                double r = 1500 / metres(lat), x = wx(lon), y = wy(lat);
                Box b = new Box(x - r, y - r, x + r, y + r);
                Source src = source(app);
                if (testSource == null) warm(src, b, 2 * r / GRID);
                Land l = new Land(src, b, 2 * r / GRID);
                if (!Float.isNaN(l.at(x, y, 0))) s = new Skyline(l, lat, lon);
            } catch (Throwable t) {
                CrashLog.caught(app, "skyline", t);
            }
            final Skyline got = s;
            if (got != null) new Handler(Looper.getMainLooper()).post(() -> seen.seen(got));
        });
    }
}
