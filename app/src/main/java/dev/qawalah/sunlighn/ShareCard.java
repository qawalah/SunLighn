package dev.qawalah.sunlighn;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * The share card (3.35, owner: "share as a whole to social app like X"): a picture of a shot or a trip, drawn on the
 * phone in the Pocket-map look, sent with the phone's share sheet to X, Instagram, WhatsApp and the rest. 1200 x 675
 * is the shape X shows whole in its feed; the story size is 1080 x 1920. No account, no server. A card shows the
 * city, never coordinates, and the line only as a direction.
 */
final class ShareCard {
    private ShareCard() {}

    static final int W = 1200, H = 675, SW = 1080, SH = 1920;
    private static final int PAPER = 0xFFECEBE7, DISC = 0xFFD9640A, INK = 0xFF22211F, MUTED = 0xFF5B5A56, GREY = 0xFFD3D2CE;
    /** The moon's violet; the body's colour for words on the paper (darker, so they read: about 4.5:1 and more). */
    private static final int MOON = 0xFF6E63D9, SUN_INK = 0xFFB8470C, MOON_INK = 0xFF4F45B8;

    /** What one card says about one shot. */
    static final class Data {
        String title, city, moment, detail;
        String by;                                 // 6.40: "@omar", whose guide it is
        /** 5.7: the moment in parts, set large ({@link #moment(Context, Data, Trip.Line, TimeZone)}); null: the line above. */
        String time, day, side;
        double alt = Double.NaN;
        boolean behindYou;
        boolean moon, hasLine;
        Bitmap photo;
        double youLat, youLon, subLat, subLon;
    }

    // ---- one shot ----

    /** 5.7: fills the card's moment from a shot: the time, the day and the side of the day at its height. */
    static void moment(Context c, Data d, Trip.Line l, java.util.TimeZone tz) {
        d.behindYou = l.mode != 0;
        if (l.timeMs <= 0) return;
        double[] a = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
        double[] b = l.moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
        d.alt = a[1];
        d.time = Fmt.time(c, l.timeMs, tz);
        d.day = Fmt.day(c, l.timeMs, tz);       // 5.20: it says the weekday itself ("Friday, Friday 1 Jan")
        d.side = Fmt.side(l.moon, b[1] > a[1], a[1]) + " · " + Fmt.up(a[1]);
    }

    /**
     * 5.7 (owner: "too plain"): the card as a page of the pocket map. Feed: the picture fills the left half to the
     * edges, as a print; the right half is the booklet's paper with the body's quarter disc in its corner, the city,
     * the title, a rule, then the time set large in the body's colour with the day and the side of the day under it,
     * and the mark (three points on one line) with the name at the foot. Story: the picture square on top, the paper
     * under it. With no photo the picture is the shot drawn plain: the horizon, the subject and the body at its height.
     */
    static Bitmap shot(Context c, Data d, boolean story) {
        int w = story ? SW : W, h = story ? SH : H;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(PAPER);
        RectF art = story ? new RectF(0, 0, w, w) : new RectF(0, 0, w * 0.5f, h);
        float pad = story ? 72 : 56;
        // the disc in the paper's own top corner
        Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
        disc.setColor(d.moon ? MOON : DISC);
        float dr = story ? 230 : 150;
        cv.save();
        cv.clipRect(story ? 0 : art.right, story ? art.bottom : 0, w, h);
        cv.drawCircle(w, story ? art.bottom : 0, dr, disc);
        cv.restore();
        if (d.photo != null) cropped(cv, d.photo, art, 0);
        else scene(cv, d, art);
        float x = story ? pad : art.right + pad, right = w - pad;
        float top = story ? art.bottom + pad : pad;
        float foot = h - pad;
        int width = (int) (right - x);
        brand(c, cv, x, foot, d.by);
        // from the foot up: the side of the day, the day, the time set large
        boolean timed = d.time != null && !d.time.isEmpty();
        int body = d.moon ? MOON_INK : SUN_INK;
        float cur = foot - (story ? 96 : 66);
        if (timed) {
            if (d.side != null) {
                Layout side = layout(d.side, paint(c, 500, story ? 36 : 26, MUTED), width, 1, 18);
                cur -= side.getHeight();
                canvas(cv, side, x, cur);
                cur -= 6;
            }
            Layout day = layout(d.day == null ? "" : d.day, paint(c, 600, story ? 42 : 30, INK), width, 1, 20);
            cur -= day.getHeight();
            canvas(cv, day, x, cur);
            TextPaint tp = paint(c, 700, story ? 168 : 108, body);
            tp.setLetterSpacing(-0.02f);
            Layout time = StaticLayout.Builder.obtain(d.time, 0, d.time.length(), tp, width).setIncludePad(false)
                    .setLineSpacing(0, 0.8f).setMaxLines(1).build();
            while (time.getLineWidth(0) > width && tp.getTextSize() > 50) {
                tp.setTextSize(tp.getTextSize() - 6);
                time = StaticLayout.Builder.obtain(d.time, 0, d.time.length(), tp, width).setIncludePad(false).setMaxLines(1).build();
            }
            // the time's own descent is room enough over the day
            cur -= time.getLineBaseline(0) + (story ? 34 : 22);
            canvas(cv, time, x, cur);
        } else if (d.moment != null && !d.moment.isEmpty()) {
            Layout m = layout(d.moment, paint(c, 600, story ? 48 : 34, body), width, 3, 22);
            cur -= m.getHeight();
            canvas(cv, m, x, cur);
        }
        cur -= story ? 36 : 22;
        Paint rule = new Paint();
        rule.setColor(INK);
        cv.drawRect(x, cur - 3, right, cur, rule);
        float ruleY = cur - 3;
        // from the top down: the place (beside the disc), then the title in what is left, sitting on the rule
        String place = d.city == null ? "" : d.city;
        if (d.detail != null && !d.detail.isEmpty()) place = place.isEmpty() ? d.detail : place + " · " + d.detail;
        float wordsTop = top;
        if (!place.isEmpty()) {
            Layout pl = layout(place, paint(c, 600, story ? 38 : 28, MUTED), (int) (width - dr * 0.9f), 1, 18);
            canvas(cv, pl, x, top);
            wordsTop = top + pl.getHeight() + 16;
        }
        float titleTop = Math.max(wordsTop, (story ? art.bottom : 0) + dr * 0.9f);
        float room = ruleY - (story ? 28 : 18) - titleTop;
        Layout title = layout(d.title == null ? "" : d.title, paint(c, 700, story ? 84 : 54, INK), width, story ? 3 : 3,
                story ? 36 : 26, Math.max(30, room));
        canvas(cv, title, x, Math.max(titleTop, ruleY - (story ? 28 : 18) - title.getHeight()));
        return b;
    }

