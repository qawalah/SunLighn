package dev.qawalah.sunlighn;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What is on the ground at a point: land you can stand on, water, or a building. Read from the colour of the
 * standard OpenStreetMap picture of that place (the same map the app shows), so it needs no other service and
 * knows the sea, rivers and lakes alike. It is a good guess, not a survey: without a network the answer is
 * UNKNOWN and nothing is ruled out.
 */
final class Ground {
    private Ground() {}

    static final int UNKNOWN = 0, LAND = 1, WATER = 2, BUILDING = 3;
    static final int OVERLAY = 4;   // a line or a name drawn over the ground: says nothing about it
    /** Off in the computer's screen tests (4.8): with a network the real map's water would refuse their spots. */
    static volatile boolean enabled = true;

    /** What is on the ground at a point (one of the above). Called off the main thread. */
    interface Fn { int at(double lat, double lon); }
    private static final int ZOOM = 15;          // about 4 m a pixel: one picture covers a square kilometre
    /**
     * 6.42: at zoom 15 names, banks and ferry lines cover the river, and the square between them reads as land. A spot that
     * reads as land with water or such a line in it is read again here, at about 40 cm a pixel. Measured on four rivers:
     * of 70 such spots 18 were water (a pier, where you can stand, stays land).
     */
    private static final int CLOSE = 18;

    private static final Map<String, Bitmap> TILES = new LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 24; }
    };

    /** The colours the standard map paints water and buildings in. */
    static int classify(int argb) {
        if (near(argb, 0xAAD3DF, 14)) return WATER;
        if (near(argb, 0xD9D0C9, 9) || near(argb, 0xC4B9AE, 9)) return BUILDING;
        // Over a river the map draws ferry routes, piers' names and their soft edges: violet lines (OVERLAY, left out
        // of the count) and pale blues blended with the water. No land is painted blue, so a blue tint is water.
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        if (b - r >= 20 && b >= g) return b - g >= 30 ? OVERLAY : WATER;
        return LAND;
    }

    private static boolean near(int c, int rgb, int tol) {
        return Math.abs(((c >> 16) & 0xFF) - ((rgb >> 16) & 0xFF)) <= tol && Math.abs(((c >> 8) & 0xFF) - ((rgb >> 8) & 0xFF)) <= tol
                && Math.abs((c & 0xFF) - (rgb & 0xFF)) <= tol;
    }

    /** From a small patch of the map round the point: water or building if most of it is, else land. */
    /**
     * 5.0.2: is a spot inside a building? The real outlines decide when they could be read ({@code outlines}); the map's
     * colours only when not, since a narrow street between roofs reads as "building" in a 25 m square.
     */
    static boolean inBuilding(int verdict, boolean outlines, boolean inOutline) {
        return outlines ? inOutline : verdict == BUILDING || inOutline;
    }

    static int verdict(int water, int building, int total) {
        if (total == 0) return UNKNOWN;
        if (water * 10 >= total * 4) return WATER;
        if (building * 2 >= total) return BUILDING;
        return LAND;
    }

    /** Asks the map. Blocks on the network the first time a square is needed: call it off the main thread. */
    static int at(double lat, double lon, String userAgent) {
        if (!enabled) return UNKNOWN;
        int[] c = count(lat, lon, ZOOM, 3, userAgent);
        if (c == null) return UNKNOWN;
        int v = verdict(c[0], c[1], c[2]);
        if (v != LAND && v != UNKNOWN || c[0] + c[3] == 0) return v;
        int[] close = count(lat, lon, CLOSE, 24, userAgent);
        return close == null || close[2] == 0 ? v : verdict(close[0], close[1], close[2]);
    }

    /** How many of the picture's points within {@code half} pixels are {water, building, all counted, lines over it}. */
    private static int[] count(double lat, double lon, int zoom, int half, String userAgent) {
        double n = Math.pow(2, zoom);
        double fx = (lon + 180) / 360 * n;
        double r = Math.toRadians(Math.max(-85, Math.min(85, lat)));
        double fy = (1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * n;
        int tx = (int) Math.floor(fx), ty = (int) Math.floor(fy);
        Bitmap b = tile(zoom, tx, ty, userAgent);
        if (b == null) return null;
        int px = (int) ((fx - tx) * b.getWidth()), py = (int) ((fy - ty) * b.getHeight());
        int water = 0, building = 0, total = 0, over = 0;
        for (int dx = -half; dx <= half; dx++) {    // about 25 m square round the point
            for (int dy = -half; dy <= half; dy++) {
                int x = px + dx, y = py + dy;
                if (x < 0 || y < 0 || x >= b.getWidth() || y >= b.getHeight()) continue;
                int k = classify(b.getPixel(x, y));
                if (k == OVERLAY) { over++; continue; }
                total++;
                if (k == WATER) water++;
                else if (k == BUILDING) building++;
            }
        }
        return new int[]{water, building, total, over};
    }

    private static Bitmap tile(int zoom, int x, int y, String userAgent) {
        String key = zoom + "/" + x + "/" + y;
        synchronized (TILES) {
            Bitmap b = TILES.get(key);
            if (b != null) return b;
        }
        try {
            HttpURLConnection h = (HttpURLConnection) new URL("https://tile.openstreetmap.org/" + key + ".png")
                    .openConnection();
            h.setRequestProperty("User-Agent", userAgent);
            h.setConnectTimeout(6000);
            h.setReadTimeout(6000);
            try (InputStream in = h.getInputStream()) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null) synchronized (TILES) { TILES.put(key, b); }
                return b;
            }
        } catch (Exception e) {
            return null;
        }
    }
}
