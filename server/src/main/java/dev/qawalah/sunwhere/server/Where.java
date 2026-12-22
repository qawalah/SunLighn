package dev.qawalah.sunwhere.server;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Where a shot's subject is, read from its share code (0.11), rounded to 0.01 degree (about a kilometre). */
final class Where {
    private Where() {}

    /** {lat, lon}, or null when the code is not a shot. Where the photographer stands is never read. */
    static double[] subject(String code) {
        Inflater inf = new Inflater(true);
        try {
            inf.setInput(Base64.getUrlDecoder().decode(code));
            byte[] out = new byte[8192];                    // a shot is about 200 bytes; a longer one is not a shot
            int n = 0;
            while (!inf.finished() && n < out.length) {
                int k = inf.inflate(out, n, out.length - n);
                if (k == 0) break;
                n += k;
            }
            String[] f = new String(out, 0, n, StandardCharsets.UTF_8).split("\\|", -1);
            if (f.length < 14 || !f[0].equals("1")) return null;
            double lat = Double.parseDouble(f[4]), lon = Double.parseDouble(f[5]);
            if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) return null;
            return new double[]{Math.round(lat * 100) / 100.0, Math.round(lon * 100) / 100.0};
        } catch (IllegalArgumentException | DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }
}
