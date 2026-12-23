package dev.qawalah.sunlighn;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The picture of a shot or a trip that is shared (3.35; drawn anew in 6.41, owner: "the sharable cards were also shit"). One
 * poster in every shape: the picture over the whole width (your photo, else the shot itself drawn by {@link Poster}: its
 * sky, its subject, the sun where it will stand), the dark ground under it with the name, the time and the day. It says the
 * city, never coordinates or where you stand.
 */
final class ShareCard {
    private ShareCard() {}

    /** The shapes: a post (4:5, the most a feed shows), a story (9:16), and wide, for a link's preview and a web page. */
    static final int POST = 0, STORY = 1, WIDE = 2;
    static final int[][] SIZES = {{1080, 1350}, {1080, 1920}, {1200, 675}};
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xCCFFFFFF, SUN = 0xFFFFC069, MOON = 0xFFC9BEF2;

    /** What one card says about one shot. */
    static final class Data {
        String title, city;
        String by;                                 // 6.40: "@omar", whose guide it is
        String time, day, side;                    // the moment ({@link #moment}); null for a shot with no time
        boolean moon;
        Bitmap photo;
        final Poster.Scene scene = new Poster.Scene();
    }

    /** One line of a trip's card. */
    static final class Stop {
        String day, time, name;
        boolean moon;
    }

    /** Fills the card's moment and its drawn scene from a shot. */
    static void moment(Context c, Data d, Trip.Line l, java.util.TimeZone tz) {
        d.moon = l.moon;
        Poster.Scene s = d.scene;
        s.moon = l.moon;
        s.behindYou = l.mode != 0;
        s.kind = l.kind;
        s.name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name == null ? "" : l.name;
        s.seed = (l.city == null ? "" : l.city) + (l.subjectName == null ? "" : l.subjectName);
        double dist = Math.max(1, Astro.distance(l.youLat, l.youLon, l.subLat, l.subLon));
        double h = l.height > 0 ? l.height : FrameMath.KIND_HEIGHTS[Math.max(0, Math.min(FrameMath.KINDS.length - 1, l.kind))];
        s.subjectAngle = Math.toDegrees(Math.atan2(h, dist));
        if (l.timeMs <= 0) {
            s.alt = s.subjectAngle * 0.6;
            return;
        }
        double[] a = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
        double[] b = l.moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
        s.alt = a[1];
        if (l.moon) {
            s.lit = Astro.moonLit(l.timeMs);
            s.waxing = Astro.moonLit(l.timeMs + 43_200_000L) > s.lit;
        }
        s.off = FrameMath.diff(a[0], Astro.bearing(l.youLat, l.youLon, l.subLat, l.subLon));
        d.time = Fmt.time(c, l.timeMs, tz);
        d.day = Fmt.date(c, l.timeMs, tz);         // never "Today": it is read on another day
        d.side = Fmt.side(l.moon, b[1] > a[1], a[1]);
    }

    /** As {@link #moment}, and the subject's own outline when its city's cover was drawn and has it: for a card. */
    static void fill(Context c, Data d, Trip.Line l, java.util.TimeZone tz) {
        moment(c, d, l, tz);
        own(c, d.scene, l);
    }

    private static void own(Context c, Poster.Scene s, Trip.Line l) {
        if (l.city == null || l.subjectName == null) return;
        Covers.Design d = Covers.design(c, l.city);
        if (d == null || d.landmarks == null) return;
        for (Covers.Landmark m : d.landmarks) {
            if (m == null || m.path == null || m.name == null || !Landmarks.sharesWord(l.subjectName, m.name, l.city)) continue;
            if (outline(s, m)) return;
        }
    }

