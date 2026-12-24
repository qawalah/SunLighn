package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

/**
 * A ruler of time. The chosen moment stays under the mark in the middle and the ruler slides beneath it: drag or
 * fling. A strip shows the light (night, twilight, blue hour, golden hour, day) and small marks show the moments
 * worth stopping at (the sun or moon on your line, sunrise, sunset); the phone buzzes as the time passes one (6.32: no
 * snapping).
 */
final class TimeRuler extends View {
    interface Listener { void onTime(long ms); }

    /** A moment the ruler stops at. */
    static final class Mark {
        final long timeMs;
        final String label;
        final int color;
        /** Where its name is drawn, for a tap on it (6.45); empty when it is not. */
        final android.graphics.RectF hit = new android.graphics.RectF();
        Mark(long timeMs, String label, int color) {
            this.timeMs = timeMs;
            this.label = label;
            this.color = color;
        }
    }

    /**
     * 3.16: the viewfinder's two layouts draw time their own way. TUNING (Answer band): a radio's tuning scale, the
     * light's stretches are its bands, the moments are stations, a yellow needle is the time on screen. SLIM (Camera): a
     * slider over the land, the light along its track and a yellow thumb. CLASSIC is the 3.13 ruler. MINI (6.45): one line
     * for the walking panel, the light, the hours and the lined-up moment; the band over the picture says the time.
     */
    static final int CLASSIC = 0, TUNING = 1, SLIM = 2, MINI = 3;
    static final int NEEDLE = 0xFFF2C230;
    private int style = CLASSIC;

    private final Ui.Palette p;
    private final float k, sp;
    /** 6.28 (audit P3-1): {@code v} sp in px by the system\'s curve. */
    private float sp(float v) { return Ui.spPx(getContext(), v); }
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final OverScroller scroller;
    private VelocityTracker velocity;
    private final float pxPerMs;
    private Listener listener;

    private long timeMs;
    private double lat, lon;
    private TimeZone tz = TimeZone.getDefault();
    private SimpleDateFormat hourFormat, dayFormat;
    private java.util.List<Mark> marks = new java.util.ArrayList<>();
    private float lastX;
    private boolean dragging;
    private final int slop;
    private float downX;
    private long downTime, goal = -1;            // 6.45: where a tap sent the scale, reached to the millisecond
    private boolean tap;
    private long flingBase;
    private Mark under;

    TimeRuler(Context c, Ui.Palette p) {
        super(c);
        this.p = p;
        k = Ui.dp(c, 1);
        sp = c.getResources().getDisplayMetrics().scaledDensity;
        pxPerMs = 64 * k / 3600000f;                // an hour is 64 dp
        scroller = new OverScroller(c);
        text.setTypeface(Ui.font(c, 600));
        setContentDescription("Time scale. Tap a time to go to it, or drag the scale under the needle.");
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    void setListener(Listener l) { listener = l; }

    // ---- 6.27 (audit): TalkBack moves the time ten minutes a swipe and says it ----
    @Override public CharSequence getAccessibilityClassName() { return android.widget.SeekBar.class.getName(); }

    @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        String now = spokenTime();
        if (now != null) {
            if (android.os.Build.VERSION.SDK_INT >= 30) info.setStateDescription(now);
            else info.setText(now);
        }
    }

    @Override public boolean performAccessibilityAction(int action, android.os.Bundle args) {
        int dir = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1
                : action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD ? -1 : 0;
        if (dir == 0) return super.performAccessibilityAction(action, args);
        stepBy(dir * 10 * 60_000L);
        String now = spokenTime();
        if (now != null) {
            if (android.os.Build.VERSION.SDK_INT >= 30) setStateDescription(now);
            else announceForAccessibility(now);
        }
        return true;
    }

    private void stepBy(long ms) {
        scroller.forceFinished(true);
        goal = -1;
        move(timeMs + ms);
    }

