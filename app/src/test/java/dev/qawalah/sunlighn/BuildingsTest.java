package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Buildings that hide the sun (3.14): reading the tiles, heights, what the ray crosses, what is left out. */
public class BuildingsTest {
    private static final double LAT = 51.5, LON = -0.12;

    /** A square building w metres wide whose near side is d metres north of the origin, h tall. */
    private static Buildings.B square(double d, double w, double h) {
        return new Buildings.B(new double[]{-w / 2, w / 2, w / 2, -w / 2}, new double[]{d, d, d + w, d + w}, h, false);
    }

    private static Buildings.Area area(Buildings.B... bs) {
        List<Buildings.B> l = new ArrayList<>();
        for (Buildings.B b : bs) l.add(b);
        return new Buildings.Area(LAT, LON, 0, l);
    }

    private static double mLat() { return Math.toRadians(1) * FrameMath.EARTH_R; }

    @Test public void aBuildingInTheWayHidesBelowItsTop() {
        Buildings.Area a = area(square(100, 20, 31.6));
        Buildings.Hit h = Buildings.horizon(a, LAT, LON, 0, Double.NaN, Double.NaN);
        assertNotNull(h);
        assertEquals(100, h.dist, 0.01);
        assertEquals(Math.toDegrees(Math.atan2(30, 100)), h.alt, 0.01);   // 31.6 m less the eye's 1.6 m, 100 m off
        assertFalse(h.guessed);
        // Looking east, the building north is not in the way
        assertNull(Buildings.horizon(a, LAT, LON, 90, Double.NaN, Double.NaN));
    }

    @Test public void theHighestTopWinsNotTheNearest() {
        Buildings.Hit h = Buildings.horizon(area(square(50, 10, 5), square(300, 30, 120)), LAT, LON, 0, Double.NaN, Double.NaN);
        assertEquals(120, h.height, 1e-9);
        assertEquals(300, h.dist, 0.01);
    }

    @Test public void theSubjectsOwnBuildingAndYoursAreLeftOut() {
        Buildings.Area a = area(square(200, 20, 60));
        assertNull(Buildings.horizon(a, LAT, LON, 0, LAT + 210 / mLat(), LON));    // the subject point inside it
        assertNull(Buildings.horizon(a, LAT, LON, 0, LAT + 195 / mLat(), LON));    // 5 m in front: still its own
        assertNotNull(Buildings.horizon(a, LAT, LON, 0, LAT + 150 / mLat(), LON)); // 50 m in front: it hides the sun
        // You stand inside a building: it hides nothing
        assertNull(Buildings.horizon(area(square(-5, 10, 40)), LAT, LON, 0, Double.NaN, Double.NaN));
    }

    @Test public void theTilesFiveMetresMeansNotMapped() {
        double[] h = Buildings.height(5, 0);
        assertEquals(Buildings.GUESS, h[0], 0);
        assertEquals(1, h[1], 0);
        assertEquals(30, Buildings.height(30, 0)[0], 0);
        assertEquals(0, Buildings.height(30, 0)[1], 0);
        assertEquals(Buildings.GUESS, Buildings.height(Double.NaN, Double.NaN)[0], 0);
    }

    /** A real tile of Al Khobar (OpenFreeMap, zoom 14): 4530 buildings, the 30 m one where the tile says. */
    @Test public void readsARealTile() throws Exception {
        byte[] data;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("khobar-14-10476-6951.pbf")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
            data = o.toByteArray();
        }
        List<Buildings.Raw> all = Buildings.decode(data, 10476, 6951);
        assertEquals(4530, all.size());
        Buildings.Raw tall = null;
        int guessed = 0;
        for (Buildings.Raw r : all) {
            if (r.guessed) guessed++;
            if (r.height == 30) tall = r;
        }
        assertTrue("almost all heights are not mapped in Al Khobar", guessed > 4500);
        assertNotNull(tall);
        assertEquals(26.28431, tall.lat[0], 1e-5);
        assertEquals(50.19881, tall.lon[0], 1e-5);

