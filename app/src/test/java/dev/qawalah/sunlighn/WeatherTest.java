package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** 4.22: the forecast at a shot's hour, and what it means for the shot. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class WeatherTest {
    private static final String ANSWER = "{\"hourly\":{\"time\":[1766300400,1766304000,1766307600],"
            + "\"cloud_cover\":[5,60,100],\"cloud_cover_low\":[0,10,90],\"cloud_cover_mid\":[0,20,40],"
            + "\"cloud_cover_high\":[5,55,30],\"precipitation_probability\":[0,10,70],\"temperature_2m\":[18.4,17.2,15.9],"
            + "\"weather_code\":[0,2,61],\"visibility\":[24000,20000,null]}}";

    @Test public void readsOpenMeteosHours() throws Exception {
        Weather.Forecast f = Weather.parse(ANSWER);
        assertEquals(3, f.hours.size());
        Weather.Hour h = f.at(1766304000_000L + 20 * 60_000L);
        assertNotNull(h);
        assertEquals(60, h.cloud);
        assertEquals(55, h.high);
        assertEquals(-1, f.hours.get(2).visibility, 0);
        assertNull("beyond the forecast: nothing", f.at(1766307600_000L + 5 * 3_600_000L));
    }

    @Test public void saysWhatTheSkyMeansForTheShot() throws Exception {
        Weather.Forecast f = Weather.parse(ANSWER);
        Weather.Verdict clear = Weather.verdict(f.hours.get(0), false);
        assertEquals(1, clear.kind);
        assertTrue(clear.words.startsWith("Clear sky · 18\u00a0°C"));
        Weather.Verdict glow = Weather.verdict(f.hours.get(1), false);
        assertEquals("high clouds over a clear horizon may glow", 1, glow.kind);
        assertTrue(glow.words.startsWith("High clouds"));
        assertEquals("a moon behind high clouds is not a glow", 0, Weather.verdict(f.hours.get(1), true).kind);
        Weather.Verdict rain = Weather.verdict(f.hours.get(2), false);
        assertEquals(-1, rain.kind);
        assertTrue(rain.words.startsWith("Rain likely"));
    }
}