    private String spokenTime() {
        if (tz == null) return null;
        java.text.DateFormat f = android.text.format.DateFormat.getTimeFormat(getContext());
        f.setTimeZone(tz);
        return f.format(new java.util.Date(timeMs));
    }

    /**
     * 6.46 (blind runs: nobody tried a tap, both dragged, one the wrong way first): the big scale says it under its hours until
     * a tap has been used, or it has been seen a few times.
     */
    static final String TAPPED = "scale_tapped", SEEN = "scale_seen";
    private boolean hint;

    private android.content.SharedPreferences prefs() {
        return getContext().getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    void setHint() {
        android.content.SharedPreferences s = prefs();
        int seen = s.getInt(SEEN, 0);
        hint = !s.getBoolean(TAPPED, false) && seen < 6;
        if (hint) s.edit().putInt(SEEN, seen + 1).apply();
        requestLayout();
    }

    void setStyle(int style) {
        this.style = style;
        requestLayout();
        invalidate();
    }

    void setPlace(double lat, double lon, TimeZone tz) {
        this.lat = lat;
        this.lon = lon;
        this.tz = tz;
        hourFormat = Fmt.format(getContext(), android.text.format.DateFormat.is24HourFormat(getContext()) ? "H" : "j", tz);
        dayFormat = Fmt.format(getContext(), "MMMd", tz);   // never "Sun" for Sunday (3.3)
        invalidate();
    }

    void setMarks(java.util.List<Mark> marks) {
        this.marks = marks;
        invalidate();
    }

    void setTime(long ms) {
        timeMs = ms;
        invalidate();
    }

    float pxPerMs() { return pxPerMs; }

    /** Moves the time as if the ruler had been dragged dx pixels (the viewfinder's sideways drag). */
    void dragBy(float dx) {
        scroller.forceFinished(true);
        goal = -1;
        move(timeMs - (long) (dx / pxPerMs));
    }

    /**
     * Lets go after a drag. 6.32 (owner: "the seek bar snaps to sunset sometimes, making it difficult to adjust near
     * the snapping point: remove snapping to events, let it vibrate only"): the time stays where the finger left it.
     */
    void settle() { }

    private void move(long ms) {
        long was = timeMs;
        timeMs = ms;
        Mark m = near(3 * k);
        // a buzz when the time crosses a mark (or lands on one), however fast the drag
        boolean crossed = false;
        for (Mark x : marks) {
            if ((x.timeMs > Math.min(was, ms) && x.timeMs <= Math.max(was, ms)) && x != under) { crossed = true; break; }
        }
        if ((crossed || (m != null && m != under)) && was != ms)
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        under = m;
        invalidate();
        if (listener != null) listener.onTime(timeMs);
    }

    private Mark near(float px) {
        Mark best = null;
        long reach = (long) (px / pxPerMs), bestD = Long.MAX_VALUE;
        for (Mark m : marks) {
            long d = Math.abs(m.timeMs - timeMs);
            if (d <= reach && d < bestD) { best = m; bestD = d; }
        }
        return best;
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(((style == TUNING ? 92 : style == SLIM ? 64 : style == MINI ? 40 : 104) + (hint ? 16 : 0)) * k));
    }

    private float x(long t) { return getWidth() / 2f + (t - timeMs) * pxPerMs; }

    /** The light's short names for the strip (3.13.1: the colours were not named). */
    private static String shortName(Light.Kind kind) {
        switch (kind) {
            case DAY: return "Day";
            case GOLDEN: return "Golden";
            case BLUE: return "Blue";
            case TWILIGHT: return "Twilight";
            default: return "Night";
        }
    }

