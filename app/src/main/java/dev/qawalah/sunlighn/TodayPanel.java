package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 5.1.3 (owner, Home on a tablet on its side: half the page empty, "be unbiased and criticise this"): Home with room to
 * spare answers first. Today where the map is: the sun's and the moon's day drawn across the hours, the light named
 * along the horizon, and the times a photographer plans by (sunrise, golden hour, sunset, the moon). A tap opens Now,
 * which reads the same day in full. Shown only where the window has the height for it (a tablet, not a phone on its
 * side), and it takes the height that is left, so the page ends at the screen's foot.
 */
final class TodayPanel extends LinearLayout {
    private final Ui.Palette p;
    private final double lat, lon;
    private final TimeZone tz = TimeZone.getDefault();
    private final long dayStart, now;

    TodayPanel(Context c, Ui.Palette p, Runnable open) {
        super(c);
        this.p = p;
        setOrientation(VERTICAL);
        SharedPreferences prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        String la = prefs.getString("here_lat", prefs.getString("cam_lat", "51.5007"));
        String lo = prefs.getString("here_lat", null) != null ? prefs.getString("here_lon", "0")
                : prefs.getString("cam_lon", "-0.1246");
        lat = parse(la, 51.5007);
        lon = parse(lo, -0.1246);
        boolean mine = prefs.contains("here_lat");
        now = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        dayStart = cal.getTimeInMillis();

        // the head: what this is, and where it leads
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(VERTICAL);
        words.addView(Ui.text(c, "Today", 20, 700, p.text));
        words.addView(Ui.text(c, mine ? "Where you were last on Now" : "For the place on your map", 13, 400, p.muted));
        head.addView(words, new LayoutParams(0, -2, 1f));
        TextView go = Ui.text(c, "Open Now ›", 15, 600, p.accent);
        go.setPadding(Ui.dp(c, 12), Ui.dp(c, 12), 0, Ui.dp(c, 12));
        head.addView(go);
        addView(head, new LayoutParams(-1, -2));

        // the times
        LinearLayout cells = new LinearLayout(c);
        long rise = Astro.bodyPasses(false, lat, lon, -0.83, false, dayStart);
        long golden = Astro.bodyPasses(false, lat, lon, 6, true, dayStart);
        long set = Astro.bodyPasses(false, lat, lon, -0.83, true, dayStart);
        boolean moonUp = Astro.moon(now, lat, lon)[1] > -0.5;
        long moonEvent = Astro.bodyPasses(true, lat, lon, -0.5, moonUp, now);
        cells.addView(cell(c, "Sunrise", today(rise), false), cellLp(c, false));
        cells.addView(cell(c, "Golden hour", today(golden), false), cellLp(c, true));
        cells.addView(cell(c, "Sunset", today(set), false), cellLp(c, true));
        String lit = Math.round(Astro.moonLit(now) * 100) + "% lit";
        boolean later = moonEvent > 0 && Fmt.midnight(moonEvent, tz) != Fmt.midnight(now, tz);
        String moonWhen = later ? " · " + Fmt.dayShort(c, moonEvent, tz).toLowerCase(java.util.Locale.ROOT) : "";
        cells.addView(cell(c, (moonUp ? "Moonset" : "Moonrise") + moonWhen,
                moonEvent <= 0 ? "None" : Fmt.time(c, moonEvent, tz), true), cellLp(c, true));
        cells.addView(cell(c, "Moon", lit, true), cellLp(c, true));
        // 5.1.5: the answer first, in words: what comes next in the light, and when
        TextView answer = Ui.text(c, answer(c, rise, golden, set), 22, 600, p.text);
        LayoutParams anl = new LayoutParams(-1, -2);
        anl.topMargin = Ui.dp(c, 12);
        addView(answer, anl);
        LayoutParams cl = new LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(c, 16);
        addView(cells, cl);

        // the day, drawn: a picture under the answer, never the page's largest thing
        Arc arc = new Arc(c);
        LayoutParams al = new LayoutParams(-1, -2);
        al.topMargin = Ui.dp(c, 16);
        addView(arc, al);

        setClickable(true);
        setOnClickListener(v -> open.run());
        setContentDescription("Today: " + answer.getText() + ". Sunrise " + today(rise) + ", golden hour " + today(golden) + ", sunset "
                + today(set) + ". Opens Now");
    }

