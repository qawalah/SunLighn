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

/** The AI planner's own half (4.1): Claude's answer read back, and the sums that turn ideas into a plan. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlannerTest {
    private static final TimeZone LONDON = TimeZone.getTimeZone("Europe/London");
    // 2027-06-03, a week of long summer evenings
    private static final long FIRST = Planner.midnight(1811808000000L, LONDON);

    private static Planner.Idea bigBen(boolean moon, int light) {
        Planner.Idea i = new Planner.Idea();
        i.name = "Big Ben";
        i.lat = 51.5007;
        i.lon = -0.1246;
        i.height = 96;
        i.kind = 4;
        i.moon = moon;
        i.sits = Spots.ON_TOP;
        i.light = light;
        i.lo = 2;
        i.hi = 8;
        i.lensLo = 24;
        i.lensHi = 200;
        return i;
    }

    @Test public void readsClaudesAnswerAndKeepsItInRange() throws Exception {
        String json = "{\"question\":\"\",\"options\":[],\"note\":\"Two evenings by the river.\",\"ideas\":["
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,\"body\":\"moon\","
                + "\"sits\":\"middle\",\"side\":\"behind_you\",\"light\":\"sunrise\",\"height_low\":1,\"height_high\":6,"
                + "\"lens_low_mm\":50,\"lens_high_mm\":200,\"why\":\"Its face lit gold.\"},"
                + "{\"name\":\"\",\"lat\":1,\"lon\":1},"
                + "{\"name\":\"Nowhere\",\"lat\":120,\"lon\":0},"
                + "{\"name\":\"Shard\",\"lat\":51.5045,\"lon\":-0.0865,\"kind\":\"spaceship\",\"height_m\":-3}]}";
        Planner.Answer a = Planner.parse(json, 0);               // the sun only: a moon idea becomes the sun's
        assertEquals("Two evenings by the river.", a.note);
        assertEquals(2, a.ideas.size());
        Planner.Idea b = a.ideas.get(0);
        assertFalse(b.moon);
        assertTrue(b.behindYou);
        assertEquals(Spots.MIDDLE, b.sits);
        assertEquals(Spots.RISES, b.light);
        assertEquals(4, b.kind);
        Planner.Idea s = a.ideas.get(1);
        assertEquals("an unknown kind reads as a building", 0, s.kind == 3 ? 0 : s.kind);
        assertEquals(FrameMath.KIND_HEIGHTS[s.kind], s.height, 0.01);
    }

    @Test public void aQuestionComesBackWithItsAnswers() throws Exception {
        Planner.Answer a = Planner.parse("{\"question\":\"Which Portland?\",\"options\":[\"Oregon\",\"Maine\"],\"note\":\"\",\"ideas\":[]}", 2);
        assertEquals("Which Portland?", a.question);
        assertEquals(Arrays.asList("Oregon", "Maine"), a.options);
        assertTrue(a.ideas.isEmpty());
    }

    @Test public void everyShotIsWorkedOutByTheAppAndNoTwoShareAnHour() {
        List<Planner.Idea> ideas = new ArrayList<>();
        ideas.add(bigBen(false, Spots.SETS));
        ideas.add(bigBen(false, Spots.SETS));                    // the same evenings: it must take another day
        ideas.add(bigBen(false, Spots.SETS));
        Planner.Plan p = Planner.assemble(ideas, FIRST, 2, new double[]{14, 200});
        assertEquals("two evenings, two shots", 2, p.shots.size());
        assertEquals(1, p.leftOut.size());
        assertTrue(p.leftOut.get(0)[1].contains("another shot"));
        long a = p.shots.get(0).spot().timeMs, b = p.shots.get(1).spot().timeMs;
        assertTrue(Math.abs(a - b) >= Planner.APART);
        for (Planner.Shot s : p.shots) {
            Spots.Spot sp = s.spot();
            // the spot is the app's: the sun really is behind the subject from there, at the height asked
            double[] sun = Astro.sun(sp.timeMs, 51.5007, -0.1246);
            assertEquals(sp.alt, sun[1], 0.3);
            assertTrue(sp.alt >= 2 - 0.3 && sp.alt <= 8 + 0.3);
            double from = Astro.bearing(sp.lat, sp.lon, 51.5007, -0.1246);
            assertEquals(0, FrameMath.diff(from, sun[0]), 1.0);
            assertTrue(s.lens >= 14 && s.lens <= 200);
        }
    }

    @Test public void sunAndMoonAreTwoGroups() {
        List<Planner.Idea> ideas = new ArrayList<>();
        Planner.Idea moon = bigBen(true, Spots.ANY);
        moon.lo = 2;
        moon.hi = 20;
        ideas.add(moon);
        ideas.add(bigBen(false, Spots.ANY));
        Planner.Plan p = Planner.assemble(ideas, FIRST, 14, new double[]{24, 120});
        for (Planner.Shot s : p.group(true)) assertTrue(s.idea.moon);
        for (Planner.Shot s : p.group(false)) assertFalse(s.idea.moon);
        assertEquals(1, p.group(false).size());
    }

    @Test public void theCamerasLengthsWin() {
        Planner.Idea i = bigBen(false, Spots.SETS);
        i.lensLo = 300;
        i.lensHi = 600;
        assertArrayEquals(new double[]{24, 72}, Planner.lenses(i, new double[]{24, 72}), 0.01);   // a phone: no 300 mm
        i.lensLo = 35;
        i.lensHi = 50;
        assertArrayEquals(new double[]{35, 50}, Planner.lenses(i, new double[]{24, 72}), 0.01);
    }

    @Test public void anotherDayMovesTheShot() {
        Planner.Plan p = Planner.assemble(new ArrayList<>(Arrays.asList(bigBen(false, Spots.SETS))), FIRST, 5, new double[]{14, 200});
        Planner.Shot s = p.shots.get(0);
        assertTrue(s.days.size() >= 4);
        long before = s.spot().timeMs;
        Planner.pickDay(s, 3, new double[]{14, 200});
        assertTrue(s.spot().timeMs > before + 2 * Spots.DAY);
        Trip.Line l = Planner.line(s, "London");
        assertEquals(Flow.FIND, l.tool);
        assertEquals("London", l.city);
        assertEquals(s.spot().timeMs, l.timeMs);
        assertEquals("Big Ben", l.subjectName);
    }

    @Test public void thePromptLeavesTheSumsToTheApp() {
        Planner.Request r = new Planner.Request();
        r.city = "Lisbon";
        r.tz = TimeZone.getTimeZone("Europe/Lisbon");
        r.firstDay = Planner.midnight(1811808000000L, r.tz);
        r.days = 4;
        r.camera = Cameras.usualPhone();
        r.wishes = "Silhouettes";
        String s = Planner.prompt(r, java.util.Locale.ENGLISH);
        assertTrue(s.contains("Lisbon"));
        assertTrue(s.contains("4 days"));
        assertTrue(s.contains("Phone, zooms 0.5x 1x 3x"));
        assertTrue(s.contains("12 to 72 mm") || s.contains("14 to 72 mm"));
        assertTrue(s.contains("Never give times"));
        assertTrue(s.contains("Silhouettes"));
    }

    @Test public void camerasReadAndKeep() {
        assertArrayEquals(new double[]{0.5, 1, 3, 5}, Cameras.parseZooms("1, 0.5x, 3x, 5"), 0.001);
        assertNull(Cameras.parseZooms("none"));
        List<double[]> l = Cameras.parseLenses("24-70, 70–200mm, 50");
        assertEquals(3, l.size());
        assertArrayEquals(new double[]{70, 200}, l.get(1), 0.01);
        assertArrayEquals(new double[]{50, 50}, l.get(2), 0.01);
        Cameras.Camera c = new Cameras.Camera();
        c.name = "X-T5";
        c.sensor = 1;                                          // APS-C: 1.5x
        c.lenses = Cameras.parseLenses("18-55, 70-300");
        assertArrayEquals(new double[]{27, 400}, c.range(), 0.01);
        assertEquals("APS-C, 18-55 mm, 70-300 mm", c.describe());
        List<Cameras.Camera> back = Cameras.fromJson(Cameras.toJson(Arrays.asList(c, Cameras.usualPhone())).toString());
        assertEquals(2, back.size());
        assertEquals("X-T5", back.get(0).name);
        assertEquals(1, back.get(0).sensor);
        assertTrue(back.get(1).phone);
        assertArrayEquals(new double[]{14, 72}, back.get(1).range(), 0.01);
    }
}