    /**
     * 3.13.1 (owner: "this is confusing"): every moment worth stopping at is a pin with its name and time on one of two
     * lanes, so none hides another; the strip names its lights; the time shown is a white playhead, not the colour of
     * any mark.
     */
    @Override protected void onDraw(Canvas c) {
        if (hourFormat == null) return;
        if (style == TUNING) { drawTuning(c); return; }
        if (style == SLIM) { drawSlim(c); return; }
        if (style == MINI) { drawMini(c); return; }
        int w = getWidth();
        float lane1 = 30 * k, lane2 = 14 * k, stripTop = 42 * k, stripBottom = 60 * k, mid = w / 2f;
        long from = timeMs - (long) (mid / pxPerMs), to = timeMs + (long) (mid / pxPerMs);

        // The light, in columns narrow enough to look continuous, and each stretch named where it has room.
        paint.setStyle(Paint.Style.FILL);
        float col = 4 * k;
        Light.Kind runKind = null;
        float runStart = 0;
        text.setTextSize(sp(10.5f));
        text.setTextAlign(Paint.Align.CENTER);
        for (float px = 0; px <= w; px += col) {
            Light.Kind kind = px >= w ? null : Light.of(Astro.sun(timeMs + (long) ((px + col / 2 - mid) / pxPerMs), lat, lon)[1]);
            if (kind != null) {
                paint.setColor(Light.color(kind));
                c.drawRect(px, stripTop, Math.min(w, px + col), stripBottom, paint);
            }
            if (kind != runKind) {
                if (runKind != null) nameRun(c, runKind, runStart, Math.min(w, px), stripTop, stripBottom);
                runKind = kind;
                runStart = px;
            }
        }

        // Hours, and the day where it changes.
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(from);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        text.setTextSize(sp(11.5f));
        text.setTextAlign(Paint.Align.CENTER);
        paint.setStrokeWidth(Math.max(1, k));
        for (long t = cal.getTimeInMillis(); t <= to + 1800000L; t += 1800000L) {
            float px = x(t);
            cal.setTimeInMillis(t);
            boolean hour = cal.get(Calendar.MINUTE) == 0;
            boolean midnight = hour && cal.get(Calendar.HOUR_OF_DAY) == 0;
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(midnight ? p.text : hour ? p.muted : p.line);
            c.drawLine(px, stripBottom + 3 * k, px, stripBottom + (midnight ? 14 : hour ? 9 : 5) * k, paint);
            if (hour) {
                text.setColor(midnight ? p.text : p.muted);
                c.drawText(midnight ? dayFormat.format(new Date(t)) : hourFormat.format(new Date(t)),
                        px, stripBottom + 28 * k, text);
            }
        }

        // The moments worth stopping at: a pin down to the strip, its name and time on a free lane.
        text.setTextSize(sp(11.5f));
        float end1 = -1e9f, end2 = -1e9f;
        java.util.List<Mark> sorted = new java.util.ArrayList<>(marks);
        java.util.Collections.sort(sorted, (a, b) -> Long.compare(a.timeMs, b.timeMs));
        for (Mark m : sorted) {
            if (m.timeMs < from || m.timeMs > to) continue;
            float px = x(m.timeMs);
            String label = m.label + " " + Fmt.time(getContext(), m.timeMs, tz);
            float half = text.measureText(label) / 2;
            float lx = Math.max(half + 2 * k, Math.min(w - half - 2 * k, px));
            float lane;
            if (lx - half > end1 + 8 * k) { lane = lane1; end1 = lx + half; }
            else if (lx - half > end2 + 8 * k) { lane = lane2; end2 = lx + half; }
            else lane = Float.NaN;                                // a third at the same place: the pin alone
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * k);
            paint.setColor(m.color);
            c.drawLine(px, Float.isNaN(lane) ? stripTop - 8 * k : lane + 4 * k, px, stripTop, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(px, stripTop, 3 * k, paint);
            if (!Float.isNaN(lane)) {
                text.setColor(m.color);
                c.drawText(label, lx, lane, text);
            }
        }

        // The time shown: a white playhead across the strip, a small handle under it.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        c.drawRect(mid - 1.5f * k, stripTop - 4 * k, mid + 1.5f * k, stripBottom + 4 * k, paint);
        path.reset();
        path.moveTo(mid, stripBottom + 2 * k);
        path.lineTo(mid - 6 * k, stripBottom + 10 * k);
        path.lineTo(mid + 6 * k, stripBottom + 10 * k);
        path.close();
        c.drawPath(path, paint);
    }

