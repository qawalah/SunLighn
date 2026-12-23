package dev.qawalah.sunwhere.server;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** 0.12: the preview picture of a shared shot or trip, 1200 x 630: the poster of its first moment ({@link Poster}, as the app's own card), its name, the time and the day on the ground. */
final class LinkCard {
    private LinkCard() {}

    static final int W = 1200, H = 630;

    static BufferedImage draw(String title, List<Moment> moments) {
        BufferedImage im = sky(moments.isEmpty() ? null : moments.get(0), moments.size() > 1);
        Graphics2D g = brush(im);
        try {
            float foot = H - PAD;
            // the mark (you, the subject, the sun on one line) and the name, over the sky
            g.setFont(font(true, 30, "SunWhere"));
            float nw = g.getFontMetrics().stringWidth("SunWhere"), x = W - PAD - nw, y = PAD + 21, x0 = x - 59, cy = y - 10;
            g.setColor(Color.WHITE);
            g.drawString("SunWhere", x, y);
            g.setStroke(new java.awt.BasicStroke(2.5f));
            g.draw(new java.awt.geom.Line2D.Float(x0, cy + 8, x0 + 40, cy - 8));
            dot(g, x0, cy + 8, 4.5f);
            dot(g, x0 + 20, cy, 4.5f);
            g.setColor(new Color(0xFFC069));
            dot(g, x0 + 40, cy - 8, 8.7f);
            if (moments.size() > 1) trip(g, title, moments, foot);
            else if (!moments.isEmpty()) one(g, title, moments.get(0), foot);
        } finally {
            g.dispose();
        }
        return im;
    }

    private static final int PAD = 56;
    private static final Color SOFT = new Color(255, 255, 255, 204), RULE = new Color(255, 255, 255, 51), SUN = new Color(0xFFC97F), MOON = new Color(0xD1C7F4);

    /** The name on the left, the time and the day on the right, on the ground. */
    private static void one(Graphics2D g, String title, Moment m, float foot) {
        float right = 0;
        if (m.at > 0) {
            String time = Say.time(m.at, m.zone), day = Say.side(m.shot.moon, m.alt, m.rising) + " on " + Say.weekday(Say.day(m.at, m.zone));
            g.setFont(font(false, 62, time));
            float w = g.getFontMetrics().stringWidth(time);
            g.setColor(m.shot.moon ? MOON : SUN);
            g.drawString(time, W - PAD - w, foot - 58);
            g.setFont(font(false, 28, day));
            right = g.getFontMetrics().stringWidth(day);
            g.setColor(SOFT);
            g.drawString(day, W - PAD - right, foot - 6);
            right = Math.max(right, w) + 48;
        }
        name(g, title, W - 2 * PAD - right, foot - 6, true);
    }

    /** The name and the days on the left, the first shots in a list on the right. */
    private static void trip(Graphics2D g, String title, List<Moment> moments, float foot) {
        float y = name(g, title, W * 0.36f, H * 0.46f + 122, false) + 44;
        String days = GuidePage.days(moments), count = Say.count(moments.size(), "shot");
        g.setColor(SOFT);
        g.setFont(font(false, 28, days));
        if (g.getFontMetrics().stringWidth(days) > W * 0.36f) days = "";
        g.drawString(days.isEmpty() ? count : days + ", " + count, PAD, y);
        float x = W * 0.44f, from = H * 0.46f + 80, step = 62;
        int fit = (int) ((foot - from + 20) / step), show = moments.size() <= fit ? moments.size() : fit - 1;
        for (int i = 0; i <= show; i++) {
            float base = from + i * step + 39;
            if (i == show && show == moments.size()) break;
            g.setColor(RULE);
            g.fill(new java.awt.geom.Rectangle2D.Float(x, from + i * step, W - PAD - x, 1.5f));
            g.setColor(SOFT);
            g.setFont(font(false, 28, "Dec"));
            if (i == show) {
                g.drawString("and " + (moments.size() - show) + " more", x, base);
                break;
            }
            Moment m = moments.get(i);
            if (m.at > 0) {
                g.drawString(Say.shortDay(Say.day(m.at, m.zone)), x, base);
                g.setColor(m.shot.moon ? MOON : SUN);
                g.setFont(font(true, 28, "PM"));
                g.drawString(Say.time(m.at, m.zone), x + 104, base);
            }
            g.setColor(Color.WHITE);
            String s = m.title;
            g.setFont(font(true, 28, s));
            g.drawString(cut(g, s, W - PAD - x - 256), x + 256, base);
        }
    }

    /** The name in two lines at most; its last line stands on {@code y}, or its first when {@code up} is false. Returns the last line's foot. */
    private static float name(Graphics2D g, String title, float width, float y, boolean up) {
        List<String> lines = List.of(title);
        for (int size = 62; size >= 34; size -= 4) {
            g.setFont(font(true, size, title));
            lines = lines(g, title, width);
            if (!lines.get(lines.size() - 1).endsWith("\u2026")) break;
        }
        g.setColor(Color.WHITE);
        float step = g.getFont().getSize2D() * 1.12f, at = up ? y - (lines.size() - 1) * step : y;
        for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), PAD, at + i * step);
        return at + (lines.size() - 1) * step;
    }

    private static void dot(Graphics2D g, float x, float y, float r) { g.fill(new java.awt.geom.Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r)); }

    private static Graphics2D brush(BufferedImage im) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g;
    }

    /** The art alone, for a machine that cannot write words. */
    static BufferedImage sky(Moment m) { return sky(m, false); }

    private static BufferedImage sky(Moment m, boolean trip) {
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Poster.Scene s = new Poster.Scene();
        if (m != null && m.shot != null) {
            Shot x = m.shot;
            s.moon = x.moon;
            s.behindYou = x.mode == 1;
            s.kind = x.kind;
            s.name = x.subject.isEmpty() ? m.title : x.subject;
            s.seed = s.name;
            double tall = x.height > 0 ? x.height : KIND_HEIGHTS[Math.max(0, Math.min(KIND_HEIGHTS.length - 1, x.kind))];
            s.subjectAngle = Math.toDegrees(Math.atan2(tall, Math.max(1, Astro.distance(x.youLat, x.youLon, x.subLat, x.subLon))));
            if (m.at > 0) {
                s.alt = m.alt;
                s.off = Astro.norm360(m.az - x.bearing() + 180) - 180;
                s.lit = m.lit;
                s.waxing = x.moon && Astro.moonLit(m.at + 43_200_000L) > m.lit;
            } else s.alt = s.subjectAngle * 0.6;
        }
        Graphics2D g = brush(im);
        float horizon = H * (trip ? 0.46f : 0.60f);
        Poster.draw(new OnPicture(g), s, W, H, horizon, W * (trip ? 0.72f : 0.60f), horizon * (trip ? 0.66f : 0.62f));
        g.dispose();
        return im;
    }

    /** The app's usual heights by kind (FrameMath.KIND_HEIGHTS). */
    private static final double[] KIND_HEIGHTS = {1.8, 10, 8, 30, 100, 300};

    /** {@link Poster}'s shapes on a Java picture. */
    private static final class OnPicture implements Poster.Ink {
        private final Graphics2D g;
        OnPicture(Graphics2D g) { this.g = g; }
        @Override public void sky(float x, float y, float w, float h, int[] colours, float[] at) {
            Color[] c = new Color[colours.length];
            for (int i = 0; i < c.length; i++) c[i] = new Color(colours[i], true);
            g.setPaint(new java.awt.LinearGradientPaint(0, y, 0, y + h, at, c));
            g.fill(new java.awt.geom.Rectangle2D.Float(x, y, w, h));
        }
        @Override public void rect(float x, float y, float w, float h, int colour) {
            g.setColor(new Color(colour, true));
            g.fill(new java.awt.geom.Rectangle2D.Float(x, y, w, h));
        }
        @Override public void circle(float cx, float cy, float r, int colour) {
            g.setColor(new Color(colour, true));
            dot(g, cx, cy, r);
        }
        @Override public void glow(float cx, float cy, float r, int colour) {
            g.setPaint(new java.awt.RadialGradientPaint(cx, cy, r, new float[]{0, 1}, new Color[]{new Color(colour, true), new Color(colour & 0xFFFFFF, true)}));
            dot(g, cx, cy, r);
        }
        @Override public void shape(float[] xy, int colour) {
            java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
            p.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
            p.closePath();
            g.setColor(new Color(colour, true));
            g.fill(p);
        }
        @Override public void clip(float x, float y, float w, float h) { g.clip(new java.awt.geom.Rectangle2D.Float(x, y, w, h)); }
        @Override public void unclip() { g.setClip(null); }
    }

    /** One line, cut with an ellipsis. */
    private static String cut(Graphics2D g, String s, float width) {
        java.awt.FontMetrics f = g.getFontMetrics();
        if (f.stringWidth(s) <= width) return s;
        while (!s.isEmpty() && f.stringWidth(s + "\u2026") > width) s = s.substring(0, s.offsetByCodePoints(s.length(), -1));
        return s.trim() + "\u2026";
    }

    /** The title in two lines at most, the second cut with an ellipsis. */
    private static List<String> lines(Graphics2D g, String title, float width) {
        java.awt.FontMetrics f = g.getFontMetrics();
        if (f.stringWidth(title) <= width) return List.of(title);
        String first = "", rest = title;
        for (int i = title.indexOf(' '); i > 0 && f.stringWidth(title.substring(0, i)) <= width; i = title.indexOf(' ', i + 1)) {
            first = title.substring(0, i);
            rest = title.substring(i + 1);
        }
        rest = cut(g, rest, width);
        return first.isEmpty() ? List.of(rest) : List.of(first, rest);
    }

    /** The app's typeface; the machine's own for letters it does not have. */
    private static Font font(boolean bold, float size, String s) {
        Font f = (bold ? Fonts.BOLD : Fonts.REGULAR).deriveFont(size);
        return f.canDisplayUpTo(s) < 0 ? f : new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, Math.round(size));
    }

    private static final class Fonts {
        static final Font REGULAR = load("Regular"), BOLD = load("Bold");

        private static Font load(String weight) {
            try (InputStream in = LinkCard.class.getResourceAsStream("/fonts/IBMPlexSansArabic-" + weight + ".ttf")) {      // Java reads no woff2
                return Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (IOException | FontFormatException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
