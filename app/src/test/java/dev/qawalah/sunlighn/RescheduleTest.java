package dev.qawalah.sunlighn;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

import static org.junit.Assert.*;

/** Reschedule (4.4): another day keeps the picture; in the plan, the other side of the day and any date. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RescheduleTest {
    private static final TimeZone LONDON = TimeZone.getTimeZone("Europe/London");
    private static final long FIRST = Planner.midnight(1811808000000L, LONDON);     // 2027-06-03
    private static final double SUB_LAT = 51.5007, SUB_LON = -0.1246;

    /** A Find the spot shot of Big Ben: the sun 4° up, going down, behind it, 700 m away. */
    private static Trip.Line findShot() {
        Spots.Spot s = Spots.find(false, SUB_LAT, SUB_LON, 4, 700, false, false, FIRST, 1, 0).get(0);
        Trip.Line l = new Trip.Line("x", "Big Ben", s.lat, s.lon, SUB_LAT, SUB_LON, 0);
        l.timeMs = s.timeMs;
        l.tool = Flow.FIND;
        l.height = 96;
        l.city = "London";
        return l;
    }

    @Test public void anotherDayKeepsThePictureAndMovesTheSpot() {
        Trip.Line l = findShot();
        List<Reschedule.Option> opts = Reschedule.options(l, FIRST, 10, FIRST, FIRST + 3 * Spots.DAY);
        assertEquals("the other 9 evenings", 9, opts.size());
        for (Reschedule.Option o : opts) {
            assertTrue("never the shot's own day", Math.abs(o.timeMs - l.timeMs) > 12 * 3600000L);
            double[] sun = Astro.sun(o.timeMs, SUB_LAT, SUB_LON);
            assertEquals("the same height", 4, sun[1], 0.2);
            assertEquals("the same distance", 700, Astro.distance(o.lat, o.lon, SUB_LAT, SUB_LON), 2);
            double from = Astro.bearing(o.lat, o.lon, SUB_LAT, SUB_LON);
            assertEquals("the sun behind the subject from there", 0, FrameMath.diff(from, sun[0]), 1.0);
            assertTrue("still an evening", Astro.sun(o.timeMs + 600000L, SUB_LAT, SUB_LON)[1] < sun[1]);
        }
        assertTrue(opts.get(0).inTrip);
        assertFalse(opts.get(opts.size() - 1).inTrip);
        Trip.Line m = Reschedule.moved(l, opts.get(4));
        assertEquals(l.id, m.id);
        assertEquals(Flow.FIND, m.tool);
        assertEquals("London", m.city);
        assertEquals(opts.get(4).timeMs, m.timeMs);
        assertNotEquals(l.youLat, m.youLat, 1e-6);
    }

    @Test public void aStreetStaysPut() {
        Trip.Line l = findShot();
        l.tool = Flow.LINE;
        List<Astro.Hit> hits = Astro.searchAll(false, l.youLat, l.youLon, l.bearing(), FIRST, FIRST + 30 * Spots.DAY);
        assertFalse(hits.isEmpty());
        l.timeMs = hits.get(0).timeMs;
        for (Reschedule.Option o : Reschedule.options(l, FIRST, 30, 0, 0)) {
            assertEquals(l.youLat, o.lat, 1e-9);
            assertEquals(l.youLon, o.lon, 1e-9);
        }
    }

    private static Planner.Plan plan(int days) {
        Planner.Idea i = new Planner.Idea();
        i.name = "Big Ben";
        i.lat = SUB_LAT;
        i.lon = SUB_LON;
        i.height = 96;
        i.kind = 4;
        i.light = Spots.SETS;
        i.lo = 2;
        i.hi = 8;
        return Planner.assemble(new ArrayList<>(Arrays.asList(i)), FIRST, days, new double[]{14, 200});
    }

    @Test public void thePlanSwitchesToTheOtherSideOfTheDay() {
        Planner.Plan p = plan(5);
        Planner.Shot s = p.shots.get(0);
        assertFalse(s.spot().rises);
        // Big Ben's sunrise, behind it, wants you on its west side: works in June
        assertTrue(Planner.switchSide(s, true, FIRST, 5, new double[]{14, 200}));
        assertTrue(s.spot().rises);
        assertEquals(Spots.RISES, s.idea.light);
        for (Spots.Spot d : s.days) assertTrue(d.rises);
    }

    @Test public void thePlanTakesAnyDate() {
        Planner.Plan p = plan(3);
        Planner.Shot s = p.shots.get(0);
        int before = s.days.size();
        long later = Planner.midnight(FIRST + 40 * Spots.DAY, LONDON);
        assertTrue(Planner.onDate(s, later, new double[]{14, 200}));
        assertEquals(before + 1, s.days.size());
        assertTrue(s.spot().timeMs >= later && s.spot().timeMs < later + Spots.DAY);
    }

    @Test public void twoShotsInOneHourClash() {
        Planner.Idea a = new Planner.Idea();
        a.name = "Big Ben";
        a.lat = SUB_LAT;
        a.lon = SUB_LON;
        a.height = 96;
        a.light = Spots.SETS;
        Planner.Idea b = new Planner.Idea();
        b.name = "London Eye";
        b.lat = 51.5033;
        b.lon = -0.1196;
        b.height = 135;
        b.light = Spots.SETS;
        Planner.Plan p = Planner.assemble(new ArrayList<>(Arrays.asList(a, b)), FIRST, 2, new double[]{14, 200});
        assertEquals(2, p.shots.size());
        assertNull(Planner.clash(p, p.shots.get(0)));
        Planner.Shot second = p.shots.get(1);
        int sameDay = -1;                                  // move the second onto the first's evening
        for (int k = 0; k < second.days.size(); k++)
            if (Math.abs(second.days.get(k).timeMs - p.shots.get(0).spot().timeMs) < Planner.APART) sameDay = k;
        assertTrue(sameDay >= 0);
        Planner.pickDay(second, sameDay, new double[]{14, 200});
        assertSame(p.shots.get(0), Planner.clash(p, second));
    }
}
