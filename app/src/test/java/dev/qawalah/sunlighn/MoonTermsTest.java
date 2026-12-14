package dev.qawalah.sunlighn;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import org.junit.Test;

/**
 * 6.12 (owner: "a full moon, high, next to a flag pole's tip in Khobar, the moon lit" gave a 23% moon at 11:35 in the
 * day): how full the moon is and how dark the sky must be are kept by Find the spot's sums.
 */
public class MoonTermsTest {
    private static final double LAT = 26.30000, LON = 50.21000;   // Al Khobar

    private static long day(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Riyadh"));
        c.clear();
        c.set(y, m - 1, d);
        return c.getTimeInMillis();
    }

    private static Spots.Ask pole(double sunBelow) {
        Spots.Ask a = new Spots.Ask();
        a.sits = Spots.ON_TOP;
        a.height = 50;
        a.lo = 20;
        a.hi = 40;
        a.dMin = OneShot.NEAREST;
        a.dMax = 1500;
        a.sunBelow = sunBelow;
        return a;
    }

    private static List<Spots.Spot> year(Spots.Ask a, boolean rises, double minLit) {
        return Spots.find(true, LAT, LON, a, rises, day(2026, 12, 14), 365, minLit);
    }

    @Test public void withoutTheTermsADaytimeThinMoonComesBack() {
        boolean thinOrDay = false;
        for (boolean rises : new boolean[]{false, true})
            for (Spots.Spot s : year(pole(90), rises, 0))
                if (s.lit < 0.5 || Astro.sun(s.timeMs, LAT, LON)[1] > 0) thinOrDay = true;
        assertTrue("the bug as seen: a thin moon, or one in daylight", thinOrDay);
    }

    @Test public void aFullMoonInADarkSkyIsFullAndDark() {
        int n = 0;
        for (boolean rises : new boolean[]{false, true})
            for (Spots.Spot s : year(pole(Spots.SKY_SUN[2]), rises, Spots.FULL_LIT[3])) {
                n++;
                assertTrue("lit " + s.lit, s.lit >= Spots.FULL_LIT[3]);
                assertTrue("the sun at " + Astro.sun(s.timeMs, LAT, LON)[1], Astro.sun(s.timeMs, LAT, LON)[1] < -6);
                assertTrue("high: " + s.alt, s.alt >= 20 - 1e-6 && s.alt <= 40 + 1e-6);
            }
        assertTrue("a full moon high over Khobar comes many times a year: " + n, n >= 6);
    }

    @Test public void aSpotPickedByHandKeepsTheTermsToo() {
        Spots.Ask a = pole(Spots.SKY_SUN[2]);
        a.sits = Spots.HEIGHT;                           // any height in the range, from a spot 80 m east
        double[] at = Astro.destination(LAT, LON, 90, 80);
        Spots.Run r = Spots.at(true, LAT, LON, at[0], at[1], a, Spots.ANY, day(2026, 12, 14), 365, Spots.FULL_LIT[3],
                TimeZone.getTimeZone("Asia/Riyadh"));
        if (r == null) return;                           // none that way this year is an answer too
        for (Spots.Spot s : r.days) {
            assertTrue(s.lit >= Spots.FULL_LIT[3]);
            assertFalse(Astro.sun(s.timeMs, LAT, LON)[1] >= -6);
        }
    }

    /**
     * 6.12 (owner: "next to a flag pole, close to its tip"): beside, the body stands just clear of the subject's side as
     * drawn (half its width, its own radius and a gap), at the tip's height, not right behind it.
     */
    @Test public void besideTheTipIsJustClearOfItsSide() {
        Spots.Ask a = pole(Spots.SKY_SUN[2]);
        a.beside = true;
        a.width = FrameMath.KIND_WIDTHS[4] * 50;          // a tower, as the viewfinder draws it
        int n = 0;
        for (boolean rises : new boolean[]{false, true})
            for (Spots.Spot s : year(a, rises, Spots.FULL_LIT[3])) {
                n++;
                double toSubject = Astro.bearing(s.lat, s.lon, LAT, LON);
                double[] moon = Astro.moon(s.timeMs, s.lat, s.lon);
                double off = FrameMath.diff(moon[0], toSubject);
                double halfWidth = Math.toDegrees(Math.atan(a.width / 2 / s.dist));
                assertTrue("the moon right of the pole: " + off, off > 0);
                assertTrue("its edge clear of the pole's side: " + off + " vs " + halfWidth,
                        off - FrameMath.BODY_RADIUS > halfWidth + 0.1);
                assertTrue("and close to it: " + off, off - FrameMath.BODY_RADIUS < halfWidth + 0.5);
                double tip = Math.toDegrees(Math.atan((50 - FrameMath.EYE) / s.dist));
                assertTrue("about the tip's height: " + moon[1] + " vs " + tip, Math.abs(moon[1] - tip) < 1.0);
            }
        assertTrue(n >= 6);
    }

    @Test public void rightBehindIsOnTheLine() {
        Spots.Ask a = pole(90);
        for (Spots.Spot s : year(a, false, 0)) {
            double off = FrameMath.diff(Astro.moon(s.timeMs, s.lat, s.lon)[0], Astro.bearing(s.lat, s.lon, LAT, LON));
            assertTrue("on the line: " + off, Math.abs(off) < 0.3);
        }
    }
}
