package dev.qawalah.sunlighn;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

/**
 * Trip plan: pick the days you are away and the lines you want to shoot, and see every sun and moon moment
 * on those lines in those days, in order, each with a bell for a reminder. Saved as you go.
 */
final class Trip extends FrameLayout {
    static final int MAX_DAYS = 14;

    /** A line kept in the trip. Its id ties reminders to it; the name is only for people. */
    static final class Line {
        final String id;
        String name;
        final double youLat, youLon, subLat, subLon;
        final int mode; // 0 = behind subject, 1 = behind you
        double height;  // the subject's height in metres, 0 = not known
        int kind = 3;   // what the subject is, into FrameMath.KINDS
        long timeMs;    // a shot: the moment it is for; 0 = any time (a line saved without a moment)
        boolean moon;   // the shot is of the moon
        boolean named = true; // false while it is still "Shot 3", waiting for a place name
        String subjectName;           // the subject's own name ("Big Ben"), apart from the shot's name (3.3)
        double panDeg = 0;            // the framing from Build the shot (3.3): degrees off the subject
        double pitch = Double.NaN;    // its tilt; NaN: the usual tilt (shots from the other tools, and before 3.3)
        int tool = Flow.LINE;         // the tool it was made in (3.25, phase 3 B-14): it reopens there
        String city;                  // the subject's city (3.29): null = not asked yet, "" = asked, none named
        /** 4.25 (audit: two trips on the same days showed each other's shots): the trip it belongs to; null: none named
         *  (a shot saved by itself, or before 4.25), shown by every trip whose days hold it, as before */
        String trip;
        /** 4.27 (owner: "save the monument even if no spots were identified, for manual planning"): a landmark kept in a
         *  trip with no shot yet; the shot planned for it by hand takes its place (and its day in the plan) */
        boolean todo;
        /** 6.3, Describe it: the other subjects (JSON [{n, lat, lon, h, k}]), the subject point not drawn, both bodies */
        String extras;
        boolean hide, both;
        /** 4.28.4: a shot made to stay in no trip (kept when its trip was deleted, or saved as new from Shots): not given one */
        transient boolean looseOnPurpose;

        Line(String id, String name, double youLat, double youLon, double subLat, double subLon, int mode) {
            this.id = id;
            this.name = name;
            this.youLat = youLat;
            this.youLon = youLon;
            this.subLat = subLat;
            this.subLon = subLon;
            this.mode = mode;
        }

        double bearing() {
            double b = Astro.bearing(youLat, youLon, subLat, subLon);
            return mode == 0 ? b : Astro.norm360(b + 180);
        }

        String where() {
            return mode == 0 ? "behind subject" : "behind you";   // older shots read as streets, so no "far end" here
        }

        /**
         * A reminder's title words (6.36, Ali's run: "Sun behind subject at 1:39 PM" named no place): the body and, when
         * the shot is on its line behind the subject, the subject by its name ("Sun behind Eiffel Tower").
         */
        String remindWhere() {
            String w = whereAt();
            if (mode == 0 && w.equals(where()) && subjectName != null && !subjectName.isEmpty()) w = "behind " + subjectName;
            return (moon ? "Moon " : "Sun ") + w;
        }

        /**
         * Where the body is at the shot's moment (3.25, phase 3 B-15): on the line, or how far off it (a time moved in the
         * viewfinder). Build the shot frames the body off the line on purpose, so its shots keep the plain words.
         */
        String whereAt() {
            // 6.28 (critique P2-10: a planned shot read "177° off the line"): Find the spot frames beside the line on
            // purpose too (Beside it, the planner's sides), so only a street's or a line's moment says it is off
            if (timeMs > 0 && tool != Flow.BUILD && tool != Flow.FIND) {
                double[] pos = moon ? Astro.moon(timeMs, youLat, youLon) : Astro.sun(timeMs, youLat, youLon);
                double off = Math.abs(FrameMath.diff(pos[0], bearing()));
                if (off >= 0.6) return Math.round(off) + "° off the line";
            }
            return where();
        }
    }

    /** What the trip needs from the map screen. */
    interface Host {
        /** 6.40: the guides kept with People's bookmark. */
        void savedGuides();
        /** The line on the map right now, or null. Its id is the trip line's id if it came from the trip. */
        Line mapLine();
        void showOnMap(Line l);
        /** Show the line on the map and open the Frame at this moment. */
        void showMoment(Line l, long timeMs, boolean moon);
        /** The line on the map was just added to the trip as l: from now on it shares l's id. */
        void mapLineIs(Line l);
        /** {@code line}: where the moment is shot, kept with it as a planned shoot; null when taking one off. */
        void toggleReminder(Reminders.Item item, Line line, Runnable changed);
        /** Open a shot: its line, and Your shot at its moment (or the times, for a shot with no moment). */
        void openShot(Line shot);
        /** Ask for a place name for a shot still called "Shot 3" (one request, if there is a network). */
        void nameShot(Line shot);
        void closeTrip();
        /** Saved, Open a file (3.28): a .sunwhere file picked on the phone. */
        void openFile();
        /** Saved, Send as file (3.28): these shots in one .sunwhere file, through the share menu. */
        void sendShots(List<Line> shots);
        /** Trip, Share as a picture (3.35): these shots as one card, with the trip's dates in words. */
        void shareTrip(List<Line> shots, String name, String dates);
        /** Trip, Publish online (5.3): the trip as one guide, offline first; the label says what the key will do. */
        void publishTrip(TripDef trip, List<Line> shots, String dates);
        String publishTripLabel(TripDef trip);
        /** The map's look and colours, as on the main map (4.3: the trip's map). */
        void styleMap(org.osmdroid.views.MapView m);
        /** What just happened, in the bar (4.4: a shot rescheduled). */
        void say(String words);
        /** 5.0: what just happened, with Undo (and a second key when {@code keep} is not null: Keep the shots). */
        void sayUndo(String words, Runnable undo, Runnable keep);
        /** 4.17: the AI planner again on this trip's city and days; its Save the trip replaces the trip's shots. */
        void replan(TripDef trip, String city);
        /** 4.27: Find the spot on a landmark kept to plan; the shot saved there takes its place in the trip */
        void planTodo(Line l);
        /** 6.30: Saved's empty state: the Shot planner, from its first question. */
        void planShot();
    }

    private final Ui.Palette p;
    private final Host host;
    private final SharedPreferences prefs;
    private final List<Line> lines = new ArrayList<>();
    private int tab;   // 0 = Shots, 1 = Trip
    private long startDay; // local midnight of the first day
    private int days;
    /** 4.12 (owner: "make it possible to name the trip"): the trips, each named, and the one shown. */
    private final List<TripDef> trips = new ArrayList<>();
    private TripDef cur;

    /** Where the page is being written: the one column, or (wide, an open trip) the left or right page. */
    private LinearLayout body;
    private final LinearLayout pageBody;
    private int insetTop, insetBottom;
    private final ScrollView scroll;
    /**
     * 5.1.1 (owner, the trip in landscape: "lazy implementation, a 3 pane can be good looking like a booklet"): an open
     * trip on a wide screen is an open booklet. The left page holds the cover, Change the plan and the map; the right
     * page the days and their shots; a gutter between them. Each page scrolls on its own.
     */
    private boolean spread;
    private LinearLayout spreadView, leftCol, rightCol;
    private ScrollView leftScroll, rightScroll;
    private int roomW;

    private int generation;
    private List<Moment> moments; // null while working
    private Line removed;
    private int removedAt;
    private List<Reminders.Item> removedReminders;

    private static final class Moment {
        final Line line;
        final boolean moon;
        final Astro.Hit hit;
        Moment(Line line, boolean moon, Astro.Hit hit) {
            this.line = line;
            this.moon = moon;
            this.hit = hit;
        }
    }

