package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The Back stress test (5.17, owner: "a full stress test for all of the process flows, the back button, every daily
 * use scenario of going back and wanting to change, a lot of ifs"): the doors added since 4.17 (a trip's book, Edit,
 * Change the plan, Change it by asking, Plan it, the tabs), each walked in and out, changed and walked again, with
 * restarts. It fails on a crash (also one the app caught), a dead end, or Back landing anywhere but where it came from.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BackStressTest {
    // London, as in ScreensTest: the south bank towards Big Ben, a line the sun crosses at sunset.
    private static final double YOU_LAT = 51.5033, YOU_LON = -0.1196, SUB_LAT = 51.5007, SUB_LON = -0.1246;
    private static final Double[] YOU = {YOU_LAT, YOU_LON}, SUB = {SUB_LAT, SUB_LON};

    private ActivityController<MainActivity> ctl;
    private MainActivity act;
    private ProxySelector realProxy;


    /** Buildings read by an earlier test stay in Buildings' static caches: start each test without them. */
    @SuppressWarnings("rawtypes")
    static void forgetBuildings() {
        for (String name : new String[]{"MEMORY", "TILES", "FAILED", "ASKING"}) {
            try {
                java.lang.reflect.Field f = Buildings.class.getDeclaredField(name);
                f.setAccessible(true);
                Object o = f.get(null);
                synchronized (o) {
                    if (o instanceof java.util.Map) ((java.util.Map) o).clear();
                    else if (o instanceof java.util.Collection) ((java.util.Collection) o).clear();
                }
            } catch (NoSuchFieldException ignored) {
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
    }

    @Before public void setUp() {
        Terrain.enabled = false;
        Heights.enabled = false;
        Landmarks.enabled = false;  // 4.11: no landmark photos, no map thumbnails (no network here)
        Weather.enabled = false;    // 4.22: no forecast (no network here)
        MainActivity.thumbsOnline = false;
        Ground.enabled = false;                  // 4.8: the real map's water would refuse the tests' spots
        Buildings.enabled = false;
        forgetBuildings();
        GeoMap.libreAllowed = false;
        realProxy = ProxySelector.getDefault();
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    @After public void tearDown() throws Exception {
        ProxySelector.setDefault(realProxy);
        Terrain.enabled = false;
        Heights.enabled = false;
        Ground.enabled = false;                  // 4.8: the real map's water would refuse the tests' spots
        Buildings.enabled = false;
        // A failure the app swallowed (CrashLog.caught) or a thread that died (CrashLog's handler) is a bug too.
        File f = new File(RuntimeEnvironment.getApplication().getFilesDir(), "last-crash.txt");
        if (f.exists()) {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            f.delete();
            fail("the crash log has an entry:\n" + text);
        }
    }

    // ---------------------------------------------------------------- set-up

    /**
     * A test that shows a bug listed in docs/sweep-2026-11-22.md: it fails until the bug is fixed, so it runs only with
     * SWEEP_KNOWN_BUGS=1 (the suite stays green for releases). Remove the call once the bug is fixed.
     */
    private static void knownBug(String id) {
        org.junit.Assume.assumeTrue("known bug " + id + ": set SWEEP_KNOWN_BUGS=1 to run", System.getenv("SWEEP_KNOWN_BUGS") != null);
    }

    /** As knownBug, for a bug that hangs the app (and the test run with it): SWEEP_HANGS=1, with a timeout round Gradle. */
    private static void knownHang(String id) {
        org.junit.Assume.assumeTrue("known hang " + id + ": set SWEEP_HANGS=1 to run", System.getenv("SWEEP_HANGS") != null);
    }

    private SharedPreferences.Editor clean() {
        return RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear()
                .putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true).putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true)
                .putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true).putBoolean("asked_location", true);
    }

    private void launch(SharedPreferences.Editor e, Double[] you, Double[] sub, String flow) {
        double cLat = sub != null ? sub[0] : you != null ? you[0] : 51.502, cLon = sub != null ? sub[1] : you != null ? you[1] : -0.122;
        e.putString("cam_lat", "" + cLat).putString("cam_lon", "" + cLon).putString("cam_zoom", "15");
        if (you != null) e.putString("you_lat", "" + you[0]).putString("you_lon", "" + you[1]);
        if (sub != null) e.putString("subject_lat", "" + sub[0]).putString("subject_lon", "" + sub[1]).putString("subject_name", "Big Ben");
        if (flow != null) e.putString("flow", flow);
        e.apply();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
    }

    private void launch(Double[] you, Double[] sub, String flow) { launch(clean(), you, sub, flow); }

    /** Every connection fails at once (a dead proxy), while the phone still says it is online. */
    private void networkFails() {
        ProxySelector.setDefault(new ProxySelector() {
            @Override public List<Proxy> select(URI uri) {
                return Collections.singletonList(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", 9)));
            }
            @Override public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {}
        });
    }

    /** The phone says it has no network at all. */
    private void offline() {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) act.getSystemService(Context.CONNECTIVITY_SERVICE);
        shadowOf(cm).setActiveNetworkInfo(null);
    }

    // ---------------------------------------------------------------- the checks

    private String stepBar() {
        // 4.10.1: under a full page (the viewfinder) the step bar is not drawn, but it is still the step
        View v = describedFrom(root(), "Step ");
        if (v == null) v = anyDescribed(root(), "Step ");
        return v == null ? "(no step bar)" : v.getContentDescription().toString();
    }

    private static View anyDescribed(View v, String prefix) {
        CharSequence d = v.getContentDescription();
        if (d != null && d.toString().startsWith(prefix)) return v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = anyDescribed(g.getChildAt(i), prefix);
                if (r != null) return r;
            }
        }
        return null;
    }

    private boolean onHome() {
        return ofType(root(), HomeScreen.class) != null && ofType(root(), Trip.class) == null
                && ofType(root(), PlannerScreen.class) == null
                && ofType(root(), SettingsSheet.class) == null && ofType(root(), Tutorial.class) == null;
    }

    /** No dead end: Back reaches Home within a dozen presses, and Back on Home leaves the app. */
    private void assertBackLeaves(String where) {
        for (int i = 0; i < 14 && !onHome(); i++) {
            act.onBackPressed();
            idle();
            assertFalse(where + ": the app left before reaching Home", act.isFinishing());
        }
        assertTrue(where + ": Back never reached Home (on " + stepBar() + ")", onHome());
        act.onBackPressed();
        idle();
        assertTrue(where + ": Back on Home did not leave", act.isFinishing());
    }

    /** A real double tap: the second tap lands on the same key only if it is still on screen after the first. */
    private void doubleTap(View v) {
        assertNotNull(v);
        v.performClick();
        if (v.isAttachedToWindow() && v.isShown()) v.performClick();
        idle();
    }

    private void recreate() {
        ctl.recreate();
        act = ctl.get();
        idle();
    }

    /** Process death: the state is saved, the activity and its process go, a new one is made from the bundle. */
    private void processDeath() {
        Bundle b = new Bundle();
        ctl.saveInstanceState(b).pause().stop().destroy();
        ctl = Robolectric.buildActivity(MainActivity.class).setup(b);
        act = ctl.get();
        idle();
    }

    // ---------------------------------------------------------------- set-up: a planned trip, as a person makes one

    private static final String IDEA = "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,"
            + "\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"%s\",\"height_low\":0,"
            + "\"height_high\":6,\"lens_low_mm\":24,\"lens_high_mm\":200,\"why\":\"The sun by the tower.\"}";

    private static void fakePlanner(String light) {
        Planner.fake = r -> Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"ideas\":["
                + String.format(IDEA, light) + "]}", r.bodies);
    }

    /** The AI planner makes a one-shot plan of London and saves it: the trip's book is open. */
    private void plannedTrip() throws Exception {
        launch(null, null, null);
        fakePlanner("sunset");
        prefs().edit().putString("plan_city", "London").putInt("plan_days", 7).apply();
        click(byDescription("Trip planner"));
        click(find("Make the plan"));
        waitForPrefix("Save the trip · ");
        click(walk(root(), "Save the trip · ", true, false));
        idle();
        waitUntil(this::inBook, 15000);                 // the book works its shots out off the main thread
        assertTrue("the trip's book is open", inBook());
    }

    private boolean inBook() { return describedFrom(root(), "Big Ben, Sunset") != null && ofType(root(), PlannerScreen.class) == null; }

    private boolean onYourShot() { return stepBar().contains("Your shot") && ofType(root(), Trip.class) == null && ofType(root(), PlannerScreen.class) == null; }

    private boolean inPlanner() { return ofType(root(), PlannerScreen.class) != null; }

    private void back() {
        act.onBackPressed();
        idle();
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
    }

    /** Closes any dialog on top, as Back would. */
    private void closeDialogs() {
        Dialog d = ShadowDialog.getLatestDialog();
        if (d != null && d.isShowing()) {
            d.dismiss();
            idle();
        }
    }

    private long shotTime() {
        for (Trip.Line l : Trip.loadLines(act)) if (l.timeMs > 0 && !l.todo) return l.timeMs;
        return 0;
    }

    private String shownTexts() {
        StringBuilder b = new StringBuilder();
        for (TextView t : texts(root())) if (t.isShown() && t.getText().length() > 0) b.append(t.getText()).append(" | ");
        return b.length() > 1500 ? b.substring(0, 1500) : b.toString();
    }

    @After public void noFake() { Planner.fake = null; }

    // ---------------------------------------------------------------- a trip's book: every door in and out

    /** The book → a shot → Back: the book. The viewfinder from it → Back → Your shot → Back: the book. */
    @Test public void bookShotAndViewfinderComeBack() throws Exception {
        plannedTrip();
        click(describedFrom("Big Ben, Sunset"));
        assertTrue("a shot from the book opens Your shot: " + stepBar(), onYourShot());
        back();
        assertTrue("Back from Your shot: the book", inBook());
        click(describedFrom("Big Ben, Sunset"));
        click(find("Open the viewfinder"));
        assertNotNull("the viewfinder", ofType(root(), FrameScreen.class));
        back();
        assertTrue("Back from the viewfinder: Your shot, " + stepBar(), onYourShot());
        back();
        assertTrue("then the book", inBook());
        back();
        assertNull("the book closes onto the shelf", describedFrom(root(), "Big Ben, Sunset"));
        assertBackLeaves("book shot");
    }

    /** Close on a shot opened from the book never strands you: Home or the book, and Back from there leaves cleanly. */
    @Test public void bookShotClose() throws Exception {
        plannedTrip();
        click(describedFrom("Big Ben, Sunset"));
        click(find("Done"));                     // 6.40: a saved shot's way out (it was Close)
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        assertTrue("Done: Home or the book, not " + stepBar(), onHome() || inBook());
        assertBackLeaves("book shot close");
    }

    /** Edit → change it → Back: the book, nothing changed; Edit again starts from the shot as saved, not the change. */
    @Test public void bookEditBackChangesNothing() throws Exception {
        plannedTrip();
        long before = shotTime();
        editBigBen();
        assertNotNull("the edit page", findOrNull("Closer"));
        click(describedFrom("Silhouette"));
        click(find("Farther"));
        back();
        waitUntil(this::inBook, 15000);                 // the book may still be working its shots out
        assertTrue("Back from the edit page: the book; planner " + inPlanner() + ", texts " + shownTexts(), inBook());
        assertEquals("nothing was saved", before, shotTime());
        editBigBen();
        assertNull("the edit page starts from the saved shot, not the change", describedFrom(root(), "Silhouette, chosen"));
        back();
        waitUntil(this::inBook, 15000);                 // as above: the book works its shots out off the main thread
        assertTrue(inBook());
        assertBackLeaves("book edit");
    }

    /** Edit → Save to the trip: the book again, the shot changed in place (still one shot, same id). */
    @Test public void bookEditSaveComesBackToTheBook() throws Exception {
        plannedTrip();
        String id = Trip.loadLines(act).get(0).id;
        editBigBen();
        click(find("Farther"));
        click(find("Save to the trip"));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        waitUntil(this::inBook, 15000);
        assertTrue("Save to the trip: the book, not " + stepBar(), inBook());
        assertEquals("one shot", 1, Trip.loadLines(act).size());
        assertEquals("the same shot", id, Trip.loadLines(act).get(0).id);
        assertBackLeaves("book edit save");
    }

    /** Change the plan → Back: the book; then the AI planner from Home is a new plan's form, not the trip's plan. */
    @Test public void changeThePlanBackThenANewPlan() throws Exception {
        plannedTrip();
        click(find("Change the plan"));
        assertTrue("the planner", inPlanner());
        back();
        waitUntil(this::inBook, 15000);
        assertTrue("Back: the book", inBook());
        goHome();
        click(byDescription("Trip planner"));
        assertTrue(inPlanner());
        assertNotNull("a new plan starts on its form", findOrNull("Make the plan"));
        assertNull("not the trip's plan", walk(root(), "Save the changes", true, false));
        back();
        assertTrue("the form's Back: Home", onHome());
    }

    /**
     * 5.16 (owner: "it went to the AI planner as a complete plan, and Back pulled a previous result"): Your shot's Change it
     * by asking opens that shot's edit page; Back is Your shot of the same shot; a new plan from Home is a clean form.
     */
    @Test public void askOnYourShotBackIsYourShot() throws Exception {
        plannedTrip();
        fakePlanner("sunrise");
        click(describedFrom("Big Ben, Sunset"));
        android.widget.EditText ask = (android.widget.EditText) byDescription("Change this shot by asking Claude");
        ask.setText("make it a sunrise");
        click(byDescription("Ask Claude"));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
        waitUntil(() -> findOrNull("Closer") != null, 10000);
        assertTrue("the planner", inPlanner());
        assertNotNull("its edit page, not the whole plan", findOrNull("Closer"));
        closeDialogs();
        back();
        assertTrue("Back: Your shot of that shot, not " + stepBar(), onYourShot());
        assertNull("the planner went", ofType(root(), PlannerScreen.class));
        back();
        assertTrue("then the book it was opened from", inBook() || onHome());
        goHome();
        click(byDescription("Trip planner"));
        assertNotNull("a clean form", findOrNull("Make the plan"));
        assertNull(walk(root(), "Save the changes", true, false));
    }

    /** Change it by asking → Save to the trip: back on Your shot, the shot changed, one shot still. */
    @Test public void askOnYourShotSaveIsYourShot() throws Exception {
        plannedTrip();
        fakePlanner("sunrise");
        click(describedFrom("Big Ben, Sunset"));
        android.widget.EditText ask = (android.widget.EditText) byDescription("Change this shot by asking Claude");
        ask.setText("make it a sunrise");
        click(byDescription("Ask Claude"));
        waitUntil(() -> findOrNull("Save to the trip") != null, 10000);
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3));
        idle();
        click(find("Save to the trip"));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        assertTrue("Save: Your shot, not " + stepBar(), onYourShot());
        assertEquals("one shot", 1, Trip.loadLines(act).size());
        assertBackLeaves("ask save");
    }

    /** A restart at each door keeps the app whole: no crash, and Back still reaches Home. */
    @Test public void restartAtEveryDoor() throws Exception {
        plannedTrip();
        recreate();
        assertBackLeaves("restart in the book");

        plannedTrip();
        click(describedFrom("Big Ben, Sunset"));
        recreate();
        assertBackLeaves("restart on Your shot from the book");

        plannedTrip();
        editBigBen();
        recreate();
        assertBackLeaves("restart on the edit page");

        plannedTrip();
        click(find("Change the plan"));
        recreate();
        assertBackLeaves("restart in Change the plan");
    }

    // ---------------------------------------------------------------- Find the spot: back, change, forward

    private void findToSpots() throws Exception {
        click(byDescription("Shot planner"));
        click(byDescription("A subject"));       // 6.1: Plan one shot asks first
        click(byDescription("Tap the map instead"));   // 6.40: the search opens at once
        act.tapMap(new GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(find("Next"));
        assertTrue("How you want it: " + stepBar(), stepBar().startsWith("Step 3"));
        click(describedFrom("Sun on top"));       // 6.40: the picture is the answer
        waitUntil(() -> walk(root(), "Working it out", true, false) == null, 30000);
        assertTrue("Where to stand: " + stepBar(), stepBar().startsWith("Step 4"));
    }

    /** Back to How you want it, change a choice, forward: new spots; back to the subject: it is still there. */
    @Test public void findTheSpotChangeYourMind() throws Exception {
        launch(null, null, null);
        findToSpots();
        back();
        assertTrue("Back: How you want it, " + stepBar(), stepBar().startsWith("Step 3"));
        click(describedFrom("Sunset behind"));
        waitUntil(() -> walk(root(), "Working it out", true, false) == null, 30000);
        assertTrue(stepBar(), stepBar().startsWith("Step 4"));
        back();
        assertNotNull("the choice was kept", describedFrom(root(), "Sunset behind, chosen"));
        back();
        assertTrue("Back: Your subject, " + stepBar(), stepBar().startsWith("Step 2"));
        assertNotNull("the subject stays", act.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("subject_lat", null));
        click(find("Next"));
        assertNotNull("forward again keeps the choice", describedFrom(root(), "Sunset behind, chosen"));
        assertBackLeaves("find change your mind");
    }

    /** Next → Your shot → Back: Where to stand with its pick; Next again; Close: Home; Continue works. */
    @Test public void findStandHereBackAndForth() throws Exception {
        launch(null, null, null);
        findToSpots();
        clickWhenReady("Open the viewfinder");
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        closeDialogs();
        if (ofType(root(), FrameScreen.class) != null) back();   // Stand here may open the viewfinder over Your shot
        assertTrue("Your shot: " + stepBar(), onYourShot());
        back();
        assertTrue("Back: Where to stand, " + stepBar(), stepBar().startsWith("Step 4"));
        clickWhenReady("Open the viewfinder");
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        if (ofType(root(), FrameScreen.class) != null) back();
        click(byDescription("Save this shot"));
        click(find("Done"));
        assertTrue("Done: Home", onHome());
        View cont = describedFrom(root(), "Continue");
        if (cont != null) {
            click(cont);
            assertFalse("Continue opens a step", onHome());
        }
        assertBackLeaves("find stand here");
    }

    // ---------------------------------------------------------------- the tabs, from anywhere

    /** Every tab from Home, and from inside an open trip: Back is Home each time, never a stranded page. */
    @Test public void tabsFromEverywhereComeHome() throws Exception {
        plannedTrip();
        for (String t : new String[]{"People", "Settings", "Now", "Saved"}) {
            goHome();
            click(tab(t));
            back();
            assertTrue("Back from " + t + ": Home", onHome());
        }
        click(tab("Saved"));
        click(tab("Trips"));
        openTrip();
        for (int i = 0; i < 200 && !inBook(); i++) {     // the book's moments come from their own thread
            Thread.sleep(25);
            idle();
        }
        assertTrue(inBook());
        click(tab("People"));
        back();
        assertTrue("People over an open book: Back is Home", onHome());
        click(tab("Saved"));
        back();
        assertBackLeaves("tabs");
    }

    /** Plan pressed inside a tool, the book or the planner closes it and shows Home. */
    @Test public void planTabClosesWhateverIsOver() throws Exception {
        plannedTrip();
        click(tab("Plan"));
        assertTrue("Plan over the book: Home", onHome());
        click(byDescription("Trip planner"));
        View plan = walk(root(), "Plan", false, true);
        if (plan != null && plan.isShown()) {                    // the tabs step aside over the planner
            click(plan);
            assertTrue("Plan over the planner: Home", onHome());
        }
    }

    // ---------------------------------------------------------------- the planner on its own

    /** Make a plan → Back: the form, kept → Back: Home → the planner again: the form, with the city kept. */
    @Test public void plannerBackKeepsTheForm() throws Exception {
        launch(null, null, null);
        fakePlanner("sunset");
        prefs().edit().putString("plan_city", "London").putInt("plan_days", 7).apply();
        click(byDescription("Trip planner"));
        click(find("Make the plan"));
        waitForPrefix("Save the trip · ");
        back();
        assertNotNull("Back from the plan: the form", findOrNull("Make the plan"));
        back();
        assertTrue("Back from the form: Home", onHome());
        click(byDescription("Trip planner"));
        assertNotNull(findOrNull("Make the plan"));
        assertEquals("nothing saved", 0, Trip.loadLines(act).size());
        back();
        assertBackLeaves("planner");
    }


    // ---------------------------------------------------------------- Home's question, Now and its camera



    /** Now → Look through the camera → Back: Now → Back: Home; the tools' points are untouched. */
    @Test public void nowCameraBack() throws Exception {
        SharedPreferences.Editor e = clean().putString("here_lat", "" + YOU_LAT).putString("here_lon", "" + YOU_LON);
        launch(e, YOU, SUB, null);
        click(tab("Now"));
        click(find("Look through the camera"));
        assertNotNull("the camera's view", ofType(root(), FrameScreen.class));
        back();
        assertNull("the viewfinder went", ofType(root(), FrameScreen.class));
        assertTrue("Back: Now, " + stepBar(), stepBar().contains("Now"));
        back();
        assertTrue("Back from Now: Home", onHome());
        assertEquals("You untouched", "" + YOU_LAT, prefs().getString("you_lat", null));
        assertBackLeaves("now camera");
    }


    // ---------------------------------------------------------------- more "ifs" (round 2)

    /** A trip's To plan: Plan it → Next → Back → Back: the book. Plan it → Stand here → Save: the shot takes its place. */
    @Test public void todoPlanItBackAndSave() throws Exception {
        launch(null, null, null);
        Trip.TripDef t = Trip.addTrip(act, "London, a week", System.currentTimeMillis() - 3_600_000L, 7);
        Trip.Line todo = new Trip.Line("todo", "Big Ben", SUB_LAT, SUB_LON, SUB_LAT, SUB_LON, 0);
        todo.subjectName = "Big Ben";
        todo.height = 96;
        todo.kind = 4;
        todo.trip = t.id;
        todo.todo = true;
        todo.city = "London";
        Trip.Line saved = Trip.addShot(act, todo);
        prefs().edit().putInt("saved_tab3", 1).putBoolean("trip_reading", false).commit();
        click(tab("Saved"));
        click(tab("Trips"));
        openTrip();
        click(byDescription("Plan Big Ben by hand"));
        assertTrue("How you want it: " + stepBar(), stepBar().startsWith("Step 2"));
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        waitUntil(() -> walk(root(), "Working it out", true, false) == null, 30000);
        assertTrue("Where to stand: " + stepBar(), stepBar().startsWith("Step 3"));
        back();
        assertTrue("Back: How you want it, " + stepBar(), stepBar().startsWith("Step 2"));
        back();
        assertNotNull("Back from its first step: the book", findOrNull("To plan"));

        click(byDescription("Plan Big Ben by hand"));
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        waitUntil(() -> walk(root(), "Working it out", true, false) == null, 30000);
        clickWhenReady("Open the viewfinder");
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        closeDialogs();
        if (ofType(root(), FrameScreen.class) != null) back();
        assertTrue("Your shot: " + stepBar(), onYourShot());
        click(byDescription("Save this shot"));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        idle();
        closeDialogs();
        Trip.Line now = null;
        for (Trip.Line l : Trip.loadLines(act)) if (l.id.equals(saved.id)) now = l;
        assertNotNull("the shot kept the landmark's place", now);
        StringBuilder dump = new StringBuilder();
        for (Trip.Line x : Trip.loadLines(act)) dump.append(x.id).append(" todo=").append(x.todo).append(" t=").append(x.timeMs).append("; ");
        assertFalse("planned now: " + dump + " origin " + prefs().getString("origin_shot", null) + " from_todo " + prefs().getString("from_todo", null) + " texts " + shownTexts(), now.todo);
        assertTrue("with a moment", now.timeMs > 0);
        assertEquals("one line, not two", 1, Trip.loadLines(act).size());
        back();
        assertNull("Back after Save: the book, not the steps (" + stepBar() + ")", findOrNull("Where to stand"));
        assertBackLeaves("to plan");
    }

    /** Saved → Another day → Back: the list closes, the shot is as it was; Back: Home. */
    @Test public void rescheduleBackChangesNothing() throws Exception {
        launch(null, null, null);
        long day = System.currentTimeMillis() + 2 * Spots.DAY;
        java.util.List<Spots.Spot> one = Spots.find(false, SUB_LAT, SUB_LON, 4, 700, false, false, day, 1, 0);
        assertFalse(one.isEmpty());
        Trip.Line l = new Trip.Line("r", "Big Ben", one.get(0).lat, one.get(0).lon, SUB_LAT, SUB_LON, 0);
        l.timeMs = one.get(0).timeMs;
        l.tool = Flow.FIND;
        l.city = "London";
        Trip.saveLines(act, java.util.Collections.singletonList(l));
        prefs().edit().putInt("saved_tab3", 0).apply();
        click(tab("Saved"));
        waitFor("Big Ben");
        click(describedFrom("More for Big Ben"));
        idle();
        click(walk(root().findViewWithTag("pick-sheet"), "Another day", false, true));
        waitFor("Another day for Big Ben");
        back();
        assertNull("the list closed", root().findViewWithTag("pick-sheet"));
        assertNotNull("still Saved", ofType(root(), Trip.class));
        assertEquals("the moment is as it was", l.timeMs, Trip.loadLines(act).get(0).timeMs);
        back();
        assertTrue("Back: Home", onHome());
        assertBackLeaves("reschedule");
    }

    /** Delete a trip, then Undo in the bar: the trip and its shots come back, each still in it. */
    @Test public void deleteTripThenUndo() throws Exception {
        plannedTrip();
        int trips = Trip.loadTrips(act).size();
        int shots = Trip.loadLines(act).size();
        Trip book = (Trip) ofType(root(), Trip.class);
        java.lang.reflect.Field curF = Trip.class.getDeclaredField("cur");
        curF.setAccessible(true);
        Object cur = curF.get(book);
        java.lang.reflect.Method del = Trip.class.getDeclaredMethod("deleteWithUndo", cur.getClass());
        del.setAccessible(true);
        del.invoke(book, cur);
        idle();
        assertEquals("deleted", trips - 1, Trip.loadTrips(act).size());
        assertEquals("its shots went", 0, Trip.loadLines(act).size());
        click(find("Undo"));
        assertEquals("the trip is back", trips, Trip.loadTrips(act).size());
        assertEquals("its shots are back", shots, Trip.loadLines(act).size());
        for (Trip.Line x : Trip.loadLines(act)) assertNotNull("still in the trip", x.trip);
        assertBackLeaves("delete undo");
    }

    /** Line up a street: far end → you → When; Back at each keeps the points; Close the tool, Continue, Back. */
    @Test public void lineUpAStreetEveryStep() throws Exception {
        launch(null, null, null);
        startTool(Flow.LINE);
        assertTrue("the far end: " + stepBar(), stepBar().startsWith("Step 1"));
        act.tapMap(new GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        assertTrue("where you stand: " + stepBar(), stepBar().startsWith("Step 2"));
        act.tapMap(new GeoPoint(YOU_LAT, YOU_LON));
        idle();
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        assertTrue("When: " + stepBar(), stepBar().startsWith("Step 3"));
        back();
        assertTrue("Back: where you stand, " + stepBar(), stepBar().startsWith("Step 2"));
        assertNotNull("You kept", prefs().getString("you_lat", null));
        back();
        assertTrue("Back: the far end, " + stepBar(), stepBar().startsWith("Step 1"));
        assertNotNull("the far end kept", prefs().getString("subject_lat", null));
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        assertTrue("forward again: When, " + stepBar(), stepBar().startsWith("Step 3"));
        recreate();
        assertTrue("a restart keeps When: " + stepBar(), stepBar().startsWith("Step 3"));
        back();
        back();
        back();
        assertTrue("Back from step 1: Home", onHome());
        View cont = describedFrom(root(), "Continue");
        assertNotNull("Continue offered", cont);
        click(cont);
        assertFalse("Continue opens a step", onHome());
        assertBackLeaves("line up a street");
    }

    /** Build the shot: subject → the picture; Back: the subject, kept; forward again; Back to Home. */
    @Test public void buildTheShotBackAndForth() throws Exception {
        launch(null, null, null);
        startTool(Flow.BUILD);
        act.tapMap(new GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        assertNotNull("the compose view", ofType(root(), ComposeScreen.class));
        back();
        assertNull("Back: the compose view went", ofType(root(), ComposeScreen.class));
        assertTrue("Back: your subject, " + stepBar(), stepBar().startsWith("Step 1"));
        assertNotNull("the subject stays", prefs().getString("subject_lat", null));
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        assertNotNull("forward again", ofType(root(), ComposeScreen.class));
        recreate();
        assertNotNull("a restart keeps the compose view", ofType(root(), ComposeScreen.class));
        assertBackLeaves("build the shot");
    }

    /** Leaving the app mid-tool (Home key, another app) and coming back, or the process killed: the same step. */
    @Test public void leaveAndComeBackMidTool() throws Exception {
        launch(null, null, null);
        click(byDescription("Shot planner"));
        click(byDescription("A subject"));       // 6.1: Plan one shot asks first
        click(byDescription("Tap the map instead"));   // 6.40: the search opens at once
        act.tapMap(new GeoPoint(SUB_LAT, SUB_LON));
        idle();
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        assertTrue(stepBar(), stepBar().startsWith("Step 3"));
        ctl.pause().stop();
        idle();
        ctl.restart().start().resume();
        idle();
        assertTrue("back from another app: the same step, " + stepBar(), stepBar().startsWith("Step 3"));
        back();
        assertTrue("Back still steps back: " + stepBar(), stepBar().startsWith("Step 2"));
        click(findOrNull("Next") != null ? find("Next") : describedFrom("Sun on top"));   // 6.40: the picture is the answer
        processDeath();
        assertTrue("after the process was killed: the same step, " + stepBar(), stepBar().startsWith("Step 3"));
        assertBackLeaves("leave and come back");
    }

    /** The planner: Back while it works asks (Keep waiting / Stop); Stop: the form, nothing saved. */
    @Test public void plannerBackWhileWorking() throws Exception {
        launch(null, null, null);
        java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1);
        Planner.fake = r -> {
            try { hold.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            return Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"ideas\":[" + String.format(IDEA, "sunset") + "]}", r.bodies);
        };
        prefs().edit().putString("plan_city", "London").putInt("plan_days", 7).apply();
        click(byDescription("Trip planner"));
        click(find("Make the plan"));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500));
        act.onBackPressed();
        idle();
        Dialog d = ShadowDialog.getLatestDialog();
        assertTrue("Back while working asks", d != null && d.isShowing());
        d.dismiss();                                    // Back on the question: keep waiting
        idle();
        assertTrue("still in the planner", inPlanner());
        act.onBackPressed();
        idle();
        d = ShadowDialog.getLatestDialog();
        assertTrue(d != null && d.isShowing());
        View stop = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof TextView && "Stop".contentEquals(((TextView) v).getText())) stop = v;
        if (stop == null && d instanceof android.app.AlertDialog) stop = ((android.app.AlertDialog) d).getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
        assertNotNull("a Stop key", stop);
        click(stop);
        hold.countDown();
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
        idle();
        assertTrue("Stop: the form or Home", findOrNull("Make the plan") != null || onHome());
        assertEquals("nothing saved", 0, Trip.loadLines(act).size());
        assertNull("no plan came back after Stop", walk(root(), "Save the trip · ", true, false));
        assertBackLeaves("planner while working");
    }

    /** A picture of the screen, for the write-up: app/build/sweep/NAME.png. */
    private void shot(String name) { shot(name, true); }

    private void shot(String name, boolean settle) {
        try {
            if (settle) {
                Reveal.finishAll();
                idle();
            }
            View r = root();
            r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
            r.layout(0, 0, 1080, 2340);
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(1080, 2340, android.graphics.Bitmap.Config.ARGB_8888);
            r.draw(new android.graphics.Canvas(b));
            File dir = new File("build/backstress");
            dir.mkdirs();
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(new File(dir, name + ".png"))) {
                b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    // ---------------------------------------------------------------- helpers (as ScreensTest's)

    private void waitUntil(BooleanSupplier ok, long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (!ok.getAsBoolean() && System.currentTimeMillis() < end) {
            Thread.sleep(50);
            idle();
        }
    }

    private void waitFor(String text) throws InterruptedException {
        waitUntil(() -> findOrNull(text) != null, 30000);
        assertNotNull("never showed: " + text, findOrNull(text));
    }

    /** Waits for any of these words to show anywhere. */
    private void waitForPrefix(String... any) throws InterruptedException {
        waitUntil(() -> {
            for (String s : any) if (walk(root(), s, true, false) != null) return true;
            return false;
        }, 30000);
        boolean seen = false;
        for (String s : any) seen |= walk(root(), s, true, false) != null;
        assertTrue("never showed: " + String.join(" | ", any) + " (on " + stepBar() + ")", seen);
    }

    private void goHome() {
        for (int i = 0; i < 10 && !onHome(); i++) {
            act.onBackPressed();
            idle();
        }
        assertTrue("never reached Home", onHome());
    }

    private SharedPreferences prefs() { return act.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    /** 3.23: Stand here / Fly here is greyed while a new answer is worked out; press it once it is ready. */
    private void clickWhenReady(String text) throws InterruptedException {
        waitUntil(() -> findOrNull(text) != null && findOrNull(text).isEnabled(), 30000);
        View v = find(text);
        assertTrue(text + " never became ready", v.isEnabled());
        click(v);
    }

    private void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    /** 6.40: a trip card's Edit is behind its ⋯. */
    private void editBigBen() throws Exception {
        click(describedFrom(root(), "More for Big Ben"));
        click(walk(root().findViewWithTag("pick-sheet"), "Edit", false, true));
        click(describedFrom(root(), "Quick changes"));         // 6.47: every step is offered; this is its page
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

    private View seeItOrNull() {
        View v = findOrNull("Open the viewfinder");
        return v != null ? v : walk(root(), "See the soonest in the viewfinder", false, true);
    }

    private View seeIt() {
        View v = seeItOrNull();
        assertNotNull("no key to see the soonest in the viewfinder", v);
        return v;
    }

    private View tab(String name) {
        View v = walk(root(), name, false, true);
        if (v == null) v = walk(root(), name + ", shown", false, true);
        if (v == null) v = describedFrom(name + ",");
        if (v == null) v = findOrNull(name);
        assertNotNull("no tab: " + name, v);
        return v;
    }

    private View describedFrom(String start) {
        View v = describedFrom(root(), start);
        assertNotNull("no view described from: " + start + " (on " + stepBar() + ")", v);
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

    private View root() { return act.getWindow().getDecorView(); }

    private static java.util.List<View> allViews(View v) {
        java.util.List<View> out = new java.util.ArrayList<>();
        out.add(v);
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++)
            out.addAll(allViews(((android.view.ViewGroup) v).getChildAt(i)));
        return out;
    }

    private View find(String text) {
        View v = findOrNull(text);
        assertNotNull("not on screen: " + text + " (on " + stepBar() + ")", v);
        return v;
    }

    private View findOrNull(String text) { return walk(root(), text, false, false); }

    private View byDescription(String d) {
        View v = walk(root(), d, false, true);
        assertNotNull("no view described as: " + d + " (on " + stepBar() + ")", v);
        return v;
    }

    private List<TextView> texts(View v) {
        List<TextView> out = new ArrayList<>();
        if (v.getVisibility() != View.VISIBLE) return out;
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(texts(((ViewGroup) v).getChildAt(i)));
        return out;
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
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = walk(g.getChildAt(i), s, prefix, description);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** 6.0: Line up a street and Build the shot are branches of Plan one shot; a test starts them directly. */
    private void startTool(int tool) {
        act.startTool(tool);
        idle();
    }
}
