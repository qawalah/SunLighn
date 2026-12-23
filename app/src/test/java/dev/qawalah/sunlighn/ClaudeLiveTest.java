package dev.qawalah.sunlighn;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assume.assumeTrue;

import android.content.Context;

import com.anthropic.models.messages.OutputConfig;

import java.util.TimeZone;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * 6.43: how long Claude takes to read a shot and to choose a trip's shots at each effort, and what it answers: skipped unless
 * CLAUDE_LIVE is set (each run spends about eight of the day's requests).
 * {@code CLAUDE_LIVE=1 ./gradlew testDebugUnitTest --tests '*ClaudeLiveTest*' --rerun -i | grep CLAUDE}
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ClaudeLiveTest {
    private static final String[] WORDS = {"Full moon over Tower Bridge", "Sunset behind Big Ben", "The sun straight down Oxford Street at sunset"};

    @Test public void howLong() throws Exception {
        assumeTrue(System.getenv("CLAUDE_LIVE") != null);
        Context c = RuntimeEnvironment.getApplication();
        String key = Covers.key(c, Covers.CLAUDE);
        TimeZone london = TimeZone.getTimeZone("Europe/London"), paris = TimeZone.getTimeZone("Europe/Paris");
        long now = System.currentTimeMillis();
        for (OutputConfig.Effort e : new OutputConfig.Effort[]{OutputConfig.Effort.MEDIUM, OutputConfig.Effort.LOW}) {
            OneShotClaude.EFFORT = Planner.EFFORT = e;
            for (String w : WORDS) {
                long t = System.currentTimeMillis();
                String json = OneShotClaude.ask(key, OneShotClaude.prompt(w, 51.5074, -0.1278, "", new double[]{14, 72}, false, now, london, new java.util.ArrayList<>()));
                System.out.printf("CLAUDE %s %5.1f s %s%nCLAUDE    %s%n", e, (System.currentTimeMillis() - t) / 1000.0, w, json.replace('\n', ' '));
            }
            Planner.Request r = new Planner.Request();
            r.city = "Paris";
            r.lat = 48.8566;
            r.lon = 2.3522;
            r.tz = paris;
            r.days = 3;
            r.bodies = 2;
            r.firstDay = Planner.midnight(now + 5 * Spots.DAY, paris);
            long t = System.currentTimeMillis();
            Planner.Answer a = Planner.ask(key, r);
            double asked = (System.currentTimeMillis() - t) / 1000.0;
            Planner.Plan p = Planner.work(c, r, a, words -> { });
            System.out.printf("CLAUDE %s %5.1f s Paris: %d ideas, %d shots, %d left out%n", e, asked, a.ideas.size(), p.shots.size(), p.leftOut.size());
            for (Planner.Shot s : p.shots)
                System.out.printf("CLAUDE    %s %s%s h=%.0f %.0f..%.0f° %.0f m : %s%n", s.idea.moon ? "moon" : "sun", s.idea.name, s.idea.behindYou ? " (behind you)" : "",
                        s.idea.height, s.idea.lo, s.idea.hi, s.spot().dist, s.idea.why);
            for (String[] lo : p.leftOut) System.out.println("CLAUDE    left out " + lo[0] + ": " + lo[1]);
            assertNotNull(p);
        }
    }
}
