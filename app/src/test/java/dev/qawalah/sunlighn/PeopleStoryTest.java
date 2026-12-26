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
        Terrain.enabled = false;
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

    // ---- links (6.41): a short address with its own preview, there and back ----

    private static Trip.Line benShot() {
        Trip.Line l = new Trip.Line("s1", "Big Ben", 51.5034, -0.1205, 51.50073, -0.12463, 0);
        l.timeMs = System.currentTimeMillis() + 3 * 86_400_000L;
        l.subjectName = "Big Ben";
        l.kind = 4;
        l.height = 96;
        l.city = "London";
        return l;
    }

    private String sharedWords() throws Exception {
        for (int i = 0; i < 100; i++) {
            android.content.Intent in = shadowOf(act).getNextStartedActivity();
            if (in != null) {
                android.content.Intent send = in.getParcelableExtra(android.content.Intent.EXTRA_INTENT);
                return (send == null ? in : send).getStringExtra(android.content.Intent.EXTRA_TEXT);
            }
            Thread.sleep(50);
            idle();
        }
        throw new AssertionError("nothing was shared");
    }

    @Test public void aShotIsSentAsAShortLinkAndALongOneWithNoServer() throws Exception {
        srv.on("POST /api/links", 201, "{\"id\":\"k3Xr9TqB\",\"url\":\"https://sunwhere.fly.dev/s/k3Xr9TqB\"}");
        Trip.addShot(RuntimeEnvironment.getApplication(), benShot());
        open();
        click(byDescription("Saved"));
        waitFor("Big Ben");
        click(byDescription("Open Big Ben"));
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        click(walk(root(), v -> said(v).startsWith("Send to someone")));
        String words = sharedWords();
        assertTrue(words, words.contains("Big Ben\n"));
        assertTrue(words, words.endsWith("\nhttps://sunwhere.fly.dev/s/k3Xr9TqB"));
        assertTrue(words, words.length() < 140);
        assertEquals("Big Ben", new org.json.JSONObject(bodyOf("POST /api/links")).getString("title"));
        srv.on("POST /api/links", 404, "{}");                          // an older server
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        click(walk(root(), v -> said(v).startsWith("Send to someone")));
        assertTrue(sharedWords().contains("\nhttps://sunwhere.fly.dev/s/?d="));
    }

    @Test public void aWholeTripGoesInOneLinkUnderItsOwnName() throws Exception {
        srv.on("POST /api/links", 201, "{\"id\":\"trip2222\",\"url\":\"https://sunwhere.fly.dev/s/trip2222\"}");
        open();
        act.sendTrip(java.util.Arrays.asList(benShot(), benShot()), "London: a weekend", "Dec 26 to 27");
        assertEquals("London: a weekend: 2 shots, Dec 26 to 27\nhttps://sunwhere.fly.dev/s/trip2222", sharedWords());
        org.json.JSONObject sent = new org.json.JSONObject(bodyOf("POST /api/links"));
        assertEquals("London: a weekend", sent.getString("title"));
        assertEquals(2, sent.getJSONArray("shots").length());
    }

    @Test public void aShortLinkOpensTheShotAndATripIsOffered() throws Exception {
        Trip.Line a = benShot(), b = new Trip.Line("s2", "Tokyo Tower", 35.6610, 139.7490, 35.6586, 139.7454, 0);
        b.timeMs = a.timeMs + 86_400_000L;
        String one = "{\"name\":\"Big Ben\",\"code\":\"" + ShotLink.encode(a) + "\"}", two = "{\"name\":\"Tokyo Tower\",\"code\":\"" + ShotLink.encode(b) + "\",\"zone\":\"Asia/Tokyo\"}";
        srv.on("GET /api/links/k3Xr9TqB", 200, "{\"title\":\"Big Ben\",\"shots\":[" + one + "]}")
                .on("GET /api/links/trip2222", 200, "{\"title\":\"London weekend\",\"shots\":[" + one + "," + two + "]}")
                .on("GET /api/links/gone2222", 404, "{}");
        org.robolectric.android.controller.ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
        ctl.newIntent(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://sunwhere.fly.dev/s/k3Xr9TqB")));
        waitFor("Save");
        shot("s80-link-shot");
        assertEquals("seen before it is saved", 0, Trip.loadLines(act).size());
        ctl.newIntent(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("sunwhere://link?id=gone2222")));
        waitForPrefix("That link does not hold a shot");
        ctl.newIntent(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("sunwhere://link?id=trip2222")));
        android.app.Dialog d = null;
        for (int i = 0; i < 100 && (d = org.robolectric.shadows.ShadowDialog.getLatestDialog()) == null; i++) { Thread.sleep(50); idle(); }
        ((android.app.AlertDialog) d).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        waitForPrefix("Saved 2 shots to a new trip");
        assertEquals(2, Trip.loadLines(act).size());
        assertEquals("6.41.1: in the place's time, as the chat says it", "Asia/Tokyo", Zones.of(act, 35.6586, 139.7454).getID());
    }

    /** 6.41.1: two shots of one landmark say which is which. */
    @Test public void twoShotsOfOneNameAreToldApart() throws Exception {
        Trip.Line moon = new Trip.Line("s2", "Big Ben", 51.5034, -0.1205, 51.50073, -0.12463, 0);
        moon.timeMs = benShot().timeMs + 3_600_000L;
        moon.moon = true;
        Trip.addShot(RuntimeEnvironment.getApplication(), benShot());
        Trip.addShot(RuntimeEnvironment.getApplication(), moon);
        open();
        click(byDescription("Saved"));
        waitForDescription("Open Big Ben, moon");
        assertNull(described("Open Big Ben"));
    }

    /** Share as a picture: seen before it is sent, as a post and as a story. */
    @Test public void thePictureIsSeenBeforeItIsShared() throws Exception {
        Trip.addShot(RuntimeEnvironment.getApplication(), benShot());
        open();
        click(byDescription("Saved"));
        waitFor("Big Ben");
        click(byDescription("Open Big Ben"));
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        click(walk(root(), v -> said(v).startsWith("Share as a picture")));
        waitForDescription("The picture that will be shared");
        for (int i = 0; i < 40; i++) { Thread.sleep(50); idle(); }
        shot("s81-card-post");
        click(walk(root(), v -> v.isClickable() && (words(v).equals("Story") || said(v).startsWith("Story"))));
        for (int i = 0; i < 40; i++) { Thread.sleep(50); idle(); }
        shot("s82-card-story");
        act.onBackPressed();
        idle();
        assertFalse(OverPage.isOpen(act));
    }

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
        waitForPrefix("No network. This is what you saw last time.");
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
        assertEquals("Published. Others see it in about 10 minutes.", Social.status(c, "s1"));
        assertTrue(new JSONObject(bodyOf("PUT /api/guides/" + id)).getBoolean("spot"));
    }

    // ---- group 2: the publish page ----

    private boolean asked(String path) {
        for (String s : srv.seen) if (s.contains(path)) return true;
        return false;
    }

    private Trip.Line mine(Context c, long timeMs) {
        Trip.Line l = new Trip.Line("s1", "Water tower", LAT - 0.004, LON - 0.004, LAT, LON, 0);
        l.subjectName = "Water tower";
        l.timeMs = timeMs;
        l.city = "Al Khobar";
        l.height = 90;
        l.kind = 4;
        l.tool = Flow.FIND;
        Trip.saveLines(c, new java.util.ArrayList<>(java.util.Collections.singletonList(l)));
        return l;
    }

    private void openMine() {
        click(byDescription("Saved"));
        View v = walk(root(), x -> said(x).startsWith("Open Water tower") || said(x).startsWith("Water tower"));
        assertNotNull("the shot's row", v);
        click(v);
    }

    /** Signed out, a shot with a photo: the account is made on the publish page, the guide goes up with the words, the spot said. */
    @Test public void publishMakesTheAccountInPlace() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        mine(c, System.currentTimeMillis() - 3 * 3600_000L);
        photo(c, "s1", 0xFF884422);
        String id = guideId(c, "s1");
        feeds(guide(id, "Water tower", "sara", 1));
        acceptGuide(id, 1);
        srv.on("POST /api/accounts", 201, "{\"token\":\"tok-tok-tok-tok-tok-tok\",\"name\":\"Sara\",\"handle\":\"sara\"}")
                .on("GET /api/handles/sara", 200, "{\"handle\":\"sara\",\"free\":true}");
        srv.on("GET /api/guides/" + id, 200, guide(id, "Water tower", "sara", 1).put("held", true).toString());
        open();
        openMine();
        shot("s02-your-shot-with-a-photo");
        click(byDescription("Publish this shot with your photo"));
        waitFor("Say something about it");
        shot("s03-publish-signed-out");
        field("Where to park").setText("Park by the old pier. 200 mm.");
        act.onBackPressed();                                            // Back loses nothing
        idle();
        assertFalse(OverPage.isOpen(act));
        click(byDescription("Publish this shot with your photo"));
        assertEquals("Park by the old pier. 200 mm.", field("Where to park").getText().toString());
        click(find("Make an account and publish"));
        waitForPrefix("A name is 2 to 30");
        field("Your name").setText("Sara");
        field("Choose a password").setText("golden-hour");
        click(find("Make an account and publish"));
        waitFor("Published");
        waitFor("Others see it in about 10 minutes.");
        shot("s04-published");
        JSONObject sent = new JSONObject(bodyOf("PUT /api/guides/" + id));
        assertEquals("Park by the old pier. 200 mm.", sent.getString("summary"));
        assertTrue(sent.getBoolean("spot"));
        assertEquals("public", sent.getString("level"));
        assertTrue(srv.saw("PUT /api/guides/" + id + "/photos/1"));
        assertNotNull(findOrNull("Get a notification when someone likes or comments?"));
        click(find("Not now"));
        click(find("See it"));
        waitFor("Two evenings on the corniche.");
        assertFalse(OverPage.isOpen(act));
    }

    /** A trip is one guide: its shots' photos numbered, its own words, and gone photos taken down. */
    @Test public void aTripIsPublishedWithItsWords() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        long now = System.currentTimeMillis();
        Trip.TripDef t = Trip.addTrip(c, "Khobar weekend", now - 86_400_000L, 3);
        java.util.List<Trip.Line> two = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Trip.Line l = new Trip.Line("t" + i, "Tower " + i, LAT - 0.004, LON - 0.004, LAT + i * 0.01, LON, 0);
            l.timeMs = now + i * 3600_000L;
            l.city = "Al Khobar";
            l.trip = t.id;
            two.add(l);
        }
        Trip.saveLines(c, two);
        photo(c, "t0", 0xFF884422);
        photo(c, "t1", 0xFF224488);
        feeds();
        String key = Social.tripKey(t.id), id = guideId(c, key);
        acceptGuide(id, 2);
        open();
        PublishSheet.trip(act, new Ui.Palette(act), t, two, "Dec 20 to 22", null);
        idle();
        shot("s06-publish-trip");
        assertNotNull(findOrNull("2 photos"));
        act.onBackPressed();
        idle();
        Social.publishTrip(c, t.id, t.name, "Dec 20 to 22", two, Social.LISTED, "Two evenings by the sea.", null);
        sync(c);
        JSONObject sent = new JSONObject(bodyOf("PUT /api/guides/" + id));
        assertEquals("Two evenings by the sea.", sent.getString("summary"));
        assertEquals(2, sent.getJSONArray("shots").getJSONObject(1).getInt("photo"));
        Photos.removeAll(c, "t1");
        assertTrue(Social.inGuide(c, "t1"));                       // its trip's guide follows too
        Social.photosChanged(c, "t1", null);
        sync(c);
        assertTrue(srv.saw("DELETE /api/guides/" + id + "/photos/2"));
        assertEquals("Two evenings by the sea.", new JSONObject(bodyOf("PUT /api/guides/" + id)).getString("summary"));
    }

    @Test public void publishPageSignedInByNight() throws Exception {
        signIn();
        night();
        Context c = RuntimeEnvironment.getApplication();
        mine(c, System.currentTimeMillis() - 3 * 3600_000L);
        feeds();
        String id = guideId(c, "s1");
        acceptGuide(id, 0);
        open();
        openMine();
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        click(walk(root(), v -> said(v).startsWith("Publish online")));
        waitFor("Add your photo");
        shot("s05-publish-no-photo-night");
        click(find("Publish"));
        waitFor("Published");
        waitFor("It is in Al Khobar's guides.");
    }

    // ---- group 3: Explore for everyone, near you, people to follow ----

    /** A signed-out visitor reads Explore; the like asks for the account over the post, and then the like happens. */
    @Test public void signedOutTheLikeMakesTheAccountAndHappens() throws Exception {
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 1), guide("guide-0002", "Dhahran mosque", "dina", 0));
        srv.on("POST /api/accounts", 201, "{\"token\":\"tok-tok-tok-tok-tok-tok\",\"name\":\"Sara\",\"handle\":\"sara\"}")
                .on("GET /api/handles/sara", 200, "{\"handle\":\"sara\",\"free\":true}")
                .on("POST /api/guides/guide-0001/like", 200, "{\"likes\":13,\"liked\":true}");
        prefs().edit().putBoolean("people_explore", true).commit();
        open();
        click(byDescription("People"));
        waitForDescription("Open the guide Khobar at sunset");
        waitFor("See guides near you");
        waitForDescription("Follow @omar");
        shot("s10-explore-signed-out");
        click(byDescription("Like the guide Khobar at sunset, 12 likes"));
        waitFor("Make an account to like it");
        shot("s11-account-to-like");
        field("Your name").setText("Sara");
        field("Choose a password").setText("golden-hour");
        click(find("Make my account"));
        waitUntil("no like", () -> srv.saw("POST /api/guides/guide-0001/like"));
        waitForDescription("Unlike the guide Khobar at sunset, 13 likes");
        assertFalse(OverPage.isOpen(act));
    }

    /** A new account's Following: people to follow (from a server that suggests nobody: who made the newest guides). */
    @Test public void aQuietFeedStartsWithPeople() throws Exception {
        signIn();
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 1), guide("guide-0003", "Causeway", "omar", 1), guide("guide-0002", "Dhahran mosque", "dina", 0),
                guide("guide-0009", "Mine", "sara", 0));
        srv.on("GET /api/feed", 200, "[]").on("POST /api/people/omar/follow", 204, "");
        open();
        click(byDescription("People"));
        waitFor("Follow a few people to start");
        waitFor("2 guides · Al Khobar");
        waitFor("Newest from everyone");
        assertNull("your own guide is not news", described("Open the guide Mine"));
        shot("s12-quiet-feed");
        click(byDescription("Follow @omar"));
        waitUntil("no follow", () -> srv.saw("POST /api/people/omar/follow"));
        assertNotNull(described("You follow @omar. Tap to unfollow"));
    }

    @Test public void suggestedPeopleFromTheNewServer() throws Exception {
        signIn();
        night();
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 1));
        srv.on("GET /api/feed", 200, "[]").on("GET /api/people/suggested", 200, "[{\"handle\":\"dina\",\"name\":\"Dina\",\"guides\":3,"
                + "\"city\":\"London\",\"why\":\"followed by Omar\",\"photos\":[{\"guide\":\"guide-0001\",\"n\":1}]}]");
        open();
        click(byDescription("People"));
        waitFor("Followed by Omar");
        shot("s13-suggested-night");
    }

    /** Explore opens on the guides near you, each with its distance and the day its light is back; a coming trip's come first. */
    @Test public void exploreOpensNearYou() throws Exception {
        signIn();
        at(LAT + 0.1, LON);
        JSONObject far = guide("guide-0002", "Eiffel Tower", "dina", 0);
        far.getJSONArray("shots").getJSONObject(0).put("code", code("b", "Eiffel Tower", false, 1_795_000_000_000L, 48.8584, 2.2945));
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 1), far);
        srv.on("GET /api/places", 200, "[{\"id\":\"guide-0002\",\"lat\":48.86,\"lon\":2.29},{\"id\":\"guide-0001\",\"lat\":26.31,\"lon\":50.21}]");
        prefs().edit().putBoolean("people_explore", true).commit();
        open();
        click(byDescription("People"));
        waitFor("Near you");
        assertNotNull(walk(root(), v -> words(v).equals("11 km from you")));
        shot("s14-explore-near-you");
        for (String s : srv.seen) assertFalse("where you are is never sent: " + s, s.contains("26.4"));
        long now = System.currentTimeMillis();
        Trip.TripDef t = Trip.addTrip(act, "Paris, Jan 1 to 3", now + 5 * 86_400_000L, 3);
        Trip.Line l = new Trip.Line("p1", "Louvre", 48.861, 2.33, 48.8606, 2.3376, 0);
        l.timeMs = now + 6 * 86_400_000L;
        l.trip = t.id;
        Trip.saveLines(act, new java.util.ArrayList<>(java.util.Collections.singletonList(l)));
        click(byDescription("Saved"));
        click(byDescription("People"));
        waitFor("On your trip");
        shot("s15-explore-on-your-trip");
    }

    /** Nobody has a guide near you: three landmarks from Wikipedia, each opening Where to stand; Back is People again. */
    @Test public void beTheFirstNearYou() throws Exception {
        signIn();
        at(LAT, LON);
        String was = NearLight.wiki;
        NearLight.wiki = srv.url();
        try {
            feeds();
            srv.on("GET /w/api.php", 200, WIKI).on("GET /api/places", 200, "[]");
            prefs().edit().putBoolean("people_explore", true).putBoolean("find_fixed", true).putString("subject_hfrom", MainActivity.H_YOU)
                    .putFloat("find_dmin", 900).putFloat("find_dmax", 1000).commit();
            open();
            click(byDescription("People"));
            waitFor("Be the first near you");
            assertNotNull(findOrNull("Water Tower"));
            assertNull("a district is not a subject", findOrNull("Al Ulaya"));
            shot("s16-first-near-you");
            click(walk(root(), v -> said(v).startsWith("Water Tower, ")));
            waitForPrefix("Distance");
            shot("s17-first-where-to-stand");
            assertFalse("nothing of the last shot's choices", prefs().getBoolean("find_fixed", true));
            assertFalse(MainActivity.H_YOU.equals(prefs().getString("subject_hfrom", "")));
            act.onBackPressed();
            idle();
            for (int i = 0; i < 4 && findOrNull("Be the first near you") == null; i++) { act.onBackPressed(); idle(); }
            assertNotNull("Back is People, as it was", findOrNull("Be the first near you"));
        } finally {
            NearLight.wiki = was;
        }
    }

    static final String WIKI = "{\"query\":{\"pages\":["
            + "{\"index\":1,\"title\":\"Water Tower\",\"coordinates\":[{\"lat\":26.3155,\"lon\":50.2222}],\"description\":\"Tower in Al Khobar, Saudi Arabia\"},"
            + "{\"index\":2,\"title\":\"Al Ulaya\",\"coordinates\":[{\"lat\":26.311,\"lon\":50.215}],\"description\":\"District in Al Khobar, Saudi Arabia\"},"
            + "{\"index\":3,\"title\":\"Corniche Mosque\",\"coordinates\":[{\"lat\":26.29,\"lon\":50.22}],\"description\":\"Mosque in Al Khobar, Saudi Arabia\"}]}}";

    @Test public void theNearestGuidesAndTheUnclaimedLandmarks() throws Exception {
        JSONArray places = new JSONArray("[{\"id\":\"a\",\"lat\":26.32,\"lon\":50.22},{\"id\":\"b\",\"lat\":26.0,\"lon\":50.2},{\"id\":\"c\",\"lat\":48.8,\"lon\":2.3}]");
        java.util.List<Object[]> near = NearLight.nearest(places, LAT, LON, 100_000, 8);
        assertEquals(2, near.size());
        assertEquals("a", ((JSONObject) near.get(0)[0]).getString("id"));
        long now = 1_795_000_000_000L;
        java.util.List<NearLight.Tile> t = NearLight.unclaimed(Places.parseWiki(WIKI), places, new double[]{LAT, LON}, now);
        assertEquals("the tower has a guide beside it already", 1, t.size());
        assertEquals("Corniche Mosque", t.get(0).name);
        assertTrue(t.get(0).next.timeMs > now && t.get(0).next.timeMs < now + 2 * 86_400_000L);
        double alt = Astro.sun(t.get(0).next.timeMs, t.get(0).next.youLat, t.get(0).next.youLon)[1];
        assertEquals(5, alt, 0.6);
    }

    // ---- group 4: after the shoot, and what is new in People ----

    private static long at(int dayFrom, int hour, int minute) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.set(2026, java.util.Calendar.DECEMBER, 10 + dayFrom, hour, minute, 0);
        k.set(java.util.Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    private static Trip.Line line(String id, long ms) {
        Trip.Line l = new Trip.Line(id, id, LAT - 0.004, LON - 0.004, LAT, LON, 0);
        l.timeMs = ms;
        return l;
    }

    @Test public void theQuestionComesTwoHoursLaterOrTheNextMorning() {
        java.util.List<Trip.Line> two = java.util.Arrays.asList(line("a", at(0, 7, 0)), line("b", at(0, 17, 0)));
        AfterShoot.Ask a = AfterShoot.next(two, 0, false, at(0, 6, 0));
        assertEquals("both of the day at once, after the last", 2, a.shots.size());
        assertEquals(at(0, 19, 0), a.at);
        java.util.List<Trip.Line> late = java.util.Collections.singletonList(line("a", at(0, 21, 0)));
        assertEquals("late: the next morning", at(1, 9, 30), AfterShoot.next(late, 0, false, at(0, 20, 0)).at);
        assertEquals("a notice was shown today already", at(1, 9, 30), AfterShoot.next(two, 0, true, at(0, 18, 0)).at);
        assertNull("asked once", AfterShoot.next(two, Notes.day(at(0, 7, 0)), false, at(0, 18, 0)));
        assertNull("days ago: let go", AfterShoot.next(two, 0, false, at(4, 12, 0)));
        java.util.List<Trip.Line> days = java.util.Arrays.asList(line("a", at(0, 17, 0)), line("b", at(1, 17, 0)));
        assertEquals("one day at a time", 1, AfterShoot.next(days, 0, false, at(0, 6, 0)).shots.size());
    }

    private android.app.Notification noted(String title) {
        android.app.NotificationManager nm = (android.app.NotificationManager) RuntimeEnvironment.getApplication().getSystemService(Context.NOTIFICATION_SERVICE);
        for (android.app.Notification n : shadowOf(nm).getAllNotifications())
            if (title.equals(String.valueOf(n.extras.getCharSequence("android.title")))) return n;
        return null;
    }

    /** Planned with a reminder, over, no photo: asked once; the tap opens the shot, which asks; the photo leads to Publish. */
    @Test public void howDidItComeOut() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        long now = System.currentTimeMillis();
        long noon = at(0, 12, 0);
        Trip.Line l = mine(c, noon - 3 * 3600_000L);
        feeds();
        AfterShoot.fire(c, noon);
        assertNull("no reminder and no trip: not asked", noted("How did Water tower come out?"));
        AfterShoot.reminded(c, l.id, true);
        prefs().edit().putBoolean("after_on", false).commit();
        AfterShoot.fire(c, noon);
        assertNull("switched off", noted("How did Water tower come out?"));
        prefs().edit().putBoolean("after_on", true).commit();
        AfterShoot.fire(c, noon);
        android.app.Notification n = noted("How did Water tower come out?");
        assertNotNull(n);
        mine(c, now - 3 * 3600_000L);
        open();
        act.onNewIntent(shadowOf(n.contentIntent).getSavedIntent());
        idle();
        waitFor("How did it come out?");
        assertNotNull(findOrNull("Add your photo"));
        shot("s20-how-did-it-come-out");
        click(find("It didn't work out"));
        assertNull(findOrNull("How did it come out?"));
        assertNotNull(findOrNull("Open the viewfinder"));
        assertFalse(AfterShoot.asks(c, l, now));
        prefs().edit().remove("after_done").commit();
    }

    @Test public void whatIsNewInPeopleIsToldOnce() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        feeds();
        long s = System.currentTimeMillis() / 1000L;
        String two = "{\"unread\":2,\"items\":[{\"kind\":\"comment\",\"created\":" + s + ",\"seen\":false,\"handle\":\"dina\",\"name\":\"Dina\",\"guide\":\"guide-0001\",\"title\":\"Khobar at sunset\"},"
                + "{\"kind\":\"like\",\"created\":" + (s - 50) + ",\"seen\":false,\"handle\":\"omar\",\"name\":\"Omar\",\"guide\":\"guide-0001\",\"title\":\"Khobar at sunset\"},"
                + "{\"kind\":\"something_new\",\"created\":" + (s - 60) + ",\"seen\":false,\"name\":\"X\"}]}";
        srv.on("GET /api/me/activity", 200, two);
        PeopleCheck.check(c);
        assertNull("off until you say yes", noted("2 new things in People"));
        prefs().edit().putBoolean("people_notes", true).commit();
        PeopleCheck.check(c);
        android.app.Notification n = noted("2 new things in People");
        assertNotNull(n);
        assertEquals("Dina commented on Khobar at sunset, and 1 more", String.valueOf(n.extras.getCharSequence("android.text")));
        ((android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancelAll();
        PeopleCheck.check(c);
        assertNull("told once", noted("2 new things in People"));
        open();
        act.onNewIntent(shadowOf(n.contentIntent).getSavedIntent());
        idle();
        waitFor("Activity");
        waitForPrefix("Dina commented on Khobar at sunset");
        assertNull("a kind this app does not know is left out", walk(root(), v -> words(v).equals("X.")));
        shot("s21-activity");
        click(byDescription("Settings"));
        find("Ask how it came out");
        find("Tell me about likes and comments");
    }

    // ---- group 5: keep a guide, shoot it too, answer and report ----

    private static JSONObject newer(JSONObject g, int results, String... by) throws Exception {
        return g.put("results", results).put("resultBy", new JSONArray(java.util.Arrays.asList(by))).put("saves", 0).put("saved", false);
    }

    /** The bookmark keeps a guide with no account and no network; Saved has its row; Back is Saved again. */
    @Test public void aGuideIsKeptAndFoundInSaved() throws Exception {
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 1));
        open();
        click(byDescription("People"));
        waitForDescription("Save the guide Khobar at sunset");
        click(byDescription("Save the guide Khobar at sunset"));
        assertNotNull(described("Saved. Remove from your guides: Khobar at sunset"));
        click(byDescription("Saved"));
        shot("s30-saved-guides-row");
        click(byDescription("Guides you saved, 1: open them"));
        waitFor("Guides you saved");
        waitForDescription("Open the guide Khobar at sunset");
        shot("s31-saved-guides");
        click(byDescription("Open the guide Khobar at sunset"));
        waitFor("Plan it as a trip");
        assertNull("an old server keeps no photos of others", findOrNull("I shot this"));
        act.onBackPressed();
        idle();
        waitFor("Guides you saved");
        act.onBackPressed();
        idle();
        assertNotNull("Back is Saved", described("Guides you saved, 1: open them"));
    }

    /** What was kept goes up once there is an account; an old server is not asked again and again. */
    @Test public void whatIsKeptGoesUp() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        feeds();
        GuideSaves.set(c, guide("guide-0001", "Khobar at sunset", "omar", 0), true, false);
        signIn();
        Thread.sleep(200);                                   // (the pass the press started)
        GuideSaves.sync(c, "tok");
        int asked = srv.seen.size();
        GuideSaves.sync(c, "tok");
        assertTrue(srv.saw("POST /api/guides/guide-0001/save"));
        assertEquals("not asked again today", asked, srv.seen.size());
        prefs().edit().putBoolean("server_11", true).remove("guide_saves_no").commit();
        srv.on("POST /api/guides/guide-0001/save", 200, "{\"saves\":1,\"saved\":true}");
        GuideSaves.sync(c, "tok");
        assertEquals("{}", prefs().getString("guide_saves_out", ""));
        assertTrue(GuideSaves.has(c, "guide-0001"));
        assertTrue(GuideSaves.merge(c, new JSONArray().put(guide("guide-0002", "Causeway", "dina", 0))));
        assertEquals(2, GuideSaves.list(c).size());
    }

    @Test public void theLightIsBackTheEveningBefore() throws Exception {
        long from = at(0, 12, 0);
        JSONObject g = guide("guide-0001", "Khobar at sunset", "omar", 0);
        java.util.List<JSONObject> one = java.util.Collections.singletonList(g);
        double[] near = {LAT + 0.1, LON}, far = {51.5, -0.12};
        LightBack.Due d = LightBack.next(one, near, java.util.Collections.emptyList(), from);
        if (d != null) {
            assertEquals(LightBack.eve(d.at), d.at);
            assertEquals("the evening before", LightBack.eve(d.shot.timeMs - 86_400_000L), d.at);
            assertTrue(d.at >= from);
        }
        assertNull("too far away", LightBack.next(one, far, java.util.Collections.emptyList(), from));
        // the guide's own day is 2026-11-18: from that week it is due near by, and on a trip there from anywhere
        long week = 1_795_000_000_000L - 4 * 86_400_000L;
        d = LightBack.next(one, near, java.util.Collections.emptyList(), week);
        assertNotNull(d);
        assertEquals(11_000, d.metres, 400);
        LightBack.Stay trip = new LightBack.Stay(LAT, LON, week, week + 7 * 86_400_000L);
        assertNotNull(LightBack.next(one, far, java.util.Collections.singletonList(trip), week));
    }

    /** I shot this, against the new server: the photo goes up under the guide; others' photos open whole. */
    @Test public void iShotThis() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        JSONObject g = newer(guide("guide-0001", "Khobar at sunset", "omar", 1), 2, "Dina", "Ali");
        feeds(g);
        srv.on("GET /api/guides/guide-0001/results", 200, "[{\"id\":\"res-00001\",\"shot\":1,\"handle\":\"dina\",\"name\":\"Dina\",\"avatar\":0,\"words\":\"Windy, worth it.\","
                + "\"taken\":1795000000,\"created\":1795000100,\"photo\":\"/r/res-00001.jpg\",\"mine\":false,\"canDelete\":false},"
                + "{\"id\":\"res-00002\",\"shot\":1,\"handle\":\"ali\",\"name\":\"Ali\",\"avatar\":0,\"words\":\"\",\"taken\":1795100000,\"created\":1795100100,"
                + "\"photo\":\"/r/res-00002.jpg\",\"mine\":false,\"canDelete\":false}]")
                .onBytes("GET /r/res-00001.jpg", picture(11)).onBytes("GET /r/res-00002.jpg", picture(140))
                .on("POST /api/report", 200, "{\"ok\":true}");
        prefs().edit().putBoolean("people_explore", true).commit();
        open();
        click(byDescription("People"));
        waitFor("Shot by Dina and Ali");
        click(byDescription("Open the guide Khobar at sunset"));
        waitFor("Shot by 2 people");
        find("I shot this");
        shot("s32-guide-keys");
        scroll(900);
        shot("s33-shot-by");
        click(byDescription("Photo by Dina: open it"));
        waitFor("Windy, worth it.");
        shot("s34-their-photo");
        click(find("Report it"));
        click(byDescription("Hurtful or hateful"));
        waitUntil("no report", () -> srv.saw("POST /api/report"));
        waitFor("Shot by Ali");
        assertNull("gone for you at once", described("Photo by Dina: open it"));
        assertTrue(bodyOf("POST /api/report").contains("\"kind\":\"result\""));

        String id = Results.add(c, new java.io.ByteArrayInputStream(picture(60)), "guide-0001", 1, "Clear and cold.");
        srv.on("PUT /api/results/" + id, 200, "{\"id\":\"" + id + "\"}").on("PUT /api/results/" + id + "/photo", 200, "{\"ok\":true}");
        Results.sync(c, "tok");
        assertFalse(Results.waiting(c, id));
        JSONObject sent = new JSONObject(bodyOf("PUT /api/results/" + id));
        assertEquals("guide-0001", sent.getString("guide"));
        assertEquals("Clear and cold.", sent.getString("words"));
        assertTrue(srv.saw("PUT /api/results/" + id + "/photo"));
        click(byDescription("I shot this: add your photo to this guide"));
        waitFor("How was it?");
        shot("s35-i-shot-this");
        act.onBackPressed();
        idle();
        assertFalse(OverPage.isOpen(act));
    }

    /** A comment's ⋯: Reply (one step in), Report, Block; on an old server only what it can do. */
    @Test public void answersAndReportsOfComments() throws Exception {
        signIn();
        night();
        feeds(newer(guide("guide-0001", "Khobar at sunset", "omar", 0), 0));
        String list = "[{\"id\":\"c1\",\"handle\":\"dina\",\"name\":\"Dina\",\"avatar\":0,\"text\":\"Which side of the pier?\",\"created\":1795000000,\"parent\":null},"
                + "{\"id\":\"c2\",\"handle\":\"ali\",\"name\":\"Ali\",\"avatar\":0,\"text\":\"Lovely.\",\"created\":1795000100,\"parent\":null},"
                + "{\"id\":\"c3\",\"handle\":\"omar\",\"name\":\"Omar\",\"avatar\":0,\"text\":\"The north one.\",\"created\":1795000200,\"parent\":\"c1\"}]";
        srv.on("GET /api/guides/guide-0001/comments", 200, list).on("POST /api/guides/guide-0001/comments", 200, list).on("POST /api/report", 200, "{\"ok\":true}");
        java.util.List<JSONObject> order = PeopleScreen.inOrder(new JSONArray(list));
        assertEquals("c3", order.get(1).getString("id"));
        prefs().edit().putBoolean("people_explore", true).commit();
        open();
        click(byDescription("People"));
        waitForDescription("2 comments: open them");
        click(byDescription("2 comments: open them"));
        waitFor("The north one.");
        shot("s36-replies-night");
        click(byDescription("More on Dina's comment"));
        click(byDescription("Reply"));
        waitFor("Replying to @dina");
        field("Your reply").setText("Thank you!");
        shot("s37-replying-night");
        click(byDescription("Send the comment"));
        waitUntil("no reply", () -> srv.saw("POST /api/guides/guide-0001/comments"));
        assertEquals("c1", new JSONObject(bodyOf("POST /api/guides/guide-0001/comments")).getString("parent"));
        waitFor("Lovely.");
        click(byDescription("More on Ali's comment"));
        click(byDescription("Report it"));
        click(byDescription("Spam or an advert"));
        waitUntil("no report", () -> srv.saw("POST /api/report"));
        waitUntil("still there", () -> findOrNull("Lovely.") == null);
    }

    // ---- group 6: profiles that show the work, a search that finds it, links that open here ----

    private void me(String guides) {
        srv.on("GET /api/me", 200, "{\"id\":\"1\",\"name\":\"Sara\",\"handle\":\"sara\",\"bio\":\"\"}")
                .on("GET /api/people/sara", 200, "{\"handle\":\"sara\",\"name\":\"Sara\",\"stats\":{\"guides\":1,\"likes\":4,\"followers\":3,\"following\":1}}")
                .on("GET /api/me/guides", 200, guides);
    }

    @Test public void aProfileShowsItsWorkFirst() throws Exception {
        signIn();
        feeds();
        me("[" + guide("guide-0009", "Pier in winter", "sara", 1) + "]");
        srv.onBytes("GET /g/guide-0009/photo/1.jpg", picture(30)).onBytes("GET /r/res-1.jpg", picture(140))
                .on("GET /api/people/sara/results", 200, "[{\"id\":\"res-1\",\"shot\":1,\"handle\":\"sara\",\"name\":\"Sara\",\"photo\":\"/r/res-1.jpg\",\"mine\":true,"
                        + "\"guide\":\"guide-0001\",\"title\":\"Khobar at sunset\",\"city\":\"Al Khobar\"}]");
        prefs().edit().putBoolean("server_11", true).commit();
        open();
        click(byDescription("People"));
        click(byDescription("Your profile, your friends and your gear"));
        waitFor("Guides · 1");
        waitForPrefix("Photos · ");
        waitForDescription("3 followers");
        shot("s40-profile");
        waitForPrefix("Photos · 2");
        click(find("Photos · 2"));
        waitForDescription("Photo of the guide Khobar at sunset. Opens the guide");
        scroll(700);
        shot("s41-profile-photos");
        scroll(0);
        click(byDescription("3 followers"));
        waitFor("Friends and followers");
        act.onBackPressed();
        idle();
        waitFor("Guides · 1");
    }

    @Test public void anEmptyProfilePublishesAShot() throws Exception {
        signIn();
        night();
        feeds();
        me("[]");
        Context c = RuntimeEnvironment.getApplication();
        mine(c, 1_795_000_000_000L);
        open();
        click(byDescription("People"));
        click(byDescription("Your profile, your friends and your gear"));
        waitFor("Your first guide goes here");
        shot("s42-first-guide-night");
        click(byDescription("Publish a shot: pick one you saved"));
        click(byDescription("Water tower"));
        assertTrue(OverPage.isOpen(act));
        waitFor("Publish");
    }

    /** An old server: people from it, cities and guides from what the phone has; the new one: its own search. */
    @Test public void theSearchFindsCitiesAndGuides() throws Exception {
        signIn();
        feeds(guide("guide-0001", "Khobar at sunset", "omar", 1));
        srv.on("GET /api/cities", 200, "[{\"slug\":\"al-khobar\",\"name\":\"Al Khobar\",\"guides\":4},{\"slug\":\"doha\",\"name\":\"Doha\",\"guides\":2}]")
                .on("GET /api/people", 200, "[{\"handle\":\"khobari\",\"name\":\"Khobari\"}]")
                .on("GET /api/search", 200, "{\"people\":[],\"cities\":[{\"city\":\"Doha\",\"slug\":\"doha\",\"guides\":2}],\"guides\":[]}")
                .on("GET /api/cities/doha/guides", 200, "[]");
        prefs().edit().putBoolean("people_explore", true).commit();
        open();
        click(byDescription("People"));
        waitForDescription("Open the guide Khobar at sunset");
        click(byDescription("Search people, cities and landmarks"));
        android.widget.EditText f = field("People, cities, landmarks");
        f.setText("khob");
        f.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        waitForDescription("Open the guides of Al Khobar");
        waitForDescription("Open the guide Khobar at sunset");
        waitFor("@khobari");
        assertNull(described("Open the guides of Doha"));
        assertFalse("not asked of an old server", asked("/api/search"));
        shot("s43-search");
        prefs().edit().putBoolean("server_11", true).commit();
        f.setText("doh");
        f.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        waitForDescription("Open the guides of Doha");
        assertTrue(asked("/api/search"));
        click(byDescription("Open the guides of Doha"));
        waitFor("No public guides here yet.");
    }

    @Test public void linksOpenInTheApp() throws Exception {
        feeds();
        srv.on("GET /api/guides/guide-0001", 200, guide("guide-0001", "Khobar at sunset", "omar", 1).toString())
                .on("GET /api/people/omar", 200, "{\"handle\":\"omar\",\"name\":\"Omar\",\"bio\":\"Piers.\",\"stats\":{},\"relation\":{}}")
                .on("GET /api/people/omar/guides", 200, "[]");
        open();
        act.onNewIntent(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://sunwhere.fly.dev/g/guide-0001")));
        waitFor("Plan it as a trip");
        act.onNewIntent(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("sunwhere://person?h=omar")));
        waitFor("Piers.");
    }

    /** The picture of a guide says whose it is. */
    @Test public void aGuideGoesOutAsAPicture() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        JSONObject g = guide("guide-0001", "Khobar at sunset", "omar", 1);
        byte[] ph = picture(11);
        ShareCard.Data d = PeopleScreen.guideCard(c, g, FeedMedia.shots(g).get(0), android.graphics.BitmapFactory.decodeByteArray(ph, 0, ph.length));
        assertEquals("@omar", d.by);
        android.graphics.Bitmap b = ShareCard.shot(c, d, ShareCard.STORY);
        try (java.io.FileOutputStream o = new java.io.FileOutputStream("build/screens/s44-guide-card.png")) {
            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
        }
        feeds(g);
        open();
        click(byDescription("People"));
        waitForDescription("Open the guide Khobar at sunset");
        click(byDescription("Share the guide Khobar at sunset"));
        waitFor("Send the link");
        waitFor("Share as a picture");
    }

    // ---- the review's fixes ----

    private void doneEntry(String key, String guide, boolean old) throws Exception {
        JSONObject d = new JSONObject().put("url", "https://sunwhere.fly.dev/g/" + guide).put("guide", guide).put("level", "public").put("words", "Old words.");
        if (!old) d.put("photos", new JSONArray());
        prefs().edit().putString("social_done", new JSONObject().put(key, d).toString()).commit();
    }

    /** Your own guide: its shot opens as the saved one it is, and "Edit or take down" takes it down in two presses. */
    @Test public void yourOwnGuideIsYoursToTakeDown() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        Trip.Line l = mine(c, System.currentTimeMillis() + 86_400_000L);
        String id = guideId(c, "s1");
        doneEntry("s1", id, false);
        JSONObject g = guide(id, "Water tower at sunset", "sara", 0);
        g.getJSONArray("shots").getJSONObject(0).put("code", ShotLink.encode(l));
        feeds(g);
        srv.on("DELETE /api/guides/" + id, 204, "");
        open();
        act.showGuide(id);
        waitFor("Edit or take down");
        shot("s60-own-guide");
        assertNotNull(described("More: edit or take down"));
        assertNull(findOrNull("Plan it as a trip"));
        click(walk(root(), v -> said(v).startsWith("Open the shot")));
        waitForDescription("Share: a link, a file, a picture, or publish online");
        assertNotNull("it is the saved one", described("Done: saved as Water tower"));
        assertEquals(1, Trip.loadLines(c).size());
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        waitFor("Published online");
        act.onBackPressed();
        act.onBackPressed();
        idle();
        waitFor("Edit or take down");
        srv.on("GET /api/guides/" + id, 404, "{\"error\":\"Not found\"}");
        click(find("Edit or take down"));
        waitFor("Take it down");
        shot("s61-own-guide-edit");
        click(find("Take it down"));
        waitFor("Taken down");
        assertTrue(srv.saw("DELETE /api/guides/" + id));
        assertFalse(Social.published(c, "s1"));
        waitUntil("the guide is still open", () -> findOrNull("Edit or take down") == null);
    }

    /** The same with its shot not on this phone: new words go up with the rest as it was, and it comes down by its id. */
    @Test public void aGuideFromAnotherPhoneIsYoursToo() throws Exception {
        signIn();
        feeds(guide("g7", "Khobar at sunset", "sara", 1));
        srv.on("PUT /api/guides/g7", 200, "{\"id\":\"g7\"}").on("DELETE /api/guides/g7", 503, "{}");
        open();
        act.showGuide("g7");
        waitFor("Edit or take down");
        click(find("Edit or take down"));
        waitFor("The shot is not on this phone. You can still change the words and who sees it.");
        waitUntil("no photo", () -> walk(root(), v -> v instanceof android.widget.ImageView && ((android.widget.ImageView) v).getDrawable() != null) != null);
        shot("s62-own-guide-elsewhere");
        field("Where to park").setText("New words.");
        click(find("Publish the changes"));
        waitFor("Your changes are up.");
        JSONObject sent = new JSONObject(bodyOf("PUT /api/guides/g7"));
        assertEquals("New words.", sent.getString("summary"));
        assertEquals(1, sent.getJSONArray("shots").length());
        assertEquals("Khobar at sunset", sent.getString("title"));
        click(find("Done"));
        click(find("Edit or take down"));
        waitFor("Take it down");
        click(find("Take it down"));
        waitFor("It is still up");
        assertNull(findOrNull("Nobody sees it any more."));
    }

    /** What the server refuses is said, and the words are there to change. */
    @Test public void aRefusedPublishSaysWhyAndKeepsTheWords() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        mine(c, System.currentTimeMillis() - 3 * 3600_000L);
        photo(c, "s1", 0xFF884422);
        feeds();
        String id = guideId(c, "s1");
        srv.on("PUT /api/guides/" + id, 400, "{\"error\":\"Those words cannot go up.\"}");
        open();
        openMine();
        click(byDescription("Publish this shot with your photo"));
        waitFor("Say something about it");
        field("Where to park").setText("Bad words.");
        click(find("Publish"));
        waitFor("It was not published");
        waitFor("Those words cannot go up.");
        click(find("Change it"));
        assertEquals("Bad words.", field("Where to park").getText().toString());
        acceptGuide(id, 1);
        click(find("Publish"));
        waitFor("Published");
        assertNull(Social.refused("s1"));
        // no network: down is said only once it is
        srv.stop();
        act.onBackPressed();
        idle();
        click(byDescription("Share: a link, a file, a picture, or publish online"));
        click(walk(root(), v -> said(v).startsWith("Published online")));
        click(find("Take it down"));
        waitFor("It is still up");
        waitFor("It comes down when there is a network.");
    }

    /** A guide of an older app: its photos do not go up unasked, and a trip's without its shots' names is still followed. */
    @Test public void anOlderAppsGuideAsksForItsPhotos() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        Trip.TripDef t = Trip.addTrip(c, "Khobar weekend", System.currentTimeMillis() - 86_400_000L, 3);
        Trip.Line l = mine(c, System.currentTimeMillis());
        l.trip = t.id;
        Trip.saveLines(c, new java.util.ArrayList<>(java.util.Collections.singletonList(l)));
        photo(c, "s1", 0xFF884422);
        photo(c, "s1", 0xFF224488);
        srv.on("GET /api/me/saved", 404, "{}");
        String key = Social.tripKey(t.id), id = guideId(c, key);
        doneEntry(key, id, true);
        acceptGuide(id, 2);
        assertTrue(Social.keepOldPhotos(c, "s1"));
        assertFalse("asked once", Social.keepOldPhotos(c, "s1"));
        assertTrue(Social.sharedPhotos(c, "s1").isEmpty());
        Photos.remove(Photos.list(c, "s1").get(0));
        assertNull(Social.photosBehind(c, "s1"));
        Social.photosChanged(c, "s1", null);
        sync(c);
        JSONObject sent = new JSONObject(bodyOf("PUT /api/guides/" + id));
        assertEquals("Khobar weekend", sent.getString("title"));
        assertEquals("Old words.", sent.getString("summary"));
        assertEquals(1, sent.getJSONArray("shots").length());
        assertTrue(srv.saw("DELETE /api/guides/" + id + "/photos/1"));
        assertTrue(srv.saw("DELETE /api/guides/" + id + "/photos/2"));
        assertFalse(srv.saw("PUT /api/guides/" + id + "/photos/1"));
        feeds();
        open();
        PublishSheet.trip(act, new Ui.Palette(act), t, Trip.loadLines(c), "Dec 20 to 22", null);
        idle();
        assertNotNull(findOrNull("1 photo is left out."));
        shot("s63-photos-stay");
        click(find("Add it"));
        assertNull(findOrNull("1 photo stays on this phone."));
        assertEquals(1, Social.sharedPhotos(c, "s1").size());
    }

    /** "Too many at once" keeps what waits. */
    @Test public void tooManyAtOnceIsNotARefusal() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        GuideSaves.set(c, guide("g1", "Khobar at sunset", "omar", 0), true, false);
        srv.on("POST /api/guides/g1/save", 429, "{}");
        GuideSaves.sync(c, "tok");
        assertTrue(srv.saw("POST /api/guides/g1/save"));
        srv.on("POST /api/guides/g1/save", 204, "");
        srv.seen.clear();
        srv.bodies.clear();
        GuideSaves.sync(c, "tok");
        assertTrue(srv.saw("POST /api/guides/g1/save"));
    }

    /** The screen is made anew while a photo is picked: it still goes to the shot it was for, on its publish page. */
    @Test public void aPickedPhotoFindsItsShotAgain() throws Exception {
        signIn();
        Context c = RuntimeEnvironment.getApplication();
        mine(c, System.currentTimeMillis() - 3 * 3600_000L);
        feeds();
        org.robolectric.android.controller.ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        act = ctl.get();
        idle();
        PublishSheet.shot(act, new Ui.Palette(act), Trip.loadLines(c).get(0), act.publishHostForTest());
        idle();
        click(byDescription("Add your photo"));
        android.os.Bundle kept = new android.os.Bundle();
        ctl.saveInstanceState(kept).pause().stop().destroy();
        act = Robolectric.buildActivity(MainActivity.class).setup(kept).get();
        idle();
        File f = new File(c.getCacheDir(), "picked.jpg");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(picture(5));
        }
        act.onActivityResult(MainActivity.PICK_PICTURE, android.app.Activity.RESULT_OK, new android.content.Intent().setData(android.net.Uri.fromFile(f)));
        waitFor("Say something about it");
        assertEquals(1, Photos.list(c, "s1").size());
        assertNull(findOrNull("Add your photo"));
    }

    /** A link opened on a new phone waits for the first start; one opened over the planner shows its guide. */
    @Test public void aLinkWaitsForTheFirstStart() throws Exception {
        feeds(guide("g1", "Khobar at sunset", "omar", 0));
        prefs().edit().putBoolean("tutorial_done", false).commit();
        android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("sunwhere://guide?id=g1"));
        act = Robolectric.buildActivity(MainActivity.class, i).setup().get();
        idle();
        assertNotNull(act.welcomeForTest());
        assertFalse(asked("/api/guides/g1"));
        click(find("Start"));
        waitFor("Sun or moon");
        assertFalse(asked("/api/guides/g1"));
        act.onBackPressed();
        waitUntil("the guide never came", () -> asked("/api/guides/g1"));
        waitFor("Plan it as a trip");
    }

    /** A comment half typed is there after the page was drawn again, and after one that was not taken. */
    @Test public void aTypedCommentStays() throws Exception {
        signIn();
        feeds(guide("g9", "Khobar at sunset", "omar", 0));
        srv.on("POST /api/guides/g9/comments", 429, "{\"error\":\"Too many at once. Wait a minute.\"}");
        open();
        act.showGuide("g9");
        waitUntil("no box", () -> field("Add a comment") != null || field("Say something") != null || walk(root(), v -> v instanceof EditText) != null);
        ((EditText) walk(root(), v -> v instanceof EditText)).setText("Where did you park?");
        act.showGuide("g9");
        waitUntil("it was lost", () -> {
            EditText f = (EditText) walk(root(), v -> v instanceof EditText);
            return f != null && f.getText().toString().equals("Where did you park?");
        });
    }

    /** Denied, no alarm is ever set; the last place the app saw stands in when the phone does not say. */
    @Test public void nothingRunsForNotificationsThatAreOff() {
        Context c = RuntimeEnvironment.getApplication();
        at(LAT, LON);
        NearLight.keep(c);
        shadowOf((android.location.LocationManager) c.getSystemService(Context.LOCATION_SERVICE)).setLastKnownLocation("gps", null);
        assertNull(NearLight.lastKnown(c));
        assertEquals(LAT, NearLight.lastSeen(c)[0], 1e-6);
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION);
        assertNull(NearLight.lastSeen(c));
        mine(c, System.currentTimeMillis() - 60_000L);
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        int n = shadowOf(am).getScheduledAlarms().size();
        AfterShoot.plan(c, System.currentTimeMillis());
        assertEquals(n, shadowOf(am).getScheduledAlarms().size());
    }

    // ---- the parts ----

    /** The phone knows where it is. */
    private static void at(double lat, double lon) {
        Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION);
        android.location.LocationManager lm = (android.location.LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        android.location.Location l = new android.location.Location("gps");
        l.setLatitude(lat);
        l.setLongitude(lon);
        l.setTime(System.currentTimeMillis());
        l.setElapsedRealtimeNanos(1);
        shadowOf(lm).setProviderEnabled("gps", true);
        shadowOf(lm).setLastKnownLocation("gps", l);
    }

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
