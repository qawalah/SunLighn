package dev.qawalah.sunlighn;

import static org.junit.Assert.assertNotNull;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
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
 * 6.34 (owner: "audit and critique the tablet version and landscape version"): the screens LandscapeTest and TabletTest
 * did not reach, on a phone on its side (W-), an upright tablet (U-) and a tablet on its side (X-): the Shot planner's
 * question, How you want it, Where to stand, Now with a place, People, Edit buildings and Welcome. Pictures in
 * app/build/screens/.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WideAuditTest {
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

    private SharedPreferences.Editor prefs() {
        return RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE)
                .edit().clear().putBoolean("tutorial_done", true).putBoolean("welcome_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true)
                .putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true)
                .putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true)
                .putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true)
                .putBoolean("tour_seen", true).putBoolean("tour_done", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15");
    }

    private void open(SharedPreferences.Editor e) {
        e.apply();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
    }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi") public void phoneOnItsSide() throws Exception { tour("W"); }
    @Test @Config(qualifiers = "w800dp-h1280dp-port-xhdpi") public void uprightTablet() throws Exception { tour("U"); }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") public void tabletOnItsSide() throws Exception { tour("X"); }

    private void tour(String p) throws Exception {
        open(prefs());
        step(p + "01-question", () -> click(byDescription("Shot planner")));
        step(p + "02-subject", () -> {
            click(byDescription("A subject"));
            click(byDescription("Tap the map instead"));        // 6.40: the search opens at once
            act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
            idle();
        });
        step(p + "03-how-you-want-it", () -> click(find("Next")));
        step(p + "04-more-choices", () -> click(describedFrom("More choices: ")));
        step(p + "05-where-to-stand", () -> { click(find("Next")); waitFor("Open the viewfinder"); });
        step(p + "06-edit-buildings", () -> click(byDescription("Edit buildings")));
        step(p + "07-now", () -> {
            act.onBackPressed(); idle();
            act.onBackPressed(); idle();
            act.onBackPressed(); idle();
            act.onBackPressed(); idle();
            act.onBackPressed(); idle();
            open(prefs().putString("here_lat", "" + YOU_LAT).putString("here_lon", "" + YOU_LON));
            click(describedFrom("Now, the light"));
        });
        step(p + "08-people", () -> { open(prefs()); click(byDescription("People")); });
        step(p + "09-welcome", () -> open(prefs().putBoolean("welcome_done", false).putBoolean("tutorial_done", false)));
        if (!failures.isEmpty()) System.out.println("WideAudit " + p + " steps that failed: " + failures);
    }

    private interface Step { void run() throws Exception; }
    private final List<String> failures = new ArrayList<>();

    private void step(String name, Step s) {
        try {
            s.run();
            idle();
            shot(name);
        } catch (Throwable t) {
            failures.add(name + ": " + t);
        }
    }

    private void waitFor(String text) throws InterruptedException {
        for (int i = 0; i < 400 && findOrNull(text) == null; i++) {
            Thread.sleep(50);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
        }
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
