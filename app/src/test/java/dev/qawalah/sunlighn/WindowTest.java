package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.TimeZone;

/** 5.12 (owner: "it should be more clear to set dates limits in manual planning"): the days the manual tools look in. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class WindowTest {
    private static final long NOW = 1_800_000_000_000L;

    @Test public void eachChoiceIsItsDays() {
        Context c = RuntimeEnvironment.getApplication();
        assertEquals(14, Window.of(c, "w2", NOW)[1]);
        assertEquals(42, Window.of(c, "w6", NOW)[1]);
        assertEquals(366, Window.of(c, "", NOW)[1]);
        assertEquals("the tool's own default", "", Window.get(c, Window.FIND));
        assertEquals("w6", Window.get(c, Window.BUILD));
        long start = NOW + 10 * Spots.DAY;
        long[] w = Window.of(c, "dates:" + start + ":5", NOW);
        assertEquals(start, w[0]);
        assertEquals(5, w[1]);
        long[] half = Window.of(c, "dates:" + (NOW - 2 * Spots.DAY) + ":5", NOW);
        assertEquals("from now on", NOW, half[0]);
        assertEquals(3, half[1]);
        assertEquals("all past", 0, Window.of(c, "dates:" + (NOW - 9 * Spots.DAY) + ":5", NOW)[1]);
        assertEquals("a trip gone: six weeks", 42, Window.of(c, "trip:nope", NOW)[1]);
    }

    @Test public void aTripIsItsDays() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        long start = NOW + 3 * Spots.DAY;
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("trips",
                "[{\"id\":\"t1\",\"name\":\"Casablanca\",\"start\":" + start + ",\"days\":4}]").apply();
        long[] w = Window.of(c, "trip:t1", NOW);
        assertEquals(start, w[0]);
        assertEquals(4, w[1]);
        assertEquals(true, Window.label(c, "trip:t1", TimeZone.getTimeZone("UTC")).startsWith("Casablanca · "));
    }

    @Test public void aTripsDateIsSaidOnceAndTripsAreFolded() throws Exception {
        // 5.13 (owner): "Casablanca, Jan 1 to 5 · Jan 1 to 5" said its dates twice; the trips sat among the spans
        Context c = RuntimeEnvironment.getApplication();
        long start = System.currentTimeMillis() + 3 * Spots.DAY;
        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("trips",
                "[{\"id\":\"t1\",\"name\":\"Casablanca, Jan 1 to 5\",\"start\":" + start + ",\"days\":4},"
                        + "{\"id\":\"t2\",\"name\":\"Seville\",\"start\":" + start + ",\"days\":4}]").apply();
        TimeZone utc = TimeZone.getTimeZone("UTC");
        // 5.22: the name's own dates went stale when the days changed; the trip's real days are said once, after it
        assertEquals(true, Window.label(c, "trip:t1", utc).startsWith("Casablanca · "));
        assertEquals(false, Window.label(c, "trip:t1", utc).contains("Jan 1 to 5"));
        assertEquals("Seville", Trip.shownName("Seville, Feb 1 to 5"));
        assertEquals("Lisbon", Trip.shownName("Lisbon, 18 to 20 Dec"));
        assertEquals("Summer trip 12", Trip.shownName("Summer trip 12"));
        assertEquals("Dec 1 to 4", Trip.shownName("Dec 1 to 4"));
        assertEquals(true, Window.label(c, "trip:t2", utc).startsWith("Seville · "));
        assertEquals("the spans only", 3, Window.values(c, "w6").size());
        assertEquals("the trip chosen shows", 4, Window.values(c, "trip:t2").size());
        assertEquals(2, Window.trips(c).size());
    }
}
