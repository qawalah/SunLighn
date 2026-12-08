package dev.qawalah.sunlighn;

import static org.junit.Assert.*;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

/** The saved shots and trips kept in the account (5.18): stamped, merged both ways, removals carried. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SavedSyncTest {
    private Context c;
    private StubServer stub;

    @Before public void setUp() throws Exception {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear().commit();
        stub = new StubServer();
        Social.setBase(c, stub.url());
    }

    @After public void tearDown() { stub.stop(); }

    private Trip.Line line(String id, String name) {
        return new Trip.Line(id, name, 26.30, 50.20, 26.31, 50.21, 0);
    }

    private List<String> names() {
        List<String> out = new ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c)) out.add(l.name);
        return out;
    }

    @Test public void aSaveStampsOnlyWhatChangedAndARemovalIsKept() throws Exception {
        List<Trip.Line> ls = new ArrayList<>();
        ls.add(line("a", "Tower"));
        ls.add(line("b", "Bridge"));
        Trip.saveLines(c, ls);
        JSONArray a = new JSONArray(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("trip_lines", "[]"));
        long ua = a.getJSONObject(0).getLong("u");
        assertTrue(ua > 0);
        Thread.sleep(5);
        ls = Trip.loadLines(c);
        ls.get(1).name = "Old bridge";
        ls.remove(0);
        Trip.saveLines(c, ls);
        JSONObject gone = new JSONObject(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("saved_gone", "{}"));
        assertTrue(gone.has("a"));
        a = new JSONArray(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("trip_lines", "[]"));
        assertTrue(a.getJSONObject(0).getLong("u") > ua);
        // unchanged: the time stays
        long ub = a.getJSONObject(0).getLong("u");
        Trip.saveLines(c, Trip.loadLines(c));
        a = new JSONArray(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getString("trip_lines", "[]"));
        assertEquals(ub, a.getJSONObject(0).getLong("u"));
    }

    @Test public void mergeTakesTheNewerAndHonoursRemovals() throws Exception {
        long now = 2_000_000_000_000L;
        JSONObject local = new JSONObject("{\"lines\":[{\"id\":\"a\",\"name\":\"A here\",\"u\":10},{\"id\":\"b\",\"name\":\"B\",\"u\":10}],"
                + "\"trips\":[],\"gone\":{\"c\":" + (now - 5) + "}}");
        JSONObject server = new JSONObject("{\"lines\":[{\"id\":\"a\",\"name\":\"A there\",\"u\":20},{\"id\":\"c\",\"name\":\"C\",\"u\":30},"
                + "{\"id\":\"d\",\"name\":\"D\",\"u\":40}],\"trips\":[{\"id\":\"t1\",\"name\":\"Lisbon\",\"u\":5}],\"gone\":{\"b\":" + (now - 1) + "}}");
        JSONObject m = SavedSync.merge(local, server, now);
        JSONArray l = m.getJSONArray("lines");
        assertEquals(2, l.length());
        assertEquals("A there", l.getJSONObject(0).getString("name"));   // newer on the server
        assertEquals("d", l.getJSONObject(1).getString("id"));            // b removed there, c removed here
        assertEquals("Lisbon", m.getJSONArray("trips").getJSONObject(0).getString("name"));
        assertTrue(m.getJSONObject("gone").has("b") && m.getJSONObject("gone").has("c"));
        // a removal older than a year is forgotten
        JSONObject old = new JSONObject("{\"lines\":[],\"trips\":[],\"gone\":{\"x\":1}}");
        assertFalse(SavedSync.merge(old, new JSONObject(), now).getJSONObject("gone").has("x"));
    }

    @Test public void signedInTheShotsGoUpAndTheAccountsComeDown() throws Exception {
        List<Trip.Line> ls = new ArrayList<>();
        ls.add(line("a", "Tower"));
        Trip.saveLines(c, ls);
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("social_token", "tok-123").commit();
        stub.on("GET /api/me/saved", 200, "{\"lines\":[{\"id\":\"z\",\"name\":\"From my other phone\",\"yLat\":1,\"yLon\":2,"
                + "\"sLat\":1.01,\"sLon\":2.01,\"mode\":0,\"u\":5}],\"trips\":[],\"gone\":{}}");
        stub.on("PUT /api/me/saved", 200, "{}");
        assertTrue(SavedSync.sync(c, "tok-123"));
        assertEquals(List.of("Tower", "From my other phone"), names());
        assertTrue(stub.saw("PUT /api/me/saved"));
        String sent;
        synchronized (stub.seen) { sent = stub.bodies.get(stub.seen.indexOf("PUT /api/me/saved")); }
        assertTrue(sent.contains("Tower") && sent.contains("From my other phone"));
        assertFalse(c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("saved_dirty", true));
    }

    @Test public void anOlderServerChangesNothing() throws Exception {
        Trip.saveLines(c, new ArrayList<>(List.of(line("a", "Tower"))));
        stub.on("GET /api/me/saved", 404, "{\"error\":\"Not found\"}");
        assertFalse(SavedSync.sync(c, "tok"));
        assertEquals(List.of("Tower"), names());
        assertFalse(stub.saw("PUT /api/me/saved"));
    }
}
