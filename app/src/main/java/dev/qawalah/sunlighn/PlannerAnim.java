package dev.qawalah.sunlighn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What the AI planner is doing, as a small scene (4.5; redrawn in 5.7, owner: "drawn icons of each stage sliding in from
 * right to left, and other elements roaming around, like sliding buildings, a hovering magnifier, a map icon").
 *
 * <p>The city slides past from right to left in two layers (the far one slower), with small line icons (a map, a pin, a
 * magnifier, a calendar) drifting across the sky. Each stage of the work has its own drawn icon, in the app's line style,
 * on a paper disc in the middle; when the stage changes, the old icon leaves to the left and the new one comes in from the
 * right (one authored move, ease-out). Each stage also has its own roamer over the city:
 * <ol start="0">
 *   <li>Finding the city: a folded map, a pin dropping onto it.</li>
 *   <li>Claude choosing: a list being written with a spark; a magnifier hovers over the city and the building under the
 *       glass lights up.</li>
 *   <li>Finding the places: the map searched by a magnifier, pins popping where it passed; pins drop onto the landmarks
 *       as they slide in.</li>
 *   <li>Working out the light: the body on its arc over a horizon; in the sky the body travels its arc with dashed lines
 *       to the pinned landmarks.</li>
 *   <li>Sharing out the days: a calendar filling day by day; the landmarks' pins are numbered.</li>
 * </ol>
 * With the phone's animations off it stands still on the stage's icon. It stops drawing while hidden or detached.
 */
final class PlannerAnim extends View {
    static final int STAGES = 5;
    private static final long SLIDE_IN = 620, SLIDE_OUT = 320;

    private final Ui.Palette p;
    private final boolean moon;
    private final boolean moving;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private DashPathEffect arcDash;
    private final RectF rect = new RectF();
    private final float k;

    private int stage = -1, previous = -1;
    private long changedAt, born;
    private final List<float[]> far = new ArrayList<>(), near = new ArrayList<>();   // x, width, height, kind, landmark
    private float farTile, nearTile;

    PlannerAnim(Context c, Ui.Palette p, boolean moon) {
        super(c);
        this.p = p;
        this.moon = moon;
        this.k = c.getResources().getDisplayMetrics().density;
        this.moving = android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);    // the steps under it say it in words
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        text.setTypeface(Ui.font(c, 700));
        text.setTextAlign(Paint.Align.CENTER);
        born = SystemClock.uptimeMillis();
    }

    /** The stage under way, 0 (the city) to 4 (the days); a change slides the new stage's icon in. */
    void setStep(int step) {
        step = Math.max(0, Math.min(STAGES - 1, step));
        if (step == stage) return;
        previous = stage;
        stage = step;
        changedAt = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        invalidate();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float ground = ground(h);
        Random r = new Random(7);                       // the same city every time
        far.clear();
        near.clear();
        farTile = city(far, r, w * 1.3f, 10, 26, 2, 7, 0.20f * ground, 0.52f * ground, false);
        nearTile = city(near, r, w * 1.6f, 14, 30, 7, 20, 0.10f * ground, 0.32f * ground, true);
    }

    /** One tile of skyline, repeated as it slides; returns the tile's width. */
    private float city(List<float[]> into, Random r, float tile, int wLo, int wHi, int gLo, int gHi, float hLo, float hHi,
                       boolean landmarks) {
        float x = 0;
        int n = 0;
        while (x < tile) {
            float bw = (wLo + r.nextInt(wHi - wLo)) * k;
            float bh = hLo + r.nextFloat() * (hHi - hLo);
            boolean mark = landmarks && n % 3 == 1;
            int kind = mark ? 1 + (n / 3) % 2 : (landmarks && r.nextInt(5) == 0 ? 1 : 0);
            if (mark) bh = Math.max(bh, hLo + 0.7f * (hHi - hLo));
            into.add(new float[]{x, bw, bh, kind, mark ? 1 : 0});
            x += bw + (gLo + r.nextInt(gHi - gLo)) * k;
            n++;
        }
        return x;
    }

    private static float ground(float h) { return h * 0.82f; }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (far.isEmpty()) onSizeChanged((int) w, (int) h, 0, 0);
        long now = SystemClock.uptimeMillis();
        float t = moving ? (now - born) / 1000f : 2.2f;                 // seconds; still: a fixed, readable moment
        float st = moving ? (now - changedAt) / 1000f : 2.2f;           // seconds into the stage
        float ground = ground(h);
        int body = Ui.accentColor(Ui.ACCENT_FOLLOW, moon, p.night, p.design);
        int s = Math.max(0, stage);

        // the ground
        fill.setColor(Ui.withAlpha(p.text, 18));
        c.drawRect(0, ground, w, h, fill);

        // the far city, slow; the icons drifting over it
        float farShift = (t * 12 * k) % farTile;
        fill.setColor(Ui.withAlpha(p.text, 34));
        for (float[] b : far) for (float o = -farShift; o < w; o += farTile) {
            float x = b[0] + o;
            if (x + b[1] < 0 || x > w) continue;
            c.drawRect(x, ground - b[2], x + b[1], ground, fill);
        }
        drifters(c, w, ground, t);

        // the body on its arc (working out the light, then sharing out the days)
        float bx = 0, by = 0;
        if (s >= 3) {
            double a = Math.PI * (0.10 + 0.80 * ((t / 7f) % 1f));
            bx = (float) (w / 2 - Math.cos(a) * w * 0.43);
            by = (float) (ground - Math.sin(a) * ground * 0.86);
            line.setStrokeWidth(1.5f * k);
            line.setColor(Ui.withAlpha(body, 90));
            if (arcDash == null) arcDash = new DashPathEffect(new float[]{2 * k, 5 * k}, 0);   // 6.28 (audit P3-3)
            line.setPathEffect(arcDash);
            rect.set(w * 0.07f, ground - ground * 0.86f, w * 0.93f, ground + ground * 0.86f);
            c.drawArc(rect, 180, 180, false, line);
            line.setPathEffect(null);
        }

        // the near city, faster: landmarks are pinned as they come in, lined up with the body, then numbered
        float nearShift = (t * 26 * k) % nearTile;
        for (int i = 0; i < near.size(); i++) for (float o = -nearShift, lap = 0; o < w; o += nearTile, lap++) {
            float[] b = near.get(i);
            float x = b[0] + o;
            if (x + b[1] < 0 || x > w) continue;
            boolean lit = s == 1 && lensOver(x, b[1], w, t);
            building(c, x, b[1], b[2], (int) b[3], ground, lit ? Ui.withAlpha(body, 150) : Ui.withAlpha(p.text, 62));
            if (b[4] == 1 && s >= 2) {
                float cx = x + b[1] / 2, top = ground - b[2] - (b[3] == 1 ? 12 * k : b[3] == 2 ? b[1] / 2 : 0);
                float drop = clamp((w * 0.96f - cx) / (w * 0.16f));      // drops in as the landmark arrives
                if (drop <= 0) continue;
                float py = top - 3 * k - (1 - ease(drop)) * ground * 0.45f;
                if (s == 3) {
                    line.setStrokeWidth(1.4f * k);
                    line.setColor(Ui.withAlpha(body, 140));
                    line.setPathEffect(new DashPathEffect(new float[]{5 * k, 4 * k}, -t * 40 * k));
                    c.drawLine(cx, py - 8 * k, bx, by, line);
                    line.setPathEffect(null);
                }
                int number = s == 4 ? 1 + (i / 3 + (int) lap * ((near.size() + 2) / 3)) % 9 : 0;
                pin(c, cx, py, 7 * k, s == 4 ? body : Ui.routeBlue(), number, Math.min(1, drop * 1.5f));
            }
        }
        fill.setColor(Ui.withAlpha(p.text, 120));
        c.drawRect(0, ground - 0.75f * k, w, ground + 0.75f * k, fill);

        if (s >= 3) {                                    // the body itself, over the city
            fill.setColor(Ui.withAlpha(body, 60));
            c.drawCircle(bx, by, 14 * k, fill);
            disc(c, bx, by, 8.5f * k, body);
        }

        // the stage's icon on its disc: the old one leaves to the left, the new one comes in from the right
        float cx = w / 2, cy = h * 0.36f, R = 34 * k;
        float in = moving ? clamp((now - changedAt) / (float) SLIDE_IN) : 1;
        float out = moving ? clamp((now - changedAt) / (float) SLIDE_OUT) : 1;
        float travel = w / 2 + R + 8 * k;
        if (previous >= 0 && out < 1) stageCard(c, previous, cx - out * out * travel, cy, R, 1 - out, 9, body);
        if (stage >= 0) stageCard(c, stage, cx + (1 - expo(in)) * travel, cy, R, Math.min(1, in * 2.2f), st, body);

        if (s == 1) magnifier(c, lensX(w, t), lensY(ground, t), 12 * k, body);    // hovering over the city, in front

        if (moving && isShown()) postInvalidateOnAnimation();
    }

    // ---- the roamers ----

    private float lensX(float w, float t) { return (float) (w * (0.5 + 0.40 * Math.sin(t * 0.55))); }

    private float lensY(float ground, float t) { return (float) (ground - 34 * k + 5 * k * Math.sin(t * 1.7)); }

    private boolean lensOver(float x, float bw, float w, float t) {
        float lx = lensX(w, t);
        return lx > x - 2 * k && lx < x + bw + 2 * k;
    }

    /** Small line icons drifting across the sky, right to left, each at its own speed and height. */
    private void drifters(Canvas c, float w, float ground, float t) {
        float[][] d = {{0, 0.16f, 15, 0}, {1, 0.30f, 10, 0.45f}, {2, 0.10f, 19, 0.75f}, {3, 0.24f, 13, 0.2f}};
        float size = 15 * k, span = w + 4 * size;
        for (float[] e : d) {
            float x = w + 2 * size - ((t * e[2] * k + e[3] * span) % span);
            float y = ground * e[1] + (float) Math.sin(t * 1.3 + e[3] * 9) * 2 * k + size;
            float fade = Math.min(clamp(x / (w * 0.15f)), clamp((w - x) / (w * 0.15f)));
            int ink = Ui.withAlpha(p.muted, (int) (120 * fade));
            c.save();
            c.translate(x - size / 2, y - size / 2);
            c.scale(size / 24f, size / 24f);
            line.setStrokeWidth(1.8f);
            line.setColor(ink);
            switch ((int) e[0]) {
                case 0: map(c, ink); break;
                case 1: smallPin(c, ink); break;
                case 2: glass(c, 10, 10, 6, ink); break;
                default: calendarFrame(c, ink); break;
            }
            c.restore();
        }
    }

    private void building(Canvas c, float x, float bw, float bh, int kind, float ground, int color) {
        fill.setColor(color);
        c.drawRect(x, ground - bh, x + bw, ground, fill);
        if (kind == 1) {                                 // a spire
            path.reset();
            path.moveTo(x + bw * 0.25f, ground - bh);
            path.lineTo(x + bw / 2, ground - bh - 12 * k);
            path.lineTo(x + bw * 0.75f, ground - bh);
            path.close();
            c.drawPath(path, fill);
        } else if (kind == 2) {                          // a dome
            rect.set(x, ground - bh - bw / 2, x + bw, ground - bh + bw / 2);
            c.drawArc(rect, 180, 180, true, fill);
        }
    }

    private void pin(Canvas c, float x, float tip, float r, int color, int number, float alpha) {
        int a = (int) (255 * alpha);
        float cy = tip - r * 1.6f;
        path.reset();
        path.moveTo(x, tip);
        path.lineTo(x - r * 0.62f, cy + r * 0.55f);
        path.lineTo(x + r * 0.62f, cy + r * 0.55f);
        path.close();
        fill.setColor(Ui.withAlpha(p.bg, a));
        c.drawCircle(x, cy, r + 1.6f * k, fill);
        fill.setColor(Ui.withAlpha(color, a));
        c.drawPath(path, fill);
        c.drawCircle(x, cy, r, fill);
        if (number > 0) {
            text.setTextSize(r * 1.25f);
            text.setColor(Ui.withAlpha(0xFFFFFFFF, a));
            c.drawText(String.valueOf(number), x, cy - (text.descent() + text.ascent()) / 2, text);
        } else {
            fill.setColor(Ui.withAlpha(0xFFFFFFFF, a));
            c.drawCircle(x, cy, r * 0.36f, fill);
        }
    }

    private void magnifier(Canvas c, float x, float y, float r, int color) {
        fill.setColor(Ui.withAlpha(p.bg, 150));
        c.drawCircle(x, y, r, fill);
        fill.setColor(Ui.withAlpha(color, 40));
        c.drawCircle(x, y, r, fill);
        line.setStrokeWidth(2.4f * k);
        line.setColor(p.text);
        c.drawCircle(x, y, r, line);
        line.setStrokeWidth(3.4f * k);
        float d = r * 0.71f;
        c.drawLine(x + d, y + d, x + d + r * 0.75f, y + d + r * 0.75f, line);
        line.setStrokeWidth(1.6f * k);
        line.setColor(Ui.withAlpha(0xFFFFFFFF, 170));
        rect.set(x - r * 0.62f, y - r * 0.62f, x + r * 0.62f, y + r * 0.62f);
        c.drawArc(rect, 200, 55, false, line);
    }

    private void disc(Canvas c, float x, float y, float r, int color) {
        fill.setColor(color);
        c.drawCircle(x, y, r, fill);
        if (moon) {                                      // a crescent: the sky bites it
            fill.setColor(p.bg);
            c.drawCircle(x + r * 0.45f, y - r * 0.3f, r * 0.85f, fill);
        }
    }

    // ---- the stages' icons (a 24-unit grid, the app's 1.8 stroke) ----

    private void stageCard(Canvas c, int which, float x, float y, float R, float alpha, float st, int body) {
        int a = (int) (255 * clamp(alpha));
        if (a <= 0) return;
        fill.setColor(Ui.withAlpha(p.bg, a));
        c.drawCircle(x, y, R, fill);
        line.setStrokeWidth(1f * k);
        line.setColor(Ui.withAlpha(p.line, a));
        c.drawCircle(x, y, R, line);
        float size = R * 1.34f;
        c.save();
        c.translate(x - size / 2, y - size / 2);
        c.scale(size / 24f, size / 24f);
        int ink = Ui.withAlpha(p.text, a), acc = Ui.withAlpha(body, a);
        line.setStrokeWidth(1.6f);
        switch (which) {
            case 0: iconCity(c, st, ink, acc); break;
            case 1: iconChoose(c, st, ink, acc); break;
            case 2: iconPlaces(c, st, ink, acc); break;
            case 3: iconLight(c, st, ink, acc); break;
            default: iconDays(c, st, ink, acc); break;
        }
        c.restore();
    }

    private void map(Canvas c, int ink) {
        line.setColor(ink);
        path.reset();
        path.moveTo(3, 6.5f);
        path.lineTo(9, 4.5f);
        path.lineTo(15, 6.5f);
        path.lineTo(21, 4.5f);
        path.lineTo(21, 17.5f);
        path.lineTo(15, 19.5f);
        path.lineTo(9, 17.5f);
        path.lineTo(3, 19.5f);
        path.close();
        c.drawPath(path, line);
        c.drawLine(9, 4.5f, 9, 17.5f, line);
        c.drawLine(15, 6.5f, 15, 19.5f, line);
    }

    private void smallPin(Canvas c, int ink) {
        line.setColor(ink);
        path.reset();
        path.moveTo(12, 21);
        path.cubicTo(7, 15.5f, 5.5f, 12.5f, 5.5f, 10);
        path.cubicTo(5.5f, 6.4f, 8.4f, 3.5f, 12, 3.5f);
        path.cubicTo(15.6f, 3.5f, 18.5f, 6.4f, 18.5f, 10);
        path.cubicTo(18.5f, 12.5f, 17, 15.5f, 12, 21);
        path.close();
        c.drawPath(path, line);
        c.drawCircle(12, 10, 2.4f, line);
    }

    private void glass(Canvas c, float x, float y, float r, int ink) {
        line.setColor(ink);
        c.drawCircle(x, y, r, line);
        float d = r * 0.71f;
        c.drawLine(x + d, y + d, x + d + r * 0.8f, y + d + r * 0.8f, line);
    }

    private void calendarFrame(Canvas c, int ink) {
        line.setColor(ink);
        rect.set(3.5f, 5.5f, 20.5f, 20.5f);
        c.drawRoundRect(rect, 2, 2, line);
        c.drawLine(3.5f, 10, 20.5f, 10, line);
        c.drawLine(8, 3.5f, 8, 7, line);
        c.drawLine(16, 3.5f, 16, 7, line);
    }

    /** Finding the city: a folded map, a pin dropping onto it, a ring where it lands. */
    private void iconCity(Canvas c, float st, int ink, int acc) {
        map(c, ink);
        float cycle = 2.2f, u = (st % cycle) / cycle;
        float fall = clamp(u / 0.38f);
        float tipY = -4 + 17 * ease(fall);
        if (fall >= 1) {                                 // landed: a ring spreads and fades
            float ring = clamp((u - 0.38f) / 0.4f);
            line.setColor(Ui.withAlpha(acc, (int) (alpha(acc) * (1 - ring))));
            line.setStrokeWidth(1.2f);
            c.save();
            c.scale(1, 0.45f, 12, 13);
            c.drawCircle(12, 13, 1.5f + 5 * ring, line);
            c.restore();
            line.setStrokeWidth(1.8f);
        }
        pinShape(c, 12, tipY, acc);
    }

    private void pinShape(Canvas c, float x, float tip, int acc) {
        path.reset();
        path.moveTo(x, tip);
        path.cubicTo(x - 3.2f, tip - 3.4f, x - 4.2f, tip - 5.4f, x - 4.2f, tip - 7);
        path.cubicTo(x - 4.2f, tip - 9.4f, x - 2.3f, tip - 11.2f, x, tip - 11.2f);
        path.cubicTo(x + 2.3f, tip - 11.2f, x + 4.2f, tip - 9.4f, x + 4.2f, tip - 7);
        path.cubicTo(x + 4.2f, tip - 5.4f, x + 3.2f, tip - 3.4f, x, tip);
        path.close();
        fill.setColor(acc);
        c.drawPath(path, fill);
        fill.setColor(Ui.withAlpha(p.bg, alpha(acc)));
        c.drawCircle(x, tip - 7, 1.6f, fill);
    }

    /** Claude choosing: a list being written, line by line, and a spark that twinkles. */
    private void iconChoose(Canvas c, float st, int ink, int acc) {
        line.setColor(ink);
        rect.set(3.5f, 4.5f, 16.5f, 21);
        c.drawRoundRect(rect, 2, 2, line);
        float cycle = 3f, u = (st % cycle) / cycle;
        float[] ys = {9, 12.75f, 16.5f};
        float[] lens = {7, 5, 6};
        for (int i = 0; i < 3; i++) {
            float shown = clamp((u - i * 0.22f) / 0.22f);
            if (shown <= 0) continue;
            line.setColor(i == 0 ? acc : ink);
            c.drawLine(6.5f, ys[i], 6.5f + lens[i] * ease(shown), ys[i], line);
        }
        float tw = 0.75f + 0.25f * (float) Math.sin(st * 5);
        spark(c, 19.2f, 5.2f, 3.6f * tw, acc);
        spark(c, 20, 11.5f, 1.8f * (1.75f - tw), acc);
    }

    private void spark(Canvas c, float x, float y, float r, int acc) {
        path.reset();
        path.moveTo(x, y - r);
        path.quadTo(x, y, x + r, y);
        path.quadTo(x, y, x, y + r);
        path.quadTo(x, y, x - r, y);
        path.quadTo(x, y, x, y - r);
        path.close();
        fill.setColor(acc);
        c.drawPath(path, fill);
    }

    /** Finding the places: the map searched by a magnifier; a pin pops up wherever it has passed. */
    private void iconPlaces(Canvas c, float st, int ink, int acc) {
        map(c, Ui.withAlpha(ink, (int) (alpha(ink) * 0.55f)));
        float cycle = 3.6f, u = (st % cycle) / cycle;
        float[][] spots = {{6.5f, 10}, {12, 15}, {17.5f, 9.5f}};
        for (int i = 0; i < spots.length; i++) {
            float pop = clamp((u - (0.12f + i * 0.26f)) / 0.12f);
            if (pop <= 0) continue;
            float r = 1.9f * ease(pop);
            fill.setColor(Ui.withAlpha(p.bg, alpha(acc)));
            c.drawCircle(spots[i][0], spots[i][1], r + 0.9f, fill);
            fill.setColor(acc);
            c.drawCircle(spots[i][0], spots[i][1], r, fill);
        }
        double a = u * Math.PI * 2;
        float gx = (float) (12 - 5.5 * Math.cos(a)), gy = (float) (12 + 3.5 * Math.sin(a * 2));
        fill.setColor(Ui.withAlpha(p.bg, (int) (alpha(ink) * 0.85f)));
        c.drawCircle(gx, gy, 4.2f, fill);
        line.setStrokeWidth(2f);
        glass(c, gx, gy, 4.2f, ink);
        line.setStrokeWidth(1.6f);
    }

    /** Working out the light: the body crossing its arc over a horizon, the hours marked, a line to where you stand. */
    private void iconLight(Canvas c, float st, int ink, int acc) {
        line.setColor(ink);
        c.drawLine(2.5f, 17.5f, 21.5f, 17.5f, line);
        line.setStrokeWidth(1f);
        for (int i = 0; i < 5; i++) c.drawLine(4.5f + i * 3.75f, 17.5f, 4.5f + i * 3.75f, 19.5f, line);
        line.setColor(Ui.withAlpha(acc, (int) (alpha(acc) * 0.6f)));
        line.setPathEffect(new DashPathEffect(new float[]{0.4f, 2f}, 0));
        rect.set(4, 9.5f, 20, 25.5f);
        c.drawArc(rect, 180, 180, false, line);
        line.setPathEffect(null);
        double a = Math.PI * (0.12 + 0.76 * ((st % 4f) / 4f));
        float x = (float) (12 - Math.cos(a) * 8), y = (float) (17.5 - Math.sin(a) * 8);
        line.setColor(acc);
        line.setPathEffect(new DashPathEffect(new float[]{1.4f, 1.2f}, -st * 6));
        c.drawLine(12, 17.5f, x, y, line);
        line.setPathEffect(null);
        line.setStrokeWidth(1.6f);
        if (!moon) {                                     // the rays turn slowly
            line.setStrokeWidth(1.3f);
            for (int i = 0; i < 8; i++) {
                double r = st * 0.8 + i * Math.PI / 4;
                c.drawLine((float) (x + Math.cos(r) * 3.4), (float) (y + Math.sin(r) * 3.4),
                        (float) (x + Math.cos(r) * 4.6), (float) (y + Math.sin(r) * 4.6), line);
            }
            line.setStrokeWidth(1.6f);
        }
        fill.setColor(acc);
        c.drawCircle(x, y, 2.3f, fill);
        if (moon) {
            fill.setColor(Ui.withAlpha(p.bg, alpha(acc)));
            c.drawCircle(x + 1.1f, y - 0.8f, 1.9f, fill);
        }
        fill.setColor(ink);
        c.drawCircle(12, 17.5f, 1.3f, fill);
    }

    /** Sharing out the days: a calendar, its days taken one by one. */
    private void iconDays(Canvas c, float st, int ink, int acc) {
        calendarFrame(c, ink);
        float cycle = 3.4f, u = (st % cycle) / cycle;
        int[] order = {0, 4, 2, 3, 5, 1};
        for (int j = 0; j < 6; j++) {
            int i = order[j];
            float x = 7.5f + (i % 3) * 4.5f, y = 13.5f + (i / 3) * 4f;
            float on = clamp((u - j * 0.12f) / 0.1f);
            fill.setColor(Ui.withAlpha(ink, (int) (alpha(ink) * 0.28f)));
            c.drawCircle(x, y, 0.9f, fill);
            if (on > 0 && j % 2 == 0) {
                float r = 1.7f * ease(on);
                fill.setColor(acc);
                c.drawCircle(x, y, r, fill);
            }
        }
    }

    private static int alpha(int color) { return color >>> 24; }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    private static float ease(float v) { return 1 - (1 - v) * (1 - v) * (1 - v); }

    /** Exponential ease-out: a confident arrival, no bounce. */
    private static float expo(float v) { return v >= 1 ? 1 : 1 - (float) Math.pow(2, -10 * v); }
}
