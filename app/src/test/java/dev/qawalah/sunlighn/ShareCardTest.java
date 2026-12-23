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
    private static Trip.Line line(String subject, int kind, double height, double metres, double az, long ms, boolean moon) {
        double[] you = Astro.destination(51.5007, -0.1246, az + 180, metres);
        Trip.Line l = new Trip.Line("x", subject, you[0], you[1], 51.5007, -0.1246, 0);
        l.kind = kind;
        l.height = height;
        l.timeMs = ms;
        l.moon = moon;
        l.subjectName = subject;
        return l;
    }

    /** A shot that lines up: the sun (or moon) on the line at that moment, the subject as tall as it is high. */
    private static Trip.Line lined(String subject, int kind, long ms, boolean moon, double under) {
        double[] a = moon ? Astro.moon(ms, 51.5007, -0.1246) : Astro.sun(ms, 51.5007, -0.1246);
        double h = FrameMath.KIND_HEIGHTS[kind];
        return line(subject, kind, h, h / Math.tan(Math.toRadians(Math.max(1.2, a[1] - under))), a[0], ms, moon);
    }

    private static ShareCard.Data data(String title, Trip.Line l, boolean photo) {
        ShareCard.Data d = new ShareCard.Data();
        d.title = title;
        d.city = "London";
        ShareCard.fill(RuntimeEnvironment.getApplication(), d, l, java.util.TimeZone.getTimeZone("Europe/London"));
        if (photo) d.photo = photo();
        return d;
    }

    private static Bitmap photo() {
        Bitmap b = Bitmap.createBitmap(1600, 1067, Bitmap.Config.ARGB_8888);
        Poster.Scene s = new Poster.Scene();
        s.seed = "photo";
        s.kind = 3;
        Poster.draw(new ShareCard.OnCanvas(new android.graphics.Canvas(b)), s, 1600, 1067, 860, 900, 420);
        return b;
    }

    /** 23 Dec 2026, 15:40 in London: the sun is low in the south-west. */
    private static final long LOW = 1_798_040_400_000L - 86_400_000L, NOON = LOW - 10_800_000L, DUSK = LOW + 2_400_000L, NIGHT = LOW + 18_000_000L;

    private static void save(Bitmap b, String name) throws Exception {
        File f = new File("build/screens/card-" + name + ".png");
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void everyShapeHasItsSize() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        String[] names = {"post", "story", "wide"};
        for (int s = 0; s < 3; s++) {
            Bitmap b = ShareCard.shot(c, data("Big Ben", lined("Big Ben", 4, LOW, false, 0), false), s);
            assertEquals(ShareCard.SIZES[s][0], b.getWidth());
            assertEquals(ShareCard.SIZES[s][1], b.getHeight());
            save(b, "sun-" + names[s]);
            save(ShareCard.shot(c, data("Big Ben", lined("Big Ben", 4, LOW, false, 0), true), s), "photo-" + names[s]);
        }
    }

    /** Each kind and each light draws its own picture. */
    @Test public void kindsAndLights() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        save(ShareCard.shot(c, data("Sara at the pier", lined("Sara", 0, DUSK, false, 0), false), 0), "person-dusk");
        save(ShareCard.shot(c, data("The old oak", lined("The old oak", 1, LOW, false, 1), false), 0), "tree-low");
        save(ShareCard.shot(c, data("Lighthouse keeper's house", lined("House", 2, LOW, false, 0), false), 0), "house-low");
        save(ShareCard.shot(c, data("The Shard", lined("The Shard", 3, NOON, false, 1), false), 0), "building-day");
        save(ShareCard.shot(c, data("Tower Bridge", lined("Tower Bridge", 3, NIGHT, true, 6), false), 0), "moon-night");
        save(ShareCard.shot(c, data("Matterhorn", lined("Matterhorn", 5, LOW, false, 0), false), 0), "peak-low");
        Trip.Line behind = lined("Big Ben", 4, LOW, false, 0);
        ShareCard.Data back = data("Big Ben", behind, false);
        back.scene.behindYou = true;
        save(ShareCard.shot(c, back, 0), "behind-you");
        Bitmap sun = ShareCard.shot(c, data("Big Ben", lined("Big Ben", 4, LOW, false, 0), false), 0);
        Bitmap moon = ShareCard.shot(c, data("Big Ben", lined("Big Ben", 4, NIGHT, true, 0), false), 0);
        assertNotEquals(sun.getPixel(540, 400), moon.getPixel(540, 400));
    }

    @Test public void longTitleFits() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        StringBuilder t = new StringBuilder("برج المملكة عند غروب الشمس مع Kingdom Centre and the whole Olaya skyline ");
        while (t.length() < 160) t.append("برج ");
        for (int s = 0; s < 3; s++) save(ShareCard.shot(c, data(t.toString(), lined("x", 4, LOW, false, 0), s == 1), s), "long-title-" + s);
    }

    /** A trip's card is its plan: the days, and each shot's day, time and name; more than fit are counted. */
    @Test public void tripListsItsShots() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        List<Trip.Line> shots = new ArrayList<>();
        String[] n = {"Eiffel Tower", "Louvre Pyramid", "Arc de Triomphe", "Pont Alexandre III", "Sacré-Coeur and the long steps under it", "Notre-Dame",
                "Panthéon", "Luxor Obelisk", "Tour Montparnasse", "Dôme des Invalides"};
        for (int i = 0; i < n.length; i++) shots.add(lined(n[i], i == 0 ? 4 : 3, LOW + i * 40_000_000L, i % 3 == 2, 0));
        for (int s = 0; s < 3; s++) {
            save(ShareCard.trip(c, "Paris, Dec 23 to 25", "Dec 23 to 25", shots.subList(0, 3), null, s), "trip-3-" + s);
            save(ShareCard.trip(c, "Paris in winter", "Dec 23 to 27", shots, s == 0 ? photo() : null, s), "trip-10-" + s);
        }
        assertEquals("Jeddah", ShareCard.withoutDates("Jeddah, Dec 18 to 22", "Dec 18 to 22"));
        assertEquals("West coast", ShareCard.withoutDates("West coast", "Dec 1 to 4"));
        assertEquals("Dec 18 to 22", ShareCard.withoutDates("Dec 18 to 22", "Dec 18 to 22"));
    }

    /** The subject's own outline from its city's drawn cover. */
    @Test public void itsOwnOutline() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        Covers.Landmark m = new Covers.Landmark();
        m.name = "Kingdom Centre";
        m.width = 0.16;
        m.height = 0.9;
        m.path = "M20 100 L24 12 Q26 0 34 0 Q30 34 50 40 Q70 34 66 0 Q74 0 76 12 L80 100 Z";
        ShareCard.Data x = data("Kingdom Centre", lined("Kingdom Centre", 3, LOW, false, 0), false);
        assertTrue(ShareCard.outline(x.scene, m));
        save(ShareCard.shot(c, x, 0), "own-outline");
    }

    /** A subject known by its name has its own outline; anything else its kind's. */
    @Test public void knownNames() throws Exception {
        assertEquals(-1, Poster.known("Kingdom Centre"));
        assertEquals(0, Poster.known("Eiffel Tower"));
        assertTrue(Poster.known("Big Ben") != Poster.known("BT Tower"));
        android.content.Context c = RuntimeEnvironment.getApplication();
        String[] n = {"Eiffel Tower", "Tower Bridge", "Sheikh Zayed Mosque", "Notre-Dame", "Hook Lighthouse", "Great Pyramid of Giza", "Arc de Triomphe", "Edinburgh Castle", "Old windmill", "BT Tower"};
        for (int i = 0; i < n.length; i++) save(ShareCard.shot(c, data(n[i], lined(n[i], 4, LOW, false, 0), false), 0), "known-" + i);
        for (int i = 0; i < 3; i++) {
            ShareCard.Data d = data("Big Ben", lined("Big Ben", 4, NIGHT, true, 0), false);
            d.scene.lit = new double[]{0.2, 0.5, 0.8}[i];
            d.scene.waxing = i != 1;
            save(ShareCard.shot(c, d, 0), "phase-" + i);
        }
    }
}
