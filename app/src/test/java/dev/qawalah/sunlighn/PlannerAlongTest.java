package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** 4.27 (owner's Seville plan: two shots of eight ideas): a failed spot walks along its line, lenses widen, nothing is lost. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlannerAlongTest {
    private static final TimeZone SEVILLE = TimeZone.getTimeZone("Europe/Madrid");
    private static final long FIRST = Planner.midnight(1801440000000L, SEVILLE);   // early February 2027
    private static final double[] A7C = {24, 200};

    private static Planner.Idea torre(int sits, boolean behindYou) {
        Planner.Idea i = new Planner.Idea();
        i.name = "Torre del Oro";
        i.lat = 37.38242;
        i.lon = -5.99645;
        i.height = 36;
        i.kind = 4;
        i.sits = sits;
        i.behindYou = behindYou;
        i.light = Spots.SETS;
        i.lo = 1;
        i.hi = 5;
        i.lensLo = 50;
        i.lensHi = 200;
        i.maxDist = Planner.ON_FOOT_MAX;
        return i;
    }

    @Test public void aBlockedSpotWalksAlongTheLineToAClearOne() {
        Planner.Idea i = torre(Spots.HORIZON, false);
        Planner.Plan first = Planner.assemble(Collections.singletonList(i), FIRST, 5, A7C, SEVILLE, new ArrayList<>(), null);
        double usual = first.shots.get(0).spot().dist;
        // every spot at the usual distance is "behind a building"; anywhere else on the line is clear
        Planner.Plan p = Planner.assemble(Collections.singletonList(torre(Spots.HORIZON, false)), FIRST, 5, A7C, SEVILLE,
                new ArrayList<>(), (idea, s) -> Math.abs(s.dist - usual) > 1);
        assertEquals("kept, not left out", 1, p.shots.size());
        assertNotEquals(usual, p.shots.get(0).spot().dist, 1);
        assertEquals("the same moment: on the horizon the distance does not set the time",
                first.shots.get(0).spot().timeMs, p.shots.get(0).spot().timeMs);
        assertTrue(String.join("\n", p.trace), String.join("\n", p.trace).contains("moved along the line"));
    }

    @Test public void onTopTriesTheOtherHeightsOfTheRange() {
        Planner.Idea i = torre(Spots.ON_TOP, false);
        i.lo = 3;
        i.hi = 12;
        Planner.Plan first = Planner.assemble(Collections.singletonList(i), FIRST, 3, A7C, SEVILLE, new ArrayList<>(), null);
        double usual = first.shots.get(0).spot().dist;
        Planner.Idea j = torre(Spots.ON_TOP, false);
        j.lo = 3;
        j.hi = 12;
        Planner.Plan p = Planner.assemble(Collections.singletonList(j), FIRST, 3, A7C, SEVILLE, new ArrayList<>(),
                (idea, s) -> Math.abs(s.dist - usual) > 5);
        assertEquals(1, p.shots.size());
        assertTrue("another height, another distance", Math.abs(p.shots.get(0).spot().dist - usual) > 5);
    }

    @Test public void claudesLongLensesWidenToTheCamera() {
        // the Giralda's moon on top at 10 to 25 degrees with 100-200 mm: those lenses frame it only from 1.1 km away
        Planner.Idea g = new Planner.Idea();
        g.name = "Giralda";
        g.lat = 37.38615;
        g.lon = -5.9926;
        g.height = 87;
        g.kind = 4;
        g.sits = Spots.ON_TOP;
        g.light = Spots.ANY;
        g.lo = 10;
        g.hi = 25;
        g.lensLo = 100;
        g.lensHi = 200;
        g.maxDist = Planner.ON_FOOT_MAX;
        Planner.Plan p = Planner.assemble(Collections.singletonList(g), FIRST, 5, A7C, SEVILLE, new ArrayList<>(), null);
        String trace = String.join("\n", p.trace);
        assertTrue(trace, trace.contains("whole range tried"));
        assertTrue("not left out for the lenses: " + p.leftOut.size(),
                p.leftOut.isEmpty() || !p.leftOut.get(0)[1].contains("lenses"));
    }

    /** 4.27.1 (owner: "narrow first, then expand"): Claude's lenses give distances, but every spot there is blocked. */
    @Test public void blockedWithClaudesLensesWidensToTheCamera() {
        Planner.Idea i = torre(Spots.HORIZON, false);
        i.lensLo = 135;
        double nearestNarrow = Planner.ask(i, Planner.lenses(i, A7C)).works()[0];
        Planner.Plan p = Planner.assemble(Collections.singletonList(i), FIRST, 5, A7C, SEVILLE, new ArrayList<>(),
                (idea, s) -> s.dist < nearestNarrow - 1);              // only nearer than Claude's lenses frame it is clear
        String trace = String.join("\n", p.trace);
        assertEquals(trace, 1, p.shots.size());
        assertTrue(trace, trace.contains("whole range tried"));
        assertTrue(p.shots.get(0).spot().dist < nearestNarrow);
    }

    /** 4.27.1 (owner: "it only gave one subject in left out"): two shots of one landmark are two to plan. */
    @Test public void everyShotLeftOutIsKeptForPlanningByHand() {
        List<Planner.Idea> ideas = new ArrayList<>();
        ideas.add(torre(Spots.HORIZON, false));
        ideas.add(torre(Spots.HORIZON, true));                    // the same landmark twice
        Planner.Plan p = Planner.assemble(ideas, FIRST, 3, A7C, SEVILLE, new ArrayList<>(), (idea, s) -> false);
        assertEquals(0, p.shots.size());
        assertEquals(2, p.leftOut.size());
        assertEquals("both shots of the landmark kept", 2, p.leftOutIdeas.size());
        assertEquals(2, p.leftOutWhy.size());
    }

    /** 4.28.4 (audit: at 15:04 the plan offered 07:30 and 09:18 today): nothing already past is offered. */
    @Test public void nothingAlreadyPastIsOffered() {
        long noon = FIRST + 12 * 3_600_000L;
        Planner.clockForTests = noon;
        try {
            Planner.Idea i = torre(Spots.HORIZON, false);
            i.light = Spots.ANY;
            Planner.Plan p = Planner.assemble(Collections.singletonList(i), FIRST, 3, A7C, SEVILLE, new ArrayList<>(), null);
            for (Planner.Shot s : p.shots) for (Spots.Spot sp : s.days) assertTrue("not before now", sp.timeMs > noon);
            assertEquals(1, p.shots.size());
        } finally {
            Planner.clockForTests = 0;
        }
    }

    /** 4.28.4 (audit: one moment "Going up" on the card, "Sunrise" on the edit page): one rule, on the shown height. */
    @Test public void sixDegreesIsLowEverywhere() {
        assertTrue(Fmt.low(6.0));
        assertTrue(Fmt.low(6.04));
        assertTrue(Fmt.low(6.4));
        assertTrue(!Fmt.low(6.6));
    }

    /** 4.30 (owner: "all recommendations": a planner that never comes back empty): an idea asked too narrowly (the sun
     *  60° up on the top in Seville's winter) gives nothing; widened, it gives a shot. */
    @Test public void aNarrowIdeaWidenedGivesAShot() {
        Planner.Idea i = torre(Spots.ON_TOP, false);
        i.lo = 60;
        i.hi = 62;
        i.light = Spots.SETS;
        Planner.Plan narrow = Planner.assemble(Collections.singletonList(i), FIRST, 3, A7C, SEVILLE, new ArrayList<>(), null);
        // 5.8: the idea is widened by itself before it is left out (its light kept)
        assertEquals(1, narrow.shots.size());
        assertEquals(1, narrow.widenedOne);
        java.util.List<Planner.Idea> wide = Planner.widened(Collections.singletonList(i), A7C);
        assertEquals(Spots.ANY, wide.get(0).light);
        assertEquals(Spots.HEIGHT, wide.get(0).sits);
        assertEquals(0, wide.get(0).lo, 0);
        Planner.Plan p = Planner.assemble(wide, FIRST, 3, A7C, SEVILLE, new ArrayList<>(), null);
        assertTrue("widened gives a shot", p.shots.size() >= 1);
    }

    /** 5.0 (owner: "implement all": weather picks the day): a shot on a rainy day moves to a clear one it also works on. */
    @Test public void aRainyDayGivesWayToAClearOne() {
        Planner.Idea i = torre(Spots.HORIZON, false);
        i.light = Spots.SETS;
        Planner.Plan p = Planner.assemble(Collections.singletonList(i), FIRST, 4, A7C, SEVILLE, new ArrayList<>(), null);
        assertEquals(1, p.shots.size());
        Planner.Shot s = p.shots.get(0);
        assertTrue("works on several days", s.days.size() >= 2);
        final long rainy = s.spot().timeMs;
        String said = Planner.preferWeather(p, (shot, t) -> {
            Weather.Hour h = new Weather.Hour();
            h.timeMs = t;
            h.temp = 15;
            if (t == rainy) h.rain = 80; else h.cloud = 5;
            return h;
        }, A7C, SEVILLE);
        assertTrue("moved off the rainy day", s.spot().timeMs != rainy);
        assertTrue(said, said.startsWith("Moved for a better sky"));
        // a good day stays
        assertEquals("", Planner.preferWeather(p, (shot, t) -> {
            Weather.Hour h = new Weather.Hour();
            h.timeMs = t;
            return h;
        }, A7C, SEVILLE));
    }

    /** 5.0.2 (owner's Seville plan, six of eight left out): when the whole line is behind buildings, a spot just beside it. */
    @Test public void aBlockedLineStepsJustBesideIt() {
        Planner.Plan first = Planner.assemble(Collections.singletonList(torre(Spots.HORIZON, false)), FIRST, 5, A7C, SEVILLE,
                new ArrayList<>(), null);
        double line = first.shots.get(0).spot().bearing;
        // nothing on the line itself is clear (any distance, any day: the line turns under half a degree a day)
        Planner.Plan p = Planner.assemble(Collections.singletonList(torre(Spots.HORIZON, false)), FIRST, 5, A7C, SEVILLE,
                new ArrayList<>(), (idea, s) -> Math.abs(FrameMath.diff(s.bearing, line)) > 1.2);
        assertEquals(String.join("\n", p.trace), 1, p.shots.size());
        double off = Math.abs(FrameMath.diff(p.shots.get(0).spot().bearing, line));
        assertTrue("beside the line, a little: " + off, off > 1.2 && off <= 3.6);
    }

    /** 5.0.2: a narrow street reads as "building" on the map's colours; the real outlines decide when they are known. */
    @Test public void outlinesDecideInsideABuilding() {
        assertTrue(!Ground.inBuilding(Ground.BUILDING, true, false));
        assertTrue(Ground.inBuilding(Ground.LAND, true, true));
        assertTrue(Ground.inBuilding(Ground.BUILDING, false, false));
        assertTrue(!Ground.inBuilding(Ground.LAND, false, false));
    }
}