    /** The light's colour on the tuning scale and the slider, and its name's colour beside it. */
    private static int tune(Light.Kind kind) {
        switch (kind) {
            case DAY: return 0xFFD8CFB8;
            case GOLDEN: return 0xFFE89545;
            case BLUE: return 0xFF5577B0;
            case TWILIGHT: return 0xFF34446A;
            default: return 0xFF20263A;
        }
    }

    private static int tuneText(Light.Kind kind) {
        return kind == Light.Kind.TWILIGHT || kind == Light.Kind.NIGHT ? 0xFF8B97B5 : tune(kind);
    }

    /** The time's span on screen, each column of the light, and a run of one light named once (tuning scale). */
    private void lightRuns(Canvas c, float top, float height, float nameY, boolean names, int alpha) {
        int w = getWidth();
        float mid = w / 2f, col = 4 * k;
        Light.Kind run = null;
        float runStart = 0;
        text.setTextSize(sp(10f));
        text.setTextAlign(Paint.Align.LEFT);
        paint.setStyle(Paint.Style.FILL);
        for (float px = 0; px <= w; px += col) {
            Light.Kind kind = px >= w ? null : Light.of(Astro.sun(timeMs + (long) ((px + col / 2 - mid) / pxPerMs), lat, lon)[1]);
            if (kind != null) {
                paint.setColor(Ui.withAlpha(tune(kind), alpha));
                c.drawRect(px, top, Math.min(w, px + col), top + height, paint);
            }
            if (kind != run) {
                if (run == Light.Kind.GOLDEN && names) {     // 6.44: the one people look for; the time's own light is in the band
                    String n = shortName(run);
                    float end = Math.min(w, px);
                    if (end - runStart > text.measureText(n) + 8 * k) {
                        text.setColor(tuneText(run));
                        float nx = runStart + 2 * k, nw = text.measureText(n);
                        if (nx < mid + 4 * k && nx + nw > mid - 4 * k) nx = end - mid > nw + 12 * k ? mid + 6 * k : mid - 6 * k - nw;   // off the needle
                        c.drawText(n, nx, nameY, text);
                    }
                }
                run = kind;
                runStart = px;
            }
        }
    }

    /** Tuning scale (Answer band): bands, five-minute ticks, hours, the stations, the yellow needle. */
    private void drawTuning(Canvas c) {
        int w = getWidth();
        float mid = w / 2f, base = 66 * k;
        long from = timeMs - (long) (mid / pxPerMs), to = timeMs + (long) (mid / pxPerMs);
        lightRuns(c, 6 * k, 3 * k, 21 * k, true, 255);

        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(from);
        cal.set(Calendar.MINUTE, cal.get(Calendar.MINUTE) / 5 * 5);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        text.setTextSize(sp(10.5f));
        text.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.STROKE);
        for (long t = cal.getTimeInMillis(); t <= to + 300000L; t += 300000L) {
            float px = x(t);
            cal.setTimeInMillis(t);
            int minute = cal.get(Calendar.MINUTE);
            boolean hour = minute == 0, half = minute == 30, midnight = hour && cal.get(Calendar.HOUR_OF_DAY) == 0;
            paint.setStrokeWidth(hour ? 1.2f * k : 0.8f * k);
            paint.setColor(hour ? 0xFFC9C5BC : 0x99C9C5BC);
            c.drawLine(px, base - (hour ? 12 : half ? 8 : 4) * k, px, base, paint);
            if (hour) {
                String h = midnight ? dayFormat.format(new Date(t)) : hourFormat.format(new Date(t));
                float hw = text.measureText(h) / 2;
                if (px - hw < 2 * k || px + hw > w - 2 * k) continue;      // never cut at the edge
                text.setColor(midnight ? 0xFFEDEAE3 : 0xFFC9C5BC);
                c.drawText(h, px, base + 16 * k, text);
            }
        }

