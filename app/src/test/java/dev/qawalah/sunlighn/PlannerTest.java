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

    @Test public void aLandmarksOtherNameInBracketsIsLeftOut() {
        assertEquals("Big Ben", Planner.plainName(" Big Ben (Elizabeth Tower) "));
        assertEquals("(Untitled)", Planner.plainName("(Untitled)"));
        assertEquals("St Paul's", Planner.plainName("St Paul's"));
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
        // 4.11: the plan in time order, sun and moon together
        java.util.List<Planner.Shot> t = p.byTime();
        assertEquals(p.shots.size(), t.size());
        for (int k = 1; k < t.size(); k++) assertTrue(t.get(k - 1).spot().timeMs <= t.get(k).spot().timeMs);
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

    @Test public void yourPlansKeepTheirTimesAndDays() throws Exception {
        String day1 = Planner.date(FIRST + 3600000L, LONDON), day3 = Planner.date(FIRST + 2 * Spots.DAY + 3600000L, LONDON);
        Planner.Answer a = Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"busy\":["
                + "{\"date\":\"" + day1 + "\",\"from\":\"19:30\",\"to\":\"23:30\",\"what\":\"Dinner cruise\"},"
                + "{\"date\":\"tomorrow\",\"from\":\"\",\"to\":\"\",\"what\":\"bad\"}],\"ideas\":["
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,\"body\":\"sun\","
                + "\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":2,\"height_high\":8,"
                + "\"lens_low_mm\":24,\"lens_high_mm\":200,\"why\":\"\",\"day\":\"" + day3 + "\",\"from_plan\":true}]}", 0);
        assertEquals("a date that cannot be read is dropped", 1, a.busy.size());
        Planner.Idea i = a.ideas.get(0);
        assertEquals(day3, i.day);
        assertTrue(i.fromPlan);
        long[] cruise = Planner.busyMs(a.busy.get(0), LONDON);
        assertNotNull(cruise);
        assertEquals("19:30 to 23:30", 4 * 3600000L, cruise[1] - cruise[0]);

        // their own day wins; with no day, the first evening; the cruise takes the first evening
        Planner.Plan own = Planner.assemble(new ArrayList<>(a.ideas), FIRST, 5, new double[]{14, 200}, LONDON, new ArrayList<>());
        assertEquals(day3, Planner.date(own.shots.get(0).spot().timeMs, LONDON));
        i.day = "";
        Planner.Plan noDay = Planner.assemble(new ArrayList<>(a.ideas), FIRST, 5, new double[]{14, 200}, LONDON, new ArrayList<>());
        assertEquals(day1, Planner.date(noDay.shots.get(0).spot().timeMs, LONDON));
        assertTrue("the first evening's shot is in the cruise", noDay.shots.get(0).spot().timeMs > cruise[0] - Planner.BUSY_MARGIN);
        Planner.Plan busy = Planner.assemble(new ArrayList<>(a.ideas), FIRST, 5, new double[]{14, 200}, LONDON, a.busy);
        long t = busy.shots.get(0).spot().timeMs;
        assertTrue("never in the cruise, with half an hour round it",
                t < cruise[0] - Planner.BUSY_MARGIN || t > cruise[1] + Planner.BUSY_MARGIN);
        assertEquals(1, busy.busy.size());
        assertEquals("Dinner cruise", busy.busyWhat.get(0));
    }

    @Test public void thePromptCarriesYourPlans() {
        Planner.Request r = new Planner.Request();
        r.city = "Paris";
        r.tz = TimeZone.getTimeZone("Europe/Paris");
        r.firstDay = Planner.midnight(1811808000000L, r.tz);
        r.camera = Cameras.usualPhone();
        r.plans = "Louvre Tuesday morning";
        String s = Planner.prompt(r, java.util.Locale.ENGLISH);
        assertTrue(s.contains("Louvre Tuesday morning"));
        assertTrue(s.contains("busy"));
        assertTrue(s.contains("from_plan"));
        r.plans = "";
        assertFalse(Planner.prompt(r, java.util.Locale.ENGLISH).contains("from_plan"));
    }

    @Test public void aWrongHeightIsSaidAndCanBeSet() throws Exception {
        Planner.Answer a = Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"busy\":[],\"ideas\":["
                + "{\"name\":\"NCB Tower\",\"lat\":21.4858,\"lon\":39.1925,\"kind\":\"building\",\"height_m\":235,\"height_sure\":false,"
                + "\"body\":\"sun\",\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":3,"
                + "\"height_high\":6,\"lens_low_mm\":14,\"lens_high_mm\":200,\"why\":\"\",\"day\":\"\",\"from_plan\":false},"
                + "{\"name\":\"Big Ben\",\"lat\":51.5007,\"lon\":-0.1246,\"kind\":\"tower\",\"height_m\":96,\"height_sure\":true,"
                + "\"body\":\"sun\",\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":3,"
                + "\"height_high\":6,\"lens_low_mm\":14,\"lens_high_mm\":200,\"why\":\"\",\"day\":\"\",\"from_plan\":false}]}", 0);
        assertEquals("estimate", a.ideas.get(0).heightFrom);
        assertEquals("claude", a.ideas.get(1).heightFrom);
        TimeZone riyadh = TimeZone.getTimeZone("Asia/Riyadh");
        long first = Planner.midnight(1811808000000L, riyadh);
        Planner.Plan p = Planner.assemble(new ArrayList<>(a.ideas.subList(0, 1)), first, 5, new double[]{14, 200}, riyadh, new ArrayList<>());
        Planner.Shot s = p.shots.get(0);
        double far = s.spot().dist;
        assertTrue(Planner.setHeight(s, 126, first, 5, new double[]{14, 200}));
        assertEquals("you", s.idea.heightFrom);
        assertEquals(126, s.idea.height, 0.01);
        assertEquals("about half the height, about half the distance", far * 126 / 235, s.spot().dist, far * 0.15);
    }

    @Test public void severalCamerasAndWhichToTake() {
        Cameras.Camera gh4 = new Cameras.Camera();
        gh4.name = "GH4";
        gh4.sensor = 2;                                        // Micro Four Thirds: 2x
        gh4.lenses = Cameras.parseLenses("12-35");
        Cameras.Camera a7c = new Cameras.Camera();
        a7c.name = "A7C";
        a7c.lenses = Cameras.parseLenses("100-400");
        java.util.List<Cameras.Camera> both = Arrays.asList(gh4, a7c);
        assertArrayEquals(new double[]{24, 400}, Cameras.range(both), 0.01);
        assertSame(gh4, Cameras.forLens(both, 50));
        assertEquals("25 mm on GH4 (50 mm full frame)", gh4.say(50));
        assertSame(a7c, Cameras.forLens(both, 200));
        assertEquals("200 mm on A7C", a7c.say(200));
        assertSame("the gap: the nearest", a7c, Cameras.forLens(both, 90));
        assertEquals("2.4x zoom", Cameras.usualPhone().say(57.6));
        Planner.Request r = new Planner.Request();
        r.cameras = both;
        r.camera = gh4;
        assertArrayEquals(new double[]{24, 400}, r.range(), 0.01);
        assertTrue(r.cameraWords().contains("GH4 (Micro Four Thirds, 12-35 mm); A7C"));
    }

    @Test public void aSpotABuildingHidesIsNotSuggested() {
        java.util.List<Planner.Idea> one = new ArrayList<>(Arrays.asList(bigBen(false, Spots.SETS)));
        Planner.Plan open = Planner.assemble(one, FIRST, 5, new double[]{14, 200}, LONDON, new ArrayList<>());
        long first = open.shots.get(0).spot().timeMs;
        // the first evening's spot has a building in the way: the next evening is chosen
        Planner.Plan p = Planner.assemble(one, FIRST, 5, new double[]{14, 200}, LONDON, new ArrayList<>(),
                (i, sp) -> Math.abs(sp.timeMs - first) > 3600000L);
        assertTrue(p.shots.get(0).spot().timeMs > first + 12 * 3600000L);
        // every spot hidden: left out, and why
        Planner.Plan none = Planner.assemble(one, FIRST, 5, new double[]{14, 200}, LONDON, new ArrayList<>(), (i, sp) -> false);
        assertTrue(none.shots.isEmpty());
        assertTrue(none.leftOut.get(0)[1].contains("on water, inside a building or behind one"));
        // what counts: the top for On top, the middle for Middle
        Buildings.Cover low = new Buildings.Cover(40, 11, 60, false, false);
        assertFalse(Buildings.blocks(low, 96, Spots.ON_TOP));
        assertTrue(Buildings.blocks(low, 96, Spots.MIDDLE));
        assertTrue(Buildings.blocks(new Buildings.Cover(40, 11, 99, false, true), 96, Spots.ON_TOP));
        assertFalse(Buildings.blocks(null, 96, Spots.ON_TOP));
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

    /**
     * 4.11.1 (owner: "still suggesting places in the water"): a spot ruled out on the first pass (the day of their own plans)
     * is not picked on the second unchecked, and a day found unfit is not offered under Another day.
     */
    @Test public void aSpotRuledOutStaysOut() {
        Planner.Plan open = Planner.assemble(java.util.Collections.singletonList(bigBen(false, Spots.SETS)), FIRST, 6,
                new double[]{24, 200}, LONDON, new ArrayList<>(), null);
        assertFalse(open.shots.isEmpty());
        final long wet = open.shots.get(0).spot().timeMs;     // say this day's spot is on water
        Planner.Idea i = bigBen(false, Spots.SETS);
        i.day = Planner.date(wet, LONDON);                   // and it is the day of their plans: the first pass looks there
        Planner.Plan p = Planner.assemble(java.util.Collections.singletonList(i), FIRST, 6, new double[]{24, 200}, LONDON,
                new ArrayList<>(), (idea, sp) -> sp.timeMs != wet);
        assertFalse(p.shots.isEmpty());
        assertTrue("not the spot on water", p.shots.get(0).spot().timeMs != wet);
        for (Spots.Spot d : p.shots.get(0).days) assertTrue("not offered again", d.timeMs != wet);
    }

    /** 5.10 (owner: "it says sun while it's a moon shot"): a shot turned to the moon after planning reopens as the moon's. */
    @Test public void aShotChangedToTheMoonReopensAsTheMoon() {
        Planner.Idea kept = new Planner.Idea();
        kept.name = "Big Ben";
        kept.lat = 51.5007;
        kept.lon = -0.1246;
        kept.height = 96;
        kept.moon = false;
        Trip.Line l = new Trip.Line("m1", "Big Ben", 51.4990, -0.1300, 51.5007, -0.1246, 0);
        l.moon = true;
        l.timeMs = 1_797_000_000_000L;
        Planner.fromLine(l, kept, l.timeMs - 86_400_000L, 3, new double[]{24, 120}, false);
        assertTrue(kept.moon);
        assertFalse(kept.behindYou);
    }

    /** 5.15 (owner: a 0% lit moon shot asked "make it later" got the whole plan): a thin moon shot reopens on its edit page. */
    @Test public void aThinMoonShotStillReopens() {
        long t = 1_797_000_000_000L;
        while (Astro.moonLit(t) > 0.05) t += 3_600_000L;      // the next new moon
        Trip.Line l = new Trip.Line("thin", "Water tower", 26.2950, 50.2050, 26.2900, 50.2200, 0);
        l.moon = true;
        l.timeMs = t;
        Planner.Shot s = Planner.fromLine(l, null, t - 86_400_000L, 3, new double[]{24, 120}, false);
        assertNotNull(s);
        assertEquals("thin", s.lineId);
        assertEquals(0, s.idea.minLit, 1e-9);
    }
}
