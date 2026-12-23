package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** 6.42: water and land read from the real map: skipped unless GROUND_LIVE is set. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class GroundLiveTest {
    @Test public void theThamesIsWater() {
        assumeTrue(System.getenv("GROUND_LIVE") != null);
        Ground.enabled = true;
        double[][] water = {{51.50289, -0.1201}, {51.50684, -0.11739}, {51.50615, -0.12102}};   // the last two read as land before
        for (double[] w : water) assertEquals(w[0] + "," + w[1], Ground.WATER, Ground.at(w[0], w[1], "dev.qawalah.sunlighn"));
        assertEquals("the London Eye's pier", Ground.LAND, Ground.at(51.50314, -0.12041, "dev.qawalah.sunlighn"));
    }
}
