package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** Line up a street (3.24): where along the street the sun clears what hides the far end. */
public class StreetTest {
    @Test public void offsetsRunFromBehindYouToTheFarEndWithYouAmongThem() {
        double[] o = Street.offsets(50, 100);
        assertEquals(-40, o[0], 1e-9);
        assertEquals(100, o[o.length - 1], 1e-9);
        boolean you = false;
        for (double x : o) you |= x == 0;
        assertTrue(you);
    }

    @Test public void stretchesWhereTheSunClears() {
        double[] off = {-40, -20, 0, 20, 40, 60, 80};
        double[] hide = {1, 1, 5, 5, 1, 1, 6};                    // a block near you, another at the end
        List<double[]> s = Street.clear(off, hide, 3);
        assertEquals(2, s.size());
        assertEquals(-40, s.get(0)[0], 1e-9);
        assertEquals(-20, s.get(0)[1], 1e-9);
        assertEquals(40, s.get(1)[0], 1e-9);
        assertEquals(60, s.get(1)[1], 1e-9);
        assertNull(Street.around(s));                             // hidden where you stand
        assertEquals(-20, Street.nearest(s), 1e-9);               // the nearest clear point, 20 m back
        assertTrue(Double.isNaN(Street.nearest(Street.clear(off, hide, 0.5))));
        assertEquals(0, Street.nearest(Street.clear(off, new double[]{0, 0, 0, 0, 0, 0, 0}, 3)), 1e-9);
    }

    /** 6.42: why a street has to wait: where the sun meets the horizon today, against where the street points. */
    @Test public void whyTheSunIsNotOnAStreetNow() {
        long dec = 1797984000000L, jun = dec - 183 * 86_400_000L;           // 2026-12-23 and late June, 00:00 UTC
        assertTrue(Street.outOfReach(51.515, -0.14, 262, dec).matches("sets \\d+° to the left"));
        assertTrue(Street.outOfReach(51.515, -0.14, 82, dec).matches("rises \\d+° to the right"));
        assertEquals("", Street.outOfReach(51.515, -0.14, 262, jun));       // it crosses it every day, higher up
        assertEquals("", Street.outOfReach(51.515, -0.14, 200, dec));
        assertTrue(Street.outOfReach(-33.87, 151.2, 262, jun).matches("sets \\d+° to the right"));
        assertEquals("", Street.outOfReach(-33.87, 151.2, 262, dec));
        assertEquals("", Street.outOfReach(78.2, 15.6, 262, dec));          // no sun at all
    }

    @Test public void words() {
        assertEquals("where you stand", Street.words(2));
        assertTrue(Street.words(120).endsWith("towards the far end"));
        assertTrue(Street.words(-40).endsWith("away from the far end"));
    }

    /** 6.39: a street from the map's stretches: the straight run through the point picked, its west end first. */
    @Test public void endsOfAStreet() {
        List<double[]> oxford = new java.util.ArrayList<>();      // west to east in four pieces, then a corner to the north
        double[] lon = {-0.1480, -0.1460, -0.1440, -0.1420, -0.1405};
        for (int i = 0; i < 4; i++) oxford.add(new double[]{51.5150 + i * 0.0001, lon[i], 51.5150 + (i + 1) * 0.0001, lon[i + 1]});
        oxford.add(new double[]{51.5154, -0.1405, 51.5200, -0.1404});
        double[] e = Street.ends(oxford, 51.5152, -0.1440);
        assertNotNull(e);
        assertEquals(-0.1480, e[1], 1e-6);
        assertEquals(-0.1405, e[3], 1e-6);
        assertNull(Street.ends(new java.util.ArrayList<>(), 51.5, -0.14));
    }
}
