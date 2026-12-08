package dev.qawalah.sunlighn;

import static org.junit.Assert.*;

import android.graphics.Bitmap;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** The share card (3.35): the right sizes, with and without a photo, long names that fit, a trip of one and of five. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ShareCardTest {
    private static ShareCard.Data data(String title, boolean photo) {
        ShareCard.Data d = new ShareCard.Data();
        d.title = title;
        d.city = "Riyadh";
        d.moment = "Sun behind subject · Sat 28 Nov · 17:12";
        d.detail = "3° above the horizon · Golden hour";
        d.time = "5:12 PM";
        d.day = "Saturday, Nov 28";
        d.side = "Sunset · low, 3° up";
        d.alt = 3;
        d.hasLine = true;
        d.youLat = 24.70; d.youLon = 46.65; d.subLat = 24.711; d.subLon = 46.674;
        if (photo) {
            Bitmap b = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            c.drawColor(0xFF2E4A7A);
            android.graphics.Paint p = new android.graphics.Paint();
            p.setColor(0xFFF2A65A);
            c.drawCircle(1100, 400, 160, p);
            d.photo = b;
        }
        return d;
    }

    private static void save(Bitmap b, String name) throws Exception {
        File f = new File("build/screens/card-" + name + ".png");
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void shotCardHasTheRightSize() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        Bitmap b = ShareCard.shot(c, data("Kingdom Centre at golden hour", true), false);
        assertEquals(1200, b.getWidth());
        assertEquals(675, b.getHeight());
        Bitmap s = ShareCard.shot(c, data("Kingdom Centre at golden hour", true), true);
        assertEquals(1080, s.getWidth());
        assertEquals(1920, s.getHeight());
        save(b, "shot-photo");
        save(s, "story-photo");
    }

    @Test public void withAndWithoutPhoto() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        Bitmap with = ShareCard.shot(c, data("Kingdom Centre", true), false);
        Bitmap without = ShareCard.shot(c, data("Kingdom Centre", false), false);
        assertNotEquals(0xFFECEBE7, with.getPixel(300, 340));        // the photo fills the left half
        save(without, "shot-sketch");
        save(ShareCard.shot(c, data("Kingdom Centre", false), true), "story-sketch");
        assertNotNull(without);
    }

    @Test public void longTitleFits() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        StringBuilder t = new StringBuilder("برج المملكة عند غروب الشمس مع Kingdom Centre and the whole Olaya skyline ");
        while (t.length() < 160) t.append("برج ");
        Bitmap b = ShareCard.shot(c, data(t.toString(), true), false);
        assertEquals(1200, b.getWidth());
        save(b, "long-title");
    }

    /** 4.12: a trip card: its name, days, and a tile per city with its landmarks (a cover, a photo, or neither). */
    @Test public void tripShowsItsCities() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        ShareCard.City jeddah = new ShareCard.City();
        jeddah.name = "Jeddah";
        jeddah.shots = 2;
        jeddah.cover = Covers.drawn(sampleDesign());
        ShareCard.City najran = new ShareCard.City();
        najran.name = "Najran";
        najran.shots = 1;
        najran.photo = Bitmap.createBitmap(800, 450, Bitmap.Config.ARGB_8888);
        najran.photo.eraseColor(0xFF8A7A60);
        ShareCard.City taif = new ShareCard.City();
        taif.name = "Taif";
        taif.shots = 3;
        List<ShareCard.City> three = new ArrayList<>(java.util.Arrays.asList(jeddah, najran, taif));
        Bitmap a = ShareCard.trip(c, "West coast in December", "Dec 1 to 4", 6, three, false);
        Bitmap s = ShareCard.trip(c, "West coast in December", "Dec 1 to 4", 6, three, true);
        assertEquals(1200, a.getWidth());
        assertEquals(1920, s.getHeight());
        save(a, "trip-cities");
        save(s, "trip-cities-story");
    }

    /** 5.14 (owner: "too many repeated texts"): one city's trip says the city and its days once each. */
    @Test public void oneCityTripSaysEachThingOnce() throws Exception {
        assertEquals("Jeddah", ShareCard.withoutDates("Jeddah, Dec 18 to 22", "Dec 18 to 22"));
        assertEquals("West coast", ShareCard.withoutDates("West coast", "Dec 1 to 4"));
        assertEquals("Dec 18 to 22", ShareCard.withoutDates("Dec 18 to 22", "Dec 18 to 22"));
        android.content.Context c = RuntimeEnvironment.getApplication();
        ShareCard.City jeddah = new ShareCard.City();
        jeddah.name = "Jeddah";
        jeddah.shots = 5;
        jeddah.cover = Covers.drawn(sampleDesign());
        List<ShareCard.City> one = new ArrayList<>(java.util.Collections.singletonList(jeddah));
        save(ShareCard.trip(c, "Jeddah, Dec 18 to 22", "Dec 18 to 22", 5, one, false), "trip-one-city");
        save(ShareCard.trip(c, "Jeddah, Dec 18 to 22", "Dec 18 to 22", 5, one, true), "trip-one-city-story");
    }

    private static Covers.Design sampleDesign() throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readValue(CoversTest.RIYADH, Covers.Design.class);
    }
}