    /** The scene's subject as this landmark was drawn; false when its drawing cannot be read. */
    static boolean outline(Poster.Scene s, Covers.Landmark m) {
        Path p = Covers.svgPath(m.path);
        if (p == null) return false;
        List<float[]> parts = new ArrayList<>();
        android.graphics.PathMeasure pm = new android.graphics.PathMeasure(p, true);
        do {
            float len = pm.getLength();
            int n = Math.max(8, Math.min(160, Math.round(len / 2)));
            float[] xy = new float[n * 2], at = new float[2];
            for (int i = 0; i < n; i++) {
                if (!pm.getPosTan(len * i / n, at, null)) break;
                xy[i * 2] = at[0];
                xy[i * 2 + 1] = at[1];
            }
            if (len > 0) parts.add(xy);
        } while (pm.nextContour());
        if (parts.isEmpty()) return false;
        s.own = parts.toArray(new float[0][]);
        s.ownWide = (float) Math.max(0.12, Math.min(1.8, m.width / Math.max(0.05, m.height) * Covers.SKY_ASPECT));
        return true;
    }

    // ---- one shot ----

    static Bitmap shot(Context c, Data d, int shape) {
        int w = SIZES[shape][0], h = SIZES[shape][1];
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        boolean wide = shape == WIDE;
        float pad = wide ? 56 : 76, horizon = h * (wide ? 0.60f : shape == STORY ? 0.63f : 0.60f);
        art(cv, d, w, h, horizon, wide ? w * 0.60f : w * 0.5f, horizon * (wide ? 0.62f : shape == STORY ? 0.50f : 0.52f));
        int body = Poster.mix(d.moon ? MOON : SUN, WHITE, 0.15f);
        head(c, cv, d.city, d.by, w, pad, wide, d.photo != null);
        float width = w - 2 * pad, top = horizon + h * (wide ? 0.085f : 0.075f), foot = h - pad;
        TextPaint tp = paint(c, 700, wide ? 62 : 92, WHITE);
        tp.setLetterSpacing(-0.02f);
        String title = d.title == null ? "" : d.title;
        if (wide) {                                         // the name on the left, the time on the right, on one line
            float timeW = 0;
            if (d.time != null) {
                TextPaint t = paint(c, 400, 62, body);
                t.setLetterSpacing(-0.02f);
                timeW = t.measureText(d.time);
                cv.drawText(d.time, w - pad - timeW, foot - 58, t);
                TextPaint s = paint(c, 500, 28, SOFT);
                String when = d.side + " on " + d.day;
                cv.drawText(when, w - pad - s.measureText(when), foot - 6, s);
                timeW = Math.max(timeW, s.measureText(when));
            }
            Layout l = layout(title, tp, (int) (width - timeW - 48), 2, 34, foot - top + 10);
            canvas(cv, l, pad, foot - l.getHeight() + 4);
            return b;
        }
        // upright: the name, then the time at the same size and lighter, then the day
        float y = foot;
        if (d.time != null) {
            Layout day = layout(d.side + " on " + d.day, paint(c, 500, 40, SOFT), (int) width, 1, 24);
            y -= day.getHeight();
            canvas(cv, day, pad, y);
            TextPaint t = paint(c, 400, 92, body);
            t.setLetterSpacing(-0.02f);
            y -= 26;
            cv.drawText(d.time, pad - 3, y, t);
            y -= 92;
        }
        Layout l = layout(title, tp, (int) width, 2, 48, y - top + 8);
        canvas(cv, l, pad, y - l.getHeight() + (d.time != null ? 8 : 0));
        return b;
    }

