package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * A shot read from its share code (0.11), as the app's ShotLink packs it: where you stand, the subject, the moment, the
 * body. {@link #decode} gives null for anything that is not a shot.
 */
final class Shot {
    static final String[] KINDS = {"person", "tree", "house", "building", "tower", "peak"};
    private static final int MAX_BYTES = 8192;
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Another subject of the same picture (the app's Describe it: "between two towers"). */
    record Thing(String name, double lat, double lon) {}

    String code, name, subject;
    double youLat, youLon, subLat, subLon, height;
    int mode, kind;
    /** The moment in milliseconds, 0 for a line saved with no time. */
    long time;
    boolean moon, both;
    /** The subject point is only the gap between {@link #things}: nothing stands there. */
    boolean gap;
    final List<Thing> things = new ArrayList<>();

    /** From where you stand to the subject. */
    double bearing() { return Astro.bearing(youLat, youLon, subLat, subLon); }

    double distance() { return Astro.distance(youLat, youLon, subLat, subLon); }

    static Shot decode(String code) {
        if (code == null || code.isEmpty() || code.length() > 3000) return null;
        try {
            String[] f = inflate(Base64.getUrlDecoder().decode(code)).split("\\|", -1);
            if (f.length < 14 || !f[0].equals("1")) return null;
            Shot s = new Shot();
            s.code = code;
            s.name = clean(f[1]);
            s.youLat = number(f[2], 90);
            s.youLon = number(f[3], 180);
            s.subLat = number(f[4], 90);
            s.subLon = number(f[5], 180);
            s.mode = Integer.parseInt(f[6]) == 1 ? 1 : 0;
            s.height = Math.max(0, Math.min(9000, number(f[7], 1e9)));
            s.kind = Math.max(0, Math.min(KINDS.length - 1, Integer.parseInt(f[8])));
            s.time = Long.parseLong(f[9]);
            if (s.time < 0 || s.time > 4_102_444_800_000L) s.time = 0;           // past 2100: not a moment
            s.moon = f[10].equals("1");
            s.subject = clean(f[11]);
            if (f.length >= 17) {
                s.readThings(URLDecoder.decode(f[14], StandardCharsets.UTF_8));
                s.gap = !s.things.isEmpty() && f[15].equals("1");
                s.both = f[16].equals("1");
            }
            return s;
        } catch (IllegalArgumentException | DataFormatException e) {
            return null;                                                         // NumberFormatException too
        }
    }

    private static String inflate(byte[] raw) throws DataFormatException {
        Inflater inf = new Inflater(true);
        try {
            inf.setInput(raw);
            byte[] out = new byte[MAX_BYTES + 1];
            int n = 0;
            while (!inf.finished() && n < out.length) {
                int k = inf.inflate(out, n, out.length - n);
                if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                n += k;
            }
            if (n > MAX_BYTES) throw new DataFormatException("too long for a shot");
            return new String(out, 0, n, StandardCharsets.UTF_8);
        } finally {
            inf.end();
        }
    }

    private void readThings(String extras) {
        if (extras.isEmpty()) return;
        try {
            for (JsonNode o : JSON.readTree(extras)) {
                double lat = o.path("lat").asDouble(Double.NaN), lon = o.path("lon").asDouble(Double.NaN);
                if (Math.abs(lat) <= 90 && Math.abs(lon) <= 180 && things.size() < 6)
                    things.add(new Thing(tidy(o.path("n").asText("")), lat, lon));
            }
        } catch (java.io.IOException e) {
            things.clear();
        }
    }

    private static double number(String s, double max) {
        double d = Double.parseDouble(s);
        if (!(Math.abs(d) <= max)) throw new NumberFormatException(s);           // NaN too
        return d;
    }

    private static String clean(String s) { return tidy(URLDecoder.decode(s, StandardCharsets.UTF_8)); }

    /** One line, no control characters (a line break or a bidi override would break an attribute's or a calendar's look). */
    static String tidy(String s) {
        String t = s.replaceAll("[\\p{Cc}\\u2028\\u2029\\u202A-\\u202E\\u2066-\\u2069]+", " ").trim();
        return t.length() > 100 ? t.substring(0, 100).trim() : t;
    }
}
