package dev.qawalah.sunlighn;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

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

/**
 * 3.24 (owner, 2026-11-22): three tools and Now. Presses through Home, Line up a street (a line, not a subject), Find
 * the spot (every spot and day) and Now (the light where you are), with Back at every step, and keeps pictures in
 * app/build/screens/ (40-...).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ToolsTest {
    private static final double SUB_LAT = 51.5007, SUB_LON = -0.1246, YOU_LAT = 51.5033, YOU_LON = -0.1196;

    private ActivityController<MainActivity> ctl;
    private MainActivity act;

    @Before public void setUp() {
        Terrain.enabled = false;
        Heights.enabled = false;
        Landmarks.enabled = false;  // 4.11: no landmark photos, no map thumbnails (no network here)
        Weather.enabled = false;    // 4.22: no forecast (no network here)
        MainActivity.thumbsOnline = false;
        Ground.enabled = false;                  // 4.8: the real map's water would refuse the tests' spots
        Buildings.enabled = false;
        GeoMap.libreAllowed = false;
    }

    private SharedPreferences.Editor prefs() {
        Application app = RuntimeEnvironment.getApplication();
        return app.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear()
                .putBoolean("tutorial_done", true).putBoolean("guide_line", true).putBoolean("guide_build", true)
                .putBoolean("guide_find", true).putBoolean("guide_choose", true).putBoolean("guide_map", true).putBoolean("guide_now", true).putBoolean("guide_shot", true).putBoolean("guide_frame", true).putBoolean("guide_trip", true).putBoolean("guide_one", true).putBoolean("guide_describe", true).putBoolean("guide_stand", true).putBoolean("asked_location", true)
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15");
    }

    private SharedPreferences read() {
        return RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    private void open(SharedPreferences.Editor e) {
        e.apply();
        ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
    }

    /** Home: the three tools, simplest first, and Continue, above the tabs (4.1: Now is a tab), in every design. */
    @Test public void homeHasThreeToolsAndNow() throws Exception {
        String[] names = {"classic", "pocket", "readout", "appliance", "almanac"};   // 4.13: Appliance went; 4.31: Almanac
        for (int d = 1; d < names.length; d++) {          // 4.10: Classic went
            if (d == 3) continue;                          // Appliance went (4.13)
            // with Continue showing: the fullest Home
            open(prefs().putInt("design", d).putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                    .putString("subject_name", "Big Ben").putString("flow", "1,0,1"));
            View plan = byDescription("Trip planner"), find = byDescription("Shot planner");
            View now = describedFrom("Continue");
            int[] at = new int[2];
            int last = 0;
            View bar = describedFrom("Plan").getParent() instanceof View ? (View) describedFrom("Plan").getParent() : null;
            for (View v : new View[]{plan, find, now}) {
                assertTrue("a size", v.getHeight() > 0);
                v.getLocationOnScreen(at);
                assertTrue(names[d] + ": in order, simplest first", at[1] > last || (v == find && at[1] == last));   // 6.17: the two modes side by side
                last = at[1];
            }
            shot("40-home-" + names[d]);
            // 4.1: Continue clears the tab bar (Plan, Now, Saved, People, Settings)
            bar.getLocationOnScreen(at);
            assertTrue(names[d] + ": Continue fits above the tabs", last + now.getHeight() <= at[1]);
            ctl.pause().stop().destroy();
        }
    }

    /**
     * 6.1 (owner: "it needs more questions"): Plan one shot asks what you have in mind; each answer is its path, and Back
     * from its first step comes back to the question. Where I'll stand: your spot, then the viewfinder that turns.
     */
    @Test public void planOneShotAsksFirst() throws Exception {
        open(prefs());
        click(byDescription("Shot planner"));
        assertEquals("Step Shot planner", describedFrom("Step ").getContentDescription().toString());
        assertNotNull("the sheet asks the question", find("What do you have in mind?"));
        for (String a : new String[]{"A subject", "A street", "Where I'll stand"}) assertNotNull(a, byDescription(a));
        assertNull("6.7: the picture is a choice on How you want it", walk(root(), "A picture", false, true));
        shot("43-path-question");
        click(byDescription("A street"));
        assertEquals("Step 2 of 4 · The street", describedFrom("Step ").getContentDescription().toString());
        // 6.40: the search is up at once; Back from it is the step, Back again the question
        assertNotNull("the search opens at once", ofType(root(), SearchScreen.class));
        assertNotNull(byDescription("Tap the map instead"));
        shot("43d-search-at-once");
        // 6.42 (the sharing run: "no clear key"): one press empties it, and the ways in are back
        SearchScreen s = (SearchScreen) ofType(root(), SearchScreen.class);
        assertNull("nothing to clear yet", describedFrom(root(), "Clear the words"));
        s.showFor("Oxford Street", new java.util.ArrayList<>());
        assertNull(findOrNull("Tap the map instead"));
        click(byDescription("Clear the words"));
        assertEquals("", ((android.widget.EditText) byDescription("Search for a place")).getText().toString());
        assertNotNull(find("Tap the map instead"));
        back();
        assertNull(ofType(root(), SearchScreen.class));
        assertNotNull("the step's own two keys", find("Tap the map"));
        back();
        assertNotNull("back on the question", byDescription("A street"));
        click(byDescription("Where I'll stand"));
        assertEquals("Step 2 of 3 · Your spot", describedFrom("Step ").getContentDescription().toString());
        act.tapMap(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON));
        idle();
        click(find("Next"));
        // 6.32 (owner): then what to look at: a subject, or look freely
        assertEquals("Step 3 of 3 · What to look at", describedFrom("Step ").getContentDescription().toString());
        assertNotNull(byDescription("A subject"));
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));   // a tap here is the subject
        idle();
        assertNotNull("looking at it", byDescription("Look at nothing"));
        shot("43a-path-stand-look");
        click(byDescription("Look at nothing"));
        idle();
        click(byDescription("Look freely"));
        FrameScreen frame = (FrameScreen) ofType(root(), FrameScreen.class);
        assertNotNull("the viewfinder from your spot", frame);
        assertNotNull("a day row", byDescription("Pick a day of the year"));
        assertNotNull("Move", byDescription("Move: walk where you stand"));
        assertNotNull("Save", byDescription("Save this shot"));
        assertNotNull("play beside the day, never folded away", byDescription("Play the hours"));
        String day = ((TextView) byDescription("Pick a day of the year")).getText().toString().replace("\u00a0·", " ·");
        click(byDescription("The day after"));
        assertTrue("the day moved", !day.equals(((TextView) byDescription("Pick a day of the year")).getText().toString().replace("\u00a0·", " ·")));
        // 6.4: fast forward runs the time through the days (a day a second); a second press stops
        String before = ((TextView) byDescription("Pick a day of the year")).getText().toString().replace("\u00a0·", " ·");
        click(byDescription("Fast forward"));
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue("the days ran", !before.equals(((TextView) byDescription("Pick a day of the year")).getText().toString().replace("\u00a0·", " ·")));
        click(byDescription("Stop fast forward"));
        assertNotNull(byDescription("Fast forward"));
        shot("43b-path-stand");
        back();
        assertNull(ofType(root(), FrameScreen.class));
        assertNotNull("back on What to look at", byDescription("Look freely"));
        back();
        back();
        assertNotNull("back on the question", byDescription("Where I'll stand"));
        back();
        assertNotNull("Home", byDescription("Shot planner"));
    }

    /**
     * 6.30 (owner: "when in map editing mode, make it a full screen mode, hide the rest to avoid confusion"): the step bar,
     * the sheet and the map look and location keys step aside; a head and a foot hold the mode; Back drops a drawing, then
     * the mode, and everything comes back.
     */
    @Test public void editBuildingsIsFullScreen() throws Exception {
        open(prefs());
        startTool(Flow.LINE);
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        Sheet sheet = (Sheet) ofType(root(), Sheet.class);
        assertEquals(View.VISIBLE, sheet.getVisibility());
        click(byDescription("Edit buildings"));
        idle();
        assertEquals("the sheet steps aside", View.GONE, sheet.getVisibility());
        assertNull("no step bar", visibleDescribedFrom("Step "));
        assertNull("no map look key", visibleByDescription("Map look"));
        assertNotNull(find("Tap a building to set its true height, or hide it. Yours are amber."));
        assertNotNull(find("Draw a building"));
        assertNotNull(find("Done"));
        shot("47-edit-buildings");
        click(find("Draw a building"));
        idle();
        assertNotNull(find("Undo corner"));
        shot("47b-edit-draw");
        back();
        assertNotNull("Back drops the drawing", find("Draw a building"));
        back();
        assertEquals("Back ends the mode: the sheet is back", View.VISIBLE, sheet.getVisibility());
        assertNotNull("the step bar is back", visibleDescribedFrom("Step "));
        assertNull(findOrNull("Draw a building"));
    }

    private View visibleDescribedFrom(String prefix) {
        View v = describedFromOrNull(root(), prefix);
        return v != null && shown(v) ? v : null;
    }

    private View visibleByDescription(String d) {
        View v = walk(root(), d, false, true);
        return v != null && shown(v) ? v : null;
    }

    private static boolean shown(View v) {
        for (View x = v; x != null; x = x.getParent() instanceof View ? (View) x.getParent() : null)
            if (x.getVisibility() != View.VISIBLE) return false;
        return true;
    }

    private static View describedFromOrNull(View v, String prefix) {
        CharSequence d = v.getContentDescription();
        if (d != null && d.toString().startsWith(prefix)) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View f = describedFromOrNull(((ViewGroup) v).getChildAt(i), prefix);
            if (f != null) return f;
        }
        return null;
    }

    /** 6.39: a street picked by its name puts both its ends down, you at the east one looking west; one key turns you round. */
    @Test public void aStreetByNameHasBothEnds() throws Exception {
        open(prefs());
        startTool(Flow.LINE);
        Places.Place st = new Places.Place("Oxford Street", "London", 51.5152, -0.1440);
        st.road = true;
        st.stretches.add(new double[]{51.5150, -0.1500, 51.5152, -0.1440});
        st.stretches.add(new double[]{51.5152, -0.1440, 51.5154, -0.1400});
        act.placePicked(st, false);
        idle();
        // 6.40: straight to the times, both ways worked out, on the sooner one (a December or January sun: whichever it is)
        assertEquals("Step 2 of 2 · When", describedFrom("Step ").getContentDescription().toString());
        waitForPrefix("Soonest it lines up");
        if (Double.parseDouble(read().getString("you_lon", "0")) < -0.145) click(find("Looking west · sunset"));
        idle();
        assertEquals(-0.1400, Double.parseDouble(read().getString("you_lon", "0")), 1e-6);
        assertEquals(-0.1500, Double.parseDouble(read().getString("subject_lon", "0")), 1e-6);
        shot("41b-street-both-ends");
        click(find("Looking east · sunrise"));
        idle();
        assertEquals(-0.1500, Double.parseDouble(read().getString("you_lon", "0")), 1e-6);
        assertEquals("Step 2 of 2 · When", describedFrom("Step ").getContentDescription().toString());
        for (int i = 0; i < 60; i++) {                 // the answers coming in never turn it back
            Thread.sleep(50);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
        }
        assertEquals("your choice stays", -0.1500, Double.parseDouble(read().getString("you_lon", "0")), 1e-6);
        assertNotNull(find("Looking west · sunset"));
        shot("41c-street-when");
        back();
        assertEquals("Back: the street", "Step 1 of 2 · The street", describedFrom("Step ").getContentDescription().toString());
        click(find("Next"));
        assertEquals("Step 2 of 2 · When", describedFrom("Step ").getContentDescription().toString());
    }

    /** 6.39 (Ali, round 2): the street's article has no line, so the map is asked for it after the pick. */
    @Test public void aStreetsArticleGetsItsEnds() throws Exception {
        open(prefs());
        startTool(Flow.LINE);
        Places.Place line = new Places.Place("Oxford Street", "London", 51.5152, -0.1440);
        line.road = true;
        line.stretches.add(new double[]{51.5150, -0.1500, 51.5152, -0.1440});
        line.stretches.add(new double[]{51.5152, -0.1440, 51.5154, -0.1400});
        Places.lineForTest = new java.util.ArrayList<>(java.util.Collections.singletonList(line));
        try {
            Places.Place st = new Places.Place("Oxford Street", "", 51.5160, -0.1430);
            st.wiki = true;
            st.type = "major street";
            act.placePicked(st, false);
            waitForPrefix("Soonest it lines up");
            double at = Double.parseDouble(read().getString("you_lon", "0"));
            assertTrue("at one of its ends: " + at, Math.abs(at + 0.1400) < 1e-6 || Math.abs(at + 0.1500) < 1e-6);
        } finally {
            Places.lineForTest = null;
        }
    }

    /** 6.40: words typed, then Home: the words are there the next time, not those of the shot before. */
    @Test public void describeItKeepsWhatWasTyped() throws Exception {
        open(prefs().putString("ai_words", "Old words").putString("subject_name", "Old"));
        click(byDescription("Shot planner"));
        click(byDescription("Describe it"));
        ((android.widget.EditText) byDescription("The shot in your words")).setText("The moon over the pier");
        idle();
        for (int i = 0; i < 4 && findOrNull("Trip planner") == null; i++) { act.onBackPressed(); idle(); }
        assertEquals("The moon over the pier", RuntimeEnvironment.getApplication()
                .getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("ai_words", ""));
    }

    /** 6.40: why Find it gave nothing stays under the words until the next try. */
    @Test public void describeItSaysWhyItFailedAndKeepsSayingIt() throws Exception {
        OneShotClaude.fake = prompt -> { throw new RuntimeException("no answer"); };
        try {
            open(prefs());
            click(byDescription("Shot planner"));
            click(byDescription("Describe it"));
            ((android.widget.EditText) byDescription("The shot in your words")).setText("Sunset behind Tower Bridge");
            click(find("Find it"));
            waitForPrefix("The shot could not be read");
            for (int i = 0; i < 40; i++) { Thread.sleep(5); org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS); }
            waitForPrefix("The shot could not be read");      // a bar would be gone by now
            assertNotNull(find("Find it"));
            shot("44c-describe-failed");
        } finally {
            OneShotClaude.fake = null;
        }
    }

    /** 6.40: a bridge's low height on the map is its deck's; it is never taken for a house. */
    @Test public void aBridgeIsNoHouse() {
        assertTrue(Places.bridge("bridge"));
        assertTrue(Places.bridge("Bascule bridge"));
        assertFalse(Places.bridge("Bridgetown"));
        assertEquals(3, Places.kindOf("man_made", "bridge", null, 0));
        assertEquals(3, Places.kindOf("tourism", "bridge", null, 9));
    }

    /** 6.39: a street in words: Describe it opens A street's When, both ends set. */
    @Test public void describeItReadsAStreet() throws Exception {
        OneShotClaude.fake = prompt -> "{\"question\":\"\",\"options\":[],\"mode\":\"street\","
                + "\"said\":\"The sun setting straight down Oxford Street.\",\"subjects\":["
                + "{\"name\":\"Oxford Street\",\"lat\":51.5152,\"lon\":-0.1440,\"kind\":\"building\",\"height_m\":0,\"height_sure\":false,\"wiki\":\"\"}],"
                + "\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,"
                + "\"height_high\":6,\"lens_low_mm\":24,\"lens_high_mm\":200,\"from\":\"\",\"days\":365,\"drone\":false}";
        try {
            open(prefs());
            click(byDescription("Shot planner"));
            click(byDescription("Describe it"));
            ((android.widget.EditText) byDescription("The shot in your words")).setText("The sunset down Oxford Street");
            click(find("Find it"));
            waitForPrefix("Where will you stand?");         // offline here: no line from the map, its far end is set
            shot("44b-describe-a-street");
        } finally {
            OneShotClaude.fake = null;
        }
    }

    /** Line up a street asks for a line: the far end, then where you stand; When has only the Sun height slider. */
    @Test public void lineUpAStreetIsALine() throws Exception {
        open(prefs());
        startTool(Flow.LINE);
        assertEquals("Step 1 of 3 · The street", describedFrom("Step ").getContentDescription().toString());
        assertNotNull(find("Which street?"));
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        assertNotNull(find("The street's far end"));
        assertNull("no subject kind for a street's end", findOrNull("What is it?"));
        shot("41-line-far-end");
        click(find("Next"));
        act.tapMap(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON));
        idle();
        click(find("Next"));
        assertEquals("Step 3 of 3 · When", describedFrom("Step ").getContentDescription().toString());
        waitForPrefix("at the far end");
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.FULL, false);
        idle();
        assertNull("6.40: what narrows the answer is folded", findOrNull("At the far end"));
        assertNull("no pictures of where it sits on a subject", findOrNull("Middle"));
        click(describedFrom("More choices: "));
        idle();
        assertNotNull(find("At the far end"));
        assertNotNull(find("Sun height"));
        shot("42-line-when");
        // a height picked on the slider; Any height brings every time back
        RangeBar bar = (RangeBar) byDescription("Sun height range");
        bar.commit(2, 6);
        idle();
        assertEquals(4, read().getInt("line_sits", 0));
        click(byDescription("Any height: every time it lines up"));
        assertEquals(0, read().getInt("line_sits", 0));
        // Back: When, Where you stand, The far end, Home
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.HALF, false);
        idle();
        back();
        assertEquals("Step 2 of 3 · Your spot", describedFrom("Step ").getContentDescription().toString());
        back();
        back();
        assertNotNull(byDescription("Shot planner"));
    }

    /**
     * Find the spot: the subject, then how you want the sun (every choice open; the distance follows the height unless
     * fixed), then every spot and day (Sunset and Sunrise apart), Stand here. 3.24.1 (owner).
     */
    @Test public void findTheSpot() throws Exception {
        open(prefs());
        click(byDescription("Shot planner"));
        askSubject();
        assertEquals("Step 2 of 4 · Your subject", describedFrom("Step ").getContentDescription().toString());
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        idle();
        assertNotNull(findOrNull("What is it?"));
        click(find("Next"));
        assertEquals("Step 3 of 4 · The sun", describedFrom("Step ").getContentDescription().toString());
        assertNotNull(find("How do you want the sun?"));
        assertEquals("6.33: it opens pulled up", Sheet.FULL, ((Sheet) ofType(root(), Sheet.class)).stop());
        idle();
        // 5.12 (owner: "more clear to set dates limits"): the days looked in, open above the choices
        assertNotNull(describedFrom("Days: The coming year"));
        shot("43a-find-days");
        // 5.0: ready-made choices first ("Sun on top", "Silhouette"…), the rest under More choices
        assertNotNull(describedFrom("Sun on top"));
        click(describedFrom("More choices: "));
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.FULL, false);
        idle();
        // nothing folded: every choice is on the page
        assertNull("no folded settings", describedFrom(root(), "More choices: "));
        for (String t : new String[]{"Where the sun is", "Where it sits", "Sun height", "Distance from the subject",
                "Lens", "How you get there"}) assertNotNull(t, find(t));
        assertNotNull(describedFrom("Light: Any light"));
        assertNotNull(byDescription("Lens range"));
        shot("43-find-how-you-want-the-sun");
        // 6.33 (owner: "more separation between the options, more visual cues"): each choice a card of its own
        java.lang.reflect.Field sf = Sheet.class.getDeclaredField("scroll");
        sf.setAccessible(true);
        android.widget.ScrollView sv = (android.widget.ScrollView) sf.get(ofType(root(), Sheet.class));
        sv.scrollTo(0, Ui.dp(act, 760));
        idle();
        shot("43b-find-choice-cards-top");
        sv.scrollTo(0, Ui.dp(act, 1500));
        idle();
        shot("43c-find-choice-cards");
        sv.scrollTo(0, Ui.dp(act, 2400));
        idle();
        shot("43d-find-choice-cards-end");
        sv.scrollTo(0, 0);
        idle();
        // 3.24.3: the sun's heights are a range; the distances follow them (and the lens); Fixed sets your own range
        RangeBar height = (RangeBar) byDescription("Sun height range");
        height.commit(6, 10);
        idle();
        assertEquals(6f, read().getFloat("find_lo", 0), 0.01);
        assertEquals(10f, read().getFloat("find_hi", 0), 0.01);
        assertNotNull("the distances worked out from 6° to 10° on top of a 30 m building",
                walk(root(), Fmt.distance(Spots.distanceFor(Spots.ON_TOP, 30, 10)) + " to "
                        + Fmt.distance(Spots.distanceFor(Spots.ON_TOP, 30, 6)), true, false));
        click(find("Fixed"));
        assertTrue(read().getBoolean("find_fixed", false));
        RangeBar dist = (RangeBar) byDescription("Distance range");
        dist.commit(30, 40);                                  // a narrow range of your own: the distances change
        idle();
        assertTrue(read().getFloat("find_dmin", 0) < read().getFloat("find_dmax", 0));
        click(find("Auto"));
        assertNull(walk(root(), "Distance range", false, true));
        click(find("Horizon"));
        assertNull("on the horizon there is no height to choose", walk(root(), "Sun height range", false, true));
        click(find("Behind you"));
        assertNull("behind you: no subject's top to sit on", findOrNull("Where it sits"));
        click(find("Behind subject"));
        click(find("On top"));
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.HALF, false);
        idle();
        click(find("Next"));
        assertEquals("Step 4 of 4 · Where to stand", describedFrom("Step ").getContentDescription().toString());
        waitFor("Open the viewfinder");
        shot("44-find-spots");
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.FULL, false);
        idle();
        // 3.25: at 10° the two sides are named by what they are, not Sunset / Sunrise
        assertNotNull("grouped by type: evenings", find("Afternoon, going down"));
        assertNotNull("and mornings, apart", find("Morning, going up"));
        assertNull("no settings here: they are the step before", findOrNull("Where it sits"));
        shot("45-find-list");
        View row = descriptionEndsWith("Pick these days");
        assertNotNull(row);
        click(row);
        assertNotNull(descriptionEndsWith(", picked"));
        // Change goes back to how you want the sun
        click(byDescription("Change how you want the sun"));
        assertEquals("Step 3 of 4 · The sun", describedFrom("Step ").getContentDescription().toString());
        // the Thames: on foot the spot can be on water (said, and refused); a drone can stand anywhere
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.FULL, false);
        idle();
        click(find("Drone"));
        ((Sheet) ofType(root(), Sheet.class)).setStop(Sheet.HALF, false);
        idle();
        click(find("Next"));
        waitFor("Open the viewfinder");
        assertNull("6.40: no Next, no Close: the answer has the viewfinder and Save", findOrNull("Next"));
        assertNull(findOrNull("Close"));
        click(find("Open the viewfinder"));
        assertNotNull(ofType(root(), FrameScreen.class));
        back();
        assertEquals("Step Your shot", describedFrom("Step ").getContentDescription().toString());
        assertNotNull(find("Open the viewfinder"));
        assertNull("6.40: Compose has one door, How you want it", walk(root(), "Compose it yourself", true, false));
        shot("46-find-your-shot");
        back();
        assertEquals("Step 4 of 4 · Where to stand", describedFrom("Step ").getContentDescription().toString());
        // 6.35.1 (Ali): Where to stand's Save went to Your shot and saved nothing (the step was read by its place)
        click(byDescription("Save this spot's shot"));
        idle();
        assertEquals("Step Your shot", describedFrom("Step ").getContentDescription().toString());
        assertNotNull("saved from Where to stand", describedFrom("Done: saved as"));
        assertNotNull("Save became Done", find("Done"));
        shot("46b-find-saved");
        back();
        assertEquals("Step 4 of 4 · Where to stand", describedFrom("Step ").getContentDescription().toString());
        back();
        assertEquals("Step 3 of 4 · The sun", describedFrom("Step ").getContentDescription().toString());
        back();
        back();                                               // 6.1: A subject's first step goes back to the question
        assertNotNull("back on the question", byDescription("Where I'll stand"));
        back();
        assertNotNull(byDescription("Shot planner"));
    }

    /** A height the sun never reaches says so, and offers what works. */
    @Test public void findTheSpotNeverSaysWhatWorks() throws Exception {
        open(prefs().putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON)
                .putInt("find_behind", 1).putFloat("find_lo", 80).putFloat("find_hi", 85).putString("flow", "4,0,2+"));
        click(describedFrom("Continue"));
        waitFor("Not in the coming year");
        shot("47-find-never");
        click(find("Put the sun on the horizon"));
        waitFor("Open the viewfinder");
    }

    /** 6.48: the small picture on Where to stand draws the subject's own building, as the viewfinder it opens. */
    @Test public void whereToStandDrawsTheBuildingItself() throws Exception {
        open(prefs().putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON).putString("subject_name", "Big Ben")
                .putFloat("subject_h", 96).putInt("subject_kind", 4).putString("flow", "4,0,2+"));
        click(describedFrom("Continue"));
        waitFor("Open the viewfinder");
        idle();
        java.lang.reflect.Method run = MainActivity.class.getDeclaredMethod("pickedRun"), day = MainActivity.class.getDeclaredMethod("nextDay", Spots.Run.class),
                draw = MainActivity.class.getDeclaredMethod("buildSheet");
        for (java.lang.reflect.Method m : new java.lang.reflect.Method[]{run, day, draw}) m.setAccessible(true);
        Spots.Spot s = (Spots.Spot) day.invoke(act, run.invoke(act));
        assertFalse("no buildings read: the plain shape", ((FrameView) ofType(root(), FrameView.class)).ownForTest());
        Buildings.Area a = new Buildings.Area(s.lat, s.lon, Astro.bearing(s.lat, s.lon, SUB_LAT, SUB_LON), new java.util.ArrayList<>());
        double e = a.east(SUB_LON), n = a.north(SUB_LAT);
        a.list.add(new Buildings.B(new double[]{e - 8, e + 52, e + 52, e - 8}, new double[]{n - 8, n - 8, n + 30, n + 30}, 96, false));
        Buildings.keep(a);
        Buildings.enabled = true;
        try {
            draw.invoke(act);
            idle();
            assertTrue("the building itself", ((FrameView) ofType(root(), FrameView.class)).ownForTest());
            shot("62-where-to-stand-own-building");
        } finally {
            Buildings.enabled = false;
            Buildings.keep(null);
        }
    }

    /**
     * 3.24.2 (owner: "break the tutorial into multiple ones, avoid repetition"): the first start shows the short overview,
     * then Which mode?; the first mode started carries the map's card, the next one does not; Your shot's guide comes
     * once; Settings lists each guide.
     */
    @Test public void guidesAreSaidOnce() throws Exception {
        open(prefs().putBoolean("tutorial_done", false).putBoolean("welcome_done", true).putBoolean("guide_choose", false).putBoolean("guide_map", false)
                .putBoolean("guide_line", false).putBoolean("guide_find", false).putBoolean("guide_shot", false));
        assertNotNull(find("Sun or moon"));
        assertNotNull(find("Where and when"));
        assertNotNull(find("See it first"));
        shot("51-guide-overview");
        back();
        // 4.15 (Ali: the modes were explained twice): the overview alone; Which mode? waits in Settings (6.0)
        assertNull(ofType(root(), Tutorial.class));
        // the first mode: its own cards, then the map's
        startTool(Flow.LINE);
        idle();
        // 6.10: no tip bar and no guide over the map; the three dots' How … works opens its cards
        assertNull(ofType(root(), Tutorial.class));
        assertNull("no tip bar", walk(root(), "Tip:", true, false));
        guide(Tutorial.Kind.LINE);
        assertNotNull(find("Pick a street"));
        back();
        assertTrue(read().getBoolean("guide_map", false));
        back();                                                    // Home
        // the second mode: a tip of its own, no guide over the map
        click(byDescription("Shot planner"));
        askSubject();
        idle();
        assertNull(ofType(root(), Tutorial.class));
        assertNull("6.10: no tip bar", walk(root(), "Tip:", true, false));
        back();
        // Your shot's guide, once
        open(prefs().putBoolean("guide_shot", false).putString("you_lat", "" + YOU_LAT).putString("you_lon", "" + YOU_LON)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON).putString("flow", "1,0,3"));
        click(describedFrom("Continue"));
        idle();
        idle();
        assertNull("6.10: no tip bar", walk(root(), "Tip:", true, false));
        assertTrue(read().getBoolean("guide_shot", false));
        // Settings lists each guide; Which mode? on Home
        for (int i = 0; i < 6 && walk(root(), "Shot planner", false, true) == null; i++) back();
        click(byDescription("Settings"));
        assertNull("6.40: the list is folded", walk(root(), "Guide: A street", false, true));
        click(byDescription("Show the guides and tours"));
        for (String g : new String[]{"Which mode?", "Trip planner", "Describe it", "A street", "A subject",
                "Compose it yourself", "Where I'll stand", "Now", "Using the map", "Your shot", "The viewfinder"})
            assertNotNull(g, byDescription("Guide: " + g));
        back();
    }

    /**
     * 6.8 (owner: "revise the tutorial reflecting the new app modes"): the Shot planner's question and its answers have
     * tips and guides of their own, and the three dots open the right one (they opened Line up a street's).
     */
    @Test public void shotPlannerGuides() throws Exception {
        open(prefs().putBoolean("guide_one", false).putBoolean("guide_stand", false));
        click(byDescription("Shot planner"));
        idle();
        assertNull(ofType(root(), Tutorial.class));
        assertNull("6.10: no tip bar", walk(root(), "Tip:", true, false));
        guide(Tutorial.Kind.ONE);
        assertNotNull(find("Pick the one that fits what you know."));
        shot("48b-shot-planner-guide");
        back();
        assertNull(ofType(root(), Tutorial.class));
        click(byDescription("Where I'll stand"));
        idle();
        assertTrue(read().getBoolean("guide_stand", false));
        assertNull("6.10: no tip bar", walk(root(), "Tip:", true, false));
        guide(Tutorial.Kind.STAND);
        assertNotNull(find("Put your spot on the map. Then a subject, or look freely."));
        back();
    }

    /**
     * 6.11 (owner: "make the wiki icon for each"; "make each one start the same way, then elaborate with interactive
     * buttons"): each answer of the Shot planner has its guide's book; the guide opens on the mode's Which mode? card,
     * and a point pressed says more, pressed again folds.
     */
    @Test public void eachWayInHasItsGuide() throws Exception {
        open(prefs());
        click(byDescription("Shot planner"));
        for (String a : new String[]{"Describe it", "A subject", "A street", "Where I'll stand"})
            assertNotNull(a, byDescription("Guide: " + a));
        shot("43c-question-guides");
        // 6.40: only Home's Take the tour glows
        org.junit.Assert.assertFalse("no book glows", byDescription("Guide: Describe it").getBackground() instanceof Ui.Glow);
        View book = byDescription("Guide: A subject");
        click(book);
        Tutorial t = (Tutorial) ofType(root(), Tutorial.class);
        assertNotNull(t);
        assertEquals(Tutorial.Kind.FIND, t.kind());
        assertNotNull("the Which mode? card first", find("For a building, a peak, a tree."));
        assertNotNull("its trade panel", walk(root(), " your subject, and how the sun should sit on it.", true, false));
        View pointText = walk(root(), "Light and Days, over the pictures.", false, false);
        assertNotNull("the point", pointText);
        View point = (View) pointText.getParent();
        assertEquals("Light and Days, over the pictures. Tap for more.", String.valueOf(point.getContentDescription()));
        ViewGroup panel = (ViewGroup) point.getParent();
        TextView more = (TextView) panel.getChildAt(panel.indexOfChild(point) + 1);
        assertTrue(more.getText().toString().replace("\u00a0·", " ·").startsWith("Sunset or Sunrise"));
        assertEquals(View.GONE, more.getVisibility());
        click(point);
        assertEquals("pressed, it says more", View.VISIBLE, more.getVisibility());
        click(point);
        assertEquals("pressed again, it folds", View.GONE, more.getVisibility());
        back();
        assertNull(ofType(root(), Tutorial.class));
        assertNotNull("back on the question", byDescription("A subject"));
    }

    /**
     * 6.12 (owner: "after the first tutorial is done don't force the user to take a tour, make it in the home page next
     * to How it works, and make it glowing"): the overview ends on Got it; Home's Take the tour glows until pressed.
     */
    @Test public void homeOffersTheTourGlowing() throws Exception {
        open(prefs());
        View take = byDescription("Take the tour of a first shot");
        assertNotNull("beside How it works", take);
        assertTrue("it glows", take.getBackground() instanceof Ui.Glow);
        shot("01d-home-tour");
        click(take);
        org.junit.Assert.assertFalse("pressed, it stops glowing", take.getBackground() instanceof Ui.Glow);
        assertTrue(read().getBoolean("tour_seen", false));
        assertNotNull("the list of tours", find("Your first shot: a guided tour"));
        shot("01e-tour-list");
        back();
        click(byDescription("How it works"));
        Tutorial t = (Tutorial) ofType(root(), Tutorial.class);
        assertNotNull(t);
        assertNull("the overview never offers the tour", walk(root(), "Not now", false, false));
        // 6.40: once a tour was taken both keys leave Home (they stay in Settings)
        open(prefs().putBoolean("tour_done", true));
        assertNull(walk(root(), "Take the tour of a first shot", false, true));
        assertNotNull(byDescription("Shot planner"));
    }

    /**
     * 6.11 (owner: "a step by step tour for the user to make his first shots from start to finish, for at least two
     * modes"): Where I'll stand's tour, from Home to a saved view; each step moves on when it is done.
     */
    @Test public void theTourMakesAFirstShot() throws Exception {
        open(prefs());
        act.startTour(Tour.STAND);
        Tour tour = act.tourForTest();
        assertNotNull(tour);
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap Shot planner"));
        assertNotNull("it rings Shot planner", tour.find(root(), "Shot planner"));
        shot("60-tour-home");
        click(byDescription("Shot planner"));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap Where I'll stand"));
        shot("60b-tour-question");
        click(byDescription("Where I'll stand"));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap the map where you will stand"));
        act.tapMap(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap Next: then choose"));
        click(find("Next"));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap Look freely"));
        click(byDescription("Look freely"));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Drag sideways"));
        shot("60c-tour-viewfinder");
        click(walk(tour, "Next", false, false));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Found a view you like?"));
        click(byDescription("Save this shot"));
        android.app.AlertDialog asked = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        if (asked != null && asked.isShowing()) {                 // at night: the sun is below the horizon then
            act.buildSheetForTest();                              // 6.39: an answer coming in under the question
            asked.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).performClick();
            idle();
        }
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Saved."));
        click(walk(tour, "Done", false, false));
        assertNull("the tour ends", act.tourForTest());
        assertTrue(read().getBoolean("tour_done", false));
    }

    /** 6.11: A subject's tour follows the steps, and a wrong turn back shows the step that fits again. */
    @Test public void theSubjectTourFollowsBack() throws Exception {
        open(prefs());
        click(byDescription("Shot planner"));
        click(byDescription("Take the tour: your first shot, step by step"));
        View pick = walk(root(), "A subject · " + Tour.LINES[Tour.SUBJECT], false, true);
        click(pick);
        Tour tour = act.tourForTest();
        assertNotNull(tour);
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap A subject"));
        askSubject();
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Find your subject"));
        act.tapMap(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON));
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Check What is it?"));
        shot("61-tour-subject");
        back();                                                   // a wrong turn: the question again
        tick(tour);
        assertTrue(tour.wordsForTest(), tour.wordsForTest().startsWith("Tap A subject"));
        click(walk(tour, "End the tour", false, true));
        assertNull(act.tourForTest());
    }

    /** The question's A subject, then the map instead of the search that opens at once (6.40). */
    private void askSubject() {
        click(byDescription("A subject"));
        click(byDescription("Tap the map instead"));
    }

    private int presses;

    private void press(View v) {
        presses++;
        click(v);
    }

    /**
     * 6.40 (owner: fewer steps): from Home to a saved shot, a subject by its name takes six presses and a street by its
     * name five (the search's own key and its row counted: there is no network here, so the row is handed in).
     */
    @Test public void sixPressesToASavedShot() throws Exception {
        open(prefs());
        press(byDescription("Shot planner"));
        press(byDescription("A subject"));
        assertNotNull("the search is up", ofType(root(), SearchScreen.class));
        presses += 2;                                       // Search, and the row
        Places.Place ben = new Places.Place("Big Ben", "London", SUB_LAT, SUB_LON);
        ben.kind = 4;
        ben.height = 96;
        act.placePicked(ben, false);
        idle();
        assertEquals("Step 3 of 4 · The sun", describedFrom("Step ").getContentDescription().toString());
        assertNotNull(find("How do you want the sun at Big Ben?"));
        assertNotNull("what it is", describedFrom("What is it?: What it is: Tower"));
        assertNotNull("6.58: its height said apart", describedFrom("How tall?: How tall: 96 m"));
        assertNull("no Next before a picture is picked", findOrNull("Next"));
        shot("62-picture-is-the-answer");
        press(describedFrom("Silhouette"));
        assertEquals("Step 4 of 4 · Where to stand", describedFrom("Step ").getContentDescription().toString());
        waitFor("Open the viewfinder");
        press(byDescription("Save this spot's shot"));
        assertTrue("saved: " + read().getString("trip_lines", ""), read().getString("trip_lines", "").contains("Big Ben"));
        assertEquals("a subject by name", 6, presses);
        // finished: Continue has nothing to go on with
        click(find("Done"));
        assertNotNull("Home", byDescription("Shot planner"));
        assertNull("a saved shot is not unfinished", describedFrom(root(), "Continue"));

        presses = 0;
        press(byDescription("Shot planner"));
        assertNull("the book goes once a shot was saved that way", walk(root(), "Guide: A subject", false, true));
        press(byDescription("A street"));
        presses += 2;
        Places.Place st = new Places.Place("Oxford Street", "London", 51.5152, -0.1440);
        st.road = true;
        st.stretches.add(new double[]{51.5150, -0.1500, 51.5152, -0.1440});
        st.stretches.add(new double[]{51.5152, -0.1440, 51.5154, -0.1400});
        act.placePicked(st, false);
        waitForPrefix("Soonest it lines up");
        press(byDescription("Save the soonest"));
        assertEquals("a street by name", 5, presses);
        assertTrue(read().getString("trip_lines", "").contains("Oxford Street"));
    }

    /** 6.40 (audit): what Describe it read (its days, drone, a full moon) never leaks into the next subject. */
    @Test public void aNewShotStartsClean() throws Exception {
        open(prefs().putInt("find_full", 3).putInt("find_sky", 2).putBoolean("find_beside", true).putFloat("find_lo", 20).putFloat("find_hi", 40)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON).putString("subject_name", "Big Ben")
                .putString("flow", "4,0,1+"));
        assertNotNull(describedFrom("Continue"));
        click(byDescription("Shot planner"));              // a look at the question loses nothing
        back();
        assertEquals("Big Ben", read().getString("subject_name", ""));
        assertEquals(3, read().getInt("find_full", 0));
        assertNotNull("Continue still offers it", describedFrom("Continue"));
        click(byDescription("Shot planner"));              // so does another answer, until it has a point
        askSubject();
        back();
        back();
        assertEquals("Big Ben", read().getString("subject_name", ""));
        assertNotNull(describedFrom("Continue"));
        click(byDescription("Shot planner"));
        askSubject();
        act.tapMap(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON));
        idle();
        assertEquals("a new subject has its own terms", 1, read().getInt("find_full", 0));
        assertEquals(0, read().getInt("find_sky", 0));
        assertTrue(!read().getBoolean("find_beside", false));
        assertTrue(read().getFloat("find_lo", 0) < 20);
    }

    private void tick(Tour t) {
        idle();
        t.step();
        idle();
    }

    /** The first time Find the spot starts, its guide; Back closes it; the three dots bring it back. */
    @Test public void findTheSpotGuide() throws Exception {
        open(prefs().putBoolean("guide_find", false));
        click(byDescription("Shot planner"));
        askSubject();
        idle();
        // 6.10: no tip bar; the three dots' How … works opens the guide
        assertNull(ofType(root(), Tutorial.class));
        assertTrue(read().getBoolean("guide_find", false));
        guide(Tutorial.Kind.FIND);
        assertNotNull(ofType(root(), Tutorial.class));
        shot("48-find-guide");
        back();
        assertNull(ofType(root(), Tutorial.class));
        assertTrue(read().getBoolean("guide_find", false));
    }

    /** 6.25 (review B4): Now with no place asks in its sheet, above the tabs, and no bar says it again over it. */
    @Test public void nowAsksWhereAboveTheTabs() throws Exception {
        open(prefs());
        click(byDescription("Now, the light where you are"));
        View use = find("Use my location");
        View tabs = ofType(root(), TabBar.class);
        int[] u = new int[2], t = new int[2];
        use.getLocationOnScreen(u);
        tabs.getLocationOnScreen(t);
        assertTrue("Use my location clears the tabs: " + (u[1] + use.getHeight()) + " > " + t[1], u[1] + use.getHeight() <= t[1]);
        assertNull("no bar over the sheet saying it again", walk(root(), "Where are you? Use your location", true, false));
        shot("49b-now-where-are-you");
    }

    /** Now: where you are, the day chart, the camera with no subject; Back closes each, then Home. A restart stays. */
    @Test public void nowShowsTheLightWhereYouAre() throws Exception {
        open(prefs().putString("you_lat", "" + YOU_LAT).putString("you_lon", "" + YOU_LON)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON).putString("flow", "1,0,2")
                .putString("here_lat", "" + YOU_LAT).putString("here_lon", "" + YOU_LON));   // 6.16: Now's own place
        click(byDescription("Now, the light where you are"));   // 4.1: the Now tab
        assertEquals("Step Now", describedFrom("Step ").getContentDescription().toString());
        assertNotNull(find("Look through the camera"));
        assertNotNull(ofType(root(), DayChart.class));
        shot("49-now");
        // a tap on the map looks from there
        act.tapMap(new org.osmdroid.util.GeoPoint(51.51, -0.13));
        idle();
        assertEquals(51.51, Double.parseDouble(read().getString("here_lat", "0")), 1e-6);
        // the tools' points are untouched, and Continue still offers the tool left unfinished
        assertEquals("" + YOU_LAT, read().getString("you_lat", ""));
        assertEquals("1,0,2", read().getString("flow", ""));
        click(find("Look through the camera"));
        FrameScreen f = (FrameScreen) ofType(root(), FrameScreen.class);
        assertNotNull(f);
        assertNull("nothing to remind", findShown("Remind me"));
        assertNull("nothing to walk round", findShown("Move"));
        assertNotNull(walk(root(), "Today, where you are", true, false));
        shot("50-now-camera");
        back();
        assertNull(ofType(root(), FrameScreen.class));
        ctl.recreate();
        act = ctl.get();
        idle();
        assertEquals("Step Now", describedFrom("Step ").getContentDescription().toString());
        back();
        assertNotNull(describedFrom("Continue"));
    }

    /** 6.3: Describe it: the words, Claude's answer (fake), the days found, a day opens Your shot and the viewfinder. */
    @Test public void describeItFindsTheGap() throws Exception {
        OneShotClaude.fake = prompt -> "{\"question\":\"\",\"options\":[],\"mode\":\"between\","
                + "\"said\":\"The sun setting between the two towers.\",\"subjects\":["
                + "{\"name\":\"North tower\",\"lat\":24.7163,\"lon\":46.6753,\"kind\":\"tower\",\"height_m\":120,\"height_sure\":true,\"wiki\":\"\"},"
                + "{\"name\":\"South tower\",\"lat\":24.7136,\"lon\":46.6753,\"kind\":\"tower\",\"height_m\":100,\"height_sure\":true,\"wiki\":\"\"}],"
                + "\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,"
                + "\"height_high\":5,\"lens_low_mm\":14,\"lens_high_mm\":200,\"from\":\"\",\"days\":60,\"drone\":false}";
        try {
            open(prefs());
            click(byDescription("Shot planner"));
            click(byDescription("Describe it"));
            assertEquals("Step 2 of 3 · Describe it", describedFrom("Step ").getContentDescription().toString());
            ((android.widget.EditText) byDescription("The shot in your words")).setText("The sun setting between the two towers");
            click(find("Find it"));
            waitForPrefix("Sunset · ");
            assertEquals("Step 3 of 3 · The days", describedFrom("Step ").getContentDescription().toString());
            shot("44-describe-found");
            click(describedFrom("Open the viewfinder: the soonest"));             // 6.41: the last step's own key
            assertNotNull(ofType(root(), FrameScreen.class));
            back();
            assertEquals("Step Your shot", describedFrom("Step ").getContentDescription().toString());
            back();
            click((View) walk(root(), "Sunset · ", true, false).getParent());
            assertEquals("Step Your shot", describedFrom("Step ").getContentDescription().toString());
            back();
            assertEquals("Step 3 of 3 · The days", describedFrom("Step ").getContentDescription().toString());
            back();
            back();
            assertNotNull("back on the question", byDescription("Where I'll stand"));
        } finally {
            OneShotClaude.fake = null;
        }
    }

    /**
     * 6.12 (owner: "a full moon, high, next to a flag pole's tip in Khobar, the moon has to be lit" gave a 23% moon at
     * 11:35): Describe it hands every condition on to Where to stand; it set How full to Any before.
     */
    @Test public void describeItKeepsTheMoonsTerms() throws Exception {
        OneShotClaude.fake = prompt -> "{\"question\":\"\",\"options\":[],\"mode\":\"subject\","
                + "\"said\":\"A full moon high beside the flag pole's tip, in a dark sky.\",\"subjects\":["
                + "{\"name\":\"Flag pole\",\"lat\":26.3,\"lon\":50.21,\"kind\":\"tower\",\"height_m\":50,\"height_sure\":false,\"wiki\":\"\"}],"
                + "\"body\":\"moon\",\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"any\",\"moon_full\":\"full\","
                + "\"sky\":\"dark\",\"beside\":true,\"height_low\":20,\"height_high\":40,\"lens_low_mm\":14,\"lens_high_mm\":72,\"from\":\"\","
                + "\"days\":365,\"drone\":false}";
        try {
            open(prefs());
            click(byDescription("Shot planner"));
            click(byDescription("Describe it"));
            ((android.widget.EditText) byDescription("The shot in your words")).setText("A full moon high next to a flag pole");
            click(find("Find it"));
            for (int i = 0; i < 600 && !"Step 3 of 3 · Where to stand".equals(String.valueOf(
                    describedFrom("Step ") == null ? "" : describedFrom("Step ").getContentDescription())); i++) {
                Thread.sleep(50);
                idle();
            }
            assertEquals(3, read().getInt("find_full", 0));
            assertEquals(2, read().getInt("find_sky", 0));
            assertTrue("beside the tip", read().getBoolean("find_beside", false));
            java.lang.reflect.Field f = MainActivity.class.getDeclaredField("findRuns");
            f.setAccessible(true);
            for (int i = 0; i < 600 && f.get(act) == null; i++) {
                Thread.sleep(50);
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
            }
            @SuppressWarnings("unchecked") java.util.List<Spots.Run> runs = (java.util.List<Spots.Run>) f.get(act);
            assertNotNull(runs);
            assertTrue("a full moon high over the pole comes this year", !runs.isEmpty());
            for (Spots.Run r : runs) for (Spots.Spot sp : r.days) {
                assertTrue("lit " + sp.lit, sp.lit >= 0.97);
                assertTrue("dark", Astro.sun(sp.timeMs, 26.3, 50.21)[1] < -6);
            }
            assertNotNull("the choice says it", walk(root(), "Full · Dark sky", true, false));
            assertNotNull("beside, not on top", walk(root(), "Beside the subject's top", true, false));
            shot("45-describe-full-moon");
            View see = findOrNull("Open the viewfinder");
            if (see != null) {
                click(see);
                shot("45b-describe-full-moon-viewfinder");
            }
        } finally {
            OneShotClaude.fake = null;
        }
    }

    /** 6.36.1 (Ali on 6.36.0): "sunset behind Big Ben, the sun on top" stays a sunset: you stand farther, not at noon. */
    @Test public void describeItKeepsASunset() throws Exception {
        OneShotClaude.fake = prompt -> "{\"question\":\"\",\"options\":[],\"mode\":\"subject\","
                + "\"said\":\"The sun setting on top of Big Ben.\",\"subjects\":["
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,\"height_sure\":true,\"wiki\":\"\"}],"
                + "\"body\":\"sun\",\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"moon_full\":\"any\","
                + "\"sky\":\"any\",\"beside\":false,\"height_low\":0,\"height_high\":6,\"lens_low_mm\":14,\"lens_high_mm\":72,\"from\":\"\","
                + "\"days\":365,\"drone\":false}";
        try {
            open(prefs());
            click(byDescription("Shot planner"));
            click(byDescription("Describe it"));
            ((android.widget.EditText) byDescription("The shot in your words")).setText("Sunset behind Big Ben, sun on top");
            click(find("Find it"));
            for (int i = 0; i < 600 && !"Step 3 of 3 · Where to stand".equals(String.valueOf(
                    describedFrom("Step ") == null ? "" : describedFrom("Step ").getContentDescription())); i++) {
                Thread.sleep(50);
                idle();
            }
            assertTrue("the heights stay low", read().getFloat("find_hi", 99) <= 6.5f);
            assertTrue("the distance is set farther instead", read().getBoolean("find_fixed", false));
            java.lang.reflect.Field f = MainActivity.class.getDeclaredField("findRuns");
            f.setAccessible(true);
            for (int i = 0; i < 600 && f.get(act) == null; i++) {
                Thread.sleep(50);
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
            }
            @SuppressWarnings("unchecked") java.util.List<Spots.Run> runs = (java.util.List<Spots.Run>) f.get(act);
            assertNotNull(runs);
            assertTrue("a sunset on top of Big Ben comes this year", !runs.isEmpty());
            for (Spots.Run r : runs) for (Spots.Spot sp : r.days) assertTrue("low: " + sp.alt, sp.alt <= 6.6);
            shot("45c-describe-sunset");
            // 6.37 (Ali: Change went back to the words): Change opens How you want it, set as read; Back, the words
            click(byDescription("Change how you want the sun"));
            assertNotNull("How you want it", describedFrom("Step 3 of 4 · The sun"));
            assertTrue("its choices kept", read().getFloat("find_hi", 99) <= 6.5f);
            shot("45d-describe-change");
            back();
            assertNotNull("Back: the words", describedFrom("Step 2 of"));
            android.widget.EditText words = (android.widget.EditText) byDescription("The shot in your words");
            assertTrue("the words kept", words.getText().length() > 0);
            click(byDescription("Clear the words"));       // 6.37 (Ali: retyped words were added to the old ones)
            words = (android.widget.EditText) byDescription("The shot in your words");
            assertEquals("cleared", 0, words.getText().length());
        } finally {
            OneShotClaude.fake = null;
        }
    }

    /**
     * 6.37 (Ali, 6.36.0: "Use my location" put You 2.1 km away on another street, and nothing said so): A street says when
     * where you stand and the far end are on two streets, on Where you stand and on When.
     */
    @Test public void aStreetSaysYouAreOffIt() throws Exception {
        open(prefs().putString("you_lat", "" + YOU_LAT).putString("you_lon", "" + YOU_LON)
                .putString("subject_lat", "" + SUB_LAT).putString("subject_lon", "" + SUB_LON).putString("flow", "1,0,1"));
        click(describedFrom("Continue"));
        assertNull(walk(root(), "You are on Whitehall", true, false));
        act.setRoad(new org.osmdroid.util.GeoPoint(SUB_LAT, SUB_LON), "Bridge Street");
        act.setRoad(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON), "Whitehall Place");
        java.lang.reflect.Method b = MainActivity.class.getDeclaredMethod("buildSheet");
        b.setAccessible(true);
        b.invoke(act);
        idle();
        assertNotNull("Where you stand says it", walk(root(), "You are on Whitehall Place, not Bridge Street", true, false));
        shot("21b-street-off-it");
        click(find("Next"));
        assertNotNull("When says it too", walk(root(), "You are on Whitehall Place", true, false));
        act.setRoad(new org.osmdroid.util.GeoPoint(YOU_LAT, YOU_LON), "Bridge St");
        b.invoke(act);
        idle();
        assertNull("the same street, said another way", walk(root(), "You are on Whitehall", true, false));
    }

    // ---- helpers ----

    private void back() {
        act.onBackPressed();
        idle();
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

    private void click(View v) {
        assertNotNull(v);
        v.performClick();
        idle();
    }

    private View root() { return act.getWindow().getDecorView(); }

    private void waitFor(String text) throws InterruptedException {
        for (int i = 0; i < 600 && findOrNull(text) == null; i++) {
            Thread.sleep(50);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
        }
        assertNotNull("never showed: " + text, findOrNull(text));
    }

    private void waitForPrefix(String text) throws InterruptedException {
        for (int i = 0; i < 600 && walk(root(), text, true, false) == null; i++) {
            Thread.sleep(50);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
        }
        assertNotNull("never showed: " + text, walk(root(), text, true, false));
    }

    private View find(String text) {
        View v = findOrNull(text);
        assertNotNull("not on screen: " + text, v);
        return v;
    }

    private View findOrNull(String text) { return walk(root(), text, false, false); }

    /** A key's name that is on screen (not hidden). */
    private View findShown(String text) {
        View v = findOrNull(text);
        return v != null && v.isShown() ? v : null;
    }

    private View byDescription(String d) {
        View v = walk(root(), d, false, true);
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

    private View descriptionEndsWith(String end) { return endsWith(root(), end); }

    private static View endsWith(View v, String end) {
        if (v.getVisibility() != View.VISIBLE) return null;
        CharSequence d = v.getContentDescription();
        if (d != null && d.toString().endsWith(end)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = endsWith(g.getChildAt(i), end);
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

    private void shot(String name) throws Exception {
        Reveal.finishAll();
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

    /** 6.0: Line up a street and Build the shot are branches of Plan one shot; a test starts them directly. */
    private void startTool(int tool) {
        act.startTool(tool);
        idle();
    }
}