    Trip(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        setBackgroundColor(p.bg);
        setClickable(true); // the map underneath must not get taps
        load();
        // Open where there is something to see: the planned shoots if any, else the lines.
        tab = Math.max(0, Math.min(1, prefs.getInt("saved_tab3", 0)));
        reading = prefs.getBoolean("trip_reading", false);   // 4.19: an open trip comes back open

        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        body = pageBody = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, -1));
        applyPadding();
        render();
        compute();
    }

    /** The page's width inside its sides (5.1: a wide screen centres the page in a column; 5.1.1: or a booklet's page). */
    private int innerW() {
        if (spread) {
            int total = (roomW > 0 ? roomW : getResources().getDisplayMetrics().widthPixels) - 2 * Ui.dp(getContext(), 16);
            int left = Math.round(total * LEFT_PAGE);
            return (body == rightCol ? total - left : left);
        }
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int side = getPaddingLeft() + getPaddingRight();
        if (getWidth() == 0 && Ui.wide(getContext())) side = Math.max(side, w - Ui.dp(getContext(), Ui.PAGE_MAX_DP));
        return w - side;
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
        Ui.statusScrim(this, p, top);             // 6.30: nothing scrolls under the status bar
    }

    private static final float LEFT_PAGE = 0.42f;

    /** 5.1.1: the room beside the rail; the page centres its column in it, or spreads the open booklet across it. */
    /** The widest the open booklet grows (5.1.2). */
    static final int SPREAD_MAX_DP = 1120;

    void fit(int w) {
        boolean was = grid();
        roomW = w;
        applySide();
        if (grid() != was) render();
    }

    /** 5.1.4: the shelf's covers in a grid from this much room (a tablet on its side). */
    static final int GRID_DP = 640;
    /** The widest the shelf grows as a grid. */
    static final int GRID_MAX_DP = 1040;
    /** The share of the page one cover takes (its title's room follows it). */

    /** The shelf shows its covers side by side: the Trip tab, no book open, room for two. */
    private boolean grid() {
        return tab == 1 && !reading && Ui.wide(getContext()) && roomW >= Ui.dp(getContext(), GRID_DP);
    }

    private void applySide() {
        // 5.1.2: the open booklet keeps a booklet's width on a tablet, centred on the desk
        int max = spread ? SPREAD_MAX_DP : grid() ? GRID_MAX_DP : Ui.PAGE_MAX_DP;
        int side = !Ui.wide(getContext()) || roomW == 0 ? 0
                : Math.max(0, (roomW - Ui.dp(getContext(), max)) / 2);
        if (getPaddingLeft() != side || getPaddingRight() != side) setPadding(side, getPaddingTop(), side, getPaddingBottom());
    }

    /** Lays the page out as one column, or as the open booklet's two pages. */
    private void setSpread(boolean on) {
        Context c = getContext();
        if (on && spreadView == null) {
            spreadView = new LinearLayout(c);
            int desk = Ui.withAlpha(p.text, p.night ? 0 : 10);
            spreadView.setBackgroundColor(desk);
            LinearLayout book = new LinearLayout(c);
            book.setBackground(Ui.shape(c, p.bg, p.line, 16, false));
            book.setClipToOutline(true);
            book.setElevation(Ui.dp(c, 2));
            leftScroll = new ScrollView(c);
            rightScroll = new ScrollView(c);
            leftScroll.setVerticalScrollBarEnabled(false);
            rightScroll.setVerticalScrollBarEnabled(false);
            leftCol = new LinearLayout(c);
            rightCol = new LinearLayout(c);
            leftCol.setOrientation(LinearLayout.VERTICAL);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            leftScroll.addView(leftCol);
            rightScroll.addView(rightCol);
            book.addView(leftScroll, new LinearLayout.LayoutParams(0, -1, LEFT_PAGE));
            View gutter = new View(c);           // the fold: a soft shade either side of a hairline
            gutter.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Ui.withAlpha(p.text, 0), Ui.withAlpha(p.text, p.night ? 40 : 22), p.line,
                            Ui.withAlpha(p.text, p.night ? 40 : 22), Ui.withAlpha(p.text, 0)}));
            book.addView(gutter, new LinearLayout.LayoutParams(Ui.dp(c, 14), -1));
            book.addView(rightScroll, new LinearLayout.LayoutParams(0, -1, 1f - LEFT_PAGE));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -1);
            spreadView.addView(book, bl);
        }
        if (on != spread) {
            removeAllViews();
            addView(on ? spreadView : scroll, new LayoutParams(-1, -1));
            spread = on;
            applySide();
        }
        if (on) {
            int s = Ui.dp(c, 16);
            spreadView.setPadding(s, insetTop + Ui.dp(c, 10), s, insetBottom + Ui.dp(c, 10));
            leftCol.setPadding(Ui.dp(c, 18), Ui.dp(c, 4), Ui.dp(c, 14), Ui.dp(c, 20));
            rightCol.setPadding(Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 18), Ui.dp(c, 20));
            leftCol.removeAllViews();
            rightCol.removeAllViews();
            body = leftCol;
        } else body = pageBody;
    }

    private void applyPadding() {
        int s = Ui.dp(getContext(), 16);
        body.setPadding(s, insetTop + Ui.dp(getContext(), 12), s, insetBottom + Ui.dp(getContext(), 24));
    }

    /** The map line may have changed while the trip was closed; call when it opens. */
    void refresh() {
        render();
    }

    // ---- saving as you go ----

    private void load() {
        lines.clear();
        lines.addAll(loadLines(getContext()));
        trips.clear();
        trips.addAll(loadTrips(getContext()));
        // 4.28.4 (audit: "a trip nobody made": one saved shot gave a shelf card "Amman · Dec 2 to 4 · 1 shot"): only a phone
        // that had the one trip of before 4.12 gets it as a named trip; a new phone starts with no trip
        if (trips.isEmpty() && prefs.contains("trip_start") && !prefs.getBoolean("trips_named_once", false)) {
            prefs.edit().putBoolean("trips_named_once", true).apply();
            Calendar today = midnight(System.currentTimeMillis());
            TripDef t = new TripDef();
            t.id = "t" + System.currentTimeMillis();
            t.start = prefs.getLong("trip_start", today.getTimeInMillis());
            t.days = Math.max(1, Math.min(MAX_DAYS, prefs.getInt("trip_days", 3)));
            t.name = defaultName(lines, t.start, t.days);
            trips.add(t);
            saveTrips(getContext(), trips, t.id);
        }
        prefs.edit().putBoolean("trips_named_once", true).apply();
        cur = picked(trips, prefs.getString("trip_pick", ""));
        startDay = cur != null ? cur.start : midnight(System.currentTimeMillis()).getTimeInMillis();
        days = cur != null ? cur.days : 3;
        if (!prefs.getBoolean("trips_assigned", false)) {          // 4.25: once
            if (assignTrips(lines, trips)) saveLines(getContext(), lines);
            prefs.edit().putBoolean("trips_assigned", true).apply();
        }
    }

    private void save() {
        saveLines(getContext(), lines);
        if (cur != null) {
            cur.start = startDay;
            cur.days = days;
        }
        saveTrips(getContext(), trips, cur == null ? "" : cur.id);
    }

    // ---- trips (4.12): named, several, one shown ----

    /**
     * 5.22 (review: "Seville, Feb 1 to 5" over "Dec 8 to 12" once its days were changed): a trip's name without the dates
     * the planner wrote at its end ("City, Jan 1 to 5"), since its own days are always said beside it. A name that is
     * only a date stays as it is.
     */
    static String shownName(String name) {
        if (name == null) return "";
        String n = name.trim();
        String mon = "(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\.?";
        String bare = n.replaceAll("[,·\\s]+(?:" + mon + " \\d{1,2}(?: to (?:" + mon + " )?\\d{1,2})?"
                + "|\\d{1,2}(?: " + mon + ")?(?: to \\d{1,2})? " + mon + ")(?:,? \\d{4})?$", "");
        return bare.isEmpty() ? n : bare;
    }

    static final class TripDef {
        String id = "", name = "";
        long start;
        int days = 3;
    }

    static List<TripDef> loadTrips(Context c) {
        List<TripDef> out = new ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("trips", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                TripDef t = new TripDef();
                t.id = o.optString("id", "t" + i);
                t.name = o.optString("name", "Trip");
                t.start = o.optLong("start", System.currentTimeMillis());
                t.days = Math.max(1, Math.min(MAX_DAYS, o.optInt("days", 3)));
                out.add(t);
            }
        } catch (org.json.JSONException ignored) {
        }
        return out;
    }

    /** Saves the trips, and the shown one's days where the rest of the app reads them (trip_start, trip_days). */
    static void saveTrips(Context c, List<TripDef> trips, String pickId) {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            for (TripDef t : trips) a.put(new org.json.JSONObject().put("id", t.id).put("name", t.name).put("start", t.start).put("days", t.days));
        } catch (org.json.JSONException ignored) {
        }
        TripDef shown = picked(trips, pickId);
        synchronized (SavedSync.class) {
            a = SavedSync.stamp(c, SavedSync.TRIPS, a);
            c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("trips", a.toString()).commit();
        }
        Social.savedChanged(c);
        SharedPreferences.Editor e = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("trips", a.toString())
                .putString("trip_pick", pickId);
        if (shown != null) e.putLong("trip_start", shown.start).putInt("trip_days", shown.days);
        e.apply();
    }

    private static TripDef picked(List<TripDef> trips, String id) {
        for (TripDef t : trips) if (t.id.equals(id)) return t;
        return trips.isEmpty() ? null : trips.get(0);
    }

    /** A new trip, shown at once (the AI planner's Save the trip makes one). */
    static TripDef addTrip(Context c, String name, long start, int days) {
        List<TripDef> trips = loadTrips(c);
        TripDef t = new TripDef();
        t.id = "t" + System.currentTimeMillis();
        t.name = name == null || name.trim().isEmpty() ? "Trip " + (trips.size() + 1) : name.trim();
        t.start = midnight(start).getTimeInMillis();
        t.days = Math.max(1, Math.min(MAX_DAYS, days));
        trips.add(t);
        saveTrips(c, trips, t.id);
        // 5.29 (phone audit of 5.26, 6): on a new phone the once-only move of 4.25 (assignTrips) ran at Saved's first
        // opening, after this trip was made, and pulled a shot saved by itself into it ("Trip saved: 6 shots", the book 7).
        // A trip made by this app means there is nothing of before 4.25 to move.
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putBoolean("trips_assigned", true).apply();
        return t;
    }

    /** "Jan 20 to 22", "Jan 30 to Feb 2", "Jan 20": a trip's days in words. */
    static String dateRange(long start, int days) {
        java.text.SimpleDateFormat md = new java.text.SimpleDateFormat("MMM d", Locale.getDefault()),
                d = new java.text.SimpleDateFormat("d", Locale.getDefault());
        long end = start + (days - 1) * 86_400_000L;
        if (days <= 1) return md.format(new java.util.Date(start));
        Calendar a = midnight(start), b = midnight(end);
        boolean sameMonth = a.get(Calendar.MONTH) == b.get(Calendar.MONTH);
        return md.format(new java.util.Date(start)) + " to " + (sameMonth ? d : md).format(new java.util.Date(end));
    }

    /**
     * 4.25: does the trip show this shot? One named for a trip shows only there; one named for none shows in every trip
     * whose days hold its moment (a line with no moment: in every trip, as before).
     */
    static boolean holds(TripDef t, Line l) {
        if (l.todo) return false;                      // 4.27: a landmark still to plan is not a shot of the trip
        // 4.28.4 (audit: deleting a trip spread its shots into every trip on its days, trips made later too): a trip shows
        // its own shots only. A shot saved by itself is given to a trip when it is saved (tripFor), never pulled in later
        return l.trip != null && l.trip.equals(t.id);
    }

    /** 4.28.4: the trip a shot saved by itself joins: the one trip whose days hold its moment, else none. */
    static String tripFor(Context c, Line l) {
        if (l.todo || l.timeMs <= 0) return null;
        String found = null;
        for (TripDef t : loadTrips(c)) {
            if (l.timeMs >= t.start && l.timeMs < t.start + t.days * 86_400_000L) {
                if (found != null) return null;          // two trips hold that day: it is the user's to choose, not ours
                found = t.id;
            }
        }
        return found;
    }

    /**
     * 4.25: once, the shots saved before shots knew their trip: each with a moment goes to the trip whose days hold it
     * when only one does, or, when several do, to the one named after its city (the planner names trips so). The rest
     * stay unnamed (shown by every trip that holds them, as before). True when something changed.
     */
    static boolean assignTrips(List<Line> lines, List<TripDef> trips) {
        boolean changed = false;
        for (Line l : lines) {
            if (l.trip != null || l.timeMs == 0) continue;
            List<TripDef> holding = new ArrayList<>();
            for (TripDef t : trips) if (l.timeMs >= t.start && l.timeMs < t.start + t.days * 86_400_000L) holding.add(t);
            TripDef pick = holding.size() == 1 ? holding.get(0) : null;
            if (holding.size() > 1 && l.city != null && !l.city.isEmpty()) {
                for (TripDef t : holding)
                    if (t.name != null && t.name.toLowerCase(Locale.ROOT).contains(l.city.toLowerCase(Locale.ROOT))) {
                        if (pick != null) { pick = null; break; }   // two trips named after the city: leave it
                        pick = t;
                    }
            }
            if (pick != null) {
                l.trip = pick.id;
                changed = true;
            }
        }
        return changed;
    }

    /** The name a trip gets when none is given: its cities, else "My trip". */
    static String defaultName(List<Line> lines, long start, int days) {
        java.util.LinkedHashSet<String> cities = new java.util.LinkedHashSet<>();
        long end = start + days * 86_400_000L;
        for (Line l : lines) if (l.timeMs >= start && l.timeMs < end && l.city != null && !l.city.isEmpty()) cities.add(l.city);
        if (cities.isEmpty()) return "My trip";
        List<String> c = new ArrayList<>(cities);
        return c.size() == 1 ? c.get(0) : c.size() == 2 ? c.get(0) + " and " + c.get(1) : c.get(0) + ", " + c.get(1) + " and more";
    }

    /** The shots on the shown trip's days (what Send and Share as a picture send; 4.12: they sent every shot). */
    List<Line> tripLines() {
        List<Line> out = new ArrayList<>();
        if (moments != null) {
            for (Moment m : moments) if (!out.contains(m.line)) out.add(m.line);
            return out;
        }
        long end = endMs();
        for (Line l : lines) if (l.timeMs >= startDay && l.timeMs < end && (cur == null || holds(cur, l))) out.add(l);
        return out;
    }

    // ---- shots: saved lines with a moment, kept as you go ----

    static List<Line> loadLines(Context c) {
        List<Line> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("trip_lines", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Line l = new Line(o.getString("id"), o.getString("name"), o.getDouble("yLat"), o.getDouble("yLon"),
                        o.getDouble("sLat"), o.getDouble("sLon"), o.getInt("mode"));
                l.height = o.optDouble("h", 0);
                l.kind = Math.max(0, Math.min(FrameMath.KINDS.length - 1, o.optInt("kind", 3)));
                l.timeMs = o.optLong("t", 0);
                l.moon = o.optBoolean("moon", false);
                l.named = o.optBoolean("named", true);
                l.subjectName = o.has("subj") ? o.optString("subj") : null;
                l.panDeg = o.optDouble("pan", 0);
                l.pitch = o.has("pitch") ? o.optDouble("pitch", Double.NaN) : Double.NaN;
                l.tool = o.optInt("tool", Flow.LINE);
                l.city = o.has("city") ? o.optString("city", "") : null;
                l.trip = o.has("trip") ? o.optString("trip", null) : null;
                l.todo = o.optBoolean("todo", false);
                l.extras = o.has("ex") ? o.optString("ex", null) : null;
                l.hide = o.optBoolean("hide", false);
                l.both = o.optBoolean("both", false);
                out.add(l);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    static void saveLines(Context c, List<Line> lines) {
        JSONArray a = new JSONArray();
        try {
            for (Line l : lines) {
                JSONObject o = new JSONObject().put("id", l.id).put("name", l.name).put("yLat", l.youLat).put("yLon", l.youLon)
                        .put("sLat", l.subLat).put("sLon", l.subLon).put("mode", l.mode).put("h", l.height).put("kind", l.kind)
                        .put("t", l.timeMs).put("moon", l.moon).put("named", l.named);
                if (l.subjectName != null) o.put("subj", l.subjectName);
                if (l.panDeg != 0 && !Double.isNaN(l.panDeg)) o.put("pan", l.panDeg);   // a NaN would drop every shot after it
                if (!Double.isNaN(l.pitch)) o.put("pitch", l.pitch);
                if (l.tool != Flow.LINE) o.put("tool", l.tool);
                if (l.city != null) o.put("city", l.city);
                if (l.trip != null) o.put("trip", l.trip);
                if (l.todo) o.put("todo", true);
                if (l.extras != null) o.put("ex", l.extras);
                if (l.hide) o.put("hide", true);
                if (l.both) o.put("both", true);
                a.put(o);
            }
        } catch (JSONException ignored) {
        }
        synchronized (SavedSync.class) {
            a = SavedSync.stamp(c, SavedSync.LINES, a);              // 5.18: kept in the account too
            c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("trip_lines", a.toString()).commit();
        }
        Social.savedChanged(c);
    }

    /** The name a shot gets once its place is known: its own subject's name first, if it has one. */
    static String shotName(String current, String place) {
        if (current == null || current.isEmpty() || current.matches("Shot \\d+") || place.startsWith(current)) return place;
        return current + ", " + place;
    }

    /**
     * A name no other shot has: "Millbank, City of Westminster 2" for the second shot there. Two saved shots with
     * one name could not be told apart in Saved or in the Trip (Ali, 2026-11-15).
     */
    static String uniqueName(List<Line> lines, String id, String name) {
        for (int n = 1; ; n++) {
            String s = n == 1 ? name : name + " " + n;
            boolean used = false;
            for (Line l : lines) used |= !l.id.equals(id) && s.equalsIgnoreCase(l.name);
            if (!used) return s;
        }
    }

    /** "Shot 3": the first number no shot uses yet. */
    static String nextShotName(List<Line> lines) {
        for (int n = 1; ; n++) {
            String s = "Shot " + n;
            boolean used = false;
            for (Line l : lines) used |= s.equalsIgnoreCase(l.name);
            if (!used) return s;
        }
    }

    /** Saves a shot at once, under its own name if it has one, else "Shot N" until a place name comes. */
    static Line addShot(Context c, Line from) {
        List<Line> all = loadLines(c);
        boolean has = from.name != null && !from.name.isEmpty();
        Line l = new Line(UUID.randomUUID().toString(), has ? from.name : nextShotName(all),
                from.youLat, from.youLon, from.subLat, from.subLon, from.mode);
        l.height = from.height;
        l.kind = from.kind;
        l.timeMs = from.timeMs;
        l.moon = from.moon;
        l.named = has && from.named;
        l.subjectName = from.subjectName;
        l.panDeg = from.panDeg;      // the framing goes with the shot (3.3)
        l.pitch = from.pitch;
        l.tool = from.tool;          // 4.2: it was set and dropped here, so every shot reopened in Line up a street
        l.city = from.city;
        l.trip = from.trip;          // 4.25: the trip it was saved into
        if (l.trip == null && !from.looseOnPurpose) l.trip = tripFor(c, l);   // 4.28.4: joins its trip once, when saved
        l.todo = from.todo;          // 4.27: a landmark kept to plan
        all.add(l);
        saveLines(c, all);
        return l;
    }

    /** The framing of a saved shot, as it is on screen now (3.4). */
    static void setFraming(Context c, String id, double panDeg, double pitch) {
        List<Line> all = loadLines(c);
        for (Line l : all) {
            if (!l.id.equals(id)) continue;
            l.panDeg = panDeg;
            l.pitch = pitch;
        }
        saveLines(c, all);
    }

    /** 6.26.1: a saved shot's subject height and kind (0: a line of sight). */
    static void setHeight(Context c, String id, double height, int kind) {
        List<Line> all = loadLines(c);
        for (Line l : all) {
            if (!l.id.equals(id)) continue;
            l.height = height;
            l.kind = kind;
        }
        saveLines(c, all);
    }

    static void setCity(Context c, String id, String city) {
        List<Line> all = loadLines(c);
        for (Line l : all) if (l.id.equals(id)) l.city = city;
        saveLines(c, all);
    }

    /** The heading a shot sits under in Saved (3.29): its city, or why there is none. */
    static String cityOf(Line l) {
        if (l.city == null) return "Place not named yet";
        return l.city.isEmpty() ? "Other places" : l.city;
    }

    /**
     * The shots by city (3.29, owner: "the trips to be grouped by city"): the cities in the order their first shot was
     * saved, each with its shots in saved order; the ones not known yet last.
     */
    static java.util.LinkedHashMap<String, List<Line>> byCity(List<Line> lines) {
        java.util.LinkedHashMap<String, List<Line>> out = new java.util.LinkedHashMap<>();
        for (int pass = 0; pass < 3; pass++) {
            for (Line l : lines) {
                int kind = l.city == null ? 2 : l.city.isEmpty() ? 1 : 0;
                if (kind != pass) continue;
                String k = cityOf(l);
                List<Line> g = out.get(k);
                if (g == null) out.put(k, g = new ArrayList<>());
                g.add(l);
            }
        }
        return out;
    }

    static void rename(Context c, String id, String name, boolean named) {
        List<Line> all = loadLines(c);
        for (Line l : all) {
            if (!l.id.equals(id)) continue;
            l.name = name;
            l.named = named;
        }
        saveLines(c, all);
    }

    static void removeShot(Context c, String id) {
        List<Line> all = loadLines(c);
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).id.equals(id)) all.remove(i);
        saveLines(c, all);
        Reminders.removeLine(c, id);
        Photos.removeAll(c, id);                  // 3.35: its result photos go with it
    }

    /**
     * Once, on the first start of 3.0: planned shoots (2.1) that are not on a saved line become shots, and their
     * reminders move to the new shot's id so the alarms stay. Saved lines stay as they are: shots with no time.
     */
    static void migrate(Context c) {
        SharedPreferences prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        if (prefs.getBoolean("shots_v3", false)) return;
        List<Line> all = loadLines(c);
        for (Shoots.Shoot s : Shoots.planned(c)) {
            if (!s.hasPlace) continue;   // every planned shoot becomes a timed shot, on a saved line or not
            Line l = new Line(UUID.randomUUID().toString(), nextShotName(all), s.youLat, s.youLon, s.subLat, s.subLon, s.mode);
            l.height = s.height;
            l.kind = s.kind;
            l.timeMs = s.timeMs;
            l.moon = s.moon;
            l.named = false;
            all.add(l);
            String to = Reminders.key(l.id, s.moon, s.timeMs);
            Reminders.remove(c, s.key);
            Reminders.add(c, new Reminders.Item(to, s.timeMs, s.title, s.text));
            Shoots.rekey(c, s.key, to);
        }
        saveLines(c, all);
        prefs.edit().putBoolean("shots_v3", true).apply();
    }

    static Calendar midnight(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private long endMs() {
        Calendar c = midnight(startDay);
        c.add(Calendar.DAY_OF_YEAR, days); // calendar days, so a clock change does not cut a day short
        return c.getTimeInMillis();
    }

    // ---- working out the moments, off the main thread ----

    /**
     * The lines once each: shots saved at different moments on the same line (same two points, within a metre, and
     * the same side) share their moments, which the trip listed twice (roadmap, 3.6). The first saved one names them.
     */
    static List<Line> distinctLines(List<Line> all) {
        List<Line> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Line l : all) {
            String key = Math.round(l.youLat * 1e5) + "," + Math.round(l.youLon * 1e5) + ","
                    + Math.round(l.subLat * 1e5) + "," + Math.round(l.subLon * 1e5) + "," + l.mode;
            if (seen.add(key)) out.add(l);
        }
        return out;
    }

    private void compute() {
        final int g = ++generation;
        moments = null;
        // 4.6 (owner: "6 shots saved, but 32 moments in the trip, why?"): a shot with a moment is that one moment (its
        // spot is right for that day and height only; its other days are Reschedule's); a line saved with no moment
        // lists every time the sun and moon line up with it, as before (each such line once, 3.6)
        final List<Line> timed = new ArrayList<>(), open = new ArrayList<>();
        final TripDef shown = cur;
        for (Line l : lines) {
            if (l.todo) continue;                                                        // 4.27: not a shot yet
            // 4.25: another trip's shot; 4.28.4: and a shot of no trip (a trip shows its own shots only)
            if (shown != null && !shown.id.equals(l.trip)) continue;
            (l.timeMs > 0 ? timed : open).add(l);
        }
        final List<Line> snapshot = distinctLines(open);
        final long from = Math.max(startDay, System.currentTimeMillis()), to = endMs();
        final long first = startDay;
        new Thread(() -> {
            List<Moment> out = new ArrayList<>();
            for (Line l : timed) {
                // 4.28.4 (audit: the book of 5 next to a shelf count of 6): a shot already past today stays in its book, faded
                if (shown != null ? !onDays(shown, l) : l.timeMs < first || l.timeMs >= to) continue;   // outside the trip's days
                double[] pos = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
                out.add(new Moment(l, l.moon, new Astro.Hit(l.timeMs, pos[1], l.moon ? Astro.moonLit(l.timeMs) : 1)));
            }
            for (Line l : snapshot) {
                for (int b = 0; b < 2; b++) {
                    boolean moon = b == 1;
                    for (Astro.Hit h : Astro.searchAll(moon, l.youLat, l.youLon, l.bearing(), from, to)) {
                        out.add(new Moment(l, moon, h));
                    }
                }
            }
            out.sort((x, y) -> Long.compare(x.hit.timeMs, y.hit.timeMs));
            post(() -> {
                if (g != generation) return;
                moments = out;
                // Only the Trip tab shows them. Rebuilding Shots threw away the row under a finger holding it to
                // rename, so press and hold "did nothing" (Ali's test, 2026-11-15).
                if (tab == 1) renderSoon();
            });
        }).start();
    }

    // ---- the screen ----

    private void render() {
        Context c = getContext();
        releaseMaps();                               // 4.3: new maps are made for the Trip tab each time
        setSpread(tab == 1 && reading && cur != null && Ui.wide(c));
        applySide();
        body.removeAllViews();
        // 4.19 (owner: "let each trip be saved and show at the same time; when I open one it opens in a new page with a
        // book animation and shows me the plan and everything inside"): an open trip is a page of its own
        if (tab == 1 && reading && cur != null) {
            renderGuide();
            return;
        }

        body.addView(Ui.pageTitle(c, p, "Saved"));   // 4.13: a tab's page has its title only (Back and the tabs go Home)

        body.addView(Ui.tabs(c, p, new String[]{"Shots", "Trip"}, tab, t -> {
            tab = t;
            prefs.edit().putInt("saved_tab3", tab).apply();
            render();
        }), new LinearLayout.LayoutParams(-2, -2));

        if (tab == 0) {
            // 4.13 (audit: a paragraph before anything else): one short line, and only once there is something to tap
            // 6.39: no caption: a row opens, and its ⋯ has Rename (the words were the first thing on every visit)
            // The lines in this trip.
            int guides = GuideSaves.list(c).size();              // 6.40: People's guides kept with the bookmark
            if (guides > 0) {
                LinearLayout g = row();
                g.setMinimumHeight(Ui.dp(c, 56));
                android.widget.ImageView ic = new android.widget.ImageView(c);
                ic.setImageDrawable(Ui.icon(c, Ui.Icon.SAVED_ON, p.mark()));
                g.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
                LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, -2, 1f);
                gl.setMarginStart(Ui.dp(c, 12));
                g.addView(Ui.text(c, "Guides you saved · " + guides, 16, 700, p.text), gl);
                Ui.pressable(g);
                Ui.asButton(g);
                g.setClickable(true);
                g.setContentDescription("Guides you saved, " + guides + ": open them");
                g.setOnClickListener(v -> host.savedGuides());
                body.addView(g, rowParams());
            }
            if (removed != null) {
                int n = removedReminders.size();
                LinearLayout row = row();
                row.addView(Ui.text(c, "Removed " + removed.name + (n == 0 ? "" : n == 1 ? " and its reminder"
                        : " and its " + n + " reminders"), 14, false, p.muted), new LinearLayout.LayoutParams(0, -2, 1f));
                TextView undo = Ui.button(c, p, "Undo", false);
                undo.setOnClickListener(v -> undoRemove());
                row.addView(undo);
                body.addView(row, rowParams());
            }
            if (Covers.on(c)) {
                // 3.32 (owner: "generate for old ones already created"): every city without a cover, at one press
                java.util.LinkedHashMap<String, List<Line>> all = byCity(lines);
                int real = 0, drawn = 0;
                for (List<Line> g : all.values()) {
                    Line l = g.get(0);
                    if (l.city == null || l.city.isEmpty()) continue;
                    real++;
                    if (Covers.current(c, cityOf(l))) drawn++;
                }
                int unknown = 0;
                for (Line l : lines) if (l.city == null) unknown++;
                if (Covers.working.isEmpty() && (drawn < real || unknown > 0)) {   // 4.19.1: drawing is said on the cover
                    LinearLayout row = row();
                    row.addView(Ui.text(c, drawn + " of " + real + " cities have a cover"
                            + (unknown > 0 ? "; " + unknown + " shots wait for their city" : "") + ".", 14, false, p.muted),
                            new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView make = Ui.button(c, p, "Make covers", true);
                    make.setOnClickListener(v -> makeCovers());
                    row.addView(make);
                    body.addView(row, rowParams());
                }
                if (Covers.lastError != null && Covers.working.isEmpty()) note(Covers.lastError);
            }
            // 4.30 (owner: "go ahead … all recommendations"): a trip's shots live in its book; here each trip is one row that
            // opens it, and the list below holds only the shots of no trip
            // 6.36 (Ali, 6.35: Paris under "In your trips" and again under "Shots by themselves"): one heading a city; under
            // it its trips (each a row that opens its book, its shots folded under it, 6.30), then its shots of no trip
            List<TripDef> order = new ArrayList<>(trips);
            order.sort((a, b) -> Long.compare(a.start, b.start));
            java.util.LinkedHashMap<String, List<TripDef>> cityTrips = new java.util.LinkedHashMap<>();
            java.util.Map<String, List<Line>> tripShots = new java.util.HashMap<>();
            java.util.LinkedHashMap<String, Line> cityFirst = new java.util.LinkedHashMap<>();
            for (TripDef t : order) {
                List<Line> own = new ArrayList<>();
                for (Line l : lines) if (!l.todo && t.id.equals(l.trip)) own.add(l);
                if (own.isEmpty()) continue;
                own.sort((x, y) -> Long.compare(x.timeMs <= 0 ? Long.MAX_VALUE : x.timeMs, y.timeMs <= 0 ? Long.MAX_VALUE : y.timeMs));
                tripShots.put(t.id, own);
                String city = tripCityOf(own, t);
                if (city.isEmpty()) city = shownName(t.name);
                List<TripDef> g = cityTrips.get(city);
                if (g == null) cityTrips.put(city, g = new ArrayList<>());
                g.add(t);
                if (!cityFirst.containsKey(city)) cityFirst.put(city, own.get(0));
            }
            List<Line> real = new ArrayList<>();
            for (Line l : lines) if (!l.todo && l.trip == null) real.add(l);   // 4.27: to plan lives in its trip; 4.30: so do its shots
            java.util.LinkedHashMap<String, List<Line>> cities = byCity(real);
            for (java.util.Map.Entry<String, List<Line>> e : cities.entrySet())
                if (!cityFirst.containsKey(e.getKey())) cityFirst.put(e.getKey(), e.getValue().get(0));
            for (java.util.Map.Entry<String, Line> e : cityFirst.entrySet()) {
                String city = e.getKey();
                List<TripDef> ts = cityTrips.get(city);
                List<Line> loose = cities.get(city);
                int count = loose == null ? 0 : loose.size();
                if (ts != null) for (TripDef t : ts) count += tripShots.get(t.id).size();
                cityHeading(city, count == 1 ? "1 shot" : count + " shots", e.getValue());
                if (folded(city)) continue;                // 3.34: a city folds under its heading
                if (ts != null) for (TripDef t : ts) {
                    List<Line> own = tripShots.get(t.id);
                    body.addView(tripRow(t, own.size()), rowParams());
                    if (!tripOpen(t.id)) continue;
                    for (Line l : own) {
                        View sr = shotRow(l);
                        LinearLayout.LayoutParams sp = rowParams();
                        sp.setMarginStart(sp.getMarginStart() + Ui.dp(getContext(), 16));
                        body.addView(sr, sp);
                    }
                }
                if (loose == null) continue;
                if (ts != null) {
                    TextView by = Ui.text(c, loose.size() == 1 ? "Not in a trip" : "Not in a trip · " + loose.size(), 13, 600, p.muted);
                    LinearLayout.LayoutParams bl = rowParams();
                    bl.topMargin = Ui.dp(c, 12);
                    body.addView(by, bl);
                }
                for (Line l : loose) body.addView(shotRow(l), rowParams());
            }

            // No "Save the line on the map" here: Saved opens from Home, where that line is not in sight, and Save
            // on Your shot is the one way to save (audit 3.2.2: it made an "Any time" shot nobody expected).
            if (lines.isEmpty()) {
                // 6.30 (review P1-7: an empty Saved was a sentence and a file key): a picture, one line, and the key that
                // fills it
                body.addView(new Ui.EmptyArt(c, p), new LinearLayout.LayoutParams(-1, Ui.dp(c, 132)));
                TextView h = Ui.text(c, "No shots yet", 20, 700, p.text);
                h.setGravity(Gravity.CENTER);
                body.addView(h, new LinearLayout.LayoutParams(-1, -2));
                TextView w = Ui.text(c, "Plan one, and Save it on Your shot: it waits here, with its reminder.", 14, 400, p.muted);
                w.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
                wl.topMargin = Ui.dp(c, 4);
                body.addView(w, wl);
                TextView plan = Ui.button(c, p, "Plan a shot", true);
                plan.setOnClickListener(v -> host.planShot());
                // 6.34 (tablet and landscape audit: a key 700 dp wide): a key's own width on a wide window
                boolean wideKey = Ui.wide(c);
                LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(wideKey ? Ui.dp(c, 320) : -1, -2);
                pl.gravity = Gravity.CENTER_HORIZONTAL;
                pl.topMargin = Ui.dp(c, 16);
                body.addView(plan, pl);
            }
            body.addView(fileRow(true), rowParams());
            // 6.39: under the shots, not over them
            // 3.31 (owner: "I don't see the option"): covers are offered where they show, not only in Settings
            if (!lines.isEmpty() && !Covers.on(c)) {
                // 5.22: one quiet line, not a boxed row with a key; a tap asks for covers as the key did
                Ui.Note n = Ui.note(c, p, Ui.Icon.PHOTO, "City covers: a skyline over each city, drawn by Claude ›");
                n.setOnClickListener(v -> Covers.askKey(c, p, this::render));
                n.setContentDescription("City covers: add a skyline over each city, drawn by Claude");
                body.addView(n, rowParams());
            }

            return;
        }
        // 4.19: every trip on a shelf, each its own booklet; a tap opens it as a book
        renderShelf();
    }

    /** 4.19: is a trip open as a book (its own page), or is the shelf shown? Kept, so a shot opened from it comes back to it. */
    private boolean reading;

    /** The shelf (4.19): every trip as its own booklet cover, soonest first, then New trip. */
    private void renderShelf() {
        Context c = getContext();
        if (trips.isEmpty()) {
            note("No trip yet. Make one, or let the Trip planner make one.");
        }
        List<TripDef> order = new ArrayList<>(trips);
        order.sort((a, b) -> Long.compare(a.start, b.start));
        // 5.1.4: on a tablet on its side the covers stand two to a row, as booklets on a shelf
        int per = grid() ? 2 : 1;
        LinearLayout shelfRow = null;
        for (int i = 0; i < order.size(); i++) {
            TripDef t = order.get(i);
            View v = cover(t, shotsIn(t));
            v.setOnClickListener(x -> openBook(t, x));
            if (per == 1) {
                body.addView(v);
                continue;
            }
            if (i % per == 0) {
                shelfRow = new LinearLayout(c);
                shelfRow.setBaselineAligned(false);
                body.addView(shelfRow, rowParams());
            }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % per != 0) l.setMarginStart(Ui.dp(c, 16));
            shelfRow.addView(v, l);
        }
        if (shelfRow != null && order.size() % per != 0) {          // an odd last cover keeps its width
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, 1, per - order.size() % per);
            l.setMarginStart(Ui.dp(c, 16));
            shelfRow.addView(new View(c), l);
        }
        TextView add = Ui.button(c, p, "New trip…", false);
        add.setContentDescription("Make a new trip");
        add.setOnClickListener(v -> askName(null));
        LinearLayout.LayoutParams al = rowParams();
        if (Ui.wide(c)) al.width = Ui.dp(c, 320);       // 6.34: a key's own width, not the shelf's
        body.addView(add, al);
    }

    private int shotsIn(TripDef t) {
        int n = 0;
        // 4.28.4: as the book shows them: its own shots on its days (past ones faded), and its lines saved with no time
        for (Line l : lines) if (holds(t, l) && (l.timeMs == 0 || onDays(t, l))) n++;
        return n;
    }

    /** Opens a trip as a book: the cover swings open on its left edge, then the trip's page turns in. */
    private void openBook(TripDef t, View coverView) {
        Runnable open = () -> {
            reading = true;
            prefs.edit().putBoolean("trip_reading", true).apply();
            cur = t;
            startDay = t.start;
            days = t.days;
            changed();
            scroll.scrollTo(0, 0);
            View turn = spread ? rightScroll : body;   // 5.1.1: wide, the right page turns in from the fold
            if (motion()) {
                turn.setPivotX(0);
                turn.setPivotY(turn.getHeight() / 3f);
                turn.setCameraDistance(9000 * getResources().getDisplayMetrics().density);
                turn.setRotationY(28);
                turn.setAlpha(0f);
                turn.animate().rotationY(0).alpha(1f).setDuration(320)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            }
        };
        if (!motion() || coverView == null) {
            open.run();
            return;
        }
        coverView.setPivotX(0);
        coverView.setPivotY(coverView.getHeight() / 2f);
        coverView.setCameraDistance(9000 * getResources().getDisplayMetrics().density);
        coverView.animate().rotationY(-85).alpha(0.4f).setDuration(300)
                .setInterpolator(new android.view.animation.AccelerateInterpolator()).withEndAction(open).start();
    }

    /** Back on an open trip closes the book onto the shelf; false when the shelf is already shown. */
    boolean back() {
        if (tab != 1 || !reading) return false;
        reading = false;
        prefs.edit().putBoolean("trip_reading", false).apply();
        render();
        scroll.scrollTo(0, 0);
        if (motion()) {
            body.setPivotX(getWidth());
            body.setCameraDistance(9000 * getResources().getDisplayMetrics().density);
            body.setRotationY(-20);
            body.setAlpha(0f);
            body.animate().rotationY(0).alpha(1f).setDuration(280).start();
        }
        return true;
    }

    private boolean motion() {
        return android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    /**
     * The Trip tab as a picture guide (4.17): the trip's name (a tap picks another or makes a new one), its days and how many
     * shots under it, Share and the trip's own keys beside it; Change the plan (the AI planner again, on these days); each
     * city's map of the places to stand; then every day of the trip with its shots as cards, each the landmark's photo with
     * its number, time and side of the day, the landmark and the bell. A day with no shot says so in one line.
     */
    private void renderGuide() {
        Context c = getContext();
        List<Line> mine = tripLines();
        int n = mine.size();
        // 4.19: the open book's head: Back to the shelf, the trip's name and days, Share and the trip's keys; the city's
        // skyline as its banner when Saved has drawn one
        bookHead(mine, n);
        // Re-plan: the AI planner again, on this trip's city and days; saving replaces the trip's shots
        String city = tripCity(mine);
        TextView replan = Ui.button(c, p, n == 0 ? "Plan it with the Trip planner" : "Change the plan", false);
        replan.setContentDescription(n == 0 ? "Plan this trip with the Trip planner"
                : "Change the plan: the Trip planner on this trip's days; saving replaces its shots");
        replan.setOnClickListener(v -> host.replan(cur, city));
        body.addView(replan, rowParams());

        if (lines.isEmpty() || n == 0) {
            note("No shot on these days yet: plan them, or save a shot from any tool.");
            todoSection();
            return;
        }
        if (moments == null) {
            note("Working it out…");
            return;
        }
        // every moment in time order, as the phone's calendar reads its days
        java.util.Map<Moment, Integer> keys = new java.util.HashMap<>();
        for (Moment m : moments) keys.put(m, dateKey(m.hit.timeMs, zone(m.line)));
        List<Moment> order = new ArrayList<>(moments);
        order.sort((x, y) -> {
            int k = Integer.compare(keys.get(x), keys.get(y));
            return k != 0 ? k : Long.compare(x.hit.timeMs, y.hit.timeMs);
        });
        // the places to stand, numbered in the order of the days; each city its own map (4.6)
        List<TripMap.Stop> all = stops(order);
        java.util.LinkedHashMap<String, List<Moment>> byCityMoments = new java.util.LinkedHashMap<>();
        for (Moment m : order) {
            List<Moment> g = byCityMoments.get(cityOf(m.line));
            if (g == null) byCityMoments.put(cityOf(m.line), g = new ArrayList<>());
            g.add(m);
        }
        for (java.util.Map.Entry<String, List<Moment>> e : byCityMoments.entrySet()) {
            if (byCityMoments.size() > 1) section(e.getKey());
            List<TripMap.Stop> here = new ArrayList<>();
            for (Moment m : e.getValue()) {
                TripMap.Stop st = stopFor(all, m.line);
                if (st != null && !here.contains(st)) here.add(st);
            }
            showMap(here, e.getValue(), false);
        }
        // the days, each with its shots as cards; a day with none says so (5.1.1: wide, on the right page)
        if (spread) body = rightCol;
        java.util.Set<Moment> shown = new java.util.HashSet<>();
        // 5.22: days in a row with no shot are one line ("Days 4 to 14 · Dec 10 to 20", Free days), not a row each
        for (int d = 0; d < days; d++) {
            int key = dateKey(startDay + d * 86_400_000L + 12 * 3_600_000L, TimeZone.getDefault());
            boolean any = false;
            for (Moment m : order) if (keys.get(m) == key) { any = true; break; }
            if (!any) {
                int e = d;
                while (e + 1 < days) {
                    int k2 = dateKey(startDay + (e + 1) * 86_400_000L + 12 * 3_600_000L, TimeZone.getDefault());
                    boolean has = false;
                    for (Moment m : order) if (keys.get(m) == k2) { has = true; break; }
                    if (has) break;
                    e++;
                }
                long first = phoneNoon(key);
                if (e == d) dayHeading("Day " + (d + 1) + " · " + Fmt.day(c, first, TimeZone.getDefault()));
                else {
                    long last = phoneNoon(dateKey(startDay + e * 86_400_000L + 12 * 3_600_000L, TimeZone.getDefault()));
                    dayHeading("Days " + (d + 1) + " to " + (e + 1) + " · " + Fmt.days(c, first, last, TimeZone.getDefault()));
                }
                TextView free = Ui.text(c, e == d ? "Free day" : "No shots planned", 13.5f, 400, p.muted);
                LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
                fl.topMargin = Ui.dp(c, 4);
                body.addView(free, fl);
                d = e;
                continue;
            }
            dayHeading("Day " + (d + 1) + " · " + Fmt.day(c, phoneNoon(key), TimeZone.getDefault()));
            for (Moment m : order) {
                if (keys.get(m) != key) continue;
                body.addView(guideCard(m, stopFor(all, m.line)), rowParams());
                shown.add(m);
            }
        }
        for (Moment m : order) if (!shown.contains(m)) body.addView(guideCard(m, stopFor(all, m.line)), rowParams());
        todoSection();
    }

    /**
     * 4.27 (owner: "save the monument even if no spots were identified, for manual planning and saving the shot, so it
     * updates the plan based on the shot time"): the landmarks the planner could not place, each with Plan it (Find the
     * spot on it, the shot saved there takes this place and its day) and Remove.
     */
    private void todoSection() {
        if (cur == null) return;
        Context c = getContext();
        List<Line> todo = new ArrayList<>();
        for (Line l : lines) if (l.todo && cur.id.equals(l.trip)) todo.add(l);
        if (todo.isEmpty()) return;
        dayHeading("To plan");
        for (Line l : todo) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10));
            row.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            String name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name;
            words.addView(Ui.text(c, name, 16, 700, p.text));
            // 4.27.1: what it asked for and why no spot was found ("Sunset · on top · a building hides it…")
            android.content.SharedPreferences pr = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
            Planner.Idea idea = Planner.kept(pr.getString("plan_idea_" + l.id, null));
            String whyWords = pr.getString("todo_why_" + l.id, "");
            String sub = (idea != null ? Planner.intent(idea) : "No spot found yet")
                    + (whyWords.isEmpty() ? ": plan it by hand" : " · " + whyWords);
            TextView why = Ui.text(c, sub, 12.5f, 400, p.muted);
            why.setSingleLine(true);
            why.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(why);
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView go = Ui.smallButton(c, p, "Plan it");
            go.setContentDescription("Plan " + name + " by hand");
            go.setOnClickListener(v -> host.planTodo(l));
            row.addView(go);
            Ui.IconButton rm = new Ui.IconButton(c, p, Ui.Icon.TRASH, "Remove " + name + " from the trip").small();
            rm.setOnClickListener(v -> {
                lines.remove(l);
                save();
                render();
            });
            row.addView(rm);
            body.addView(row, rowParams());
        }
    }

    /** The city a trip's shots are in (the first one named), else the trip's own name up to its first comma. */
    private String tripCity(List<Line> mine) {
        for (Line l : mine) if (l.city != null && !l.city.isEmpty()) return l.city;
        int comma = cur.name.indexOf(',');
        return comma > 0 ? cur.name.substring(0, comma) : "";
    }

    /** A day's page (4.18): its name over a thin rule, as a booklet's page. */
    private void dayHeading(String s) {
        Context c = getContext();
        TextView t = Ui.text(c, s, 16, 700, p.text);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(c, 24);
        body.addView(t, l);
        View rule = new View(c);
        rule.setBackgroundColor(p.text);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1.5f)));
        rl.topMargin = Ui.dp(c, 6);
        body.addView(rule, rl);
    }

    /** The trip's own keys: its days, its name (and Delete there), a new trip. */
    private void tripMenu() {
        Line coverOf = null;
        for (Line l : lines) if (holds(cur, l) && l.city != null && !l.city.isEmpty()) { coverOf = l; break; }
        final Line cl = coverOf;
        boolean redraw = cl != null && Covers.canRedraw(getContext());
        PickSheet.open((android.app.Activity) getContext(), p, shownName(cur.name),
                redraw ? new String[]{"Change the days", "Rename or delete", "Redraw the cover"}
                        : new String[]{"Change the days", "Rename or delete"}, null, -1, i -> {
                    if (i == 0) pickDates();
                    else if (i == 1) askName(cur);
                    else redrawCover(cl);
                });
    }

    /**
     * 5.2.1 (owner: "make the user able to recreate the cover"): draws the city's cover again with Claude (about a minute
     * and 2 US cents); asks for the key first when there is none; says so with no network. Only when
     * {@link Covers#canRedraw} (later: the admin).
     */
    private void redrawCover(Line l) {
        Context c = getContext();
        if (l == null || l.city == null || l.city.isEmpty()) return;
        if (!Covers.on(c)) {
            Covers.askKey(c, p, () -> redrawCover(l));
            return;
        }
        if (!Covers.online(c)) {
            host.say("No network: the cover of " + l.city + " can be drawn again once online.");
            return;
        }
        if (Covers.working.contains(l.city)) {
            host.say("Claude is already drawing the cover of " + l.city + ".");
            return;
        }
        Covers.lastError = null;
        Covers.redo(c, l.city, l.subLat, l.subLon, true, b -> {
            if (b == null && Covers.lastError != null) host.say(Covers.lastError);
            renderSoon();
        });
        host.say("Claude is drawing the cover of " + l.city + " again (about a minute).");
        render();
    }

    /**
     * 4.18: the trip's cover, as a pocket map's booklet. 5.2.0 (owner, the shelf: "the corner is not correct, the buildings
     * are a lot … reserve places for the texts"): the disc is a quarter of a circle in the card's own top corner (the sun,
     * the moon, or both taking turns every 3 seconds); the city's skyline (its few main landmarks, {@link Covers#design})
     * stands on the ruled line in the right part only; the left part is kept for the words: the trip's name on one line,
     * its days on the next, then how many sun and moon shots. "Trip guide" is said on the picture shared out only. The
     * card is no taller than 184 dp, so on its side it stays a card. A long press renames or deletes it.
     */
    private View cover(TripDef t, int shots) {
        Context c = getContext();
        final int ink = 0xFF1C1B19, soft = 0xFF5E5B55;
        List<Line> mine = new ArrayList<>();
        long end = t.start + t.days * 86_400_000L;
        int sun = 0, moon = 0;
        Line where = null;
        for (Line l : lines) {
            if (!holds(t, l)) continue;
            if (l.timeMs > 0) mine.add(l);
            if (l.timeMs == 0 || onDays(t, l)) {
                if (l.moon) moon++;
                else sun++;
            }
            if (where == null && l.city != null && !l.city.isEmpty()) where = l;
        }
        String city = tripCityOf(mine, t);
        Covers.Design design = city.isEmpty() ? null : Covers.design(c, city);
        if (design == null && where != null && !Covers.current(c, where.city))       // drawn by the new prompt, once
            Covers.make(c, where.city, where.subLat, where.subLon, Covers.online(c), b -> renderSoon());
        final boolean both = sun > 0 && moon > 0, moonOnly = moon > 0 && sun == 0;
        final int maxH = Ui.dp(c, 184), minH = Ui.dp(c, 148);
        LinearLayout words = new LinearLayout(c);
        FrameLayout box = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                int ht = Math.max(minH, Math.min(maxH, Math.round(width * 0.5f)));
                words.getLayoutParams().width = Math.round(width * CoverArt.WORDS);   // never under the skyline or the disc
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(ht, MeasureSpec.EXACTLY));
            }
        };
        box.setBackground(Ui.shape(c, Covers.PAPER, 0xFFD3D0C9, 14, false));
        box.setClipToOutline(true);
        box.setElevation(Ui.dp(c, 2));
        CoverArt art = new CoverArt(c, design, both, moonOnly, motion());
        art.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(art, new FrameLayout.LayoutParams(-1, -1));

        // the words' own place: the left part of the card, above the ruled line
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(Ui.dp(c, 18), Ui.dp(c, 16), Ui.dp(c, 8), 0);
        String name = t.name.replaceAll(",?\\s+\\p{L}+ \\d+( to (\\p{L}+ )?\\d+)?$", "").trim();
        if (name.isEmpty()) name = t.name;
        TextView title = Ui.text(c, name, 22, 700, ink);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT >= 26)
            title.setAutoSizeTextTypeUniformWithConfiguration(15, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        words.addView(title, new LinearLayout.LayoutParams(-1, Ui.dp(c, 32)));
        TextView dates = Ui.text(c, dateRange(t.start, t.days) + " · " + (t.days == 1 ? "1 day" : t.days + " days"),
                13, 500, soft);
        dates.setSingleLine(true);
        dates.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
        dl.topMargin = Ui.dp(c, 2);
        words.addView(dates, dl);
        TextView count = Ui.text(c, "", 13, 600, soft);
        count.setSingleLine(true);
        count.setEllipsize(android.text.TextUtils.TruncateAt.END);
        count.setText(shotCount(sun, moon));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(c, 4);
        words.addView(count, cl);
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.START);
        box.addView(words, wl);
        box.setClickable(true);
        Ui.pressable(box);
        box.setContentDescription("Open the trip " + shownName(t.name) + ", " + dateRange(t.start, t.days) + ", "
                + shotCount(sun, moon));
        // 5.2.1: press and hold: Rename or delete, and Redraw the cover (Covers.canRedraw)
        final Line coverOf = where;
        box.setOnLongClickListener(v -> {
            cur = t;
            startDay = t.start;
            days = t.days;
            if (coverOf == null || !Covers.canRedraw(c)) {
                askName(t);
                return true;
            }
            PickSheet.open((android.app.Activity) c, p, t.name, new String[]{"Rename or delete", "Redraw the cover"}, null,
                    -1, i -> {
                        if (i == 0) askName(t);
                        else redrawCover(coverOf);
                    });
            return true;
        });
        if (where != null && Covers.working.contains(where.city)) {     // while Claude draws it, said small in its corner
            TextView drawing = Ui.text(c, "Drawing the cover…", 11, 500, soft);
            FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            gl.setMargins(Ui.dp(c, 18), 0, 0, Ui.dp(c, 6));
            box.addView(drawing, gl);
        }
        LinearLayout.LayoutParams bl = rowParams();
        bl.topMargin = Ui.dp(c, 14);
        box.setLayoutParams(bl);
        return box;
    }

    /** "5 sun · 3 moon shots", the body's words in its colour (as Saved's rows, 3.10); "No shots yet". */
    static CharSequence shotCount(int sun, int moon) {
        if (sun + moon == 0) return "No shots yet";
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        if (sun > 0) {
            int at = b.length();
            b.append(String.valueOf(sun)).append(" sun");
            b.setSpan(new android.text.style.ForegroundColorSpan(CoverArt.SUN_INK), at, b.length(), 0);
        }
        if (moon > 0) {
            if (b.length() > 0) b.append(" · ");
            int at = b.length();
            b.append(String.valueOf(moon)).append(" moon");
            b.setSpan(new android.text.style.ForegroundColorSpan(CoverArt.MOON_INK), at, b.length(), 0);
        }
        b.append(sun + moon == 1 ? " shot" : " shots");
        return b;
    }

    /**
     * The drawing of a trip's cover (5.2.0): the quarter disc in the top corner, the skyline in the right part on the
     * ruled line. With sun and moon shots both, the disc turns from one to the other every 3 seconds, the new body
     * sweeping round the corner like a hand round a dial (at once with animations off).
     */
    static final class CoverArt extends View {
        static final float WORDS = 0.56f;               // the left part kept for the words
        static final int SUN_INK = 0xFFC4520F, MOON_INK = 0xFF5747CC;
        private static final int MOON = 0xFF7A68D8, MOON_DARK = 0xFF6A58C6;
        private final Covers.Design design;
        private final boolean both, motion;
        private boolean showMoon;
        float words = WORDS;                             // 5.2.2: the share kept for the words (a city's banner keeps less)
        private float sweep = -1;                        // 0 to 1 while the other body sweeps in; -1 at rest
        private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path wedge = new android.graphics.Path();
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private android.animation.ValueAnimator anim;
        private final Runnable turn = new Runnable() {
            @Override public void run() {
                if (!isAttachedToWindow()) return;
                if (!motion) {
                    showMoon = !showMoon;
                    invalidate();
                } else {
                    anim = android.animation.ValueAnimator.ofFloat(0f, 1f).setDuration(700);
                    anim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
                    anim.addUpdateListener(a -> {
                        sweep = (float) a.getAnimatedValue();
                        invalidate();
                    });
                    anim.addListener(new android.animation.AnimatorListenerAdapter() {
                        @Override public void onAnimationEnd(android.animation.Animator a) {
                            showMoon = !showMoon;
                            sweep = -1;
                            invalidate();
                        }
                    });
                    anim.start();
                }
                postDelayed(this, 3000);
            }
        };

        CoverArt(Context c, Covers.Design design, boolean both, boolean moonOnly, boolean motion) {
            super(c);
            this.design = design;
            this.both = both;
            this.motion = motion;
            this.showMoon = moonOnly;
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (both) postDelayed(turn, 3000);
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(turn);
            if (anim != null) anim.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(android.graphics.Canvas cv) {
            int w = getWidth(), h = getHeight();
            float r = h * 0.62f;
            body(cv, w, r, showMoon);
            if (sweep >= 0) {                            // the other body sweeps round the corner
                oval.set(w - r, -r, w + r, r);
                wedge.reset();
                wedge.moveTo(w, 0);
                wedge.arcTo(oval, 90, 90 * sweep);
                wedge.close();
                cv.save();
                cv.clipPath(wedge);
                body(cv, w, r, !showMoon);
                cv.restore();
            }
            float base = h * 0.84f, tall = h * 0.66f;
            float left = w * (words + 0.02f), right = w * 0.97f;
            if (design != null) Covers.skyline(cv, design, left, right, base, tall, w * 0.055f, w);
            else {
                pt.setColor(Covers.LINE);
                cv.drawRect(w * 0.055f, base, w, base + Math.max(2, h / 160f), pt);
            }
        }

        /** The sun (orange) or the moon (violet, with a few soft craters) as a disc round the top corner. */
        private void body(android.graphics.Canvas cv, int w, float r, boolean moon) {
            pt.setShader(null);
            pt.setColor(moon ? MOON : Covers.DISC);
            cv.drawCircle(w, 0, r, pt);
            if (!moon) return;
            pt.setColor(MOON_DARK);
            cv.drawCircle(w - r * 0.62f, r * 0.30f, r * 0.11f, pt);
            cv.drawCircle(w - r * 0.36f, r * 0.62f, r * 0.08f, pt);
            cv.drawCircle(w - r * 0.80f, r * 0.12f, r * 0.05f, pt);
            cv.drawCircle(w - r * 0.20f, r * 0.30f, r * 0.06f, pt);
        }
    }

    /** The open book's head (4.19): Back to the shelf, the trip's name and its days, Share and ⋯; the skyline under it. */
    private void bookHead(List<Line> mine, int shots) {
        Context c = getContext();
        String city = tripCity(mine);
        Covers.Design design = city.isEmpty() ? null : Covers.design(c, city);           // 5.2.2: drawn at its own size
        android.graphics.Bitmap sky = city.isEmpty() || design != null ? null : Covers.cached(c, city);
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back to your trips");
        back.setOnClickListener(v -> back());
        head.addView(back);
        // 4.27.3 (owner, the Seville book: "title is not inline"): with the city's skyline drawn, the trip's name and days sit
        // inside the cover, in the paper left of the skyline, as on Saved's city covers; else beside Back, as before
        boolean inCover = sky != null || design != null;
        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        int ink = inCover ? 0xFF22211F : p.text, soft = inCover ? 0xFF3C3B38 : p.muted;
        TextView title = Ui.text(c, shownName(cur.name), inCover ? 19 : 22, 700, ink);
        title.setMaxLines(2);
        title.setLineSpacing(0, 1.0f);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (inCover && android.os.Build.VERSION.SDK_INT >= 26)
            title.setAutoSizeTextTypeUniformWithConfiguration(13, 19, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        names.addView(title);
        TextView dates = Ui.text(c, dateRange(startDay, days) + " · " + (days == 1 ? "1 day" : days + " days")
                + (shots == 0 ? "" : " · " + (shots == 1 ? "1\u00A0shot" : shots + "\u00A0shots")), inCover ? 12 : 13, 500, soft);
        if (inCover) {                                   // one line inside the cover: the days, then the count if it fits
            dates.setSingleLine(true);
            dates.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        dates.setClickable(true);
        dates.setContentDescription("The trip's days: " + dateRange(startDay, days) + ". Change them");
        dates.setOnClickListener(v -> pickDates());
        names.addView(dates);
        boolean under = !inCover && spread;            // 5.1.1: the booklet's left page is narrow: the name under the keys
        if (inCover || under) head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        else {
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
            nl.setMarginStart(Ui.dp(c, 12));
            head.addView(names, nl);
        }
        if (shots > 0) {
            Ui.IconButton share = new Ui.IconButton(c, p, Ui.Icon.SHARE, "Share the trip").small();
            share.setOnClickListener(v -> PickSheet.open((android.app.Activity) c, p, "Share " + shownName(cur.name),
                    new String[]{"Share as a picture", "Send as a file (works offline)", host.publishTripLabel(cur)}, null,
                    new Ui.Icon[]{Ui.Icon.PHOTO, Ui.Icon.FILE, Ui.Icon.GLOBE}, null, -1, i -> {
                        if (i == 0) host.shareTrip(tripLines(), cur.name, dateRange(startDay, days));
                        else if (i == 1) host.sendShots(tripLines());
                        else host.publishTrip(cur, tripLines(), dateRange(startDay, days));
                    }));
            head.addView(share);
        }
        Ui.IconButton more = new Ui.IconButton(c, p, Ui.Icon.MORE, "The trip: its days, its name, a new trip").small();
        more.setOnClickListener(v -> tripMenu());
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
        ml.setMarginStart(Ui.dp(c, 6));
        head.addView(more, ml);
        LinearLayout.LayoutParams hl = rowParams();
        hl.topMargin = Ui.dp(c, 8);
        body.addView(head, hl);
        if (under) {
            title.setTextSize(24);
            LinearLayout.LayoutParams nl = rowParams();
            nl.topMargin = Ui.dp(c, 10);
            body.addView(names, nl);
        }
        if (inCover) {
            FrameLayout cover = new FrameLayout(c);
            cover.setBackground(Ui.shape(c, Covers.PAPER, 0, 14, false));
            cover.setClipToOutline(true);
            int pad = Ui.dp(c, 14);
            names.setPadding(Ui.dp(c, 16), pad, Ui.dp(c, 4), pad);
            int bw = innerW() - Ui.dp(c, 32);
            if (design != null) {                        // the trip's own disc (sun, moon or both turning), the skyline
                boolean sun = hasSun(mine), moon = false;
                for (Line l : mine) moon |= l.moon;
                CoverArt art = new CoverArt(c, design, sun && moon, moon && !sun, motion());
                art.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                cover.addView(art, new FrameLayout.LayoutParams(-1, -1));
                cover.setElevation(Ui.dp(c, 2));
                int ch = Math.max(Ui.dp(c, 120), Math.min(Ui.dp(c, 184), Math.round(bw * 0.4f)));
                art.getLayoutParams().height = ch;
                names.setMinimumHeight(ch);
            } else {
                android.widget.ImageView img = new android.widget.ImageView(c);
                img.setImageBitmap(sky);
                img.setAdjustViewBounds(true);
                img.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
                img.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                cover.addView(img, new FrameLayout.LayoutParams(-1, -2));
            }
            cover.addView(names, new FrameLayout.LayoutParams((int) (bw * 0.56f), -2));   // the paper left of the skyline
            body.addView(cover, rowParams());
        }
    }

    private String tripCityOf(List<Line> mine, TripDef t) {
        for (Line l : mine) if (l.city != null && !l.city.isEmpty()) return l.city;
        int comma = t.name.indexOf(',');
        return comma > 0 ? t.name.substring(0, comma) : "";
    }

    private static boolean hasSun(List<Line> mine) {
        for (Line l : mine) if (!l.moon) return true;
        return false;
    }

    /**
     * One shot of the guide as a handheld readout (4.18): the landmark's photo on the left (its number over it), and on
     * the right the time in large figures, the side of the day in the body's colour, a rule, then the landmark, the
     * distance and the height, with the bell. Readout's graphite in that design, paper in Pocket map. A tap opens Your shot.
     */
    private View guideCard(Moment m, TripMap.Stop stop) {
        Context c = getContext();
        boolean ro = p.readoutLike();
        int bg = ro ? p.readout : p.panel, ink = ro ? p.readoutText : p.text, soft = ro ? p.readoutMuted : p.muted;
        int bodyColour = m.moon ? p.violet : p.amber;
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBackground(Ui.shape(c, bg, ro ? 0 : p.line, 18, false));
        card.setClipToOutline(true);
        card.setMinimumHeight(Ui.dp(c, 150));
        String subject = m.line.subjectName != null && !m.line.subjectName.isEmpty() ? m.line.subjectName : m.line.name;

        FrameLayout left = new FrameLayout(c);
        left.setBackgroundColor(ro ? p.readoutLine : p.raised);
        android.widget.ImageView img = new android.widget.ImageView(c);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        img.setContentDescription("Photo of " + subject);
        left.addView(img, new FrameLayout.LayoutParams(-1, -1));
        if (stop != null) {
            TextView num = Ui.text(c, String.valueOf(stop.number), 13, 700, Ui.onBody(p, m.moon));
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.shape(c, bodyColour, 0, 99, false));
            num.setContentDescription("Place " + stop.number);
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28), Gravity.TOP | Gravity.START);
            nl.setMargins(Ui.dp(c, 8), Ui.dp(c, 8), 0, 0);
            left.addView(num, nl);
        }
        card.addView(left, new LinearLayout.LayoutParams(0, -1, 0.9f));
        // 5.22: until (or unless) a photo comes, the moment drawn: its sky, the body at its height (FeedMedia.Poster)
        img.setImageDrawable(new FeedMedia.Poster(c, m.line, cityOf(m.line)));
        loadPhoto(img, subject, m.line);
        // 5.25 (owner: "request new photos for the attractions when I long press their photos"): hold for another
        if (subject != null && !subject.trim().isEmpty() && Landmarks.enabled) {
            left.setOnClickListener(v -> card.performClick());
            left.setOnLongClickListener(v -> {
                Landmarks.offerAnother((android.app.Activity) c, p, subject, null, cityOf(m.line), m.line.subLat,
                        m.line.subLon, false, host::say, ph -> img.setImageBitmap(ph.bitmap));
                return true;
            });
        }

        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 10));
        TextView time = Ui.text(c, time(m), 26, 700, ink);
        time.setSingleLine(true);
        Ui.figures(c, time, 500);
        right.addView(Ui.withMark(c, p, time, m.hit.alt, m.moon));
        boolean past = m.hit.timeMs < System.currentTimeMillis();
        double dist = Astro.distance(m.line.youLat, m.line.youLon, m.line.subLat, m.line.subLon);
        // 4.30: the same words as Your shot and a plan's card (Fmt.shotLine)
        TextView side = Ui.text(c, Fmt.shotLine(m.moon, rising(m), m.hit.alt, m.hit.lit, dist, "") + (past ? " · past" : ""),
                13.5f, 700, bodyColour);
        side.setMaxLines(2);
        side.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(side);
        if (past) card.setAlpha(0.55f);
        View rule = new View(c);
        rule.setBackgroundColor(ro ? p.readoutLine : p.line);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1)));
        rl.topMargin = Ui.dp(c, 8);
        rl.bottomMargin = Ui.dp(c, 8);
        right.addView(rule, rl);
        TextView what = Ui.text(c, subject, 14.5f, 700, ink);
        what.setMaxLines(2);
        what.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(what);
        TextView where = Ui.text(c, (m.moon ? "Moon " : "Sun ") + m.line.whereAt(), 12.5f, 400, soft);
        where.setSingleLine(true);
        right.addView(where);
        // 4.22 (owner: "live weather forecast in the trip plan"): the sky at the shot's hour
        Ui.Note sky = Weather.note(c, p, m.line.subLat, m.line.subLon, m.hit.timeMs, zone(m.line), m.moon, soft);
        LinearLayout.LayoutParams skl = new LinearLayout.LayoutParams(-1, -2);
        skl.topMargin = Ui.dp(c, 3);
        // 6.40: a shot that is over has no forecast: it waits for its photo (the card opens Your shot, which asks for it)
        if (AfterShoot.asks(c, m.line, System.currentTimeMillis()))
            right.addView(Ui.text(c, "Add your photo", 14, 700, Ui.readable(p.accent)), skl);
        else right.addView(sky, skl);
        String key = Reminders.key(m.line.id, m.moon, m.hit.timeMs);
        boolean on = Reminders.has(c, key);
        String said = (m.moon ? "Moon " : "Sun ") + m.line.where();
        Ui.IconButton bell = new Ui.IconButton(c, p, on ? Ui.Icon.BELL_ON : Ui.Icon.BELL,
                on ? "Reminder set. Press to take it off" : "Remind me 30 minutes before").small();
        bell.setOnClickListener(v -> host.toggleReminder(new Reminders.Item(key, m.hit.timeMs,
                said + " at " + time(m), detail(m)), m.line, this::render));
        // 4.21 (owner: "edit each shot, for example being unrealistic, and save in the same trip"): Edit beside the bell
        LinearLayout keys = new LinearLayout(c);
        keys.setGravity(Gravity.END);
        if (m.line.timeMs > 0 && cur != null) {
            Ui.IconButton edit = new Ui.IconButton(c, p, Ui.Icon.EDIT, "Edit " + subject).small();
            edit.setOnClickListener(v -> {
                prefs.edit().putString("plan_edit_shot", m.line.id).apply();
                host.replan(cur, m.line.city);
            });
            keys.addView(edit);
        }
        // 4.30: a trip's shots live in its book only, so they are removed here; 5.0: at once, with Undo in the bar
        Ui.IconButton rm = new Ui.IconButton(c, p, Ui.Icon.TRASH, "Remove " + m.line.name).small();
        rm.setOnClickListener(v -> {
            remove(m.line);
            host.sayUndo("Removed " + m.line.name + ".", this::undoRemove, null);
        });
        keys.addView(rm);
        keys.addView(bell);
        LinearLayout.LayoutParams bel = new LinearLayout.LayoutParams(-2, -2);
        bel.gravity = Gravity.END;
        right.addView(keys, bel);
        card.addView(right, new LinearLayout.LayoutParams(0, -2, 1.1f));

        card.setClickable(true);
        Ui.pressable(card);
        card.setContentDescription(subject + ", " + side(m) + " at " + time(m) + ". Opens the shot");
        card.setOnClickListener(v -> openMoment(m));
        right.setOnClickListener(v -> openMoment(m));
        // 5.26 (owner: "this paragraph is important to show … it should be maintained after the plan is fixed, to be shown
        // in the guide"): the picture Claude had in mind, in full, across the card's foot
        String about = about(c, m.line);
        if (about.isEmpty()) return card;
        LinearLayout shell = new LinearLayout(c);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(card.getBackground());
        shell.setClipToOutline(true);
        card.setBackground(null);
        card.setClipToOutline(false);
        shell.addView(card, new LinearLayout.LayoutParams(-1, -2));
        TextView words = Ui.text(c, about, 14, 400, ink);
        words.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 12));
        words.setLineSpacing(Ui.dp(c, 2), 1f);
        View hair = new View(c);
        hair.setBackgroundColor(ro ? p.readoutLine : p.line);
        shell.addView(hair, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
        shell.addView(words, new LinearLayout.LayoutParams(-1, -2));
        words.setOnClickListener(v -> openMoment(m));
        if (past) {
            card.setAlpha(1f);
            shell.setAlpha(0.55f);
        }
        return shell;
    }

    /** 5.26: the words the AI planner gave a shot (the picture it had in mind), kept with its idea; "" when none. */
    static String about(Context c, Line l) {
        if (l == null || l.id == null) return "";
        Planner.Idea idea = Planner.kept(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("plan_idea_" + l.id, null));
        return idea == null || idea.why == null ? "" : idea.why.trim();
    }

    /** The landmark's photo into its place: from the phone, or found online (4.11's photos); none leaves the plain panel. */
    private void loadPhoto(android.widget.ImageView img, String name, Line l) {
        Context c = getContext();
        android.graphics.Bitmap kept = Landmarks.kept(c, name, l.subLat, l.subLon);
        if (kept != null) {
            img.setImageBitmap(kept);
            return;
        }
        if (!Landmarks.enabled) return;
        Planner.Idea i = new Planner.Idea();
        i.name = name;
        i.lat = l.subLat;
        i.lon = l.subLon;
        Landmarks.get(c, i, cityOf(l), ph -> { if (ph != null) img.setImageBitmap(ph.bitmap); });
    }

    /**
     * 4.17.1 (owner: "when I open the shot I don't want to jump to the viewfinder, but show me more about the shot,
     * specially map location"): a shot opens Your shot (the map with where you stand, the subject and the line; the
     * moment, its keys and the picture); the viewfinder is one tap from there. A line saved with no time still opens
     * the viewfinder at the moment picked, since it has no Your shot of its own for that day.
     */
    private void openMoment(Moment m) {
        if (m.line.timeMs > 0 && Math.abs(m.line.timeMs - m.hit.timeMs) < 60_000L) host.openShot(m.line);
        else host.showMoment(m.line, m.hit.timeMs, m.moon);
    }

    /** Sunset, Sunrise (or the moon's) when low, else going down or up: the side of the day by the height (3.25, B-11). */
    private String side(Moment m) { return Fmt.side(m.moon, rising(m), m.hit.alt); }

    private static boolean rising(Moment m) {
        double[] later = m.moon ? Astro.moon(m.hit.timeMs + 600_000L, m.line.youLat, m.line.youLon)
                : Astro.sun(m.hit.timeMs + 600_000L, m.line.youLat, m.line.youLon);
        return later[1] > m.hit.alt;
    }


    private void caption(String s) {
        TextView t = Ui.text(getContext(), s, 13.5f, false, p.muted);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), 12);
        body.addView(t, l);
    }

    /** Opens on a tab: 0 Shots, 1 Trip. */
    void showTab(int t) {
        tab = t;
        render();
    }

    /** One shot: its name, when (or any time), the bell, and remove. */
    /**
     * Sun and moon told apart at a glance (owner, 3.10: "color code"): the body's drawn glyph in its colour at the row's
     * start, and "Sun" / "Moon" in the words in that colour.
     */
    /**
     * 5.22 (review: Saved's shots were plain words beside People's pictures): a small square of the shot, its landmark's
     * photo when one was found, else its moment drawn (the sky in its light, the body at its height, FeedMedia.Poster).
     */
    private View thumb(Line l) {
        Context c = getContext();
        android.widget.ImageView th = new android.widget.ImageView(c);
        th.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        th.setBackground(Ui.shape(c, p.raised, 0, 12, false));
        th.setClipToOutline(true);
        th.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        th.setImageDrawable(new FeedMedia.Poster(c, l, cityOf(l)));
        String subject = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : null;
        if (subject != null) {
            android.graphics.Bitmap kept = Landmarks.keptThumb(c, subject, l.subLat, l.subLon);
            if (kept != null) th.setImageBitmap(kept);
        }
        return th;
    }

    private LinearLayout.LayoutParams thumbParams() {
        int s = Ui.dp(getContext(), 56);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        lp.setMarginEnd(Ui.dp(getContext(), 12));
        return lp;
    }

    private void bodyMark(LinearLayout row, Boolean moon) {
        Context c = getContext();
        View g = moon == null ? new View(c) : new Ui.GlyphView(c, moon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN,
                moon ? p.violet : p.amber, 26);
        if (moon != null && moon) ((Ui.GlyphView) g).setMoon(0.75f, true);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26));
        gl.setMarginEnd(Ui.dp(c, 12));
        row.addView(g, gl);
    }

    private CharSequence tinted(String words, Boolean moon) {
        if (moon == null) return words;
        String w = moon ? "Moon" : "Sun";
        int at = words.indexOf(w);
        if (at < 0) return words;
        android.text.SpannableString sp = new android.text.SpannableString(words);
        sp.setSpan(new android.text.style.ForegroundColorSpan(moon ? p.violet : p.amber), at, at + w.length(), 0);
        sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), at, at + w.length(), 0);
        return sp;
    }

    /** 4.30: a trip in the Shots tab: its name, its days and how many shots; a tap opens its book. */
    private View tripRow(TripDef t, int shots) {
        Context c = getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
        row.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        android.widget.ImageView ic = new android.widget.ImageView(c);
        ic.setImageDrawable(Ui.icon(c, Ui.Icon.TRIP, p.accent));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24));
        il.setMarginEnd(Ui.dp(c, 12));
        row.addView(ic, il);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(c, shownName(t.name), 16, 700, p.text);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(name);
        words.addView(Ui.text(c, dateRange(t.start, t.days) + " · " + (shots == 1 ? "1 shot" : shots + " shots"), 13, 400, p.muted));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        // 6.30: the trip's shots fold under it; a key of its own at the row's end, parted from the row by a hairline
        View rule = new View(c);
        rule.setBackgroundColor(p.line);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(Math.max(1, Ui.dp(c, 1)), Ui.dp(c, 28));
        rl.setMarginStart(Ui.dp(c, 8));
        row.addView(rule, rl);
        boolean open = tripOpen(t.id);
        android.widget.ImageView fold = new android.widget.ImageView(c);
        fold.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_DOWN, p.text));
        fold.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        int fp = Ui.dp(c, 14);
        fold.setPadding(fp, fp, fp, fp);
        fold.setRotation(open ? 180 : 0);
        fold.setClickable(true);
        Ui.pressable(fold);
        Ui.asButton(fold);
        fold.setContentDescription((open ? "Hide the shots of " : "Show the shots of ") + shownName(t.name));
        fold.setOnClickListener(v -> {
            setTripOpen(t.id, !open);
            if (motion()) fold.animate().rotation(open ? 0 : 180).setDuration(200).setInterpolator(Ui.EASE_OUT)
                    .withEndAction(this::render).start();
            else render();
        });
        row.addView(fold, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        row.setPadding(Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 2), Ui.dp(c, 4));
        row.setMinimumHeight(Ui.dp(c, 64));
        row.setClickable(true);
        Ui.pressable(row);
        row.setContentDescription("Open the trip " + shownName(t.name) + ", " + dateRange(t.start, t.days) + ", " + shots + (shots == 1 ? " shot" : " shots"));
        row.setOnClickListener(v -> {
            tab = 1;
            prefs.edit().putInt("saved_tab3", 1).apply();
            openBook(t, row);
        });
        return row;
    }

    private View shotRow(Line l) {
        Context c = getContext();
        LinearLayout row = row();
        if (l.timeMs > 0) row.addView(thumb(l), thumbParams());   // 5.22: the moment drawn, as People's guides
        else bodyMark(row, null);
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(c, l.name, 16, true, p.text);
        title.setSingleLine(true);                 // 5.22: "Kingdom / Centre" was broken over two lines
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(title);
        String what = (l.timeMs > 0 ? (l.moon ? "Moon " : "Sun ") : "") + l.whereAt();
        // 6.39 (Ali's list: "Monday, Dec 28 · 1…"): the time is never the part cut
        String when = l.timeMs > 0 ? Fmt.whenShort(c, l.timeMs, zone(l)) : "Any time";
        // 5.22: the moment on its own line, what it is under it (the time was broken over two lines)
        TextView at = Ui.text(c, when, 13, 500, p.text);
        at.setSingleLine(true);
        at.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = Ui.dp(c, 3);
        text.addView(at, sl);
        TextView sub = Ui.text(c, "", 13, false, p.muted);
        sub.setText(tinted(what.substring(0, 1).toUpperCase(Locale.US) + what.substring(1), l.timeMs > 0 ? l.moon : null));
        sub.setMaxLines(2);
        text.addView(sub);
        text.setClickable(true);
        Ui.pressable(text);
        text.setContentDescription("Open " + l.name);
        text.setOnClickListener(v -> host.openShot(l));
        text.setOnLongClickListener(v -> {
            askRename(l);
            return true;
        });
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        if (l.timeMs > System.currentTimeMillis()) {
            String key = Reminders.key(l.id, l.moon, l.timeMs);
            boolean on = Reminders.has(c, key);
            Ui.IconButton bell = new Ui.IconButton(c, p, on ? Ui.Icon.BELL_ON : Ui.Icon.BELL,
                    on ? "Reminder set. Press to take it off" : "Remind me 30 minutes before").small();
            bell.setOnClickListener(v -> host.toggleReminder(new Reminders.Item(key, l.timeMs,
                    l.remindWhere() + " at " + Fmt.time(c, l.timeMs, zone(l)), l.name), l, this::render));
            row.addView(bell);
        }
        // 5.22 (review: three keys squeezed the name and cut the time): the bell stays in sight; Reschedule (4.4: another
        // day, the same picture), Rename and Remove are in one ⋯
        Ui.IconButton more = new Ui.IconButton(c, p, Ui.Icon.MORE, "More for " + l.name + ": reschedule, rename, remove").small();
        more.setOnClickListener(v -> {
            List<String> names = new ArrayList<>();
            List<Runnable> acts = new ArrayList<>();
            if (l.timeMs > 0) { names.add("Reschedule"); acts.add(() -> reschedule(l)); }
            names.add("Rename"); acts.add(() -> askRename(l));
            names.add("Remove"); acts.add(() -> remove(l));
            PickSheet.open((android.app.Activity) c, p, l.name, names.toArray(new String[0]), null, -1, i -> acts.get(i).run());
        });
        row.addView(more);
        return row;
    }

    private void askRename(Line l) {
        Context c = getContext();
        EditText name = new EditText(c);
        Ui.ink(name, p);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setSingleLine(true);
        name.setText(l.name);
        name.setSelectAllOnFocus(true);
        FrameLayout wrap = new FrameLayout(c);
        int s = Ui.dp(c, 20);
        wrap.setPadding(s, Ui.dp(c, 4), s, 0);
        wrap.addView(name);
        new AlertDialog.Builder(c, p.night ? AlertDialog.THEME_DEVICE_DEFAULT_DARK : AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Rename this shot")
                .setView(wrap)
                .setPositiveButton("Save", (dlg, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) {   // 3.23 (phase 3, B-24): said, not silent
                        android.widget.Toast.makeText(c, "The name stays " + l.name + ": a name cannot be empty.", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    l.name = n;
                    l.named = true;
                    save();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View momentRow(Moment m, TripMap.Stop stop) {
        Context c = getContext();
        LinearLayout row = row();
        if (stop == null) bodyMark(row, m.moon);
        else numberMark(row, stop.number, m.moon);
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        String what = (m.moon ? "Moon " : "Sun ") + m.line.where();
        TextView head = Ui.text(c, "", 16, true, p.text);
        head.setText(tinted(time(m) + " · " + what, m.moon));
        text.addView(head);
        TextView sub = Ui.text(c, detail(m), 13, false, p.muted);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = Ui.dp(c, 3);
        text.addView(sub, sl);
        text.setClickable(true);
        text.setContentDescription(what + " at " + time(m) + ". Opens the viewfinder");
        text.setOnClickListener(v -> host.showMoment(m.line, m.hit.timeMs, m.moon));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));

        String key = Reminders.key(m.line.id, m.moon, m.hit.timeMs);
        boolean on = Reminders.has(c, key);
        Ui.IconButton bell = new Ui.IconButton(c, p, on ? Ui.Icon.BELL_ON : Ui.Icon.BELL,
                on ? "Reminder set. Press to take it off" : "Remind me 30 minutes before").small();
        bell.setOnClickListener(v -> host.toggleReminder(new Reminders.Item(key, m.hit.timeMs,
                what.substring(0, 1).toUpperCase(Locale.US) + what.substring(1) + " at " + time(m),
                detail(m)), m.line, this::render));
        row.addView(bell);
        return row;
    }

    // ---- the trip's map (4.3) ----

    private final List<TripMap> tripMaps = new ArrayList<>();

    /** The places to stand, one per spot (within {@link TripMap#SAME_PLACE_M}), numbered in the order given. */
    static List<TripMap.Stop> stops(List<Moment> order) {
        List<TripMap.Stop> out = new ArrayList<>();
        for (Moment m : order) {
            TripMap.Stop s = stopFor(out, m.line);
            if (s == null) {
                s = new TripMap.Stop(out.size() + 1, m.line.youLat, m.line.youLon, m.line.subLat, m.line.subLon);
                out.add(s);
            }
            if (m.moon) s.moon = true; else s.sun = true;
        }
        return out;
    }

    private static TripMap.Stop stopFor(List<TripMap.Stop> stops, Line l) {
        for (TripMap.Stop s : stops)
            if (Astro.distance(s.lat, s.lon, l.youLat, l.youLon) < TripMap.SAME_PLACE_M) return s;
        return null;
    }

    /** A city's map over its moments: every place, numbered; a tap on a number opens that place's first moment. */
    private void showMap(List<TripMap.Stop> stops, List<Moment> moments, boolean explain) {
        if (stops.isEmpty()) return;
        for (TripMap.Stop s : stops) {
            Moment first = null;
            for (Moment m : moments) if (first == null && stopFor(stops, m.line) == s) first = m;
            final Moment go = first;
            if (go != null) s.open = () -> openMoment(go);
        }
        Context c = getContext();
        TripMap map = new TripMap(c, p, stops, host::styleMap);
        tripMaps.add(map);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, Ui.dp(c, 200));
        l.topMargin = Ui.dp(c, 10);
        body.addView(map, l);
        if (explain) note(stops.size() == 1 ? "Where you stand, numbered as in the list. Tap the number for its moment."
                : "The places you stand, numbered in the order of the list. Tap a number for its moment.");
    }

    private void releaseMaps() {
        for (TripMap m : tripMaps) m.release();
        tripMaps.clear();
    }

    @Override protected void onDetachedFromWindow() {
        releaseMaps();
        super.onDetachedFromWindow();
    }

    /** A moment's place number in a disc of the body's colour (the colour code of 3.10 stays), as on the trip's map. */
    private void numberMark(LinearLayout row, int number, boolean moon) {
        Context c = getContext();
        TextView n = Ui.text(c, String.valueOf(number), number > 99 ? 10 : 12.5f, 700, Ui.onBody(p, moon));
        n.setGravity(Gravity.CENTER);
        n.setBackground(Ui.shape(c, moon ? p.violet : p.amber, 0, 99, false));
        n.setContentDescription("Place " + number);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26));
        gl.setMarginEnd(Ui.dp(c, 12));
        row.addView(n, gl);
    }

    private String detail(Moment m) {
        String alt = m.hit.alt < 0.5 ? "on the horizon" : Math.round(m.hit.alt) + "° above the horizon";
        // 3.23 (phase 3, B-09): a name in Arabic turned the line right to left and moved the numbers ("°8 above")
        return "\u200E" + android.text.BidiFormatter.getInstance(false).unicodeWrap(m.line.name) + (Astro.isLow(m.hit, m.moon) ? (m.moon ? " · Low moon" : " · Low sun") : "") + " · " + alt
                + (m.moon ? " · " + Math.round(m.hit.lit * 100) + "% lit" : "");
    }

    /** Send as file and Open a file (3.28): shots between phones with no network, as a .sunwhere file. */
    private LinearLayout fileRow(boolean open) {
        Context c = getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // 5.22: two outlined keys with their icons, side by side, not two big grey blocks
        if (!lines.isEmpty())
            row.addView(Ui.iconKey(c, p, Ui.Icon.SHARE, tab == 1 ? "Send the trip as a file" : "Send as file",
                    tab == 1 ? "Send the trip as a file" : "Send as file", false,
                    () -> host.sendShots(new ArrayList<>(lines))), new LinearLayout.LayoutParams(-2, -2));
        if (open) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (!lines.isEmpty()) lp.setMarginStart(Ui.dp(c, 8));
            row.addView(Ui.iconKey(c, p, Ui.Icon.FILE, "Open a file", "Shots from a file: pick one to open", false, host::openFile), lp);
        }
        return row;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        int s = Ui.dp(getContext(), 12);
        row.setPadding(s, Ui.dp(getContext(), 10), Ui.dp(getContext(), 6), Ui.dp(getContext(), 10));
        row.setBackground(Ui.shape(getContext(), p.panel, p.line, 14, false));
        return row;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), 8);
        return l;
    }

    /** The cities folded in Saved (3.34, owner: "make the cities collapsible"), kept as you go. */
    /** 6.30: the trips whose shots are shown under their row in Shots (folded by default). */
    private boolean tripOpen(String id) {
        return prefs.getStringSet("trips_open", java.util.Collections.emptySet()).contains(id);
    }

    private void setTripOpen(String id, boolean open) {
        java.util.Set<String> f = new java.util.HashSet<>(prefs.getStringSet("trips_open", java.util.Collections.emptySet()));
        if (open) f.add(id); else f.remove(id);
        prefs.edit().putStringSet("trips_open", f).apply();
    }

    private boolean folded(String city) {
        return prefs.getStringSet("folded_cities", java.util.Collections.emptySet()).contains(city);
    }

    private void toggleFold(String city) {
        java.util.Set<String> f = new java.util.HashSet<>(prefs.getStringSet("folded_cities", java.util.Collections.emptySet()));
        if (!f.remove(city)) f.add(city);
        prefs.edit().putStringSet("folded_cities", f).apply();
        render();
    }

    /** Press and hold a city: Rename it, or Redraw its cover (3.34; the tap folds it now). */
    private void cityMenu(String city, Line any, boolean hasCover) {
        Context c = getContext();
        String[] items = hasCover && Covers.canRedraw(c) ? new String[]{"Rename this city", "Redraw the cover"}
                : new String[]{"Rename this city"};
        new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle(city)
                .setItems(items, (d, w) -> {
                    if (w == 0) askCityName(city);
                    else {
                        Covers.lastError = null;
                        Covers.redo(c, city, any.subLat, any.subLon, Covers.online(c), b -> renderSoon());
                        render();
                    }
                })
                .show();
    }

    /** Press and hold a city's heading (3.33, owner: "the names should be editable"): rename it for all its shots. */
    private void askCityName(String city) {
        Context c = getContext();
        android.widget.EditText field = new android.widget.EditText(c);
        Ui.ink(field, p);
        field.setSingleLine(true);
        field.setText(city);
        field.setSelectAllOnFocus(true);
        FrameLayout wrap = new FrameLayout(c);
        int pad = Ui.dp(c, 20);
        wrap.setPadding(pad, Ui.dp(c, 4), pad, 0);
        wrap.addView(field);
        new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Rename this city")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String n = field.getText().toString().trim();
                    if (n.isEmpty() || n.equals(city)) return;
                    List<Line> all = loadLines(c);
                    for (Line l : all) if (city.equals(l.city)) l.city = n;
                    saveLines(c, all);
                    Covers.renameCity(c, city, n);           // the cover keeps, under the new name
                    reload();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Every city without a cover is drawn; shots with no city yet ask for theirs first (3.32). */
    private void makeCovers() {
        Context c = getContext();
        if (!Covers.online(c)) {
            Covers.lastError = "Covers need a network.";
            render();
            return;
        }
        Covers.lastError = null;
        nameUnnamed();                                     // old shots learn their city; their covers follow
        for (List<Line> g : byCity(lines).values()) {
            Line l = g.get(0);
            if (l.city == null || l.city.isEmpty() || Covers.current(c, l.city)) continue;
            Covers.retry(c, l.city);
            Covers.make(c, l.city, l.subLat, l.subLon, true, b -> renderSoon());
        }
        render();
    }

    /**
     * A city's heading in Saved (3.29): the name, and how many under it. With City covers on (3.30) the heading is a
     * banner: the city's cover with its name over it; the cover is made once, the first time the city shows online.
     */
    private void cityHeading(String city, String count, Line any) {
        Context c = getContext();
        count = count + (folded(city) ? "  ▸" : "  ▾");
        boolean real = any.city != null && !any.city.isEmpty();
        // 5.2.2: a city drawn by the current prompt is drawn from its design at the banner's own size (the disc in the
        // banner's corner, each landmark its own shape); an older one shows its picture until it is drawn again, once
        Covers.Design design = real ? Covers.design(c, city) : null;
        android.graphics.Bitmap cover = real && design == null ? Covers.cached(c, city) : null;
        if (real && design == null)
            Covers.make(c, city, any.subLat, any.subLon, Covers.online(c), b -> renderSoon());
        // 4.19.1 (owner): while Claude draws it, the city shows a plain booklet cover saying so inside it
        boolean making = real && design == null && Covers.working.contains(city);
        if (making) design = new Covers.Design();
        if (cover != null || design != null) {
            FrameLayout banner = new FrameLayout(c);
            View img;
            if (design != null) {
                CoverArt art = new CoverArt(c, design, false, any.moon, motion());
                art.words = 0.40f;
                img = art;
            } else {
                android.widget.ImageView pic = new android.widget.ImageView(c);
                pic.setImageBitmap(cover);
                pic.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                img = pic;
            }
            img.setContentDescription("Cover of " + city);
            banner.addView(img, new FrameLayout.LayoutParams(-1, -1));
            // A drawn cover (Claude) is a paper booklet: dark words on it, the app's name at the foot (owner's picture,
            // 3.30). A photo or a painting gets a shade and white words.
            boolean paper = design != null || Covers.source(c) == Covers.CLAUDE;
            if (!paper) {
                View shade = new View(c);
                shade.setBackground(new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x99000000, 0x00000000}));
                banner.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            }
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            int pad = Ui.dp(c, 14);
            words.setPadding(Ui.dp(c, 18), pad, pad, pad);
            words.setGravity(paper ? Gravity.TOP : Gravity.BOTTOM);
            TextView name = Ui.text(c, city, paper ? 24 : 22, true, paper ? 0xFF22211F : 0xFFFFFFFF);
            name.setMaxLines(2);                           // 3.33: a long name shrinks to fit, never cut short
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (android.os.Build.VERSION.SDK_INT >= 26)
                name.setAutoSizeTextTypeUniformWithConfiguration(13, paper ? 24 : 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            TextView n = Ui.text(c, count, paper ? 15 : 13, false, paper ? 0xFF3C3B38 : 0xE6FFFFFF);
            if (!paper) {
                name.setShadowLayer(6, 0, 1, 0xAA000000);
                n.setShadowLayer(4, 0, 1, 0xAA000000);
            }
            words.addView(name);
            words.addView(n);
            int bw = innerW() - Ui.dp(c, 32);
            banner.addView(words, new FrameLayout.LayoutParams(paper ? (int) (bw * 0.42f) : -1, -1));   // clear of the skyline
            // 4.12 (owner: "why are you repeating the app name in every city"): no "SunWhere" on each cover
            if (making) {                                  // 4.19.1: said small, inside the cover, under its ruled line
                TextView w = Ui.text(c, "Drawing the cover…", 11, false, 0xFF5E5D5A);
                FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
                wl.setMargins(0, 0, Ui.dp(c, 12), Ui.dp(c, 4));
                banner.addView(w, wl);
            }
            if (paper) {
                banner.setElevation(Ui.dp(c, 3));
                banner.setBackgroundColor(Covers.PAPER);
            }
            // 3.34: a tap folds or opens the city; press and hold offers Rename and Redraw the cover
            banner.setOnClickListener(v -> toggleFold(city));
            banner.setOnLongClickListener(v -> { cityMenu(city, any, !making); return true; });
            banner.setClipToOutline(true);
            android.graphics.drawable.GradientDrawable round = new android.graphics.drawable.GradientDrawable();
            round.setCornerRadius(Ui.dp(c, 14));
            round.setStroke(Math.max(1, Ui.dp(c, 1)), p.night ? 0x33FFFFFF : 0x22000000);   // the cover stands off the page
            banner.setBackground(round);
            int width = innerW() - Ui.dp(c, 32);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Math.max(Ui.dp(c, 96), width / 3));
            bl.topMargin = Ui.dp(c, 20);
            body.addView(banner, bl);
            return;
        }
        LinearLayout h = new LinearLayout(c);
        h.setGravity(Gravity.BOTTOM);
        h.setOnClickListener(v -> toggleFold(city));                            // 3.34: a tap folds or opens it
        if (real) h.setOnLongClickListener(v -> { cityMenu(city, any, false); return true; });   // 3.33: hold to rename
        TextView name = Ui.text(c, city, 17, true, p.text);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        h.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView n = Ui.text(c, count, 13, false, p.muted);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.setMarginStart(Ui.dp(c, 8));
        h.addView(n, nl);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(c, 20);
        body.addView(h, l);
    }

    private void section(String s) {
        TextView t = Ui.text(getContext(), s, 16, true, p.text);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), 24);
        body.addView(t, l);
    }

    private void note(String s) {
        TextView t = Ui.text(getContext(), s, 13, false, p.muted);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), 10);
        body.addView(t, l);
    }

    private String fmt(long ms, String skeleton, TimeZone tz) {
        return Fmt.format(getContext(), skeleton, tz).format(new Date(ms));
    }

    /** A line's times are said in the time of the place it is in. */
    /** 20261123: the date of this moment in its place's own time. */
    private static int dateKey(long ms, TimeZone tz) {
        java.util.Calendar k = java.util.Calendar.getInstance(tz);
        k.setTimeInMillis(ms);
        return k.get(java.util.Calendar.YEAR) * 10000 + (k.get(java.util.Calendar.MONTH) + 1) * 100 + k.get(java.util.Calendar.DAY_OF_MONTH);
    }

    /** Noon of that date on the phone's calendar: what the day heading is said from. */
    private static long phoneNoon(int key) {
        java.util.Calendar k = java.util.Calendar.getInstance(TimeZone.getDefault());
        k.clear();
        k.set(key / 10000, key / 100 % 100 - 1, key % 100, 12, 0, 0);
        return k.getTimeInMillis();
    }

    /**
     * 6.36.1 (Ali on 6.36.0: "Save the trip · 11 shots" gave a book and a cover of 10): is a timed shot on the trip's
     * days? Its day is its place's (a 12:28 AM moon over Paris is Dec 28 there, Dec 27 on a London phone), as the book
     * heads its days; a trip's days are the phone's calendar days from its start.
     */
    private boolean onDays(TripDef t, Line l) {
        int k = dateKey(l.timeMs, zone(l));
        TimeZone ph = TimeZone.getDefault();
        return k >= dateKey(t.start + 12 * 3_600_000L, ph) && k <= dateKey(t.start + (t.days - 1) * 86_400_000L + 12 * 3_600_000L, ph);
    }

    private TimeZone zone(Line l) {
        return Zones.of(getContext(), l.subLat, l.subLon);
    }

    private String time(Moment m) {
        return Fmt.time(getContext(), m.hit.timeMs, zone(m.line));
    }

    /** Saves the line on the map as a shot at once; it gets a place name by itself. */
    void saveMapLine() {
        Line onMap = host.mapLine();
        tab = 0;
        if (onMap != null && find(onMap.id) == null) {
            Line copy = new Line(onMap.id, null, onMap.youLat, onMap.youLon, onMap.subLat, onMap.subLon, onMap.mode);
            copy.height = onMap.height;
            copy.kind = onMap.kind;
            Line l = addShot(getContext(), copy);
            lines.clear();
            lines.addAll(loadLines(getContext()));
            host.mapLineIs(l);
            host.nameShot(l);
            removed = null;
            compute();
        }
        render();
    }

    /** Shots still called "Shot 3" get a place name, and shots with no city their city, a second apart (Nominatim's rule). */
    void nameUnnamed() {
        int n = 0;
        for (Line l : lines) {
            if ((l.named && l.city != null) || n >= 20) continue;   // 3.29: named shots still ask for their city
            final Line x = l;
            postDelayed(() -> host.nameShot(x), 1100L * n++);
        }
    }

    /** Someone else (the map screen) changed the saved shots: show them again. */
    /** 5.30: turned or resized: the same shots and moments, laid out for the new shape (no working out again). */
    void relayout() {
        applySide();
        renderSoon();
    }

    void reload() {
        lines.clear();
        lines.addAll(loadLines(getContext()));
        trips.clear();                     // 5.29 (phone audit of 5.26, 2): the account's trips came down too
        trips.addAll(loadTrips(getContext()));
        String keep = cur != null ? cur.id : prefs.getString("trip_pick", "");
        cur = picked(trips, keep);
        if (cur != null) {
            startDay = cur.start;
            days = cur.days;
        }
        compute();
        renderSoon();
    }

    // Answers that arrive by themselves (moments worked out, a place name) wait while a finger is on the screen:
    // rebuilding the rows threw away the one being held, so press and hold to rename did nothing (Ali, 2026-11-15).
    private boolean fingerDown, renderLater;

    private void renderSoon() {
        if (fingerDown) renderLater = true;
        else render();
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        int a = e.getActionMasked();
        if (a == android.view.MotionEvent.ACTION_DOWN) fingerDown = true;
        else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
            fingerDown = false;
            if (renderLater) {
                renderLater = false;
                post(this::render);
            }
        }
        return super.dispatchTouchEvent(e);
    }

    // ---- changes ----

    /** 4.12: the trip's days: the first day, then the last (up to MAX_DAYS later). */
    private void pickDates() {
        Calendar c = midnight(startDay);
        DatePickerDialog first = new DatePickerDialog(getContext(), (v, y, mo, dd) -> {
            Calendar a = Calendar.getInstance();
            a.set(y, mo, dd, 0, 0, 0);
            a.set(Calendar.MILLISECOND, 0);
            final long start = a.getTimeInMillis();
            Calendar e = midnight(start + (days - 1) * 86_400_000L);
            DatePickerDialog last = new DatePickerDialog(getContext(), (v2, y2, mo2, d2) -> {
                Calendar b = Calendar.getInstance();
                b.set(y2, mo2, d2, 0, 0, 0);
                b.set(Calendar.MILLISECOND, 0);
                startDay = start;
                days = Math.max(1, Math.min(MAX_DAYS, (int) Math.round((b.getTimeInMillis() - start) / 86_400_000.0) + 1));
                changed();
                offerLoose();
            }, e.get(Calendar.YEAR), e.get(Calendar.MONTH), e.get(Calendar.DAY_OF_MONTH));
            last.setTitle("Last day");
            last.getDatePicker().setMinDate(start);
            last.getDatePicker().setMaxDate(start + (MAX_DAYS - 1) * 86_400_000L);
            last.show();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        first.setTitle("First day");
        first.show();
    }

    /**
     * 5.29 (phone audit of 5.26, 5): a shot joins a trip only when it is saved (4.28.4), so a trip made, or given new days,
     * after its shots were saved said "No shot on these days yet" with no way to add them. Now it offers the shots saved by
     * themselves (in no trip) on its days.
     */
    private void offerLoose() {
        if (cur == null) return;
        final List<Line> loose = new ArrayList<>();
        long end = startDay + days * 86_400_000L;
        for (Line l : lines) if (l.trip == null && !l.todo && l.timeMs >= startDay && l.timeMs < end) loose.add(l);
        if (loose.isEmpty()) return;
        String n = loose.size() == 1 ? "1 shot you saved by itself is" : loose.size() + " shots you saved by themselves are";
        new android.app.AlertDialog.Builder(getContext(), p.night
                ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Add them to " + shownName(cur.name) + "?")
                .setMessage(n + " on these days" + (loose.size() == 1 ? ": " + loose.get(0).name + "." : "."))
                .setPositiveButton(loose.size() == 1 ? "Add it" : "Add them", (d, i) -> {
                    for (Line l : loose) l.trip = cur.id;
                    changed();
                })
                .setNegativeButton("Not now", null).show();
    }

    /** 5.30: the new trip dialog's two day keys, "First day / Dec 10" and "Last day / Dec 12 · 3 days". */
    private static void showDays(Context c, TextView[] keys, long[] span) {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        int n = (int) Math.round((span[1] - span[0]) / 86_400_000.0) + 1;
        keys[0].setText("First day\n" + Fmt.dayShort(c, span[0], tz));
        keys[1].setText("Last day\n" + Fmt.dayShort(c, span[1], tz) + " · " + (n == 1 ? "1 day" : n + " days"));
    }

    /** Name a new trip (null) or rename one; Delete for a trip when there are others. */
    private void askName(TripDef t) {
        Context c = getContext();
        android.widget.EditText f = new android.widget.EditText(c);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setHint("Taif in January");
        if (t != null) {
            f.setText(t.name);
            f.setSelectAllOnFocus(true);
        }
        LinearLayout w = new LinearLayout(c);
        w.setOrientation(LinearLayout.VERTICAL);
        w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
        w.addView(f);
        // 5.30 (phone audit of 5.26, 11): a new trip asked its name, then its days in two date pickers, and Ali needed
        // two passes to set them. The days are in the same dialog now: two keys, the first day and the last.
        final long[] span = {midnight(System.currentTimeMillis()).getTimeInMillis(), 0};
        span[1] = span[0] + 2 * 86_400_000L;
        final TextView[] dayKeys = new TextView[2];
        if (t == null) {
            LinearLayout row = new LinearLayout(c);
            row.setPadding(0, Ui.dp(c, 12), 0, 0);
            for (int k = 0; k < 2; k++) {
                final int which = k;
                TextView key = Ui.button(c, p, "", false);
                key.setContentDescription(k == 0 ? "First day" : "Last day");
                key.setOnClickListener(v -> {
                    Calendar at = midnight(span[which]);
                    DatePickerDialog d = new DatePickerDialog(c, (dv, y, mo, dd) -> {
                        Calendar a = Calendar.getInstance();
                        a.set(y, mo, dd, 0, 0, 0);
                        a.set(Calendar.MILLISECOND, 0);
                        long len = span[1] - span[0];
                        span[which] = a.getTimeInMillis();
                        if (which == 0) span[1] = span[0] + len;   // the first day moves the trip, keeping its length
                        if (span[1] < span[0]) span[1] = span[0];
                        if (span[1] > span[0] + (MAX_DAYS - 1) * 86_400_000L) span[1] = span[0] + (MAX_DAYS - 1) * 86_400_000L;
                        showDays(c, dayKeys, span);
                    }, at.get(Calendar.YEAR), at.get(Calendar.MONTH), at.get(Calendar.DAY_OF_MONTH));
                    d.setTitle(which == 0 ? "First day" : "Last day");
                    if (which == 1) {
                        d.getDatePicker().setMinDate(span[0]);
                        d.getDatePicker().setMaxDate(span[0] + (MAX_DAYS - 1) * 86_400_000L);
                    }
                    d.show();
                });
                dayKeys[k] = key;
                LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(0, -2, 1f);
                if (k == 1) kl.leftMargin = Ui.dp(c, 8);
                row.addView(key, kl);
            }
            w.addView(row);
            showDays(c, dayKeys, span);
        }
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(c, p.night
                ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle(t == null ? "New trip" : "Rename the trip").setView(w)
                .setPositiveButton(t == null ? "Make it" : "Rename", (d, i) -> {
                    String n = f.getText().toString().trim();
                    if (t == null) {
                        TripDef nt = new TripDef();
                        nt.id = "t" + System.currentTimeMillis();
                        nt.name = n.isEmpty() ? "Trip " + (trips.size() + 1) : n;
                        nt.start = span[0];
                        nt.days = Math.max(1, Math.min(MAX_DAYS, (int) Math.round((span[1] - span[0]) / 86_400_000.0) + 1));
                        prefs.edit().putBoolean("trips_assigned", true).apply();   // 5.29: see addTrip
                        save();                          // the trip shown keeps its days
                        trips.add(nt);
                        cur = nt;
                        startDay = nt.start;
                        days = nt.days;
                        reading = true;                  // 4.19: a new trip opens as its book
                        prefs.edit().putBoolean("trip_reading", true).apply();
                        changed();
                        offerLoose();
                    } else if (!n.isEmpty()) {
                        t.name = n;
                        changed();
                    }
                })
                .setNegativeButton("Cancel", null);
        if (t != null) b.setNeutralButton("Delete trip", (d, i) -> confirmDelete(t));
        b.show();
    }

    /**
     * 4.28.4 asked before a trip was deleted (the audit: one tap, no question, no Undo). 5.0 (owner: "implement all":
     * Undo instead of are-you-sure): it goes at once with its shots, and the bar offers **Undo** and **Keep the shots**
     * (the trip goes, its shots stay in Shots). Their photos are deleted only once the bar has gone.
     */
    private void confirmDelete(TripDef t) {
        final int at = trips.indexOf(t);
        final List<Line> was = new ArrayList<>(lines);
        final java.util.Map<String, String> tripOf = new java.util.HashMap<>();
        for (Line l : lines) tripOf.put(l.id, l.trip);
        final List<Reminders.Item> reminders = new ArrayList<>();
        int own = 0;
        for (Line l : lines) if (t.id.equals(l.trip)) {
            own++;
            reminders.addAll(Reminders.removeLine(getContext(), l.id));
        }
        final int n = own;
        final boolean keepPhotos[] = {false};
        deleteTrip(t, true, false);
        Runnable undo = () -> {
            keepPhotos[0] = true;
            if (!trips.contains(t)) trips.add(Math.max(0, Math.min(at, trips.size())), t);
            lines.clear();
            lines.addAll(was);
            for (Line l : lines) l.trip = tripOf.get(l.id);
            long now = System.currentTimeMillis();
            for (Reminders.Item i : reminders) if (i.timeMs > now) Reminders.add(getContext(), i);
            cur = t;
            startDay = t.start;
            days = t.days;
            changed();
        };
        Runnable keep = () -> {
            undo.run();
            deleteTrip(t, false, true);
        };
        host.sayUndo(n == 0 ? "Deleted " + t.name + "." : "Deleted " + t.name + " and its " + (n == 1 ? "shot." : n + " shots."),
                undo, n == 0 ? null : keep);
        postDelayed(() -> {
            if (keepPhotos[0]) return;
            for (Line l : was) if (t.id.equals(tripOf.get(l.id))) Photos.removeAll(getContext(), l.id);
        }, 12_000);
    }

    private void deleteTrip(TripDef t, boolean withShots) { deleteTrip(t, withShots, true); }

    /** {@code now}: the reminders and photos go at once (5.0: else the caller keeps them for Undo). */
    private void deleteTrip(TripDef t, boolean withShots, boolean now) {
        trips.remove(t);
        int gone = 0;
        for (java.util.Iterator<Line> it = lines.iterator(); it.hasNext(); ) {
            Line l = it.next();
            if (!t.id.equals(l.trip)) continue;
            if (withShots || l.todo) {
                if (now) {
                    Reminders.removeLine(getContext(), l.id);
                    Photos.removeAll(getContext(), l.id);
                }
                it.remove();
                gone++;
            } else l.trip = null;                     // kept in Shots, in no trip
        }
        reading = false;                             // 4.19: back on the shelf
        prefs.edit().putBoolean("trip_reading", false).apply();
        cur = trips.isEmpty() ? null : trips.get(0);
        if (cur != null) {
            startDay = cur.start;
            days = cur.days;
        }
        changed();
        if (now) host.say(withShots ? "Trip deleted, with its " + (gone == 1 ? "shot." : "shots.") : "Trip deleted. Its shots stay in Shots.");
    }

    private void changed() {
        removed = null; // a new change ends the chance to Undo
        save();
        compute();
        render();
    }

    private Line find(String id) {
        for (Line l : lines) if (l.id.equals(id)) return l;
        return null;
    }

    private void remove(Line l) {
        removedAt = lines.indexOf(l);
        lines.remove(l);
        removedReminders = Reminders.removeLine(getContext(), l.id); // what the trip made for it goes too
        save();
        compute();
        removed = l;
        render();
    }

    // ---- reschedule (4.4) ----

    /** Days looked at for another day: from today (or the trip's first day, if later) on. */
    static final int RESCHEDULE_DAYS = 60;

    /**
     * Another day for a saved shot, the picture kept ({@link Reschedule}): the days are worked out, then offered in a list
     * (those on the trip marked); a pick moves the moment, and where you stand when the day asks for it. A reminder moves
     * with it.
     */
    private void reschedule(Line l) {
        Context c = getContext();
        final int g = generation;
        long from = Math.max(System.currentTimeMillis(), Math.min(startDay, l.timeMs - Spots.DAY));
        from = midnight(Math.max(System.currentTimeMillis(), from)).getTimeInMillis();
        long tFrom = startDay, tTo = endMs();
        int span = RESCHEDULE_DAYS;
        // 5.12 (owner: "the applicable date was outside my trip days"): a trip's shot moves within its own trip's days only
        TripDef own = null;
        if (l.trip != null) for (TripDef t : loadTrips(c)) if (t.id.equals(l.trip)) own = t;
        if (own != null) {
            tFrom = own.start;
            tTo = own.start + own.days * Spots.DAY;
            from = Math.max(midnight(System.currentTimeMillis()).getTimeInMillis(), own.start);
            span = (int) Math.max(0, Math.ceil((tTo - from) / (double) Spots.DAY));
        }
        final long start = from, tripTo = tTo, tripFrom = tFrom;
        final int lookDays = span;
        final boolean inOwn = own != null;
        final String ownName = own == null ? "" : own.name;
        host.say("Finding other days for " + l.name + (inOwn ? " on " + ownName : "") + "…");
        new Thread(() -> {
            List<Reschedule.Option> opts;
            try {
                opts = lookDays <= 0 ? new ArrayList<>() : Reschedule.options(l, start, lookDays, tripFrom, tripTo);
                if (inOwn) opts.removeIf(o -> !o.inTrip);
            } catch (RuntimeException e) {
                CrashLog.caught(c, "reschedule", e);
                opts = new ArrayList<>();
            }
            final List<Reschedule.Option> found = opts;
            post(() -> {
                if (!isAttachedToWindow()) return;
                if (found.isEmpty()) {
                    host.say(inOwn ? "No other day of " + ownName + " gives this picture. Change the trip's days to look further."
                            : "No other day in the next " + RESCHEDULE_DAYS + " days gives this picture.");
                    return;
                }
                String[] names = new String[found.size()];
                TimeZone tz = zone(l);
                for (int i = 0; i < names.length; i++) {
                    Reschedule.Option o = found.get(i);
                    names[i] = Fmt.whenShort(c, o.timeMs, tz) + (l.moon ? " · " + Math.round(o.lit * 100) + "% lit" : "")
                            + (o.inTrip && !inOwn ? " · on your trip" : "");
                }
                android.app.Activity a = Ui.activity(c);
                if (a == null) return;
                PickSheet.open(a, p, "Reschedule " + l.name, names, null, -1, i -> moveShot(l, found.get(i)));
            });
        }, "reschedule").start();
    }

    private void moveShot(Line l, Reschedule.Option o) {
        Context c = getContext();
        Line m = Reschedule.moved(l, o);
        String oldKey = Reminders.key(l.id, l.moon, l.timeMs);
        boolean hadReminder = Reminders.has(c, oldKey);
        int at = lines.indexOf(l);
        if (at < 0) return;
        lines.set(at, m);
        if (hadReminder) Reminders.remove(c, oldKey);
        save();
        compute();
        render();
        double walked = Astro.distance(l.youLat, l.youLon, m.youLat, m.youLon);
        String when = Fmt.when(c, m.timeMs, zone(m));
        host.say("Moved to " + when + (walked >= 10 ? ". Where you stand moved " + Fmt.distance(walked) + "." : "."));
        if (hadReminder && m.timeMs > System.currentTimeMillis()) {      // the reminder goes with it
            String key = Reminders.key(m.id, m.moon, m.timeMs);
            host.toggleReminder(new Reminders.Item(key, m.timeMs, m.remindWhere() + " at "
                    + Fmt.time(c, m.timeMs, zone(m)), m.name), m, this::render);
        }
    }

    private void undoRemove() {
        if (removed == null) return;
        lines.add(Math.min(removedAt, lines.size()), removed);
        long now = System.currentTimeMillis();
        for (Reminders.Item i : removedReminders) if (i.timeMs > now) Reminders.add(getContext(), i);
        removed = null;
        save();
        compute();
        render();
    }
}