        // The stations: a bar down to the scale, the name and time on a free lane.
        text.setTextSize(sp(10.5f));
        text.setTypeface(Ui.font(getContext(), 600));
        float end1 = -1e9f, end2 = -1e9f, bar1 = -1e9f, lane1 = 34 * k, lane2 = 47 * k;
        java.util.List<Mark> sorted = new java.util.ArrayList<>(marks);
        java.util.Collections.sort(sorted, (a, b) -> Long.compare(a.timeMs, b.timeMs));
        for (Mark m : sorted) {
            if (m.timeMs < from || m.timeMs > to) continue;
            float px = x(m.timeMs);
            m.hit.setEmpty();
            String label = m.label + " " + Fmt.time(getContext(), m.timeMs, tz);
            float half = text.measureText(label) / 2;
            float lx = Math.max(half + 2 * k, Math.min(w - half - 2 * k, px));
            if (Math.abs(lx - mid) < half + 6 * k) {          // the needle never runs through a name: beside it
                lx = mid - half - 8 * k >= half + 2 * k ? mid - half - 8 * k : mid + half + 8 * k;
            }
            float lane;
            if (lx - half > end1 + 8 * k) { lane = lane1; end1 = lx + half; bar1 = px; }
            else {
                // 6.40 (three blind runs: "Sun rises 8:43 AM" and "Lined up 8:59 AM" on top of each other): the bar of the
                // name above never runs through this one: it goes to the needle's other side
                float right = mid + half + 8 * k;
                if (bar1 > lx - half - 3 * k && bar1 < lx + half + 3 * k && right <= w - half - 2 * k && px >= mid - 2 * k) lx = right;
                if (lx - half > end2 + 8 * k) { lane = lane2; end2 = lx + half; }
                else lane = Float.NaN;
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(m.color);
            c.drawRect(px - k, Float.isNaN(lane) ? base - 18 * k : lane + 3 * k, px + k, base, paint);
            if (!Float.isNaN(lane) && Math.abs(lx - px) > half) {    // moved aside: a short lead to its bar
                c.drawRect(Math.min(lx + half, px), lane + 3 * k, Math.max(lx - half, px), lane + 3 * k + Math.max(1, k), paint);
            }
            if (!Float.isNaN(lane)) {
                text.setColor(m.color);
                c.drawText(label, lx, lane, text);
                m.hit.set(lx - half, lane - 11 * k, lx + half, lane + 3 * k);
            }
        }

        drawHint(c, base + 32 * k);

        // The needle: the time on screen, with its knob on the bands.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(NEEDLE);
        c.drawRect(mid - k, 4 * k, mid + k, base + 5 * k, paint);
        c.drawCircle(mid, 7.5f * k, 5.5f * k, paint);
    }

    private void drawHint(Canvas c, float y) {
        if (!hint) return;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(sp(12f));
        text.setTypeface(Ui.font(getContext(), 500));
        text.setColor(0xFFEDEAE3);
        c.drawText("Tap a time to go to it, or drag", getWidth() / 2f, y, text);
        text.setTypeface(Ui.font(getContext(), 600));
    }

