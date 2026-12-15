package dev.qawalah.sunwhere.server;

import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Inflater;

/**
 * Reads the app's shot link code (the app's {@code ShotLink}, version 1): deflated, URL-safe base64, fields split by "|".
 * The web map needs only where you stand, the subject, the moment and the body, to put a published shot on the map.
 */
final class ShotCode {
    private ShotCode() {}

    record Shot(double youLat, double youLon, double subLat, double subLon, int mode, double height, int kind,
                long timeMs, boolean moon, String name, String subject) {}

    /** The shot a code holds, or null when it is not one. */
    static Shot read(String code) {
        if (code == null || code.isEmpty() || code.length() > 4000) return null;
        try {
            byte[] raw = Base64.getUrlDecoder().decode(code.replace('=', ' ').trim());
            Inflater inf = new Inflater(true);
            inf.setInput(raw);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[256];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
                if (out.size() > 8192) { inf.end(); return null; }
            }
            inf.end();
            String[] f = out.toString(StandardCharsets.UTF_8).split("\\|", -1);
            if (f.length < 14 || !f[0].equals("1")) return null;
            double yl = Double.parseDouble(f[2]), yo = Double.parseDouble(f[3]);
            double sl = Double.parseDouble(f[4]), so = Double.parseDouble(f[5]);
            if (Math.abs(yl) > 90 || Math.abs(sl) > 90 || Math.abs(yo) > 180 || Math.abs(so) > 180) return null;
            return new Shot(yl, yo, sl, so, Integer.parseInt(f[6]) == 1 ? 1 : 0,
                    Math.max(0, Math.min(9000, Double.parseDouble(f[7]))), Math.max(0, Math.min(5, Integer.parseInt(f[8]))),
                    Math.max(0, Long.parseLong(f[9])), f[10].equals("1"),
                    URLDecoder.decode(f[1], StandardCharsets.UTF_8), URLDecoder.decode(f[11], StandardCharsets.UTF_8));
        } catch (RuntimeException | java.util.zip.DataFormatException e) {
            return null;                                     // includes NumberFormatException and bad base64
        }
    }
}
