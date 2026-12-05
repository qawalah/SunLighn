package dev.qawalah.sunwhere.server;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 0.4: satellite tiles through the server, shared city covers and landmark photos. */
class MirrorTest extends ServerTest {
    HttpServer upstream;
    final AtomicInteger fetched = new AtomicInteger();
    String seenAgent;

    static byte[] jpeg() { return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4}; }

    void tilesFrom(int status) throws Exception {
        upstream = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        upstream.createContext("/", ex -> {
            fetched.incrementAndGet();
            seenAgent = ex.getRequestHeaders().getFirst("User-Agent");
            byte[] b = jpeg();
            ex.sendResponseHeaders(status, status == 200 ? b.length : -1);
            if (status == 200) ex.getResponseBody().write(b);
            ex.close();
        });
        upstream.start();
        app.stop();
        cfg.mapTilerKey = "test-key";
        cfg.tileUpstream = "http://localhost:" + upstream.getAddress().getPort() + "/sat/{z}/{x}/{y}.jpg?key={key}";
        start();
    }

    @AfterEach
    void upstreamDown() { if (upstream != null) upstream.stop(0); }

    @Test
    void withoutAKeyThePhonesFetchTilesThemselves() throws Exception {
        assertFalse(call("GET", "/api/mirror", null, null).j().get("satellite").asBoolean());
        assertEquals(503, call("GET", "/tiles/sat/3/2/1.jpg", null, null).status());
    }

    @Test
    void aTileIsFetchedOnceThenServedFromTheVolume() throws Exception {
        tilesFrom(200);
        assertTrue(call("GET", "/api/mirror", null, null).j().get("satellite").asBoolean());
        R a = call("GET", "/tiles/sat/3/2/1.jpg", null, null);
        assertEquals(200, a.status());
        assertArrayEquals(jpeg(), a.bytes());
        assertEquals("image/jpeg", a.headers().firstValue("Content-Type").orElse(""));
        assertTrue(seenAgent.contains("SunWhere"), "MapTiler's key wants SunWhere in the User-Agent");
        assertEquals(200, call("GET", "/tiles/sat/3/2/1.jpg", null, null).status());
        assertEquals(1, fetched.get());
        assertEquals(404, call("GET", "/tiles/sat/3/9/1.jpg", null, null).status());   // outside zoom 3's grid
        assertEquals(404, call("GET", "/tiles/sat/21/0/0.jpg", null, null).status());
        assertEquals(404, call("GET", "/tiles/sat/3/2/..%2F1.jpg", null, null).status());
    }

    @Test
    void theDaysCapSendsThePhonesToMapTiler() throws Exception {
        cfg.tileUpstreamDay = 1;
        tilesFrom(200);
        assertEquals(200, call("GET", "/tiles/sat/3/2/1.jpg", null, null).status());
        assertEquals(503, call("GET", "/tiles/sat/3/2/2.jpg", null, null).status());
        assertEquals(200, call("GET", "/tiles/sat/3/2/1.jpg", null, null).status());   // kept ones still served
        assertFalse(call("GET", "/api/mirror", null, null).j().get("satellite").asBoolean());
    }

    @Test
    void seedingFillsTheLandmarksThenTheWorldAndResumes() throws Exception {
        cfg.seedMaxZoom = 2;
        tilesFrom(200);
        HttpRequest put = HttpRequest.newBuilder(URI.create(base + "/api/landmarks/big-ben_51501_-125"))
                .header("X-Credit", "Photo: x").PUT(HttpRequest.BodyPublishers.ofByteArray(jpeg())).build();
        assertEquals(204, http.send(put, HttpResponse.BodyHandlers.discarding()).statusCode());
        assertEquals(54, app.mirror.seed(54));                          // 6 zooms x 9 tiles round Big Ben first
        int z17x = Mirror.tileX(-0.125, 17), z17y = Mirror.tileY(51.501, 17);
        assertEquals(200, call("GET", "/tiles/sat/17/" + z17x + "/" + z17y + ".jpg", null, null).status());
        assertEquals(54, fetched.get());                                // served from the volume
        assertEquals(3, app.mirror.seed(3));                            // the world: zoom 0, then 1...
        assertEquals(2, app.mirror.seed(2));
        assertEquals(59, fetched.get());
        assertEquals(16, app.mirror.seed(100));                         // zoom 1 was done: zoom 2's 16, resumed
        assertEquals(0, app.mirror.seed(100));                           // all of zoom 0 to 2 kept
        assertEquals(200, call("GET", "/tiles/sat/2/3/3.jpg", null, null).status());
        assertEquals(75, fetched.get());
    }

    @Test
    void seedingStopsAtTheDaysCap() throws Exception {
        cfg.tileUpstreamDay = 4;
        tilesFrom(200);
        assertEquals(200, call("GET", "/tiles/sat/5/1/1.jpg", null, null).status());   // a phone first
        assertEquals(3, app.mirror.seed(1000));
        assertFalse(call("GET", "/api/mirror", null, null).j().get("satellite").asBoolean());
    }

    @Test
    void aFailedUpstreamIsNotKept() throws Exception {
        tilesFrom(500);
        assertEquals(502, call("GET", "/tiles/sat/3/2/1.jpg", null, null).status());
        assertEquals(502, call("GET", "/tiles/sat/3/2/1.jpg", null, null).status());
        assertEquals(2, fetched.get());
    }

    @Test
    void withNoCapNothingIsPruned() throws Exception {
        tilesFrom(200);
        for (int y = 0; y < 8; y++) assertEquals(200, call("GET", "/tiles/sat/3/1/" + y + ".jpg", null, null).status());
        app.mirror.prune();
        for (int y = 0; y < 8; y++) assertEquals(200, call("GET", "/tiles/sat/3/1/" + y + ".jpg", null, null).status());
        assertEquals(8, fetched.get());
    }

    @Test
    void theFirstCityCoverIsKeptForGood() throws Exception {
        assertEquals(404, call("GET", "/api/covers/riyadh", null, null).status());
        byte[] first = png(), second = png();
        second[11] = 7;
        assertEquals(204, call("PUT", "/api/covers/riyadh", null, first).status());     // no account needed
        assertEquals(204, call("PUT", "/api/covers/riyadh", "any-token-at-all-here", second).status());
        R got = call("GET", "/api/covers/riyadh", null, null);
        assertEquals(200, got.status());
        assertArrayEquals(first, got.bytes());                                         // nobody changes it
        assertEquals(400, call("PUT", "/api/covers/dubai", null, jpeg()).status());
        assertEquals(204, call("PUT", "/api/covers/" + URLEncoder.encode("الرياض", StandardCharsets.UTF_8), null, png()).status());
        assertEquals(200, call("GET", "/api/covers/" + URLEncoder.encode("الرياض", StandardCharsets.UTF_8), null, null).status());
        assertEquals(404, call("GET", "/api/covers/..", null, null).status());
        HttpRequest del = HttpRequest.newBuilder(URI.create(base + "/api/admin/covers/riyadh")).header("X-Admin-Token", "admin-secret").DELETE().build();
        assertEquals(204, http.send(del, HttpResponse.BodyHandlers.discarding()).statusCode());
        assertEquals(404, call("GET", "/api/covers/riyadh", null, null).status());
        assertEquals(204, call("PUT", "/api/covers/riyadh", null, second).status());    // removed: the next phone's is kept
        assertArrayEquals(second, call("GET", "/api/covers/riyadh", null, null).bytes());
    }

    @Test
    void aLandmarkPhotoComesWithItsCredit() throws Exception {
        String key = "big-ben_51501_-125";
        assertEquals(404, call("GET", "/api/landmarks/" + key, null, null).status());
        String credit = "Photo: Jane Doe · CC BY-SA 4.0 · Wikimedia Commons";
        HttpRequest put = HttpRequest.newBuilder(URI.create(base + "/api/landmarks/" + key))
                .header("X-Credit", URLEncoder.encode(credit, StandardCharsets.UTF_8))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(jpeg())).build();
        assertEquals(204, http.send(put, HttpResponse.BodyHandlers.discarding()).statusCode());
        R got = call("GET", "/api/landmarks/" + key, null, null);
        assertEquals(200, got.status());
        assertArrayEquals(jpeg(), got.bytes());
        assertEquals(credit, java.net.URLDecoder.decode(got.headers().firstValue("X-Credit").orElse(""), StandardCharsets.UTF_8));
        assertEquals(400, call("PUT", "/api/landmarks/" + key.replace("big", "tall"), null, jpeg()).status());   // no credit
        assertEquals(404, call("GET", "/api/landmarks/not-a-key", null, null).status());
        assertEquals(1L, ((Number) app.mirror.stats().get("landmark_photos")).longValue());
    }
}