    /** What comes next in the light today, said as an answer ("Golden hour from 2:53 PM · in 1 h"). */
    private String answer(Context c, long rise, long golden, long set) {
        if (rise > 0 && now < rise && sameDay(rise)) return "Sunrise at " + Fmt.time(c, rise, tz) + " · " + Fmt.until(rise, now);
        if (golden > 0 && now < golden && sameDay(golden))
            return "Golden hour from " + Fmt.time(c, golden, tz) + " · " + Fmt.until(golden, now);
        if (set > 0 && now < set && sameDay(set)) return "Golden hour now · sunset " + Fmt.until(set, now);
        long next = Astro.bodyPasses(false, lat, lon, -0.83, false, now);
        if (next <= 0) return "No sunrise or sunset here today";
        String day = Fmt.dayShort(c, next, tz);
        return "Sunrise " + ("Tomorrow".equals(day) ? "tomorrow" : day) + " at " + Fmt.time(c, next, tz);
    }

    private boolean sameDay(long t) {
        return Fmt.midnight(t, tz) == Fmt.midnight(now, tz);
    }

    private String today(long t) {
        if (t <= 0 || Fmt.midnight(t, tz) != Fmt.midnight(now, tz)) return "None";
        return Fmt.time(getContext(), t, tz);
    }