        // Chosen round a spot in the tile and along a line: the near ones and the corridor, not the whole tile
        Buildings.Area a = Buildings.select(all, 26.285, 50.205, 240);
        assertTrue(a.list.size() > 50);
        assertTrue(a.list.size() < all.size() / 2);
    }

    @Test public void theTilesCoverRoundYouAndAlongTheLine() {
        List<int[]> t = Buildings.tiles(26.285, 50.205, 240);
        assertTrue(t.size() >= 1 && t.size() <= 8);
        boolean home = false;
        for (int[] q : t) if (q[0] == 10476 && q[1] == 6951) home = true;
        assertTrue(home);
        assertEquals(10476, Buildings.tileX(50.205));
        assertEquals(6951, Buildings.tileY(26.285));
    }

    // ---- a building between you and the subject (3.18) ----

    @Test public void aBuildingInFrontHidesTheSubjectsFoot() {
        // subject 100 m north; a 12 m building 40 m north: the line over its roof is 1.6 + 10.4 * 100 / 40 = 27.6 m up there
        Buildings.Cover c = Buildings.cover(area(square(40, 20, 12)), LAT, LON, LAT + 100 / mLat(), LON, 40);
        assertNotNull(c);
        assertEquals(40, c.dist, 0.01);
        assertEquals(27.6, c.hides, 0.01);
        assertFalse(c.whole);                            // a 40 m subject still shows above it
        c = Buildings.cover(area(square(40, 20, 12)), LAT, LON, LAT + 100 / mLat(), LON, 20);
        assertTrue(c.whole);                             // a 20 m one is hidden
        assertTrue(Buildings.coverWords(c).contains("hides the subject from here"));
    }

    @Test public void lowOrOffTheLineOrBeyondOrTheSubjectsOwnHideNothing() {
        double sLat = LAT + 100 / mLat();
        assertNull(Buildings.cover(area(square(40, 20, 1.5)), LAT, LON, sLat, LON, 30));        // below the eye
        assertNull(Buildings.cover(area(square(150, 20, 50)), LAT, LON, sLat, LON, 30));       // beyond the subject
        assertNull(Buildings.cover(area(square(95, 20, 50)), LAT, LON, sLat, LON, 30));        // the subject's own block
        Buildings.B aside = new Buildings.B(new double[]{30, 50, 50, 30}, new double[]{40, 40, 60, 60}, 40, false);
        assertNull(Buildings.cover(area(aside), LAT, LON, sLat, LON, 30));                     // off to one side
        assertNull(Buildings.cover(null, LAT, LON, sLat, LON, 30));
    }

    @Test public void aFloatingPartHidesOnlyWhatItsBandCovers() {
        // 6.38 (Ali, the London Eye in front of Big Ben): a capsule 131 m to 136 m up, 340 m along a 790 m line, hides a band
        // about 303 m to 315 m up at a 96 m subject: nothing of it
        double sLat = LAT + 790 / mLat();
        Buildings.B capsule = new Buildings.B(new double[]{-6, 6, 6, -6}, new double[]{340, 340, 346, 346}, 136, false, 0, 131);
        assertTrue(capsule.floats());
        assertNull(Buildings.cover(area(capsule), LAT, LON, sLat, LON, 96));
        assertNull(Buildings.cover(area(capsule), LAT, LON, sLat, LON, 0));             // a subject of no known height
        // the same part standing on the ground would hide it all
        assertTrue(Buildings.cover(area(square(340, 12, 136)), LAT, LON, sLat, LON, 96).whole);
        // a low deck 10 m to 20 m up, 40 m away, hides a band from 22.6 m at a 100 m subject: it counts
        Buildings.B deck = new Buildings.B(new double[]{-30, 30, 30, -30}, new double[]{40, 40, 50, 50}, 20, false, 0, 10);
        assertNotNull(Buildings.cover(area(deck), LAT, LON, LAT + 100 / mLat(), LON, 40));
        // the low sun passes beneath a floating part
        assertNull(Buildings.horizon(area(capsule), LAT, LON, 0, Double.NaN, Double.NaN));
    }

    @Test public void aFloatingPartsShadowStartsWhereItsFootsFalls() {
        double[][] h = Shadows.part(new double[]{0, 10, 10, 0}, new double[]{0, 0, 10, 10}, 10, 20, 180, 45);
        // the sun in the south at 45°: the foot's shadow 10 m north, the top's 20 m north
        double least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (double n : h[1]) { least = Math.min(least, n); most = Math.max(most, n); }
        assertEquals(10, least, 0.01);
        assertEquals(30, most, 0.01);
    }

    @Test public void aTallTowerByThePinIsTheSubjectItself() {
        // 5.13 (owner, Kingdom Centre "hidden" by a 302 m building: itself): the pin on the plaza, the tower 80 m in front
        double sLat = LAT + 2200 / mLat();
        assertNull(Buildings.cover(area(square(2100, 30, 302)), LAT, LON, sLat, LON, 302));
        // a low block 80 m in front of the same subject is not the subject: it still counts when it hides it
        Buildings.Cover low = Buildings.cover(area(square(2100, 30, 40)), LAT, LON, sLat, LON, 302);
        assertNotNull(low);                                   // still counted, but it hides only the foot
        assertFalse(Buildings.blocks(low, 302, Spots.ON_TOP));
        Buildings.Cover c = Buildings.cover(area(square(1000, 30, 200)), LAT, LON, sLat, LON, 302);
        assertNotNull(c);                                     // a tall tower far from the pin is another building
        // a short subject: a tall block 60 m in front is not its own
        assertNotNull(Buildings.cover(area(square(40, 20, 40)), LAT, LON, LAT + 100 / mLat(), LON, 20));
    }

    @Test public void anIgnoredSubjectIsKnownNearItsPin() {
        // 5.14: the planner's landmark point is rarely your pin: within 150 m counts
        String all = Buildings.ignoreKey(24.7113, 46.6744);
        assertTrue(Buildings.ignored(all, 24.7113, 46.6744));
        assertTrue(Buildings.ignored(all, 24.7113 + 100 / mLat(), 46.6744));
        assertFalse(Buildings.ignored(all, 24.7113 + 300 / mLat(), 46.6744));
        assertFalse(Buildings.ignored("", 24.7113, 46.6744));
    }

    @Test public void theTallestShadowOverTheSubjectWins() {
        double sLat = LAT + 200 / mLat();
        Buildings.Cover c = Buildings.cover(area(square(20, 10, 8), square(100, 10, 30)), LAT, LON, sLat, LON, 0);
        // near: 1.6 + 6.4 * 10 = 65.6; far: 1.6 + 28.4 * 2 = 58.4
        assertEquals(20, c.dist, 0.01);
        assertEquals(65.6, c.hides, 0.01);
        assertFalse(c.whole);                            // no height known: never "whole"
    }

    /** 4.11.1 (owner: "you're making spots inside buildings"): a spot inside an outline, or at its wall, is inside. */
    @Test public void aSpotInsideAnOutlineIsInside() {
        Buildings.Area a = area(square(50, 20, 12));                  // a block 50 to 70 m north, 20 m wide
        double[] in = Astro.destination(LAT, LON, 0, 60);
        double[] wall = Astro.destination(LAT, LON, 0, 49);
        double[] out = Astro.destination(LAT, LON, 0, 30);
        assertTrue(Buildings.standsIn(a, in[0], in[1], 2));
        assertTrue("a metre from the wall counts", Buildings.standsIn(a, wall[0], wall[1], 2));
        assertFalse(Buildings.standsIn(a, out[0], out[1], 2));
        assertFalse(Buildings.standsIn(null, in[0], in[1], 2));
    }

    /** 5.11: the subject's pin on a building takes that building's height; beside it, the nearest within the margin. */
    @Test public void theBuildingUnderAPinIsFound() {
        double lat = 26.28, lon = 50.20, d = 20 / 111195.0, dl = d / Math.cos(Math.toRadians(lat));
        Buildings.Raw tall = new Buildings.Raw(new double[]{lat, lat, lat + d, lat + d},
                new double[]{lon, lon + dl, lon + dl, lon}, 42, false);
        Buildings.Raw low = new Buildings.Raw(new double[]{lat + 3 * d, lat + 3 * d, lat + 4 * d, lat + 4 * d},
                new double[]{lon, lon + dl, lon + dl, lon}, 9, true);
        List<Buildings.Raw> all = new ArrayList<>();
        all.add(tall);
        all.add(low);
        assertTrue(Buildings.pick(all, lat + d / 2, lon + dl / 2, 6) == tall);
        assertTrue("4 m off its wall", Buildings.pick(all, lat + 3 * d - 4 / 111195.0, lon + dl / 2, 6) == low);
        assertNull("in the street between", Buildings.pick(all, lat + 2 * d, lon + dl / 2, 6));
    }
}
