package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 6.58 (owner: "when selecting a mountain it assumed it was a tower … it was above sea level from point of standing"). */
public class PeakTest {
    @Test public void aMountainIsAPeak() {
        assertEquals(5, Places.kindOf("", "mountain", null, 0));          // Wikipedia's "Mountain in Saudi Arabia"
        assertEquals(5, Places.kindOf("", "hill", null, 0));
        assertEquals(5, Places.kindOf("natural", "peak", null, 0));
        assertEquals(4, Places.kindOf("man_made", "tower", null, 0));
        assertTrue(Places.peakName("Mount Fuji"));
        assertTrue(Places.peakName("Jabal Tuwaiq"));
        assertTrue(Places.peakName("Monte Rosa"));
        assertFalse(Places.peakName("Kingdom Centre"));
        assertFalse(Places.peakName("Montreal Tower"));
    }

    @Test public void aPeaksTopStandsOnItsSummit() {
        // you at 600 m, the summit 1600 m, the peak 700 m over the land round it: the top is 1000 m over your ground,
        // the foot 300 m (it was drawn from the summit up, 1600 m + 300 m)
        double rise = Heights.peakRise(1600, 600, 700);
        assertEquals(300 - FrameMath.EYE, rise, 1e-9);
        assertEquals(1000 - FrameMath.EYE, rise + 700, 1e-9);
    }

    @Test public void itsHeightIsOverTheLandRoundIt() {
        double[] round = {500, 520, 480, 900, 950, 510, 530, 490, 1000, 505, 515, 495};
        double h = Heights.prominence(1500, round);
        assertTrue("about 1000 m over the valleys: " + h, h > 980 && h < 1010);
    }
}
