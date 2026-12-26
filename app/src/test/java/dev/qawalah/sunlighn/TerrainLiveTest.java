package dev.qawalah.sunlighn;

import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The real heights over four places, fetched and read as the app does: TERRAIN_LIVE=1. Pictures in build/terrain. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TerrainLiveTest {
    @Test public void shadesOfRealPlaces() throws Exception {
        Assume.assumeTrue(System.getenv("TERRAIN_LIVE") != null);
        java.io.File dir = new java.io.File("build/terrain");
        dir.mkdirs();
        Terrain.Source net = Terrain.source(RuntimeEnvironment.getApplication());
        double[][] at = {{46.0, 7.75, 9000}, {26.28, 50.21, 3000}, {24.47, 39.61, 6000}, {46.0, 7.75, 60000}};
        String[] name = {"zermatt", "khobar", "madinah", "alps"};
        for (int k = 0; k < at.length; k++) {
            double r = at[k][2] / Terrain.metres(at[k][0]), x = Terrain.wx(at[k][1]), y = Terrain.wy(at[k][0]);
            Terrain.Box b = new Terrain.Box(x - r, y - r, x + r, y + r);
            int n = Terrain.GRID;
            int[] tiles = {0};
            Terrain.warm(net, b, 2 * r / n);
            Terrain.Land l = new Terrain.Land((z, tx, ty) -> { tiles[0]++; return net.tile(z, tx, ty); }, b, 2 * r / n);
            Bitmap im = Bitmap.createBitmap(n * 3, n, Bitmap.Config.ARGB_8888);
            double[] alts = {4, 15, 35};
            StringBuilder ms = new StringBuilder();
            for (int q = 0; q < 3; q++) {
                long t0 = System.nanoTime();
                byte[] s = Terrain.shade(l, b, n, n, 250, alts[q]);
                ms.append(' ').append((System.nanoTime() - t0) / 1000000);
                for (int p = 0; p < s.length; p++) {
                    double e = l.at(b.x0 + b.wide() * (p % n + 0.5) / n, b.y0 + b.tall() * (p / n + 0.5) / n, 0);
                    int g = (int) (Math.max(60, Math.min(255, 120 + (e % 1000) / 8)) * (1 - 0.6 * (s[p] & 255) / 255));
                    im.setPixel(q * n + p % n, p / n, 0xFF000000 | g << 16 | g << 8 | g);
                }
            }
            System.out.println("TERRAIN " + name[k] + " tiles " + tiles[0] + " highest " + l.highest + " ms" + ms);
            assertTrue(l.whole);
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, name[k] + ".png"))) {
                im.compress(Bitmap.CompressFormat.PNG, 100, o);
            }
        }
    }

    /** Now over real mountains, with the real map under the shade. */
    @Test @Config(sdk = 34, qualifiers = "w360dp-h780dp-xxhdpi") public void nowOverMountains() throws Exception {
        Assume.assumeTrue(System.getenv("TERRAIN_LIVE") != null);
        Heights.enabled = false;
        Buildings.enabled = false;
        Terrain.enabled = true;
        GeoMap.libreAllowed = false;
        android.app.Application app = RuntimeEnvironment.getApplication();
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Zurich"));
        for (int night = 0; night < 2; night++) {
            android.content.SharedPreferences.Editor e = app.getSharedPreferences("sunlighn", android.content.Context.MODE_PRIVATE).edit().clear();
            for (Tutorial.Kind k : Tutorial.Kind.values()) e.putBoolean(Tutorial.seenKey(k), true);
            e.putBoolean("welcome_done", true).putBoolean("overview_seen", true).putInt("theme", 1 + night)
                    .putString("here_lat", "46.0207").putString("here_lon", "7.7491").commit();
            org.robolectric.android.controller.ActivityController<MainActivity> ctl = org.robolectric.Robolectric.buildActivity(MainActivity.class);
            MainActivity act = ctl.setup().get();
            rest(20);
            java.util.ArrayList<android.view.View> hit = new java.util.ArrayList<>();
            act.getWindow().getDecorView().findViewsWithText(hit, "Now, the light where you are", android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            hit.get(0).performClick();
            rest(10);
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY, night == 0 ? 15 : 10);
            java.lang.reflect.Field f = MainActivity.class.getDeclaredField("map");
            f.setAccessible(true);
            GeoMap map = (GeoMap) f.get(act);
            map.setCenter(new org.osmdroid.util.GeoPoint(46.0207, 7.7491), night == 0 ? 12 : 13.5);
            rest(5);
            act.nowAtForTest(c.getTimeInMillis());
            rest(140);
            android.view.View v = act.getWindow().getDecorView();
            Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            v.draw(new android.graphics.Canvas(b));
            try (java.io.FileOutputStream o = new java.io.FileOutputStream("build/terrain/now-" + night + ".png")) {
                b.compress(Bitmap.CompressFormat.PNG, 100, o);
            }
            System.out.println("TERRAIN shaded " + act.terrainForTest());
            ctl.pause().stop().destroy();
        }
        Terrain.enabled = false;
    }

    private static void rest(int n) throws Exception {
        for (int i = 0; i < n; i++) {
            Thread.sleep(50);
            org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }
}