    /** The picture of the card: your photo over the drawn ground, or the shot drawn. Returns the ground's colour. */
    private static int art(Canvas cv, Data d, int w, int h, float horizon, float sx, float tall) {
        if (d.photo == null) {
            Poster.draw(new OnCanvas(cv), d.scene, w, h, horizon, sx, tall);
            return Poster.look(d.moon, d.scene.alt).ground;
        }
        // a photo as wide as the card goes over the ground, one that is upright fills the card; the foot goes dark for words
        float want = (float) w / h, has = (float) d.photo.getWidth() / d.photo.getHeight();
        int ground = dark(d.photo);
        cv.drawColor(ground);
        float bottom = has < want * 1.2f ? h : Math.min(h, Math.max(horizon * 1.06f, w / has));
        cropped(cv, d.photo, new RectF(0, 0, w, bottom));
        Paint p = new Paint();
        float from = Math.min(horizon * (w > h ? 0.92f : 0.72f), bottom * 0.7f), to = Math.min(bottom, horizon * (w > h ? 1.45f : 1.06f));
        p.setShader(new LinearGradient(0, from, 0, to, new int[]{ground & 0xFFFFFF, (ground & 0xFFFFFF) | 0x8C000000, (ground & 0xFFFFFF) | 0xF2000000},
                new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        cv.drawRect(0, from, w, h, p);
        p.setShader(new LinearGradient(0, 0, 0, h * 0.16f, 0x73000000, 0, Shader.TileMode.CLAMP));   // under the city and the mark
        cv.drawRect(0, 0, w, h * 0.16f, p);
        return ground;
    }

    /** The photo's own colour along its foot, dark enough for white words. */
    private static int dark(Bitmap photo) {
        Bitmap s = Bitmap.createScaledBitmap(photo, 12, 12, true);
        long r = 0, g = 0, b = 0;
        for (int x = 0; x < 12; x++) for (int y = 8; y < 12; y++) {
            int c = s.getPixel(x, y);
            r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255;
        }
        float m = Math.max(1, Math.max(r, Math.max(g, b)) / 48f), k = Math.min(1f, 46f / m);
        return 0xFF000000 | Math.round(r / 48f * k) << 16 | Math.round(g / 48f * k) << 8 | Math.round(b / 48f * k);
    }

    /** Over the sky: the city on the left; the mark (you, the subject, the sun on one line) and the name on the right. */
    private static void head(Context c, Canvas cv, String city, String by, int w, float pad, boolean wide, boolean photo) {
        float size = wide ? 30 : 38, y = pad + size * 0.7f;
        TextPaint t = paint(c, 700, size, WHITE);
        t.setShadowLayer(8, 0, 1, photo ? 0x66000000 : 0x33000000);
        String name = by == null ? "SunWhere" : by + " on SunWhere";
        float nw = t.measureText(name), x = w - pad - nw;
        cv.drawText(name, x, y, t);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float s = size * 1.35f, x0 = x - s - size * 0.62f, cy = y - size * 0.34f;
        p.setColor(WHITE);
        p.setStrokeWidth(size * 0.085f);
        cv.drawLine(x0, cy + size * 0.27f, x0 + s, cy - size * 0.27f, p);
        cv.drawCircle(x0, cy + size * 0.27f, size * 0.15f, p);
        cv.drawCircle(x0 + s / 2, cy, size * 0.15f, p);
        p.setColor(SUN);
        cv.drawCircle(x0 + s, cy - size * 0.27f, size * 0.29f, p);
        if (city == null || city.isEmpty()) return;
        TextPaint ct = paint(c, 600, size, WHITE);
        ct.setShadowLayer(8, 0, 1, photo ? 0x66000000 : 0x33000000);
        CharSequence fit = android.text.TextUtils.ellipsize(city, ct, Math.max(60, x0 - size - pad), android.text.TextUtils.TruncateAt.END);
        cv.drawText(fit, 0, fit.length(), pad, y, ct);
    }

    // ---- a trip: its first shot's picture, its name and days, and its shots in time order ----

    static Bitmap trip(Context c, String title, String dates, List<Stop> stops, Data first, int shape) {
        int w = SIZES[shape][0], h = SIZES[shape][1];
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        boolean wide = shape == WIDE;
        float pad = wide ? 56 : 76, horizon = h * 0.46f;
        // upright, the picture takes what the list leaves
        if (!wide) horizon = Math.max(h * 0.40f, Math.min(h * 0.60f, h - pad - h * 0.068f - 230 - stops.size() * 92));
        art(cv, first, w, h, horizon, wide ? w * 0.72f : w * 0.64f, horizon * (wide ? 0.66f : 0.58f));
        head(c, cv, null, null, w, pad, wide, first.photo != null);
        String name = withoutDates(title == null || title.isEmpty() ? "My trip" : title, dates);
        float left = pad, width = wide ? w * 0.40f - pad : w - 2 * pad, y = horizon + h * (wide ? 0.13f : 0.068f);
        TextPaint tp = paint(c, 700, wide ? 62 : 92, WHITE);
        tp.setLetterSpacing(-0.02f);
        Layout nl = layout(name, tp, (int) width, 2, wide ? 34 : 48, wide ? 150 : 200);
        canvas(cv, nl, left, y);
        y += nl.getHeight() + (wide ? 10 : 14);
        String count = stops.size() == 1 ? "1 shot" : stops.size() + " shots";
        Layout dl = layout(dates == null || dates.isEmpty() ? count : dates + ", " + count, paint(c, 500, wide ? 28 : 40, SOFT), (int) width, wide ? 2 : 1, 22);
        canvas(cv, dl, left, y);
        float x = wide ? w * 0.44f : pad, right = w - pad, from = wide ? horizon + h * 0.13f : y + dl.getHeight() + 44, to = h - pad;
        float step = wide ? 62 : 84;
        int fit = Math.max(1, (int) ((to - from + step * 0.35f) / step));
        int show = stops.size() <= fit ? stops.size() : fit - 1;
        if (!wide && stops.size() <= fit) step = Math.min(108, (to - from) / Math.max(1, stops.size()));
        float size = wide ? 28 : 38;
        Paint line = new Paint();
        line.setColor(0x33FFFFFF);
        TextPaint day = paint(c, 500, size, SOFT);
        float dayW = 0, timeW = 0;
        for (Stop s : stops) {
            dayW = Math.max(dayW, day.measureText(s.day));
            timeW = Math.max(timeW, day.measureText(s.time));
        }
        for (int i = 0; i < show; i++) {
            Stop s = stops.get(i);
            float base = from + i * step + step * 0.62f;
            cv.drawRect(x, from + i * step, right, from + i * step + 1.5f, line);
            cv.drawText(s.day, x, base, day);
            TextPaint tm = paint(c, 600, size, s.moon ? MOON : SUN);
            cv.drawText(s.time, x + dayW + size * 0.8f, base, tm);
            float nx = x + dayW + timeW + size * 1.7f;
            Layout fits = layout(s.name, paint(c, 600, size, WHITE), (int) (right - nx), 1, size);
            canvas(cv, fits, nx, base - fits.getLineBaseline(0));
        }
        if (show < stops.size()) {
            cv.drawRect(x, from + show * step, right, from + show * step + 1.5f, line);
            cv.drawText("and " + (stops.size() - show) + " more", x, from + show * step + step * 0.62f, day);
        }
        return b;
    }

    /** A trip's card from its shots (in time order): the first shot's scene, or the first photo of yours among them. */
    static Bitmap trip(Context c, String title, String dates, List<Trip.Line> shots, Bitmap photo, int shape) {
        List<Trip.Line> in = new ArrayList<>();
        for (Trip.Line l : shots) if (l.timeMs > 0 && !l.todo) in.add(l);
        in.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        List<Stop> stops = new ArrayList<>();
        for (Trip.Line l : in) {
            java.util.TimeZone tz = Zones.of(c, l.subLat, l.subLon);
            Stop s = new Stop();
            s.day = Fmt.shortDate(c, l.timeMs, tz);
            s.time = Fmt.time(c, l.timeMs, tz);
            s.name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name == null ? "Shot" : l.name;
            s.moon = l.moon;
            stops.add(s);
        }
        Data first = new Data();
        if (!in.isEmpty()) fill(c, first, in.get(0), Zones.of(c, in.get(0).subLat, in.get(0).subLon));
        first.photo = photo;
        return trip(c, title, dates, stops, first, shape);
    }

    /** The trip's name without the days at its end when they are said on their own line ("Jeddah, Dec 18 to 22"). */
    static String withoutDates(String name, String dates) {
        if (name == null) return "";
        String n = name.trim();
        if (dates != null && !dates.trim().isEmpty() && n.length() > dates.trim().length()
                && n.toLowerCase(Locale.ROOT).endsWith(dates.trim().toLowerCase(Locale.ROOT))) {
            String rest = n.substring(0, n.length() - dates.trim().length()).replaceAll("[\\s,·\\-–]+$", "");
            if (!rest.isEmpty()) return rest;
        }
        return n;
    }

    // ---- sending ----

    /** Writes the card and opens the phone's share sheet with it and these words. */
    static boolean send(Activity a, Bitmap card, String words) {
        File dir = new File(a.getCacheDir(), ShotFileProvider.DIR);
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        File f = new File(dir, "sunwhere-card.png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            card.compress(Bitmap.CompressFormat.PNG, 100, o);
        } catch (IOException e) {
            return false;
        }
        Uri u = ShotFileProvider.uriFor(a, f.getName());
        Intent send = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u)
                .putExtra(Intent.EXTRA_TEXT, words).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(f.getName(), u));
        try {
            a.startActivity(Ui.chooser(a, send, "Share this picture"));
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            return false;
        }
    }

