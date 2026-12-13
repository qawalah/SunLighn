package dev.qawalah.sunlighn;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import org.junit.Test;

/** Describe it's sums (6.3): the body in the gap between two subjects, and the sun and moon in one frame. Plain Java. */
public class OneShotTest {
    private static final TimeZone RIYADH = TimeZone.getTimeZone("Asia/Riyadh");

    private static long day(int y, int m, int d) {
        Calendar c = Calendar.getInstance(RIYADH);
        c.clear();
        c.set(y, m - 1, d, 0, 0, 0);
        return c.getTimeInMillis();
    }

    private static OneShot.Thing thing(String name, double lat, double lon, double h) {
        OneShot.Thing t = new OneShot.Thing();
        t.name = name;
        t.lat = lat;
        t.lon = lon;
        t.height = h;
        t.kind = 3;
        return t;
    }

    private static OneShot.Want want(int mode, double lo, double hi) {
        OneShot.Want w = new OneShot.Want();
        w.mode = mode;
        w.sits = Spots.HORIZON;
        w.lo = lo;
        w.hi = hi;
        w.lensLo = 14;
        w.lensHi = 200;
        return w;
    }

    @Test public void betweenStandsOnTheLineThroughTheGap() {
        OneShot.Thing a = thing("A", 24.7136, 46.6753, 100), b = thing("B", 24.7163, 46.6753, 100);   // 300 m apart, north-south
        List<OneShot.Found> f = OneShot.between(want(OneShot.BETWEEN, 0, 5), a, b, false, day(2027, 1, 1), 30);
        assertFalse("days found", f.isEmpty());
        double mLat = (a.lat + b.lat) / 2, mLon = (a.lon + b.lon) / 2;
        for (OneShot.Found x : f) {
            double toGap = Astro.bearing(x.youLat, x.youLon, mLat, mLon);
            assertTrue("the gap is towards the sun", Math.abs(FrameMath.diff(toGap, x.bodyAz)) < 0.5);
            double ta = FrameMath.diff(Astro.bearing(x.youLat, x.youLon, a.lat, a.lon), toGap);
            double tb = FrameMath.diff(Astro.bearing(x.youLat, x.youLon, b.lat, b.lon), toGap);
            assertTrue("A and B either side", ta * tb < 0);
            assertTrue("within reach on foot", x.dist <= Planner.ON_FOOT_MAX + 1);
            assertTrue("both in the picture", Math.abs(ta - tb) < FrameMath.fovH(x.focal, false));
        }
    }

    @Test public void betweenSkipsSubjectsInLine() {
        // A and B on the east-west line, the sun setting due west at the equinox: B stands behind A, no gap
        OneShot.Thing a = thing("A", 24.7136, 46.6753, 100), b = thing("B", 24.7136, 46.6723, 100);
        List<OneShot.Found> f = OneShot.between(want(OneShot.BETWEEN, 0, 2), a, b, false, day(2027, 3, 20), 2);
        assertTrue("no gap to put it in: " + f.size(), f.isEmpty());
    }

    @Test public void togetherKeepsBothInTheFrame() {
        OneShot.Thing s = thing("Tower", 24.7136, 46.6753, 300);
        List<OneShot.Found> all = new ArrayList<>();
        OneShot.Want w = want(OneShot.TOGETHER, 0, 3);
        all.addAll(OneShot.together(w, s, false, day(2027, 1, 1), 365));
        all.addAll(OneShot.together(w, s, true, day(2027, 1, 1), 365));
        assertFalse("days found", all.isEmpty());
        for (OneShot.Found x : all) {
            assertTrue("the moon up", x.otherAlt > 0.5);
            assertTrue("the moon seen", x.lit >= 0.02);
            assertTrue("in the frame across", Math.abs(FrameMath.diff(x.otherAz, x.bodyAz)) <= 0.8 * FrameMath.fovH(x.focal, false) + 1e-6);
            assertTrue("in the frame up and down", Math.abs(x.otherAlt - x.alt) <= 0.8 * FrameMath.fovV(x.focal, false) + 1e-6);
            assertTrue("the lens in range", x.focal >= 14 && x.focal <= 200);
        }
    }

    @Test public void runsKeepDaysInARowTogether() {
        OneShot.Thing a = thing("A", 24.7136, 46.6753, 100), b = thing("B", 24.7163, 46.6753, 100);
        List<OneShot.Found> f = OneShot.between(want(OneShot.BETWEEN, 0, 5), a, b, false, day(2027, 1, 1), 30);
        List<List<OneShot.Found>> runs = OneShot.runs(f, RIYADH);
        int n = 0;
        for (List<OneShot.Found> r : runs) n += r.size();
        assertTrue(n == f.size() && runs.size() < f.size());
    }
}
