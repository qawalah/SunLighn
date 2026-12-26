package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Terrain shadows (6.55): a ridge's shadow falls away from the sun, as long as its height asks. */
public class TerrainTest {
    static final double LAT = 46, LON = 8;

    /** A plain at {@code floor} metres with a north-south ridge along LON: {@code top} metres over it, 500 m wide at the top, 2.5 km at its foot. */
    static Terrain.Source ridge(double floor, double top) {
        return (z, x, y) -> {
            float[] t = new float[65536];
            double n = 256.0 * (1 << z);
            for (int i = 0; i < t.length; i++) {
                double wx = (x * 256 + i % 256 + 0.5) / n;
                double off = Math.abs(wx - Terrain.wx(LON)) * Terrain.metres(LAT);
                t[i] = (float) (floor + top * Math.max(0, Math.min(1, (1250 - off) / 1000)));
            }
            return t;
        };
    }

    static Terrain.Box box(double half) {
        double r = half / Terrain.metres(LAT), x = Terrain.wx(LON), y = Terrain.wy(LAT);
        return new Terrain.Box(x - r, y - r, x + r, y + r);
    }

    /** The shade along the box's middle row at so many metres east of the ridge. */
    static int at(byte[] s, int n, double half, double east) {
        return s[(n / 2) * n + (int) ((east + half) / (2 * half) * n)] & 255;
    }

    @Test public void placesComeBack() {
        assertEquals(LAT, Terrain.lat(Terrain.wy(LAT)), 1e-9);
        assertEquals(LON, Terrain.lon(Terrain.wx(LON)), 1e-9);
        assertEquals(1683.98, Terrain.height(0xFF000000 | (134 << 16) | (147 << 8) | 250), 0.01);
    }

    @Test public void aRidgeThrowsItsShadowAwayFromTheSun() {
        int n = 200;
        double half = 6000;
        Terrain.Box b = box(half);
        Terrain.Land l = new Terrain.Land(ridge(500, 600), b, 2 * half / n / Terrain.metres(LAT));
        // the sun in the west, 10 degrees up: 600 m / tan 10 = 3403 m of shadow east of its top
        byte[] s = Terrain.shade(l, b, n, n, 270, 10);
        assertEquals("right behind the ridge", 255, at(s, n, half, 1000));
        assertEquals(255, at(s, n, half, 3100));
        assertEquals("past its end", 0, at(s, n, half, 3800));
        assertEquals("the sunny side", 0, at(s, n, half, -1500));
        // in the east: the other side
        s = Terrain.shade(l, b, n, n, 90, 10);
        assertEquals(255, at(s, n, half, -3100));
        assertEquals(0, at(s, n, half, 1500));
        // high up: none beyond its foot
        s = Terrain.shade(l, b, n, n, 270, 70);
        assertEquals(0, at(s, n, half, 700));
    }

    @Test public void aFarMountainShadesTheMap() {
        // the map lies 20 km east of the ridge: 1500 m high, the sun 3 degrees up hides behind it (4.3 degrees up from there)
        double r = 2000 / Terrain.metres(LAT), x = Terrain.wx(LON) + 20000 / Terrain.metres(LAT), y = Terrain.wy(LAT);
        Terrain.Box b = new Terrain.Box(x - r, y - r, x + r, y + r);
        Terrain.Land l = new Terrain.Land(ridge(0, 1500), b, 2 * r / 100);
        assertTrue((Terrain.shade(l, b, 100, 100, 270, 3)[5050] & 255) > 200);
        assertEquals(0, Terrain.shade(l, b, 100, 100, 270, 6)[5050]);
    }

    @Test public void roofsAreNotHills() {
        double half = 3000;
        Terrain.Box b = box(half);
        Terrain.Land l = new Terrain.Land(ridge(5, 11), b, 2 * half / 100 / Terrain.metres(LAT));
        for (byte v : Terrain.shade(l, b, 100, 100, 270, 1.5)) assertEquals(0, v);
    }

    @Test public void theSkylineSaysWhenTheHillsHideTheSun() {
        double lon = LON + 3000 / Terrain.metres(LAT) * 360;      // 3 km east of a 600 m ridge: 12.3 degrees up in the west
        double r = 1500 / Terrain.metres(LAT), x = Terrain.wx(lon), y = Terrain.wy(LAT);
        Terrain.Box b = new Terrain.Box(x - r, y - r, x + r, y + r);
        Terrain.Skyline s = new Terrain.Skyline(new Terrain.Land(ridge(500, 600), b, 2 * r / 256), LAT, lon);
        assertEquals(12.3, s.at(270), 0.5);
        assertEquals(0, s.at(90), 0.01);
        assertTrue(s.hides(270, 8));
        assertFalse(s.hides(270, 14));
        assertFalse("down is down, not behind the hills", s.hides(270, -1));
    }

    @Test public void theSeaIsLevelAndTheDeadSeaIsKept() {
        float[] t = new float[65536];
        java.util.Arrays.fill(t, -3000);
        Terrain.seaLevel(t, 8, 128, 128);                          // the Gulf of Guinea
        assertEquals(0, t[0], 0);
        java.util.Arrays.fill(t, -430);
        int z = 12, n = 1 << z;
        Terrain.seaLevel(t, z, (int) (Terrain.wx(35.5) * n), (int) (Terrain.wy(31.5) * n));
        assertEquals(-430, t[32768], 0);
    }
}