    // ---- drawing ----

    /** {@link Poster}'s shapes on a canvas. */
    static final class OnCanvas implements Poster.Ink {
        private final Canvas cv;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        OnCanvas(Canvas cv) { this.cv = cv; }
        @Override public void sky(float x, float y, float w, float h, int[] colours, float[] at) {
            p.setShader(new LinearGradient(0, y, 0, y + h, colours, at, Shader.TileMode.CLAMP));
            cv.drawRect(x, y, x + w, y + h, p);
            p.setShader(null);
        }
        @Override public void rect(float x, float y, float w, float h, int colour) {
            p.setColor(colour);
            cv.drawRect(x, y, x + w, y + h, p);
        }
        @Override public void circle(float cx, float cy, float r, int colour) {
            p.setColor(colour);
            cv.drawCircle(cx, cy, r, p);
        }
        @Override public void glow(float cx, float cy, float r, int colour) {
            p.setColor(0xFF000000);
            p.setShader(new RadialGradient(cx, cy, r, colour, colour & 0xFFFFFF, Shader.TileMode.CLAMP));
            cv.drawCircle(cx, cy, r, p);
            p.setShader(null);
        }
        @Override public void shape(float[] xy, int colour) {
            Path path = new Path();
            path.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
            path.close();
            p.setColor(colour);
            cv.drawPath(path, p);
        }
        @Override public void clip(float x, float y, float w, float h) {
            cv.save();
            cv.clipRect(x, y, x + w, y + h);
        }
        @Override public void unclip() { cv.restore(); }
    }

