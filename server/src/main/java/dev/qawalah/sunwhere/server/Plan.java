package dev.qawalah.sunwhere.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.qawalah.sunwhere.server.Text.esc;

/**
 * The plan of a shot (0.11): a small drawing, north up, of where you stand, the subject and where the sun or the moon is. Inline
 * SVG in the page's own colours; no streets, so it never passes for a map. Its label says all of it in a sentence.
 */
final class Plan {
    private Plan() {}

    private static final double W = 340, H = 230;

    /** A box something is drawn in, so the labels, the north mark and the scale keep off each other. */
    private record Box(double x, double y, double w, double h) {
        boolean hits(Box o) { return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h; }
        boolean inside() { return x >= 4 && y >= 4 && x + w <= W - 4 && y + h <= H - 4; }
    }

    /** "Stand 900 m NE of St Peter's, looking SW. The sun is behind it." */
    static String words(Moment m) {
        Shot s = m.shot;
        double b = s.bearing();
        String body = s.moon ? "moon" : "sun";
        return "Stand " + Say.distance(s.distance()) + " " + Astro.compass(b + 180) + " of " + m.subject() + ", looking " + Astro.compass(b) + ". "
                + (s.mode == 1 || Math.abs(FrameMath.diff(m.az, b)) > 90 ? "The " + body + " is behind you."
                : "The " + body + " is behind it.");
    }

    static String one(Moment m) {
        Shot s = m.shot;
        double b = Math.toRadians(s.bearing()), a = Math.toRadians(m.az);
        boolean line = Math.abs(FrameMath.diff(m.az, s.bearing())) <= 2;
        double far = line ? 1.6 : 1.15;                                          // you to the subject is 1
        double[][] pts = {{0, 0}, {Math.sin(b), -Math.cos(b)}, {Math.sin(a) * far, -Math.cos(a) * far}};
        double k = fit(pts, 46, 40);
        double[] you = pts[0], sub = pts[1], body = pts[2];
        String c = s.moon ? "var(--moon)" : "var(--sun)";
        StringBuilder o = open("Plan, north up. " + words(m));
        for (int i = 1; i < 5; i++) o.append("<circle").append(xy(you)).append(" r=\"").append(n(k * i / 2)).append("\" fill=\"none\" stroke=\"var(--rule)\"/>");
        if (!line) o.append(seg(you, sub, "var(--ink)", 2, true));
        o.append(seg(you, body, c, 3, false));
        for (Shot.Thing t : s.things) {
            double[] p = from(you, s, t.lat(), t.lon(), k);
            if (p[0] > 8 && p[0] < W - 8 && p[1] > 8 && p[1] < H - 8) o.append(dot(p, 6, "var(--ink)"));
        }
        o.append(dot(body, 13, c));
        if (s.gap) o.append("<path d=\"M").append(n(sub[0] - 5)).append(' ').append(n(sub[1] - 5)).append("l10 10m0-10l-10 10\" stroke=\"var(--ink)\" stroke-width=\"2\"/>");
        else o.append(dot(sub, 7, "var(--ink)"));
        o.append("<circle").append(xy(you)).append(" r=\"15\" fill=\"var(--you)\" opacity=\".2\"/>").append(dot(you, 7.5, "var(--you)"));

        List<Box> taken = new ArrayList<>(List.of(around(you, 15), around(sub, 9), around(body, 14)));
        List<double[][]> lines = List.of(new double[][]{you, body}, new double[][]{you, sub});
        o.append(label(you, "You", 17, taken, lines)).append(label(body, s.moon ? "Moon" : "Sun", 16, taken, lines));
        o.append(label(sub, m.subject(), 11, taken, lines));
        o.append(north(taken)).append(scale(taken, k / s.distance()));
        return o.append("</svg>").toString();
    }

