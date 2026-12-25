package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** 6.53: a photo read back into the shot it is. */
public class PhotoShotTest {
    static final double YOU_LAT = 51.5055, YOU_LON = -0.1190, SUB_LAT = 51.5007, SUB_LON = -0.1246;

    static Map<String, String> tags() {
        Map<String, String> m = new HashMap<>();
        m.put("GPSLatitude", "51/1,30/1,1980/100");
        m.put("GPSLatitudeRef", "N");
        m.put("GPSLongitude", "0/1,7/1,840/100");
        m.put("GPSLongitudeRef", "W");
        m.put("DateTimeOriginal", "2026:06:18 20:12:30");
        m.put("FocalLengthIn35mmFilm", "26");
        return m;
    }

    private static long utc(String s) { return PhotoShot.stamp(s); }

    @Test public void readsThePlaceTheTimeAndTheLens() {
        Map<String, String> m = tags();
        m.put("OffsetTimeOriginal", "+01:00");
        m.put("GPSImgDirection", "2315/10");
        m.put("GPSImgDirectionRef", "M");
        PhotoShot s = PhotoShot.read(m::get);
        assertEquals(51.5055, s.youLat, 1e-6);
        assertEquals(-0.119, s.youLon, 1e-6);
        assertEquals(utc("2026:06:18 19:12:30"), s.timeMs);
        assertFalse(s.zoneGuessed);
        assertEquals(26, s.lens, 0);
        s.declination(1.5);
        assertEquals("magnetic north put right", 233, s.compass, 1e-9);
        s.declination(1.5);
        assertEquals("once only", 233, s.compass, 1e-9);
    }

    @Test public void theZoneComesFromTheSatellitesOrThePlace() {
        Map<String, String> m = tags();
        m.put("GPSDateStamp", "2026:06:18");
        m.put("GPSTimeStamp", "19:11:58");                       // the fix half a minute before the shutter
        assertEquals(utc("2026:06:18 19:12:30"), PhotoShot.read(m::get).timeMs);
        m.put("GPSTimeStamp", "19:00:00");                       // an old fix says nothing about the zone
        PhotoShot s = PhotoShot.read(m::get);
        assertTrue(s.zoneGuessed);
        s.zone(TimeZone.getTimeZone("Europe/London"));
        assertEquals(utc("2026:06:18 19:12:30"), s.timeMs);
        s.zone(TimeZone.getTimeZone("Asia/Riyadh"));             // the place was put right: the clock stays the photo's
        assertEquals(utc("2026:06:18 17:12:30"), s.timeMs);
    }

    @Test public void aPhotoWithNothingAsksForAll() {
        PhotoShot s = PhotoShot.read(k -> null);
        assertFalse(s.hasYou());
        assertEquals(0, s.timeMs);
        assertNull(s.camera());
        assertTrue(s.missing().contains("where you stood"));
        assertEquals(PhotoShot.USUAL_LENS, s.lensUsed(), 0);
        Map<String, String> m = new HashMap<>();
        m.put("GPSLatitude", "0/1,0/1,0/1");                      // no fix, and a clock never set
        m.put("GPSLongitude", "0/1,0/1,0/1");
        m.put("DateTimeOriginal", "0000:00:00 00:00:00");
        m.put("GPSImgDirection", "0/0");
        PhotoShot e = PhotoShot.read(m::get);
        assertFalse(e.hasYou());
        assertEquals(0, e.timeMs);
        assertTrue(Double.isNaN(e.compass));
    }

    /** A camera set by the sun is the camera that took it: made with a known one, read back. */
    @Test public void theSunInThePictureSaysWhichWayItLooked() {
        for (double[] c : new double[][]{{231, 12}, {5, -4}, {355, 30}, {120, 0}}) {
            for (double[] b : new double[][]{{c[0] + 14, c[1] + 9}, {c[0] - 20, c[1] - 6}, {c[0], c[1]}}) {
                double[] q = FrameMath.project(b[0], b[1], c[0], c[1]);
                double[] got = PhotoShot.aim(q[0], q[1], b[0], b[1]);
                assertEquals("bearing", 0, FrameMath.diff(got[0], c[0]), 1e-6);
                assertEquals("tilt", c[1], got[1], 1e-6);
            }
        }
    }

    private static PhotoShot london() {
        Map<String, String> m = tags();
        m.put("OffsetTimeOriginal", "+01:00");
        PhotoShot s = PhotoShot.read(m::get);
        s.width = 4000;
        s.height = 3000;
        return s;
    }

    /** Puts something at {bearing, height} into the picture of a camera looking {way, tilt}: {x, y} from 0 to 1. */
    static double[] seen(PhotoShot s, double way, double tilt, double az, double alt) {
        double[] q = FrameMath.project(az, alt, way, tilt), unit = s.inLens(1.5, 1.5);
        return new double[]{0.5 + q[0] / unit[0], 0.5 + q[1] / unit[1]};
    }

