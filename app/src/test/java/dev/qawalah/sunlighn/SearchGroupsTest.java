package dev.qawalah.sunlighn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** 5.11 (owner: "search is shit … grouped by country or city … smarter to detect the city"): real answers, saved. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SearchGroupsTest {
    private static String res(String name) throws Exception {
        try (InputStream in = SearchGroupsTest.class.getResourceAsStream("/search/" + name)) {
            return Places.read(in);
        }
    }

    /** Nominatim has nothing for "Riyadh, Kingdom Tower"; Photon finds Kingdom Centre, and Riyadh's group comes first. */
    @Test public void aLooseNameIsFoundInTheCityNamed() throws Exception {
        List<Places.Place> all = Places.merge(Places.parseWiki(res("riyadh-wiki.json")), Places.parse(res("riyadh-nominatim.json")),
                Places.parsePhoton(res("riyadh-photon.json")));
        LinkedHashMap<String, List<Places.Place>> g = Places.grouped(all, "Riyadh, Kingdom Tower");
        String first = g.keySet().iterator().next();
        assertEquals("Riyadh, Saudi Arabia", first);
        boolean kingdom = false;
        for (Places.Place p : g.get(first)) kingdom |= p.name.equals("Kingdom Centre");
        assertTrue(kingdom);
        assertEquals("Kingdom Centre", g.get(first).get(0).name);   // the famous one leads its city
        assertTrue("London too, under its own heading", g.containsKey("London, United Kingdom"));
        // 6.28 (critique P3-12): with the map on London the city named still leads (the city's own article came first
        // in its group and was not counted as named, so London's nearness won)
        LinkedHashMap<String, List<Places.Place>> nearLondon = Places.grouped(all, "Riyadh, Kingdom Tower", new double[]{51.5007, -0.1246});
        assertEquals("Riyadh, Saudi Arabia", nearLondon.keySet().iterator().next());
    }

    /** "big ben": Wikipedia's London first (the map calls it Elizabeth Tower); Photon's peaks follow, grouped by their country; one Big Ben, not two. */
    @Test public void theFamousOneLeadsAndRepeatsGo() throws Exception {
        List<Places.Place> all = Places.merge(Places.parseWiki(res("bigben-wiki.json")), Places.parse(res("bigben-nominatim.json")),
                Places.parsePhoton(res("bigben-photon.json")));
        LinkedHashMap<String, List<Places.Place>> g = Places.grouped(all, "big ben");
        String first = g.keySet().iterator().next();
        assertTrue(first, first.contains("London"));
        int london = 0;
        for (Places.Place p : g.get(first)) if (p.name.equals("Big Ben")) london++;
        assertEquals(1, london);
    }

    /** 6.37 (Ali, 6.36.0: "Oxford Street" five times, 1.7 to 2.7 km): the map's stretches of one street are one row. */
    /** 6.38 (Ali in London, the map zoomed out: "Big Ben" listed Australian peaks first): the phone's country leads. */
    @Test public void thePhonesCountryLeadsWithNothingNear() {
        Places.Place peak = new Places.Place("Big Ben", "Peak", -29.6, 151.6);
        peak.city = "Emmaville";
        peak.country = "Australia";
        peak.order = 0;
        Places.Place tower = new Places.Place("Big Ben", "Clock tower", 51.5007, -0.1246);
        tower.city = "London";
        tower.country = "United Kingdom";
        tower.order = 5;
        List<Places.Place> l = new ArrayList<>(java.util.Arrays.asList(peak, tower));
        assertEquals("United Kingdom", Places.countryName("gb"));
        String was = Places.home;
        try {
            Places.home = null;
            assertEquals("Emmaville, Australia", Places.grouped(l, "Big Ben").keySet().iterator().next());
            Places.home = "United Kingdom";
            assertEquals("London, United Kingdom", Places.grouped(l, "Big Ben").keySet().iterator().next());
            assertEquals("a country named still wins", "Emmaville, Australia", Places.grouped(l, "Big Ben, Australia").keySet().iterator().next());
        } finally {
            Places.home = was;
        }
    }

    @Test public void aStreetsStretchesAreOneRow() {
        List<Places.Place> nom = new ArrayList<>(), photon = new ArrayList<>();
        double[][] at = {{51.5152, -0.1418}, {51.5149, -0.1470}, {51.5135, -0.1560}, {51.5160, -0.1330}};
        for (double[] a : at) {
            Places.Place pl = new Places.Place("Oxford Street", "Marylebone", a[0], a[1]);
            pl.road = true;
            pl.type = "street";
            nom.add(pl);
        }
        Places.Place other = new Places.Place("Oxford Street", "Manchester", 53.4740, -2.2410);   // another city's
        other.road = true;
        photon.add(other);
        List<Places.Place> all = Places.merge(nom, photon);
        int london = 0;
        for (Places.Place p : all) if (p.road && p.lat < 52) london++;
        assertEquals("London's Oxford Street once", 1, london);
        assertEquals(4, all.get(0).parts);
        assertEquals("Manchester's stays its own row", 2, all.size());
    }

    /** 6.37: Nominatim's reverse answer names the street; two spellings of one street are one. */
    @Test public void theStreetAPointIsOn() {
        assertEquals("Bayswater Road", Places.roadName("{\"category\":\"building\",\"address\":{\"road\":\"Bayswater Road\"}}"));
        assertEquals("Oxford Street", Places.roadName("{\"category\":\"highway\",\"name\":\"Oxford Street\",\"address\":{}}"));
        assertNull(Places.roadName("{\"category\":\"natural\",\"address\":{}}"));
        assertTrue(Places.sameRoad("Oxford St", "oxford street"));
        assertTrue(!Places.sameRoad("Oxford Street", "Bayswater Road"));
        assertTrue(!Places.sameRoad("Oxford Street", "Oxford Road"));
    }

    @Test public void neitherSearchMadeIsNull() {
        assertNull(Places.merge(null, null, null));
        assertEquals(0, Places.merge(new ArrayList<>(), null).size());
    }

    /** A country named puts its group before others; accents do not matter. */
    @Test public void aCountryNamedComesFirst() {
        Places.Place a = new Places.Place("Tower", "", 1, 1), b = new Places.Place("Tower", "", 40, 40);
        a.city = "Lyon"; a.country = "France";
        b.city = "Toronto"; b.country = "Canada";
        List<Places.Place> all = Places.merge(new ArrayList<>(java.util.Arrays.asList(a, b)), null);
        assertEquals("Toronto, Canada", Places.grouped(all, "tower canada").keySet().iterator().next());
        a.city = "Liège"; a.country = "Belgium";
        assertEquals("Liège, Belgium", Places.grouped(all, "tower liege").keySet().iterator().next());
    }

    /** 6.14 (Ali in London: "Tower Bridge" put a village in Ireland first): a place near the map comes first, unless a city is named. */
    @Test public void aNearbyPlaceComesFirst() {
        Places.Place ie = new Places.Place("Tower Bridge", "", 51.93, -8.6), uk = new Places.Place("Tower Bridge", "", 51.5055, -0.0754);
        ie.city = "Tower"; ie.country = "Ireland";
        uk.city = "Greater London"; uk.country = "United Kingdom";
        List<Places.Place> all = Places.merge(new ArrayList<>(java.util.Arrays.asList(ie, uk)), null);
        double[] london = {51.51, -0.12};
        assertEquals("Greater London, United Kingdom", Places.grouped(all, "Tower Bridge", london).keySet().iterator().next());
        assertEquals("Tower, Ireland", Places.grouped(all, "Tower Bridge").keySet().iterator().next());   // without the map, as before
    }

    /** 6.39 (Ali: a street searched for listed Selfridges first): the streets of that name lead. */
    @Test public void aStreetSearchPutsStreetsFirst() {
        Places.Place shop = new Places.Place("Selfridges flagship store", "", 51.5144, -0.1528);
        Places.Place other = new Places.Place("Carnaby Street", "", 51.5130, -0.1390);
        other.road = true;
        Places.Place it = new Places.Place("Oxford Street", "", 51.5152, -0.1420);
        it.wiki = true;
        it.type = "major street";
        java.util.List<Places.Place> l = new java.util.ArrayList<>(java.util.Arrays.asList(shop, other, it));
        Places.streetsFirst(l, "Oxford Street, London");
        org.junit.Assert.assertSame(it, l.get(0));
        org.junit.Assert.assertSame(other, l.get(1));
        org.junit.Assert.assertEquals(0, it.order);
    }
}
