package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.*;

/** The 0.11 tests' server: a real one on a port of its own, and short ways to talk to it. Each request comes from an address of its own. */
abstract class Rig {
    @TempDir Path dir;
    App app;
    Config cfg;
    String base;
    final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper JSON = new ObjectMapper();
    private int n;
    /** When set, every request comes from here. */
    String from;

    @BeforeEach
    void up() throws Exception {
        cfg = new Config();
        cfg.port = 0;
        cfg.dataDir = dir;
        cfg.holdSeconds = 0;
        cfg.backups = false;
        cfg.trustProxy = true;
        cfg.adminToken = "admin-secret-of-24-letters";
        start();
    }

    void start() throws Exception {
        app = new App(cfg).start();
        base = "http://localhost:" + app.port();
    }

    void again() throws Exception {
        app.stop();
        start();
    }

    @AfterEach
    void down() { app.stop(); }

    record R(int status, byte[] bytes, HttpHeaders headers) {
        String text() { return new String(bytes, StandardCharsets.UTF_8); }
        JsonNode j() throws Exception { return JSON.readTree(bytes); }
        String head(String k) { return headers.firstValue(k).orElse(""); }
    }

    R call(String method, String path, String token, Object body, String... headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .header("Fly-Client-IP", from != null ? from : "10.4." + (++n / 250) + "." + n % 250);
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (headers.length > 0) b.headers(headers);
        HttpRequest.BodyPublisher p = body instanceof byte[] bytes ? HttpRequest.BodyPublishers.ofByteArray(bytes)
                : body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body instanceof String s ? s : JSON.writeValueAsString(body));
        HttpResponse<byte[]> r = http.send(b.method(method, p).build(), HttpResponse.BodyHandlers.ofByteArray());
        return new R(r.statusCode(), r.body(), r.headers());
    }

    R admin(String method, String path, Object body) throws Exception {
        return call(method, "/api/admin/" + path, null, body, "X-Admin-Token", cfg.adminToken);
    }

    String account(String handle) throws Exception {
        R r = call("POST", "/api/accounts", null, Map.of("name", "N " + handle, "handle", handle, "password", "pass-" + handle));
        assertEquals(201, r.status(), r.text());
        return r.j().get("token").asText();
    }

    static Map<String, Object> guide(String level, String city, String... codes) {
        List<Map<String, Object>> shots = new ArrayList<>();
        for (String c : codes.length == 0 ? new String[]{"AbC_123-xyz"} : codes) shots.add(Map.of("name", "n", "code", c));
        return new HashMap<>(Map.of("title", "T " + city, "city", city, "month", 11, "year", 2026, "level", level, "shots", shots));
    }

    void publish(String token, String id, String level, String city, String... codes) throws Exception {
        R r = call("PUT", "/api/guides/" + id, token, guide(level, city, codes));
        assertTrue(r.status() < 300, r.text());
    }

    /** A share code as the app packs it. */
    static String code(double youLat, double youLon, double subLat, double subLon) {
        byte[] raw = ("1|Shot|" + youLat + "|" + youLon + "|" + subLat + "|" + subLon + "|0|96|4|1766422000000|0|Big+Ben|0|0").getBytes(StandardCharsets.UTF_8);
        Deflater d = new Deflater(9, true);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[512];
        while (!d.finished()) out.write(b, 0, d.deflate(b));
        d.end();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }
}
