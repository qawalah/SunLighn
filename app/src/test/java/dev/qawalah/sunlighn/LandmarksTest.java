package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Rect;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** 4.11: a real photo for each planned landmark, from Wikipedia and Commons, made alike. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LandmarksTest {
    private static final double LAT = 21.4858, LON = 39.1925;        // Jeddah's old town

    @Test public void articleNearTheLandmarkGivesItsPhoto() throws Exception {
        JSONObject o = new JSONObject("{\"query\":{\"pages\":["
                + "{\"index\":2,\"title\":\"Nasseef House\",\"pageimage\":\"Nasseef_House.jpg\",\"coordinates\":[{\"lat\":21.4835,\"lon\":39.1870}]},"
                + "{\"index\":1,\"title\":\"Nassif (disambiguation)\",\"pageimage\":\"Flag_of_X.svg\"}]}}");
        assertEquals("Nasseef_House.jpg", Landmarks.pickArticle(o, "Nasseef House", LAT, LON, true));
    }

    @Test public void articleFarAwayOrADrawingIsNot() throws Exception {
        JSONObject far = new JSONObject("{\"query\":{\"pages\":[{\"index\":1,\"title\":\"Nasseef House\",\"pageimage\":\"N.jpg\","
                + "\"coordinates\":[{\"lat\":24.7,\"lon\":46.7}]}]}}");
        assertNull("an article 800 km away is another place", Landmarks.pickArticle(far, "Nasseef House", LAT, LON, true));
        JSONObject drawing = new JSONObject("{\"query\":{\"pages\":[{\"index\":1,\"title\":\"Nasseef House\",\"pageimage\":\"Plan.png\"}]}}");
        assertNull(Landmarks.pickArticle(drawing, "Nasseef House", LAT, LON, false));
        JSONObject unrelated = new JSONObject("{\"query\":{\"pages\":[{\"index\":1,\"title\":\"Jeddah\",\"pageimage\":\"Jeddah.jpg\"}]}}");
        assertNull("a search hit with no place must share a word with the name",
                Landmarks.pickArticle(unrelated, "Nasseef House", LAT, LON, true));
    }

    @Test public void commonsPhotoNearestThatSharesAWord() throws Exception {
        JSONObject o = new JSONObject("{\"query\":{\"pages\":["
                + "{\"title\":\"File:Car park.jpg\",\"coordinates\":[{\"lat\":21.4858,\"lon\":39.1925}],\"imageinfo\":[{\"thumburl\":\"https://x/a.jpg\"}]},"
                + "{\"title\":\"File:Rudaf rocks 2.jpg\",\"coordinates\":[{\"lat\":21.4880,\"lon\":39.1925}],\"imageinfo\":[{\"thumburl\":\"https://x/far.jpg\"}]},"
                + "{\"title\":\"File:Rudaf rocks.jpg\",\"coordinates\":[{\"lat\":21.4860,\"lon\":39.1925}],\"imageinfo\":[{\"thumburl\":\"https://x/near.jpg\","
                + "\"extmetadata\":{\"Artist\":{\"value\":\"<a href='u'>Jane Doe</a>\"},\"LicenseShortName\":{\"value\":\"CC BY-SA 4.0\"}}}]}]}}");
        Landmarks.Found f = Landmarks.pickCommons(o, "Al Rudaf Park rocks", LAT, LON);
        assertNotNull(f);
        assertEquals("https://x/near.jpg", f.url);
        assertEquals("Photo: Jane Doe · CC BY-SA 4.0 · Wikimedia Commons", f.credit);
    }

    @Test public void wordsAndPhotos() {
        assertTrue(Landmarks.isPhoto("Shubra Palace.JPG"));
        assertFalse(Landmarks.isPhoto("Shubra map.jpg"));
        assertFalse(Landmarks.isPhoto("Logo.svg"));
        assertTrue(Landmarks.sharesWord("File:Shubra palace front", "Shubra Palace"));
        assertFalse("generic words alone do not match", Landmarks.sharesWord("Some palace", "Shubra Palace"));
    }

    @Test public void everyPhotoIsCutAndGradedAlike() {
        Rect wide = Landmarks.crop(2000, 800);
        assertEquals(800, wide.height());
        assertEquals(1422, wide.width(), 1);
        Rect tall = Landmarks.crop(1000, 1500);
        assertEquals(1000, tall.width());
        assertEquals(563, tall.height(), 1);
        assertTrue("a little above the middle", tall.top < (1500 - 563) / 2);
        Bitmap src = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888);
        src.eraseColor(0xFF0000FF);
        Bitmap out = Landmarks.grade(src);
        assertEquals(Landmarks.W, out.getWidth());
        assertEquals(Landmarks.H, out.getHeight());
    }

    @Test public void claudeNamesTheArticle() throws Exception {
        Planner.Answer a = Planner.parse("{\"question\":\"\",\"options\":[],\"note\":\"\",\"busy\":[],\"ideas\":[{\"name\":\"Shubra Palace\","
                + "\"lat\":21.27,\"lon\":40.41,\"kind\":\"building\",\"height_m\":18,\"height_sure\":false,\"body\":\"sun\",\"sits\":\"on_top\","
                + "\"side\":\"behind_you\",\"light\":\"sets\",\"height_low\":2,\"height_high\":8,\"lens_low_mm\":24,\"lens_high_mm\":70,"
                + "\"why\":\"w\",\"wiki\":\"Shubra Palace\",\"day\":\"\",\"from_plan\":false}]}", 2);
        assertEquals("Shubra Palace", a.ideas.get(0).wiki);
    }
}