    static Buildings.Area street(PhotoShot s, double way) {
        java.util.List<Buildings.B> list = new java.util.ArrayList<>();
        Buildings.Area a = new Buildings.Area(s.youLat, s.youLon, way, list);
        list.add(block(way, 120, 12));                            // a low house before it
        list.add(block(way, 600, 96));                            // the tower
        list.add(block(way + 12, 250, 60));                       // a block beside it
        return a;
    }

    static Buildings.B block(double way, double d, double h) {
        double r = Math.toRadians(way), e = Math.sin(r) * d, n = Math.cos(r) * d;
        return new Buildings.B(new double[]{e - 8, e + 8, e + 8, e - 8}, new double[]{n - 8, n - 8, n + 8, n + 8}, h, false);
    }

    @Test public void theSubjectIsFoundWhereItsTopIs() {
        PhotoShot s = london();
        double way = 300, tilt = 8;                               // the sun is about 303 degrees round, 8 up
        double[] sun = s.body(false);
        double[] at = seen(s, way, tilt, sun[0], sun[1]);
        s.sunX = at[0];
        s.sunY = at[1];
        double topAlt = Buildings.topAlt(96, 592);
        double[] top = seen(s, way, tilt, 290, topAlt);
        s.topX = top[0];
        s.topY = top[1];
        assertEquals(PhotoShot.BY_SUN, s.wayBy());
        assertEquals(300, s.camera()[0], 1e-6);
        assertEquals(8, s.camera()[1], 1e-6);
        assertEquals(290, s.top()[0], 1e-6);
        assertEquals(topAlt, s.top()[1], 1e-6);
        PhotoShot.Thing t = PhotoShot.along(street(s, 290), s.youLat, s.youLon, s.top()[0], s.top()[1], s.slack());
        assertNotNull(t);
        assertEquals("the tower, not the house before it", 96, t.height, 0);
        assertEquals(592, t.dist, 3);
        s.subLat = t.lat;
        s.subLon = t.lon;
        s.subHeight = t.height;
        assertEquals("the photo gives the same height", 96, s.heightByPhoto(), 3);
        Trip.Line l = s.line();
        assertEquals("framed as the photo is", 10, l.panDeg, 0.1);
        assertEquals(8, l.pitch, 1e-6);
        assertEquals(26, l.lens, 0);
        assertEquals(Flow.BUILD, l.tool);
        assertEquals(s.timeMs, l.timeMs);
        assertNull(s.missing());
    }

    @Test public void withoutATopTheOneThatStandsHighestIsTaken() {
        PhotoShot s = london();
        assertEquals(96, PhotoShot.along(street(s, 290), s.youLat, s.youLon, 290, Double.NaN, 2).height, 0);
        assertNull("nothing that way", PhotoShot.along(street(s, 290), s.youLat, s.youLon, 110, Double.NaN, 8));
        assertNull("nothing as high as the mark", PhotoShot.along(street(s, 290), s.youLat, s.youLon, 290, 40, 2));
        assertNull(PhotoShot.along(null, s.youLat, s.youLon, 290, 40, 2));
    }

    @Test public void aSubjectOnTheMapSaysTheWay() {
        PhotoShot s = london();
        assertNull("neither compass nor sun", s.camera());
        s.subLat = SUB_LAT;
        s.subLon = SUB_LON;
        s.subPicked = true;
        double to = Astro.bearing(s.youLat, s.youLon, SUB_LAT, SUB_LON);
        assertEquals(to, s.camera()[0], 1e-9);
        s.topX = 0.75;
        s.topY = 0.3;
        assertTrue("the subject right of the middle: the camera looked left of it", FrameMath.diff(to, s.camera()[0]) > 10);
        assertEquals("the height is not said without the tilt", 0, s.heightByPhoto(), 0);
    }

    /** Another day keeps the body beside the subject where the photo has it; the same spot comes back on its own days. */
    @Test public void anotherDayKeepsThePicture() {
        PhotoShot s = london();
        s.subLat = SUB_LAT;
        s.subLon = SUB_LON;
        double[] sun = s.body(false);
        double[] you = Astro.destination(SUB_LAT, SUB_LON, Astro.norm360(sun[0] - 6 + 180), 800);   // the sun 6 degrees right of it
        s.youLat = you[0];
        s.youLon = you[1];
        Trip.Line l = s.line();
        long now = utc("2026:12:25 09:00:00");
        List<Reschedule.Option> days = Reschedule.options(l, now, 30, 0, 0);
        assertTrue(days.size() > 25);
        for (Reschedule.Option o : days) {
            double az = Astro.sun(o.timeMs, o.lat, o.lon)[0];
            assertEquals("the sun as far right of it as in the photo", 6, FrameMath.diff(az, Astro.bearing(o.lat, o.lon, SUB_LAT, SUB_LON)), 0.3);
        }
        List<Reschedule.Option> same = Reschedule.sameSpot(l, now, 366);
        assertTrue("the same spot: " + same.size(), same.size() >= 3 && same.size() < 80);
        for (Reschedule.Option o : same) {
            assertEquals(l.youLat, o.lat, 0);
            assertEquals(0, FrameMath.diff(Astro.sun(o.timeMs, l.youLat, l.youLon)[0], Astro.sun(l.timeMs, l.youLat, l.youLon)[0]), 1.3);
        }
    }
}
