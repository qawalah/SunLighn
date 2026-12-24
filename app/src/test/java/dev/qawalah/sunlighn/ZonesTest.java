package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** 6.43: a city's time when nobody can be asked: from its country, only when that country keeps one time. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ZonesTest {
    @Test public void aCountryWithOneTimeNamesIt() {
        assertEquals("Europe/Paris", Zones.ofCountry("fr").getID());
        assertEquals("Asia/Riyadh", Zones.ofCountry("sa").getID());
        assertEquals("Europe/London", Zones.ofCountry("GB").getID());
    }

    @Test public void aCountryWithSeveralIsNotGuessed() {
        assertNull(Zones.ofCountry("us"));
        assertNull(Zones.ofCountry("es"));      // the Canaries keep an hour of their own
        assertNull(Zones.ofCountry(""));
        assertNull(Zones.ofCountry(null));
    }
}
