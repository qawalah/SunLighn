package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.*;

/** The web map (server 0.8): its page and files, and the public guides' shots read from their codes for its pins. */
class MapTest {
    @TempDir Path dir;
    App app;
    String base;
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();
    int n;

    @BeforeEach
    void up() throws Exception {
        Config cfg = new Config();
        cfg.port = 0;
        cfg.dataDir = dir;
        cfg.holdSeconds = 0;
        cfg.backups = false;
        cfg.trustProxy = true;
        app = new App(cfg).start();
        base = "http://localhost:" + app.port();
        cfg.publicUrl = base;
    }

    @AfterEach
    void down() { app.stop(); }

    record R(int status, String body) {
        JsonNode j() throws Exception { return new ObjectMapper().readTree(body); }
    }

    R call(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).header("Fly-Client-IP", "10.7.0." + (++n % 250));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpRequest.BodyPublisher p = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
        if (body != null) b.header("Content-Type", "application/json");
        HttpResponse<String> r = http.send(b.method(method, p).build(), HttpResponse.BodyHandlers.ofString());
        return new R(r.statusCode(), r.body());
    }

    String account(String handle) throws Exception {
        R r = call("POST", "/api/accounts", null, Map.of("name", "N " + handle, "handle", handle));
        assertEquals(201, r.status(), r.body());
        return r.j().get("token").asText();
    }

    /** A code the way the app's ShotLink writes it: deflated, URL-safe base64, no padding. */
    static String code(String text) {
        Deflater d = new Deflater(9, true);
        d.setInput(text.getBytes(StandardCharsets.UTF_8));
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[256];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    @Test
    void readsTheAppsCode() {
        ShotCode.Shot s = ShotCode.read(code("1|Water+Tower|26.302|50.2225|26.2969|50.2185|0|30|3|1765900000000|1|Water+Tower|0|"));
        assertNotNull(s);
        assertEquals(26.302, s.youLat(), 1e-9);
        assertEquals(50.2185, s.subLon(), 1e-9);
        assertTrue(s.moon());
        assertEquals(1765900000000L, s.timeMs());
        assertEquals("Water Tower", s.subject());
        assertNull(ShotCode.read("AbC_123-xyz"));
        assertNull(ShotCode.read(code("2|x|0|0|0|0|0|0|0|0|0||0|")));
        assertNull(ShotCode.read(code("1|x|99|0|0|0|0|0|0|0|0||0|")));
    }

    @Test
    void pinsOnlyPublicShotsWithAPlace() throws Exception {
        String o = account("mapper");
        String good = code("1|Arch|24.723|46.67|24.7114|46.6744|0|30|3|1765900000000|0|Arch|0|");
        call("PUT", "/api/guides/guide-map1", o, Map.of("title", "Kingdom Centre", "city", "Riyadh", "month", 1, "year", 2027, "level", "public",
                "shots", List.of(Map.of("name", "The arch", "code", good), Map.of("name", "broken", "code", "AbC_123-xyz"))));
        call("PUT", "/api/guides/guide-map2", o, Map.of("title", "Hidden", "city", "Riyadh", "month", 1, "year", 2027, "level", "link",
                "shots", List.of(Map.of("name", "n", "code", good))));
        call("PUT", "/api/guides/guide-map3", o, Map.of("title", "No place", "city", "Doha", "month", 11, "year", 2026, "level", "public",
                "shots", List.of(Map.of("name", "n", "code", "AbC_123-xyz"))));
        JsonNode list = call("GET", "/api/map/guides", null, null).j();
        assertEquals(1, list.size(), list.toString());
        JsonNode g = list.get(0);
        assertEquals("guide-map1", g.get("id").asText());
        assertEquals(1, g.get("shots").size());
        JsonNode s = g.get("shots").get(0);
        assertEquals(24.7114, s.get("sub").get(0).asDouble(), 1e-9);
        assertEquals(46.67, s.get("you").get(1).asDouble(), 1e-9);
        assertEquals(good, s.get("code").asText());
    }

    @Test
    void servesThePageAndItsFilesOnly() throws Exception {
        for (String[] f : new String[][]{{"/map", "text/html"}, {"/map/map.js", "text/javascript"}, {"/map/astro.js", "text/javascript"},
                {"/map/map.css", "text/css"}, {"/map/leaflet.js", "text/javascript"}, {"/map/fonts/IBMPlexMono-Medium.woff2", "font/woff2"}}) {
            HttpResponse<byte[]> r = http.send(HttpRequest.newBuilder(URI.create(base + f[0])).build(), HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, r.statusCode(), f[0]);
            assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith(f[1]), f[0]);
        }
        assertEquals(404, call("GET", "/map/..%2Fopen.html", null, null).status());
        assertEquals(404, call("GET", "/map/nothing.js", null, null).status());
        assertTrue(call("GET", "/", null, null).body().contains("href=\"/map\""));
    }
}