    private static TextPaint paint(Context c, int weight, float size, int colour) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Ui.font(c, weight));
        p.setTextSize(size);
        p.setColor(colour);
        return p;
    }

    /** The text, shrunk in 4 px steps until it fits {@code maxLines} lines (down to {@code minSize}). */
    private static Layout layout(String s, TextPaint p, int width, int maxLines, float minSize) {
        return layout(s, p, width, maxLines, minSize, Float.MAX_VALUE);
    }

    /** As above, and no taller than {@code maxHeight}. */
    private static Layout layout(String s, TextPaint p, int width, int maxLines, float minSize, float maxHeight) {
        float size = p.getTextSize();
        while (true) {
            Layout l = StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(10, width)).setMaxLines(maxLines)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).setLineSpacing(0, 0.9f).build();
            boolean fits = l.getLineCount() <= maxLines && l.getLineEnd(l.getLineCount() - 1) >= s.length()
                    && l.getHeight() <= maxHeight;
            if (fits || size <= minSize) return l;
            size -= 4;
            p.setTextSize(size);
        }
    }

    private static void canvas(Canvas cv, Layout l, float x, float y) {
        cv.save();
        cv.translate(x, y);
        l.draw(cv);
        cv.restore();
    }

    /** The picture fills the box, cut from its middle. */
    private static void cropped(Canvas cv, Bitmap src, RectF box) {
        float want = box.width() / box.height();
        int sw = src.getWidth(), sh = src.getHeight();
        Rect from;
        if ((float) sw / sh > want) {
            int cw = Math.round(sh * want);
            from = new Rect((sw - cw) / 2, 0, (sw - cw) / 2 + cw, sh);
        } else {
            int ch = Math.round(sw / want);
            from = new Rect(0, (sh - ch) / 2, sw, (sh - ch) / 2 + ch);
        }
        cv.drawBitmap(src, from, box, new Paint(Paint.FILTER_BITMAP_FLAG));
    }
}
