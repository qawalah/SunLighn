package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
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
import java.util.Random;
import java.util.TimeZone;

/**
 * A guide's picture in People's feed (5.19; 5.20, owner: "the pictures pulled are shit"). Drawn by the phone from the
 * guide's own shots, never the card the server keeps. In order: the guide's own result photo; else a photo of the
 * landmark from a Wikipedia article that names it and stands near it (`Landmarks.strict`: never a Commons file found by
 * place or words, which can be any photo taken there); else a drawn poster of the moment ({@link Poster}: the sky in its
 * light, the body glowing at its height, stars at night, and the city's own skyline as a silhouette when its cover was
 * drawn). A trip shows up to three landmarks as a mosaic. The moment is written on it over a shade; a photo fades in when
 * it comes; the open guide's picture drifts slowly ({@link #drift}). 4:3.
 */
final class FeedMedia extends FrameLayout {
    private static final Map<String, Bitmap> PHOTOS = new HashMap<>();
    private static final Map<String, String> CREDITS = new HashMap<>();

    private final float aspect;
    private final List<ImageView> photos = new ArrayList<>();

    private final boolean compact;

    FeedMedia(Context c, Ui.Palette p, JSONObject g, float aspect) { this(c, p, g, aspect, false); }

    /** {@code compact}: a profile's grid tile; one small line on the picture, the credit smaller. */
    FeedMedia(Context c, Ui.Palette p, JSONObject g, float aspect, boolean compact) {
        super(c);
        this.compact = compact;
        this.aspect = aspect;
        setClipToOutline(true);
        setBackgroundColor(0xFF141B33);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        List<Trip.Line> shots = shots(g);
        String city = g.optString("city");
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
        List<TextView> credits = new ArrayList<>();
        if (tiles.size() <= 1) {
            tile(c, row, tiles.isEmpty() ? null : tiles.get(0), city, 1f, 0, credits);
        } else {
            tile(c, row, tiles.get(0), city, tiles.size() == 3 ? 2f : 1f, 0, credits);
            if (tiles.size() == 2) tile(c, row, tiles.get(1), city, 1f, gap, credits);
            else {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -1, 1f);
                cl.setMarginStart(gap);
                row.addView(col, cl);
                tile(c, col, tiles.get(1), city, 1f, 0, credits);
                tile(c, col, tiles.get(2), city, 1f, gap, credits);
            }
        }
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xB3000000, 0x40000000, 0x00000000, 0x00000000}));
        addView(shade, new LayoutParams(-1, -1));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 16);
        if (compact) pad = Ui.dp(c, 10);
        words.setPadding(pad, 0, pad, Ui.dp(c, compact ? 8 : 14));
        moment(c, words, shots, compact);
        addView(words, new LayoutParams(-1, -2, Gravity.BOTTOM));
        String id = g.optString("id");
        boolean own = g.optInt("photos") > 0 && !"friends".equals(g.optString("level"));
        if (own) {
            Bitmap have = PHOTOS.get("g:" + id);
            if (have != null) show(photos.get(0), have, false);
            else Social.guidePhoto(c, id, 1, bm -> {
                if (bm == null) return;
                PHOTOS.put("g:" + id, bm);
                show(photos.get(0), bm, true);
            });
        }
        for (int i = 0; i < tiles.size(); i++) {
            if (i == 0 && own) continue;
            landmark(c, tiles.get(i), city, photos.get(i), credits.get(i));
        }
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.round(width / aspect), MeasureSpec.EXACTLY));
    }

    /** The open guide's picture: a slow push in on the photos and posters (12 s, once); nothing with animations off. */
    void drift() {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        for (ImageView iv : photos) {
            View tile = (View) iv.getParent();
            tile.animate().scaleX(1.07f).scaleY(1.07f).setDuration(12000)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    private void tile(Context c, LinearLayout into, Trip.Line l, String city, float weight, int gapBefore, List<TextView> credits) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(new Poster(c, l, city));
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(iv, new LayoutParams(-1, -1));
        photos.add(iv);
        // the licence's credit: small, quiet, in the tile's top right corner over a faint shade
        TextView credit = Ui.text(c, "", compact ? 7 : 9, 500, 0xBFFFFFFF);
        credit.setShadowLayer(Ui.dp(c, 2), 0, 0, 0x99000000);
        credit.setSingleLine(true);
        credit.setEllipsize(android.text.TextUtils.TruncateAt.END);
        credit.setGravity(Gravity.END);
        credit.setPadding(Ui.dp(c, 8), Ui.dp(c, 6), Ui.dp(c, 8), 0);
        LayoutParams crl = new LayoutParams(-1, -2, Gravity.TOP | Gravity.END);
        crl.leftMargin = Ui.dp(c, 64);
        f.addView(credit, crl);
        credits.add(credit);
        // the tile's clip holds the drift inside it
        FrameLayout clip = new FrameLayout(c);
        clip.setClipChildren(true);
        clip.addView(f, new LayoutParams(-1, -1));
        boolean vertical = into.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams lp = vertical ? new LinearLayout.LayoutParams(-1, 0, weight)
                : new LinearLayout.LayoutParams(0, -1, weight);
        if (vertical) lp.topMargin = gapBefore;
        else lp.setMarginStart(gapBefore);
        into.addView(clip, lp);
    }

    private static void show(ImageView iv, Bitmap b, boolean fade) {
        iv.setImageBitmap(b);
        if (!fade || !android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        iv.setAlpha(0f);
        iv.animate().alpha(1f).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private static void landmark(Context c, Trip.Line l, String city, ImageView iv, TextView credit) {
        if (l == null || l.subjectName == null || l.subjectName.trim().isEmpty()) return;
        String k = "s_" + Landmarks.key(l.subjectName, l.subLat, l.subLon);
        Bitmap have = PHOTOS.get(k);
        if (have != null) {
            show(iv, have, false);
            credit.setText(CREDITS.get(k));
            return;
        }
        Landmarks.strict(c, l.subjectName, city, l.subLat, l.subLon, ph -> {
            if (ph == null || ph.bitmap == null) return;
            PHOTOS.put(k, ph.bitmap);
            CREDITS.put(k, ph.credit);
            show(iv, ph.bitmap, true);
            credit.setText(ph.credit);
        });
    }

    /**
     * The moment drawn, when there is no photo: a sky in the moment's light (day, golden hour, blue hour, night), the sun
     * or moon glowing at its height a little right of the middle, stars at night, and along the foot the city's own
     * skyline as a silhouette (its cover's design, when Saved has drawn one) or a low line of land. Drawn at the tile's
     * own shape.
     */
    static final class Poster extends android.graphics.drawable.Drawable {
        private final boolean moon, behindYou;
        private final double alt;
        private final Covers.Design design;
        private final long seed;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Poster(Context c, Trip.Line l, String city) {
            moon = l != null && l.moon;
            behindYou = l != null && l.mode != 0;
            double a = 3;
            if (l != null && l.timeMs > 0) {
                double[] pos = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
                a = pos[1];
            }
            alt = a;
            Covers.Design d = null;
            try {
                d = city == null || city.isEmpty() ? null : Covers.design(c, city);
            } catch (RuntimeException ignored) {
            }
            design = d;
            seed = l == null ? 7 : Math.round(l.subLat * 1000) * 31 + Math.round(l.subLon * 1000);
        }

        @Override public void draw(Canvas cv) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float w = b.width(), h = b.height();
            Light.Kind k = moon ? (alt > 6 ? Light.Kind.BLUE : Light.Kind.NIGHT) : Light.of(alt);
            int top, mid, low;
            switch (k) {
                case DAY: top = 0xFF4F86B8; mid = 0xFF8FB7D6; low = 0xFFDCE6EA; break;
                case GOLDEN: top = 0xFF3B4E7A; mid = 0xFFC9826A; low = 0xFFF4C27E; break;
                case BLUE: top = 0xFF141E40; mid = 0xFF2C3E73; low = 0xFF6E7BAA; break;
                default: top = 0xFF070B1C; mid = 0xFF111A3A; low = 0xFF27315C; break;
            }
            float horizon = b.top + h * 0.74f;
            paint.setShader(new LinearGradient(0, b.top, 0, horizon, new int[]{top, mid, low}, new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRect(b.left, b.top, b.right, horizon, paint);
            paint.setShader(null);
            boolean dark = k == Light.Kind.NIGHT || k == Light.Kind.BLUE;
            if (dark) {                                       // stars, the same each time for a place
                Random r = new Random(seed);
                paint.setColor(0xFFFFFFFF);
                int n = (int) (w * h / 2600);
                for (int i = 0; i < n; i++) {
                    float x = b.left + r.nextFloat() * w, y = b.top + r.nextFloat() * (horizon - b.top) * 0.85f;
                    paint.setAlpha(60 + r.nextInt(150));
                    cv.drawCircle(x, y, Math.max(0.8f, r.nextFloat() * 1.8f) * (w / 360f), paint);
                }
                paint.setAlpha(255);
            }
            // the body, glowing, at its height: the horizon at 0°, near the top at 30° and above
            float span = horizon - b.top - h * 0.14f;
            float r = Math.min(w, h * 1.33f) * 0.055f;
            float bx = b.left + w * (behindYou ? 0.86f : 0.62f);
            float by = (float) (horizon - Math.max(0, Math.min(1, alt / 30.0)) * span) - r * 0.6f;
            int glow = moon ? 0xFFE9ECF8 : k == Light.Kind.DAY ? 0xFFFFF6DA : 0xFFFFC46B;
            int disc = moon ? 0xFFF4F1E8 : k == Light.Kind.DAY ? 0xFFFFF8E6 : 0xFFFFD58A;
            paint.setShader(new RadialGradient(bx, by, r * 7, new int[]{(glow & 0x00FFFFFF) | 0x80000000,
                    (glow & 0x00FFFFFF) | 0x26000000, 0}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(bx, by, r * 7, paint);
            paint.setShader(null);
            paint.setColor(disc);
            cv.drawCircle(bx, by, r, paint);
            if (moon) {                                      // a soft shadow side, so it reads as the moon
                paint.setColor(0x2E2B3561);
                cv.drawCircle(bx + r * 0.35f, by - r * 0.1f, r * 0.82f, paint);
            }
            // the land: the city's skyline as a silhouette, else a low line of hills
            int land = dark ? 0xFF05070F : k == Light.Kind.GOLDEN ? 0xFF1B1820 : 0xFF2A2E36;
            if (design != null) {
                int layer = cv.saveLayer(b.left, b.top, b.right, b.bottom, null);
                Covers.skyline(cv, design, b.left + w * 0.04f, b.right - w * 0.04f, horizon, h * 0.42f, b.left, b.right);
                Paint tint = new Paint();
                tint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
                tint.setColor(land);
                cv.drawRect(b.left, b.top, b.right, b.bottom, tint);
                cv.restoreToCount(layer);
            } else {
                android.graphics.Path hills = new android.graphics.Path();
                hills.moveTo(b.left, horizon);
                Random rr = new Random(seed + 3);
                int steps = 7;
                for (int i = 0; i <= steps; i++) {
                    float x = b.left + w * i / steps, y = horizon - h * (0.02f + rr.nextFloat() * 0.05f);
                    hills.lineTo(x, y);
                }
                hills.lineTo(b.right, horizon);
                hills.close();
                paint.setColor(land);
                cv.drawPath(hills, paint);
            }
            paint.setColor(land);
            cv.drawRect(b.left, horizon - 1, b.right, b.bottom, paint);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /** The moment on the picture: a shot's time large, its side of the day and its day; a trip's shots and days. */
    private static void moment(Context c, LinearLayout words, List<Trip.Line> shots, boolean compact) {
        if (shots.isEmpty()) return;
        Trip.Line first = shots.get(0);
        TimeZone tz = Zones.of(c, first.subLat, first.subLon);
        if (shots.size() == 1 && first.timeMs > 0) {
            ShareCard.Data d = new ShareCard.Data();
            ShareCard.moment(c, d, first, tz);
            d.day = Fmt.day(c, first.timeMs, tz);
            TextView time = Ui.figures(c, Ui.text(c, d.time, compact ? 20 : 34, 700, 0xFFFFFFFF), 600);
            time.setShadowLayer(Ui.dp(c, 6), 0, Ui.dp(c, 1), 0x99000000);
            words.addView(time);
            if (compact) return;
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
        TextView count = Ui.text(c, shots.size() + " shots", compact ? 18 : 30, 700, 0xFFFFFFFF);
        count.setShadowLayer(Ui.dp(c, 6), 0, Ui.dp(c, 1), 0x99000000);
        words.addView(count);
        if (compact) return;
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
