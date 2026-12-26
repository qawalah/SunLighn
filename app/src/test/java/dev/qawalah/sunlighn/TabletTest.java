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
 * 5.1.2 (owner: "Make sure the app is compatible with tablets as well and multiscreen situations"): the layouts follow
 * the window, not the phone. An upright tablet has the side layouts; a tablet on its side keeps a page's measure; a
 * split screen too small for them is laid out as a phone; a window resized is laid out again. Pictures: T-….
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w800dp-h1280dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TabletTest {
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


    /** An upright tablet has the room: the rail, the panel beside the map, pages in a column; the camera stays upright. */
    @Test @Config(qualifiers = "w800dp-h1280dp-port-xhdpi") public void anUprightTabletUsesItsRoom() throws Exception {
        open(true);
        assertTrue(Ui.wide(act));
        assertFalse(Ui.sideways(act));
        TabBar tabs = (TabBar) ofType(root(), TabBar.class);
        assertTrue("the tabs are a rail", tabs.isRail());
        shot("T01-tablet-home");
        // Settings, Screen: Upright is for phones; a tablet follows its own shape
        RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit()
                .putBoolean("portrait_only", true).apply();
        act.applyTurning();
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_USER, act.getRequestedOrientation());
        click(describedFrom("Continue"));
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        assertTrue("the panel beside the map", sheet.isSide());
        shot("T02-tablet-when");
        View see = seeSoonest();
        click(see);
        FrameScreen frame = (FrameScreen) ofType(root(), FrameScreen.class);
        FrameView scene = (FrameView) ofType(frame, FrameView.class);
        assertTrue("the viewfinder upright: the picture across the screen", scene.getWidth() > root().getWidth() * 0.9);
        shot("T03-tablet-viewfinder");
        backHome();
        startTool(Flow.BUILD);
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(find("Next"));
        ComposeScreen cs = (ComposeScreen) ofType(root(), ComposeScreen.class);
        FrameView pic = (FrameView) ofType(cs, FrameView.class);
        assertTrue("Build the shot upright: the picture over its card", pic.getWidth() > root().getWidth() * 0.9);
        shot("T04-tablet-build");
        backHome();
        click(byDescription("How it works"));
        shot("T05-tablet-guide");
        View next = find("Next");
        assertTrue(at(next)[1] + next.getHeight() <= root().getHeight());
    }

    /** A tablet on its side: Home and an open trip keep a booklet's width, the pages a readable column. */
    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") public void aTabletOnItsSideKeepsItsMeasure() throws Exception {
        open(true);
        assertTrue(Ui.sideways(act));
        View planner = byDescription("Trip planner"), build = byDescription("Shot planner");
        int span = at(build)[0] + build.getWidth() - at(planner)[0];
        assertTrue("Home no wider than its page: " + span, span <= Ui.dp(act, HomeScreen.WIDE_MAX_DP));
        int left = at(planner)[0] - Ui.dp(act, TabBar.RAIL_DP);
        int right = root().getWidth() - (at(build)[0] + build.getWidth());
        assertTrue("Home centred: " + left + " / " + right, Math.abs(left - right) < Ui.dp(act, 120));
        // 5.1.3 (owner: half of Home empty): Today takes the rest of the page, to the screen's foot
        View today = ofType(root(), TodayPanel.class);
        assertNotNull("Today on a tablet's Home", today);
        // 5.1.5 (critique: the chart led Home): Today answers in words first, its chart no taller than 260 dp
        assertNotNull("Today answers in words", ofType(today, TextView.class));
        View arc = null;
        for (View v : all(today)) if (v.getClass().getSimpleName().equals("Arc")) arc = v;
        assertNotNull(arc);
        assertTrue("Today's chart capped: " + arc.getHeight(), arc.getHeight() <= Ui.dp(act, 260));
        shot("T06-tablet-wide-home");
        click(byDescription("Settings"));
        SettingsSheet settings = (SettingsSheet) ofType(root(), SettingsSheet.class);
        // 5.1.4: the cards in two columns, the account's (6.40) at the top of the right one, beside Look
        assertTrue("Settings in two columns", settings.twoColumns());
        View look = topmost(settings, "Look"), claude = topmost(settings, "Account");
        assertTrue("Account beside Look", at(claude)[0] > at(look)[0] + root().getWidth() / 4
                && Math.abs(at(claude)[1] - at(look)[1]) < Ui.dp(act, 8));
        shot("T07-tablet-wide-settings");
        click(byDescription("Plan"));
        click(describedFrom("Continue"));
        View see = seeSoonest();
        click(see);
        FrameView scene = (FrameView) ofType(ofType(root(), FrameScreen.class), FrameView.class);
        assertTrue("the picture beside the controls", scene.getWidth() < root().getWidth() * 0.8);
        shot("T08-tablet-wide-viewfinder");
        act.onBackPressed();
        idle();
        backHome();
        // 5.1.4: Saved's shelf of trips as a grid, two covers to a row
        Context app = RuntimeEnvironment.getApplication();
        long start = System.currentTimeMillis();
        Trip.addTrip(app, "Amman", start, 3);
        Trip.addTrip(app, "Seville", start + 10 * 86_400_000L, 4);
        Trip.addTrip(app, "Lisbon", start + 20 * 86_400_000L, 2);
        app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("saved_tab3", 1).commit();
        click(byDescription("Saved"));
        click(byDescription("Trips"));             // 6.43: the Saved tab starts on All shots
        View amman = walk(ofType(root(), Trip.class), "Amman", false), seville = walk(ofType(root(), Trip.class), "Seville", false);
        assertTrue("two covers side by side", at(seville)[0] > at(amman)[0] + root().getWidth() / 4
                && Math.abs(at(seville)[1] - at(amman)[1]) < Ui.dp(act, 8));
        shot("T14-tablet-wide-shelf");
    }

    /** A phone sharing its screen with another app: too narrow for the side layouts, so the phone's own, all reachable. */
    @Test @Config(qualifiers = "w420dp-h380dp-land-xxhdpi") public void aSplitScreenIsAPhone() throws Exception {
        open(true);
        assertFalse("a short, narrow window is not wide", Ui.wide(act));
        TabBar tabs = (TabBar) ofType(root(), TabBar.class);
        assertFalse("the tabs at the foot", tabs.isRail());
        shot("T09-split-home");
        click(describedFrom("Continue"));
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        assertFalse(sheet.isSide());
        assertTrue("the sheet shows", at(sheet)[1] < root().getHeight());
        shot("T10-split-when");
        View see = seeSoonest();
        assertTrue("the main key on screen", at(see)[1] + see.getHeight() <= root().getHeight());
        click(see);
        FrameScreen frame = (FrameScreen) ofType(root(), FrameScreen.class);
        assertNotNull(frame);
        FrameView scene = (FrameView) ofType(frame, FrameView.class);
        assertTrue("the picture keeps its share: " + scene.getHeight(), scene.getHeight() > root().getHeight() / 4);
        View back = byDescription("Back");
        assertTrue("Back on screen", at(back)[1] >= 0);
        shot("T11-split-viewfinder");
        act.onBackPressed();
        idle();
    }

    /** A window resized (split screen dragged, a freeform window, a fold opened): laid out again, the same screen. */
    @Test public void aResizedWindowFollows() throws Exception {
        RuntimeEnvironment.setQualifiers("w360dp-h780dp-port-xxhdpi");
        open(true);
        click(describedFrom("Continue"));
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        assertFalse(sheet.isSide());
        String step = describedFrom("Step ").getContentDescription().toString();
        RuntimeEnvironment.setQualifiers("w900dp-h700dp-land-xhdpi");      // a fold opened, or a freeform window
        ctl.configurationChange(act.getResources().getConfiguration());
        idle();
        assertTrue(ctl.get() == act);
        assertTrue("a side panel", sheet.isSide());
        assertEquals(step, describedFrom("Step ").getContentDescription().toString());
        shot("T12-resized-wide");
        RuntimeEnvironment.setQualifiers("w500dp-h700dp-port-xhdpi");      // half a tablet
        ctl.configurationChange(act.getResources().getConfiguration());
        idle();
        assertFalse("a sheet again", sheet.isSide());
        assertEquals(step, describedFrom("Step ").getContentDescription().toString());
        shot("T13-resized-half");
    }

    // ---- helpers ----

    private void backHome() {
        for (int i = 0; i < 8 && walk(root(), "Trip planner", true) == null; i++) {
            act.onBackPressed();
            idle();
        }
    }

    /** When's main key, once the times are worked out (on a worker thread). */
    private View seeSoonest() throws Exception {
        for (int i = 0; i < 100; i++) {
            View v = findOrNull("Open the viewfinder");
            if (v == null) v = walk(root(), "See the soonest in the viewfinder", true);
            if (v != null) return v;
            Thread.sleep(100);
            idle();
        }
        return byDescription("See the soonest in the viewfinder");
    }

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

    /** The highest view showing these words (a card's title, not a choice further down that says the same). */
    private static View topmost(View v, String s) {
        View best = null;
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>();
        q.add(v);
        while (!q.isEmpty()) {
            View x = q.poll();
            if (x.getVisibility() != View.VISIBLE) continue;
            if (x instanceof TextView && ((TextView) x).getText().toString().replace("\u00a0·", " ·").equals(s)
                    && (best == null || at(x)[1] < at(best)[1])) best = x;
            if (x instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) x).getChildCount(); i++) q.add(((ViewGroup) x).getChildAt(i));
        }
        return best;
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
