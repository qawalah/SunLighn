package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** 6.52: the building turned by hand walks along the days, in the order of the side they show. */
public class TurnsTest {
    private static final long DAY = 86_400_000L;

    private static List<Turns.Stop> days(boolean sets, int n, double alt) {
        List<Turns.Stop> out = new ArrayList<>();
        long from = 1_798_156_800_000L;                       // 2026-12-25
        for (Astro.Hit h : Astro.upcomingPasses(false, 51.5007, -0.1246, alt, sets, from, n)) {
            double az = Astro.sun(h.timeMs, 51.5007, -0.1246)[0];
            out.add(new Turns.Stop(h.timeMs, az, az, !sets));
        }
        return out;
    }

    @Test public void turnsAsFarAsTheDaysGo() {
        Turns weeks = Turns.of(days(true, 42, 4)), year = Turns.of(days(true, 365, 4));
        assertTrue("six weeks turn it a little: " + weeks.span, weeks.span > 5 && weeks.span < 25);
        assertTrue("a year turns it far more: " + year.span, year.span > 65);
        assertEquals(0, weeks.stops.get(0).at, 1e-9);
        assertEquals(1, weeks.stops.get(weeks.stops.size() - 1).at, 1e-9);
        for (int i = 1; i < year.stops.size(); i++) assertTrue(year.stops.get(i).at > year.stops.get(i - 1).at);
    }

    @Test public void theSoonestDayStandsForASide() {
        Turns year = Turns.of(days(true, 365, 4));
        long first = 1_798_156_800_000L;
        // The sun sets at each place twice in the year: the first half of it is always the sooner
        for (Turns.Stop s : year.stops) assertTrue("the sooner of the two: " + (s.ms - first) / DAY, s.ms - first < 190 * DAY);
    }

    @Test public void theGapBetweenSunriseAndSunsetIsShort() {
        List<Turns.Stop> both = days(true, 42, 4);
        both.addAll(days(false, 42, 4));
        Turns t = Turns.of(both);
        double biggest = 0;
        for (int i = 1; i < t.stops.size(); i++) biggest = Math.max(biggest, t.stops.get(i).at - t.stops.get(i - 1).at);
        assertTrue("no long empty stretch: " + biggest, biggest < 0.25);
        assertTrue(t.span < 50);
    }

    @Test public void northIsNotAnEdge() {
        List<Turns.Stop> l = new ArrayList<>();
        for (int i = 0; i < 10; i++) l.add(new Turns.Stop(i * DAY, 0, Astro.norm360(355 + i), false));
        Turns t = Turns.of(l);
        assertEquals(10, t.stops.size());
        assertEquals(355, t.stops.get(0).aim, 1e-9);
        assertEquals(4, t.stops.get(9).aim, 1e-9);
        assertEquals(9, t.span, 1e-9);
        assertEquals(1, t.facing(356.3).aim - 355, 1e-9);
        assertEquals(t.stops.get(9), t.near(0.99));
    }

    @Test public void oneDayDoesNotTurn() {
        Turns t = Turns.of(days(true, 1, 4));
        assertEquals(1, t.stops.size());
        assertEquals(0, t.span, 0);
        assertTrue(Turns.of(new ArrayList<>()).stops.isEmpty());
    }
}
