package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;

/**
 * 6.40: "Shoot it, share it, and see it come back", pressed through against a server on this computer: one that answers
 * as 0.11 does, and one of 0.10 that knows none of the new things. Pictures land in app/build/screens/ (s-...).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PeopleStoryTest {
    private MainActivity act;
    private StubServer srv;

    @Before public void setUp() throws Exception {
        Heights.enabled = false;
        Landmarks.enabled = false;
        Weather.enabled = false;
        MainActivity.thumbsOnline = false;
        Ground.enabled = false;
        Buildings.enabled = false;
        GeoMap.libreAllowed = false;
        srv = new StubServer();
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences.Editor e = prefs().edit().clear().putBoolean("tutorial_done", true).putString("social_base", srv.url())
                .putString("cam_lat", "51.502").putString("cam_lon", "-0.122").putString("cam_zoom", "15");
        for (String g : "line build find choose map now shot frame trip one describe stand".split(" ")) e.putBoolean("guide_" + g, true);
        e.commit();
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        // nothing here asks the real network: the app must read as offline to everything but the practice server
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
        shadowOf(cm).setActiveNetworkInfo(null);
    }

    @After public void tearDown() { srv.stop(); }

    // ---- group 1: pages over pages, the last answer first, photos that follow ----

    @Test public void theAuthorOfAnOpenGuideOpensOverIt() throws Exception {
        signIn();
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 0));
        srv.on("GET /api/people/omar", 200, "{\"handle\":\"omar\",\"name\":\"Omar\",\"bio\":\"Sunsets\",\"stats\":{\"guides\":1,"
                + "\"followers\":2,\"following\":1,\"likes\":12},\"relation\":{\"self\":false}}")
                .on("GET /api/people/omar/guides", 200, "[]");
        open();
        click(byDescription("People"));
        waitForDescription("Open the guide Khobar at sunset");
        click(byDescription("Open the guide Khobar at sunset"));
        waitFor("Two evenings on the corniche.");
        click(byDescription("Open Omar's page"));                 // did nothing until 6.40
        waitFor("@omar");
        assertNull(findOrNull("Two evenings on the corniche."));
        act.onBackPressed();
        idle();
        waitFor("Two evenings on the corniche.");                  // the guide again, not the feed
        act.onBackPressed();
        idle();
        waitForDescription("Open the guide Khobar at sunset");
    }

    @Test public void theLastFeedShowsWithNoNetworkAndTryAgainAsks() throws Exception {
        signIn();
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 0));
        open();
        click(byDescription("People"));
        waitForDescription("Open the guide Khobar at sunset");
        Social.setBase(act, "http://127.0.0.1:9");                 // the network goes
        act.onBackPressed();
        idle();
        click(byDescription("People"));
        waitForDescription("Open the guide Khobar at sunset");     // at once, from the phone
        waitForPrefix("Not updated: needs a network");
        click(byDescription("Your profile, your friends and your gear"));
        waitFor("No network");                                     // never asked before: a page that says so
        shot("s01-no-network");
        srv.on("GET /api/me", 200, "{\"name\":\"Sara\",\"handle\":\"sara\",\"bio\":\"Light in the Gulf\"}");
        Social.setBase(act, srv.url());
        click(find("Try again"));
        waitFor("Light in the Gulf");
    }

    @Test public void aPhotoTakenOffComesOffTheGuide() throws Exception {
        signIn();
        Trip.Line l = new Trip.Line("s1", "Water tower", 26.30, 50.20, 26.31, 50.21, 0);
        l.timeMs = System.currentTimeMillis() - 86_400_000L;
        l.city = "Al Khobar";
        Context c = RuntimeEnvironment.getApplication();
        Trip.saveLines(c, java.util.Collections.singletonList(l));
        photo(c, "s1", 0xFF884422);
        photo(c, "s1", 0xFF224488);
        srv.on("GET /api/me/saved", 404, "{}");
        Social.queue(c, "s1", "put", Social.LISTED);
        String id = guideId(c, "s1");
        acceptGuide(id, 2);
        sync(c);
        assertTrue(srv.saw("PUT /api/guides/" + id + "/photos/2"));
        assertFalse(srv.saw("DELETE /api/guides/" + id + "/photos/2"));
        Photos.remove(Photos.list(c, "s1").get(0));
        Social.queue(c, "s1", "put", Social.LISTED);
        sync(c);
        assertTrue("the second one came down", srv.saw("DELETE /api/guides/" + id + "/photos/2"));
        // a photo kept on the phone does not go up
        photo(c, "s1", 0xFF228844);
        Social.keepPrivate(c, Photos.list(c, "s1").get(0), true);
        assertEquals(1, Social.sharedPhotos(c, "s1").size());
    }

    @Test public void aNewAccountsGuideSaysWhenOthersSeeIt() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        prefs().edit().putLong("social_since", System.currentTimeMillis() / 1000L).commit();
        Trip.Line l = new Trip.Line("s1", "Water tower", 26.30, 50.20, 26.31, 50.21, 0);
        l.timeMs = System.currentTimeMillis();
        Trip.saveLines(c, java.util.Collections.singletonList(l));
        Social.queue(c, "s1", "put", Social.LISTED);
        String id = guideId(c, "s1");
        acceptGuide(id, 0);
        sync(c);
        assertEquals("Published. Others see it in 10 minutes", Social.status(c, "s1"));
        assertTrue(new JSONObject(bodyOf("PUT /api/guides/" + id)).getBoolean("spot"));
    }

    // ---- the parts ----

    static final double LAT = 26.31, LON = 50.21;

    static String code(String id, String name, boolean moon, long timeMs, double lat, double lon) {
        Trip.Line l = new Trip.Line(id, name, lat - 0.01, lon - 0.01, lat, lon, 0);
        l.subjectName = name;
        l.moon = moon;
        l.timeMs = timeMs;
        l.height = 90;
        l.kind = 4;
        return ShotLink.encode(l);
    }

    static JSONObject guide(String id, String title, String author, int photos) throws Exception {
        String name = author.substring(0, 1).toUpperCase() + author.substring(1);
        return new JSONObject().put("id", id).put("title", title).put("city", "Al Khobar").put("author", name).put("authorHandle", author)
                .put("level", "public").put("likes", 12).put("liked", false).put("month", 12).put("year", 2026).put("comments", 2)
                .put("updated", System.currentTimeMillis() / 1000L - 7200).put("photos", photos)
                .put("summary", "Two evenings on the corniche.").put("url", "https://sunwhere.fly.dev/g/" + id)
                .put("shots", new JSONArray().put(new JSONObject().put("name", "Water tower")
                        .put("code", code("a", "Water tower", false, 1_795_000_000_000L, LAT, LON)).put("photo", photos > 0 ? 1 : 0)));
    }

    private void feeds(JSONObject... guides) {
        JSONArray a = new JSONArray();
        for (JSONObject g : guides) a.put(g);
        srv.on("GET /api/feed", 200, a.toString()).on("GET /api/explore", 200, a.toString())
                .on("GET /api/cities", 200, "[{\"slug\":\"al-khobar\",\"name\":\"Al Khobar\",\"guides\":4}]")
                .on("GET /api/me/activity", 200, "{\"unread\":0,\"items\":[]}")
                .on("GET /api/me/saved", 404, "{}")
                .on("GET /api/me/network", 200, "{\"followers\":[],\"following\":[],\"friends\":[],\"requests_in\":[],\"requests_out\":[],\"blocked\":[]}");
        for (JSONObject g : guides) {
            srv.on("GET /api/guides/" + g.optString("id"), 200, g.toString())
                    .on("GET /api/guides/" + g.optString("id") + "/comments", 200, "[]");
            for (int n = 1; n <= g.optInt("photos"); n++) srv.onBytes("GET /g/" + g.optString("id") + "/photo/" + n + ".jpg", picture(n * 77));
        }
    }

    /** A picture that looks like one: a sky, a sun and a tower. */
    static byte[] picture(int seed) {
        Bitmap b = Bitmap.createBitmap(900, 1125, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        android.graphics.Paint q = new android.graphics.Paint(1);
        q.setShader(new android.graphics.LinearGradient(0, 0, 0, 1125, 0xFF27406B + seed, 0xFFF2A65A, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, 900, 1125, q);
        q.setShader(null);
        q.setColor(0xFFFFE2A8);
        cv.drawCircle(450, 720, 70, q);
        q.setColor(0xFF1B1A22);
        cv.drawRect(400 + seed % 60, 520, 500 + seed % 60, 1125, q);
        cv.drawRect(0, 980, 900, 1125, q);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, o);
        return o.toByteArray();
    }

    static void photo(Context c, String shot, int seed) throws Exception {
        File f = new File(c.getCacheDir(), "in-" + seed + ".jpg");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(picture(seed & 0xFF));
        }
        assertNotNull(Photos.add(c, shot, android.net.Uri.fromFile(f)));
    }

    /** The id the phone gives the shot's guide (kept, so it is the same each time). */
    static String guideId(Context c, String shot) {
        return Social.guideId(c, shot);
    }

    private void acceptGuide(String id, int photos) {
        srv.on("PUT /api/guides/" + id, 200, "{\"id\":\"" + id + "\",\"url\":\"https://sunwhere.fly.dev/g/" + id + "\"}")
                .on("PUT /api/guides/" + id + "/card", 204, "").on("GET /api/guides/" + id, 200, "{\"id\":\"" + id + "\",\"photos\":" + photos + "}");
        for (int n = 1; n <= 20; n++) srv.on("PUT /api/guides/" + id + "/photos/" + n, 204, "").on("DELETE /api/guides/" + id + "/photos/" + n, 204, "");
    }

    /** Everything waiting goes up (a save may have started a pass of its own on another thread). */
    private void sync(Context c) throws InterruptedException {
        Social.syncNow(c);
        for (int i = 0; i < 100 && !"[]".equals(prefs().getString("social_outbox", "[]")); i++) Thread.sleep(50);
        assertEquals("[]", prefs().getString("social_outbox", "[]"));
    }

    private String bodyOf(String route) {
        synchronized (srv.seen) {
            int i = srv.seen.lastIndexOf(route);
            assertTrue("never asked: " + route + " in " + srv.seen, i >= 0);
            return srv.bodies.get(i);
        }
    }

    private void signIn() {
        prefs().edit().putString("social_token", "tok-tok-tok-tok-tok-tok").putString("social_name", "Sara").putString("social_handle", "sara").commit();
    }

    private void open() {
        act = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
    }

    private void night() { prefs().edit().putInt("theme", 2).commit(); }

    private static SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication().getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
    }

    private static void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private View root() { return act.getWindow().getDecorView(); }

    private void click(View v) {
        v.performClick();
        idle();
    }

    private interface Is { boolean it(View v); }

    private static View walk(View v, Is is) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (is.it(v)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = walk(g.getChildAt(i), is);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static String words(View v) { return v instanceof TextView ? ((TextView) v).getText().toString().replace('\u00a0', ' ') : ""; }

    private static String said(View v) { return v.getContentDescription() == null ? "" : v.getContentDescription().toString().replace('\u00a0', ' '); }

    private View findOrNull(String t) { return walk(root(), v -> words(v).equals(t)); }

    private View find(String t) {
        View v = findOrNull(t);
        assertNotNull("not on screen: " + t, v);
        return v;
    }

    private View described(String d) { return walk(root(), v -> said(v).equals(d)); }

    private View byDescription(String d) {
        View v = described(d);
        assertNotNull("no view described as: " + d, v);
        return v;
    }

    private EditText field(String hint) {
        return (EditText) walk(root(), v -> v instanceof EditText && ((EditText) v).getHint() != null && ((EditText) v).getHint().toString().startsWith(hint));
    }

    private void waitUntil(String what, java.util.function.BooleanSupplier ok) throws InterruptedException {
        for (int i = 0; i < 300 && !ok.getAsBoolean(); i++) {
            Thread.sleep(50);
            idle();
        }
        assertTrue(what, ok.getAsBoolean());
    }

    private void waitFor(String t) throws InterruptedException { waitUntil("never showed: " + t, () -> findOrNull(t) != null); }

    private void waitForPrefix(String t) throws InterruptedException {
        waitUntil("never showed: " + t, () -> walk(root(), v -> words(v).contains(t)) != null);
    }

    private void waitForDescription(String d) throws InterruptedException { waitUntil("never showed: " + d, () -> described(d) != null); }

    private void scroll(int px) {
        View s = walk(root(), v -> v instanceof PeopleScreen);
        ((ViewGroup) s).getChildAt(0).scrollTo(0, px);
        idle();
    }

    private void shot(String name) throws Exception {
        Reveal.finishAll();
        idle();
        View r = root();
        r.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        r.layout(0, 0, 1080, 2340);
        idle();
        Bitmap b = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888);
        r.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
