package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import org.robolectric.RuntimeEnvironment;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Presses through the real screens on a computer: the answer sheet, the Day tab, the Frame, Build the shot,
 * Plan a frame, search, Saved with its Shoots tab, reminders and Back. Pictures of each step land in app/build/screens/ for a person to look at.
 */
@RunWith(RobolectricTestRunner.class)
// A phone of 360 x 780 dp at three pixels per dp, so the pictures look as they do in the hand.
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreensTest {
    // A line in London, from the south bank towards the north-west, a common sunset direction in summer.
    private static final double YOU_LAT = 51.5033, YOU_LON = -0.1196, SUB_LAT = 51.5007, SUB_LON = -0.1246;

    private ActivityController<MainActivity> ctl;
    private MainActivity act;

    @Before public void setUp() {
        Terrain.enabled = false;
        Heights.enabled = false;
        Landmarks.enabled = false;  // 4.11: no landmark photos, no map thumbnails (no network here)
        Weather.enabled = false;    // 4.22: no forecast (no network here)
        MainActivity.thumbsOnline = false;
        Ground.enabled = false;                  // 4.8: the real map's water would refuse the tests' spots   // level ground unless a test says otherwise: no network in these tests
        Buildings.enabled = false; // no buildings either (3.14)
        GeoMap.libreAllowed = false; // the flat map: MapLibre's engine is native code (3.15)
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences p = app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        p.edit().clear().putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("you_lat", "" + YOU_LAT).putString("you_lon", "" + YOU_LON)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15")
                .putString("flow", "1,0,2").apply();
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        // The app opens on Home; the tests start where the user left off: the When step of Line up a street.
        click(describedFrom("Continue"));
    }

    /** Opens the app afresh with these points (null: none) and this flow (null: none). */
    private void fresh(Double[] youPt, Double[] subPt, String flow) {
        SharedPreferences.Editor e = RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE)
                .edit().clear().putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15");
        if (youPt != null) e.putString("you_lat", "" + youPt[0]).putString("you_lon", "" + youPt[1]);
        if (subPt != null) e.putString("subject_lat", "" + subPt[0]).putString("subject_lon", "" + subPt[1])
                .putString("subject_name", "Big Ben");
        if (flow != null) e.putString("flow", flow);
        e.apply();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
    }

    private static final Double[] YOU = {YOU_LAT, YOU_LON}, SUB = {SUB_LAT, SUB_LON};

    private String stepBar() {
        View v = describedFrom("Step ");
        return v.getContentDescription().toString();
    }

    /** 3.29 and 3.30: Saved grouped by city, a city with a drawn cover (Claude) as a pocket map's booklet. */
    @Test public void savedCityCovers() throws Exception {
        fresh(null, null, null);
        Context app = RuntimeEnvironment.getApplication();
        java.util.List<Trip.Line> lines = new java.util.ArrayList<>();
        String[][] shots = {{"Kingdom Centre", "Riyadh"}, {"Al Faisaliah", "Riyadh"}, {"Burj Khalifa", "Dubai"}};
        for (String[] sh : shots) {
            Trip.Line l = new Trip.Line(sh[0], sh[0], 24.71, 46.67, 24.711, 46.674, 0);
            l.city = sh[1];
            l.timeMs = System.currentTimeMillis() + 86_400_000L;
            lines.add(l);
        }
        Trip.saveLines(app, lines);
        Covers.setSource(app, Covers.CLAUDE);
        Covers.setKey(app, Covers.CLAUDE, "test");
        java.io.File f = new java.io.File(new java.io.File(app.getFilesDir(), "covers"), "riyadh-" + Covers.CLAUDE + ".png");
        f.getParentFile().mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
            Covers.drawn(new com.fasterxml.jackson.databind.ObjectMapper().readValue(CoversTest.RIYADH, Covers.Design.class))
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
        }
        click(byDescription("Saved"));
        idle();
        assertNotNull(byDescription("Cover of Riyadh"));
        shot("14-saved-city-covers");
        ((View) byDescription("Cover of Riyadh").getParent()).performClick();   // 3.34: a tap folds the city
        idle();
        org.junit.Assert.assertTrue(app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE)
                .getStringSet("folded_cities", java.util.Collections.emptySet()).contains("Riyadh"));
        shot("15-saved-city-folded");
        // 4.19.1 (owner): a city whose cover is being drawn shows a plain cover saying so, not a line above the list
        Covers.working.add("Dubai");
        try {
            ((View) byDescription("Cover of Riyadh").getParent()).performClick();
            act.onBackPressed();
            idle();
            click(byDescription("Saved"));
            idle();
            assertNotNull(byDescription("Cover of Dubai"));
            assertNotNull(find("Drawing the cover…"));
            assertNull(walk(root(), "Claude is drawing", true, false));
            shot("15b-saved-cover-being-drawn");
        } finally {
            Covers.working.remove("Dubai");
        }
    }

    /** 4.28.4 (audit): no trip made from one saved shot; a deleted trip's kept shots go into no other trip. */
    @Test public void deletingATripSpreadsNothing() throws Exception {
        fresh(null, null, null);
        Context app = RuntimeEnvironment.getApplication();
        Trip.Line one = new Trip.Line("Citadel", "Citadel", 31.95, 35.93, 31.954, 35.934, 0);
        one.city = "Amman";
        one.timeMs = System.currentTimeMillis() + 86_400_000L;
        Trip.saveLines(app, new java.util.ArrayList<>(java.util.Collections.singletonList(one)));
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1).commit();
        click(byDescription("Saved"));
        idle();
        click(tab("Trips"));
        idle();
        assertNotNull("a phone with no trip shows none", find("No trip yet. The Trip planner makes one too."));
        assertTrue("no trip was made by itself", Trip.loadTrips(app).isEmpty());
        act.onBackPressed();
        idle();
        long start = System.currentTimeMillis();
        Trip.TripDef a = Trip.addTrip(app, "Amman, first", start, 3);
        Trip.TripDef b = Trip.addTrip(app, "Amman, second", start, 3);
        java.util.List<Trip.Line> all = Trip.loadLines(app);
        for (Trip.Line l : all) l.trip = a.id;
        Trip.saveLines(app, all);
        click(byDescription("Saved"));
        idle();
        Trip trip = (Trip) ofType(root(), Trip.class);
        java.lang.reflect.Method del = Trip.class.getDeclaredMethod("deleteTrip", Trip.TripDef.class, boolean.class);
        del.setAccessible(true);
        Trip.TripDef shown = null;
        java.lang.reflect.Field tf = Trip.class.getDeclaredField("trips");
        tf.setAccessible(true);
        for (Object o : (java.util.List<?>) tf.get(trip)) if (((Trip.TripDef) o).id.equals(a.id)) shown = (Trip.TripDef) o;
        del.invoke(trip, shown, false);
        idle();
        Trip.Line kept = Trip.loadLines(app).get(0);
        assertNull("kept in Shots, in no trip", kept.trip);
        assertFalse("the other trip on the same days does not take it", Trip.holds(b, kept));
        assertEquals(1, Trip.loadTrips(app).size());
    }

    /** 5.29 (phone audit of 5.26, 5 and 6): a trip made later takes no shot by itself, and offers the shots on its days. */
    @Test public void aNewTripOffersTheShotsOnItsDays() throws Exception {
        fresh(null, null, null);
        Context app = RuntimeEnvironment.getApplication();
        Trip.Line one = new Trip.Line("Citadel", "Citadel", 31.95, 35.93, 31.954, 35.934, 0);
        one.city = "Amman";
        one.timeMs = System.currentTimeMillis() + 86_400_000L;
        Trip.saveLines(app, new java.util.ArrayList<>(java.util.Collections.singletonList(one)));
        Trip.TripDef t = Trip.addTrip(app, "Amman", System.currentTimeMillis(), 3);
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1).putString("trip_pick", t.id).commit();
        click(byDescription("Saved"));
        idle();
        assertNull("a new phone's first Saved pulls no shot into a trip made after it", Trip.loadLines(app).get(0).trip);
        Trip trip = (Trip) ofType(root(), Trip.class);
        java.lang.reflect.Method offer = Trip.class.getDeclaredMethod("offerLoose");
        offer.setAccessible(true);
        offer.invoke(trip);
        idle();
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("the shot on the trip's days is offered", d);
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Add it puts it in the trip", t.id, Trip.loadLines(app).get(0).trip);
    }

    /** 5.30 (phone audit of 5.26, 11): New trip asks the name and the days in one dialog, with no date picker after. */
    @Test public void newTripAsksNameAndDaysTogether() throws Exception {
        fresh(null, null, null);
        Context app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1).commit();
        click(byDescription("Saved"));
        idle();
        click(tab("Trips"));                       // 6.43: the Saved tab starts on All shots
        click(find("New trip…"));
        idle();
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        View w = d.getWindow().getDecorView();
        assertNotNull("the first day is in the dialog", walk(w, "First day", false, true));
        assertNotNull("the last day is in the dialog", walk(w, "Last day", false, true));
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        java.util.List<Trip.TripDef> ts = Trip.loadTrips(app);
        assertEquals(1, ts.size());
        assertEquals("three days from today by default", 3, ts.get(0).days);
        assertFalse("no date picker follows", org.robolectric.shadows.ShadowDialog.getLatestDialog() instanceof android.app.DatePickerDialog
                && org.robolectric.shadows.ShadowDialog.getLatestDialog().isShowing());
    }

    /**
     * 6.49 (owner, the bar on the subject while walking: "the popup locations is annoying"): what is said stands in the title's
     * place, never on the picture of the viewfinder or Compose it yourself, nor on a key; over the map too when it fits.
     */
    @Test public void whatIsSaidNeverCoversThePicture() throws Exception {
        java.lang.reflect.Method say = MainActivity.class.getDeclaredMethod("say", String.class, String.class, Runnable.class);
        say.setAccessible(true);
        java.lang.reflect.Field sf = MainActivity.class.getDeclaredField("snack");
        sf.setAccessible(true);
        Runnable no = () -> { };
        ComposeScreen cs = openBuild(null, null);
        waitFor("Fly here");
        say.invoke(act, "No place to stand there. Change the distance.", null, null);
        idle();
        shot("70-said-compose");
        clearOfKeys((View) sf.get(act), cs);
        click(find("Fly here"));
        idle();
        click(find("Open the viewfinder"));
        idle();
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        View picture = ofType(f, FrameView.class);
        String[][] said = {{"The moon is down. It rises the next day at 10:09 PM in the ENE.", "Go there"},
                {"Saved as Big Ben.", "Undo"}, {"Saved as a line of sight (no subject height).", null},
                {"The landmark is seen from the shot's spot.", null}, {"Compass set from the moon: 12\u00b0 to the right.", null}};
        for (int i = 0; i < said.length; i++) {
            say.invoke(act, said[i][0], said[i][1], said[i][1] == null ? null : no);
            idle();
            View bar = (View) sf.get(act);
            shot("70-said-viewfinder-" + i);
            assertTrue(said[i][0] + " lies on the picture: " + (at(bar)[1] + bar.getHeight()) + " over " + at(picture)[1],
                    at(bar)[1] + bar.getHeight() <= at(picture)[1]);
            clearOfKeys(bar, f);
        }
        ((View) sf.get(act)).performClick();            // a tap puts it away, and the title is back
        idle();
        assertEquals(View.GONE, ((View) sf.get(act)).getVisibility());
        assertEquals(1f, f.titleView().getAlpha(), 0f);
        act.onBackPressed();
        idle();
        say.invoke(act, "Your subject moved.", "Undo", no);
        idle();
        shot("70-said-map");
        View bar = (View) sf.get(act);
        java.lang.reflect.Field tb = MainActivity.class.getDeclaredField("topBar");
        tb.setAccessible(true);
        View top = (View) tb.get(act);
        assertTrue("in the step bar", at(bar)[1] + bar.getHeight() <= at(top)[1] + top.getHeight());
        clearOfKeys(bar, top);
        say.invoke(act, "Your spot is 2 m from the other point, and this is a long line that says a good deal more than a title could ever hold, so it stands over the sheet.", null, null);
        idle();
        shot("70-said-map-long");
        assertTrue("a long one stands above the sheet", at(bar)[1] > at(top)[1] + top.getHeight());
    }

    private int[] at(View v) {
        int[] a = new int[2];
        v.getLocationInWindow(a);
        return a;
    }

    private void clearOfKeys(View bar, View in) {
        android.graphics.Rect b = new android.graphics.Rect(at(bar)[0], at(bar)[1], at(bar)[0] + bar.getWidth(), at(bar)[1] + bar.getHeight());
        java.util.ArrayDeque<View> all = new java.util.ArrayDeque<>();
        all.add(in);
        while (!all.isEmpty()) {
            View v = all.poll();
            if (!v.isShown()) continue;
            if (v instanceof Ui.IconButton)
                assertFalse("the bar covers " + v.getContentDescription(), android.graphics.Rect.intersects(b,
                        new android.graphics.Rect(at(v)[0], at(v)[1], at(v)[0] + v.getWidth(), at(v)[1] + v.getHeight())));
            if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all.add(((ViewGroup) v).getChildAt(i));
        }
    }

    /** 5.29 (phone audit of 5.26, 1): a tip in the bar never lies over the search's results. */
    @Test public void searchHidesTheTip() throws Exception {
        fresh(null, null, null);
        click(byDescription("Shot planner"));
        click(byDescription("A subject"));       // 6.1: Plan one shot asks first
        click(byDescription("Tap the map instead"));   // 6.40: the search opens at once
        idle();
        java.lang.reflect.Method say = MainActivity.class.getDeclaredMethod("say", String.class);
        say.setAccessible(true);
        say.invoke(act, "Tip: tap or search your subject.");
        java.lang.reflect.Field sf = MainActivity.class.getDeclaredField("snack");
        sf.setAccessible(true);
        assertEquals(View.VISIBLE, ((View) sf.get(act)).getVisibility());
        click(byDescription("Search a place"));
        idle();
        assertNotEquals("the tip goes when the search opens", View.VISIBLE, ((View) sf.get(act)).getVisibility());
    }

    /** 4.27.3 (owner, the Seville book: "title is not inline"): the trip's name sits in the cover, left of the skyline. */
    @Test public void tripTitleInItsCover() throws Exception {
        fresh(null, null, null);
        Context app = RuntimeEnvironment.getApplication();
        Trip.TripDef t = Trip.addTrip(app, "Riyadh, Dec 2 to 4", System.currentTimeMillis(), 3);
        Trip.Line l = new Trip.Line("Kingdom Centre", "Kingdom Centre", 24.71, 46.67, 24.711, 46.674, 0);
        l.city = "Riyadh";
        l.trip = t.id;
        l.timeMs = System.currentTimeMillis() + 86_400_000L;
        Trip.saveLines(app, java.util.Collections.singletonList(l));
        Covers.setSource(app, Covers.CLAUDE);
        Covers.setKey(app, Covers.CLAUDE, "test");
        java.io.File f = new java.io.File(new java.io.File(app.getFilesDir(), "covers"), "riyadh-" + Covers.CLAUDE + ".png");
        f.getParentFile().mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
            Covers.drawn(new com.fasterxml.jackson.databind.ObjectMapper().readValue(CoversTest.RIYADH, Covers.Design.class))
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
        }
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1)
                .putBoolean("trip_reading", true).putString("trip_pick", t.id).commit();
        click(byDescription("Saved"));
        idle();
        click(tab("Trips"));
        openTrip();
        idle();
        View title = find("Riyadh");   // 5.22: said without the dates in its name
        assertNotNull(title);
        assertTrue("the name is inside the cover", title.getParent().getParent() instanceof android.widget.FrameLayout);
        shot("13i-trip-title-in-cover");
    }

    /** 3.7: the designs (Classic, Pocket map, Readout; Appliance since 3.19), day and night: Home, When and Your shot. */
    @Test public void designs() throws Exception {
        String[] names = {"classic", "pocket", "readout", "appliance", "almanac"};   // 4.13: Appliance went; 4.31: Almanac (4)
        for (int d = 1; d < names.length; d++) {          // 4.10: Classic went
            if (d == 3) continue;
            for (int theme = 1; theme <= 2; theme++) {
                RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear()
                        .putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true).putInt("design", d).putInt("theme", theme)
                        .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15")
                        .putString("you_lat", "" + YOU_LAT).putString("you_lon", "" + YOU_LON)
                        .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                        .putString("subject_name", "Big Ben").putString("flow", "1,0,2").apply();
                ctl = Robolectric.buildActivity(MainActivity.class).setup();
                act = ctl.get();
                idle();
                String tag = "30-" + names[d] + (theme == 2 ? "-night" : "-day");
                shot(tag + "-1-home");
                click(byDescription("Moon"));
                idle();
                shot(tag + "-1b-home-moon");
                click(byDescription("Sun"));
                idle();
                click(describedFrom("Continue"));
                waitForPrefix("Sun at ");               // the answer, not "Working it out"
                shot(tag + "-3-when");
                ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.FULL, false);
                idle();
                shot(tag + "-3b-when-full");
                for (View v : all(root())) {                 // 3.9: a run of days opens to its days
                    CharSequence desc = v.getContentDescription();
                    if (desc != null && desc.toString().endsWith("Show the days") && v.isShown()) {
                        v.performClick();
                        idle();
                        shot(tag + "-3e-run-open");
                        break;
                    }
                }
                ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.HALF, false);
                idle();
                click(tab("Day chart"));
                shot(tag + "-3c-day-chart");
                click(tab("All times"));
                click(byDescription("Map look"));
                // 4.11: the looks and colours are thumbnails (here without a network: the squares and swatches)
                assertNotNull(byDescription("Map style: Map, chosen"));
                assertNotNull(byDescription("Map style: Satellite"));
                assertNotNull(byDescription("Map colours: Soft, chosen"));
                shot(tag + "-3d-map-look");
                act.onBackPressed();
                idle();
                click(seeIt());
                idle();
                shot(tag + "-5-viewfinder");
                closeFrameIfOpen();
                waitFor("Open the viewfinder");
                shot(tag + "-4-your-shot");
                act.onBackPressed();
                idle();
                act.onBackPressed();
                idle();
                shot(tag + "-2-subject");
                ctl.pause().stop().destroy();
            }
        }
    }

    /**
     * 3.12 (owner): Line up a street says how high the sun should be; the times follow the choice, Any height shows all.
     * 3.24 (owner: "a line, not a subject; the sun height as a slider"): the pictures of where it sits went.
     */
    @Test public void lineUpWhereTheSunSits() throws Exception {
        waitForPrefix("Sun at ");
        sheetTo(Sheet.FULL);
        assertNull("no pictures of a subject's top", findOrNull("On top"));
        shot("31a-when-height-folded");
        click(describedFrom("More choices: "));                    // 6.39: a filter, folded under its row
        idle();
        shot("31-line-up-any-height");
        // 3.19.4: the slider says what its ticks and red mean (the heights the sun really lines up at), never silent
        assertTrue("the slider explains its shading",
                walk(root(), "Shaded:", true, false) != null);
        // 3.18: the sun's height picked as a range on the slider (two thumbs); no picture lit
        RangeBar rb = (RangeBar) byDescription("Sun height range");
        rb.commit(2.0, 5.0);
        idle();
        assertEquals(4, prefs().getInt("line_sits", 0));
        assertEquals(2f, prefs().getFloat("line_lo", 0), 0.01);
        assertEquals(5f, prefs().getFloat("line_hi", 0), 0.01);
        assertNotNull(walk(root(), "Low · 2° to 5°", true, false));   // 5.0: heights in words
        shot("31c-line-up-angle");
        click(byDescription("Any height: every time it lines up"));
        assertEquals(0, prefs().getInt("line_sits", 0));
        assertNotNull(walk(root(), "Sun at ", true, false));

        // 3.19.3: a real finger, not commit(). The sheet is rebuilt after the lift, never inside the slider's own
        // touch (it removes the slider; the next layout pass then met a null child and the app crashed).
        RangeBar live = (RangeBar) byDescription("Sun height range");
        long t = android.os.SystemClock.uptimeMillis();
        float y = live.getHeight() / 2f;
        // 3.25: a press off a thumb moves nothing, so the finger lands on the high thumb (Any height: at the right end)
        float onThumb = live.getWidth() - 14 * act.getResources().getDisplayMetrics().density;
        live.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN,
                onThumb, y, 0));
        live.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 50, android.view.MotionEvent.ACTION_UP,
                onThumb, y, 0));
        assertNotNull("the slider is still in place right after the lift", live.getParent());
        idle();
        assertTrue("then the sheet is rebuilt", live != byDescription("Sun height range"));
    }

    /** The app opens on Home: two tools, simplest first (3.6: Where to stand is part of Build the shot). */

    private HomeScreen findHome(View v) {
        if (v instanceof HomeScreen) return (HomeScreen) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                HomeScreen h = findHome(g.getChildAt(i));
                if (h != null) return h;
            }
        }
        return null;
    }

    /** 6.29: on Home Back is Android's (its predictive back peeks at the launcher); over Home it is the app's. */
    @Test public void homeLeavesBackToAndroid() throws Exception {
        fresh(null, null, null);
        assertTrue(act.backLeavesApp());
        assertFalse("Home lets Android play its back animation", act.holdsBackForTest());
        click(byDescription("Settings"));
        idle();
        assertTrue("over Home, Back is the app's", act.holdsBackForTest());
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Trip planner"));
        assertFalse(act.holdsBackForTest());
        click(byDescription("Shot planner"));
        idle();
        assertTrue("inside a tool, Back is the app's", act.holdsBackForTest());
    }

    @Test public void opensOnHome() throws Exception {
        fresh(null, null, null);
        assertNotNull(byDescription("Trip planner"));
        assertNotNull(byDescription("Shot planner"));
        assertNull("6.0: no ask box on Home", firstField(root()));
        assertNull("6.0: the street is a branch, not a card", walk(root(), "Line up a street", false, true));
        assertNull(findOrNull("Continue"));
        shot("01-home");
        // 4.28.1 (owner: the name slid away and the orange "where" ran over the orange disc): the page slides under both
        View name = find("SunWhere");
        int[] before = new int[2];
        name.getLocationOnScreen(before);
        for (View v : allViews(root())) if (v instanceof android.widget.ScrollView && v.isShown()) v.scrollTo(0, 400);
        idle();
        int[] after = new int[2];
        name.getLocationOnScreen(after);
        assertEquals("the name stays put", before[1], after[1]);
        shot("01c-home-slid");
        for (View v : allViews(root())) if (v instanceof android.widget.ScrollView && v.isShown()) v.scrollTo(0, 0);
        idle();
        assertTrue("the cards have a size", byDescription("Shot planner").getHeight() > 0);
        boolean night = act.palette().night;
        int design = act.palette().design;   // 3.7: the design's own sun and moon
        assertEquals("the sun's accent is amber", Ui.accentColor(Ui.ACCENT_FOLLOW, false, night, design), act.palette().accent);
        int reveals = Reveal.covers;
        click(find("Moon"));
        waitForPrefix("the moon");
        assertEquals("the moon's accent is violet", Ui.accentColor(Ui.ACCENT_FOLLOW, true, night, design), act.palette().accent);
        // the colours open in a circle from the finger, then the picture of the old screen goes
        assertEquals(reveals + 1, Reveal.covers);
        Reveal.finishAll();
        idle();
        assertFalse(hasReveal(root()));
        shot("01b-home-moon");
        click(find("Sun"));
        assertEquals(Ui.accentColor(Ui.ACCENT_FOLLOW, false, night, design), act.palette().accent);
    }

    /**
     * Each tool is a row: its name and words on the left, its icon on the right; with Continue showing, all three
     * fit the screen without scrolling (owner's sketch, 2026-11-15).
     */

    @Test public void toolCardsAreRowsAndFit() throws Exception {
        goHome();
        assertNotNull(describedFrom("Continue"));
        int[] a0 = new int[2], a1 = new int[2];
        for (String tool : new String[]{"Trip planner", "Shot planner"}) {     // 6.17: two picture cards side by side
            android.widget.LinearLayout card = (android.widget.LinearLayout) byDescription(tool);
            assertEquals(tool, android.widget.LinearLayout.VERTICAL, card.getOrientation());
            assertTrue(tool + ": a picture on top", card.getChildAt(0).getHeight() > 0);
            assertEquals(tool, ((TextView) card.getChildAt(1)).getText().toString().replace("\u00a0·", " ·"));
        }
        byDescription("Trip planner").getLocationInWindow(a0);
        byDescription("Shot planner").getLocationInWindow(a1);
        assertEquals("side by side", a0[1], a1[1]);
        assertTrue("Shot planner on the right", a1[0] > a0[0]);
        int[] at = new int[2];
        View last = byDescription("Shot planner");
        last.getLocationInWindow(at);
        assertTrue("Plan one shot ends on screen: " + (at[1] + last.getHeight()), at[1] + last.getHeight() <= 2340);
        View cont = describedFrom("Continue");
        cont.getLocationInWindow(at);
        assertTrue("Continue ends on screen too (3.24: under the three tools and Now): " + (at[1] + cont.getHeight()),
                at[1] + cont.getHeight() <= 2340);
        shot("01-home");
    }

    /** A fixed accent in Settings stays when the body changes; "Sun and moon" is the default. */
    @Test public void accentSettingSunAndMoon() throws Exception {
        fresh(null, null, null);
        click(byDescription("Settings"));
        assertNotNull(byDescription("Accent: Sun and moon"));
        shot("17b-settings");
        prefs().edit().putInt("accent2", 0).apply();   // Teal, as a pick would save it (the pick restarts the screen)
        act = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        boolean night = act.palette().night;
        assertEquals(Ui.accentColor(0, night), act.palette().accent);
        click(find("Moon"));
        assertEquals("a fixed accent does not follow", Ui.accentColor(0, night), act.palette().accent);
    }

    /** Pictures of the change from the sun to the moon: the reveal halfway, and the tutorial's first card. */
    @Test public void sunToMoonPictures() throws Exception {
        fresh(null, null, null);
        shot("21a-home-sun");
        java.lang.reflect.Field tx = MainActivity.class.getDeclaredField("touchX"), ty = MainActivity.class.getDeclaredField("touchY");
        tx.setAccessible(true);
        ty.setAccessible(true);
        View moon = find("Moon");
        int[] at = new int[2];
        moon.getLocationInWindow(at);
        tx.setFloat(act, at[0] + moon.getWidth() / 2f);
        ty.setFloat(act, at[1] + moon.getHeight() / 2f);
        moon.performClick();                       // 3.13.2: the change between sun and moon plays first
        HomeScreen hs = (HomeScreen) ofType(root(), HomeScreen.class);
        java.lang.reflect.Field mf = HomeScreen.class.getDeclaredField("morph");
        mf.setAccessible(true);
        float[] steps = {0.3f, 0.5f, 0.75f};
        for (int i = 0; i < steps.length; i++) {
            mf.setFloat(hs, steps[i]);
            rawShot("21m" + (char) ('a' + i) + "-home-change");
        }
        int covers = Reveal.covers;                // the change ends, then the colours open in a circle (Reveal)
        for (int i = 0; i < 100 && !prefs().getBoolean("moon", false); i++) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20));
        }
        assertTrue("the moon is chosen after the change", prefs().getBoolean("moon", false));
        assertTrue("the colours then change in a circle", Reveal.covers > covers);
        rawShot("21b-home-moon-after-change");
        Reveal.finishAll();
        idle();

        // The tutorial's pager stays empty in a picture taken by hand (LESSONS.md), so its first picture is drawn alone.
        Tutorial t = new Tutorial(act, act.palette(), () -> { });
        View art = null;
        for (View v : all(t)) if (v.getClass().getName().endsWith("Tutorial$Art")) { art = v; break; }
        assertNotNull(art);
        java.lang.reflect.Field tf = art.getClass().getDeclaredField("t");
        tf.setAccessible(true);
        float[] times = {0.1f, 0.38f, 0.62f, 1f};
        for (int i = 0; i < times.length; i++) {
            tf.setFloat(art, times[i]);
            art.measure(View.MeasureSpec.makeMeasureSpec(912, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY));
            art.layout(0, 0, 912, 1000);
            Bitmap b = Bitmap.createBitmap(912, 1000, Bitmap.Config.ARGB_8888);
            b.eraseColor(act.palette().bg);
            art.draw(new Canvas(b));
            save(b, "22" + (char) ('a' + i) + "-tutorial-sun-or-moon");
        }
    }

    private java.util.List<View> all(View v) {
        java.util.List<View> out = new java.util.ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(allViews(((ViewGroup) v).getChildAt(i)));
        return out;
    }

    private View findCover(View v) {
        for (View x : all(v)) if (x.getClass().getName().endsWith("Reveal$Cover")) return x;
        return null;
    }

    private void rawShot(String name) throws Exception {
        View r = root();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        Bitmap b = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888);
        r.draw(new Canvas(b));
        save(b, name);
    }

    private void save(Bitmap b, String name) throws Exception {
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    /** The ground (3.2): with the subject's ground 20 m above yours, Your shot says so and the viewfinder draws a hill. */
    @Test public void groundHeightOnYourShotAndInTheViewfinder() throws Exception {
        prefs().edit().putFloat("el_" + Math.round(YOU_LAT * 1e4) + "_" + Math.round(YOU_LON * 1e4), 5f)
                .putFloat("el_" + Math.round(SUB_LAT * 1e4) + "_" + Math.round(SUB_LON * 1e4), 25f).apply();
        waitForPrefix("Sun at the far end");
        useSoonest();
        assertTrue(stepBar().equals("Step Your shot"));
        assertNotNull("Your shot names the difference of ground", walk(root(), "20 m lower than the ground at the far end", true, false));
        click(find("Open the viewfinder"));
        shot("24-viewfinder-subject-on-higher-ground");
    }

    /** A building of 40 x 40 m, its middle {@code along} metres the way {@code bearing} looks and {@code side} to the right. */
    private static Buildings.B block(double bearing, double along, double side, double length, double width, double height) {
        double b = Math.toRadians(bearing), ue = Math.sin(b), un = Math.cos(b), ve = Math.cos(b), vn = -Math.sin(b);
        double ce = ue * along + ve * side, cn = un * along + vn * side;
        double[] e = new double[4], n = new double[4];
        int[][] s = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int i = 0; i < 4; i++) {
            e[i] = ce + ue * s[i][0] * length / 2 + ve * s[i][1] * width / 2;
            n[i] = cn + un * s[i][0] * length / 2 + vn * s[i][1] * width / 2;
        }
        return new Buildings.B(e, n, height, false);
    }

    /**
     * 3.14 (owner: a sunset went behind a block): a 120 m tower beyond the subject, on the line, leaves out the low
     * times and When says so; the viewfinder draws it and the street's buildings. Off in Settings, nothing is hidden.
     */
    @Test public void buildingsHideTheLowSun() throws Exception {
        double b = Astro.bearing(YOU_LAT, YOU_LON, SUB_LAT, SUB_LON);
        java.util.List<Buildings.B> list = new java.util.ArrayList<>();
        list.add(block(b, 700, 0, 40, 40, 120));                       // the tower, behind the subject
        for (int i = 0; i < 8; i++) {                                    // a street: blocks either side of the line
            list.add(block(b, 40 + i * 45, -28, 38, 16, 14 + (i * 7) % 12));
            list.add(block(b, 60 + i * 45, 30, 38, 16, 18 + (i * 5) % 10));
        }
        Buildings.keep(new Buildings.Area(YOU_LAT, YOU_LON, b, list));
        Buildings.enabled = true;
        try {
            fresh(YOU, SUB, "1,0,2");
            click(describedFrom("Continue"));
            waitForPrefix("Sun at Big Ben");
            // 6.39: the head says it in a line; which building, and how high, is under Sun height
            assertNotNull("When says a building hides them", walk(root(), "Before then, a building hides the", true, false));
            click(describedFrom("More choices: "));
            idle();
            assertNotNull("When names the building", walk(root(), "120 m tall, hides the sun below", true, false));
            shot("40-when-a-building-hides-the-sun");
            useSoonest();
            click(find("Open the viewfinder"));
            shot("41-viewfinder-buildings");
            // Off in Settings: nothing is hidden, nothing said
            fresh(YOU, SUB, "1,0,2");
            Buildings.set(act, false);
            click(describedFrom("Continue"));
            waitForPrefix("Sun at Big Ben");
            assertNull("Left out, buildings are not named", walk(root(), "A building", true, false));
        } finally {
            Buildings.enabled = false;
            Buildings.keep(null);
        }
    }

    private boolean hasReveal(View v) {
        if (v.getClass().getName().endsWith("Reveal$Cover")) return true;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (hasReveal(((ViewGroup) v).getChildAt(i))) return true;
        }
        return false;
    }

    /** Back walks back through the steps, keeps what was placed, then Home, then leaves the app. */
    @Test public void backStepsThroughEveryTool() throws Exception {
        fresh(null, null, null);
        startTool(Flow.BUILD);
        assertTrue(stepBar().startsWith("Step 1 of 2"));
        shot("02-build-subject-step");
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        // 5.11, 5.13: What is it? says the height it is given and where it came from (no buildings here: its kind's usual)
        waitForPrefix("Building · about 30 m");
        shot("02b-build-subject-height");
        click(find("Next"));
        assertNotNull(ofType(root(), ComposeScreen.class));
        act.onBackPressed();
        idle();
        assertTrue(stepBar().startsWith("Step 1 of 2"));
        assertTrue(prefs().contains("subject_lat"));
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));
        act.onBackPressed();
        idle();
        assertTrue(act.isFinishing());
        // Line up a street starts from the subject too (3.8), then where you stand
        fresh(null, null, null);
        startTool(Flow.LINE);
        assertTrue(stepBar().startsWith("Step 1 of 3"));
        waitFor("Which street?");             // 3.24: the far end of a street, not a subject
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(find("Next"));
        waitFor("Where will you stand?");
        act.tapMap(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON));
        idle();
        click(find("Next"));
        assertTrue(stepBar().startsWith("Step 3 of 3"));
        act.onBackPressed();
        idle();
        act.onBackPressed();
        idle();
        assertTrue(stepBar().startsWith("Step 1 of 3"));
        assertTrue(prefs().contains("you_lat") && prefs().contains("subject_lat"));
    }

    /** The moon chosen on Home: the When step shows only moon answers, and the Day chart only the moon. */
    @Test public void lineUpAStreetMoonOnly() throws Exception {
        fresh(YOU, SUB, "1,1,2");
        click(describedFrom("Continue"));
        waitForPrefix("Moon at Big Ben");
        assertNull(walk(root(), "Sun behind", true, false));
        assertNull(findOrNull("Sun"));          // no sun section heading
        shot("04-when-moon");
        click(tab("Day chart"));
        waitForPrefix("Drag the chart to change the time.");
        shot("04b-when-day-moon");
    }

    /** Switching the body inside a tool recomputes the answers and keeps the step. */
    @Test public void switchBodyInsideATool() throws Exception {
        fresh(YOU, SUB, "1,1,2");
        click(describedFrom("Continue"));
        waitForPrefix("Moon at Big Ben");
        click(byDescription("More"));
        click(byDescription("The sun instead"));
        waitForPrefix("Sun at Big Ben");
        assertNull(walk(root(), "Moon at ", true, false));
        assertTrue(stepBar().startsWith("Step 3 of 3"));
    }

    /** 3.8: "Open the viewfinder" opens the soonest moment at once; Back shows Your shot, then When. */
    @Test public void useTheSoonestGoesToYourShot() throws Exception {
        waitForPrefix("Sun at the far end");
        click(seeIt());
        idle();
        assertNotNull("the viewfinder opens at once", ofType(root(), FrameScreen.class));
        closeFrameIfOpen();
        assertTrue(stepBar().equals("Step Your shot"));
        assertTrue(prefs().getLong("shot_ms", 0) > System.currentTimeMillis());
        waitFor("Open the viewfinder");
        act.onBackPressed();
        idle();
        assertTrue(stepBar().startsWith("Step 3 of 3"));
    }

    /**
     * Coming back after the app was closed: Home offers to continue where the user was. A Where to stand left
     * unfinished before 3.6 continues in Build the shot.
     */
    @Test public void restartOffersContinue() throws Exception {
        fresh(null, SUB, "2,0,2");
        assertNotNull(describedFrom("Continue"));
        waitForPrefix("Big Ben · ");
        click(describedFrom("Continue"));
        assertNotNull(ofType(root(), ComposeScreen.class));
        assertEquals("3,0,1", prefs().getString("flow", null));
    }

    /** The line is drawn: the sheet leads with the soonest moment; Times, Day and the Frame all open; Back steps out. */
    @Test public void answerSheetDayAndFrame() throws Exception {
        waitFor("All times");
        waitForPrefix("Sun at the far end");
        shot("1-answer");
        click(describedFrom("More choices: "));              // 6.40: folded
        assertNotNull(find("At the far end"));
        assertNotNull(find("Pick a date"));
        click(byDescription("Pull the sheet up or down"));   // half to full: the whole list of answers
        shot("1b-answer-full");
        click(byDescription("Pull the sheet up or down"));   // full to peek: the map is free
        shot("1c-answer-peek");
        click(byDescription("Pull the sheet up or down"));

        click(tab("Day chart"));
        waitForPrefix("Drag the chart to change the time.");
        assertNull(walk(root(), "Moon at ", true, false));
        shot("2-day");
        click(tab("All times"));
        waitForPrefix("Open the viewfinder");

        // The Frame: full screen, at the moment of the answer, with the lens keys and the jumps.
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        waitForPrefix("Lined up · ");
        waitForPrefix("35 mm");
        shot("3-frame");
        // 6.54: the lens is a small key between Last time and Next time; a tap lists the lengths
        assertNotNull(byDescription("The last time it lined up from here"));
        click(describedFrom("Lens: 35 mm"));
        shot("3b-frame-lens-list");
        click(describedFrom(root(), "50 mm · "));
        waitForPrefix("50 mm");
        click(byDescription("More: remind me, share, height, turn, help"));     // 6.44: what is done once in a while
        click(describedFrom("Turn the camera"));
        click(byDescription("Sun lined up"));
        waitForPrefix("Lined up · ");                     // 6.6: the band says the time on screen, "Lined up" at the moment
        shot("4-frame-portrait-50mm");
        assertEquals(50f, prefs().getFloat("focal_mm", 0), 0.01);

        // Back closes the Frame, then goes one step back. Nothing is lost: all is saved as you go.
        act.onBackPressed();
        idle();
        assertNull(walk(root(), "Sun lined up", false, true));
        assertTrue(stepBar().equals("Step Your shot"));
        act.onBackPressed();
        idle();
        assertTrue(stepBar().startsWith("Step 3 of 3"));
        assertFalse(act.isFinishing());
    }

    /** With a height, the subject is drawn to scale; the dark theme and a long lens. */
    @Test public void frameWithSubjectHeightAtNight() throws Exception {
        prefs().edit().putFloat("subject_h", 96).putInt("subject_kind", 4).putInt("theme", 2)
                .putFloat("focal_mm", 85).apply();
        open();
        waitForPrefix("Sun behind subject");
        shot("5-answer-dark");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        waitForPrefix("Lined up · ");                          // a sun shot: only the sun's jump (owner, 3.4)
        shot("6-frame-height");
        click(byDescription("Sun lined up"));
        shot("7-frame-moon");
        // The height dialog: Back closes it and nothing changes.
        click(byDescription("More: remind me, share, height, turn, help"));
        shot("7b-frame-menu");
        click(describedFrom("Subject's height"));
        assertNotNull(ShadowDialog.getLatestDialog());
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
        act.onBackPressed();
        idle();
        assertFalse(ShadowDialog.getLatestDialog().isShowing());
        assertNotNull(walk(root(), "Sun lined up", false, true));
        assertEquals(96f, prefs().getFloat("subject_h", 0), 0.01);
    }

    /** 6.44 (a blind run): a look at the moon at night, then Remind me, never makes "Sunset" of an hour with no sun. */
    @Test public void remindMeGoesToTheShotsMoment() throws Exception {
        prefs().edit().putFloat("subject_h", 96).putInt("subject_kind", 4).putBoolean("vf_more", true).apply();
        open();
        waitForPrefix("Sun behind subject");
        useSoonest();
        long sunset = prefs().getLong("shot_ms", 0);
        java.util.TimeZone lon = java.util.TimeZone.getTimeZone("Europe/London");   // after sunset the soonest is tomorrow's
        String day = Fmt.dayShort(act, sunset, lon), next = Fmt.dayShort(act, sunset + 86400000L, lon);
        click(byDescription("Viewfinder: see the shot as the camera will"));
        waitForPrefix("Lined up · ");
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        f.jumpTo(sunset + 6 * 3600000L);
        // 6.46: with the shot's own body shown; the moon shown is reminded of itself (theMoonIsOneTapAway)
        click(byDescription("More: remind me, share, height, turn, help"));
        click(describedFrom("Remind me"));
        waitForPrefix("For your shot, the sun at ");   // no question: the shot's own moment
        Trip.Line l = Trip.loadLines(act).get(0);
        assertFalse("still a sun shot", l.moon);
        assertEquals("at its lined-up moment", sunset, (double) l.timeMs, 60000);
        assertTrue(byDescription("Show the sun").isSelected());
        shot("7c-frame-reminded");
        // 6.44: twenty-two hours on, tomorrow's moment is nearer; Lined up still goes back to the one it came from
        f.jumpTo(sunset + 22 * 3600000L);
        waitForPrefix("22 h after lined up");
        click(byDescription("Back to the lined-up moment"));
        waitForPrefix("Lined up · " + day);
        // 6.45: played there, across midnight, too (the play's own day change had forgotten it)
        click(byDescription("Play the hours"));
        for (int i = 0; i < 40 && f.time() < sunset + 14 * 3600000L; i++)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        click(byDescription("Stop the hours"));
        assertTrue("past midnight", f.time() > sunset + 13 * 3600000L);
        click(byDescription("Back to the lined-up moment"));
        waitForPrefix("Lined up · " + day);
        // at the moment the key by the day goes on to the next one; away from it, back
        assertNull(walk(root(), "Back to the lined-up moment", false, true));
        click(byDescription("The next time it lines up from here"));
        waitForPrefix("Lined up · " + next);
        click(byDescription("Play the hours"));
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        click(byDescription("Stop the hours"));
        shot("7d-frame-played");
        click(byDescription("Back to the lined-up moment"));
        waitForPrefix("Lined up · " + next);
    }

    /** 6.45 (owner: "make the moon easier to find"): one key at the foot turns the picture to it, and the shot's framing stays. */
    @Test public void theMoonIsOneTapAway() throws Exception {
        prefs().edit().putFloat("subject_h", 96).putInt("subject_kind", 4).apply();
        open();
        waitForPrefix("Sun behind subject");
        useSoonest();
        long sunset = prefs().getLong("shot_ms", 0);
        click(byDescription("Viewfinder: see the shot as the camera will"));
        waitForPrefix("Lined up · ");
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        FrameView v = (FrameView) ofType(f, FrameView.class);
        double lat = Double.parseDouble(prefs().getString("you_lat", "0")), lon = Double.parseDouble(prefs().getString("you_lon", "0"));
        long up = -1, down = -1;
        for (long t = sunset; t < sunset + 86400000L; t += 1800000L) {
            double alt = Astro.moon(t, lat, lon)[1];
            if (up < 0 && alt > 15) up = t;
            if (down < 0 && alt < -5) down = t;
        }
        f.jumpTo(up);
        double pan = f.panDeg(), tilt = v.pitch();
        click(byDescription("Show the moon"));
        idle();
        double[] m = Astro.moon(up, lat, lon);
        assertEquals("the picture looks at the moon", 0, FrameMath.diff(m[0], v.lookingAt()), 1);
        assertEquals("the shot's framing is kept", pan, f.panDeg(), 1e-6);
        // 6.52: its key puts it in beside the sun; both lit
        assertTrue(byDescription("Show the moon").isSelected());
        assertTrue(byDescription("Show the sun").isSelected());
        shot("7e-frame-look-at-the-moon");
        android.graphics.RectF back = v.subjectChip();        // the way back to the subject, on the picture
        assertFalse("the subject is out of the picture: a chip says where", back.isEmpty());
        tapAt(v, back.centerX(), back.centerY());
        assertEquals("back at the subject", 0, FrameMath.diff(v.lookingAt(), Astro.bearing(lat, lon, SUB_LAT, SUB_LON)), 1);
        click(byDescription("Show the moon"));                 // out again: the sun alone, as the shot was framed
        idle();
        assertFalse(byDescription("Show the moon").isSelected());
        assertEquals("back as it was framed", tilt, v.pitch(), 0.5);
        assertTrue(byDescription("Show the sun").isSelected());
        // 6.46 (owner: "Remind me for the moon"): looked at, Remind me is for it, as a shot of its own
        click(byDescription("Show the moon"));
        idle();
        double seen = FrameMath.diff(v.lookingAt(), Astro.bearing(lat, lon, SUB_LAT, SUB_LON));
        int kept = Trip.loadLines(act).size();
        click(byDescription("More: remind me, share, height, turn, help"));
        assertNotNull("the row says which", walk(root(), "For the moon at ", true, false));
        shot("7e2-frame-remind-moon");
        click(describedFrom("Remind me"));
        waitForPrefix("The moon at ");
        shot("7e3-frame-reminded-moon");
        assertEquals(kept + 1, Trip.loadLines(act).size());
        Trip.Line ml = Trip.loadLines(act).get(kept);
        assertTrue(ml.moon);
        assertEquals("at the time looked at", up, (double) ml.timeMs, 60000);
        assertEquals("framed on the moon", seen, ml.panDeg, 1);
        assertTrue(Reminders.has(act, Reminders.key(ml.id, true, ml.timeMs)));
        assertEquals("the sun shot stays the shot", sunset, prefs().getLong("shot_ms", 0));
        assertTrue("still looking at the moon", byDescription("Show the moon").isSelected());
        click(byDescription("More: remind me, share, height, turn, help"));
        assertNotNull(describedFrom("Reminder set"));
        act.onBackPressed();
        f.jumpTo(down);
        click(byDescription("More: remind me, share, height, turn, help"));
        click(describedFrom("Remind me"));
        waitForPrefix("The moon is down. It rises ");
        assertEquals("nothing kept for a moon that is down", kept + 1, Trip.loadLines(act).size());
        click(byDescription("Show the moon"));                 // out, then in again
        f.jumpTo(down);
        click(byDescription("Show the moon"));
        waitForPrefix("The moon is down. It rises ");
        shot("7f-frame-moon-down");
        click(find("Go there"));
        idle();
        assertTrue("risen", Astro.moon(f.time(), lat, lon)[1] > 0);
        assertEquals("and looked at", 0, FrameMath.diff(Astro.moon(f.time(), lat, lon)[0], v.lookingAt()), 1);
        click(byDescription("Back to the lined-up moment"));   // the moon's own, framed as the shot
        idle();
        assertEquals(pan, FrameMath.diff(v.lookingAt(), Astro.bearing(lat, lon, SUB_LAT, SUB_LON)), 1);
    }

    /** 6.45: a tap on the scale goes to the time under it; walking has the same time in one line. */
    @Test public void theTimeByATapAndWhileWalking() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        for (int i = 0; i < 100 && !f.linedUp(); i++) idle();
        long t0 = f.time();
        float k = act.getResources().getDisplayMetrics().density;
        TimeRuler scale = (TimeRuler) ofType(f, TimeRuler.class);
        tapAt(scale, scale.getWidth() / 2f - 128 * k, scale.getHeight() * 0.75f);
        assertEquals("two hours to the left is two hours earlier", t0 - 2 * 3600000L, (double) f.time(), 61000);
        assertFalse(f.linedUp());
        scale.draw(new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(scale.getWidth(), scale.getHeight(),
                android.graphics.Bitmap.Config.ARGB_8888)));
        tapAt(scale, scale.getWidth() / 2f + 122 * k, scale.getHeight() * 0.75f);
        assertTrue("a tap by the lined-up tick goes to that very moment", f.linedUp());
        double lat = f.walkMapYou()[0];
        click(byDescription("Move: walk where you stand"));
        idle();
        TimeRuler slim = null;
        for (TimeRuler r : all(f, TimeRuler.class)) if (r.isShown() && r.getHeight() < 60 * k) slim = r;
        assertNotNull("a slim scale while walking", slim);
        long before = f.time();
        slim.dragBy(-64 * k);
        idle();
        assertEquals("an hour later", before + 3600000L, (double) f.time(), 60000);
        assertEquals("you stand where you stood", lat, f.walkMapYou()[0], 1e-9);
        shot("10b-viewfinder-walking-time");
        click(byDescription("Done: stop walking"));
        assertEquals("the time stays", before + 3600000L, (double) f.time(), 60000);
    }

    private void tapAt(View v, float x, float y) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        long t = android.os.SystemClock.uptimeMillis();
        act.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, at[0] + x, at[1] + y, 0));
        act.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, at[0] + x, at[1] + y, 0));
        for (int i = 0; i < 12; i++) { idle(); v.computeScroll(); org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); }
    }

    private static <V extends View> java.util.List<V> all(View v, Class<V> type) {
        java.util.List<V> out = new java.util.ArrayList<>();
        if (type.isInstance(v)) out.add(type.cast(v));
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++)
            out.addAll(all(((android.view.ViewGroup) v).getChildAt(i), type));
        return out;
    }

    /**
     * 3.16 (owner: both layouts, switchable in Settings): the Camera layout. The time over the sky, the lens as a scale,
     * the one orange Lined up key; the key goes to the moment, a tap on the scale changes the lens.
     */
    @Test public void viewfinderCameraLayout() throws Exception {
        prefs().edit().putInt("viewfinder", Ui.VF_CAMERA).putFloat("subject_h", 96).putInt("subject_kind", 4)
                .putFloat("focal_mm", 85).apply();
        open();
        waitForPrefix("Sun behind subject");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameScreen fs = (FrameScreen) ofType(root(), FrameScreen.class);
        for (int i = 0; i < 100 && !fs.linedUp(); i++) idle();
        assertTrue("it opens at the moment", fs.linedUp());
        shot("6c-frame-camera");
        assertNotNull("the shutter is Take the shot (3.19.6)", walk(root(), "Take the shot", false, false));
        assertNull("Save is the shutter now, not a key on top", walk(ofType(root(), FrameScreen.class), "Save", false, false));
        assertNull("the band is the other layout's", walk(root(), "Lined up · ", true, false));
        View scale = walk(root(), "Lens: 85 mm. Tap a length.", false, true);
        assertNotNull(scale);
        int[] at = new int[2];
        scale.getLocationInWindow(at);
        long t0 = android.os.SystemClock.uptimeMillis();
        float y = at[1] + scale.getHeight() / 2f, x = at[0] + 14 * act.getResources().getDisplayMetrics().density;
        act.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        act.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 50, android.view.MotionEvent.ACTION_UP, x, y, 0));
        idle();
        assertNotNull("the widest stop", walk(root(), "Lens: 14 mm. Tap a length.", false, true));
        ((TimeRuler) ofType(root(), TimeRuler.class)).dragBy(-200);                         // the time moves on: the key turns to a ring and says how far
        idle();
        assertNull("6.6.1: no second clock time", walk(root(), "Lined up at ", true, false));
        assertFalse("off the moment", ((FrameScreen) ofType(root(), FrameScreen.class)).linedUp());
        shot("6d-frame-camera-later");
        click(byDescription("Sun lined up"));
        assertTrue("at the moment", ((FrameScreen) ofType(root(), FrameScreen.class)).linedUp());
        act.onBackPressed();
        idle();
        assertNull(ofType(root(), FrameScreen.class));
    }

    /** 3.16: the Answer band (the default) names the moment in the band; Settings switches the layout. */
    @Test public void viewfinderLayoutIsASetting() throws Exception {
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        waitForPrefix("Lined up · ");
        assertNotNull(walk(root(), "Sun lined up", false, true));
        assertNull("no camera key in the band layout", walk(root(), "Take the shot", false, false));
        assertEquals(Ui.VF_BAND, Ui.viewfinder(act));
        prefs().edit().putInt("viewfinder", Ui.VF_CAMERA).apply();
        assertEquals(Ui.VF_CAMERA, Ui.viewfinder(act));
    }

    /** A step that asks for a point says when it has it, and what Next does (3.3). */
    @Test public void pointStepsSayTheyAreSet() throws Exception {
        act.onBackPressed();                              // from When to Your subject, both points set
        idle();
        assertTrue(stepBar().startsWith("Step 2 of 3"));
        assertNull(findOrNull("Where will you stand?"));
        assertNotNull(walk(root(), "You stand ", true, false));          // 6.40: said once, in the title
        act.onBackPressed();
        idle();
        assertTrue(stepBar().startsWith("Step 1 of 3"));
        assertNull(findOrNull("Which street?"));
        assertNotNull(walk(root(), "The street's far end", true, false));      // 3.24: a street's far end, not a subject
        assertNotNull(find("Next"));
    }

    /** Your shot shows the shot as a picture; a tap opens the viewfinder. Also for the moon and Behind you. */
    @Test public void yourShotShowsTheShot() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        View pic = byDescription("Your shot as a picture");
        assertTrue(pic.isClickable());
        shot("07b-your-shot-picture");
        click(pic);
        assertNotNull(ofType(root(), FrameScreen.class));
        act.onBackPressed();
        idle();
        // The moon, behind you (the body at your back): the picture is built for it and draws.
        act.onBackPressed();                                // to When
        idle();
        click(byDescription("More"));
        click(byDescription("The moon instead"));
        click(describedFrom("More choices: "));             // 6.40: folded
        click(find("Behind you"));
        waitForPrefix(" behind you");
        View use = seeItOrNull();
        if (use != null && use.isEnabled()) {
            click(use);
            closeFrameIfOpen();
            FrameView moonPic = (FrameView) byDescription("Your shot as a picture");
            Bitmap b = Bitmap.createBitmap(1080, 360, Bitmap.Config.ARGB_8888);
            moonPic.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY));
            moonPic.layout(0, 0, 1080, 360);
            moonPic.draw(new Canvas(b));
            float[] mq = moonPic.moonOnScreen();
            assertTrue("the moon is at your back, not in the picture", mq == null || !moonPic.frameRect().contains(mq[0], mq[1]));
        }
    }

    /** The moon has one more setting in Build the shot: how full it must be (3.6, from Where to stand). */
    @Test public void buildTheShotMoonHowFull() throws Exception {
        fresh(null, SUB, "3,1,1");
        click(describedFrom("Continue"));
        assertNotNull(ofType(root(), ComposeScreen.class));
        assertNotNull(describedFrom("More choices: Moonset · Half or more"));
        click(describedFrom("More choices: "));
        assertNotNull(byDescription("How full: Half or more"));
        pick("How full", "Any");
        assertEquals(0, prefs().getInt("moon_full", 1));
        assertNotNull(describedFrom("More choices: Moonset · any moon"));
    }

    /**
     * Where the sun sits (3.6, from Where to stand): three keys that snap the body there; dragging it yourself
     * lights none. The distance slider in Settings gives the subject its size, and On top stays on top.
     */
    @Test public void buildTheShotWhereTheSunSits() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        click(describedFrom("More choices: "));                // 3.10: the card pulled up shows Where the sun sits
        assertNotNull(byDescription("Where the sun sits: On top"));
        double top = cs.bodyPlace()[1];
        click(find("Horizon"));
        assertEquals(0, prefs().getInt("stand_place", 2));
        assertTrue("on the horizon is lower: " + cs.bodyPlace()[1] + " < " + top, cs.bodyPlace()[1] < top);
        assertEquals(0, cs.bodyPlace()[0], 1e-9);
        click(find("Middle"));
        double middle = cs.bodyPlace()[1];
        assertTrue(middle < top);
        shot("17f-build-where-it-sits");
        // Drag the body: no key is lit any more
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0], body[1], body[0] + 30 * k, body[1] - 40 * k);
        assertNotNull(byDescription("Where the sun sits: where you put it"));
        // On top, then farther: the subject is smaller, the sun still on its top (lower in the sky)
        click(find("On top"));
        double near = cs.bodyPlace()[1];
        SeekBar sb = (SeekBar) byDescription("Distance from the subject");
        java.lang.reflect.Field lf = SeekBar.class.getDeclaredField("mOnSeekBarChangeListener");
        lf.setAccessible(true);
        SeekBar.OnSeekBarChangeListener l = (SeekBar.OnSeekBarChangeListener) lf.get(sb);
        sb.setProgress(90);
        l.onProgressChanged(sb, 90, true);
        l.onStopTrackingTouch(sb);
        idle();
        assertTrue("farther: the top is lower: " + cs.bodyPlace()[1] + " < " + near, cs.bodyPlace()[1] < near);
        assertNotNull(byDescription("Where the sun sits: On top"));
        for (int i = 0; i < 100 && walk(root(), " km", true, false) == null; i++) {
            Thread.sleep(50);
            idle();
        }
        assertNotNull("the distance follows the slider", walk(root(), " km", true, false));
    }

    /** Search: results set the subject; an empty answer and no connection each say what to do next. */
    @Test public void searchSetsTheSubject() throws Exception {
        fresh(null, null, null);
        startTool(Flow.BUILD);
        click(byDescription("Search a place"));
        SearchScreen s = (SearchScreen) ofType(root(), SearchScreen.class);
        assertNotNull(s);
        s.show(null);
        waitForPrefix("Check the connection");
        s.show(new java.util.ArrayList<>());
        waitForPrefix("Nothing found");
        s.show(Places.parse("[{\"name\":\"Tower Bridge\",\"display_name\":\"Tower Bridge, London, England\","
                + "\"lat\":\"51.5055\",\"lon\":\"-0.0754\"}]"));
        shot("11-search");
        // 5.11: three searches together, grouped by city, the city named in the words first
        s.showFor("Riyadh, Kingdom Tower", Places.merge(Places.parseWiki(res("search/riyadh-wiki.json")),
                Places.parse(res("search/riyadh-nominatim.json")), Places.parsePhoton(res("search/riyadh-photon.json"))));
        idle();
        assertNotNull(find("Riyadh, Saudi Arabia"));
        assertNotNull(describedFrom("Kingdom Centre, "));
        shot("11b-search-grouped");
        s.show(Places.parse("[{\"name\":\"Tower Bridge\",\"display_name\":\"Tower Bridge, London, England\","
                + "\"lat\":\"51.5055\",\"lon\":\"-0.0754\"}]"));
        click(describedFrom("Tower Bridge, "));
        assertNull(ofType(root(), SearchScreen.class));
        assertEquals(51.5055, Double.parseDouble(prefs().getString("subject_lat", "0")), 1e-9);
        assertEquals("Tower Bridge", prefs().getString("subject_name", null));
        // Back from the search closes it and changes nothing.
        click(byDescription("Search a place"));
        act.onBackPressed();
        idle();
        assertNull(ofType(root(), SearchScreen.class));
        assertFalse(act.isFinishing());
    }

    /** Clear lives behind the three dots and can be undone. */
    @Test public void clearAndUndo() throws Exception {
        waitFor("All times");
        click(byDescription("More"));
        idle();
        click(byDescription("Clear"));
        idle();
        waitFor("Which street?");         // 3.8: cleared, the line starts again from its far end (3.24)
        assertFalse(prefs().contains("you_lat"));
        click(find("Undo"));
        assertEquals(YOU_LAT, Double.parseDouble(prefs().getString("you_lat", "0")), 1e-9);
        waitFor("All times");
    }

    /** No network here: saving must still work at once, under a number name. */
    private void offline() {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) act.getSystemService(Context.CONNECTIVITY_SERVICE);
        shadowOf(cm).setActiveNetworkInfo(null);
    }

    /** 3.35: Your shot has a Photo key and the shot's photos; Share offers a picture; Trip can share its card. */
    /** 4.27 (owner): a landmark the planner could not place waits in its trip under To plan; Plan it opens Find the spot. */
    @Test public void tripKeepsLandmarksToPlan() throws Exception {
        fresh(null, null, null);
        Context app = RuntimeEnvironment.getApplication();
        Trip.TripDef t = Trip.addTrip(app, "Seville, Feb 1 to 5", System.currentTimeMillis(), 5);
        Trip.Line todo = new Trip.Line("todo", "Giralda", 37.38615, -5.9926, 37.38615, -5.9926, 0);
        todo.subjectName = "Giralda";
        todo.height = 87;
        todo.kind = 4;
        todo.trip = t.id;
        todo.todo = true;
        todo.city = "Seville";
        Trip.Line saved = Trip.addShot(app, todo);
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1)
                .putBoolean("trip_reading", false).commit();
        click(byDescription("Saved"));
        idle();
        click(tab("Trips"));
        openTrip();
        idle();
        assertNotNull(find("To plan"));
        assertNotNull(byDescription("Plan Giralda by hand"));
        shot("13h-trip-to-plan");
        click(byDescription("Plan Giralda by hand"));
        idle();
        assertEquals("the shot saved there takes its place", saved.id, prefs().getString("origin_shot", null));
        assertTrue(stepBar(), stepBar().contains("The sun"));
        // 4.28.2 (owner: "from the planner with the dates defined, I expect the spots to be limited to the dates"): every
        // spot falls on the trip's days, not the coming year
        java.lang.reflect.Method win = MainActivity.class.getDeclaredMethod("findWindow");
        win.setAccessible(true);
        long[] w = (long[]) win.invoke(act);
        assertNotNull(w);
        assertTrue("five days at most: " + w[1], w[1] <= 5);
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        for (int i = 0; i < 400 && walk(root(), "Working it out", true, false) != null; i++) idle();
        java.lang.reflect.Field runs = MainActivity.class.getDeclaredField("findRuns");
        runs.setAccessible(true);
        @SuppressWarnings("unchecked") java.util.List<Spots.Run> got = (java.util.List<Spots.Run>) runs.get(act);
        assertNotNull(got);
        for (Spots.Run r : got) for (Spots.Spot sp : r.days)
            assertTrue("on the trip's days", sp.timeMs >= t.start && sp.timeMs < t.start + 5 * Spots.DAY);
        act.onBackPressed();                                   // back to How you want it
        idle();
        // 4.27.1 (owner: "pressed back, it followed the process steps"): Back goes back to the trip's book, not Your subject
        act.onBackPressed();
        idle();
        assertNotNull("back in the trip", find("To plan"));
        assertNotNull(byDescription("Plan Giralda by hand"));
        assertNull("the planning was let go", prefs().getString("origin_shot", null));
    }

    /** 4.27.1 (owner: "it only gave one subject in left out"): every idea left out is kept, two of one landmark included. */
    @Test public void everyIdeaLeftOutIsKept() {
        Planner.Plan plan = new Planner.Plan();
        Planner.Idea set = new Planner.Idea();
        set.name = "Giralda";
        set.light = Spots.SETS;
        Planner.Idea rise = set.copy();
        rise.light = Spots.RISES;
        Planner.Idea moon = set.copy();
        moon.moon = true;
        plan.leave(set, "a building hides it");
        plan.leave(rise, "on water");
        plan.leave(moon, "never half lit");
        plan.leave(set.copy(), "again");
        assertEquals(3, plan.leftOutIdeas.size());
        assertEquals(3, plan.leftOutWhy.size());
        assertEquals("Sunrise · on top", Planner.intent(rise));
    }

    /** 4.23 (owner): a saved shot opened and changed asks Replace it or New shot, never saving a copy silently. */
    @Test public void changedSavedShotAsksReplaceOrNew() throws Exception {
        offline();
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Save this shot"));
        waitForPrefix("Saved as Shot 1");
        Trip.Line first = Trip.loadLines(act).get(0);
        goHome();
        click(byDescription("Saved"));
        waitFor("Shot 1");
        click(describedFrom("Open Shot 1"));
        idle();
        long later = first.timeMs + 86_400_000L;
        act.saveShot(later);                                   // the viewfinder's Save at another moment
        idle();
        android.app.AlertDialog ask = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(ask);
        assertTrue(ask.isShowing());
        ask.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();   // Replace it
        idle();
        assertEquals("replaced, not copied", 1, Trip.loadLines(act).size());
        assertEquals(first.id, Trip.loadLines(act).get(0).id);
        assertEquals(later, Trip.loadLines(act).get(0).timeMs);
        act.saveShot(later + 86_400_000L);
        idle();
        android.app.AlertDialog again = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(again.isShowing());
        again.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).performClick();   // New shot
        idle();
        assertEquals("a new shot beside it", 2, Trip.loadLines(act).size());
    }

    @Test public void photoRowAndShareCard() throws Exception {
        offline();
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Save this shot"));
        waitForPrefix("Saved as Shot 1");
        assertNotNull(byDescription("Add a result photo"));
        Trip.Line l = Trip.loadLines(act).get(0);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(300, 200, android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF2E4A7A);
        java.io.File f = new java.io.File(act.getCacheDir(), "t.jpg");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
            b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, o);
        }
        assertNotNull(Photos.add(act, l.id, android.net.Uri.fromFile(f)));
        goHome();
        click(byDescription("Saved"));
        waitFor("Shot 1");
        click(describedFrom("Open Shot 1"));                   // opens Your shot again, with the photo on it
        idle();
        assertNotNull(describedFrom("Result photo 1"));
        shot("16-your-shot-photo");
        sheetTo(Sheet.FULL);                                   // 4.0: the keys, Your photos and the other tool
        idle();
        assertNotNull(byDescription("Add a result photo"));
        shot("16b-your-shot-pulled-up");
        sheetTo(Sheet.HALF);                                   // Back from a full sheet only lowers it
        act.onBackPressed();                                   // back to Saved
        idle();
        click(tab("Trips"));
        openTrip();
        idle();
        assertNotNull(byDescription("Share the trip"));   // 4.17: one Share key in the trip's head
        assertNotNull(walk(root(), "Change the plan", false, false));
        shot("13b-trip-guide");
        for (View v : allViews(root())) if (v instanceof android.widget.ScrollView && v.isShown()) {
            android.widget.ScrollView sv = (android.widget.ScrollView) v;
            sv.scrollTo(0, Math.max(0, sv.getChildAt(0).getHeight() - sv.getHeight()));
        }
        idle();
        shot("13d-trip-guide-shots");
        // 4.20 (owner): Change the plan opens the trip's own shots to change, and Back goes back to the trip, not Home
        click(walk(root(), "Change the plan", false, false));
        idle();
        assertNotNull(walk(root(), "Save the changes", true, false));
        assertNotNull(find("City and days"));
        shot("13e-trip-change-the-plan");
        act.onBackPressed();
        idle();
        assertNotNull("Back is the trip", byDescription("Share the trip"));
        // 4.21 (owner: "edit each shot … and save in the same trip"): Edit on a shot's card, change it, save it back
        String before = Trip.loadLines(act).get(0).id;
        quickEdit();
        idle();
        assertNotNull(find("Edit the shot"));
        click(describedFrom("More choices: "));                  // 4.30: the sliders are folded under More choices
        idle();
        RangeBar dist = (RangeBar) byDescription("Distance");
        assertNotNull(dist);
        shot("13f-trip-edit-shot");
        // 4.25 (audit on the phone: dragging the distance crashed the app): drag both sliders, as a finger does
        for (double[] r : new double[][]{{10, 60}, {0, 100}, {55, 56}, {90, 100}}) {
            ((RangeBar) byDescription("Distance")).commit(r[0], r[1]);
            idle();
        }
        View hbar = byDescription("Sun height");
        if (hbar == null) hbar = byDescription("Moon height");
        if (hbar != null) {
            ((RangeBar) hbar).commit(0, 40);
            idle();
            ((RangeBar) byDescription("Distance")).commit(20, 80);
            idle();
        }
        click(find("On top"));
        idle();
        ((RangeBar) byDescription("Distance")).commit(5, 95);
        idle();
        shot("13g-trip-edit-on-top");
        click(find("Moon"));
        idle();
        ((RangeBar) byDescription("Distance")).commit(30, 70);
        idle();
        click(find("Sun"));
        idle();
        click(find("Horizon"));                                // works on any day, whatever the hour the test runs
        idle();
        View saveIt = walk(root(), "Save to the trip", false, false);
        assertNotNull(saveIt);
        click(saveIt);
        idle();
        assertNotNull("saved, back in the trip", byDescription("Share the trip"));
        assertEquals("the same shot, kept in the trip", before, Trip.loadLines(act).get(0).id);
        quickEdit();
        idle();
        act.onBackPressed();                                   // Back from the edit page: the trip, nothing changed
        idle();
        assertNotNull(byDescription("Share the trip"));
    }

    /** Publish on Your shot works with no network: the shot waits in the outbox and the row says so (server 0.1). */
    @Test public void publishWaitsOffline() throws Exception {
        offline();
        Social.setBase(act, "http://127.0.0.1:9");               // nothing listens: no network
        prefs().edit().putString("social_token", "tok-tok-tok-tok-tok-tok").putString("social_name", "Sara").commit();
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Save this shot"));
        waitForPrefix("Saved as Shot 1");
        // 4.0: Publish is under Share (it was its own row); 6.39: the third choice, the file last
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        idle();
        shot("17e-share-list");
        click(describedFrom("Publish online"));                  // 6.39: the app's own list
        idle();
        // 6.40: a page of its own: the photo, the words, who sees it, Publish
        waitFor("Say something about it");
        shot("17f-publish-page");
        click(byDescription("Who sees it: Everyone"));
        click(byDescription("Anyone with the link"));
        click(find("Publish"));
        waitFor("It waits for a network");
        shot("17g-publish-waits");
        click(find("Done"));
        String id = Trip.loadLines(act).get(0).id;
        for (int i = 0; i < 100 && Social.status(act, id) == null; i++) Thread.sleep(20);
        assertEquals("Waiting for a network to publish.", Social.status(act, id));
        waitFor("Waiting for a network to publish.");
        shot("17-your-shot-publish-waiting");
    }

    /** 4.1: five tabs at the foot of the top-level screens; each opens its screen, Plan and Back come Home. */
    @Test public void fiveTabs() throws Exception {
        goHome();
        idle();
        assertNotNull(byDescription("Plan"));
        shot("50a-tabs-plan");
        click(byDescription("Saved"));
        idle();
        shot("50b-tabs-saved");
        click(byDescription("People"));
        idle();
        shot("50c-tabs-people");
        click(byDescription("Settings"));
        idle();
        shot("50d-tabs-settings");
        click(byDescription("Now, the light where you are"));
        idle();
        assertEquals("Step Now", describedFrom("Step ").getContentDescription().toString());
        assertNotNull("the tabs show on Now", byDescription("Plan"));
        shot("50e-tabs-now");
        click(byDescription("Plan"));
        idle();
        assertNotNull("Plan is Home", byDescription("Shot planner"));
        click(byDescription("Saved"));
        idle();
        act.onBackPressed();                                   // Back from a tab over Home: Home
        idle();
        assertNotNull(byDescription("Shot planner"));
        startTool(Flow.LINE);               // inside a tool the tabs step aside
        idle();
        View plan = walk(root(), "Plan", false, true);
        assertTrue("no tabs inside a tool", plan == null || !plan.isShown());
    }

    // ---- People (3.37) ----

    private void signedInAs(String name, String base) {
        prefs().edit().putString("social_token", "tok-tok-tok-tok-tok-tok").putString("social_name", name).commit();
        Social.setBase(act, base);
    }

    private android.widget.EditText firstField(View v) {
        if (!v.isShown()) return null;   // 5.0: Home's ask box lies hidden under the tabs' pages
        if (v instanceof android.widget.EditText) return (android.widget.EditText) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText f = firstField(g.getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    /**
     * The AI planner (4.1): the card on Home, the form, a question back, the plan in two groups (sun, moon) worked out
     * by the app, Another day and Remove, Save the trip into Saved under the city; Back steps out.
     */
    /**
     * 4.8 (owner, phone screenshots): the camera dialog's fields were white on white, the Phone / Camera switch did not show
     * the change, the sensor list opened beneath the dialog; and several cameras can be taken at once.
     */
    @Test public void plannerCamerasDialogAndSeveral() throws Exception {
        fresh(null, null, null);
        goHome();
        click(byDescription("Trip planner"));
        waitFor("Make the plan");
        click(describedFrom("Camera, light and plans"));   // 6.39: folded under one row
        idle();
        click(find("Add a camera"));
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        View form = d.getWindow().getDecorView();
        java.util.List<android.widget.EditText> fields = new java.util.ArrayList<>();
        for (View v : allViews(form)) if (v instanceof android.widget.EditText) fields.add((android.widget.EditText) v);
        assertFalse(fields.isEmpty());
        for (android.widget.EditText f : fields)
            assertEquals("a field writes in the app's ink, never white on a light dialog", act.palette().text, f.getCurrentTextColor());
        View phone = walk(form, "Phone", false, false), camera = walk(form, "Camera", false, false);
        assertTrue(phone.isSelected());
        camera.performClick();
        idle();
        assertTrue("the switch shows the change at once", camera.isSelected());
        assertFalse(phone.isSelected());
        View sensor = walk(form, "Sensor: Full frame", false, false);
        assertNotNull("the sensor is a key in the dialog", sensor);
        sensor.performClick();
        idle();
        android.app.Dialog list = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue("the sensor list opens as its own dialog, on top", d != list);
        list.dismiss();
        d.dismiss();
        idle();

        // two cameras, both taken: the plan uses both, and a shot says which camera to take
        Cameras.Camera a7c = new Cameras.Camera();
        a7c.name = "A7C";
        a7c.lenses = Cameras.parseLenses("24-200");
        Cameras.Camera ph = Cameras.usualPhone();
        Cameras.save(act, java.util.Arrays.asList(ph, a7c));
        Cameras.chooseSet(act, java.util.Arrays.asList(0));
        act.onBackPressed();
        idle();
        click(byDescription("Trip planner"));
        waitFor("Make the plan");
        click(describedFrom("Camera, light and plans"));
        idle();
        click(byDescription("A7C, not ticked. Tap to tick it"));
        assertEquals(java.util.Arrays.asList(0, 1), Cameras.chosenSet(act, 2));
        assertNotNull(findOrNull("Together 14 to 200 mm, full frame."));
        shot("41c-planner-cameras");
        click(byDescription("My phone, ticked. Tap to leave it out"));
        click(byDescription("A7C, ticked. Tap to leave it out"));
        waitForPrefix("Tick at least one camera");
        assertEquals(java.util.Arrays.asList(1), Cameras.chosenSet(act, 2));
    }

    /** 4.9: Settings is a page of cards; a ? opens what a setting does in a bubble; Back closes the bubble, then Settings. */
    @Test public void settingsPageOfCards() throws Exception {
        fresh(null, null, null);
        goHome();
        click(byDescription("Settings"));
        assertNotNull(find("Look"));
        assertNotNull(find("Map"));
        assertNotNull(find("Claude"));
        assertNotNull(find("Guides and tours"));
        shot("54-settings-top");
        click(byDescription("What Design does"));
        assertNotNull("a bubble opens", Ui.openBubble);
        assertTrue(Ui.openBubble.isShowing());
        Ui.openBubble.dismiss();
        idle();
        // 6.41: buildings and the weather are rows of Map; the account is made in the one form, its email line under it
        assertNotNull(find("Count buildings"));
        assertNotNull(find("Weather on planned shots"));
        click(find("Make an account"));
        assertTrue("the account form over Settings", OverPage.isOpen(act));
        assertNotNull(find("Without it, a lost password cannot be reset."));
        assertNull("only to sign in", walk(root(), "Forgot password", false, false));
        shot("54b-settings-account");
        act.onBackPressed();
        idle();
        click(find("I have an account"));
        assertNotNull(find("Forgot password"));
        act.onBackPressed();
        idle();
        assertFalse(OverPage.isOpen(act));
        // 6.41: covers are drawn through the server too, so taking the key away leaves them on
        Covers.setKey(act, Covers.CLAUDE, "sk-ant-test");
        Covers.setSource(act, Covers.CLAUDE);
        click(byDescription("Plan"));
        click(byDescription("Settings"));
        click(find("Remove the key"));
        assertEquals("", Covers.ownKey(act));
        assertTrue("covers stay on", Covers.on(act));
        android.widget.ScrollView sv = null;
        for (View v : allViews(root())) if (v instanceof android.widget.ScrollView && v.isShown() && walk(v, "Guides and tours", false, false) != null) sv = (android.widget.ScrollView) v;
        assertNotNull(sv);
        sv.scrollTo(0, 100000);
        idle();
        shot("55-settings-bottom");
        click(byDescription("Show the guides and tours"));
        shot("55b-settings-guides");
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));
    }

    /** 5.31.1 (owner, Now): no empty band over the chart; 6.33: no "Pull up" line at all, and the half height holds the chart. */
    @Test public void nowPullLineLeavesNoGap() throws Exception {
        fresh(null, null, null);
        prefs().edit().putString("here_lat", "51.5033").putString("here_lon", "-0.1196").apply();
        goHome();
        click(byDescription("Now, the light where you are"));
        waitFor("Look through the camera");
        sheetTo(Sheet.PEEK);
        idle();
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        java.lang.reflect.Field mf = Sheet.class.getDeclaredField("more"), sf = Sheet.class.getDeclaredField("scroll");
        mf.setAccessible(true);
        sf.setAccessible(true);
        View more = (View) mf.get(sheet), scroll = (View) sf.get(sheet);
        sheet.setInsets(0, 300);
        idle();
        if (more.getVisibility() == View.VISIBLE)
            assertEquals("the scroll ends on the Pull up line", 0, ((android.widget.LinearLayout.LayoutParams) scroll.getLayoutParams()).bottomMargin);
        // 6.33 (owner: "this button is useless, remove it, and the graph is squeezed"): never the line on Now, and at
        // half height the whole chart shows above the bar
        assertEquals("6.33: no Pull up line on Now", View.GONE, more.getVisibility());
        sheetTo(Sheet.HALF);
        idle();
        assertEquals(View.GONE, more.getVisibility());
        int[] sat = new int[2], cat = new int[2];
        sheet.getLocationInWindow(sat);
        View chartV = ofType(root(), DayChart.class);
        chartV.getLocationInWindow(cat);
        assertTrue("6.33: the whole chart over the bar at half height",
                cat[1] + chartV.getHeight() <= sat[1] + sheet.getHeight() - 300);
        shot("56b-now-half-phone-bar");
        sheetTo(Sheet.FULL);
        idle();
        assertEquals("pulled up, the scroll stops above the bar", 300, ((android.widget.LinearLayout.LayoutParams) scroll.getLayoutParams()).bottomMargin);
    }

    /** 6.50 (owner, a moon passing overhead: "is this path normal?"): Now's paths are the sky from above, height counted. */
    @Test public void nowDrawsAMoonThatPassesOverhead() throws Exception {
        fresh(null, null, null);
        prefs().edit().putString("here_lat", "24.455").putString("here_lon", "39.63").apply();
        goHome();
        click(byDescription("Now, the light where you are"));
        waitFor("Look through the camera");
        click(byDescription("Sun, moon or both: Both"));
        idle();
        click(walk((View) root(), "Moon", false, true));
        idle();
        java.lang.reflect.Field cf = MainActivity.class.getDeclaredField("cursorMs"), tf = MainActivity.class.getDeclaredField("tz");
        cf.setAccessible(true);
        tf.setAccessible(true);
        tf.set(act, java.util.TimeZone.getTimeZone("Asia/Riyadh"));
        java.lang.reflect.Method build = MainActivity.class.getDeclaredMethod("buildSheet");
        build.setAccessible(true);
        long day = 1798146000000L;                       // Dec 25, 2026, 00:00 in Riyadh
        String[] names = {"71-now-moon-0539", "71-now-moon-0120", "71-now-moon-2100"};
        long[] at = {day + 339 * 60000L, day + 80 * 60000L, day + 21 * 3600000L};
        for (int i = 0; i < at.length; i++) {
            cf.setLong(act, at[i]);
            build.invoke(act);
            for (int j = 0; j < 6; j++) idle();
            shot(names[i]);
        }
        // 6.51 (owner: "in 3D?"): on a tilted map the paths stand up over it
        java.lang.reflect.Field mf = MainActivity.class.getDeclaredField("map");
        mf.setAccessible(true);
        GeoMap gm = (GeoMap) mf.get(act);
        java.lang.reflect.Method centre = MainActivity.class.getDeclaredMethod("centreDayShown");
        centre.setAccessible(true);
        gm.testTilt = 55;
        for (int i = 0; i < 4; i++) {
            if (i == 2) {
                click(byDescription("Sun, moon or both: Moon"));
                idle();
                click(walk((View) root(), "Both", false, true));
                idle();
            }
            cf.setLong(act, i == 3 ? day + 15 * 3600000L : at[i == 2 ? 1 : i]);
            build.invoke(act);
            for (int j = 0; j < 4; j++) idle();
            centre.invoke(act);
            for (int j = 0; j < 6; j++) idle();
            float[] r = act.dayRoomForTest();
            assertTrue("the top of the sky is under the masthead", r[4] - r[2] >= r[5]);
            shot("71-now-tilted-" + i);
        }
        gm.testTilt = 0;
        java.lang.reflect.Method rise = MainActivity.class.getDeclaredMethod("nextRise", long.class, boolean.class);
        rise.setAccessible(true);
        long early = (long) rise.invoke(act, day + 80 * 60000L, false), late = (long) rise.invoke(act, day + 339 * 60000L, false);
        assertEquals("one sunrise, whenever it is asked", early, late, 60000);
    }

    /** 5.31.1 (owner: "pressing go to my location doesn't drag the pin"): on Now the key moves where it looks from. */
    @Test public void nowLocationKeyMovesThePin() throws Exception {
        fresh(null, null, null);
        prefs().edit().putString("here_lat", "51.5033").putString("here_lon", "-0.1196").apply();
        android.app.Application app = (android.app.Application) RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        android.location.LocationManager lm = (android.location.LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        android.location.Location l = new android.location.Location(android.location.LocationManager.GPS_PROVIDER);
        l.setLatitude(26.28);
        l.setLongitude(50.21);
        l.setTime(System.currentTimeMillis());
        shadowOf(lm).setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true);
        shadowOf(lm).simulateLocation(l);
        goHome();
        click(byDescription("Now, the light where you are"));
        waitFor("Look through the camera");
        click(byDescription("Go to my location"));
        idle();
        assertEquals(26.28, Double.parseDouble(prefs().getString("here_lat", "0")), 0.001);
        assertEquals(50.21, Double.parseDouble(prefs().getString("here_lon", "0")), 0.001);
    }

    /**
     * 4.10 (owner): Now shows the sun and the moon together by default; its notes show only when the sheet is pulled all the
     * way up; the camera's view opens with both; the viewfinder's Both key turns the other body on and off.
     */
    /** 6.56 (owner: "I want terrain shadows"): the hills shade the map as the time moves, and Now says when they hide the sun. */
    @Test public void theHillsShadeTheMap() throws Exception {
        Terrain.enabled = true;
        Terrain.testSource = TerrainTest.ridge(500, 900);             // a north-south ridge at 8 E
        try {
            fresh(null, null, null);
            double lon = TerrainTest.LON - 2600 / Terrain.metres(TerrainTest.LAT) * 360;    // 2.6 km west of it: no early sun
            prefs().edit().putString("here_lat", "" + TerrainTest.LAT).putString("here_lon", "" + lon).putBoolean("now_both", true).apply();
            goHome();
            click(byDescription("Now, the light where you are"));
            waitFor("Look through the camera");
            java.util.Calendar c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            c.set(java.util.Calendar.HOUR_OF_DAY, 8);
            c.set(java.util.Calendar.MINUTE, 30);
            act.nowAtForTest(c.getTimeInMillis());
            for (int i = 0; i < 60 && (act.terrainForTest() == 0 || walk(root(), "behind the hills until", true, false) == null); i++) {
                Thread.sleep(50);
                idle();
            }
            shot("90-terrain-morning");
            assertTrue("the map is shaded", act.terrainForTest() > 0.02);
            assertNotNull("and Now says so", walk(root(), "behind the hills until", true, false));
            assertNotNull("with its credit", walk(root(), "Terrain: Mapzen", true, false));
            // the time moves to noon: the sun is over the ridge, and the words go
            c.set(java.util.Calendar.HOUR_OF_DAY, 11);
            act.nowAtForTest(c.getTimeInMillis());
            for (int i = 0; i < 20; i++) { Thread.sleep(40); idle(); }
            shot("91-terrain-noon");
            assertNull(walk(root(), "behind the hills until", true, false));
            // off in Settings: nothing is shaded
            Shadows.set(act, false);
            act.nowAtForTest(c.getTimeInMillis() - 9000000L);
            for (int i = 0; i < 10; i++) { Thread.sleep(30); idle(); }
            assertEquals(0, act.terrainForTest(), 0);
            Shadows.set(act, true);
        } finally {
            Terrain.enabled = false;
            Terrain.testSource = null;
        }
    }

    @Test public void nowShowsBothAndHidesItsNotes() throws Exception {
        fresh(null, null, null);
        prefs().edit().putString("here_lat", "51.5033").putString("here_lon", "-0.1196").apply();
        goHome();
        click(byDescription("Now, the light where you are"));
        waitFor("Look through the camera");
        assertNotNull(byDescription("Sun, moon or both: Both"));
        // 4.28.1 (owner: "put icons"): the list shows each choice with its icon
        click(byDescription("Sun, moon or both: Both"));
        idle();
        assertTrue(PickSheet.isOpen(act));
        shot("26b-now-sun-moon-both-list");
        act.onBackPressed();
        idle();
        View read = walk(root(), "Sun ", true, false);
        assertNotNull(read);
        String words = ((TextView) read).getText().toString().replace("\u00a0·", " ·");
        assertTrue("a line for each: " + words, words.contains("Sun ") && words.contains("\nMoon "));
        DayChart dc = (DayChart) ofType(root(), DayChart.class);
        assertNotNull(dc);
        assertTrue("4.11: Now's chart draws the moon too", dc.showsBoth());
        // 6.57 (owner: "show minimal timeseeker when map expanded and menu collapsed")
        sheetTo(Sheet.PEEK);
        for (int i = 0; i < 4; i++) idle();
        View seek = ofType(root(), TimeRuler.class);
        assertNotNull(seek);
        assertTrue("the slim time scale while the sheet is down", seek.isShown());
        shot("26c-now-down-time-scale");
        sheetTo(Sheet.HALF);
        for (int i = 0; i < 4; i++) idle();
        assertFalse("pulled up, the chart is the time", seek.isShown());
        View sheet = ofType(root(), Sheet.class);
        int[] sat = new int[2], cat = new int[2];
        sheet.getLocationInWindow(sat);
        View chartV = ofType(root(), DayChart.class);
        chartV.getLocationInWindow(cat);
        assertTrue("half: the whole chart shows above the tabs", cat[1] + chartV.getHeight() <= sat[1] + sheet.getHeight() - act.navBottomForTest());
        // 5.26 (owner: "Pull up for the day is not correct here, it can be hidden in an info bubble; the Now button should
        // not be next to Look through the camera"): no pull line, the notes behind a ?, Now in the day's row
        // 6.46 (owner: "I can't see the curve on the map"): the whole day's path is between the masthead and the sheet
        for (int i = 0; i < 12; i++) idle();
        float[] day = act.dayRoomForTest();
        float dk = act.getResources().getDisplayMetrics().density;
        assertEquals("where you are is in the middle of the map in sight", day[0], day[3], 3 * dk);
        assertEquals(day[1], day[4], 3 * dk);
        assertTrue("clear of the masthead", day[4] - day[2] - 13 * dk >= day[5]);
        assertTrue("clear of the sheet", day[4] + day[2] + 13 * dk <= day[6]);
        assertTrue("and large enough to read", day[2] >= 46 * dk);
        assertNull("5.26: no 'Pull up' line on Now", walk(root(), "Pull up", true, false));
        assertNull("5.26: the notes are not on the sheet", walk(root(), "Tap the map to look from somewhere else.", true, false));
        assertNull("6.40: nothing to go back to while it is now", walk(root(), "Back to the time now", false, true));
        click(byDescription("Next day"));
        View now = byDescription("Back to the time now");
        View cam = find("Look through the camera");
        assertTrue("5.26: Now is not in the camera's row", cam.getParent() != now.getParent());
        assertNotNull("5.26: the notes' ?", byDescription("What the day chart means"));
        click(now);
        shot("56-now-both-half");
        click(byDescription("What the day chart means"));
        idle();
        shot("57-now-both-notes");
        click(find("Look through the camera"));
        // 6.52: Sun and Moon at the foot are the only body keys, each on or off; both lit on Now
        assertTrue(byDescription("Show the sun").isSelected() && byDescription("Show the moon").isSelected());
        click(byDescription("Show the sun"));
        assertTrue("the sun taken out", byDescription("Show the moon").isSelected() && !byDescription("Show the sun").isSelected());
        click(byDescription("Show the moon"));
        assertTrue("the last one lit stays", byDescription("Show the moon").isSelected());
        click(byDescription("Show the sun"));
        assertTrue("the sun put back with the moon", byDescription("Show the sun").isSelected() && byDescription("Show the moon").isSelected());
        assertNull("no third key", walk(root(), "Show the sun and the moon", false, true));
        assertNull("6.54: More choices went", describedFrom(root(), "More choices: "));
        shot("58-now-camera");
    }

    private static volatile java.util.concurrent.CountDownLatch hold;

    @Test public void aiPlannerMakesAPlan() throws Exception {
        fresh(null, null, null);
        Planner.fake = r -> {
            java.util.concurrent.CountDownLatch h = hold;
            if (h != null) {
                try { h.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
                hold = null;
            }
            if (r.answers.isEmpty()) {
                Planner.Answer q = new Planner.Answer();
                q.question = "Evenings only, or mornings too?";
                q.options.add("Evenings only");
                q.options.add("Mornings too");
                return q;
            }
            return Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"Three evenings on the river.\",\"ideas\":["
                    + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,"
                    + "\"body\":\"sun\",\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":2,"
                    + "\"height_high\":8,\"lens_low_mm\":24,\"lens_high_mm\":72,\"why\":\"The sun on the clock tower's spire.\"},"
                    + "{\"name\":\"London Eye\",\"lat\":51.5033,\"lon\":-0.1196,\"kind\":\"tower\",\"height_m\":135,"
                    + "\"body\":\"moon\",\"sits\":\"middle\",\"side\":\"behind_subject\",\"light\":\"any\",\"height_low\":2,"
                    + "\"height_high\":20,\"lens_low_mm\":24,\"lens_high_mm\":72,\"why\":\"The moon in the wheel.\"}]}", r.bodies);
        };
        try {
            prefs().edit().putString("plan_city", "London").putInt("plan_days", 14).apply();
            goHome();
            shot("40-home-planner");
            click(byDescription("Trip planner"));
            waitFor("Make the plan");
            shot("41-planner-form");
            // 4.5: voice typing: the phone's own voice screen answers, the words go in the field, read-aloud comes on
            click(byDescription("Speak: Say the city"));
            org.robolectric.shadows.ShadowActivity.IntentForResult asked = shadowOf(act).getNextStartedActivityForResult();
            assertNotNull("the phone's voice typing is asked", asked);
            assertEquals(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH, asked.intent.getAction());
            android.content.Intent said = new android.content.Intent().putStringArrayListExtra(
                    android.speech.RecognizerIntent.EXTRA_RESULTS, new java.util.ArrayList<>(java.util.Arrays.asList("London")));
            shadowOf(act).receiveResult(asked.intent, android.app.Activity.RESULT_OK, said);
            idle();
            assertEquals("London", prefs().getString("plan_city", ""));
            assertTrue("speaking turns read-aloud on", prefs().getBoolean("plan_voice", false));
            assertNotNull(byDescription("Read aloud: on. Tap to turn it off"));
            // 4.5: the steps show while it works (the stand-in for Claude waits for the picture)
            hold = new java.util.concurrent.CountDownLatch(1);
            click(find("Make the plan"));
            waitForPrefix("Claude is choosing what to shoot in London");
            shot("41b-planner-working");
            hold.countDown();
            waitFor("Evenings only, or mornings too?");
            shot("42-planner-question");
            click(find("Go on"));
            waitFor("Debug the plan");                 // not "Save the trip": the working page's note says that too
            shot("43-planner-plan");
            // 4.20 (owner: "allow debugging in the AI planner"): the plan laid bare, and Back to the plan
            click(find("Debug the plan"));
            idle();
            assertNotNull(walk(root(), "REQUEST", true, false));
            assertNotNull(find("Ask Claude"));
            shot("43b-planner-debug");
            act.onBackPressed();
            idle();
            assertNotNull(walk(root(), "Save the trip", true, false));
            assertNull("6.42: no sentence of Claude's over a plan with shots", findOrNull("Three evenings on the river."));
            // 4.11 (owner): one list in time order under day headings, not split by sun and moon
            assertNull(walk(root(), "Sun shots", true, false));
            assertNotNull("a heading per day", describedFrom("Day: "));
            View moon = walk(root(), "Moon", true, false);
            View left = walk(root(), "Left out", false, false);
            assertTrue("the moon idea is planned or said left out", moon != null || left != null);
            View rm = walk(root(), "Remove London Eye", false, true);
            if (rm != null) {                                     // Remove takes the shot away
                click(rm);
                assertNull(walk(root(), "Remove London Eye", false, true));
            }
            act.onBackPressed();                                  // the plan: back to the form, kept
            idle();
            assertNotNull(find("Make the plan"));
            act.onBackPressed();                                  // the form: out to Home
            idle();
            assertNotNull(byDescription("Trip planner"));
            click(byDescription("Trip planner"));
            click(find("Make the plan"));
            waitFor("Go on");
            click(find("Go on"));
            waitForPrefix("Save the trip · ");
            // the moon idea can be Left out by the app on the test clock's days (it needs the moon half lit): count what shows
            assertNotNull("Big Ben's sunset is planned", walk(root(), "Big Ben", false, false));
            TextView save = (TextView) walk(root(), "Save the trip · ", true, false);
            assertNotNull("the plan has shots", save);
            int planned = Integer.parseInt(save.getText().toString().replace("\u00a0·", " ·").replaceAll("\\D+", ""));
            click(save);
            java.util.List<Trip.Line> saved = new java.util.ArrayList<>(), kept = new java.util.ArrayList<>();
            for (Trip.Line l : Trip.loadLines(act)) (l.todo ? kept : saved).add(l);
            assertEquals(planned, saved.size());
            for (Trip.Line l : kept) {                            // 4.27: what was left out waits in the trip, to plan
                assertEquals(0, l.timeMs);
                assertNotNull(l.trip);
            }
            assertTrue(planned >= 1);
            // 4.12: Save the trip makes a trip of its own, named by the city and its days, and shows it
            java.util.List<Trip.TripDef> trips = Trip.loadTrips(act);
            assertTrue(trips.get(trips.size() - 1).name.startsWith("London, "));
            assertEquals(trips.get(trips.size() - 1).id, prefs().getString("trip_pick", ""));
            for (Trip.Line l : saved) {
                assertEquals("London", l.city);
                assertEquals("opens in Find the spot", Flow.FIND, l.tool);
                assertTrue(l.timeMs > 0);
            }
            idle();
            shot("44-planner-saved");
        } finally {
            Planner.fake = null;
        }
    }

    /** 6.40: a ready choice of the first day sets how many days too: a weekend is two, a week seven. */
    @Test public void aWeekendIsTwoDays() throws Exception {
        fresh(null, null, null);
        prefs().edit().putInt("plan_days", 3).commit();
        goHome();
        click(byDescription("Trip planner"));
        idle();
        for (String[] want : new String[][]{{"Next week", "3"}, {"weekend", "2"}, {"Tomorrow", "2"}}) {
            click(describedFrom("First day"));
            idle();
            View row = null;
            for (View v : allViews(root().findViewWithTag("pick-sheet")))
                if (row == null && v.isClickable() && v.getContentDescription() != null
                        && v.getContentDescription().toString().contains(want[0])
                        // on a Saturday or Sunday the list has "Next weekend" over "Next week"
                        && (want[0].equals("weekend") || !v.getContentDescription().toString().contains("weekend"))) row = v;
            if (row == null) shot("41e-planner-first-day");
            assertNotNull(want[0], row);
            if (want[1].equals("3")) shot("41e-planner-first-day");
            click(row);
            idle();
            assertEquals(want[0], Integer.parseInt(want[1]), prefs().getInt("plan_days", 0));
        }
    }

    /**
     * 4.30 (owner: "all recommendations": test the flow before each release): a sunset asked of the planner, saved as a
     * trip, opened from its book and back, edited and back, and found in Saved's Shots under its trip, not loose.
     */
    /**
     * 6.42 (every blind run: Android's question right after Save the trip, for a box nobody had ticked): not ticked until the
     * phone allows notifications; pressing it asks, and Save asks nothing. The saved shot opens with the card's own lens.
     */
    @Test public void aTripRemindsOnlyWhenAsked() throws Exception {
        fresh(null, null, null);
        Planner.fake = r -> Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"A lovely mix.\",\"ideas\":["
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,"
                + "\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,"
                + "\"height_high\":6,\"lens_low_mm\":24,\"lens_high_mm\":200,\"why\":\"The sun going down by the tower.\"}]}", r.bodies);
        try {
            prefs().edit().putString("plan_city", "London").putInt("plan_days", 7).putFloat("focal_mm", 300).apply();
            shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
            goHome();
            click(byDescription("Trip planner"));
            click(find("Make the plan"));
            waitForPrefix("Save the trip · ");
            assertNull("no filler over a plan with shots", findOrNull("A lovely mix."));
            assertNotNull("not ticked by itself", describedFrom("Remind me 30 minutes before each shot, not ticked"));
            click(describedFrom("Remind me 30 minutes before each shot"));
            org.robolectric.shadows.ShadowActivity.PermissionsRequest q = shadowOf(act).getLastRequestedPermission();
            assertNotNull("Android asks when it is pressed", q);
            assertEquals(android.Manifest.permission.POST_NOTIFICATIONS, q.requestedPermissions[0]);
            shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
            act.onRequestPermissionsResult(q.requestCode, q.requestedPermissions, new int[]{android.content.pm.PackageManager.PERMISSION_GRANTED});
            idle();
            assertNotNull("ticked once allowed", describedFrom("Remind me 30 minutes before each shot, ticked"));
            shot("45a-plan-remind");
            click(walk(root(), "Save the trip · ", true, false));
            idle();
            Trip.Line r = Trip.loadLines(act).get(0);
            assertTrue("reminded", Reminders.has(act, Reminders.key(r.id, r.moon, r.timeMs)));
            Trip.Line l = Trip.loadLines(act).get(0);
            assertTrue("the shot keeps its lens: " + l.lens, l.lens >= 24 && l.lens <= 200);
            waitForDescribed("Big Ben, Sunset");
            click(describedFrom("Big Ben, Sunset"));
            idle();
            assertEquals("the viewfinder opens with it, not the last lens used", l.lens, prefs().getFloat("focal_mm", 0), 0.1);
        } finally {
            Planner.fake = null;
        }
    }

    @Test public void aSunsetPlannedEndsInItsTripBook() throws Exception {
        fresh(null, null, null);
        Planner.fake = r -> Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"ideas\":["
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,"
                + "\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,"
                + "\"height_high\":6,\"lens_low_mm\":24,\"lens_high_mm\":200,\"why\":\"The sun going down by the tower.\"}]}", r.bodies);
        try {
            prefs().edit().putString("plan_city", "London").putInt("plan_days", 7).apply();
            goHome();
            click(byDescription("Trip planner"));
            click(find("Make the plan"));
            waitForPrefix("Save the trip · ");
            // 6.40: the card leads with the side of the day and the time
            assertNotNull("the plan card says Sunset", walk(root(), "Sunset · ", true, false));
            click(walk(root(), "Save the trip · ", true, false));
            idle();
            View card = describedFrom("Big Ben, Sunset");
            assertNotNull("the trip's book shows the sunset", card);
            assertNotNull("the trip's card says it the same way", findOrNull("Sunset"));
            // 5.26 (owner: "maintained after the plan is fixed, to be shown in the guide"): the planner's words, in full
            assertNotNull("5.26: the planner's words stay on the trip's card", find("The sun going down by the tower."));
            shot("45-flow-book");
            click(card);
            idle();
            act.onBackPressed();                                  // Your shot: back to the book
            idle();
            assertNotNull("back in the book", describedFrom("Big Ben, Sunset"));
            quickEdit();
            idle();
            assertNotNull("the edit page leads with the plain choices", find("Closer"));
            assertNotNull(describedFrom("More choices: "));
            assertNull("the sliders are folded", findOrNull("Where it sits"));
            // 5.8: How you want it's four ready-made choices are a quick edit here
            assertNotNull("the four choices", find("Silhouette"));
            assertNotNull(find("Lit by low sun"));
            assertDaysInTrip("on opening");
            click(describedFrom("Silhouette"));
            idle();
            assertNotNull("Silhouette is chosen", describedFrom("Silhouette, chosen"));
            assertDaysInTrip("after Silhouette");
            click(describedFrom("Sunset behind"));
            idle();
            assertDaysInTrip("after Sunset behind");
            shot("46-flow-edit");
            click(describedFrom("More choices: "));
            idle();
            assertNotNull(find("Fewer choices"));
            act.onBackPressed();                                  // the edit page: back to the book, nothing changed
            waitForDescribed("Big Ben, Sunset");                  // worked out off the main thread
            assertNotNull("back in the book", describedFrom("Big Ben, Sunset"));
            act.onBackPressed();                                  // the book closes onto the shelf
            idle();
            click(tab("All shots"));
            idle();
            assertNotNull("the trip is a row in Shots", describedFrom("Open the trip"));
            assertNull("its shot is not repeated loose", findOrNull("Not in a trip"));
            shot("47-flow-shots");
        } finally {
            Planner.fake = null;
        }
    }

    /** 5.27 (owner): a trip's shot walked in the viewfinder keeps its time, and Back saves nothing. */
    @Test public void walkingATripShotKeepsItsTimeAndSavesNothing() throws Exception {
        fresh(null, null, null);
        Planner.fake = r -> Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"ideas\":["
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,"
                + "\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,"
                + "\"height_high\":6,\"lens_low_mm\":24,\"lens_high_mm\":200,\"why\":\"x\"}]}", r.bodies);
        try {
            prefs().edit().putString("plan_city", "London").putInt("plan_days", 7).apply();
            goHome();
            click(byDescription("Trip planner"));
            click(find("Make the plan"));
            waitForPrefix("Save the trip · ");
            click(walk(root(), "Save the trip · ", true, false));
            idle();
            click(describedFrom("Big Ben, Sunset"));
            idle();
            Trip.Line was = Trip.loadLines(act).get(0);
            click(find("Open the viewfinder"));
            idle();
            FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
            long t0 = f.time();
            f.moveTo(was.youLat + 0.0008, was.youLon + 0.0005);
            settled();
            for (int i = 0; i < 20; i++) { idle(); Thread.sleep(50); }
            assertEquals("the viewfinder keeps its time", t0, f.time());
            act.onBackPressed();                      // the viewfinder: Your shot
            idle();
            System.out.println("SHOT_MS " + prefs().getLong("shot_ms", 0) + " was " + was.timeMs);
            assertEquals("Your shot keeps the shot's moment", was.timeMs, prefs().getLong("shot_ms", 0));
            // 5.27: the map's badge says the shot's own moment, as the sheet does
            act.onBackPressed();                      // Your shot: changed, so it asks first
            idle();
            android.app.AlertDialog ask = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
            assertTrue("Back asks to keep the changes", ask != null && ask.isShowing());
            ask.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();   // Leave it
            idle();
            assertNotNull("back in the book", describedFrom("Big Ben, Sunset"));
            Trip.Line now = Trip.loadLines(act).get(0);
            assertEquals("the saved shot's time is not changed", was.timeMs, now.timeMs);
            assertEquals("the saved shot's spot is not changed", was.youLat, now.youLat, 1e-9);
        } finally {
            Planner.fake = null;
        }
    }

    /**
     * 4.3 (owner: "in the trip view show a map showing all locations and numbering them in sequence"): the Trip tab has a
     * map of every place you stand, numbered in the list's order, and each moment row carries its place's number.
     */
    @Test public void tripMapNumbersThePlaces() throws Exception {
        fresh(null, null, null);
        java.util.List<Trip.Line> two = new java.util.ArrayList<>();
        double[] s1 = Astro.destination(51.5033, -0.1196, 232, 500);       // a sunset line on the South Bank
        Trip.Line a = new Trip.Line("a", "South Bank", 51.5033, -0.1196, s1[0], s1[1], 0);
        a.city = "London";
        double[] s2 = Astro.destination(51.5055, -0.0754, 128, 600);       // a sunrise line by Tower Bridge
        Trip.Line b = new Trip.Line("b", "Tower Bridge", 51.5055, -0.0754, s2[0], s2[1], 0);
        b.city = "London";
        two.add(a);
        two.add(b);
        Trip.saveLines(act, two);
        prefs().edit().putInt("trip_days", 14).putInt("saved_tab3", 1).putBoolean("trip_reading", true).apply();
        goHome();
        click(byDescription("Saved"));
        openTrip();
        waitForDescribed("Map of the trip");
        View map = walk(root(), "Map of the trip: 2 places, numbered in order", false, true);
        assertNotNull("two places on the map", map);
        assertNotNull("rows carry place 1", walk(root(), "Place 1", false, true));
        assertNotNull("rows carry place 2", walk(root(), "Place 2", false, true));
        shot("51-trip-map");
        // 4.12 (owner: "make it possible to name the trip"): the trip by its name, its days in one key, Rename, New trip
        assertNotNull(describedFrom("The trip's days: "));
        assertNotNull(byDescription("More: days, name, cover, delete"));   // 4.17: the trip's own keys
        java.util.List<Trip.TripDef> ts = Trip.loadTrips(act);
        assertEquals("the old trip became a named one", 1, ts.size());
        Trip.addTrip(act, "London in winter", System.currentTimeMillis(), 5);
        assertEquals(2, Trip.loadTrips(act).size());
        assertEquals("the new trip is shown", "London in winter", Trip.loadTrips(act).get(1).name);
        assertEquals(5, prefs().getInt("trip_days", 0));
        // 4.6: a shot with a moment is one moment; each city has its own map, numbered from 1
        act.onBackPressed();
        idle();
        Spots.Spot sp = Spots.find(false, 21.4858, 39.1925, 4, 600, false, false, System.currentTimeMillis() + Spots.DAY, 1, 0).get(0);
        Trip.Line jeddah = new Trip.Line("j", "Corniche", sp.lat, sp.lon, 21.4858, 39.1925, 0);
        jeddah.timeMs = sp.timeMs;
        jeddah.tool = Flow.FIND;
        jeddah.city = "Jeddah";
        jeddah.trip = ts.get(0).id;                       // 4.29: a trip shows its own shots (saving gives a shot its trip)
        java.util.List<Trip.Line> three = Trip.loadLines(act);   // as saved, with their trip
        three.add(jeddah);
        Trip.saveLines(act, three);
        goHome();
        click(byDescription("Saved"));
        openTrip();                                       // 4.19: the Saved tab opens on the shelf
        waitForDescribed("Map of the trip: 1 place");
        waitForPrefix("Jeddah");   // 4.17: the city named over its map when the trip has two
        int maps = 0;
        for (View v : allViews(root())) if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith("Map of the trip")) maps++;
        assertEquals("one map in each city", 2, maps);
        shot("51b-trip-maps-by-city");
        act.onBackPressed();                              // 4.19: the book closes onto the shelf
        idle();
        assertNotNull(describedFrom("Open the trip "));
        shot("51c-trip-shelf");
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));
    }

    /**
     * 5.2.0 (owner, the shelf: "the corner is not correct … reserve places for the texts"): a trip's cover has the disc in
     * its own corner, the city's few landmarks on the right, its name on one line, its days on the next, then how many
     * sun and moon shots; no "Trip guide"; no taller than 184 dp.
     */
    @Test public void tripCoverOnTheShelf() throws Exception {
        fresh(null, null, null);
        prefs().edit().putInt("cover_source", 2).putString("claude_key", "sk-ant-test").commit();
        String design = "{\"landmarks\":["
                + "{\"name\":\"Prophet's Mosque\",\"main\":true,\"features\":\"green dome, minarets\",\"x\":0.5,\"width\":0.34,\"height\":1.0,"
                + "\"path\":\"M0 100 V60 H12 V8 L14 2 L16 8 V60 H38 V48 C38 30 62 30 62 48 V60 H84 V8 L86 2 L88 8 V60 H100 V100 Z\"},"
                + "{\"name\":\"Quba Mosque\",\"main\":false,\"features\":\"white domes\",\"x\":0.84,\"width\":0.16,\"height\":0.5,"
                + "\"path\":\"M0 100 V55 C0 30 40 30 40 55 V60 H60 V55 C60 30 100 30 100 55 V100 Z\"}],"
                + "\"shapes\":[{\"kind\":\"block\",\"x\":0.25,\"width\":0.08,\"height\":0.2,\"layer\":2}]}";
        java.io.File dir = new java.io.File(act.getFilesDir(), "covers");
        dir.mkdirs();
        java.nio.file.Files.write(new java.io.File(dir, "madinah-2-v" + Covers.DESIGN_V + ".json").toPath(),
                design.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        long start = System.currentTimeMillis() + Spots.DAY;
        Trip.TripDef t = Trip.addTrip(act, "Madinah, Dec 21 to 25", start, 5);
        java.util.List<Trip.Line> ls = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Trip.Line l = new Trip.Line("m" + i, "Shot " + i, 24.47, 39.61, 24.4672, 39.6111, 0);
            l.timeMs = start + i * Spots.DAY + 3_600_000L;
            l.moon = i == 2;
            l.city = "Madinah";
            l.trip = t.id;
            ls.add(l);
        }
        Trip.Line alone = new Trip.Line("m9", "Quba", 24.44, 39.62, 24.4393, 39.6173, 0);   // a shot of no trip: a city banner
        alone.timeMs = start + 10 * Spots.DAY + 3_600_000L;   // after the trip: not one of its shots
        alone.city = "Madinah";
        ls.add(alone);
        Trip.saveLines(act, ls);
        prefs().edit().putInt("saved_tab3", 1).putBoolean("trip_reading", false).commit();
        goHome();
        click(byDescription("Saved"));
        idle();
        click(tab("Trips"));                       // 6.43: the Saved tab starts on All shots
        View cover = describedFrom("Open the trip ");
        assertNotNull(cover);
        assertTrue("no taller than 184 dp", cover.getHeight() <= Ui.dp(act, 184) + 1);
        assertNotNull("the city on one line", find("Madinah"));
        assertNotNull("sun and moon counted", find("3 shots: 2 sun, 1 moon"));
        org.junit.Assert.assertNull("Trip guide only on the shared picture", findOrNull("Trip guide"));
        shot("51d-trip-cover");
        // 5.2.1 (owner): the cover can be drawn again from the shelf (later the admin only, Covers.canRedraw)
        cover.performLongClick();
        idle();
        assertNotNull("Redraw the cover offered", findOrNull("Redraw the cover"));
        shot("51e-trip-cover-menu");
        act.onBackPressed();
        idle();
        // 5.2.2: the open book's head and the city's banner in Shots are drawn from the design too (the disc in their
        // own corner, the landmarks at their own shape), not the old banner picture
        click(cover);
        idle();
        assertNotNull("the book's head names the trip", find("Madinah"));   // 5.22: said without the dates in its name
        shot("51f-trip-book-head");
        act.onBackPressed();
        idle();
        click(find("All shots"));
        idle();
        assertNotNull("the city's banner", describedFrom("Cover of Madinah"));
        shot("51g-city-banner");
        act.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("cover_source", 0).commit();
    }

    /**
     * 6.47 (owner: "when I open a saved shot I want the possibility to go back and edit all options, including building the
     * shot"): Edit on Your shot opens every step set as the shot is; Back undoes it; Save asks Replace it or New shot.
     */
    @Test public void aSavedShotGoesBackToEveryStep() throws Exception {
        fresh(null, null, null);
        long day = System.currentTimeMillis() + 9 * Spots.DAY;
        java.util.List<Spots.Spot> one = Spots.find(false, 51.5007, -0.1246, 6, 900, false, false, day, 1, 0);
        assertFalse(one.isEmpty());
        Trip.Line l = new Trip.Line("r", "Big Ben", one.get(0).lat, one.get(0).lon, 51.5007, -0.1246, 0);
        l.timeMs = one.get(0).timeMs;
        l.tool = Flow.FIND;
        l.city = "London";
        l.subjectName = "Big Ben";
        l.height = 96;
        l.kind = 4;
        l.lens = 70;
        Trip.saveLines(act, java.util.Collections.singletonList(l));
        prefs().edit().putInt("saved_tab3", 0).putString("days_build", "w2").apply();
        goHome();
        click(byDescription("Saved"));
        waitFor("Big Ben");
        // from Saved's own menu the list is the same, and closing it changes nothing
        fromCard("Edit");
        assertNotNull("the shot in no trip has its steps too", describedFrom("Compose it yourself"));
        assertNull("no trip, no quick page", describedFromOrNull("Quick changes"));
        shot("60-edit-list");
        click(describedFrom("Compose it yourself"));
        idle();
        ComposeScreen c = act.composeForTest();
        assertNotNull("Compose it yourself opens on the saved shot", c);
        composed();
        assertEquals("the sun where the shot has it", 6, c.bodyPlace()[1], 0.3);
        assertEquals("on the line", 0, c.bodyPlace()[0], 0.5);
        assertEquals("the shot's own day", l.timeMs, c.pickedForTest()[0], 10 * 60_000d);
        assertEquals("the shot's own distance", 900, c.pickedForTest()[1], 40);
        shot("61-edit-compose");
        act.onBackPressed();
        idle();
        assertNotNull("Back: the shot, still saved", findOrNull("Done"));
        assertEquals("Compose it yourself's own days are back", "w2", prefs().getString("days_build", ""));
        assertEquals("nothing written", l.timeMs, Trip.loadLines(act).get(0).timeMs);
        shot("62-edit-back");
        // How you want it, set as the shot is, then Where to stand on its day
        click(describedFrom("Edit: "));
        idle();
        click(describedFrom("How you want it"));
        waitForPrefix("How do you want the sun");
        assertNotNull("a sunset", walk(root(), "Sunset", true, false));
        assertNull("a distance works", walk(root(), "No distance works", true, false));
        shot("63-edit-how");
        click(find("Next"));
        waitFor("Open the viewfinder");
        assertNotNull("its own day, " + Fmt.whenShort(act, l.timeMs, Zones.of(act, 51.5007, -0.1246)),
                walk(root(), Fmt.whenShort(act, l.timeMs, Zones.of(act, 51.5007, -0.1246)).split(" · ")[0], true, false));
        shot("64-edit-where");
        act.onBackPressed();
        idle();
        assertNotNull("a step back is How you want it", walk(root(), "How do you want the sun", true, false));
        act.onBackPressed();
        idle();
        assertNotNull("then the shot as it was", findOrNull("Done"));
        // When, and Your spot, from the same place
        click(describedFrom("Edit: "));
        idle();
        click(describedFrom("When"));
        idle();
        assertEquals("you stay where you stand", l.youLat, Double.parseDouble(prefs().getString("you_lat", "0")), 1e-9);
        shot("65-edit-when");
        act.onBackPressed();
        idle();
        assertNotNull(findOrNull("Done"));
        // a change taken: Save asks, and Replace it keeps the same shot
        click(describedFrom("Edit: "));
        idle();
        click(describedFrom("Compose it yourself"));
        composed();
        act.composeForTest().distanceForTest(600);
        composed();
        click(find("Stand here"));
        idle();
        assertNotNull("changed: not saved yet", findOrNull("Save"));
        shot("66-edit-changed");
        click(find("Save"));
        idle();
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("Replace it or New shot", d);
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        java.util.List<Trip.Line> all = Trip.loadLines(act);
        assertEquals("still one shot", 1, all.size());
        assertEquals("r", all.get(0).id);
        assertEquals("standing where it was composed", 600, Astro.distance(all.get(0).youLat, all.get(0).youLon, 51.5007, -0.1246), 40);
    }

    /** 6.47: the same for a moon composed beside the subject, a sunrise in a trip, the light behind you, and a street. */
    @Test public void everyKindOfSavedShotGoesBackSetAsItIs() throws Exception {
        fresh(null, null, null);
        long now = System.currentTimeMillis();
        java.util.List<Trip.Line> all = new java.util.ArrayList<>();
        // the moon composed 3 degrees right of the subject and 12 up, framed off centre
        long up = 0;
        for (long t = now + 20 * Spots.DAY; up == 0; t += 300_000L)
            if (Math.abs(Astro.moon(t, 51.5007, -0.1246)[1] - 12) < 0.4 && Astro.moonLit(t) > 0.3) up = t;
        double[] m = Astro.moon(up, 51.5007, -0.1246);
        double[] at = Astro.destination(51.5007, -0.1246, Astro.norm360(m[0] - 3 + 180), 500);
        Trip.Line moon = new Trip.Line("m", "Moon one", at[0], at[1], 51.5007, -0.1246, 0);
        moon.timeMs = up; moon.moon = true; moon.tool = Flow.BUILD; moon.height = 96; moon.kind = 4; moon.lens = 50; moon.panDeg = 2; moon.pitch = 8;
        all.add(moon);
        Trip.TripDef trip = Trip.addTrip(act, "London", Fmt.midnight(now + 3 * Spots.DAY, java.util.TimeZone.getDefault()), 5);
        Spots.Spot r = Spots.find(false, 51.5007, -0.1246, 3, 1200, false, true, now + 5 * Spots.DAY, 1, 0).get(0);
        Trip.Line rise = new Trip.Line("s", "Rise one", r.lat, r.lon, 51.5007, -0.1246, 0);
        rise.timeMs = r.timeMs; rise.tool = Flow.FIND; rise.height = 96; rise.kind = 4; rise.trip = trip.id;
        all.add(rise);
        Trip.Line back = new Trip.Line("b", "Lit one", r.lat, r.lon, 51.5007, -0.1246, 1);
        back.timeMs = r.timeMs + 8 * 3_600_000L; back.tool = Flow.FIND; back.height = 96; back.kind = 4;
        all.add(back);
        Trip.Line street = new Trip.Line("t", "Street one", 51.5154, -0.1410, 51.5133, -0.1589, 0);
        street.timeMs = now + 30 * Spots.DAY;
        all.add(street);
        for (Trip.Line l : all) { l.city = "London"; l.subjectName = l.name; }
        Trip.saveLines(act, all);
        prefs().edit().putInt("saved_tab3", 0).apply();
        java.lang.reflect.Method open = MainActivity.class.getMethod("openShot", Trip.Line.class);

        open.invoke(act, moon);
        idle();
        edit("Compose it yourself");
        composed();
        ComposeScreen c = act.composeForTest();
        assertEquals("the moon beside it", 3, c.bodyPlace()[0], 0.4);
        assertEquals("as high as it was", 12, c.bodyPlace()[1], 0.6);
        assertEquals("its framing", 2, c.panDeg(), 0.3);
        assertEquals("its own night", up, c.pickedForTest()[0], 15 * 60_000d);
        assertEquals("its distance", 500, c.pickedForTest()[1], 40);
        shot("67-edit-moon-compose");
        act.onBackPressed();
        idle();
        assertNotNull(findOrNull("Done"));
        edit("How you want it");
        waitForPrefix("How do you want the moon");
        assertNull("some distance works", walk(root(), "No distance works", true, false));
        shot("67b-edit-moon-how");
        // the screen restarts half way (dark mode at sunset): Back is still the shot as it was
        ctl.recreate();
        act = ctl.get();
        idle();
        waitForPrefix("How do you want the moon");
        act.onBackPressed();
        idle();
        assertNotNull("Back after a restart", findOrNull("Done"));
        act.onBackPressed();
        idle();

        open.invoke(act, rise);
        idle();
        edit("How you want it");
        waitForPrefix("How do you want the sun");
        assertEquals("a trip's shot looks in its trip", "trip:" + trip.id, prefs().getString("days_find", ""));
        assertNotNull("a sunrise", walk(root(), "Sunrise", true, false));
        shot("68-edit-trip-how");
        click(find("Next"));
        waitFor("Open the viewfinder");
        click(find("Save"));
        idle();
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        Trip.Line kept = null;
        for (Trip.Line l : Trip.loadLines(act)) if (l.id.equals("s")) kept = l;
        assertEquals("it stays in its trip", trip.id, kept.trip);
        assertEquals("no second shot", 4, Trip.loadLines(act).size());

        open.invoke(act, back);
        idle();
        edit("How you want it");
        waitForPrefix("How do you want the sun");
        assertEquals("behind you stays behind you", 1, prefs().getInt("find_behind", 0));
        act.onBackPressed();
        idle();
        edit("Compose it yourself");
        composed();
        act.onBackPressed();
        idle();
        assertEquals("still behind you", 1, prefs().getInt("mode", 0));

        open.invoke(act, street);
        idle();
        click(describedFrom("Edit: "));
        idle();
        assertNotNull(describedFrom("The street"));
        assertNull("a street has no How you want it", describedFromOrNull("How you want it"));
        shot("69-edit-street-list");
        click(describedFrom("Your spot"));
        idle();
        assertNotNull(findOrNull("Next"));
        shot("69b-edit-street-spot");
        act.onBackPressed();
        idle();
        assertNotNull("the street's shot again", findOrNull("Done"));
    }

    private void edit(String step) throws Exception {
        click(describedFrom("Edit: "));
        idle();
        click(describedFrom(step));
        idle();
    }

    /** Compose it yourself has its answer: Stand here can be pressed. */
    private void composed() throws Exception {
        for (int i = 0; i < 600; i++) {
            idle();
            View v = findOrNull("Stand here");
            if (v != null && v.isEnabled() && act.composeForTest().pickedForTest()[0] > 0) return;
            Thread.sleep(25);
        }
        throw new AssertionError("the picture was never worked out: " + onScreen(root(), new StringBuilder()));
    }

    private View describedFromOrNull(String s) {
        for (View v : allViews(act.getWindow().getDecorView())) if (v.isShown() && v.getContentDescription() != null
                && v.getContentDescription().toString().startsWith(s)) return v;
        return null;
    }

    /** 4.4: Another day on a saved shot offers other days and moves it (the picture kept, where you stand moved). */
    @Test public void rescheduleASavedShot() throws Exception {
        fresh(null, null, null);
        long day = System.currentTimeMillis() + 2 * Spots.DAY;
        java.util.List<Spots.Spot> one = Spots.find(false, 51.5007, -0.1246, 4, 700, false, false, day, 1, 0);
        assertFalse(one.isEmpty());
        Trip.Line l = new Trip.Line("r", "Big Ben", one.get(0).lat, one.get(0).lon, 51.5007, -0.1246, 0);
        l.timeMs = one.get(0).timeMs;
        l.tool = Flow.FIND;
        l.city = "London";
        Trip.saveLines(act, java.util.Collections.singletonList(l));
        prefs().edit().putInt("saved_tab3", 0).apply();
        goHome();
        click(byDescription("Saved"));
        waitFor("Big Ben");
        click(describedFrom("More for Big Ben"));
        idle();
        click(walk(root().findViewWithTag("pick-sheet"), "Another day", false, true));
        waitFor("Another day for Big Ben");                               // the list's title
        shot("52-reschedule-list");
        View sheet = act.getWindow().getDecorView().findViewWithTag("pick-sheet");
        assertNotNull(sheet);
        View first = null;
        for (View v : allViews(sheet)) if (first == null && v.isClickable() && v.getContentDescription() != null) first = v;
        assertNotNull("a day to pick", first);
        click(first);
        Trip.Line moved = Trip.loadLines(act).get(0);
        assertEquals("the same shot", "r", moved.id);
        assertTrue("another moment", l.timeMs != moved.timeMs);
        assertEquals("the same distance", 700, Astro.distance(moved.youLat, moved.youLon, 51.5007, -0.1246), 3);
        waitForPrefix("Moved to ");
        shot("53-reschedule-done");
    }

    private static java.util.List<View> allViews(View v) {
        java.util.List<View> out = new java.util.ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(allViews(((ViewGroup) v).getChildAt(i)));
        return out;
    }

    /** People needs a network and says so; with no account it says how to make one; Back goes Home. */
    @Test public void peopleScreenOffline() throws Exception {
        offline();
        Social.setBase(act, "http://127.0.0.1:9");               // nothing listens: Explore says it needs a network
        goHome();
        click(byDescription("People"));
        waitFor("Guides from photographers: where they stood, and when.");               // 6.40: signed out, People is Explore itself
        assertNotNull(byDescription("Sign in, or make an account"));
        waitFor("No network");                                   // 6.40: a page of its own, with Try again
        shot("18-people-signed-out");
        act.onBackPressed();
        idle();
        assertNotNull("Home again", byDescription("People"));
        signedInAs("Sara", "http://127.0.0.1:9");               // nothing listens: no network
        click(byDescription("People"));
        waitFor("No network");                                   // 6.40: a page of its own, with Try again
        shot("19-people-offline");
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("People"));
    }

    /** Me, Friends and Find against a stub server: profile and stats, accept a request, search and follow. */
    @Test public void peopleTabs() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            srv.on("GET /api/me", 200, "{\"id\":\"1\",\"name\":\"Sara\",\"handle\":\"sara\",\"bio\":\"Sunsets in the Gulf\"}")
                    .on("GET /api/people/sara", 200, "{\"handle\":\"sara\",\"name\":\"Sara\",\"bio\":\"Sunsets in the Gulf\","
                            + "\"stats\":{\"guides\":2,\"cities\":1,\"likes\":5,\"followers\":3,\"following\":4,\"friends\":1},"
                            + "\"relation\":{\"self\":true}}")
                    .on("GET /api/me/network", 200, "{\"followers\":[],\"following\":[{\"handle\":\"omar\",\"name\":\"Omar\"}],"
                            + "\"friends\":[{\"handle\":\"bader\",\"name\":\"Bader\"}],"
                            + "\"requests_in\":[{\"handle\":\"dina\",\"name\":\"Dina\"}],\"requests_out\":[],\"blocked\":[]}")
                    .on("POST /api/people/dina/friend", 200, "{\"state\":\"friends\"}")
                    .on("GET /api/people?q=om", 200, "[{\"handle\":\"omar\",\"name\":\"Omar\"},{\"handle\":\"omran\",\"name\":\"Omran\"}]")
                    .on("POST /api/people/omran/follow", 204, "")
                    .on("GET /api/people/omran", 200, "{\"handle\":\"omran\",\"name\":\"Omran\",\"bio\":\"Moonrises\","
                            + "\"stats\":{\"guides\":0,\"followers\":2,\"friends\":0},\"relation\":{\"self\":false}}")
                    .on("GET /api/people/omran/guides", 200, "[]")
                    .on("POST /api/people/omran/friend", 200, "{\"state\":\"pending\"}")
                    .on("GET /api/feed", 200, "[]")
                    .on("GET /api/cities", 200, "[{\"slug\":\"doha\",\"name\":\"Doha\",\"guides\":2}]");
            srv.on("GET /api/explore", 200, "[]");
            signedInAs("Sara", srv.url());
            prefs().edit().putBoolean("people_top", false).commit();       // 6.31: the bar at the foot (the setting's other side)
            goHome();
            click(byDescription("People"));
            click(tab("Me"));                                              // 5.21: People opens on Feed
            waitFor("@sara");                                              // Me
            waitForPrefix("Sunsets in the Gulf");
            waitForDescription("2 guides");                               // the numbers come with a second answer
            assertNotNull(byDescription("2 guides"));
            assertNotNull(byDescription("5 likes"));
            assertNotNull(byDescription("3 followers"));                    // 5.21: four numbers in a row
            assertNotNull(byDescription("4 following"));
            waitForDescription("Your gear: Add your camera");              // 6.40: one line, the work comes first
            shot("20-people-me");
            click(tab("Friends"));
            waitFor("@dina");
            assertNotNull(byDescription("Accept @dina"));
            assertNotNull(findOrNull("@bader"));
            assertNotNull("6.30: the relation is the key", byDescription("You are friends with @bader. Tap for more"));
            assertNull("no Unfriend on the row", findOrNull("Unfriend"));
            shot("21-people-friends");
            click(byDescription("Accept @dina"));
            for (int i = 0; i < 100 && !srv.saw("POST /api/people/dina/friend"); i++) { Thread.sleep(20); idle(); }
            assertTrue(srv.saw("POST /api/people/dina/friend"));
            assertNotNull("5.23: the search is in Friends too", firstField(root()));
            click(tab("Feed"));
            waitFor("Newest from everyone");                              // 6.40: nobody followed: everyone's newest
            android.widget.EditText field = firstField(root());
            assertNotNull(field);
            field.setText("om");
            field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);   // 6.30: as you type, or Search on the keyboard
            waitFor("@omar");
            waitForDescription("Follow @omran");                         // 5.10: the rows say where you stand
            assertNotNull(byDescription("You follow @omar. Tap to unfollow"));
            View doha = findOrNull("Newest from everyone");
            assertTrue("the page under a search hides", doha == null || !doha.isShown());
            click(byDescription("Follow @omran"));
            for (int i = 0; i < 100 && !srv.saw("POST /api/people/omran/follow"); i++) { Thread.sleep(20); idle(); }
            assertTrue(srv.saw("POST /api/people/omran/follow"));
            shot("22-people-find");
            waitForDescription("Open @omran's page");                    // 5.10 (Ali): a person opens their page
            click(byDescription("Open @omran's page"));
            waitForPrefix("Moonrises");
            waitForPrefix("No public guides yet");
            assertNotNull(byDescription("More: ask to be friends, block @omran"));             // 5.21: Block is under More
            shot("22b-people-person");
            click(byDescription("More: ask to be friends, block @omran"));   // 6.43: in words, not an icon alone
            idle();
            click(byDescription("Ask to be friends"));
            for (int i = 0; i < 100 && !srv.saw("POST /api/people/omran/friend"); i++) { Thread.sleep(20); idle(); }
            assertTrue(srv.saw("POST /api/people/omran/friend"));
            assertTrue(byDescription("People").isShown());                // the tabs stay after the bar spoke (Ali)
            act.onBackPressed();
            idle();
            waitFor("@omar");                                             // Back: the list it was opened from
        } finally {
            srv.stop();
        }
    }

    /** 5.7: People with content: your guides as cards, the feed, the cities as covers, and a guide opened. */
    @Test public void peopleWithGuides() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            Trip.Line d = new Trip.Line("s1", "Water tower", 26.30, 50.20, 26.31, 50.21, 0);
            d.timeMs = 1_795_000_000_000L;
            String code = ShotLink.encode(d);
            Trip.Line m = new Trip.Line("s2", "Corniche mosque", 26.30, 50.20, 26.29, 50.22, 0);
            m.moon = true;
            m.timeMs = 1_795_100_000_000L;
            String code2 = ShotLink.encode(m);
            String g1 = "{\"id\":\"guide-0001\",\"title\":\"Khobar at sunset\",\"city\":\"Al Khobar\",\"author\":\"Omar\","
                    + "\"authorHandle\":\"omar\",\"level\":\"public\",\"likes\":12,\"liked\":true,\"month\":12,\"year\":2026,"
                    + "\"summary\":\"Two evenings on the corniche.\",\"url\":\"https://x.test/g/guide-0001\",\"shots\":[{\"name\":\"Water tower\",\"code\":\"" + code
                    + "\"},{\"name\":\"Corniche mosque\",\"code\":\"" + code2 + "\"}]}";
            String g2 = "{\"id\":\"guide-0003\",\"title\":\"Hejaz Railway Station (Madinah)\",\"city\":\"Madina\",\"author\":\"Sara\","
                    + "\"authorHandle\":\"sara\",\"level\":\"public\",\"likes\":0,\"liked\":false,\"month\":12,\"year\":2026,"
                    + "\"url\":\"https://x.test/g/guide-0003\",\"shots\":[{\"name\":\"Water tower\",\"code\":\"" + code + "\"}]}";
            srv.on("GET /api/me", 200, "{\"id\":\"1\",\"name\":\"Sara\",\"handle\":\"sara\",\"bio\":\"\"}")
                    .on("GET /api/people/sara", 200, "{\"handle\":\"sara\",\"name\":\"Sara\",\"stats\":{\"guides\":1,\"cities\":1,"
                            + "\"likes\":0,\"followers\":0,\"following\":1,\"friends\":0}}")
                    .on("GET /api/me/guides", 200, "[" + g2 + "]")
                    .on("GET /api/me/network", 200, "{\"followers\":[],\"following\":[],\"friends\":[],\"requests_in\":[],\"requests_out\":[],\"blocked\":[]}")
                    .on("GET /api/feed", 200, "[" + g1 + "]")
                    .on("GET /api/cities", 200, "[{\"slug\":\"al-khobar\",\"name\":\"Al Khobar\",\"guides\":4},"
                            + "{\"slug\":\"madina\",\"name\":\"Madina\",\"guides\":1},{\"slug\":\"doha\",\"name\":\"Doha\",\"guides\":2}]");
            signedInAs("Sara", srv.url());
            prefs().edit().putBoolean("people_top", false).commit();       // 6.31: the bar at the foot
            goHome();
            click(byDescription("People"));
            click(tab("Me"));                                              // 5.21: People opens on Feed
            waitFor("Guides · 1");                                         // 6.31: Guides | Photos | Map
            shot("23-people-me-guides");
            peopleScroll(1400);
            shot("23b-people-me-guides-down");
            click(tab("Friends"));
            waitFor("No one here yet");
            shot("24-people-friends-empty");
            click(tab("Feed"));
            waitFor("Khobar at sunset");
            waitFor("Doha");
            shot("25-people-find");
            peopleScroll(1400);
            shot("25b-people-find-cities");
            click(byDescription("Open the guide Khobar at sunset"));
            waitFor("Two evenings on the corniche.");
            shot("26-people-guide");
            peopleScroll(900);
            shot("26b-people-guide-cards");                               // 5.23: the shots as picture cards
            click(byDescription("Show the shots as a list"));
            waitForDescription("Show the shots as pictures");
            shot("26c-people-guide-list");                                // folded: the list
            click(byDescription("Show the shots as pictures"));
            waitForDescription("Show the shots as a list");
            // 5.12 (owner: "Back from a shot opened from friends gets me home, or to the steps"): Back, and Close, come
            // back to the guide it was opened from, as it was
            click(byDescription("Open the shot Water tower"));
            idle();
            assertNull(ofType(root(), PeopleScreen.class));
            act.onBackPressed();
            idle();
            assertNotNull(ofType(root(), PeopleScreen.class));
            waitFor("Two evenings on the corniche.");
            assertTrue(byDescription("People").isShown());
            click(byDescription("Open the shot Corniche mosque"));
            idle();
            act.onBackPressed();
            idle();
            waitFor("Two evenings on the corniche.");
            act.onBackPressed();                                          // then the guide closes onto its list
            idle();
            assertNotNull(ofType(root(), PeopleScreen.class));
            assertFalse(act.isFinishing());
        } finally {
            srv.stop();
        }
    }

    private void peopleScroll(int px) {
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>();
        q.add(root());
        while (!q.isEmpty()) {
            View v = q.poll();
            if (v instanceof PeopleScreen) {
                android.widget.ScrollView sv = (android.widget.ScrollView) ((PeopleScreen) v).getChildAt(0);
                sv.scrollTo(0, px);
                idle();
                return;
            }
            if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /** A JPEG of one colour with a lighter band, for a guide's photo in the stub. */
    private static byte[] jpeg(int colour) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(400, 500, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        cv.drawColor(colour);
        android.graphics.Paint pt = new android.graphics.Paint();
        pt.setColor(0xFFFFC27A);
        cv.drawCircle(300, 180, 60, pt);
        pt.setColor(0xFF1C1B19);
        cv.drawRect(0, 360, 400, 500, pt);
        cv.drawRect(120, 200, 170, 360, pt);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, o);
        return o.toByteArray();
    }

    /**
     * 6.31 (owner: "do the not done, show photos first, and do the alternative for point 1"): People's pages from its title
     * row (search, the bell, your picture), a post led by its photos, Save the guide as a trip, a profile's Guides, Photos
     * and Map, Friends inside your profile, and the feed's next page.
     */
    @Test public void peopleAtTheTop() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            Trip.Line d = new Trip.Line("s1", "Water tower", 26.30, 50.20, 26.30, 50.10, 0);   // a street to the west
            d.timeMs = System.currentTimeMillis() - 3 * 86_400_000L;          // past: Save the guide moves it on
            d.tool = Flow.LINE;
            d.subjectName = "Water tower";
            String code = ShotLink.encode(d);
            long now = System.currentTimeMillis() / 1000L;
            String g1 = "{\"id\":\"guide-0001\",\"title\":\"Khobar at sunset\",\"city\":\"Al Khobar\",\"author\":\"Omar\","
                    + "\"authorHandle\":\"omar\",\"level\":\"public\",\"likes\":12,\"liked\":false,\"comments\":0,\"photos\":2,"
                    + "\"month\":12,\"year\":2026,\"updated\":" + (now - 7200) + ",\"summary\":\"Two evenings on the corniche.\","
                    + "\"url\":\"https://x.test/g/guide-0001\",\"shots\":[{\"name\":\"Water tower\",\"photo\":1,\"code\":\"" + code + "\"}]}";
            StringBuilder page = new StringBuilder("[" + g1);
            for (int i = 2; i <= 20; i++) page.append(",{\"id\":\"guide-").append(1000 + i).append("\",\"title\":\"Guide ").append(i)
                    .append("\",\"city\":\"Doha\",\"author\":\"Bader\",\"authorHandle\":\"bader\",\"level\":\"public\",\"likes\":0,")
                    .append("\"updated\":").append(now - 7200 - i).append(",\"shots\":[]}");
            page.append("]");
            String next = "[{\"id\":\"guide-2000\",\"title\":\"From the next page\",\"city\":\"Doha\",\"author\":\"Bader\","
                    + "\"authorHandle\":\"bader\",\"level\":\"public\",\"likes\":0,\"updated\":" + (now - 90000) + ",\"shots\":[]}]";
            String mine = "{\"id\":\"guide-0009\",\"title\":\"My corniche\",\"city\":\"Al Khobar\",\"author\":\"Sara\","
                    + "\"authorHandle\":\"sara\",\"level\":\"public\",\"likes\":2,\"photos\":1,\"month\":12,\"year\":2026,"
                    + "\"shots\":[{\"name\":\"Water tower\",\"photo\":1,\"code\":\"" + code + "\"}]}";
            srv.on("GET /api/me", 200, "{\"id\":\"1\",\"name\":\"Sara\",\"handle\":\"sara\",\"bio\":\"Sunsets in the Gulf\"}")
                    .on("GET /api/people/sara", 200, "{\"handle\":\"sara\",\"name\":\"Sara\",\"stats\":{\"guides\":1,"
                            + "\"likes\":2,\"followers\":3,\"following\":1,\"friends\":1}}")
                    .on("GET /api/me/guides", 200, "[" + mine + "]")
                    .on("GET /api/me/network", 200, "{\"followers\":[],\"following\":[{\"handle\":\"omar\",\"name\":\"Omar\"}],"
                            + "\"friends\":[{\"handle\":\"bader\",\"name\":\"Bader\"}],\"requests_in\":[{\"handle\":\"dina\",\"name\":\"Dina\"}],"
                            + "\"requests_out\":[],\"blocked\":[]}")
                    .on("GET /api/feed", 200, page.toString())
                    .on("GET /api/feed?before=" + (now - 7220) + "&after=guide-1020", 200, next)
                    .on("GET /api/cities", 200, "[]")
                    .on("GET /api/me/activity", 200, "{\"unread\":0,\"items\":[]}")
                    .on("GET /api/guides/guide-0001/comments", 200, "[]")
                    .onBytes("GET /g/guide-0001/photo/1.jpg", jpeg(0xFFB86B3C))
                    .onBytes("GET /g/guide-0001/photo/2.jpg", jpeg(0xFF3C5B86))
                    .onBytes("GET /g/guide-0009/photo/1.jpg", jpeg(0xFF6B7F4F));
            signedInAs("Sara", srv.url());
            prefs().edit().putString("social_handle", "sara").putBoolean("people_explore", false).remove("people_top").commit();
            goHome();
            click(byDescription("People"));
            waitFor("Khobar at sunset");
            assertNull("no bar of People's own at the foot", findOrNull("Me"));
            assertNotNull(byDescription("Search people, cities and landmarks"));
            assertNotNull(byDescription("Your profile, your friends and your gear"));
            for (int i = 0; i < 150 && !srv.saw("GET /g/guide-0001/photo/2.jpg"); i++) { Thread.sleep(20); idle(); }
            Thread.sleep(200);
            idle();
            waitForPrefix("Water tower · ");                             // the photo says the shot it was taken for
            assertNotNull("photos first", findOrNull("Photo by @omar"));
            shot("28-people-top-feed");
            // the next page as the foot comes into sight
            peopleScroll(60000);
            for (int i = 0; i < 150 && !srv.saw("GET /api/feed?before=" + (now - 7220) + "&after=guide-1020"); i++) {
                peopleScroll(60000);
                Thread.sleep(20);
                idle();
            }
            assertTrue("the next page is asked", srv.saw("GET /api/feed?before=" + (now - 7220) + "&after=guide-1020"));
            waitFor("From the next page");
            peopleScroll(0);
            // a guide saved as a trip of your own
            click(byDescription("Open the guide Khobar at sunset"));
            waitFor("Plan it as a trip");
            shot("28b-people-top-guide");
            click(find("Plan it as a trip"));
            for (int i = 0; i < 1500 && Trip.loadTrips(act).isEmpty(); i++) { Thread.sleep(20); idle(); }
            assertEquals("a new trip", 1, Trip.loadTrips(act).size());
            assertEquals("its shot", 1, Trip.loadLines(act).size());
            assertTrue("moved to a day to come", Trip.loadLines(act).get(0).timeMs > System.currentTimeMillis());
            assertEquals(Trip.loadTrips(act).get(0).id, Trip.loadLines(act).get(0).trip);
            act.onBackPressed();
            idle();
            // your profile from your picture; Friends inside it
            click(byDescription("Your profile, your friends and your gear"));
            waitFor("@sara");
            waitFor("Guides · 1");
            shot("28c-people-top-profile");
            click(find("Photos · 1"));
            for (int i = 0; i < 150 && !srv.saw("GET /g/guide-0009/photo/1.jpg"); i++) { Thread.sleep(20); idle(); }
            idle();
            assertNotNull(byDescription("Photo 1 of the guide My corniche. Opens the guide"));
            click(find("Map"));
            waitForPrefix("1 place to stand");
            click(byDescription("3 followers"));
            waitFor("@dina");
            assertNotNull(byDescription("Accept @dina"));
            shot("28d-people-top-friends");
            act.onBackPressed();
            idle();
            waitFor("@sara");                                            // Back: Friends onto your profile
            // 6.32: Edit profile's handle is checked as typed and says it is yours
            click(byDescription("Edit your profile"));
            idle();
            android.app.AlertDialog ed = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
            View ew = ed.getWindow().getDecorView();
            assertNotNull(walk(ew, "Your handle. It can change once in 30 days.", false, false));
            android.widget.EditText hf = null;
            for (View v : all(ew)) if (v instanceof android.widget.EditText && "sara".equals(((android.widget.EditText) v).getText().toString())) hf = (android.widget.EditText) v;
            assertNotNull("the handle field holds the handle", hf);
            hf.setText("s");
            idle();
            assertNotNull(walk(ew, "A handle has at least 3 characters.", false, false));
            shot("28e-people-edit-profile");
            ed.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
            idle();
            act.onBackPressed();
            idle();
            waitFor("Khobar at sunset");                                 // and your profile onto the feed
            click(byDescription("Search people, cities and landmarks"));
            assertNotNull("the search opens its box", firstField(root()));
            act.onBackPressed();
            idle();
            assertNull("Back closes the search", firstField(root()));
            assertNotNull(ofType(root(), PeopleScreen.class));
        } finally {
            srv.stop();
        }
    }

    /** 6.32: a handle changed less than 30 days ago is shut in Edit profile, and says when it may change again. */
    @Test public void editProfileSaysWhenTheHandleMayChange() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            long next = System.currentTimeMillis() / 1000L + 10 * 86400L;
            srv.on("GET /api/me", 200, "{\"id\":\"1\",\"name\":\"Sara\",\"handle\":\"sara\",\"bio\":\"\",\"handleNext\":" + next + "}")
                    .on("GET /api/people/sara", 200, "{\"handle\":\"sara\",\"name\":\"Sara\",\"stats\":{}}")
                    .on("GET /api/me/guides", 200, "[]")
                    .on("GET /api/me/network", 200, "{\"followers\":[],\"following\":[],\"friends\":[],\"requests_in\":[],\"requests_out\":[],\"blocked\":[]}")
                    .on("GET /api/feed", 200, "[]")
                    .on("GET /api/cities", 200, "[]")
                    .on("GET /api/me/activity", 200, "{\"unread\":0,\"items\":[]}");
            signedInAs("Sara", srv.url());
            prefs().edit().putString("social_handle", "sara").putBoolean("people_explore", false).remove("people_top").commit();
            goHome();
            click(byDescription("People"));
            idle();
            click(byDescription("Your profile, your friends and your gear"));
            waitFor("@sara");
            click(byDescription("Edit your profile"));
            idle();
            android.app.AlertDialog ed = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
            View ew = ed.getWindow().getDecorView();
            assertNotNull("says when", walk(ew, "You can change it again on ", true, false));
            for (View v : all(ew)) if (v instanceof android.widget.EditText && "sara".equals(((android.widget.EditText) v).getText().toString()))
                assertFalse("the handle is shut", v.isEnabled());
        } finally {
            srv.stop();
        }
    }

    /** Like is a toggle: the second press takes the like back (3.37 review). */
    @Test public void likeToggles() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            srv.on("GET /api/feed", 200, "[{\"id\":\"guide-0001\",\"title\":\"Khobar sunset\",\"city\":\"Al Khobar\",\"authorHandle\":\"omar\","
                            + "\"level\":\"public\",\"likes\":0,\"liked\":false,\"url\":\"https://x.test/g/guide-0001\",\"shots\":[]}]")
                    .on("GET /api/cities", 200, "[]")
                    .on("POST /api/guides/guide-0001/like", 200, "{\"likes\":1,\"liked\":true}")
                    .on("DELETE /api/guides/guide-0001/like", 200, "{\"likes\":0,\"liked\":false}");
            signedInAs("Sara", srv.url());
            prefs().edit().putInt("people_tab", 2).commit();
            goHome();
            click(byDescription("People"));
            waitFor("Khobar sunset");
            click(byDescription("Like the guide Khobar sunset, 0 likes"));
            waitForDescription("Unlike the guide Khobar sunset, 1 like");
            click(byDescription("Unlike the guide Khobar sunset, 1 like"));
            for (int i = 0; i < 100 && !srv.saw("DELETE /api/guides/guide-0001/like"); i++) { Thread.sleep(20); idle(); }
            assertTrue("the second press must unlike", srv.saw("DELETE /api/guides/guide-0001/like"));
            waitForDescription("Like the guide Khobar sunset, 0 likes");
        } finally {
            srv.stop();
        }
    }

    /** 6.30 (server 0.8): Explore, a post's actions, comments on an open guide, the bell's activity and the tab's dot. */
    @Test public void peopleExploreCommentsActivity() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            Trip.Line d = new Trip.Line("s1", "Water tower", 26.30, 50.20, 26.31, 50.21, 0);
            d.timeMs = 1_795_000_000_000L;
            String code = ShotLink.encode(d);
            long now = System.currentTimeMillis() / 1000L;
            String g1 = "{\"id\":\"guide-0001\",\"title\":\"Khobar at sunset\",\"city\":\"Al Khobar\",\"author\":\"Omar\","
                    + "\"authorHandle\":\"omar\",\"level\":\"public\",\"likes\":3,\"liked\":false,\"comments\":1,\"month\":12,"
                    + "\"year\":2026,\"updated\":" + (now - 7200) + ",\"url\":\"https://x.test/g/guide-0001\","
                    + "\"shots\":[{\"name\":\"Water tower\",\"code\":\"" + code + "\"}]}";
            String c1 = "{\"id\":\"c1\",\"handle\":\"dina\",\"name\":\"Dina\",\"text\":\"Shot it from the pier, perfect.\","
                    + "\"created\":" + (now - 3600) + ",\"mine\":false,\"canDelete\":false}";
            String c2 = "{\"id\":\"c2\",\"handle\":\"sara\",\"name\":\"Sara\",\"text\":\"Going on Friday\","
                    + "\"created\":" + now + ",\"mine\":true,\"canDelete\":true}";
            srv.on("GET /api/feed", 200, "[]")
                    .on("GET /api/explore", 200, "[" + g1 + "]")
                    .on("GET /api/cities", 200, "[]")
                    .on("GET /api/guides/guide-0001/comments", 200, "[" + c1 + "]")
                    .on("POST /api/guides/guide-0001/comments", 201, "[" + c1 + "," + c2 + "]")
                    .on("POST /api/guides/guide-0001/like", 200, "{\"likes\":4,\"liked\":true}")
                    .on("GET /api/me/activity", 200, "{\"unread\":2,\"items\":["
                            + "{\"kind\":\"comment\",\"created\":" + (now - 600) + ",\"seen\":false,\"handle\":\"dina\",\"name\":\"Dina\","
                            + "\"avatar\":0,\"guide\":\"guide-0003\",\"title\":\"Hejaz station\"},"
                            + "{\"kind\":\"follow\",\"created\":" + (now - 90000) + ",\"seen\":false,\"handle\":\"omar\",\"name\":\"Omar\",\"avatar\":0}]}")
                    .on("POST /api/me/activity/seen", 204, "");
            signedInAs("Sara", srv.url());
            prefs().edit().putInt("people_tab", 2).putBoolean("people_explore", false).commit();
            goHome();
            click(byDescription("People"));
            waitFor("Follow a few people to start");                     // 6.40: a new account's feed starts with people
            shot("27-people-feed-quiet");
            click(find("Explore"));
            waitFor("Khobar at sunset");
            waitForPrefix("@omar · Al Khobar · 2");                      // when it was shared
            shot("27b-people-explore");
            click(byDescription("Like the guide Khobar at sunset, 3 likes"));
            assertNotNull("flips at the tap", byDescription("Unlike the guide Khobar at sunset, 4 likes"));
            click(byDescription("1 comment: open them"));
            waitFor("Shot it from the pier, perfect.");
            android.widget.EditText box = null;
            for (View v : allViews(root())) if (v instanceof android.widget.EditText && "Add a comment".contentEquals(((android.widget.EditText) v).getHint())) box = (android.widget.EditText) v;
            assertNotNull(box);
            box.setText("Going on Friday");
            click(byDescription("Send the comment"));
            for (int i = 0; i < 100 && !srv.saw("POST /api/guides/guide-0001/comments"); i++) { Thread.sleep(20); idle(); }
            assertTrue(srv.saw("POST /api/guides/guide-0001/comments"));
            for (int i = 0; i < 50 && box.length() > 0; i++) { Thread.sleep(20); idle(); }
            assertEquals("the box empties once it is sent", 0, box.length());
            shot("27c-people-comments");
            act.onBackPressed();
            idle();
            waitFor("Khobar at sunset");
            click(byDescription("Activity: likes, follows and comments"));
            waitFor("1\u00a0d");
            shot("27d-people-activity");
            for (int i = 0; i < 100 && !srv.saw("POST /api/me/activity/seen"); i++) { Thread.sleep(20); idle(); }
            assertTrue("opening it marks all seen", srv.saw("POST /api/me/activity/seen"));
            act.onBackPressed();
            idle();
            waitFor("Khobar at sunset");                                 // Back: the page under it
        } finally {
            srv.stop();
        }
    }

    /** A friends-only guide cannot open on the web (no sign-in there), so a tap opens its shot in the app (3.37 review). */
    @Test public void friendsGuideOpensInTheApp() throws Exception {
        offline();
        StubServer srv = new StubServer();
        try {
            Trip.Line d = new Trip.Line("s1", "Water tower", 26.30, 50.20, 26.31, 50.21, 0);
            d.timeMs = 1_795_000_000_000L;
            String code = ShotLink.encode(d);
            srv.on("GET /api/feed", 200, "[{\"id\":\"guide-0002\",\"title\":\"Friends tower\",\"city\":\"Doha\",\"authorHandle\":\"bader\","
                            + "\"level\":\"friends\",\"likes\":0,\"liked\":false,\"url\":\"https://x.test/g/guide-0002\","
                            + "\"shots\":[{\"name\":\"Water tower\",\"code\":\"" + code + "\"}]}]")
                    .on("GET /api/cities", 200, "[]");
            signedInAs("Sara", srv.url());
            prefs().edit().putInt("people_tab", 2).commit();
            goHome();
            click(byDescription("People"));
            waitFor("Friends tower");
            click(byDescription("Open the guide Friends tower"));
            idle();
            click(byDescription("Open the shot Water tower"));
            idle();
            android.app.Dialog dlg = ShadowDialog.getLatestDialog();
            assertTrue("no question before the shot is seen", dlg == null || !dlg.isShowing());
            assertEquals("the shot is open, not saved", 0, Trip.loadLines(act).size());
            assertNull("no browser: the web page would say Not found", shadowOf(act).getNextStartedActivity());
        } finally {
            srv.stop();
        }
    }

    /** Your shot: Save in one press (named later), Remind me, Directions; Saved lists it and opens it again. */
    @Test public void yourShotSaveRemindDirections() throws Exception {
        offline();
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Save this shot"));
        waitForPrefix("Saved as Shot 1");
        shot("08-your-shot-saved");
        assertEquals(1, Trip.loadLines(act).size());
        assertEquals(prefs().getLong("shot_ms", 0), Trip.loadLines(act).get(0).timeMs);
        assertNotNull(byDescription("Done: saved as Shot 1"));    // 6.40: saved, the key is the way out

        click(byDescription("Remind me 30 minutes before"));
        assertEquals(1, Reminders.all(act).size());
        assertNotNull(byDescription("Reminder set. Tap to take it off"));

        click(byDescription("Directions to your spot"));
        android.content.Intent go = shadowOf(act).getNextStartedActivity();
        assertNotNull(go);
        assertTrue(go.getData().toString().startsWith("geo:"));

        goHome();
        click(byDescription("Saved"));
        waitFor("Shot 1");
        shot("09-saved-shots");
        assertNotNull(byDescription("Reminder set. Tap to take it off"));
        click(describedFrom("Open Shot 1"));
        assertTrue(stepBar().equals("Step Your shot"));
        act.onBackPressed();                               // back to Saved, where it was opened (audit 3.2.2)
        idle();
        assertNotNull(describedFrom("Open Shot 1"));
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));    // and from Saved, Home
    }

    /** The viewfinder: Move shows the joystick to walk where you stand; Back closes it first; Save saves the shot. */
    @Test public void viewfinderMoveAndSave() throws Exception {
        offline();
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        click(byDescription("Move: walk where you stand"));
        // Present is not enough: the sheet has a shadow (elevation), and Android draws and touches a higher view on
        // top whatever the order. The Move map was hidden under it from 3.1.1 (Ali's test, 2026-11-15).
        View panel = byDescription("Joystick: push to walk");
        while (!(panel.getParent() instanceof FrameScreen)) panel = (View) panel.getParent();
        ViewGroup over = (ViewGroup) panel.getParent();
        for (int i = 0; i < over.getChildCount(); i++)
            if (over.getChildAt(i) != panel) assertTrue("the joystick is on top", panel.getZ() > over.getChildAt(i).getZ());
        shot("10-viewfinder-joystick");
        shot("10-viewfinder-move");
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        long before = f.time();
        f.moveTo(YOU_LAT + 0.001, YOU_LON);
        idle();
        assertEquals(YOU_LAT + 0.001, Double.parseDouble(prefs().getString("you_lat", "0")), 1e-9);
        // The answer is worked out again for the new spot; the time stays (owner, 5.20: move around at the same time)
        settled();
        assertEquals("the viewfinder keeps its time", before, f.time());
        act.onBackPressed();
        idle();
        assertNull(walk(root(), "Joystick: push to walk", false, true));
        assertNotNull(ofType(root(), FrameScreen.class));       // the viewfinder is still open
        click(byDescription("Save this shot"));
        waitForPrefix("Saved as Shot 1");
        act.onBackPressed();
        idle();
        assertNull(ofType(root(), FrameScreen.class));
        assertTrue(stepBar().equals("Step Your shot"));
    }

    // ---- fixes from the whole-branch review ----

    /** Review 1, 6.40: Your shot is one body's moment: the bar offers no Sun / Moon there (it threw you back a step). */
    @Test public void yourShotHasNoBodySwitch() throws Exception {
        waitForPrefix("Sun at the far end");
        useSoonest();
        assertTrue(stepBar().equals("Step Your shot"));
        View body = walk(root(), "Sun or moon: Sun", false, true);
        assertTrue("no body key on Your shot", body == null || !body.isShown());
    }

    /** Review 2: a moon moment opened from the trip opens as a moon shot. */
    @Test public void tripMomentKeepsItsBody() throws Exception {
        Trip.Line l = new Trip.Line("x", "Line", YOU_LAT, YOU_LON, SUB_LAT, SUB_LON, 0);
        act.showMoment(l, System.currentTimeMillis() + 86400000L, true);
        idle();
        boolean moon = false;            // 4.10.1: the step bar is under the viewfinder, not drawn, still the shot's
        for (View v : allViews(root())) if (v.getContentDescription() != null && "Sun or moon: Moon".contentEquals(v.getContentDescription())) moon = true;
        assertTrue(moon);
    }

    /** Review 3: once You moves, the shot on screen is not the saved one any more. */
    @Test public void movingYouUnsavesTheShot() throws Exception {
        offline();
        waitForPrefix("Sun at the far end");
        useSoonest();
        click(byDescription("Save this shot"));
        assertNotNull(describedFrom("Done: saved as "));
        // You moved by a way that does not go through the map's tap (a drag, Line it up, a new spot): simulated
        // by changing where You is saved and opening the screen again.
        prefs().edit().putString("you_lat", "" + (YOU_LAT + 0.002)).apply();
        ctl.recreate();
        act = ctl.get();
        idle();
        assertTrue(stepBar().equals("Step Your shot"));
        assertNotNull(byDescription("Save this shot"));
    }

    /** Review 5: Back from Your shot to Build it keeps the picture as it was left. */
    @Test public void buildItKeepsThePicture() throws Exception {
        fresh(null, SUB, "3,0,1");
        prefs().edit().putBoolean("drone", true).apply();
        open();
        waitForPrefix(" of Big Ben");
        pick("Light", "Sunrise");
        waitFor("Fly here");
        waitForPrefix(" of Big Ben");
        clickWhenReady("Fly here");
        assertTrue(stepBar().equals("Step Your shot"));
        act.onBackPressed();
        idle();
        // 3.22: the settings are folded once Done is pressed; the row that names them says the light was kept
        assertNotNull(describedFrom("More choices: Sunrise ·"));
    }

    /** 6.26.1 (owner: "I saved only line of sight and it didn't save"): a saved shot takes a line of sight, and back. */
    @Test public void aSavedShotKeepsALineOfSight() throws Exception {
        fresh(null, SUB, "3,0,1");
        prefs().edit().putBoolean("drone", true).apply();
        open();
        waitForPrefix(" of Big Ben");
        clickWhenReady("Fly here");
        click(byDescription("Save this shot"));
        waitForPrefix("Saved as ");
        java.util.List<Trip.Line> lines = Trip.loadLines(act);
        assertEquals(1, lines.size());
        assertTrue("saved with a height", lines.get(0).height > 0);
        act.subjectHeight(0, lines.get(0).kind);
        idle();
        assertEquals("a line of sight is kept", 0, Trip.loadLines(act).get(0).height, 1e-9);
        waitForPrefix("Saved as a line of sight");
        act.subjectHeight(42, 4);
        idle();
        assertEquals(42, Trip.loadLines(act).get(0).height, 1e-9);
        assertEquals(4, Trip.loadLines(act).get(0).kind);
    }

    /** Review 8: starting Build the shot sets your spot aside; back on Home it is back. */
    @Test public void buildTheShotSetsYouAsideNotAway() throws Exception {
        goHome();
        startTool(Flow.BUILD);
        assertFalse(prefs().contains("you_lat"));
        goHome();
        assertEquals(YOU_LAT, Double.parseDouble(prefs().getString("you_lat", "0")), 1e-9);
    }

    /** Review 9: the phone switching to dark mode mid-tool restarts the screen on the same step, not on Home. */
    @Test public void restartMidToolKeepsTheStep() throws Exception {
        waitForPrefix("Sun at the far end");
        ctl.recreate();
        act = ctl.get();
        idle();
        assertTrue(stepBar().startsWith("Step 3 of 3"));
    }

    /** Saved: empty, then a shot saved on Your shot, its moments in the trip, plan one, remove it with Undo, Back. */
    @Test public void savedShotsTripRemoveAndBack() throws Exception {
        offline();
        goHome();
        click(byDescription("Saved"));
        waitForPrefix("Shots you save show here.");       // one way to save: Save on Your shot (audit 3.2.2)
        shot("12-saved-empty");
        act.onBackPressed();
        idle();
        startTool(Flow.LINE);         // a clean start: the subject, then where you stand (3.8)
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(find("Next"));
        act.tapMap(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON));
        idle();
        click(find("Next"));
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Save this shot"));
        goHome();
        click(byDescription("Saved"));
        waitFor("Shot 1");
        click(tab("Trips"));
        openTrip();
        waitForDescribed("Place 1");
        shot("13-saved-trip");

        // A bell sets a reminder and an alarm.
        click(byDescription("Remind me 30 minutes before"));
        assertEquals(1, Reminders.all(act).size());
        AlarmManager am = (AlarmManager) act.getSystemService(Context.ALARM_SERVICE);
        assertNotNull(shadowOf(am).getNextScheduledAlarm());

        // 4.30: in a trip, the shot is removed from its book (asked first), its reminder with it
        fromCard("Remove");
        idle();
        assertNotNull("5.0: removed at once, with Undo", find("Undo"));
        assertEquals(0, Reminders.all(act).size());
        assertTrue(Trip.loadLines(act).isEmpty());
        act.onBackPressed();                              // 4.19: the open trip closes onto the shelf, its tabs come back
        idle();

        // Back closes Saved (back on Home), then leaves the app.
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));
        assertFalse(act.isFinishing());
        act.onBackPressed();
        assertTrue(act.isFinishing());
    }

    /** The sun on its day path is dragged round you: the time follows it (3.20, owner: "move the day by dragging the sun"). */
    @Test public void dragTheSunMovesTheDay() throws Exception {
        waitFor("All times");
        waitForPrefix("Sun at the far end");
        click(tab("Day chart"));
        waitForPrefix("Drag the chart to change the time.");
        java.lang.reflect.Field lf = MainActivity.class.getDeclaredField("lineOverlay");
        lf.setAccessible(true);
        Object layer = lf.get(act);
        java.lang.reflect.Field dx = layer.getClass().getDeclaredField("dayX"), dy = layer.getClass().getDeclaredField("dayY");
        dx.setAccessible(true);
        dy.setAccessible(true);
        java.lang.reflect.Field cf = MainActivity.class.getDeclaredField("cursorMs");
        cf.setAccessible(true);
        // a time with the sun up, so the body stands on its drawn path
        java.lang.reflect.Field df = MainActivity.class.getDeclaredField("dayStart");
        df.setAccessible(true);
        cf.setLong(act, df.getLong(act) + 12 * 3600000L);
        java.lang.reflect.Field mf = MainActivity.class.getDeclaredField("map");
        mf.setAccessible(true);
        GeoMap gm = (GeoMap) mf.get(act);
        gm.view().invalidate();
        root().layout(0, 0, 1080, 2340);
        gm.view().draw(new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1080, 2340, android.graphics.Bitmap.Config.ARGB_8888)));
        float x = dx.getFloat(layer), y = dy.getFloat(layer);
        assertFalse("the body is drawn on its path", Float.isNaN(x));
        long before = cf.getLong(act);
        java.lang.reflect.Field yf = MainActivity.class.getDeclaredField("you");
        yf.setAccessible(true);
        android.graphics.Point a = gm.toPixels((org.osmdroid.util.GeoPoint) yf.get(act));
        // turn the finger 25 degrees round you, the way the sun goes (clockwise in the northern sky's south)
        double ang = Math.atan2(x - a.x, -(y - a.y)) + Math.toRadians(25), r = Math.hypot(x - a.x, y - a.y);
        int[] at = new int[2];
        gm.view().getLocationInWindow(at);
        drag(act.getWindow().getDecorView(), at[0] + x, at[1] + y,
                at[0] + a.x + (float) (Math.sin(ang) * r), at[1] + a.y - (float) (Math.cos(ang) * r));
        long after = cf.getLong(act);
        assertTrue("the time moved with the sun: " + before + " -> " + after, Math.abs(after - before) > 20 * 60000L);
        assertTrue("the same day", after >= df.getLong(act) && after < df.getLong(act) + 24 * 3600000L);
        shot("2b-day-sun-dragged");
    }

    /** A finger on the glass of a view: down, moves, up (the clock moves on with it). */
    private void drag(View v, float x1, float y1, float x2, float y2) {
        long t0 = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, x1, y1, 0));
        for (int i = 1; i <= 10; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16));
            v.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(),
                    android.view.MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * i / 10f, y1 + (y2 - y1) * i / 10f, 0));
        }
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_UP, x2, y2, 0));
        idle();
    }

    /** Build the shot: a drag off the sun frames the picture, a drag on it moves it, Centre puts it back (3.3). */
    @Test public void buildTheShotFramesByDrag() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear().putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putString("subject_name", "Big Ben").putFloat("subject_h", 96).putInt("subject_kind", 4)
                .putBoolean("drone", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15")
                .putString("flow", "3,0,1").apply();
        open();
        waitForPrefix(" of Big Ben");
        ComposeScreen cs = (ComposeScreen) ofType(root(), ComposeScreen.class);
        FrameView fv = (FrameView) ofType(cs, FrameView.class);
        assertEquals(0, cs.panDeg(), 1e-9);
        assertTrue(Double.isNaN(cs.framePitch()));
        assertNull("no Centre while centred", walk(root(), "Centre: put the subject back in the middle", false, true));
        float[] body = fv.bodyOnScreen();
        assertNotNull(body);
        double[] bodyBefore = cs.bodyPlace();

        // Off the sun: the picture swings and tilts; the sun stays where it is on the subject.
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 60 * k, body[1] + 60 * k);
        assertTrue("swung", Math.abs(cs.panDeg()) > 0.5);
        assertFalse("tilted", Double.isNaN(cs.framePitch()));
        assertEquals(bodyBefore[0], cs.bodyPlace()[0], 1e-6);
        assertEquals(bodyBefore[1], cs.bodyPlace()[1], 1e-6);
        assertNotNull(byDescription("Centre: put the subject back in the middle"));
        shot("17c-build-the-shot-framed");

        // On the sun: the sun moves, the framing does not.
        double pan = cs.panDeg();
        body = fv.bodyOnScreen();
        drag(fv, body[0], body[1], body[0] - 40 * k, body[1] + 30 * k);   // inward: at the edge it stops (Ali, 3.3)
        assertEquals(pan, cs.panDeg(), 1e-9);
        assertTrue("the sun moved", Math.abs(cs.bodyPlace()[0] - bodyBefore[0]) > 0.2);

        // Never so far that the subject leaves the picture.
        body = fv.bodyOnScreen();
        drag(fv, 20 * k, body[1] + 140 * k, fv.getWidth() - 20 * k, body[1] + 140 * k);
        drag(fv, 20 * k, body[1] + 140 * k, fv.getWidth() - 20 * k, body[1] + 140 * k);
        assertTrue("subject in frame", Math.abs(cs.panDeg()) <= cs.halfWidthDeg() - 2 + 1e-6);   // at least 2 degrees in
        body = fv.bodyOnScreen();
        float away = body[0] < fv.getWidth() / 2f ? fv.getWidth() - 30 * k : 30 * k;     // a big tilt, off the sun
        drag(fv, away, 300 * k, away, 20 * k);
        float[] q = fv.bodyOnScreen();
        assertNotNull(q);
        android.graphics.RectF f = fv.frameRect();
        assertTrue("the sun stays in the picture: " + q[0] + "," + q[1] + " in " + f, f.contains(q[0], q[1]));

        // Centre: back to the middle at the usual tilt.
        click(byDescription("Centre: put the subject back in the middle"));
        assertEquals(0, cs.panDeg(), 1e-9);
        assertTrue(Double.isNaN(cs.framePitch()));
    }

    /**
     * 6.48 (owner: "the viewfinder for the composer doesn't show the 3D building, but the general subject"): the subject in
     * its own mapped shape with what stands round it, before and after the answer, and after another distance.
     */
    @Test public void theComposerShowsTheBuildingItself() throws Exception {
        java.util.List<Buildings.B> list = new java.util.ArrayList<>();
        // the subject: an L of two wings, 96 m tall as Big Ben is here; the pin inside its corner
        list.add(new Buildings.B(new double[]{-8, 52, 52, 8, 8, -8}, new double[]{-8, -8, 8, 8, 60, 60}, 96, false));
        for (int i = 0; i < 12; i++) list.add(block(i * 30, 150, 0, 24, 40, 20 + (i * 13) % 35));   // a ring of others round it
        Buildings.keep(new Buildings.Area(SUB_LAT, SUB_LON, 0, list));
        Buildings.enabled = true;
        try {
            ComposeScreen cs = openBuild(null, null);
            waitFor("Fly here");
            idle();
            FrameView v = (FrameView) ofType(cs, FrameView.class);
            assertTrue("the subject is its own building", v.ownForTest());
            // the 12 of this test, and with a network also the map's own round the spot, once they are read
            assertTrue("and the others stand round it: " + v.othersForTest(), v.othersForTest() >= 12);
            shot("62-compose-own-building");
            cs.distanceForTest(260);
            idle();
            assertTrue("still, while the new answer is worked out", v.ownForTest());
            waitForPrefix("Distance 260 m");
            shot("62-compose-own-building-near");
        } finally {
            Buildings.enabled = false;
            Buildings.keep(null);
        }
    }

    /**
     * 6.53 (owner: "the option to rotate the building manually, with the limitations for the time period set"): the slider
     * turns the building at once, the day follows, the ends are the days' own, and the whole year turns it far more.
     */
    @Test public void theComposerTurnsTheBuilding() throws Exception {
        java.util.List<Buildings.B> list = new java.util.ArrayList<>();
        list.add(new Buildings.B(new double[]{-8, 52, 52, 8, 8, -8}, new double[]{-8, -8, 8, 8, 60, 60}, 96, false));
        for (int i = 0; i < 12; i++) list.add(block(i * 30, 150, 0, 24, 40, 20 + (i * 13) % 35));
        Buildings.keep(new Buildings.Area(SUB_LAT, SUB_LON, 0, list));
        Buildings.enabled = true;
        try {
            ComposeScreen cs = openBuild(null, null);
            waitFor("Fly here");
            double soonest = cs.pickedForTest()[0], aim = cs.aimForTest(), dist = cs.pickedForTest()[1];
            shot("72-turn-soonest");
            assertTrue(cs.turnStopsForTest() > 5);
            cs.turnForTest(1, false);
            idle();
            double farAim = cs.aimForTest(), farDay = cs.pickedForTest()[0];
            assertTrue("the building turns under the finger: " + aim + " to " + farAim, Math.abs(FrameMath.diff(farAim, aim)) > 4);
            assertTrue("its day follows, within six weeks", farDay > soonest && farDay < soonest + 43 * 86_400_000L);
            assertFalse("not taken while it turns", find("Fly here").isEnabled());
            cs.turnForTest(1, true);
            assertNotNull("it says why it stops there", walk(root(), "As far as it turns in the next 6 weeks", true, false));
            for (int i = 0; i < 200 && !find("Fly here").isEnabled(); i++) { Thread.sleep(25); idle(); }
            assertEquals("let go: that day stays the answer", farDay, cs.pickedForTest()[0], 60_000);
            assertEquals(farAim, cs.aimForTest(), 0.2);
            assertEquals("the same distance", dist, cs.pickedForTest()[1], dist * 0.05);
            shot("72-turn-end");
            click(find("Whole year"));
            for (int i = 0; i < 400 && cs.turnStopsForTest() < 60; i++) { Thread.sleep(25); idle(); }
            assertEquals("the same side after more days", farAim, cs.aimForTest(), 0.5);
            cs.turnForTest(1, true);
            for (int i = 0; i < 200 && !find("Fly here").isEnabled(); i++) { Thread.sleep(25); idle(); }
            assertTrue("a year turns it far more: " + farAim + " to " + cs.aimForTest(), Math.abs(FrameMath.diff(cs.aimForTest(), farAim)) > 40);
            shot("72-turn-year");
        } finally {
            Buildings.enabled = false;
            Buildings.keep(null);
        }
    }

    /** A picture as a phone writes it: the sky, a tower, the sun beside it, and its EXIF. */
    private android.net.Uri takenPhoto(PhotoShot s, double way, double tilt, double subWay, double topAlt, boolean place, boolean compass) throws Exception {
        int w = 1600, h = 1200;
        s.width = w;
        s.height = h;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        q.setShader(new android.graphics.LinearGradient(0, 0, 0, h, 0xFF31558C, 0xFFF6B26B, android.graphics.Shader.TileMode.CLAMP));
        c.drawPaint(q);
        q.setShader(null);
        double[] sun = s.body(false), at = PhotoShotTest.seen(s, way, tilt, sun[0], sun[1]), top = PhotoShotTest.seen(s, way, tilt, subWay, topAlt),
                foot = PhotoShotTest.seen(s, way, tilt, subWay, 0);
        q.setColor(0xFFFFF3C4);
        c.drawCircle((float) at[0] * w, (float) at[1] * h, 34, q);
        q.setColor(0xFF1D2430);
        c.drawRect((float) top[0] * w - 26, (float) top[1] * h, (float) top[0] * w + 26, h, q);
        c.drawRect(0, (float) foot[1] * h, w, h, q);
        File f = new File(act.getCacheDir(), "taken-" + place + ".jpg");
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 92, o); }
        android.media.ExifInterface e = new android.media.ExifInterface(f.getPath());
        e.setAttribute("DateTimeOriginal", "2026:06:18 20:12:30");
        e.setAttribute("DateTime", "2026:06:18 20:12:30");
        if (place) {
            e.setAttribute("GPSLatitude", "51/1,30/1,1980/100");
            e.setAttribute("GPSLatitudeRef", "N");
            e.setAttribute("GPSLongitude", "0/1,7/1,840/100");
            e.setAttribute("GPSLongitudeRef", "W");
            e.setAttribute("GPSDateStamp", "2026:06:18");
            e.setAttribute("GPSTimeStamp", "19:12:20");
            if (compass) {
                e.setAttribute("GPSImgDirection", Math.round(way * 10) + "/10");
                e.setAttribute("GPSImgDirectionRef", "T");
            }
        }
        e.setAttribute("FocalLengthIn35mmFilm", "26");
        e.saveAttributes();
        return android.net.Uri.fromFile(f);
    }

    private PhotoPage photoPage() { return (PhotoPage) ofType(act.getWindow().getDecorView(), PhotoPage.class); }

    private PhotoPage readPhoto(android.net.Uri uri) throws Exception {
        PhotoPage.State st = PhotoPage.read(act, uri);
        assertNotNull(st);
        act.showPhotoPage(st);
        idle();
        assertNotNull(photoPage());
        return photoPage();
    }

    /**
     * 6.53 (owner: "recalculate the shot based on the photo I have taken"): the photo's place, time and lens are read, the
     * sun marked in it says which way it looked, the tower that way is its subject; then the shot, and another day for it.
     */
    @Test public void aPhotoIsReadBackIntoItsShot() throws Exception {
        PhotoShot s = PhotoShot.read(k -> {
            java.util.Map<String, String> m = PhotoShotTest.tags();
            m.put("OffsetTimeOriginal", "+01:00");
            return m.get(k);
        });
        s.width = 4;
        s.height = 3;
        double way = 298, tilt = 8, subWay = 290, topAlt = Buildings.topAlt(96, 592);
        Buildings.keep(PhotoShotTest.street(s, subWay));
        Buildings.enabled = true;
        try {
            fresh(null, null, null);
            goHome();
            click(byDescription(Flow.toolName(Flow.ONE)));
            idle();
            assertNotNull("a way in on the Shot planner's question", describedFrom("From a photo"));
            shot("73-photo-question");
            android.net.Uri uri = takenPhoto(s, way, tilt, subWay, topAlt, true, false);
            PhotoPage page = readPhoto(uri);
            PhotoShot got = page.shotForTest();
            assertEquals("the moment, by the satellites' clock", s.timeMs, got.timeMs, 0);
            assertEquals(26, got.lens, 0);
            assertNull("no compass in it", got.camera());
            shotAll("73-photo-1-read");
            double[] sun = s.body(false), at = PhotoShotTest.seen(s, way, tilt, sun[0], sun[1]), top = PhotoShotTest.seen(s, way, tilt, subWay, topAlt);
            page.tapPhotoForTest(at[0], at[1]);
            assertEquals("the sun in it says which way it looked", way, got.camera()[0], 0.3);
            page.tapPhotoForTest(top[0], top[1]);
            for (int i = 0; i < 200 && got.subHeight < 90; i++) { Thread.sleep(25); idle(); }
            assertEquals("the tower that way", 96, got.subHeight, 0.1);
            assertNotNull(walk(act.getWindow().getDecorView(), "You stood 600 m ESE of your subject", true, false));
            shotAll("73-photo-2-found");
            scrollToEnd(page);
            shotAll("73-photo-3-facts");
            click(find("Open the shot"));
            idle();
            assertNull("the page is gone", photoPage());
            assertNotNull("the shot itself", find("Save"));
            assertNotNull(find("Another day"));
            assertNotNull(walk(root(), "From your photo", true, false));
            shot("73-photo-4-shot");
            click(describedFrom("Your shot as a picture"));        // the viewfinder, looking as the photo did
            idle();
            shot("73-photo-4-viewfinder");
            act.onBackPressed();
            idle();
            act.onBackPressed();
            idle();
            assertNotNull("Back: the page as it was", photoPage());
            assertTrue(photoPage().shotForTest().hasSun() && photoPage().shotForTest().hasSubject());
            click(find("Open the shot"));
            idle();
            click(find("Save"));
            Trip.Line kept = Trip.loadLines(act).get(0);
            for (int i = 0; i < 200 && Photos.list(act, kept.id).isEmpty(); i++) { Thread.sleep(25); idle(); }
            assertEquals("the photo is kept with it", 1, Photos.list(act, kept.id).size());
            assertEquals(s.timeMs, kept.timeMs, 0);
            assertEquals("framed as the photo is", FrameMath.diff(way, subWay), kept.panDeg, 1);
            assertEquals(tilt, kept.pitch, 0.5);
            click(find("Another day"));
            for (int i = 0; i < 400 && describedFromOrNull("From the same spot") == null; i++) { Thread.sleep(25); idle(); }
            shotAll("73-photo-5-again");
            click(describedFromOrNull("From another spot"));
            idle();
            shotAll("73-photo-6-days");
            act.onBackPressed();
            click(find("Another day"));
            for (int i = 0; i < 400 && describedFromOrNull("From the same spot") == null; i++) { Thread.sleep(25); idle(); }
            click(describedFromOrNull("From the same spot"));
            idle();
            View first = null;
            for (View v : allViews(act.getWindow().getDecorView())) if (v instanceof android.widget.TextView && ((android.widget.TextView) v).getText().toString().startsWith("Jun 7\u00a0")) first = v;
            assertNotNull("the same light at the same place comes back in June", first);
            while (!first.hasOnClickListeners()) first = (View) first.getParent();
            click(first);
            idle();
            assertNotNull("a shot still to come", find("Open the viewfinder"));
            shotAll("73-photo-7-next");
            click(find("Save"));
            idle();
            assertTrue("asked: the photo's own shot, or a new one", org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog() == null
                    || !org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().isShowing() || Trip.loadLines(act).size() == 1);
        } finally {
            Buildings.enabled = false;
            Buildings.keep(null);
            for (Trip.Line l : Trip.loadLines(act)) Photos.removeAll(act, l.id);
        }
    }

    /** A photo with its place taken out asks for it, one thing at a time; the subject on the map says which way it looked. */
    @Test public void aPhotoWithoutAPlaceAsksForIt() throws Exception {
        PhotoShot s = PhotoShot.read(PhotoShotTest.tags()::get);
        fresh(null, null, null);
        PhotoPage page = readPhoto(takenPhoto(s, 298, 8, 290, 9, false, false));
        assertFalse(page.shotForTest().hasYou());
        assertNotNull(walk(act.getWindow().getDecorView(), "Tap the map where you stood", true, false));
        shotAll("74-photo-no-place");
        click(find("Open the shot"));
        assertNotNull("nothing opens without it", photoPage());
        page.tapMapForTest(YOU_LAT, YOU_LON);
        assertNotNull(walk(act.getWindow().getDecorView(), "Tap your subject on the map", true, false));
        page.setTimeForTest(2026, 5, 18, 19, 40);
        assertNotNull("a time put in by hand is the place's own", walk(act.getWindow().getDecorView(), "7:40", true, false));
        page.setTimeForTest(2026, 5, 18, 20, 12);
        page.tapMapForTest(SUB_LAT, SUB_LON);
        assertEquals(Astro.bearing(YOU_LAT, YOU_LON, SUB_LAT, SUB_LON), page.shotForTest().camera()[0], 1e-6);
        assertNotNull(walk(act.getWindow().getDecorView(), "You stood ", true, false));
        click(find("Open the shot"));
        for (int i = 0; i < 1200 && photoPage() != null; i++) { Thread.sleep(25); idle(); }     // the time zone is waited for
        assertNull(photoPage());
        assertNotNull(find("Save"));
        assertNotNull("the clock on the photo, whatever the phone's zone", walk(root(), "8:12", true, false));
        act.onBackPressed();
        idle();
        act.onBackPressed();
        idle();
        assertNull("Back closes the page", photoPage());
        assertNotNull("onto the question it was asked from", find("What do you have in mind?"));
    }

    private void scrollToEnd(View in) {
        android.widget.ScrollView v = (android.widget.ScrollView) ofType(in, android.widget.ScrollView.class);
        v.scrollTo(0, v.getChildAt(0).getHeight());
        idle();
    }

    /** 6.48: one list of the buildings of two readings, each once, each where it stands. */
    @Test public void twoReadingsOfTheBuildingsJoin() {
        Buildings.Area a = new Buildings.Area(YOU_LAT, YOU_LON, 90, new java.util.ArrayList<>()), b = new Buildings.Area(SUB_LAT, SUB_LON, 0, new java.util.ArrayList<>());
        double se = a.east(SUB_LON), sn = a.north(SUB_LAT);
        a.list.add(new Buildings.B(new double[]{se, se + 10, se + 10, se}, new double[]{sn, sn, sn + 10, sn + 10}, 20, false));
        b.list.add(new Buildings.B(new double[]{0, 10, 10, 0}, new double[]{0, 0, 10, 10}, 20, false));        // the same one
        b.list.add(new Buildings.B(new double[]{100, 110, 110, 100}, new double[]{0, 0, 10, 10}, 30, false));   // one more
        Buildings.Area j = Buildings.join(a, b);
        assertEquals(2, j.list.size());
        assertEquals(se + 100, j.list.get(1).e[0], 0.5);
        assertEquals(sn, j.list.get(1).n[0], 0.5);
        assertTrue(Buildings.join(null, b) == b && Buildings.join(a, null) == a);
    }

    /** Build the shot as it opens on Big Ben for these tests, with this framing remembered from last time. */
    private ComposeScreen openBuild(String pan, String pitch) {
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences.Editor e = app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear()
                .putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putString("subject_name", "Big Ben").putFloat("subject_h", 96).putInt("subject_kind", 4)
                .putBoolean("drone", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15")
                .putString("flow", "3,0,1");
        if (pan != null) e.putString("frame_pan", pan).putString("frame_pitch", pitch);
        e.apply();
        open();
        try {
            waitForPrefix(" of Big Ben");
        } catch (InterruptedException x) {
            throw new RuntimeException(x);
        }
        return (ComposeScreen) ofType(root(), ComposeScreen.class);
    }

    /** Lays out and draws a view, so what it says about its picture is what is on screen now. */
    private static FrameView drawn(FrameView fv) {
        View r = fv.getRootView();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        Bitmap b = Bitmap.createBitmap(Math.max(1, fv.getWidth()), Math.max(1, fv.getHeight()), Bitmap.Config.ARGB_8888);
        fv.draw(new Canvas(b));
        return fv;
    }

    /** Some of the subject is in the picture: between its foot and its top, inside the frame (the spec's rule). */
    private static void assertSubjectSeen(FrameView fv) {
        float[] foot = fv.subjectOnScreen(), top = fv.subjectTopOnScreen();
        android.graphics.RectF f = fv.frameRect();
        assertNotNull(foot);
        assertNotNull(top);
        assertTrue("the subject's column crosses the picture: x " + foot[0] + " in " + f, foot[0] >= f.left && foot[0] <= f.right);
        assertTrue("some of the subject in the picture: " + top[1] + ".." + foot[1] + " in " + f, top[1] <= f.bottom && foot[1] >= f.top);
    }

    private static void assertInPicture(String what, FrameView fv, float[] q) {
        assertNotNull(what, q);
        assertTrue(what + " in the picture: " + q[0] + "," + q[1] + " in " + fv.frameRect(), fv.frameRect().contains(q[0], q[1]));
    }

    private java.util.List<TextView> texts(View v) {
        java.util.List<TextView> out = new java.util.ArrayList<>();
        for (View x : all(v)) if (x instanceof TextView && x.getVisibility() == View.VISIBLE) out.add((TextView) x);
        return out;
    }

    /** Ali 3.3: the time is the answer: the headline is "Tomorrow · 3:20 PM" or "Nov 23 · 5:52 PM", never cut. */
    @Test public void headlineKeepsTheTime() throws Exception {
        waitForPrefix(" at the far end");
        java.lang.reflect.Method from = MainActivity.class.getDeclaredMethod("setSearchFrom", long.class);
        from.setAccessible(true);
        from.invoke(act, System.currentTimeMillis() + 10 * 86400000L);   // a day with a weekday name, not "Tomorrow"
        idle();
        waitForPrefix(" at the far end");
        boolean found = false;
        for (TextView t : texts(root())) {
            String x = t.getText().toString().replace("\u00a0·", " ·");
            assertFalse("a full weekday in a headline: " + x, x.matches("^(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday), .* · \\d.*"));
            found |= x.matches("^[A-Z][a-z]{2} \\d{1,2} · \\d{1,2}:\\d{2}.*")
                    || x.matches("^\\d{1,2}:\\d{2}( [AP]M)?$");   // 3.9: the card's time alone, the day in its label
        }
        assertTrue("a short headline", found);
    }

    /** Your shot's keys are all on screen, whole, under the picture (3.3). */
    @Test public void yourShotKeysOnScreen() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        sheetTo(Sheet.FULL);                                // 3.9: Your shot pulls; its keys are under the head
        View r = root();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        float k = act.getResources().getDisplayMetrics().density;
        for (String d : new String[]{"Save this shot", "Remind me 30 minutes before", "Directions to your spot"}) {
            View key = byDescription(d);
            int[] at = new int[2];
            key.getLocationInWindow(at);
            assertTrue(d + " whole: " + key.getHeight(), key.getHeight() >= 40 * k - 1);
            assertTrue(d + " on screen: " + (at[1] + key.getHeight()), at[1] + key.getHeight() <= 2340);
        }
    }

    /** Ali 3.3: "Reminder set" fits its key on one line. */
    @Test public void reminderKeyOnOneLine() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Remind me 30 minutes before"));
        // 4.0: a named round key; its name is the TextView under the disc
        android.widget.LinearLayout named = (android.widget.LinearLayout) byDescription("Reminder set. Tap to take it off");
        TextView key = (TextView) named.getChildAt(named.getChildCount() - 1);
        View r = root();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        assertEquals(1, key.getLineCount());
    }

    /** Ali 3.3: a saved shot opens with its subject's name; Back from a Trip moment goes back to Saved. */
    @Test public void savedShotKeepsItsSubjectAndTripMomentsGoBack() throws Exception {
        fresh(YOU, SUB, "1,0,2");
        click(describedFrom("Continue"));
        waitForPrefix("at Big Ben");
        useSoonest();
        click(byDescription("Save this shot"));
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("subjectName");
        f.setAccessible(true);
        f.set(act, null);                                 // the map moved on to another subject
        goHome();
        click(byDescription("Saved"));
        click(tab("All shots"));
        click(describedFrom("Open "));
        waitForPrefix("at Big Ben");
        act.onBackPressed();
        idle();
        click(tab("Trips"));
        openTrip();
        waitForDescribed("Place 1");
        click(describedFrom("Big Ben, "));
        idle();
        // 4.17.1 (owner): a shot opens Your shot, with its map, not the viewfinder
        assertTrue(stepBar().contains("Your shot"));
        shot("13c-trip-opens-your-shot");
        act.onBackPressed();                              // Your shot: back to Saved, where the moment was opened
        idle();
        assertNotNull("back in the open trip", byDescription("Back to your trips"));
        act.onBackPressed();                              // 4.19: Back closes the book onto the shelf
        idle();
        assertNotNull(tab("Trips"));
        assertNotNull(describedFrom("Open the trip "));
    }

    /** Ali 3.3: Centre appearing does not shift the other keys. */
    @Test public void centreKeyDoesNotMoveTheOthers() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        View turn = byDescription("More: turn the camera, help");
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        int[] before = new int[2];
        turn.getLocationInWindow(before);
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 90 * k, body[1] + 100 * k);
        drawn(fv);
        int[] after = new int[2];
        turn.getLocationInWindow(after);
        assertEquals(before[0], after[0]);
    }

    /** Review minor: Save after re-centring in the viewfinder keeps the framing on screen, not the old one. */
    @Test public void saveKeepsTheFramingOnScreen() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 90 * k, body[1] + 100 * k);
        clickWhenReady("Fly here");
        click(byDescription("Save this shot"));
        assertTrue(Math.abs(Trip.loadLines(act).get(0).panDeg) > 0.5);
        click(byDescription("Viewfinder: see the shot as the camera will"));
        ((FrameScreen) ofType(root(), FrameScreen.class)).aimAgain();
        click(describedFrom("Save"));                     // the viewfinder's Save
        assertEquals(0, Trip.loadLines(act).get(0).panDeg, 1e-9);
        assertEquals(1, Trip.loadLines(act).size());
    }

    /** Review minor: a sideways drag swings the picture but leaves the tilt to follow the sun. */
    @Test public void sidewaysDragKeepsTheUsualTilt() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 100 * k, body[1] + 120 * k);
        assertTrue(Math.abs(cs.panDeg()) > 0.5);
        assertTrue("the tilt still follows: " + cs.framePitch(), Double.isNaN(cs.framePitch()));
    }

    private void sheetTo(int stop) {
        ((Sheet) ofType(root(), Sheet.class)).setStop(stop, false);
        idle();
    }

    /** Owner, 3.4: a tool started from Home starts clean; the last points come back with one tap. */
    @Test public void aToolStartsClean() throws Exception {
        goHome();
        startTool(Flow.LINE);
        assertTrue(stepBar().startsWith("Step 1 of 3"));
        assertNull("no old You", prefs().getString("you_lat", null));
        assertNull("no old subject", prefs().getString("subject_lat", null));
        assertNull("no Use the last bar (owner, 3.8)", findOrNull("Use the last"));
    }

    /** Owner, 3.4: Build the shot's Light has Any; When lists the days by Sunset and Sunrise. */
    @Test public void anyLightInBuildTheShot() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        waitForPrefix("°\u00A0up");
        pick("Light", "Any");
        for (int i = 0; i < 100 && walk(root(), "When: Sun", true, true) == null; i++) { Thread.sleep(50); idle(); }
        View when = describedFrom("When: ");
        assertTrue(when.getContentDescription().toString(), when.getContentDescription().toString().matches("When: (Sunset|Sunrise) · .*"));
    }

    @Test public void buildTheShotPanelIsCompact() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        waitForPrefix("°\u00A0up");
        assertNull("no Days field", walk(root(), "Days", false, false));
        assertNotNull("the answer leads with Soonest (3.19.7)", walk(root(), "Soonest", true, false));
        assertNotNull("the distance is named Distance (3.19.7)", walk(root(), "Distance ", true, false));        View when = describedFrom("When: ");
        View stand = find("Fly here");
        boolean sameRow = false;
        for (android.view.ViewParent v = when.getParent(); v instanceof View; v = v.getParent()) sameRow |= v == stand.getParent();
        assertTrue("When sits beside Stand here", sameRow);
        // When stays on one line: "Today to / Tomorrow" read as two choices (roadmap, 3.6)
        View r = root();
        // The words shrink a step per layout until they fit; a longer date ("Tomorrow to Nov 18") takes more passes.
        for (int i = 0; i < 40; i++) {
            r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
            r.layout(0, 0, 1080, 2340);
            idle();
        }
        ViewGroup valueRow = (ViewGroup) ((ViewGroup) ((ViewGroup) when).getChildAt(0)).getChildAt(1);
        TextView wv = (TextView) valueRow.getChildAt(valueRow.getChildCount() - 1);
        if (wv.getLayout() == null) {   // a shrink step asked for a layout the test's passes did not give (a phone's next frame does)
            wv.measure(View.MeasureSpec.makeMeasureSpec(wv.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            wv.layout(wv.getLeft(), wv.getTop(), wv.getRight(), wv.getTop() + wv.getMeasuredHeight());
        }
        assertEquals(wv.getText().toString().replace("\u00a0·", " ·"), 1, wv.getLineCount());
        assertEquals(wv.getText() + " is cut", 0, wv.getLayout().getEllipsisCount(0));
        assertNull("no long hint under the picture", walk(root(), "Drag the picture to frame it", true, false));
        for (TextView t : texts(root())) assertFalse("short words: " + t.getText(), t.getText().toString().replace("\u00a0·", " ·").contains(" tall."));
        // Settings folded: one row naming them; a tap unfolds Light, Look in, On foot / Drone in place.
        assertNull(walk(root(), "Light: Sunset", false, true));
        click(describedFrom("More choices: "));
        assertNotNull(byDescription("Light: Sunset"));
        // 3.22 (owner): open settings take the answer's place; nothing of the answer stays under them
        assertNull("no Fly here under open settings", walk(root(), "Fly here", false, false));
        assertNull("no When under open settings", describedFrom(root(), "When: "));
        assertNull("no Soonest under open settings", walk(root(), "Soonest", true, false));
        assertNotNull(find("Where it sits"));
        // 3.19.7: the Distance slider is marked where it gives a result (3.22: words only for a problem)
        for (int i = 0; i < 100 && !cs.distanceChecked(); i++) {
            Thread.sleep(50);
            idle();
        }
        assertTrue("the slider knows where it gives results", cs.distanceChecked());
        assertNull("no list of ranges", walk(root(), "Results:", true, false));
        shot("17d-build-the-shot-settings-open");
        assertNotNull(find("Drone"));
        click(byDescription("Done: show the answer"));
        assertNull(walk(root(), "Light: Sunset", false, true));
        assertNotNull("the answer is back", find("Fly here"));
        assertNull("no red line under a good answer", walk(root(), "Shaded red", true, false));
        // Help: the tool's guide (3.20), with the how-to; Back closes it and Build the shot is still there.
        click(byDescription("More: turn the camera, help"));
        click(byDescription("Help"));
        idle();
        assertNotNull(find("Place the sun"));
        assertNotNull(walk(root(), "Drag elsewhere to frame it.", true, false));
        act.onBackPressed();
        idle();
        assertNull(findOrNull("Skip"));
        assertNotNull(ofType(root(), ComposeScreen.class));
    }

    /** Owner, 3.4: golden hour is a light of its own; the sun cannot be placed above it (6°). */
    @Test public void goldenHourKeepsTheSunLow() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        waitForPrefix("°\u00A0up");
        click(describedFrom("More choices: "));
        pick("Light", "Sunset golden hour");
        assertNotNull(describedFrom("More choices: Sunset golden hour"));
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0], body[1], body[0], body[1] - 120 * k);     // try to lift it high
        for (int i = 0; i < 40 && cs.bodyPlace()[1] > Light.GOLDEN_TOP + 0.5; i++) { Thread.sleep(50); idle(); }
        assertTrue("in golden hour: " + cs.bodyPlace()[1], cs.bodyPlace()[1] <= Light.GOLDEN_TOP + 0.5);
    }

    /** Owner, 3.4: a sun shot's viewfinder says nothing about the moon (and the other way round). */
    @Test public void viewfinderShowsOnlyTheShotsBody() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameView view = (FrameView) ofType(ofType(root(), FrameScreen.class), FrameView.class);
        assertFalse(view.showsMoon());
        assertTrue(view.showsSun());
        assertNull(walk(root(), "Moon lined up", false, true));
        assertNull(walk(root(), "Moon · ", true, false));
        assertNotNull(walk(root(), "Sun lined up", false, true));
    }

    /** 6.59 (owner): Year draws every time it lines up in the coming year and the paths through the year, at once. */
    @Test public void theYearShowsEveryLineUp() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameView view = (FrameView) ofType(ofType(root(), FrameScreen.class), FrameView.class);
        assertFalse(view.yearShown());
        click(byDescription("Year: every time it lines up this year, and the paths through the year"));
        assertTrue(view.yearShown());
        waitForPrefix("The sun lines up ");
        shot("26d-viewfinder-year");
        click(byDescription("Year: on. Tap to hide it"));
        assertFalse(view.yearShown());
    }

    /** A rotation sensor for the viewfinder's Compass (Robolectric has none). */
    private void addCompass() {
        android.hardware.SensorManager sm = (android.hardware.SensorManager) act.getSystemService(Context.SENSOR_SERVICE);
        shadowOf(sm).addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_ROTATION_VECTOR));
    }

    /** AR (3.5): with Compass on and the camera allowed, the camera shows behind; a landmark sets the compass. */
    @Test public void arCalibratesTheCompassFromALandmark() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA);
        addCompass();
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        FrameView view = (FrameView) ofType(f, FrameView.class);
        click(byDescription("AR: follow the way the phone points"));
        assertTrue("AR drawing", view.isAr());
        assertNotNull("the camera behind", byDescription("Camera"));
        f.feedRaw(100, 5);                                 // the phone's compass reads 100°
        assertEquals(0, FrameMath.diff(view.aimAz(), 100), 0.5);
        // Calibrate: a landmark you can see (not the subject), point the cross at it, Set.
        click(byDescription("Calibrate the compass"));
        click(find("Landmark"));                           // the sun or moon comes first when up (3.26)
        assertNotNull(byDescription("Map: tap a landmark you can see"));
        assertTrue("the cross to aim with", view.showsCross());
        shot("25-ar-calibrate");
        double lmLat = YOU_LAT + 0.004, lmLon = YOU_LON + 0.003;
        f.pickLandmark(lmLat, lmLon);
        click(find("Set"));
        double you0 = Double.parseDouble(prefs().getString("you_lat", "0")), you1 = Double.parseDouble(prefs().getString("you_lon", "0"));
        double truth = Astro.bearing(you0, you1, lmLat, lmLon);
        f.feedRaw(100, 5);                                 // the same reading now aims at the landmark's true bearing
        assertEquals(0, FrameMath.diff(view.aimAz(), truth), 0.5);
        waitForPrefix("Compass set");
        assertEquals(FrameMath.headingOffset(truth, 100), Double.parseDouble(prefs().getString("compass_offset", "0")), 0.01);
        // Compass off: the drawn scene and the lens come back.
        click(byDescription("AR is on. Tap to aim at the subject again"));
        assertFalse(view.isAr());
        assertNull(walk(root(), "Camera", false, true));
    }

    /** 3.26 (owner): the compass is set from the real sun (or moon), and a landmark from where you really are. */
    @Test public void arCalibratesFromTheSunAndFromWhereYouAre() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA);
        addCompass();
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        FrameView view = (FrameView) ofType(f, FrameView.class);
        click(byDescription("AR: follow the way the phone points"));
        f.feedRaw(200, 20);
        long noon = 1781956800000L;                        // 2026-06-20 12:00 UTC: the sun high over London
        f.calClockMs = noon;
        click(byDescription("Calibrate the compass"));
        assertNotNull("the sun up, so it is offered first", walk(root(), "Point the cross at the real sun, then Set.", false, false));
        assertNull("no map for the sun", walk(root(), "Map: tap a landmark you can see", false, true));
        shot("25b-ar-calibrate-sun");
        double you0 = Double.parseDouble(prefs().getString("you_lat", "0")), you1 = Double.parseDouble(prefs().getString("you_lon", "0"));
        double sunAz = Astro.sun(noon, you0, you1)[0];
        click(find("Set"));
        waitForPrefix("Compass set from the sun");
        f.feedRaw(200, 20);
        assertEquals(0, FrameMath.diff(view.aimAz(), sunAz), 0.5);

        // The moon down at that hour: said, and Set refuses
        f.calClockMs = noon;
        click(byDescription("Calibrate the compass"));
        click(find("Moon"));
        if (Astro.moon(noon, you0, you1)[1] <= 0.5) {
            assertNotNull(walk(root(), "The moon is down now. Use the sun or a landmark.", false, false));
            assertFalse(find("Set").isEnabled());
        }

        // A landmark, seen from where the phone is (500 m east of the shot's spot), not from the shot's spot
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        double hereLat = you0, hereLon = you1 + 0.0072;
        f.hereIs(hereLat, hereLon);
        click(find("Landmark"));
        click(find("Where I am"));
        double lmLat = you0 + 0.004, lmLon = you1 + 0.003;
        f.pickLandmark(lmLat, lmLon);
        shot("25c-ar-calibrate-from-here");
        f.feedRaw(200, 20);
        click(find("Set"));
        waitForPrefix("Compass set");
        f.feedRaw(200, 20);
        assertEquals(0, FrameMath.diff(view.aimAz(), Astro.bearing(hereLat, hereLon, lmLat, lmLon)), 0.5);
        assertTrue("not the bearing from the shot's spot",
                Math.abs(FrameMath.diff(view.aimAz(), Astro.bearing(you0, you1, lmLat, lmLon))) > 5);
    }

    /** AR (3.5): camera refused, Compass still follows the phone over the drawn sky. */
    @Test public void arWithoutTheCameraKeepsTheDrawnSky() throws Exception {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.CAMERA);
        addCompass();
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameView view = (FrameView) ofType(ofType(root(), FrameScreen.class), FrameView.class);
        click(byDescription("AR: follow the way the phone points"));
        act.onRequestPermissionsResult(MainActivity.REQ_CAMERA, new String[]{Manifest.permission.CAMERA},
                new int[]{android.content.pm.PackageManager.PERMISSION_DENIED});
        idle();
        assertFalse(view.isAr());
        assertNull(walk(root(), "Camera", false, true));
        assertNotNull(byDescription("AR is on. Tap to aim at the subject again"));
    }

    /** Owner, 3.4: in the viewfinder, Move shows a joystick: push it to walk; the scene and the moment follow. */
    @Test public void joystickWalksYou() throws Exception {
        waitForPrefix(" at the far end");
        useSoonest();
        click(byDescription("Viewfinder: see the shot as the camera will"));
        click(byDescription("Move: walk where you stand"));
        View stick = byDescription("Joystick: push to walk");
        assertNull("no map panel any more", walk(root(), "Map: drag You, or tap where you will stand", false, true));
        // The map and the joystick take the lower part of the screen: the sheet steps aside (owner, 3.4.3)
        assertNull("the sheet is away while walking", walk(ofType(root(), FrameScreen.class), "AR", false, false));
        View mini0 = byDescription("Map: where you stand now");
        View r0 = root();
        r0.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r0.layout(0, 0, 1080, 2340);
        float kk = act.getResources().getDisplayMetrics().density;
        assertTrue("a big map: " + mini0.getHeight(), mini0.getHeight() >= 220 * kk - 1);
        double y0 = Double.parseDouble(prefs().getString("you_lat", "0")), x0 = Double.parseDouble(prefs().getString("you_lon", "0"));
        double before = Astro.distance(y0, x0, SUB_LAT, SUB_LON);
        int[] at = new int[2];
        stick.getLocationInWindow(at);
        float cx = at[0] + stick.getWidth() / 2f, cy = at[1] + stick.getHeight() / 2f;
        long t0 = android.os.SystemClock.uptimeMillis();
        act.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, cx, cy, 0));
        for (int i = 0; i < 40; i++) {                     // push forward (up) for two seconds
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
            act.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(),
                    android.view.MotionEvent.ACTION_MOVE, cx, cy - stick.getHeight() / 2f, 0));
        }
        act.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_UP, cx, cy - stick.getHeight() / 2f, 0));
        idle();
        double y1 = Double.parseDouble(prefs().getString("you_lat", "0")), x1 = Double.parseDouble(prefs().getString("you_lon", "0"));
        double after = Astro.distance(y1, x1, SUB_LAT, SUB_LON);
        assertTrue("walked towards the subject: " + before + " -> " + after, after < before - 5);
        // The small map beside the joystick shows where you are now (owner, 3.4.2)
        org.osmdroid.views.MapView mini = (org.osmdroid.views.MapView) byDescription("Map: where you stand now");
        FrameScreen fs = (FrameScreen) ofType(root(), FrameScreen.class);
        assertEquals(y1, fs.walkMapYou()[0], 1e-6);
        assertEquals(x1, fs.walkMapYou()[1], 1e-6);
        // 6.19.1: you sit a little under the map's middle (22% of its height), so its middle is that far ahead of you
        float mpx = mini.getProjection().metersToPixels(1f);
        double ahead = mpx > 0 ? mini.getHeight() * 0.22 / mpx : 0;
        assertTrue("the map follows you", Math.abs(Astro.distance(mini.getMapCenter().getLatitude(),
                mini.getMapCenter().getLongitude(), y1, x1) - ahead) < Math.max(3, ahead * 0.05));
        settled();
        act.onBackPressed();                              // Back closes the joystick first
        idle();
        assertNull(walk(root(), "Joystick: push to walk", false, true));
        assertNotNull("the sheet is back", walk(ofType(root(), FrameScreen.class), "AR", false, false));
        assertNotNull(ofType(root(), FrameScreen.class));
    }

    /** Review 1: at a long lens a drag still frames, following the finger, never jumping. */
    @Test public void longLensFramingFollowsTheFinger() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        for (int i = 0; i < 12; i++) click(byDescription("Longer lens"));
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        float away = body[0] < fv.getWidth() / 2f ? fv.getWidth() - 40 * k : 40 * k;
        float step = (away > body[0] ? -30 : 30) * k;
        drag(fv, away, body[1] + 100 * k, away + step, body[1] + 100 * k);
        double first = cs.panDeg();
        drag(drawn(fv), away + step, body[1] + 100 * k, away, body[1] + 100 * k);     // and back again
        double back = cs.panDeg();
        assertTrue("it framed: " + first, Math.abs(first) > 0.01);
        assertTrue("it follows the finger both ways: " + first + " then " + back, Math.abs(first - back) > 0.01);
        assertEquals("back where it began", 0, back, 0.05);
        assertInPicture("the sun", drawn(fv), fv.bodyOnScreen());
    }

    /** Review 2: framing remembered from another time never opens with the shot out of the picture; nor after Turn. */
    @Test public void restoredFramingAndTurnKeepTheShotInThePicture() throws Exception {
        ComposeScreen cs = openBuild("30", "25");
        FrameView fv = drawn((FrameView) ofType(cs, FrameView.class));
        assertInPicture("the sun", fv, fv.bodyOnScreen());
        assertSubjectSeen(fv);
        float k = act.getResources().getDisplayMetrics().density;
        float[] body = fv.bodyOnScreen();
        drag(fv, 30 * k, body[1] + 140 * k, fv.getWidth() - 30 * k, body[1] + 140 * k);
        click(byDescription("More: turn the camera, help"));
        click(byDescription("Turn the camera"));
        assertInPicture("the sun after Turn", drawn(fv), fv.bodyOnScreen());
        assertSubjectSeen(fv);
    }

    /** Review 3: the framing that travels is the one on screen, after a lens change too. */
    @Test public void framingAfterALensChangeTravels() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        FrameView fv = (FrameView) ofType(cs, FrameView.class);
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 90 * k, body[1] + 100 * k);
        click(byDescription("Longer lens"));
        double pan = cs.panDeg();
        clickWhenReady("Fly here");
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameView view = (FrameView) ofType(ofType(root(), FrameScreen.class), FrameView.class);
        double you0 = Double.parseDouble(prefs().getString("you_lat", "0")), you1 = Double.parseDouble(prefs().getString("you_lon", "0"));
        assertEquals(0, FrameMath.diff(view.aimAz(), Astro.bearing(you0, you1, SUB_LAT, SUB_LON) + pan), 0.05);
    }

    /** Review 6: Your shot's picture shows what the viewfinder last had, and a saved framed shot opens framed. */
    @Test public void yourShotPictureStaysTrue() throws Exception {
        ComposeScreen cs = openBuild(null, null);
        FrameView fv = (FrameView) ofType(cs, FrameView.class);
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 90 * k, body[1] + 100 * k);
        double pan = cs.panDeg();
        clickWhenReady("Fly here");
        click(byDescription("Save this shot"));
        double you0 = Double.parseDouble(prefs().getString("you_lat", "0")), you1 = Double.parseDouble(prefs().getString("you_lon", "0"));
        double subjectAz = Astro.bearing(you0, you1, SUB_LAT, SUB_LON);
        FrameView pic = (FrameView) byDescription("Your shot as a picture");
        assertEquals(0, FrameMath.diff(pic.aimAz(), subjectAz + pan), 0.05);
        // The viewfinder re-centred: back on Your shot the picture is centred too.
        click(pic);
        ((FrameScreen) ofType(root(), FrameScreen.class)).aimAgain();
        act.onBackPressed();
        idle();
        pic = (FrameView) byDescription("Your shot as a picture");
        assertEquals(0, FrameMath.diff(pic.aimAz(), subjectAz), 0.05);
        // A saved framed shot opens framed at once (it was saved before the re-centring).
        goHome();
        click(byDescription("Saved"));
        click(describedFrom("Open "));
        pic = (FrameView) byDescription("Your shot as a picture");
        assertEquals(0, FrameMath.diff(pic.aimAz(), subjectAz + pan), 0.05);
    }

    /** The framing made in Build the shot is the viewfinder's, and is kept with the saved shot (3.3). */
    @Test public void framingCarriesToTheViewfinder() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear().putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putString("subject_name", "Big Ben").putFloat("subject_h", 96).putInt("subject_kind", 4)
                .putBoolean("drone", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15")
                .putString("flow", "3,0,1").apply();
        open();
        waitForPrefix(" of Big Ben");
        ComposeScreen cs = (ComposeScreen) ofType(root(), ComposeScreen.class);
        FrameView fv = (FrameView) ofType(cs, FrameView.class);
        float[] body = fv.bodyOnScreen();
        float k = act.getResources().getDisplayMetrics().density;
        drag(fv, body[0] - 150 * k, body[1] + 120 * k, body[0] - 90 * k, body[1] + 100 * k);
        double pan = cs.panDeg(), pitch = cs.framePitch();
        assertTrue(Math.abs(pan) > 0.5);
        clickWhenReady("Fly here");
        click(byDescription("Viewfinder: see the shot as the camera will"));
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        FrameView view = (FrameView) ofType(f, FrameView.class);
        double you0 = Double.parseDouble(prefs().getString("you_lat", "0")), you1 = Double.parseDouble(prefs().getString("you_lon", "0"));
        double subjectAz = Astro.bearing(you0, you1, SUB_LAT, SUB_LON);
        assertEquals("aimed as framed", 0, FrameMath.diff(view.aimAz(), Astro.norm360(subjectAz + pan)), 0.05);
        assertEquals("tilted as framed", pitch, view.aimPitch(), 0.05);
        // Saved with the shot: opened again from Saved it is framed the same.
        click(byDescription("Save this shot"));
        Trip.Line saved = Trip.loadLines(act).get(0);
        assertEquals(pan, saved.panDeg, 1e-6);
        assertEquals(pitch, saved.pitch, 1e-6);
        f.aimAgain();                                     // what a double tap does: centred again
        assertEquals(0, FrameMath.diff(view.aimAz(), subjectAz), 0.05);
    }

    /** Plan a frame: make the picture, and the app says where to stand and when. */
    @Test public void planAFrameThenStandThere() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear().putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putString("subject_name", "Big Ben").putFloat("subject_h", 96).putInt("subject_kind", 4)
                .putBoolean("drone", true)   // anywhere will do: the ground under the spot is not this test's business
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15")
                .putString("flow", "3,0,1")
                .putString("trips", "[{\"id\":\"t9\",\"name\":\"London, Dec 11 to 14\",\"start\":"
                        + (System.currentTimeMillis() + 3 * Spots.DAY) + ",\"days\":4}]").apply();
        open();
        waitForPrefix(" of Big Ben");
        // In London in November the sun never climbs past about 20 degrees: higher is shaded and says why.
        waitForDescribed("Impossible: The sun is never that high at sunset");
        shot("17-build-the-shot");
        // A longer lens keeps the picture and moves you back; the moon can be placed instead of the sun.
        TextView head = (TextView) walk(root(), " of Big Ben", true, false);
        String before = head.getText().toString().replace("\u00a0·", " ·");
        click(byDescription("Longer lens"));
        waitForPrefix(" of Big Ben");
        assertFalse(before.equals(((TextView) walk(root(), " of Big Ben", true, false)).getText().toString().replace("\u00a0·", " ·")));
        pick("Light", "Sunrise");
        waitForPrefix(" of Big Ben");
        pick("Days", "The coming year");
        waitForPrefix(" of Big Ben");
        shot("18-build-the-shot-sunrise-year");
        // 5.13 (owner): the trips fold under one row, Pick the days… is a main choice, a trip's date is said once
        if (describedFrom(root(), "Days: ") == null) click(describedFrom("More choices: "));
        click(describedFrom("Days: "));
        assertNotNull(byDescription("Pick the days\u2026"));
        assertNull("trips folded", walk(root(), "London · ", true, false));
        shot("18b-days-list");
        click(byDescription("One of your trips (1) \u203a"));
        click(describedFrom("London · "));   // 5.22: the name, then its own days
        idle();
        assertNotNull(describedFrom("Days: London · "));
        pick("Days", "The coming year");
        waitForPrefix(" of Big Ben");
        pick("Light", "Sunset");
        waitForPrefix(" of Big Ben");
        // Back from the height dialog changes nothing; "Fly here" makes the line and opens the viewfinder.
        click(byDescription("Subject height"));
        act.onBackPressed();
        idle();
        assertNotNull(describedFrom("More choices: Sunset ·"));
        clickWhenReady("Fly here");
        assertTrue(prefs().contains("you_lat"));
        assertTrue(stepBar().equals("Step Your shot"));
        waitFor("Open the viewfinder");
        shot("19-plan-a-frame-result");
        act.onBackPressed();
        idle();
        assertTrue(stepBar().startsWith("Step 2 of 2"));
        waitForPrefix(" of Big Ben");
    }

    /** A line the sun never crosses says so, shows the closest it comes, and lines it up on request. */
    @Test public void neverLinesUpOffersTheClosest() throws Exception {
        prefs().edit().putString("you_lat", "51.4980").putString("you_lon", "-0.1246").apply();   // due south, looking north
        open();
        waitFor("Line it up");
        waitForPrefix("Misses by ");
        click(byDescription("Pull the sheet up or down"));
        shot("20-never-lines-up");
        click(find("Line it up"));
        waitForPrefix("Moved your spot");
        assertFalse(Math.abs(Double.parseDouble(prefs().getString("you_lat", "0")) - 51.498) < 1e-6);
        click(find("Undo"));
        assertEquals(51.498, Double.parseDouble(prefs().getString("you_lat", "0")), 1e-9);
    }

    /**
     * The guides (3.20): a tool's guide comes the first time the tool starts, the viewfinder's the first time it opens;
     * Back closes each and it is not shown again; Help and the three dots replay them. Every card's picture is saved.
     */
    @Test public void guidesComeOnceAndReplay() throws Exception {
        fresh(YOU, SUB, null);
        prefs().edit().remove("guide_line").remove("guide_build").remove("guide_frame").apply();
        startTool(Flow.LINE);
        idle();
        // 6.10 (owner: "what is this"): no tip bar over the map the first time; the sheet says what to do, the guide waits
        // behind the three dots
        assertTrue(prefs().getBoolean("guide_line", false));
        assertNull("no tip bar", walk(root(), "Tip:", true, false));
        guide(Tutorial.Kind.LINE);
        waitFor("Pick a street");
        assertNotNull(find("Skip"));
        shot("26a-guide-line-first-card");
        act.onBackPressed();
        idle();
        assertNull("Back closes the guide", findOrNull("Skip"));
        assertTrue("the tool is still open", stepBar().startsWith("Step 1 of 3"));
        act.onBackPressed();   // Home
        idle();
        startTool(Flow.LINE);
        idle();
        assertNull("no guide over the map", ofType(root(), Tutorial.class));
        act.onBackPressed();
        idle();
        startTool(Flow.BUILD);
        idle();
        assertNull("no tip bar", walk(root(), "Tip:", true, false));
        act.onBackPressed();
        idle();
        assertTrue(prefs().getBoolean("guide_build", false));

        // the viewfinder's guide: the first time it opens, then from its Help key
        fresh(YOU, SUB, "1,0,2");
        prefs().edit().remove("guide_frame").apply();
        click(describedFrom("Continue"));
        waitForPrefix("Sun at ");
        click(seeIt());           // See it opens the viewfinder at the soonest moment
        idle();
        waitFor("Swipe");
        assertNotNull(find("Pinch"));
        assertNotNull(walk(root(), "Sideways turns the camera.", true, false));   // 6.5
        act.onBackPressed();
        idle();
        assertNull(findOrNull("Skip"));
        assertNotNull("Back closed the guide, not the viewfinder", byDescription("More: remind me, share, height, turn, help"));
        click(byDescription("More: remind me, share, height, turn, help"));
        click(describedFrom("Help"));
        idle();
        assertNotNull(find("Skip"));
        act.onBackPressed();
        idle();

        // every card's picture, at its end and halfway
        for (Tutorial.Kind kind : Tutorial.Kind.values()) {
            Tutorial g = new Tutorial(act, act.palette(), kind, () -> { });
            int n = 0;
            for (View v : all(g)) {
                if (v instanceof Welcome.Scene) { n++; continue; }   // 6.10: the overview's first picture is Welcome's scene
                if (!v.getClass().getName().endsWith("Tutorial$Art")) continue;
                java.lang.reflect.Field tf = v.getClass().getDeclaredField("t");
                tf.setAccessible(true);
                for (float at : new float[]{0.5f, 1f}) {
                    tf.setFloat(v, at);
                    Bitmap b = Bitmap.createBitmap(900, 620, Bitmap.Config.ARGB_8888);
                    new Canvas(b).drawColor(act.palette().bg);
                    v.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(620, View.MeasureSpec.EXACTLY));
                    v.layout(0, 0, 900, 620);
                    v.draw(new Canvas(b));
                    save(b, "27-guide-" + kind.name().toLowerCase(java.util.Locale.ROOT) + "-" + n + (at < 1 ? "a" : "b"));
                }
                n++;
            }
            assertEquals(Tutorial.pages(act, kind).length, n);
        }
    }

    /** The tutorial: Back closes it, like Skip. */
    @Test public void tutorialPicturesAndBack() throws Exception {
        prefs().edit().remove("tutorial_done").putBoolean("welcome_done", true).apply();
        act = Robolectric.buildActivity(MainActivity.class).setup().get();
        waitFor("Skip");
        for (int i = 0; i < 5; i++) idle();
        // the owner saw empty pages on the phone: every card must have the width of the screen and its words a size
        View title = find("Sun or moon");
        assertTrue("the first card's title has a size: " + title.getWidth(), title.getWidth() > 0 && title.getHeight() > 0);
        assertEquals("a card is as wide as the screen", root().getWidth(), ((View) title.getParent()).getWidth());
        int[] at = new int[2];
        title.getLocationOnScreen(at);
        assertTrue("the first card is on screen: x=" + at[0], at[0] >= 0 && at[0] < root().getWidth());
        shot("23-tutorial-first-card");
        int n = 0;                                          // 3.11: each card's picture, at its end
        for (View v : all(root())) {
            if (!v.getClass().getName().endsWith("Tutorial$Art")) continue;
            Bitmap b = Bitmap.createBitmap(900, 700, Bitmap.Config.ARGB_8888);
            new Canvas(b).drawColor(act.palette().bg);
            v.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, 900, 700);
            v.draw(new Canvas(b));
            save(b, "23" + (char) ('b' + n++) + "-tutorial-art");
        }
        assertNotNull(find("Sun or moon"));
        assertNotNull(find("Where and when"));     // 3.24.2: three short cards; 6.10: pictures, no drawn keys
        assertNotNull(find("See it first"));
        act.onBackPressed();
        idle();
        assertNull(findOrNull("Skip"));
        assertTrue(prefs().getBoolean("tutorial_done", false));
    }

    /**
     * 6.9 (owner: "a proper fresh install startup process"): a fresh install opens on Welcome (animated, Make an account,
     * I have an account, Skip for now), Back from a step comes to Welcome, Skip (6.25) saves the phone as the gear and lands
     * on Home with How it works once. Nothing of it shows again.
     */
    @Test public void firstStartWelcomesThenGearThenGuide() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear().commit();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
        assertNotNull(act.welcomeForTest());
        assertNotNull(find("Make an account"));
        assertNotNull(find("I have an account"));
        assertNull("no guide over Welcome", ofType(root(), Tutorial.class));
        shot("60-welcome");
        click(find("Make an account"));
        idle();
        assertEquals(Welcome.MAKE, act.welcomeForTest().step());
        shot("60b-welcome-make");
        act.onBackPressed();
        idle();
        assertEquals("Back from the form is Welcome", Welcome.START, act.welcomeForTest().step());
        click(find("I have an account"));
        idle();
        assertNotNull(find("Forgot password"));
        act.onBackPressed();
        idle();
        // 6.25 (review W6: "skip didn't skip"): Start (was Skip for now) goes straight Home, the phone kept as the gear
        click(find("Start"));
        idle();
        assertNull(act.welcomeForTest());
        assertEquals("the phone is the gear now", 1, Cameras.load(act).size());
        assertNotNull("How it works, once, on Home", find("Sun or moon"));
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));
        assertTrue(prefs().getBoolean("tutorial_done", false));
        // the next start: Home, nothing over it
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
        assertNull(act.welcomeForTest());
        assertNull(ofType(root(), Tutorial.class));
    }

    /** 6.9: an account made on Welcome goes on to Your gear, signed in; a phone that had the app never sees Welcome. */
    @Test public void firstStartMakesAnAccount() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear().commit();
        StubServer stub = new StubServer();
        try {
            stub.on("POST /api/accounts", 201, "{\"token\":\"tok-tok-tok-tok\",\"name\":\"Sara\"}");
            stub.on("GET /api/me/saved", 200, "{\"lines\":[],\"trips\":[],\"gone\":{}}");
            stub.on("PUT /api/me/saved", 204, "");
            Social.setBase(RuntimeEnvironment.getApplication(), stub.url());
            ctl = Robolectric.buildActivity(MainActivity.class).setup();
            act = ctl.get();
            idle();
            click(find("Make an account"));
            idle();
            // 6.31: name, handle (filled from the name), password, email
            android.widget.EditText[] fields = new android.widget.EditText[4];
            int n = 0;
            for (View v : all(act.welcomeForTest())) if (v instanceof android.widget.EditText && n < 4) fields[n++] = (android.widget.EditText) v;
            fields[0].setText("Sara");
            idle();
            assertEquals("sara", fields[1].getText().toString());
            fields[1].requestFocus();                      // 6.40: a touch selects the filled handle, so typing replaces it
            assertEquals("all selected", "sara", fields[1].getText().toString().substring(
                    fields[1].getSelectionStart(), fields[1].getSelectionEnd()));
            fields[2].setText("a long password");
            fields[3].setText("sara@example.com");
            click(find("Make my account"));
            for (int i = 0; i < 100 && act.welcomeForTest().step() != Welcome.GEAR; i++) {
                Thread.sleep(50);
                idle();
            }
            assertEquals(Welcome.GEAR, act.welcomeForTest().step());
            assertTrue(Social.signedIn(act));
            assertNotNull(find("Also saved to your account."));
            shot("60c-welcome-gear");
        } finally {
            stub.stop();
        }
        // a phone that had the app (its overview seen) never sees Welcome
        RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear()
                .putBoolean("tutorial_done", true).commit();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
        assertNull(act.welcomeForTest());
        assertTrue(prefs().getBoolean("welcome_done", false));
    }

    // ---- helpers ----

    private void waitForDescribed(String start) throws InterruptedException {
        for (int i = 0; i < 600 && describedFrom(root(), start) == null; i++) {
            Thread.sleep(50);
            // the clock moves too: what waits a moment (the shading, 250 ms) comes, as on a phone
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
        }
        assertNotNull("never described: " + start, describedFrom(root(), start));
    }

    /** Opens the app again with what is saved, and continues where the user was. */
    private void open() {
        act = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        click(describedFrom("Continue"));
    }

    /** Back until Home shows. */

    /**
     * 4.10.1 (owner: animations laggy since Settings became a page): what lies under a full page is not drawn, and comes
     * back when the page goes.
     */
    @Test public void pagesHideWhatIsUnder() throws Exception {
        fresh(null, null, null);
        prefs().edit().putString("here_lat", "51.5033").putString("here_lon", "-0.1196").apply();
        goHome();
        View mapView = null;
        for (View v : allViews(root())) if (v instanceof org.osmdroid.views.MapView) mapView = v;
        assertNotNull(mapView);
        assertFalse("the map is not drawn under Home", mapView.isShown());
        click(byDescription("Settings"));
        assertTrue("Settings is drawn", find("Look").isShown());
        assertNull("Home is not drawn under Settings", walk(root(), "Trip planner", false, true));
        act.onBackPressed();
        idle();
        assertTrue("Home again", byDescription("Shot planner").isShown());
        click(byDescription("Now, the light where you are"));
        waitFor("Look through the camera");
        assertTrue("the map on Now", mapView.isShown());
    }

    private void goHome() {
        // 6.8: Home's cards are the Trip planner and the Shot planner (6.0); waiting for the old Build the shot card pressed
        // Back on Home too, which closes the app, and every answer after that was thrown away
        for (int i = 0; i < 8 && walk(root(), "Trip planner", false, true) == null; i++) {
            act.onBackPressed();
            idle();
        }
        assertNotNull(byDescription("Shot planner"));
    }

    private SharedPreferences prefs() {
        return act.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    /** Settings picks are dropdowns: the field names its value, the list opens from the bottom, Back closes it. */
    @Test public void dropdownsReplacePills() throws Exception {
        fresh(null, null, null);
        click(byDescription("Settings"));
        click(byDescription("Theme: Light"));
        assertNotNull(find("Dark"));
        shot("17-dropdown");
        act.onBackPressed();
        idle();
        assertNull(findOrNull("Dark"));
        assertNotNull(byDescription("Theme: Light"));
        pick("Theme", "Dark");
        assertEquals(2, act.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getInt("theme", 0));
    }

    /** Opens a dropdown by its label and picks a value from its list. */
    private void pick(String label, String value) {
        // In Build the shot the settings are folded (3.4): unfold them first
        if (describedFrom(root(), label + ": ") == null && describedFrom(root(), "More choices: ") != null) click(describedFrom("More choices: "));
        click(describedFrom(label + ": "));
        click(byDescription(value));
        // 3.22: the answer is hidden while Build the shot's settings are open; Done folds them again
        View done = walk(root(), "Done: show the answer", false, true);
        if (done != null) click(done);
    }

    /** 3.23: Stand here / Fly here is greyed while a new answer is worked out; press it once it is ready. */
    private void clickWhenReady(String text) throws InterruptedException {
        for (int i = 0; i < 600 && (findOrNull(text) == null || !findOrNull(text).isEnabled()); i++) {
            Thread.sleep(50);
            idle();
        }
        View v = find(text);
        assertTrue(text + " never became ready", v.isEnabled());
        click(v);
    }

    /** Opens a guide as the three dots' "How … works" does (6.10: no tip bar leads to it). */
    private void guide(Tutorial.Kind kind) throws Exception {
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showTutorial", Tutorial.Kind.class);
        m.setAccessible(true);
        m.invoke(act, kind);
        idle();
    }

    private void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** 6.40: a trip card's Edit and Remove are behind its ⋯. */
    /** 6.47: Edit on a trip's shot offers every step; its page on the trip's days is Quick changes. */
    private void quickEdit() throws Exception {
        fromCard("Edit");
        click(describedFrom("Quick changes"));
    }

    private void fromCard(String what) throws Exception {
        click(describedFrom("More for "));
        idle();
        click(walk(root().findViewWithTag("pick-sheet"), what, false, true));
        idle();
    }

    /** 4.19: Saved's Trip tab is a shelf; open the trip shown (its cover swings open, the page turns in). */
    private void openTrip() throws Exception {
        View cover = null;                               // already open (it comes back open): nothing to do
        for (View v : allViews(root())) if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith("Open the trip ")) { cover = v; break; }
        if (cover == null && Trip.loadTrips(act).isEmpty()) {
            // 4.29: no trip is made by itself any more: make one as a person would (New trip…), with the shots on its days
            java.util.Calendar today = java.util.Calendar.getInstance();
            today.set(java.util.Calendar.HOUR_OF_DAY, 0);
            today.set(java.util.Calendar.MINUTE, 0);
            today.set(java.util.Calendar.SECOND, 0);
            today.set(java.util.Calendar.MILLISECOND, 0);
            long start = today.getTimeInMillis() - 86_400_000L;
            Trip.TripDef t = Trip.addTrip(act, "Test trip", start, 14);
            java.util.List<Trip.Line> all = Trip.loadLines(act);
            for (Trip.Line l : all) if (l.trip == null && !l.todo && (l.timeMs == 0 || l.timeMs >= start && l.timeMs < start + 14 * 86_400_000L)) l.trip = t.id;
            Trip.saveLines(act, all);
            act.onBackPressed();
            idle();
            click(byDescription("Saved"));
            idle();
            click(tab("Trips"));
            idle();
            for (View v : allViews(root())) if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith("Open the trip ")) { cover = v; break; }
        }
        if (cover == null) return;
        click(cover);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
    }

    private void click(View v) {
        assertNotNull(v);
        v.performClick();
        idle();
    }

    /** A tab is a word with a line under it; press the tab, not the word. */
    /** 3.8: the soonest opens in the viewfinder; Back from it shows Your shot, where most tests carry on. */
    /** The key that opens the soonest moment: the big "Open the viewfinder", or the card's small "See it" (3.19.4). */
    private View seeItOrNull() {
        View v = findOrNull("Open the viewfinder");
        return v != null ? v : walk(root(), "See the soonest in the viewfinder", false, true);
    }

    private View seeIt() {
        View v = seeItOrNull();
        assertNotNull("no key to see the soonest in the viewfinder", v);
        return v;
    }

    private void useSoonest() throws Exception {
        click(seeIt());
        idle();
        closeFrameIfOpen();
    }

    private void closeFrameIfOpen() {
        if (ofType(root(), FrameScreen.class) != null) {
            act.onBackPressed();
            idle();
        }
    }

    private View tab(String name) {
        View v = walk(root(), name, false, true);
        if (v == null) v = walk(root(), name + ", shown", false, true);
        if (v == null) v = findOrNull(name);
        assertNotNull("no tab: " + name, v);
        return v;
    }

    /** What a failure needs to say: every description and word shown. */
    private static StringBuilder onScreen(View v, StringBuilder to) {
        if (v.getVisibility() != View.VISIBLE) return to;
        if (v.getContentDescription() != null) to.append('[').append(v.getContentDescription()).append("] ");
        else if (v instanceof TextView) to.append('"').append(((TextView) v).getText()).append("\" ");
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) onScreen(((ViewGroup) v).getChildAt(i), to);
        return to;
    }

    /** The topmost view whose description starts with these words. */
    private View describedFrom(String start) {
        View v = describedFrom(root(), start);
        // a trip's book works its moments out on its own thread: under a busy machine they come a moment after idle()
        for (int i = 0; i < 200 && v == null; i++) {
            java.util.concurrent.locks.LockSupport.parkNanos(25_000_000L);
            idle();
            v = describedFrom(root(), start);
        }
        assertNotNull("no view described from: " + start + "\non screen: " + onScreen(root(), new StringBuilder()), v);
        return v;
    }

    private static View describedFrom(View v, String start) {
        if (v.getVisibility() != View.VISIBLE) return null;
        CharSequence d = v.getContentDescription();
        if (d != null && d.toString().startsWith(start)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = describedFrom(g.getChildAt(i), start);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View ofType(View v, Class<?> type) {
        if (type.isInstance(v)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = ofType(g.getChildAt(i), type);
                if (r != null) return r;
            }
        }
        return null;
    }

    private View root() {
        return act.getWindow().getDecorView();
    }

    private void waitFor(String text) throws InterruptedException {
        for (int i = 0; i < 600 && findOrNull(text) == null; i++) {
            Thread.sleep(50);
            idle();
        }
        assertNotNull("never showed: " + text, findOrNull(text));
    }

    /** 6.49: the answers for the new spot are worked out (the viewfinder no longer says so in a bar). */
    private void settled() throws Exception {
        java.lang.reflect.Field w = MainActivity.class.getDeclaredField("working");
        w.setAccessible(true);
        for (int i = 0; i < 600 && w.getBoolean(act); i++) { Thread.sleep(50); idle(); }
        assertFalse("still working it out", w.getBoolean(act));
        assertNull("nothing is said over the picture", walk(root(), "You moved", true, false));
    }

    private void waitForPrefix(String text) throws InterruptedException {
        for (int i = 0; i < 600 && walk(root(), text, true, false) == null; i++) {
            Thread.sleep(50);
            idle();
        }
        assertNotNull("never showed: " + text, walk(root(), text, true, false));
    }

    private void waitForDescription(String d) throws InterruptedException {
        for (int i = 0; i < 600 && walk(root(), d, false, true) == null; i++) {
            Thread.sleep(50);
            idle();
        }
        assertNotNull("never showed: " + d, walk(root(), d, false, true));
    }

    private View find(String text) {
        View v = findOrNull(text);
        assertNotNull("not on screen: " + text, v);
        return v;
    }

    private View findOrNull(String text) {
        return walk(root(), text, false, false);
    }

    private View byDescription(String d) {
        View v = walk(root(), d, false, true);
        assertNotNull("no view described as: " + d, v);
        return v;
    }

    private static View walk(View v, String s, boolean prefix, boolean description) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (description) {
            CharSequence d = v.getContentDescription();
            if (d != null && d.toString().equals(s)) return v;
        } else if (v instanceof TextView) {
            String t = ((TextView) v).getText().toString().replace("\u00a0·", " ·");
            if (prefix ? t.contains(s) : t.equals(s)) return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            // Topmost first, so a screen on top wins over the map underneath.
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = walk(g.getChildAt(i), s, prefix, description);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** The whole window: pages and lists laid over the app are in it. */
    private void shotAll(String name) throws Exception {
        Reveal.finishAll();
        idle();
        View r = act.getWindow().getDecorView();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        idle();
        Bitmap b = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888);
        r.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
    }

    private void shot(String name) throws Exception {
        Reveal.finishAll();   // the picture of the finished screen, not the change
        idle();
        View r = root();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        Bitmap b = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888);
        r.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private static String res(String name) throws Exception {
        try (java.io.InputStream in = ScreensTest.class.getResourceAsStream("/" + name)) {
            return Places.read(in);
        }
    }

    /** 5.12 (owner: "I edit a shot from AI planning and the applicable date was outside my trip days"). */
    private void assertDaysInTrip(String when) throws Exception {
        PlannerScreen ps = (PlannerScreen) ofType(root(), PlannerScreen.class);
        java.lang.reflect.Field rf = PlannerScreen.class.getDeclaredField("request");
        rf.setAccessible(true);
        Planner.Request r = (Planner.Request) rf.get(ps);
        Trip.TripDef t = Trip.loadTrips(act).get(0);
        assertEquals(when + ": the request's first day is the trip's", t.start, r.firstDay);
        assertEquals(when + ": the request's days are the trip's", t.days, r.days);
        java.lang.reflect.Field ef = PlannerScreen.class.getDeclaredField("editShot");
        ef.setAccessible(true);
        Planner.Shot sh = (Planner.Shot) ef.get(ps);
        for (Spots.Spot sp : sh.days) assertTrue(when + ": a day outside the trip " + new java.util.Date(sp.timeMs)
                + " (trip " + new java.util.Date(t.start) + " + " + t.days + ")", sp.timeMs >= t.start && sp.timeMs < t.start + t.days * Spots.DAY);
    }

    /** 6.0: Line up a street and Build the shot are branches of Plan one shot; a test starts them directly. */
    private void startTool(int tool) {
        act.startTool(tool);
        idle();
    }
}
