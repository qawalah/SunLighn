package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 5.1 (owner: "I want a landscape mode, a proper one"): the phone on its side. The map screens put their panel beside the
 * map, the tabs are a rail, Home has two panes, the pages keep a readable column, Build the shot and the viewfinder put
 * the picture beside their controls; and a phone turned while a screen is open lays it out again without a restart.
 * Pictures land in app/build/screens/ (L-…).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w780dp-h360dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LandscapeTest {
    private static final double YOU_LAT = 51.5033, YOU_LON = -0.1196, SUB_LAT = 51.5007, SUB_LON = -0.1246;

    private ActivityController<MainActivity> ctl;
    private MainActivity act;

    @Before public void setUp() {
        Terrain.enabled = false;
        Heights.enabled = false;
        Landmarks.enabled = false;
        Weather.enabled = false;
        MainActivity.thumbsOnline = false;
        Ground.enabled = false;
        Buildings.enabled = false;
        GeoMap.libreAllowed = false;
        shadowOf((Application) RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void open(boolean withLine) {
        SharedPreferences.Editor e = RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE)
                .edit().clear().putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true)
                .putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true)
                .putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15");
        if (withLine) e.putString("you_lat", "" + YOU_LAT).putString("you_lon", "" + YOU_LON)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putString("subject_name", "Big Ben").putString("flow", "1,0,2");
        e.apply();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
    }

    @Test public void turnsWithThePhone() {
        open(false);
        assertEquals("follows the phone (and its rotation lock)", ActivityInfo.SCREEN_ORIENTATION_FULL_USER,
                act.getRequestedOrientation());
        RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit()
                .putBoolean("portrait_only", true).apply();
        act.applyTurning();
        assertEquals("Settings, Screen: Upright", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, act.getRequestedOrientation());
    }

    @Test public void homeHasTwoPanesAndARail() throws Exception {
        open(false);
        TabBar tabs = (TabBar) ofType(root(), TabBar.class);
        assertNotNull(tabs);
        assertTrue("the tabs are a rail", tabs.isRail());
        assertEquals(Ui.dp(act, TabBar.RAIL_DP), tabs.getWidth());
        assertTrue("the rail runs down the screen", tabs.getHeight() > root().getHeight() / 2);
        // 5.1.1 (owner: "remove the 3rd pane"): one page beside the rail, the masthead over two columns
        shot("L01-home");
        org.junit.Assert.assertNull("no room for Today on a phone on its side", ofType(root(), TodayPanel.class));
        View name = find("SunWhere"), planner = byDescription("Trip planner"), street = byDescription("Shot planner");
        int[] a = at(name), b = at(planner), s = at(street);
        assertTrue("the masthead over the contents", b[1] > a[1] + name.getHeight());
        assertTrue("Plan one shot in a column beside the AI planner", s[0] > b[0] + Ui.dp(act, 200));
        assertTrue("the planner shows without scrolling", b[1] + planner.getHeight() < root().getHeight());
        assertTrue("the tools show without scrolling", s[1] + street.getHeight() < root().getHeight());

        click(find("Moon"));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        Reveal.finishAll();
        shot("L01b-home-moon");
    }

    @Test public void theMapAndItsPanelSideBySide() throws Exception {
        open(true);
        click(describedFrom("Continue"));
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        assertTrue("the sheet is a side panel", sheet.isSide());
        assertFalse("nothing is pulled", sheet.isPullable());
        View map = mapView();
        assertTrue("the map starts where the panel ends", at(map)[0] >= at(sheet)[0] + sheet.getWidth());
        assertTrue("the map is the screen's height", map.getHeight() > root().getHeight() * 0.9);
        assertTrue("the panel runs down the screen", sheet.getHeight() > root().getHeight() / 2);
        shot("L02-when");
        // Back still steps back
        act.onBackPressed();
        idle();
        shot("L02b-where-you-stand");
        act.onBackPressed();
        idle();
        act.onBackPressed();
        idle();
        assertNotNull(byDescription("Shot planner"));
    }

    @Test public void yourShotAndTheViewfinder() throws Exception {
        open(true);
        click(describedFrom("Continue"));
        // the soonest is worked out off the main thread: wait for it (with the whole suite the workers can be busy)
        View see = null;
        for (int i = 0; i < 600 && see == null; i++) {
            see = findOrNull("Open the viewfinder");
            if (see == null) see = walk(root(), "See the soonest in the viewfinder", true);
            if (see == null) { Thread.sleep(50); idle(); }
        }
        if (see == null) see = byDescription("See the soonest in the viewfinder");
        click(see);
        FrameScreen frame = (FrameScreen) ofType(root(), FrameScreen.class);
        assertNotNull(frame);
        FrameView scene = (FrameView) ofType(frame, FrameView.class);
        assertTrue("the picture takes most of the width", scene.getWidth() > root().getWidth() / 2);
        // 6.34 (audit): the time scale sits under the picture on a phone on its side, so the picture takes most of the height
        assertTrue("the picture runs most of the screen's height", scene.getHeight() > root().getHeight() * 0.6);
        View ruler = ofType(frame, TimeRuler.class);
        assertTrue("the time scale under the picture", ruler != null && at(ruler)[1] >= at(scene)[1] + scene.getHeight() - 2
                && ruler.getWidth() > scene.getWidth() / 2);
        View back = byDescription("Back");
        assertTrue("the keys sit beside the picture", at(back)[0] >= at(scene)[0] + scene.getWidth() - 2);
        shot("L03-viewfinder-band");
        act.onBackPressed();
        idle();
        assertTrue(((Sheet) ofType(root(), Sheet.class)).isSide());
        shot("L04-your-shot");
        // the Camera layout: the picture on the left too, its keys on a dark column
        RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit()
                .putInt("viewfinder", Ui.VF_CAMERA).apply();
        View open = findOrNull("Open the viewfinder");
        if (open == null) open = describedFrom("Open the viewfinder");
        click(open);
        frame = (FrameScreen) ofType(root(), FrameScreen.class);
        assertNotNull(frame);
        scene = (FrameView) ofType(frame, FrameView.class);
        assertTrue(scene.getWidth() < root().getWidth() * 0.75);
        shot("L05-viewfinder-camera");
        click(byDescription("Move: walk where you stand"));
        shot("L05b-viewfinder-walking");
        act.onBackPressed();
        idle();
    }

    @Test public void buildTheShotPictureBesideItsCard() throws Exception {
        open(true);
        startTool(Flow.BUILD);
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        shot("L06-build-subject");
        click(find("Next"));
        ComposeScreen cs = (ComposeScreen) ofType(root(), ComposeScreen.class);
        assertNotNull(cs);
        FrameView scene = (FrameView) ofType(cs, FrameView.class);
        assertTrue("the picture on the left", scene.getWidth() < root().getWidth() * 0.75 && scene.getWidth() > root().getWidth() / 3);
        assertNotNull("the answer shows with the settings", findOrNull("Stand here"));
        shot("L07-build-compose");
        act.onBackPressed();
        idle();
    }

    @Test public void pagesKeepAReadableColumn() throws Exception {
        open(true);
        int max = Ui.dp(act, Ui.PAGE_MAX_DP);
        click(byDescription("Settings"));
        View page = ofType(root(), SettingsSheet.class);
        View title = walk(page, "Settings", false);      // the page's title, not the tab's name
        assertNotNull(title);
        assertTrue("Settings beside the rail", at(title)[0] >= Ui.dp(act, TabBar.RAIL_DP));
        // 6.34 (audit: one column stretched 700 dp across): two columns on a phone on its side
        assertTrue("Claude beside Look", at(topmostText(page, "Claude"))[0] > at(topmostText(page, "Look"))[0] + root().getWidth() / 4);
        assertNotNull(find("Turn with the phone"));
        // 5.1.1 (owner: the ? keys badly aligned, even upright): each ? right after its setting's name
        View theme = walk(page, "Design", false);
        View q = byDescription("What Design does");
        assertNotNull(theme);
        assertTrue("the ? just after the name", at(q)[0] >= at(theme)[0] + theme.getWidth()
                && at(q)[0] < at(theme)[0] + theme.getWidth() + Ui.dp(act, 12));
        shot("L08-settings");
        click(byDescription("Saved"));
        shot("L09-saved");
        click(byDescription("Plan"));
        click(byDescription("Trip planner"));
        PlannerScreen ps = (PlannerScreen) ofType(root(), PlannerScreen.class);
        assertTrue("the planner's column is no wider than a page",
                ps.getWidth() - ps.getPaddingLeft() - ps.getPaddingRight() <= max);
        shot("L10-planner");
        act.onBackPressed();
        idle();
        click(byDescription("Now, the light where you are"));
        shot("L11-now");
    }

    /** 5.1.1 (owner: "a 3 pane can be good looking like a booklet"): an open trip is an open booklet, two pages. */
    @Test public void anOpenTripIsABooklet() throws Exception {
        open(false);
        Context app = RuntimeEnvironment.getApplication();
        java.util.Calendar today = java.util.Calendar.getInstance();
        today.set(java.util.Calendar.HOUR_OF_DAY, 0);
        today.set(java.util.Calendar.MINUTE, 0);
        today.set(java.util.Calendar.SECOND, 0);
        today.set(java.util.Calendar.MILLISECOND, 0);
        Trip.TripDef t = Trip.addTrip(app, "London, three days", today.getTimeInMillis(), 3);
        java.util.List<Trip.Line> ls = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Trip.Line l = new Trip.Line("Big Ben " + (i + 1), "Big Ben", YOU_LAT + i * 0.001, YOU_LON, SUB_LAT, SUB_LON, 0);
            l.city = "London";
            l.trip = t.id;
            l.timeMs = today.getTimeInMillis() + (i + 1) * 86_400_000L / 2 + 17 * 3_600_000L;
            ls.add(l);
        }
        Trip.saveLines(app, ls);
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1)
                .putBoolean("trip_reading", true).putString("trip_pick", t.id).commit();
        click(byDescription("Saved"));
        idle();
        if (find("Day 2 · ", true) == null) click(describedFrom("Open the trip "));
        idle();
        for (int i = 0; i < 20 && find("Day 2 · ", true) == null; i++) {
            Thread.sleep(100);
            idle();
        }
        shot("L09b-trip-booklet");
        View title = find("London, three days"), day = find("Day 2 · ", true), replan = find("Change the plan");
        assertNotNull(title);
        assertNotNull(day);
        assertTrue("the days on the right page", at(day)[0] > at(title)[0] + Ui.dp(act, 200));
        assertTrue("the days start at the top, beside the cover", at(day)[1] < root().getHeight() / 2);
        assertTrue("Change the plan on the left page", at(replan)[0] < at(day)[0]);
        act.onBackPressed();
        idle();
        org.junit.Assert.assertNull("Back closes the book onto the shelf", find("Day 2 · ", true));
        shot("L09c-trip-shelf");
    }

    @Test public void aGuideLaysItsPictureBesideItsWords() throws Exception {
        open(false);
        click(byDescription("How it works"));
        Tutorial t = (Tutorial) ofType(root(), Tutorial.class);
        assertNotNull(t);
        shot("L12-guide");
        View next = find("Next");
        assertTrue("Next shows", at(next)[1] + next.getHeight() <= root().getHeight());
        act.onBackPressed();
        idle();
    }

    /** Turned while a tool is open: laid out again, nothing restarts, and back upright it is as before. */
    @Test public void turningKeepsTheScreen() throws Exception {
        RuntimeEnvironment.setQualifiers("w360dp-h780dp-port-xxhdpi");
        open(true);
        click(describedFrom("Continue"));
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        assertFalse(sheet.isSide());
        String step = describedFrom("Step ").getContentDescription().toString();
        RuntimeEnvironment.setQualifiers("w780dp-h360dp-land-xxhdpi");
        ctl.configurationChange(act.getResources().getConfiguration());
        idle();
        assertTrue("the same activity", ctl.get() == act);
        assertTrue("now a side panel", sheet.isSide());
        assertEquals("the same step", step, describedFrom("Step ").getContentDescription().toString());
        shot("L13-turned");
        RuntimeEnvironment.setQualifiers("w360dp-h780dp-port-xxhdpi");
        ctl.configurationChange(act.getResources().getConfiguration());
        idle();
        assertFalse("a sheet again", sheet.isSide());
        assertTrue("it has a height", sheet.getHeight() > Ui.dp(act, 80));
        assertTrue("the map is the screen's width again", mapView().getWidth() == root().getWidth());
        TabBar tabs = (TabBar) anyOfType(root(), TabBar.class);   // hidden inside a tool, but laid out as a bar
        assertNotNull(tabs);
        assertFalse(tabs.isRail());
    }

    // ---- helpers ----

    private View mapView() {
        ViewGroup content = act.findViewById(android.R.id.content);
        FrameLayoutHolder h = new FrameLayoutHolder();
        ViewGroup rootView = (ViewGroup) content.getChildAt(0);
        h.v = rootView.getChildAt(0);              // the map is the first thing on the screen
        return h.v;
    }

    private static final class FrameLayoutHolder { View v; }

    private static int[] at(View v) {
        int[] a = new int[2];
        v.getLocationOnScreen(a);
        return a;
    }

    private void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private void click(View v) {
        assertNotNull(v);
        v.performClick();
        idle();
    }

    private View root() { return act.getWindow().getDecorView(); }

    private View find(String text) {
        View v = findOrNull(text);
        assertNotNull("not on screen: " + text, v);
        return v;
    }

    private View findOrNull(String text) { return walk(root(), text, false); }

    /** A text starting with {@code start}, or null. */
    private View find(String start, boolean prefix) { return startsWith(root(), start); }

    private static View startsWith(View v, String s) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && ((TextView) v).getText().toString().replace("\u00a0·", " ·").startsWith(s)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = startsWith(g.getChildAt(i), s);
                if (r != null) return r;
            }
        }
        return null;
    }

    private View byDescription(String d) {
        View v = walk(root(), d, true);
        assertNotNull("no view described as: " + d, v);
        return v;
    }

    private View describedFrom(String start) {
        View v = describedFrom(root(), start);
        assertNotNull("no view described from: " + start, v);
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

    private static View walk(View v, String s, boolean description) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (description) {
            CharSequence d = v.getContentDescription();
            if (d != null && d.toString().equals(s)) return v;
        } else if (v instanceof TextView && ((TextView) v).getText().toString().replace("\u00a0·", " ·").equals(s)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = walk(g.getChildAt(i), s, description);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View anyOfType(View v, Class<?> type) {
        if (type.isInstance(v)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = anyOfType(g.getChildAt(i), type);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View topmostText(View v, String s) {
        View best = null;
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>();
        q.add(v);
        while (!q.isEmpty()) {
            View x = q.poll();
            if (x.getVisibility() != View.VISIBLE) continue;
            if (x instanceof android.widget.TextView && ((android.widget.TextView) x).getText().toString().equals(s)
                    && (best == null || at(x)[1] < at(best)[1])) best = x;
            if (x instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) x).getChildCount(); i++)
                q.add(((android.view.ViewGroup) x).getChildAt(i));
        }
        return best;
    }

    private static View ofType(View v, Class<?> type) {
        if (type.isInstance(v) && v.getVisibility() == View.VISIBLE) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = ofType(g.getChildAt(i), type);
                if (r != null) return r;
            }
        }
        return null;
    }

    private void shot(String name) throws Exception {
        Reveal.finishAll();
        idle();
        View r = root();
        int w = r.getWidth(), h = r.getHeight();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        r.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @SuppressWarnings("unused")
    private static List<View> all(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(all(((ViewGroup) v).getChildAt(i)));
        return out;
    }

    /** 6.0: Line up a street and Build the shot are branches of Plan one shot; a test starts them directly. */
    private void startTool(int tool) {
        act.startTool(tool);
        idle();
    }
}
