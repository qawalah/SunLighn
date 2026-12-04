package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;

import java.util.Calendar;
import java.util.TimeZone;
import org.junit.Test;

/** 5.0: Home's one question goes to the right mode. */
public class AskTest {
    private static final TimeZone TZ = TimeZone.getTimeZone("Europe/London");
    private static final long NOW;
    static {
        Calendar c = Calendar.getInstance(TZ);
        c.clear();
        c.set(2026, Calendar.DECEMBER, 4, 15, 0);
        NOW = c.getTimeInMillis();
    }

    private static Ask.Route r(String s) { return Ask.route(s, NOW, TZ); }

    @Test public void nowIsNow() {
        assertEquals(Ask.NOW, r("now").mode);
        assertEquals(Ask.NOW, r("Right now?").mode);
    }

    @Test public void aLandmarkIsFindTheSpot() {
        Ask.Route a = r("Big Ben");
        assertEquals(Ask.FIND, a.mode);
        assertEquals("Big Ben", a.query);
    }

    @Test public void theLightIsReadAndLeftOutOfTheSearch() {
        Ask.Route a = r("Burj Khalifa at sunset");
        assertEquals(Ask.FIND, a.mode);
        assertEquals("Burj Khalifa", a.query);
        assertEquals(Spots.SETS, a.light);
        Ask.Route m = r("the moon over the Eiffel Tower");
        assertEquals(true, m.moon);
        assertEquals("the Eiffel Tower", m.query);
    }

    @Test public void aStreetIsLineUpAStreet() {
        assertEquals(Ask.LINE, r("King Fahd Road").mode);
        assertEquals(Ask.LINE, r("5th Avenue, New York").mode);
    }

    @Test public void aCityWithDatesIsThePlanner() {
        Ask.Route a = r("Seville, Dec 20 to 23");
        assertEquals(Ask.PLAN, a.mode);
        assertEquals("Seville", a.query);
        assertEquals(4, a.days);
        Calendar c = Calendar.getInstance(TZ);
        c.setTimeInMillis(a.firstDay);
        assertEquals(Calendar.DECEMBER, c.get(Calendar.MONTH));
        assertEquals(20, c.get(Calendar.DAY_OF_MONTH));
    }

    @Test public void daysAndTripWordsAreThePlanner() {
        Ask.Route a = r("3 days in Amman");
        assertEquals(Ask.PLAN, a.mode);
        assertEquals("Amman", a.query);
        assertEquals(3, a.days);
        assertEquals(Ask.PLAN, r("trip to Lisbon").mode);
        assertEquals("Lisbon", r("trip to Lisbon").query);
    }

    @Test public void aPastDateIsNextYear() {
        Ask.Route a = r("Rome 2 to 5 March");
        Calendar c = Calendar.getInstance(TZ);
        c.setTimeInMillis(a.firstDay);
        assertEquals(2027, c.get(Calendar.YEAR));
        assertEquals(4, a.days);
        assertEquals("Rome", a.query);
    }
}