    /** Slider (Camera): the light along a thin track, the moments as ticks, hours under it, a yellow thumb. */
    private void drawSlim(Canvas c) {
        int w = getWidth();
        float mid = w / 2f, track = 30 * k;
        long from = timeMs - (long) (mid / pxPerMs), to = timeMs + (long) (mid / pxPerMs);
        lightRuns(c, track - k, 2 * k, 0, false, 200);

        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(from);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        text.setTextSize(sp(10.5f));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.font(getContext(), 500));
        for (long t = cal.getTimeInMillis(); t <= to + 3600000L; t += 3600000L) {
            cal.setTimeInMillis(t);
            boolean midnight = cal.get(Calendar.HOUR_OF_DAY) == 0;
            String h = midnight ? dayFormat.format(new Date(t)) : hourFormat.format(new Date(t));
            float hw = text.measureText(h) / 2;
            if (x(t) - hw < 2 * k || x(t) + hw > w - 2 * k) continue;      // never cut at the edge
            text.setColor(midnight ? 0xFFF3EFE4 : 0xFF9DA2AA);
            c.drawText(h, x(t), 54 * k, text);
        }

        text.setTypeface(Ui.font(getContext(), 600));
        float end = -1e9f;
        java.util.List<Mark> sorted = new java.util.ArrayList<>(marks);
        java.util.Collections.sort(sorted, (a, b) -> Long.compare(a.timeMs, b.timeMs));
        for (Mark m : sorted) {
            if (m.timeMs < from || m.timeMs > to) continue;
            float px = x(m.timeMs);
            paint.setStyle(Paint.Style.FILL);
            m.hit.setEmpty();
            paint.setColor(m.color);
            c.drawRect(px - k, track - 7 * k, px + k, track + 7 * k, paint);
            String label = m.label + " " + Fmt.time(getContext(), m.timeMs, tz);
            float half = text.measureText(label) / 2;
            float lx = Math.max(half + 2 * k, Math.min(w - half - 2 * k, px));
            if (lx - half > end + 8 * k && Math.abs(px - mid) > 12 * k) {
                text.setColor(m.color);
                c.drawText(label, lx, track - 12 * k, text);
                m.hit.set(lx - half, track - 24 * k, lx + half, track - 8 * k);
                end = lx + half;
            }
        }

