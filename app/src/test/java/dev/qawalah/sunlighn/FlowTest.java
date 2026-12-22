package dev.qawalah.sunlighn;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlowTest {
    @Test public void backStepsThenHomeThenLeaves() {
        Flow f = new Flow();
        f.start(Flow.BUILD);
        f.next();
        f.next();
        assertEquals(Flow.SHOT, f.current());
        assertTrue(f.back());
        assertEquals(Flow.COMPOSE, f.current());
        assertTrue(f.back());
        assertEquals(Flow.SUBJECT, f.current());
        assertTrue(f.back());
        assertEquals(Flow.HOME, f.tool);
        assertFalse(f.back());
    }

    @Test public void stepsPerTool() {
        assertArrayEquals(new int[]{1, 0, 2, 6}, Flow.steps(Flow.LINE));
        assertArrayEquals(new int[]{1, 5, 6}, Flow.steps(Flow.BUILD));
        assertEquals(0, Flow.steps(Flow.HOME).length);
        assertArrayEquals(new int[]{1, 9, 7, 6}, Flow.steps(Flow.FIND));  // 3.24.1: subject, the sun, where to stand, your shot
        assertArrayEquals(new int[]{8}, Flow.steps(Flow.NOW));
    }

    /** 3.24: Line up a street asks for a line: its first step is the far end. Now is one screen, named alone. */
    @Test public void titlesPerTool() {
        Flow f = new Flow();
        f.start(Flow.LINE);
        assertEquals("1 of 3 · The street", f.bar());
        f.start(Flow.FIND);
        assertEquals("1 of 3 · Your subject", f.bar());
        f.next();
        assertEquals("2 of 3 · The sun", f.bar());
        f.next();
        assertEquals("3 of 3 · Where to stand", f.bar());
        assertEquals(f.step, Flow.decode(f.encode()).step);
        f.start(Flow.NOW);
        assertEquals("Now", f.bar());
        assertTrue(f.back());
        assertEquals(Flow.HOME, f.tool);
        assertEquals(Flow.FIND, Flow.decode("4,0,1").tool);
        assertEquals("a 3.24.0 route (no sun step) keeps its place", Flow.SPOTS, Flow.decode("4,0,1").current());
        assertEquals(Flow.SUN, Flow.decode("4,0,1+").current());
        assertEquals(Flow.SUBJECT, Flow.decode("4,0,0").current());
        assertEquals(Flow.HOME, Flow.decode("6,0,0").tool);
    }

    @Test public void nextStopsAtLast() {
        Flow f = new Flow();
        f.start(Flow.BUILD);
        f.go(Flow.SHOT);
        assertFalse(f.next());
        assertEquals(Flow.SHOT, f.current());
    }

    @Test public void encodeRoundTrip() {
        Flow f = new Flow();
        f.start(Flow.LINE);
        f.moon = true;
        f.step = 2;
        Flow g = Flow.decode(f.encode());
        assertEquals(Flow.LINE, g.tool);
        assertTrue(g.moon);
        assertEquals(2, g.step);
        assertEquals(Flow.HOME, Flow.decode("x").tool);
        assertFalse(Flow.decode(null).moon);
        assertEquals(Flow.HOME, Flow.decode(null).tool);
        assertEquals(2, Flow.decode("3,0,9").step);
    }

    /** A Where to stand route saved before 3.6 opens Build the shot at the same place. */
    @Test public void oldWhereToStandOpensBuildTheShot() {
        Flow f = Flow.decode("2,1,1");             // How you want it
        assertEquals(Flow.BUILD, f.tool);
        assertTrue(f.moon);
        assertEquals(Flow.COMPOSE, f.current());
        assertEquals(Flow.COMPOSE, Flow.decode("2,0,2").current());   // the spots
        assertEquals(Flow.SHOT, Flow.decode("2,0,3").current());
        assertEquals(Flow.SUBJECT, Flow.decode("2,0,0").current());
    }

    @Test public void goJumpsToStep() {
        Flow f = new Flow();
        f.start(Flow.LINE);
        f.go(Flow.SHOT);
        assertEquals(3, f.step);
    }

    @Test public void barText() {
        Flow f = new Flow();
        f.start(Flow.BUILD);
        f.next();
        assertEquals("2 of 2 · Build it", f.bar());
    }

    /** 6.25 (review W1): a branch counts on from the Shot planner's question, through every branch. */
    @Test public void branchesCountOnFromTheQuestion() {
        Flow f = new Flow();
        f.start(Flow.ONE);
        assertEquals("Shot planner", f.bar());
        f.branch(Flow.FIND, Flow.SUBJECT);
        assertEquals("2 of 4 · Your subject", f.bar());
        f.next();
        f.next();
        assertEquals("4 of 4 · Where to stand", f.bar());
        Flow d = new Flow();
        d.start(Flow.ONE);
        d.branch(Flow.AI, Flow.DESCRIBE);
        assertEquals("2 of 3 · Describe it", d.bar());
        d.branch(Flow.FIND, Flow.SPOTS);
        assertEquals("3 of 3 · Where to stand", d.bar());
        d.next();
        assertEquals("Your shot", d.bar());
    }

    /** 6.40: a street whose two ends the app placed goes from the street to its times, and Back comes back to the street. */
    @Test public void aPlacedStreetSkipsYourSpot() {
        Flow f = new Flow();
        f.start(Flow.ONE);
        f.branch(Flow.LINE, Flow.SUBJECT);
        assertEquals("2 of 4 · The street", f.bar());
        f.placed = true;
        assertEquals("2 of 3 · The street", f.bar());
        f.go(Flow.WHEN);
        assertEquals("3 of 3 · When", f.bar());
        assertTrue(f.back());
        assertEquals(Flow.SUBJECT, f.current());
        assertEquals("the question's answer", Flow.LINE, f.answer());
        // from Describe it, which comes in at the times: Back is Describe it
        Flow d = new Flow();
        d.start(Flow.ONE);
        d.branch(Flow.AI, Flow.DESCRIBE);
        d.placed = true;
        d.branch(Flow.LINE, Flow.WHEN);
        assertEquals("3 of 3 · When", d.bar());
        assertTrue(d.back());
        assertEquals(Flow.DESCRIBE, d.current());
    }

    /** 6.0: Compose it myself leaves How you want it for Build the shot; Back from its first step comes back. */
    @Test public void composeBranchBacksToHowYouWantIt() {
        Flow f = new Flow();
        f.start(Flow.FIND);
        f.next();                                   // How you want it
        f.branch(Flow.BUILD, Flow.COMPOSE);
        assertEquals(Flow.BUILD, f.tool);
        assertEquals(Flow.COMPOSE, f.current());
        assertTrue(f.branched());
        f.next();                                   // Your shot
        assertTrue(f.back());
        assertEquals(Flow.COMPOSE, f.current());
        assertTrue(f.back());
        assertEquals(Flow.FIND, f.tool);
        assertEquals(Flow.SUN, f.current());
        assertFalse(f.branched());
    }

    /** 6.0: It's a street turns Your subject into Line up a street's far end; Back returns to Your subject. */
    @Test public void streetBranchBacksToYourSubject() {
        Flow f = new Flow();
        f.start(Flow.FIND);
        f.branch(Flow.LINE, Flow.SUBJECT);
        assertEquals(Flow.LINE, f.tool);
        f.next();
        f.back();
        assertEquals(Flow.LINE, f.tool);
        f.back();
        assertEquals(Flow.FIND, f.tool);
        assertEquals(Flow.SUBJECT, f.current());
        assertTrue(f.back());
        assertEquals(Flow.HOME, f.tool);
    }

    @Test public void branchSurvivesARestart() {
        Flow f = new Flow();
        f.moon = true;
        f.start(Flow.FIND);
        f.next();
        f.next();                                   // Where to stand
        f.branch(Flow.BUILD, Flow.COMPOSE);
        Flow g = Flow.decode(f.encode());
        assertEquals(Flow.BUILD, g.tool);
        assertTrue(g.moon);
        assertEquals(Flow.COMPOSE, g.current());
        g.back();
        assertEquals(Flow.FIND, g.tool);
        assertEquals(Flow.SPOTS, g.current());
        // a 5.x route still reads as before
        assertEquals(Flow.SPOTS, Flow.decode("4,0,2+").current());
        assertFalse(Flow.decode("4,0,2+").branched());
    }

    @Test public void startClearsABranch() {
        Flow f = new Flow();
        f.start(Flow.FIND);
        f.branch(Flow.LINE, Flow.SUBJECT);
        f.start(Flow.BUILD);
        assertFalse(f.branched());
        f.back();
        assertEquals(Flow.HOME, f.tool);
    }

    /** 6.1: Plan one shot asks first; each answer is a branch, and a branch inside a branch walks back level by level. */
    @Test public void theQuestionThenNestedBranches() {
        Flow f = new Flow();
        f.start(Flow.ONE);
        assertEquals("Shot planner", f.bar());
        f.branch(Flow.FIND, Flow.SUBJECT);
        f.next();
        f.next();                                   // Where to stand
        f.branch(Flow.BUILD, Flow.COMPOSE);         // its Build the shot
        Flow g = Flow.decode(f.encode());           // kept over a restart
        assertEquals(Flow.BUILD, g.tool);
        g.back();
        assertEquals(Flow.SPOTS, g.current());
        g.back();
        g.back();
        assertEquals(Flow.SUBJECT, g.current());
        g.back();
        assertEquals(Flow.ONE, g.tool);
        assertEquals(Flow.ASK, g.current());
        g.back();
        assertEquals(Flow.HOME, g.tool);
    }

    @Test public void whereIllStandIsTwoSteps() {
        Flow f = new Flow();
        f.start(Flow.ONE);
        f.branch(Flow.STAND, Flow.YOU);
        assertEquals("2 of 3 · Your spot", f.bar());
        assertEquals(Flow.STAND, Flow.decode(f.encode()).tool);
        assertTrue(f.next());                         // 6.32: then what to look at
        assertEquals("3 of 3 · What to look at", f.bar());
        f.back();
        f.back();
        assertEquals(Flow.ASK, f.current());
    }

    @Test public void describeItIsTwoStepsThenYourShot() {
        Flow f = new Flow();
        f.start(Flow.ONE);
        f.branch(Flow.AI, Flow.DESCRIBE);
        assertEquals(Flow.DESCRIBE, f.current());
        assertTrue(f.next());
        assertEquals(Flow.FOUND, f.current());
        assertTrue(f.next());
        assertEquals(Flow.SHOT, f.current());
        Flow g = Flow.decode(f.encode());
        assertEquals(Flow.AI, g.tool);
        assertEquals(Flow.SHOT, g.current());
        g.back();
        g.back();
        assertEquals(Flow.DESCRIBE, g.current());
        g.back();
        assertEquals(Flow.ONE, g.tool);
        assertEquals(Flow.ASK, g.current());
    }

    @Test public void describeItsSubjectGoesToWhereToStand() {
        Flow f = new Flow();
        f.start(Flow.ONE);
        f.branch(Flow.AI, Flow.DESCRIBE);
        f.branch(Flow.FIND, Flow.SPOTS);
        assertEquals(Flow.SPOTS, f.current());
        f.back();
        assertEquals(Flow.AI, f.tool);
        assertEquals(Flow.DESCRIBE, f.current());
    }
}
