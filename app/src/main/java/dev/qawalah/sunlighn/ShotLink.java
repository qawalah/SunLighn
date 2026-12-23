package dev.qawalah.sunlighn;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * A shot as a link (3.18, owner: "make the shots shareable by a link that the other person can get and save"). The
 * shot's own words (line, moment, name, subject, framing) are packed into one short code and sent as a web address
 * whose page opens the app, or straight as {@code sunwhere://shot?d=CODE}. 6.41 (owner: "the sharable links were shit"): the
 * server keeps the code and gives a short address, {@code /s/k3Xr9TqB}, that a chat shows with the shot's own picture and
 * words; with no network the long address goes out, which holds everything itself. No account.
 */
final class ShotLink {
    private ShotLink() {}

    /** The page of a shared shot. */
    static final String PAGE = "https://sunwhere.fly.dev/s/";
    static final String SCHEME = "sunwhere";
    private static final String VERSION = "1";

    /** The long address: the shot in the address itself, read by the server only to draw its page and preview. */
    static String url(Trip.Line l) { return PAGE + "?d=" + encode(l); }

    /** The id of a short address ({@code /s/k3Xr9TqB}, {@code sunwhere://link?id=k3Xr9TqB}), or null. */
    static String idOf(Uri u) {
        if (u == null) return null;
        String id = SCHEME.equals(u.getScheme()) ? ("link".equals(u.getHost()) ? u.getQueryParameter("id") : null)
                : u.getPathSegments().size() == 2 && u.getPathSegments().get(0).equals("s") ? u.getPathSegments().get(1) : null;
        return id != null && id.matches("[A-Za-z0-9]{8}") ? id : null;
    }

    /** The short address of these shots, or null when the server cannot be asked; the same shots give the same one. On a worker. */
    static String make(Context c, String title, List<Trip.Line> shots) {
        if ("robolectric".equals(android.os.Build.FINGERPRINT) && Social.base(c).equals(Social.DEFAULT_BASE)) return null;   // a test never writes to the real server
        try {
            org.json.JSONArray list = new org.json.JSONArray();
            for (Trip.Line l : shots) {
                org.json.JSONObject o = new org.json.JSONObject().put("name", l.name == null ? "" : l.name).put("code", encode(l));
                java.util.TimeZone tz = Zones.of(c, l.subLat, l.subLon);
                if (tz.getID().contains("/")) o.put("zone", tz.getID());
                list.put(o);
            }
            byte[] body = new org.json.JSONObject().put("title", title).put("shots", list).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            Social.Reply r = Social.call(c, "POST", "/api/links", null, body, "application/json", 4000, 6000);
            if (r.status != 200 && r.status != 201) return null;       // an older server: the long address works there
            String url = new org.json.JSONObject(r.text()).optString("url");
            return url.isEmpty() ? null : url;
        } catch (java.io.IOException | org.json.JSONException e) {
            return null;
        }
    }

    /** What a short address holds, {title, shots: [{name, code}]}: null when there is no such link. IOException with no network. */
    static org.json.JSONObject open(Context c, String id) throws java.io.IOException {
        Social.Reply r = Social.call(c, "GET", "/api/links/" + id, null, null, null, 8000, 12000);
        if (r.status == 404) return null;
        if (r.status != 200) throw new java.io.IOException("status " + r.status);
        try {
            return new org.json.JSONObject(r.text());
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** The code for a shot: URL-safe, deflated. */
    static String encode(Trip.Line l) {
        String text = String.join("|", VERSION, enc(l.name), num(l.youLat), num(l.youLon), num(l.subLat), num(l.subLon),
                String.valueOf(l.mode), num(l.height), String.valueOf(l.kind), String.valueOf(l.timeMs), l.moon ? "1" : "0",
                enc(l.subjectName), num(l.panDeg), Double.isNaN(l.pitch) ? "" : num(l.pitch),
                // 6.4: Describe it's other subjects (JSON), the gap's point unseen, both bodies; older apps read the first 14
                enc(l.extras), l.hide ? "1" : "0", l.both ? "1" : "0");
        byte[] in = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Deflater d = new Deflater(9, true);
        d.setInput(in);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[256];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return Base64.encodeToString(out.toByteArray(), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    /** The shot a code holds, with a new id, or null when it is not one of ours. */
    static Trip.Line decode(String code) {
        if (code == null || code.isEmpty()) return null;
        try {
            byte[] raw = Base64.decode(code, Base64.URL_SAFE);
            Inflater inf = new Inflater(true);
            inf.setInput(raw);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[256];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
                if (out.size() > 8192) return null;            // not a shot
            }
            inf.end();
            String[] f = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).split("\\|", -1);
            if (f.length < 14 || !f[0].equals(VERSION)) return null;
            String name = dec(f[1]);
            Trip.Line l = new Trip.Line(UUID.randomUUID().toString(), name, Double.parseDouble(f[2]), Double.parseDouble(f[3]),
                    Double.parseDouble(f[4]), Double.parseDouble(f[5]), Integer.parseInt(f[6]) == 1 ? 1 : 0);
            if (Math.abs(l.youLat) > 90 || Math.abs(l.subLat) > 90 || Math.abs(l.youLon) > 180 || Math.abs(l.subLon) > 180) return null;
            l.height = Math.max(0, Math.min(9000, Double.parseDouble(f[7])));
            l.kind = Math.max(0, Math.min(FrameMath.KINDS.length - 1, Integer.parseInt(f[8])));
            l.timeMs = Math.max(0, Long.parseLong(f[9]));
            l.moon = f[10].equals("1");
            String subj = dec(f[11]);
            l.subjectName = subj.isEmpty() ? null : subj;
            l.panDeg = Double.parseDouble(f[12]);
            l.pitch = f[13].isEmpty() ? Double.NaN : Double.parseDouble(f[13]);
            l.named = !name.isEmpty();
            if (f.length >= 17) {
                String ex = dec(f[14]);
                if (!ex.isEmpty()) {
                    try {
                        new org.json.JSONArray(ex);
                        l.extras = ex;
                    } catch (org.json.JSONException ignored) {
                    }
                }
                l.hide = l.extras != null && f[15].equals("1");
                l.both = f[16].equals("1");
                if (l.extras != null || l.both) l.tool = Flow.BUILD;   // as Describe it saves them
            }
            return l;
        } catch (IllegalArgumentException | DataFormatException | java.io.UnsupportedEncodingException e) {
            return null;                                    // includes NumberFormatException
        }
    }

    /** The code in a link we were opened with: {@code sunwhere://shot?d=CODE} or the page's address with #CODE. */
    static String codeOf(Uri u) {
        if (u == null) return null;
        String d = u.getQueryParameter("d");
        if (d != null && !d.isEmpty()) return d;
        String f = u.getFragment();
        if (f != null && f.startsWith("d=")) f = f.substring(2);
        return f == null || f.isEmpty() ? null : f;
    }

    private static String num(double v) { return String.format(Locale.US, "%.7f", v).replaceAll("0+$", "").replaceAll("\\.$", ""); }

    private static String enc(String s) {
        try {
            return s == null ? "" : URLEncoder.encode(s, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return "";
        }
    }

    private static String dec(String s) throws java.io.UnsupportedEncodingException {
        return URLDecoder.decode(s, "UTF-8");
    }
}