    /**
     * No photo: the shot drawn plain, as the viewfinder draws it: a sky toned by the light, the horizon, the subject as
     * a dark block on it and the body at its height (behind the subject on its axis; behind you, the subject lit and the
     * body out of the picture, its glow at the edge).
     */
    static void scene(Canvas cv, Data d, RectF box) {
        double alt = Double.isNaN(d.alt) ? 3 : d.alt;
        Light.Kind k = d.moon ? Light.Kind.NIGHT : Light.of(alt);
        int top, low;
        switch (k) {
            case DAY: top = 0xFF9FC3DA; low = 0xFFE7E3D8; break;
            case GOLDEN: top = 0xFF8FA5BD; low = 0xFFF1C48E; break;
            case BLUE: top = 0xFF2E3F6E; low = 0xFF7D86A8; break;
            default: top = 0xFF141B33; low = 0xFF3A4366; break;
        }
        float horizon = box.top + box.height() * 0.70f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, box.top, 0, horizon, top, low, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(box.left, box.top, box.right, horizon, p);
        p.setShader(null);
        boolean dark = k == Light.Kind.NIGHT || k == Light.Kind.BLUE || k == Light.Kind.TWILIGHT;
        p.setColor(dark ? 0xFF10131F : 0xFF3B3A36);
        cv.drawRect(box.left, horizon, box.right, box.bottom, p);
        float cx = box.centerX();
        float sw = box.width() * 0.09f, sh = box.height() * 0.30f;
        // the body: 30° and up reaches near the top
        float span = horizon - box.top - box.height() * 0.08f;
        float r = Math.min(box.width(), box.height() * 1.33f) * 0.075f;
        float by = (float) (horizon - Math.max(-0.3, Math.min(1, alt / 30.0)) * span) - (alt < 1 ? -r * 0.15f : r * 0.2f);
        int bodyColour = d.moon ? 0xFFF2EFE7 : k == Light.Kind.DAY ? 0xFFFFF3D6 : DISC;
        if (!d.behindYou) {
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setShader(new android.graphics.RadialGradient(cx, by, r * 4, (bodyColour & 0x00FFFFFF) | 0x66000000, 0,
                    android.graphics.Shader.TileMode.CLAMP));
            cv.save();
            cv.clipRect(box.left, box.top, box.right, horizon);
            cv.drawCircle(cx, by, r * 4, glow);
            p.setColor(bodyColour);
            cv.drawCircle(cx, by, r, p);
            cv.restore();
        }
        // the subject: a slim tower with a shoulder, standing on the horizon
        p.setColor(dark ? 0xFF0A0C14 : 0xFF22211F);
        cv.drawRect(cx - sw / 2, horizon - sh, cx + sw / 2, horizon + 1, p);
        cv.drawRect(cx - sw * 0.9f, horizon - sh * 0.45f, cx + sw * 0.9f, horizon + 1, p);
        if (d.behindYou) {                                   // lit from in front: its face catches the light
            p.setColor(d.moon ? 0x33FFFFFF : 0x66F1A65A);
            cv.drawRect(cx - sw / 2, horizon - sh, cx + sw / 2, horizon, p);
        }
        p.setColor(0x55FFFFFF);
        cv.drawRect(box.left, horizon - 1, box.right, horizon + 1, p);
    }

