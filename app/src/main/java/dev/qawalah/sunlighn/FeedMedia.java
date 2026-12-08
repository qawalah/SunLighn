package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * 5.16 (owner, of People's guides: "revamp the whole page, like a social app, feed like cards; that icon is shit"): a
 * guide's picture, drawn by the phone from the guide's own shots, never the card the server keeps (old cards were drawn
 * by older apps). A shot: its landmark's real photo (Wikipedia, Commons, as the planner's cards), or the guide's own
 * result photo when it has one; a trip: up to three of its landmarks as a mosaic. Until a photo comes, or with none, the
 * shot is drawn as the share card draws it (the sky by the light, the horizon, the subject, the body at its height). The
 * moment is written on the picture, over a shade at its foot: a shot's time large with its side of the day and day; a
 * trip's count of shots with its days. 4:3, the shape a feed shows on a phone.
 */
final class FeedMedia extends FrameLayout {
    /** Photos already fetched, kept for the session: a guide's own photo by its id, a landmark by its key. */
    private static final Map<String, Bitmap> PHOTOS = new HashMap<>();
    private static final Map<String, String> CREDITS = new HashMap<>();

    private final float aspect;

    FeedMedia(Context c, Ui.Palette p, JSONObject g, float aspect) {
        super(c);
        this.aspect = aspect;
        setClipToOutline(true);
        setBackground(Ui.shape(c, 0xFF141B33, 0, 0, false));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        List<Trip.Line> shots = shots(g);
        String city = g.optString("city");
        // the tiles: one landmark each, up to three
        List<Trip.Line> tiles = new ArrayList<>();
        for (Trip.Line l : shots) {
            if (tiles.size() >= 3) break;
            boolean same = false;
            for (Trip.Line t : tiles) same |= sameSubject(t, l);
            if (!same) tiles.add(l);
        }
        LinearLayout row = new LinearLayout(c);
        addView(row, new LayoutParams(-1, -1));
        int gap = Math.max(1, Ui.dp(c, 2));
        List<ImageView> views = new ArrayList<>();
        List<TextView> credits = new ArrayList<>();
        if (tiles.isEmpty()) {
            views.add(tile(c, row, null, 1f, 0, credits));
        } else if (tiles.size() == 1) {
            views.add(tile(c, row, tiles.get(0), 1f, 0, credits));
        } else {
            views.add(tile(c, row, tiles.get(0), tiles.size() == 3 ? 2f : 1f, 0, credits));
            if (tiles.size() == 2) {
                views.add(tile(c, row, tiles.get(1), 1f, gap, credits));
            } else {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -1, 1f);
                cl.setMarginStart(gap);
                row.addView(col, cl);
                views.add(tile(c, col, tiles.get(1), 1f, 0, credits));
                views.add(tile(c, col, tiles.get(2), 1f, gap, credits));
            }
        }
        // the shade and the words at the foot
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xB3000000, 0x4D000000, 0x00000000, 0x00000000}));
        addView(shade, new LayoutParams(-1, -1));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 16);
        words.setPadding(pad, 0, pad, Ui.dp(c, 14));
        moment(c, words, shots, city);
        addView(words, new LayoutParams(-1, -2, Gravity.BOTTOM));
        // the photos, when they come: the guide's own first, else each landmark
        String id = g.optString("id");
        boolean own = g.optInt("photos") > 0 && !"friends".equals(g.optString("level"));
        if (own) {
            Bitmap have = PHOTOS.get("g:" + id);
            if (have != null) views.get(0).setImageBitmap(have);
            else Social.guidePhoto(c, id, 1, bm -> {
                if (bm == null) return;
                PHOTOS.put("g:" + id, bm);
                views.get(0).setImageBitmap(bm);
                credits.get(0).setText("");
            });
        }
        for (int i = 0; i < tiles.size(); i++) {
            if (i == 0 && own) continue;
            landmark(c, tiles.get(i), city, views.get(i), credits.get(i), own && i == 0);
        }
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.round(width / aspect), MeasureSpec.EXACTLY));
    }

    private ImageView tile(Context c, LinearLayout into, Trip.Line l, float weight, int gapBefore, List<TextView> credits) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(new Scene(l));                // drawn at the tile's own shape until a photo covers it
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(iv, new LayoutParams(-1, -1));
        TextView credit = Ui.text(c, "", 9, 500, 0xE6FFFFFF);
        credit.setShadowLayer(Ui.dp(c, 3), 0, 0, 0xCC000000);
        credit.setSingleLine(true);
        credit.setEllipsize(android.text.TextUtils.TruncateAt.END);
        credit.setPadding(Ui.dp(c, 8), Ui.dp(c, 6), Ui.dp(c, 8), 0);
        f.addView(credit, new LayoutParams(-1, -2, Gravity.TOP));
        credits.add(credit);
        boolean vertical = into.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams lp = vertical ? new LinearLayout.LayoutParams(-1, 0, weight)
                : new LinearLayout.LayoutParams(0, -1, weight);
        if (vertical) lp.topMargin = gapBefore;
        else lp.setMarginStart(gapBefore);
        into.addView(f, lp);
        return iv;
    }

    /** The shot drawn plain, as the share card draws it, at whatever shape the tile is: what shows until a photo comes. */
    private static final class Scene extends android.graphics.drawable.Drawable {
        private final ShareCard.Data d = new ShareCard.Data();
        Scene(Trip.Line l) {
            if (l == null) return;
            d.moon = l.moon;
            d.behindYou = l.mode != 0;
            if (l.timeMs > 0) {
                double[] a = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
                d.alt = a[1];
            }
        }
        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            cv.save();
            cv.clipRect(b);
            ShareCard.scene(cv, d, new RectF(b));
            cv.restore();
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    private static void landmark(Context c, Trip.Line l, String city, ImageView iv, TextView credit, boolean skip) {
        if (skip || l.subjectName == null || l.subjectName.trim().isEmpty()) return;
        String k = Landmarks.key(l.subjectName, l.subLat, l.subLon);
        Bitmap have = PHOTOS.get(k);
        if (have != null) {
            iv.setImageBitmap(have);
            credit.setText(CREDITS.get(k));
            return;
        }
        Planner.Idea i = new Planner.Idea();
        i.name = l.subjectName;
        i.lat = l.subLat;
        i.lon = l.subLon;
        Landmarks.get(c, i, city, ph -> {
            if (ph == null || ph.bitmap == null) return;
            PHOTOS.put(k, ph.bitmap);
            CREDITS.put(k, ph.credit);
            iv.setImageBitmap(ph.bitmap);
            credit.setText(ph.credit);
        });
    }

    /** The moment on the picture: a shot's time large, its side of the day and its day; a trip's shots and days. */
    private static void moment(Context c, LinearLayout words, List<Trip.Line> shots, String city) {
        if (shots.isEmpty()) return;
        Trip.Line first = shots.get(0);
        TimeZone tz = Zones.of(c, first.subLat, first.subLon);
        if (shots.size() == 1 && first.timeMs > 0) {
            ShareCard.Data d = new ShareCard.Data();
            ShareCard.moment(c, d, first, tz);
            TextView time = Ui.figures(c, Ui.text(c, d.time, 34, 700, 0xFFFFFFFF), 600);
            time.setShadowLayer(Ui.dp(c, 6), 0, Ui.dp(c, 1), 0x99000000);
            words.addView(time);
            TextView line = Ui.text(c, (d.side == null ? "" : d.side + " · ") + d.day, 14, 600, 0xF2FFFFFF);
            line.setShadowLayer(Ui.dp(c, 4), 0, Ui.dp(c, 1), 0x99000000);
            line.setSingleLine(true);
            line.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(line);
            return;
        }
        long lo = Long.MAX_VALUE, hi = 0;
        int sun = 0, moon = 0;
        for (Trip.Line l : shots) {
            if (l.moon) moon++;
            else sun++;
            if (l.timeMs > 0) {
                lo = Math.min(lo, l.timeMs);
                hi = Math.max(hi, l.timeMs);
            }
        }
        TextView count = Ui.text(c, shots.size() + " shots", 30, 700, 0xFFFFFFFF);
        count.setShadowLayer(Ui.dp(c, 6), 0, Ui.dp(c, 1), 0x99000000);
        words.addView(count);
        String days = hi > 0 ? Fmt.days(c, lo, hi, tz) : "";
        String bodies = sun > 0 && moon > 0 ? sun + " sun · " + moon + " moon" : "";
        String s = days + (days.isEmpty() || bodies.isEmpty() ? "" : " · ") + bodies;
        if (!s.isEmpty()) {
            TextView line = Ui.text(c, s, 14, 600, 0xF2FFFFFF);
            line.setShadowLayer(Ui.dp(c, 4), 0, Ui.dp(c, 1), 0x99000000);
            line.setSingleLine(true);
            words.addView(line);
        }
    }

    static List<Trip.Line> shots(JSONObject g) {
        List<Trip.Line> out = new ArrayList<>();
        JSONArray a = g.optJSONArray("shots");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.optJSONObject(i);
            if (s == null) continue;
            Trip.Line l = ShotLink.decode(s.optString("code"));
            if (l == null) continue;
            if ((l.subjectName == null || l.subjectName.isEmpty()) && !s.optString("name").isEmpty()) l.subjectName = s.optString("name");
            out.add(l);
        }
        out.sort((x, y) -> Long.compare(x.timeMs <= 0 ? Long.MAX_VALUE : x.timeMs, y.timeMs <= 0 ? Long.MAX_VALUE : y.timeMs));
        return out;
    }

    private static boolean sameSubject(Trip.Line a, Trip.Line b) {
        return Math.abs(a.subLat - b.subLat) < 0.0005 && Math.abs(a.subLon - b.subLon) < 0.0005;
    }
}
