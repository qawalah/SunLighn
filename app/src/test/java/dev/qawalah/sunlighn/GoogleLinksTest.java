package dev.qawalah.sunlighn;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

/** 6.8 (owner: "open Google Maps links, and search by Google Maps addresses"): read without the network. */
public class GoogleLinksTest {
    private static void at(Places.MapsLink l, double lat, double lon) {
        assertNotNull(l);
        assertNotNull("a place", l.place);
        assertEquals(lat, l.place.lat, 1e-6);
        assertEquals(lon, l.place.lon, 1e-6);
    }

    @Test public void thePinWinsOverTheMapsMiddle() {
        Places.MapsLink l = Places.mapsLink("https://www.google.com/maps/place/Kingdom+Centre/@24.7113,46.6740,17z/"
                + "data=!3m1!4b1!4m6!3m5!1s0x3e2f!8m2!3d24.7114371!4d46.6744661!16s%2Fm%2F02");
        at(l, 24.7114371, 46.6744661);
        assertEquals("Kingdom Centre", l.place.name);
    }

    @Test public void theMapsMiddleWhenThereIsNoPin() {
        at(Places.mapsLink("https://www.google.com/maps/@24.7136,46.6753,15z"), 24.7136, 46.6753);
    }

    @Test public void coordinatesAskedFor() {
        at(Places.mapsLink("https://maps.google.com/?q=24.6877,46.7219"), 24.6877, 46.7219);
        at(Places.mapsLink("https://www.google.com/maps/search/?api=1&query=21.4225%2C39.8262"), 21.4225, 39.8262);
        at(Places.mapsLink("https://www.google.com/maps/dir/?api=1&destination=51.5007,-0.1246"), 51.5007, -0.1246);
        at(Places.mapsLink("https://www.google.com/maps/search/24.711437,+46.674466?entry=ttu"), 24.711437, 46.674466);
    }

    @Test public void geoAddresses() {
        Places.MapsLink l = Places.mapsLink("geo:24.7,46.6?q=24.7114,46.6744(Kingdom Centre)");
        at(l, 24.7114, 46.6744);
        assertEquals("Kingdom Centre", l.place.name);
        Places.MapsLink words = Places.mapsLink("geo:0,0?q=Masmak+Fort,+Riyadh");
        assertNull(words.place);
        assertEquals("Masmak Fort, Riyadh", words.query);
    }

    @Test public void wordsOnlyAreSearched() {
        Places.MapsLink l = Places.mapsLink("https://www.google.com/maps/place/Masmak+Fortress/");
        assertNull(l.place);
        assertEquals("Masmak Fortress", l.query);
    }

    @Test public void aSharedShortLinkInItsWords() {
        Places.MapsLink l = Places.mapsLink("Kingdom Centre\nhttps://maps.app.goo.gl/AbCdEf123?g_st=ic");
        assertNotNull(l);
        assertEquals("https://maps.app.goo.gl/AbCdEf123?g_st=ic", l.shortUrl);
    }

    @Test public void notALink() {
        assertNull(Places.mapsLink("Kingdom Centre, Riyadh"));
        assertNull(Places.mapsLink("https://example.com/maps/x"));
    }

    @Test public void aSaudiAddressIsMadeSimpler() {
        List<String> t = Places.addressTries("3466 Al Qumraa Street, Ar Rahmaniyyah, RGRA6366, 6366, Riyadh 12342");
        assertEquals("3466 Al Qumraa Street, Ar Rahmaniyyah, Riyadh", t.get(0));
        assertTrue(t.toString(), t.contains("Al Qumraa Street, Ar Rahmaniyyah, Riyadh"));
        assertTrue(t.toString(), t.contains("Al Qumra Street, Riyadh"));
        assertTrue(t.toString(), t.contains("Ar Rahmaniyyah, Riyadh"));
        assertTrue("the map's spelling", t.contains("Ar Rahmaniyah, Riyadh"));
        assertTrue(t.toString(), t.size() <= 6);
        assertEquals("Al Qumra Street", Places.folded("Al Qumraa Street"));
        assertTrue("no comma, no tries", Places.addressTries("Kingdom Centre").isEmpty());
    }
}