        drawHint(c, 71 * k);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF1A1208);
        c.drawCircle(mid, track, 9.5f * k, paint);
        paint.setColor(NEEDLE);
        c.drawCircle(mid, track, 8 * k, paint);
    }

    /**
     * 6.45 (owner: "make scrolling through time possible during moving through the map, minimal scrolling bar"): one line, the
     * light, the hours under it and a tick where it lines up.
     */
    private void drawMini(Canvas c) {
        int w = getWidth();
        float mid = w / 2f, track = 12 * k;
        long from = timeMs - (long) (mid / pxPerMs), to = timeMs + (long) (mid / pxPerMs);
        lightRuns(c, track - 1.5f * k, 3 * k, 0, false, 255);
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(from);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        text.setTextSize(sp(10.5f));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.font(getContext(), 500));
        paint.setStyle(Paint.Style.FILL);
        for (long t = cal.getTimeInMillis(); t <= to + 3600000L; t += 3600000L) {
            cal.setTimeInMillis(t);
            boolean midnight = cal.get(Calendar.HOUR_OF_DAY) == 0;
            String h = midnight ? dayFormat.format(new Date(t)) : hourFormat.format(new Date(t));
            float hw = text.measureText(h) / 2, px = x(t);
            if (px - hw < 2 * k || px + hw > w - 2 * k) continue;      // never cut at the edge
            paint.setColor(0x99C9C5BC);
            c.drawRect(px - 0.5f * k, track + 4 * k, px + 0.5f * k, track + 8 * k, paint);
            text.setColor(midnight ? 0xFFEDEAE3 : 0xFFC9C5BC);
            c.drawText(h, px, 33 * k, text);
        }
        for (Mark m : marks) {
            m.hit.setEmpty();
            if (m.timeMs < from || m.timeMs > to) continue;
            paint.setColor(m.color);
            c.drawRect(x(m.timeMs) - k, track - 7 * k, x(m.timeMs) + k, track + 7 * k, paint);
        }
        paint.setColor(0xFF1C1C1A);
        c.drawCircle(mid, track, 8 * k, paint);
        paint.setColor(NEEDLE);
        c.drawCircle(mid, track, 6.5f * k, paint);
    }

    /**
     * 6.45 (nearly every blind tester dragged the scale the other way first): a tap goes to the time under the finger, or to
     * the moment whose name or tick is there, so no one has to guess which way it runs.
     */
    private void goTo(float px, float py) {
        if (hint) { hint = false; requestLayout(); }
        prefs().edit().putBoolean(TAPPED, true).apply();
        long t = downTime + (long) ((px - getWidth() / 2f) / pxPerMs);
        Mark on = null;
        float best = 14 * k;
        for (Mark m : marks) {
            if (!m.hit.isEmpty() && m.hit.contains(px, py)) { on = m; break; }
            float d = Math.abs(getWidth() / 2f + (m.timeMs - downTime) * pxPerMs - px);
            if (d < best) { best = d; on = m; }
        }
        if (on != null) t = on.timeMs;
        else t = Math.round(t / 60000.0) * 60000L;
        if (Math.abs(t - timeMs) < 1000) { move(t); return; }
        if (!Reveal.motion(getContext())) { move(t); return; }
        goal = t;
        flingBase = timeMs;
        scroller.startScroll(0, 0, Math.round((t - timeMs) * pxPerMs), 0, 260);
        postInvalidateOnAnimation();
    }

    private void nameRun(Canvas c, Light.Kind kind, float a, float b, float top, float bottom) {
        String name = shortName(kind);
        if (b - a < text.measureText(name) + 10 * k) return;
        boolean lightGround = kind == Light.Kind.DAY || kind == Light.Kind.GOLDEN;
        text.setColor(lightGround ? 0xFF1B1A18 : 0xFFF2F0EA);
        float cx = Math.max(a + text.measureText(name) / 2 + 4 * k, Math.min(b - text.measureText(name) / 2 - 4 * k, (a + b) / 2));
        c.drawText(name, cx, (top + bottom) / 2 + text.getTextSize() * 0.36f, text);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                tap = scroller.isFinished();              // a finger that stops a fling only stops it
                scroller.forceFinished(true);
                goal = -1;
                lastX = downX = e.getX();
                downTime = timeMs;
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (tap && Math.abs(e.getX() - downX) < slop) return true;
                if (tap) { tap = false; lastX = e.getX(); return true; }      // from here the scale follows the finger
                move(timeMs - (long) ((e.getX() - lastX) / pxPerMs));
                lastX = e.getX();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                dragging = false;
                velocity.computeCurrentVelocity(1000);
                float v = velocity.getXVelocity();
                velocity.recycle();
                velocity = null;
                getParent().requestDisallowInterceptTouchEvent(false);
                if (tap) {
                    if (e.getActionMasked() == MotionEvent.ACTION_UP) goTo(e.getX(), e.getY());
                    return true;
                }
                if (Math.abs(v) > ViewConfiguration.get(getContext()).getScaledMinimumFlingVelocity() * 4) {
                    flingBase = timeMs;
                    scroller.fling(0, 0, (int) -v, 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 0, 0);
                    postInvalidateOnAnimation();
                } else {
                    settle();
                }
                return true;
            }
        }
        return true;
    }

    @Override public void computeScroll() {
        if (dragging || scroller.isFinished()) return;
        if (scroller.computeScrollOffset()) {
            boolean there = scroller.isFinished() || scroller.getCurrX() == scroller.getFinalX();
            if (there && goal > 0) {
                long g = goal;
                goal = -1;
                scroller.forceFinished(true);
                move(g);
                return;
            }
            move(flingBase + (long) (scroller.getCurrX() / pxPerMs));
            if (scroller.isFinished()) settle();
            else postInvalidateOnAnimation();
        }
    }
}