    private View cell(Context c, String label, String value, boolean moon) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(VERTICAL);
        TextView l = Ui.text(c, label, 13, 500, moon ? p.violet : p.muted);
        l.setSingleLine(true);
        v.addView(l);
        TextView t = Ui.figures(c, Ui.text(c, value, 20, 600, p.text), 500);
        t.setSingleLine(true);
        v.addView(t);
        return v;
    }

    private LayoutParams cellLp(Context c, boolean gap) {
        LayoutParams l = new LayoutParams(0, -2, 1f);
        if (gap) l.setMarginStart(Ui.dp(c, 12));
        return l;
    }

    private static double parse(String s, double d) {
        try {
            return Double.parseDouble(s);
        } catch (RuntimeException e) {
            return d;
        }
    }

    /** The day across the hours: the sun's height and the moon's, the horizon, the light's bands, now. */
    private final class Arc extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
                label = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final double[] sunAlt = new double[145], moonAlt = new double[145];
        private double top = 30;
        private static final float MAX_RATIO = 0.8f;

        Arc(Context c) {
            super(c);
            for (int i = 0; i <= 144; i++) {
                long t = dayStart + i * 600_000L;
                sunAlt[i] = Astro.sun(t, lat, lon)[1];
                moonAlt[i] = Astro.moon(t, lat, lon)[1];
                top = Math.max(top, Math.max(sunAlt[i], moonAlt[i]) + 6);
            }
            label.setTextSize(Ui.dp(c, 12));
            label.setColor(p.muted);
            setMinimumHeight(Ui.dp(c, 120));
        }

        @Override protected void onMeasure(int ws, int hs) {
            // 5.1.5: a picture, not a poster: a third of its width, 140 to 260 dp
            int w = MeasureSpec.getSize(ws);
            int h = Math.max(Ui.dp(getContext(), 140), Math.min(Ui.dp(getContext(), 260), Math.round(w * 0.32f)));
            setMeasuredDimension(w, h);
        }

        private float y(double alt, float h0, float h1) {
            double lo = -18;
            return (float) (h1 - (alt - lo) / (top - lo) * (h1 - h0));
        }

        @Override protected void onDraw(Canvas cv) {
            Context c = getContext();
            float w = getWidth(), h = getHeight();
            // the drawing takes its room, up to as tall as MAX_RATIO of its width, set in the middle of it
            float drawH = Math.min(h, w * MAX_RATIO);
            float gap = (h - drawH) / 2;
            float y0 = gap + Ui.dp(c, 16), y1 = gap + drawH - Ui.dp(c, 18);
            float hz = y(0, y0, y1);
            // the light along the horizon: golden hour from 6° down to 4° below, blue hour under it
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(Ui.withAlpha(p.amber, 34));
            cv.drawRect(0, y(6, y0, y1), w, y(-4, y0, y1), fill);
            fill.setColor(Ui.withAlpha(0xFF3B5BA8, 26));
            cv.drawRect(0, y(-4, y0, y1), w, y(-6, y0, y1), fill);
            // under the horizon, the night
            fill.setColor(Ui.withAlpha(p.text, 14));
            cv.drawRect(0, hz, w, y1, fill);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
            line.setColor(p.text);
            line.setPathEffect(null);
            cv.drawLine(0, hz, w, hz, line);
            // the hours
            label.setTextAlign(Paint.Align.CENTER);
            for (int hr = 3; hr < 24; hr += 3) {
                float x = w * hr / 24f;
                line.setColor(Ui.withAlpha(p.text, 40));
                cv.drawLine(x, y1, x, y1 + Ui.dp(c, 4), line);
                if (hr % 6 == 0) cv.drawText(Fmt.time(c, dayStart + hr * 3_600_000L, tz), x, y1 + Ui.dp(c, 16), label);
            }
            // the moon, dashed, then the sun over it
            curve(cv, moonAlt, p.violet, true, w, y0, y1);
            curve(cv, sunAlt, p.amber, false, w, y0, y1);
            // now
            float frac = (now - dayStart) / 86_400_000f;
            if (frac >= 0 && frac <= 1) {
                float x = w * frac;
                line.setColor(Ui.withAlpha(p.text, 90));
                line.setPathEffect(null);
                cv.drawLine(x, y0, x, y1, line);
                double s = Astro.sun(now, lat, lon)[1], m = Astro.moon(now, lat, lon)[1];
                fill.setColor(p.violet);
                cv.drawCircle(x, y(m, y0, y1), Ui.dp(c, 5), fill);
                fill.setColor(p.amber);
                cv.drawCircle(x, y(s, y0, y1), Ui.dp(c, 7), fill);
                label.setColor(p.text);
                label.setTextAlign(frac > 0.85f ? Paint.Align.RIGHT : Paint.Align.LEFT);
                cv.drawText("Now", x + (frac > 0.85f ? -Ui.dp(c, 6) : Ui.dp(c, 6)), y0 - Ui.dp(c, 4), label);
                label.setColor(p.muted);
            }
        }

        private void curve(Canvas cv, double[] alt, int color, boolean dashed, float w, float y0, float y1) {
            Context c = getContext();
            Path path = new Path();
            for (int i = 0; i < alt.length; i++) {
                float x = w * i / 144f, yy = y(alt[i], y0, y1);
                if (i == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
            }
            line.setColor(color);
            line.setStrokeWidth(Ui.dp(c, dashed ? 2 : 3));
            line.setPathEffect(dashed ? new DashPathEffect(new float[]{Ui.dp(c, 6), Ui.dp(c, 5)}, 0) : null);
            float hz = y(0, y0, y1);
            cv.save();
            cv.clipRect(0, 0, w, hz);
            cv.drawPath(path, line);
            cv.restore();
            cv.save();                               // below the horizon: the same path, faint
            cv.clipRect(0, hz, w, y1);
            line.setColor(Ui.withAlpha(color, 70));
            cv.drawPath(path, line);
            cv.restore();
            line.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
            line.setPathEffect(null);
        }
    }
}
