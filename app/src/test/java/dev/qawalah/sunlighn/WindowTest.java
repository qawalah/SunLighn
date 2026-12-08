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
}
