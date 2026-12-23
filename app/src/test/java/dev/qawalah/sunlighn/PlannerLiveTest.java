package dev.qawalah.sunlighn;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;

import java.util.TimeZone;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * 6.42: the planner's own half (places, land, buildings, forecast, sums) against the real network, with the ideas Claude gave
 * a trip to Paris, and how long each step took: skipped unless PLANNER_LIVE is set.
 * {@code PLANNER_LIVE=1 ./gradlew testDebugUnitTest --tests '*PlannerLiveTest*' --rerun -i | grep PLANNER}
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class PlannerLiveTest {
    private static Planner.Idea idea(String name, double lat, double lon, double h, boolean moon, int sits, boolean behindYou, int light, double lo, double hi) {
        Planner.Idea i = new Planner.Idea();
        i.name = name;
        i.lat = lat;
        i.lon = lon;
        i.height = h;
        i.moon = moon;
        i.sits = sits;
        i.behindYou = behindYou;
        i.light = light;
        i.lo = lo;
        i.hi = hi;
        i.lensLo = 14;
        i.lensHi = 72;
        return i;
    }

    @Test public void paris() throws Exception {
        assumeTrue(System.getenv("PLANNER_LIVE") != null);
        Context c = RuntimeEnvironment.getApplication();
        Buildings.enabled = true;
        Ground.enabled = true;
        Planner.fake = null;
        Planner.Answer a = new Planner.Answer();
        a.ideas.add(idea("Eiffel Tower", 48.8584, 2.2945, 330, false, Spots.ON_TOP, false, Spots.SETS, 12, 20));
        a.ideas.add(idea("Notre-Dame de Paris", 48.8530, 2.3499, 69, false, Spots.HORIZON, false, Spots.RISES, 0, 4));
        a.ideas.add(idea("Arc de Triomphe", 48.8738, 2.2950, 50, false, Spots.MIDDLE, false, Spots.SETS, 2, 8));
        a.ideas.add(idea("Sacré-Cœur", 48.8867, 2.3431, 83, false, Spots.HORIZON, true, Spots.RISES, 1, 6));
        a.ideas.add(idea("Eiffel Tower", 48.8584, 2.2945, 330, true, Spots.ON_TOP, false, Spots.ANY, 14, 30));
        a.ideas.add(idea("Louvre Pyramid", 48.8610, 2.3358, 21, false, Spots.HORIZON, true, Spots.SETS, 2, 6));
        a.ideas.add(idea("Dôme des Invalides", 48.8550, 2.3125, 107, false, Spots.ON_TOP, false, Spots.SETS, 5, 12));
        a.ideas.add(idea("Tour Montparnasse", 48.8421, 2.3220, 210, false, Spots.HORIZON, false, Spots.SETS, 0, 5));
        a.ideas.add(idea("Panthéon", 48.8462, 2.3460, 83, true, Spots.HORIZON, false, Spots.ANY, 0, 6));
        a.ideas.add(idea("July Column", 48.8532, 2.3692, 47, false, Spots.ON_TOP, false, Spots.RISES, 5, 14));
        a.ideas.add(idea("Pont Alexandre III", 48.8638, 2.3136, 17, false, Spots.HORIZON, false, Spots.SETS, 0, 5));
        a.ideas.add(idea("Tour Saint-Jacques", 48.8580, 2.3489, 54, false, Spots.ON_TOP, false, Spots.SETS, 6, 14));
        a.ideas.add(idea("Luxor Obelisk", 48.8655, 2.3212, 23, false, Spots.ON_TOP, false, Spots.SETS, 4, 12));
        Planner.Request r = new Planner.Request();
        r.city = "Paris";
        r.lat = 48.8566;
        r.lon = 2.3522;
        r.tz = TimeZone.getTimeZone("Europe/Paris");
        r.days = 3;
        r.firstDay = Planner.midnight(System.currentTimeMillis() + 5 * Spots.DAY, r.tz);
        final long t0 = System.currentTimeMillis();
        Planner.Plan p = Planner.work(c, r, a, words -> System.out.printf("PLANNER %5.1f s %s%n", (System.currentTimeMillis() - t0) / 1000.0, words));
        System.out.printf("PLANNER %5.1f s done: %d shots, %d left out%n", (System.currentTimeMillis() - t0) / 1000.0, p.shots.size(), p.leftOut.size());
        for (Planner.Shot s : p.shots) {
            double[] h = {0};
            String bad = Planner.problem(c, s.idea, s.spot(), h);
            System.out.printf("PLANNER   %s: %.0f m, %.0f%% hidden%s%n", s.idea.name, s.spot().dist, h[0] * 100, bad == null ? "" : " (" + bad + ")");
        }
        for (String[] lo : p.leftOut) System.out.println("PLANNER   left out " + lo[0] + ": " + lo[1]);
        assertTrue(p.shots.size() > 3);
    }
}