    // ---- a trip: its name, its days, and its cities' landmarks ----

    /** One city of a trip: its name, how many shots there, and its landmarks (the drawn cover, or a landmark's photo). */
    static final class City {
        String name = "";
        int shots;
        Bitmap cover;      // City covers: the skyline of its landmarks, drawn by Claude (paper, an orange disc)
        Bitmap photo;      // else a photo of one of its landmarks, or your own photo of a shot there
    }

    /**
     * 4.12 (owner: "what is this in the shared trip"; the tiles were abstract sketches of each shot's line): the trip's
     * name, its days and how many shots in which cities, and a tile per city (up to three) showing its landmarks.
     */
    static Bitmap trip(Context c, String title, String dates, int count, List<City> cities, boolean story) {
        int w = story ? SW : W, h = story ? SH : H;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(PAPER);
        float pad = story ? 72 : 56;
        float headW = story ? w - 2 * pad : w * 0.36f;
        TextPaint p = paint(c, 700, story ? 88 : 64, INK);
        // 5.14 (owner: "too many repeated texts"): each thing said once. The planner names trips "Jeddah, Dec 18 to 22":
        // the days have their own line under it, so the name drops them; one city named by the title is not said again.
        String head = withoutDates(title == null || title.isEmpty() ? "My trip" : title, dates);
        Layout name = layout(head, p, (int) headW, 3, story ? 52 : 36);
        canvas(cv, name, pad, pad);
        float y = pad + name.getHeight() + 8;
        // 5.2.0 (owner): "Trip guide" is said here, on the picture shared out, not on every cover in the app
        Layout tg = layout("Trip guide", paint(c, 600, story ? 40 : 30, INK), (int) headW, 1, 20);
        canvas(cv, tg, pad, y);
        y += tg.getHeight() + 14;
        Layout dl = layout(dates == null ? "" : dates, paint(c, 600, story ? 42 : 32, 0xFFC4520F), (int) headW, 2, 20);
        canvas(cv, dl, pad, y);
        y += dl.getHeight() + 10;
        StringBuilder where = new StringBuilder(count == 1 ? "1 shot" : count + " shots");
        boolean oneCity = cities.size() == 1;
        boolean named = oneCity && head.toLowerCase(Locale.ROOT).contains(cities.get(0).name.toLowerCase(Locale.ROOT));
        if (!named) for (int i = 0; i < cities.size(); i++) {
            where.append(i == 0 ? " in " : i == cities.size() - 1 ? " and " : ", ").append(cities.get(i).name);
        }
        Layout wl = layout(where.toString(), paint(c, 500, story ? 36 : 28, MUTED), (int) headW, 4, 20);
        canvas(cv, wl, pad, y);
        y += wl.getHeight();
        int n = Math.max(1, Math.min(3, cities.size()));
        RectF area = story ? new RectF(pad, y + 56, w - pad, h - 190) : new RectF(w * 0.40f, pad, w - pad, h - pad);
        float gap = 16, th = (area.height() - gap * (n - 1)) / n;
        for (int i = 0; i < Math.min(3, cities.size()); i++) {
            RectF r = new RectF(area.left, area.top + i * (th + gap), area.right, area.top + i * (th + gap) + th);
            cityTile(c, cv, cities.get(i), r, !oneCity);     // one city: the words on the left already name it
        }
        if (cities.size() > 3) {
            TextPaint mp = paint(c, 600, 26, MUTED);
            String more = "+" + (cities.size() - 3) + (cities.size() - 3 == 1 ? " more city" : " more cities");
            cv.drawText(more, area.right - mp.measureText(more), Math.min(h - 12, area.bottom + 32), mp);
        }
        brand(c, cv, pad, h - pad, null);
        return b;
    }

