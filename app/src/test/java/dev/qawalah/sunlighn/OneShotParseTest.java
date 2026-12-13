package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.TimeZone;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Describe it (6.3): Claude's answer read back (org.json is Android's, so Robolectric). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class OneShotParseTest {
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Riyadh");
    private static final long TODAY = 1798000000000L;

    @Test public void parseReadsBetween() throws Exception {
        String json = "{\"question\":\"\",\"options\":[],\"mode\":\"between\",\"said\":\"The sun setting between the two towers.\","
                + "\"subjects\":[{\"name\":\"Kingdom Centre\",\"lat\":24.71137,\"lon\":46.67437,\"kind\":\"tower\",\"height_m\":302,"
                + "\"height_sure\":true,\"wiki\":\"Kingdom Centre\"},{\"name\":\"Al Faisaliah\",\"lat\":24.69040,\"lon\":46.68520,"
                + "\"kind\":\"tower\",\"height_m\":267,\"height_sure\":true,\"wiki\":\"\"}],\"body\":\"sun\",\"sits\":\"horizon\","
                + "\"side\":\"behind_subject\",\"light\":\"sunset\",\"height_low\":0,\"height_high\":5,\"lens_low_mm\":10,"
                + "\"lens_high_mm\":600,\"from\":\"\",\"days\":365,\"drone\":false}";
        OneShotClaude.Answer a = OneShotClaude.parse(json, new double[]{24, 200}, TODAY, TZ, false);
        assertEquals(OneShot.BETWEEN, a.want.mode);
        assertEquals(2, a.want.things.size());
        assertEquals(Spots.SETS, a.want.light);
        assertEquals(24, a.want.lensLo, 1e-9);     // brought into the cameras' range
        assertEquals(200, a.want.lensHi, 1e-9);
        assertEquals(302, a.want.things.get(0).height, 1e-9);
        assertTrue(a.question.isEmpty());
    }

    @Test public void parseQuestion() throws Exception {
        String json = "{\"question\":\"Which city?\",\"options\":[\"Riyadh\",\"Jeddah\"],\"mode\":\"subject\",\"said\":\"\","
                + "\"subjects\":[],\"body\":\"sun\",\"sits\":\"horizon\",\"side\":\"behind_subject\",\"light\":\"any\","
                + "\"height_low\":0,\"height_high\":6,\"lens_low_mm\":24,\"lens_high_mm\":200,\"from\":\"\",\"days\":365,\"drone\":false}";
        OneShotClaude.Answer a = OneShotClaude.parse(json, new double[]{24, 200}, TODAY, TZ, false);
        assertNull(a.want);
        assertEquals("Which city?", a.question);
        assertEquals(2, a.options.size());
    }

    @Test public void parseDefaultsTheYear() throws Exception {
        String json = "{\"question\":\"\",\"options\":[],\"mode\":\"between\",\"said\":\"\","
                + "\"subjects\":[{\"name\":\"A\",\"lat\":24.7,\"lon\":46.6,\"kind\":\"tower\",\"height_m\":100,\"height_sure\":false,\"wiki\":\"\"}],"
                + "\"body\":\"moon\",\"sits\":\"any_height\",\"side\":\"behind_you\",\"light\":\"any\",\"height_low\":0,\"height_high\":6,"
                + "\"lens_low_mm\":24,\"lens_high_mm\":200,\"from\":\"\",\"days\":0,\"drone\":false}";
        OneShotClaude.Answer a = OneShotClaude.parse(json, new double[]{24, 200}, TODAY, TZ, false);
        assertEquals("between needs two subjects", OneShot.SUBJECT, a.want.mode);
        assertEquals(TODAY, a.want.from);
        assertEquals(1, a.want.days);
        assertEquals(Spots.HEIGHT, a.want.sits);
        assertTrue(a.want.moon);
    }

    /** 6.12: "a full moon, high, the moon lit" keeps how full and how dark; with the sun, both are any. */
    @Test public void parseKeepsTheMoonsTerms() throws Exception {
        String json = "{\"question\":\"\",\"options\":[],\"mode\":\"subject\",\"said\":\"A full moon high beside the flag pole's tip.\","
                + "\"subjects\":[{\"name\":\"Flag pole\",\"lat\":26.3,\"lon\":50.21,\"kind\":\"tower\",\"height_m\":50,\"height_sure\":false,\"wiki\":\"\"}],"
                + "\"body\":\"moon\",\"sits\":\"on_top\",\"side\":\"behind_subject\",\"light\":\"any\",\"moon_full\":\"full\",\"sky\":\"dark\",\"beside\":true,"
                + "\"height_low\":20,\"height_high\":40,\"lens_low_mm\":14,\"lens_high_mm\":72,\"from\":\"\",\"days\":365,\"drone\":false}";
        OneShot.Want w = OneShotClaude.parse(json, new double[]{14, 72}, TODAY, TZ, false).want;
        assertEquals(3, w.full);
        assertEquals(2, w.sky);
        assertEquals(0.97, w.minLit(), 1e-9);
        assertEquals(20, w.lo, 1e-9);
        assertEquals(40, w.hi, 1e-9);
        assertTrue("next to the tip", w.beside);
        OneShot.Want sun = OneShotClaude.parse(json.replace("\"body\":\"moon\"", "\"body\":\"sun\""), new double[]{14, 72}, TODAY, TZ, false).want;
        assertEquals(0, sun.sky);
        assertEquals(0, sun.full);
    }
}
