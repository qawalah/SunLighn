package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

import java.util.ArrayList;
import java.util.List;

/**
 * The trip on a map (4.3, owner 2026-11-28: "in the trip view show a map showing all locations and numbering them in
 * sequence"). Every place you stand for the trip's moments, numbered in the order the list below visits them (the
 * moment rows carry the same number), joined in that order by a dashed line; each place's subject an ink dot with
 * the shot's line to it. A place is drawn in the body's colour (sun amber, moon violet; both: the accent). Two fingers
 * or a drag move the map (the page does not scroll while a finger is on it); a tap on a number opens that place's
 * first moment.
 */
final class TripMap extends FrameLayout {
    /** One place to stand, in the trip's order. */
    static final class Stop {
        final int number;
        final double lat, lon, subLat, subLon;
        boolean sun, moon;
        Runnable open;
        Stop(int number, double lat, double lon, double subLat, double subLon) {
            this.number = number;
            this.lat = lat;
            this.lon = lon;
            this.subLat = subLat;
            this.subLon = subLon;
        }
    }

    /** Places closer than this are one stop (two shots of one line, or a line seen twice). */
    static final double SAME_PLACE_M = 25;

    private final Ui.Palette p;
    private final MapView map;
    private final List<Stop> stops;

    interface Styler { void styleMap(MapView m); }

    TripMap(Context c, Ui.Palette p, List<Stop> stops, Styler styler) {
        super(c);
        this.p = p;
        this.stops = new ArrayList<>(stops);
        map = new MapView(c);
        map.setTilesScaledToDpi(true);
        map.setMultiTouchControls(true);
        map.setDestroyMode(false);                    // 6.40: let go once, by release(): a second time threw as the page redrew
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setMinZoomLevel(3.0);
        map.setMaxZoomLevel(18.0);
        if (styler != null) styler.styleMap(map);
        map.getOverlays().add(new Pins());
        map.setContentDescription(stops.size() == 1 ? "Map of the trip: 1 place" : "Map of the trip: " + stops.size() + " places, numbered in order");
        setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        setClipToOutline(true);
        addView(map, new LayoutParams(-1, -1));
        map.getController().setZoom(13.0);
        if (!stops.isEmpty()) map.getController().setCenter(new GeoPoint(stops.get(0).lat, stops.get(0).lon));
        map.addOnFirstLayoutListener((v, l, t, r, b) -> fit());
    }

    /** Every stop and subject in sight, with room round the pins. */
    void fit() {
        if (stops.isEmpty()) return;
        double n = -90, s = 90, e = -180, w = 180;
        for (Stop st : stops) {
            n = Math.max(n, Math.max(st.lat, st.subLat));
            s = Math.min(s, Math.min(st.lat, st.subLat));
            e = Math.max(e, Math.max(st.lon, st.subLon));
            w = Math.min(w, Math.min(st.lon, st.subLon));
        }
        double minSpan = 0.004;                       // about 400 m, so one place is not zoomed to the street's paint
        if (n - s < minSpan) { double m = (n + s) / 2; n = m + minSpan / 2; s = m - minSpan / 2; }
        if (e - w < minSpan) { double m = (e + w) / 2; e = m + minSpan / 2; w = m - minSpan / 2; }
        if (e - w > 180) {                            // across the date line: the first place in the middle (3.23, S3)
            map.getController().setCenter(new GeoPoint(stops.get(0).lat, stops.get(0).lon));
            return;
        }
        int pad = Math.min(Ui.dp(getContext(), 36), Math.max(0, Math.min(map.getWidth(), map.getHeight()) / 4));
        map.zoomToBoundingBox(new BoundingBox(n, e, s, w), false, pad);
    }

    List<Stop> stops() { return stops; }

    MapView map() { return map; }

    /** 4.17: a map rebuilt before it was ever drawn has no receiver to let go of; that is not a failure. */
    void release() {
        try {
            map.onDetach();
        } catch (IllegalArgumentException ignored) {
        }
    }

    /** The page under the map does not scroll while a finger moves the map. */
    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        return super.dispatchTouchEvent(ev);
    }

    /** The colour of a stop: its body's, or the accent when both shine on it. */
    static int colour(Ui.Palette p, Stop s) {
        return s.sun && s.moon ? p.accent : s.moon ? p.violet : p.amber;
    }

    private final class Pins extends Overlay {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas c, MapView m, boolean shadow) {
            if (shadow || stops.isEmpty()) return;
            float k = getResources().getDisplayMetrics().density;
            List<Point> at = new ArrayList<>();
            for (Stop s : stops) at.add(m.getProjection().toPixels(new GeoPoint(s.lat, s.lon), null));
            // each shot's line, faint, and its subject
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setPathEffect(null);
            for (int i = 0; i < stops.size(); i++) {
                Point a = at.get(i), b = m.getProjection().toPixels(new GeoPoint(stops.get(i).subLat, stops.get(i).subLon), null);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(Ui.withAlpha(p.pocketLike() ? colour(p, stops.get(i)) : Ui.routeGreen(), 200));   // 6.27: the line in the body's colour, as the main map
                c.drawLine(a.x, a.y, b.x, b.y, paint);
                paint.setStyle(Paint.Style.FILL);
                FrameView.subjectDot(c, paint, b.x, b.y, k);      // 6.40: the subject as on every other map
                paint.setStyle(Paint.Style.STROKE);
            }
            // the order: a dashed line from each place to the next
            if (at.size() > 1) {
                Path route = new Path();
                route.moveTo(at.get(0).x, at.get(0).y);
                for (int i = 1; i < at.size(); i++) route.lineTo(at.get(i).x, at.get(i).y);
                paint.setStrokeWidth(2f * k);
                paint.setColor(Ui.withAlpha(p.text, 190));
                paint.setPathEffect(new DashPathEffect(new float[]{6 * k, 5 * k}, 0));
                c.drawPath(route, paint);
                paint.setPathEffect(null);
            }
            // the numbered places, the first on top
            text.setTypeface(Ui.font(getContext(), 700));
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(12 * k);
            float r = 11 * k;
            for (int i = stops.size() - 1; i >= 0; i--) {
                Point a = at.get(i);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
                c.drawCircle(a.x, a.y, r + 2 * k, paint);
                paint.setColor(colour(p, stops.get(i)));
                c.drawCircle(a.x, a.y, r, paint);
                text.setColor(Ui.onBody(p, colour(p, stops.get(i)) == p.violet));
                String n = String.valueOf(stops.get(i).number);
                if (n.length() > 2) text.setTextSize(10 * k); else text.setTextSize(12 * k);
                c.drawText(n, a.x, a.y - (text.descent() + text.ascent()) / 2, text);
            }
        }

        @Override public boolean onSingleTapConfirmed(MotionEvent e, MapView m) {
            float k = getResources().getDisplayMetrics().density;
            for (Stop s : stops) {
                Point a = m.getProjection().toPixels(new GeoPoint(s.lat, s.lon), null);
                if (Math.hypot(a.x - e.getX(), a.y - e.getY()) < 22 * k && s.open != null) {
                    s.open.run();
                    return true;
                }
            }
            return false;
        }
    }
}