    /** A city's tile: its landmarks (cover or photo) filling it, its name and shots on it. */
    private static void cityTile(Context c, Canvas cv, City city, RectF r, boolean words) {
        float rad = 22;
        Path clip = new Path();
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        Bitmap pic = city.cover != null ? city.cover : city.photo;
        boolean paper = city.cover != null;
        if (pic != null) cropped(cv, pic, r);
        else cv.drawColor(0xFFDCDAD4);
        if (!words) {
            cv.restore();
            return;
        }
        if (!paper && pic != null) {                       // a photo: a shade so white words read
            Paint sh = new Paint();
            sh.setShader(new android.graphics.LinearGradient(r.left, 0, r.left + r.width() * 0.7f, 0, 0x99000000, 0x00000000,
                    android.graphics.Shader.TileMode.CLAMP));
            cv.drawRect(r, sh);
        }
        int ink = paper || pic == null ? INK : 0xFFFFFFFF;
        float tx = r.left + 24, tw = r.width() * (paper ? 0.42f : 0.7f);
        Layout nm = layout(city.name, paint(c, 700, 44, ink), (int) tw, 2, 22, r.height() - 70);
        Layout ct = layout(city.shots == 1 ? "1 shot" : city.shots + " shots", paint(c, 500, 26, paper || pic == null ? MUTED : 0xE6FFFFFF),
                (int) tw, 1, 16);
        float top = r.top + Math.max(14, (r.height() - nm.getHeight() - ct.getHeight() - 6) / 2);
        canvas(cv, nm, tx, top);
        canvas(cv, ct, tx, top + nm.getHeight() + 6);
        cv.restore();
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

    /** Writes the card as card.png and opens the phone's share sheet with it and these words. */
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
            a.startActivity(Ui.chooser(a, send, "Share this card"));
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            return false;
        }
    }

    // ---- drawing ----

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

    /** The words of a card: the city, the title (it takes what space is left), the moment, the detail. */
    private static void text(Context c, Canvas cv, Data d, float x, float y, float w, float h, boolean story) {
        Layout city = d.city == null || d.city.isEmpty() ? null
                : layout(d.city, paint(c, 600, story ? 40 : 32, MUTED), (int) w, 1, 18);
        TextPaint mp = paint(c, 600, story ? 48 : 38, d.moon ? 0xFF5A4FCF : 0xFFC4520F);
        Layout moment = d.moment == null || d.moment.isEmpty() ? null : layout(d.moment, mp, (int) w, 2, 24);
        Layout detail = d.detail == null || d.detail.isEmpty() ? null
                : layout(d.detail, paint(c, 500, story ? 38 : 30, MUTED), (int) w, 2, 20);
        float fixed = (city == null ? 0 : city.getHeight() + 14) + (moment == null ? 0 : moment.getHeight() + 14)
                + (detail == null ? 0 : detail.getHeight() + 8) + 22;
        Layout title = layout(d.title == null ? "" : d.title, paint(c, 700, story ? 96 : 76, INK), (int) w, story ? 5 : 4,
                story ? 36 : 30, Math.max(60, h - fixed));
        float cur = y;
        if (city != null) { canvas(cv, city, x, cur); cur += city.getHeight() + 14; }
        canvas(cv, title, x, cur);
        cur += title.getHeight() + 22;
        if (moment != null) { canvas(cv, moment, x, cur); cur += moment.getHeight() + 10; }
        if (detail != null) canvas(cv, detail, x, cur);
    }

    /** The foot (5.7): the store's mark, three points on one line (you, the subject, the sun), then the name. */
    private static void brand(Context c, Canvas cv, float x, float baseline, String by) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float s = 34, cy = baseline - 12;
        p.setColor(INK);
        p.setStrokeWidth(3);
        cv.drawLine(x + 6, cy + 10, x + s * 1.5f, cy - 12, p);
        cv.drawCircle(x + 6, cy + 10, 6, p);
        cv.drawCircle(x + s * 0.75f, cy - 1, 6, p);
        p.setColor(DISC);
        cv.drawCircle(x + s * 1.5f, cy - 12, 11, p);
        TextPaint t = paint(c, 700, 32, INK);
        cv.drawText(by == null ? "SunWhere" : by + " on SunWhere", x + s * 1.5f + 26, baseline, t);
    }

    /** The picture fills the rounded box, cut from its middle. */
    private static void cropped(Canvas cv, Bitmap src, RectF box) { cropped(cv, src, box, 28); }

    private static void cropped(Canvas cv, Bitmap src, RectF box, float radius) {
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
        Path clip = new Path();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        cv.drawBitmap(src, from, box, new Paint(Paint.FILTER_BITMAP_FLAG));
        cv.restore();
    }

}