    /** Every spot of a guide on one plan, numbered as the list; null when they are too far apart (30 km) or only one. */
    static String all(List<Moment> ms) {
        List<Moment> in = new ArrayList<>();
        for (Moment m : ms) if (m.shot != null && m.at > 0) in.add(m);
        if (in.size() < 2) return null;
        double lat0 = in.get(0).shot.youLat, lon0 = in.get(0).shot.youLon, kx = Math.cos(Math.toRadians(lat0)) * 111_195;
        double[][] pts = new double[in.size() * 2][];
        for (int i = 0; i < in.size(); i++) {
            Shot s = in.get(i).shot;
            if (Astro.distance(lat0, lon0, s.youLat, s.youLon) > 30_000 || Astro.distance(lat0, lon0, s.subLat, s.subLon) > 30_000) return null;
            pts[2 * i] = new double[]{(s.youLon - lon0) * kx, -(s.youLat - lat0) * 111_195};
            pts[2 * i + 1] = new double[]{(s.subLon - lon0) * kx, -(s.subLat - lat0) * 111_195};
        }
        double k = fit(pts, 34, 34);
        for (int round = 0; round < 40; round++)                                 // two spots on one place: their numbers side by side
            for (int i = 0; i < pts.length; i += 2)
                for (int j = i + 2; j < pts.length; j += 2) {
                    double dx = pts[j][0] - pts[i][0], dy = pts[j][1] - pts[i][1], d = Math.hypot(dx, dy);
                    if (d >= 24) continue;
                    if (d < 0.1) { dx = 1; dy = 0; d = 1; }
                    double push = (24.5 - Math.min(d, 24)) / 2;
                    pts[i][0] -= dx / d * push; pts[i][1] -= dy / d * push;
                    pts[j][0] += dx / d * push; pts[j][1] += dy / d * push;
                }
        StringBuilder t = new StringBuilder("Plan of every spot, north up.");
        for (int i = 0; i < in.size(); i++) t.append(' ').append(i + 1).append(": ").append(words(in.get(i)));
        StringBuilder o = open(t.toString());
        List<Box> taken = new ArrayList<>();
        List<double[][]> lines = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) {
            double[] y = pts[2 * i], s = pts[2 * i + 1];
            taken.add(around(y, 12));
            taken.add(around(s, 6));
            lines.add(new double[][]{y, s});
            o.append(seg(y, s, in.get(i).shot.moon ? "var(--moon)" : "var(--sun)", 2.5, false));
        }
        for (int i = 0; i < in.size(); i++) o.append(dot(pts[2 * i + 1], 5, "var(--ink)"));
        for (int i = 0; i < in.size(); i++) {
            boolean moon = in.get(i).shot.moon;
            double[] y = pts[2 * i];
            o.append(dot(y, 11, moon ? "var(--moon)" : "var(--sun)")).append("<text class=\"no").append(moon ? " nm" : "").append("\" x=\"").append(n(y[0])).append("\" y=\"")
                    .append(n(y[1] + 4.5)).append("\" text-anchor=\"middle\">").append(i + 1).append("</text>");
        }
        List<String> named = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) {
            String name = in.get(i).subject();
            if (named.contains(name)) continue;
            named.add(name);
            o.append(label(pts[2 * i + 1], name, 9, taken, lines));
        }
        return o.append(north(taken)).append(scale(taken, k)).append("</svg>").toString();
    }

    // ---- drawing

    private static StringBuilder open(String label) {
        return new StringBuilder("<svg class=\"plan\" viewBox=\"0 0 340 230\" role=\"img\" aria-label=\"").append(esc(label)).append("\">");
    }

    /** Scales and centres the points into the frame, in place; gives pixels for each unit. */
    private static double fit(double[][] pts, double padX, double padY) {
        double x0 = 1e18, x1 = -1e18, y0 = 1e18, y1 = -1e18;
        for (double[] p : pts) {
            x0 = Math.min(x0, p[0]); x1 = Math.max(x1, p[0]);
            y0 = Math.min(y0, p[1]); y1 = Math.max(y1, p[1]);
        }
        double k = Math.min((W - 2 * padX) / Math.max(1e-9, x1 - x0), (H - 2 * padY) / Math.max(1e-9, y1 - y0));
        for (double[] p : pts) {
            p[0] = W / 2 + (p[0] - (x0 + x1) / 2) * k;
            p[1] = H / 2 + (p[1] - (y0 + y1) / 2) * k;
        }
        return k;
    }

    private static double[] from(double[] you, Shot s, double lat, double lon, double k) {
        double d = Astro.distance(s.youLat, s.youLon, lat, lon) / Math.max(1, s.distance()) * k;
        double b = Math.toRadians(Astro.bearing(s.youLat, s.youLon, lat, lon));
        return new double[]{you[0] + Math.sin(b) * d, you[1] - Math.cos(b) * d};
    }

    private static String seg(double[] a, double[] b, String c, double w, boolean dashed) {
        return "<path d=\"M" + n(a[0]) + ' ' + n(a[1]) + 'L' + n(b[0]) + ' ' + n(b[1]) + "\" stroke=\"" + c + "\" stroke-width=\"" + n(w) + '"'
                + (dashed ? " stroke-dasharray=\"5 5\"" : "") + "/>";
    }

    private static String dot(double[] p, double r, String c) {
        return "<circle" + xy(p) + " r=\"" + n(r) + "\" fill=\"" + c + "\" stroke=\"var(--panel)\" stroke-width=\"" + (r > 12 ? 0 : r < 6 ? 2 : 3) + "\"/>";
    }

    private static Box around(double[] p, double r) { return new Box(p[0] - r, p[1] - r, 2 * r, 2 * r); }

    /** Words beside a point: the first place round it that covers no point, no other words and no line; else the best there is. */
    private static String label(double[] p, String text, double off, List<Box> taken, List<double[][]> lines) {
        String t = text.length() > 28 ? text.substring(0, 27).trim() + "\u2026" : text;
        double w = 0;
        for (int i = 0; i < t.length(); i++) w += "ijl.,'|I ".indexOf(t.charAt(i)) >= 0 ? 4 : Character.isUpperCase(t.charAt(i)) ? 9.2 : 7.6;
        Box best = null;
        String anchor = "start";
        double bestCost = 1e9;
        double d = off * 0.75;
        double[][] at = {{d, -d, 0}, {-d, -d, 2}, {0, -off - 3, 1}, {d, d + 9, 0}, {-d, d + 9, 2}, {off + 3, 4.5, 0}, {-off - 3, 4.5, 2}, {0, off + 13, 1}};
        for (int i = 0; i < at.length; i++) {
            double x = p[0] + at[i][0], y = p[1] + at[i][1];
            double left = at[i][2] == 0 ? x : at[i][2] == 1 ? x - w / 2 : x - w;
            double shift = Math.max(0, 6 - left) - Math.max(0, left + w - (W - 6));
            Box b = new Box(left + shift, y - 12, w, 16);
            double cost = i * 0.1 + Math.abs(shift) * 0.05;
            if (!b.inside()) cost += 20;
            for (Box o : taken) if (b.hits(o)) cost += 10;
            for (double[][] l : lines) if (crosses(b, l)) cost += 4;
            if (cost < bestCost) {
                bestCost = cost;
                best = b;
            }
        }
        taken.add(best);
        return "<text x=\"" + n(best.x) + "\" y=\"" + n(best.y + 12) + "\" text-anchor=\"" + anchor + "\" class=\"on\">" + esc(t) + "</text>";
    }

    private static boolean crosses(Box b, double[][] l) {
        for (int i = 0; i <= 60; i++) {
            double x = l[0][0] + (l[1][0] - l[0][0]) * i / 60, y = l[0][1] + (l[1][1] - l[0][1]) * i / 60;
            if (x > b.x - 2 && x < b.x + b.w + 2 && y > b.y - 1 && y < b.y + b.h + 1) return true;
        }
        return false;
    }

    private static Box free(List<Box> taken, double w, double h, double[][] places) {
        for (double[] q : places) {
            Box b = new Box(q[0], q[1], w, h);
            boolean ok = true;
            for (Box o : taken) ok &= !b.hits(o);
            if (ok) {
                taken.add(b);
                return b;
            }
        }
        return new Box(places[0][0], places[0][1], w, h);
    }

    private static String north(List<Box> taken) {
        Box b = free(taken, 20, 38, new double[][]{{W - 32, 8}, {W - 32, H - 46}, {12, 8}, {12, H - 46}});
        return "<g transform=\"translate(" + n(b.x + 10) + ' ' + n(b.y + 15) + ")\"><path d=\"M0-12 5 4 0 1-5 4Z\" fill=\"var(--ink)\"/><text class=\"q\" y=\"18\" text-anchor=\"middle\">N</text></g>";
    }

    /** A bar of a round length, at most 110 px. */
    private static String scale(List<Box> taken, double pxPerMetre) {
        double metres = 0;
        for (double m : new double[]{1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10_000, 20_000, 50_000}) if (m * pxPerMetre <= 100) metres = m;
        if (metres == 0) return "";
        double w = metres * pxPerMetre;
        Box b = free(taken, w + 46, 18, new double[][]{{12, H - 26}, {W - w - 58, H - 26}, {12, 10}, {W - w - 90, 10}});
        return "<g transform=\"translate(" + n(b.x + 2) + ' ' + n(b.y + 12) + ")\"><path d=\"M0-4V0H" + n(w) + "V-4\" fill=\"none\" stroke=\"var(--mute)\"/><text class=\"q\" x=\"" + n(w + 6)
                + "\" y=\"1\">" + (metres < 1000 ? (int) metres + " m" : (int) (metres / 1000) + " km") + "</text></g>";
    }

    private static String xy(double[] p) { return " cx=\"" + n(p[0]) + "\" cy=\"" + n(p[1]) + '"'; }

    static String n(double v) {
        String s = String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }
}
