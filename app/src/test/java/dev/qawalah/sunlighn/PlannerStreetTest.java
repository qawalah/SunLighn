package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** 5.8 (owner: "find a famous street and when the sun or moon lines up"; "try harder"; "self learn"). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlannerStreetTest {
    private static final TimeZone NY = TimeZone.getTimeZone("America/New_York");
    private static final double[] CAMERA = {24, 200};

    private static long day(int y, int m, int d) {
        Calendar c = Calendar.getInstance(NY);
        c.clear();
        c.set(y, m - 1, d);
        return c.getTimeInMillis();
    }

    /** 42nd Street: the Manhattan grid runs about 29° off east-west, so the street points about 299° west-north-west. */
    private static Planner.Idea fortySecond() {
        Planner.Idea i = new Planner.Idea();
        i.name = "42nd Street";
        i.lat = 40.7505;                     // the east end, near Tudor City
        i.lon = -73.9714;
        double[] w = Astro.destination(i.lat, i.lon, 299.0, 2200);
        i.toLat = w[0];
        i.toLon = w[1];
        i.street = true;
        i.sits = Spots.HEIGHT;
        i.light = Spots.SETS;
        i.lo = 0;
        i.hi = 1;                            // the sun on the far end's horizon, as Manhattanhenge is told
        i.maxDist = Planner.ON_FOOT_MAX;
        return i;
    }

    @Test public void manhattanhengeIsFoundInLateMay() {
        Planner.clockForTests = day(2027, 5, 1);
        try {
            Planner.Plan p = Planner.assemble(Collections.singletonList(fortySecond()), day(2027, 5, 26), 8, CAMERA, NY,
                    new ArrayList<>(), (idea, s) -> false);            // a street ignores the view check: its line is open
            assertEquals(String.join("\n", p.trace), 1, p.shots.size());
            Spots.Spot s = p.shots.get(0).spot();
            Calendar c = Calendar.getInstance(NY);
            c.setTimeInMillis(s.timeMs);
            assertEquals(Calendar.MAY, c.get(Calendar.MONTH));
            assertTrue("late May: " + c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.DAY_OF_MONTH) >= 24);
            assertTrue("low: " + s.alt, s.alt <= 1.01);
            assertTrue("setting", !s.rises);
            assertTrue("looking west-north-west", Math.abs(FrameMath.diff(s.bodyAz, 299)) < 0.5);
            Trip.Line l = Planner.line(p.shots.get(0), "New York");
            assertEquals("a street reopens in Line up a street", Flow.LINE, l.tool);
            assertTrue("you stand at the east end", Astro.distance(l.youLat, l.youLon, 40.7505, -73.9714) < 5);
        } finally {
            Planner.clockForTests = 0;
        }
    }

    @Test public void offTheDaysItSaysWhenItDoesLineUp() {
        Planner.clockForTests = day(2027, 2, 1);
        try {
            Planner.Plan p = Planner.assemble(Collections.singletonList(fortySecond()), day(2027, 2, 2), 4, CAMERA, NY,
                    new ArrayList<>(), null);
            assertEquals(0, p.shots.size());
            String why = p.leftOut.get(0)[1];
            assertTrue(why, why.contains("May") && why.contains("Jul"));
        } finally {
            Planner.clockForTests = 0;
        }
    }

    @Test public void claudesStreetIsRead() throws Exception {
        String json = "{\"question\":\"\",\"options\":[],\"note\":\"\",\"busy\":[],\"ideas\":[{\"name\":\"42nd Street\","
                + "\"lat\":40.7505,\"lon\":-73.9714,\"kind\":\"building\",\"height_m\":20,\"height_sure\":false,\"body\":\"sun\","
                + "\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,\"height_high\":4,"
                + "\"lens_low_mm\":70,\"lens_high_mm\":200,\"why\":\"\",\"wiki\":\"\",\"day\":\"\",\"from_plan\":false,"
                + "\"street\":true,\"street_end_lat\":40.7601,\"street_end_lon\":-73.9942}]}";
        Planner.Idea i = Planner.parse(json, 2).ideas.get(0);
        assertTrue(i.street);
        assertEquals(40.7601, i.toLat, 1e-9);
        assertEquals(Spots.HEIGHT, i.sits);
        Planner.Idea back = Planner.kept(Planner.keep(i, NY));
        assertTrue("kept beside its saved shot", back.street);
        assertEquals(-73.9942, back.toLon, 1e-9);
    }

    /** "Try harder": an idea that fails as asked is widened by itself before it is left out, its light kept. */
    @Test public void anIdeaIsWidenedByItselfBeforeItIsLeftOut() {
        TimeZone seville = TimeZone.getTimeZone("Europe/Madrid");
        Planner.Idea i = new Planner.Idea();
        i.name = "Torre del Oro";
        i.lat = 37.38242;
        i.lon = -5.99645;
        i.height = 36;
        i.kind = 4;
        i.sits = Spots.ON_TOP;
        i.light = Spots.SETS;
        i.lo = 60;                                   // never that high in February
        i.hi = 62;
        i.maxDist = Planner.ON_FOOT_MAX;
        long first = Planner.midnight(1801440000000L, seville);
        Planner.Plan p = Planner.assemble(Collections.singletonList(i), first, 3, CAMERA, seville, new ArrayList<>(), null);
        assertEquals(String.join("\n", p.trace), 1, p.shots.size());
        assertEquals(1, p.widenedOne);
        assertTrue("still a sunset", !p.shots.get(0).spot().rises);
    }

    @Test public void theirOwnShotsAreSaidToClaude() {
        Trip.Line l = new Trip.Line("a1", "Big Ben", 51.5007, -0.1300, 51.5007, -0.1246, 0);
        l.subjectName = "Big Ben";
        l.kind = 4;
        l.height = 96;
        l.timeMs = day(2027, 6, 1) + 20 * 3600000L;
        l.city = "London";
        l.tool = Flow.FIND;
        List<Trip.Line> own = new ArrayList<>();
        own.add(l);
        String w = Taste.words(own, 51.5, -0.12);
        assertTrue(w, w.startsWith("- Big Ben (tower, 96 m), London: sun"));
        assertTrue(w, w.contains("Find the spot"));
        Planner.Request r = new Planner.Request();
        r.city = "London";
        r.taste = w;
        assertTrue(Planner.prompt(r, null).contains("planned by hand before"));
        assertTrue(Planner.prompt(r, null).contains("Manhattanhenge"));
    }
}
