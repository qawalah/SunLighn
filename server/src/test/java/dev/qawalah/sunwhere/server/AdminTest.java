package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Admin stats and ban (people design, task 6). */
class AdminTest {
    @TempDir Path dir;
    App app;
    Config cfg;
    String base;
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();
    int n;

    @BeforeEach
    void up() throws Exception {
        cfg = new Config();
        cfg.port = 0;
        cfg.dataDir = dir;
        cfg.holdSeconds = 0;
        cfg.backups = false;
        cfg.trustProxy = true;
        cfg.adminToken = "admin-secret";
        app = new App(cfg).start();
        base = "http://localhost:" + app.port();
    }

    @AfterEach
    void down() { app.stop(); }

    record R(int status, String body) {
        JsonNode j() throws Exception { return new ObjectMapper().readTree(body); }
    }

    R call(String method, String path, String token, String admin, Object body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).header("Fly-Client-IP", "10.7.0." + (++n % 250));
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (admin != null) b.header("X-Admin-Token", admin);
        HttpRequest.BodyPublisher p = body instanceof byte[] bytes ? HttpRequest.BodyPublishers.ofByteArray(bytes)
                : body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
        if (body != null && !(body instanceof byte[])) b.header("Content-Type", "application/json");
        HttpResponse<String> r = http.send(b.method(method, p).build(), HttpResponse.BodyHandlers.ofString());
        return new R(r.statusCode(), r.body());
    }

    String account(String handle) throws Exception {
        R r = call("POST", "/api/accounts", null, null, Map.of("name", "N " + handle, "handle", handle));
        assertEquals(201, r.status(), r.body());
        return r.j().get("token").asText();
    }

    Map<String, Object> guide(String level, String city) {
        return Map.of("title", "T", "city", city, "month", 11, "year", 2026, "level", level,
                "shots", List.of(Map.of("name", "n", "code", "AbC_123-xyz")));
    }

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};

    @Test
    void statsNeedTheToken() throws Exception {
        assertEquals(403, call("GET", "/api/admin/stats", null, null, null).status());
        assertEquals(403, call("GET", "/api/admin/stats", null, "wrong", null).status());
        assertEquals(200, call("GET", "/api/admin/stats", null, "admin-secret", null).status());
        assertEquals(200, call("GET", "/admin", null, null, null).status(), "the page itself asks for the token");
    }

    @Test
    void theSharedShotPageIsServed() throws Exception {
        R r = call("GET", "/s/", null, null, null);
        assertEquals(200, r.status());
        assertEquals(200, call("GET", "/s", null, null, null).status());
    }

    @Test
    void theAdminPageCannotBeTurnedAgainstTheOwner() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/admin")).GET().build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        String csp = r.headers().firstValue("Content-Security-Policy").orElse("");
        assertTrue(csp.contains("script-src 'nonce-"), csp);
        assertFalse(csp.replaceAll("style-src[^;]*;?", "").contains("unsafe-inline"), "scripts and handlers must not be inline-open: " + csp);
        String nonce = csp.replaceAll(".*script-src 'nonce-([^']+)'.*", "$1");
        assertTrue(r.body().contains("<script nonce=\"" + nonce + "\">"), "the page's own script carries the nonce");
        assertFalse(r.body().contains("innerHTML"), "names are user text: build cells with textContent");
        // a city name that is a script must come out as text in the stats JSON, which the page shows with textContent
        String a = account("hacker");
        call("PUT", "/api/guides/guide-0001", a, null, Map.of("title", "T", "city", "<img src=x onerror=alert(1)>", "month", 11, "year", 2026,
                "level", "public", "shots", List.of(Map.of("name", "n", "code", "AbC_123-xyz"))));
        JsonNode s = call("GET", "/api/admin/stats", null, "admin-secret", null).j();
        assertEquals("<img src=x onerror=alert(1)>", s.get("top_cities").get(0).get("name").asText());
    }

    @Test
    void statsCountEverything() throws Exception {
        String a = account("aya"), b = account("bader"), c = account("carl");
        call("PUT", "/api/guides/guide-0001", a, null, guide("public", "Doha"));
        call("PUT", "/api/guides/guide-0002", a, null, guide("public", "Doha"));
        call("PUT", "/api/guides/guide-0003", a, null, guide("friends", "Dubai"));
        call("PUT", "/api/guides/guide-0004", b, null, guide("link", "Dubai"));
        call("PUT", "/api/guides/guide-0001/photos/1", a, null, JPEG);
        call("POST", "/api/people/aya/follow", b, null, null);
        call("POST", "/api/people/aya/friend", b, null, null);
        call("POST", "/api/people/bader/friend", a, null, null);          // friends
        call("POST", "/api/people/carl/friend", a, null, null);           // pending
        call("POST", "/api/people/carl/block", b, null, null);
        call("POST", "/api/guides/guide-0001/like", b, null, null);
        call("POST", "/api/guides/guide-0001/photos/1/like", b, null, null);
        call("POST", "/api/guides/guide-0001/rating", b, null, Map.of("stars", 5));
        call("POST", "/api/guides/guide-0002/report", c, null, Map.of("reason", "spam"));
        JsonNode s = call("GET", "/api/admin/stats", null, "admin-secret", null).j();
        assertEquals(3, s.get("accounts").get("total").asInt());
        assertEquals(3, s.get("accounts").get("new_7d").asInt());
        assertEquals(0, s.get("accounts").get("banned").asInt());
        assertEquals(4, s.get("guides").get("total").asInt());
        assertEquals(2, s.get("guides").get("public").asInt());
        assertEquals(1, s.get("guides").get("friends").asInt());
        assertEquals(1, s.get("guides").get("link").asInt());
        assertEquals(1, s.get("photos").asInt());
        assertEquals(2, s.get("likes").asInt());
        assertEquals(1, s.get("follows").asInt());
        assertEquals(1, s.get("friendships").asInt());
        assertEquals(1, s.get("pending_requests").asInt());
        assertEquals(1, s.get("blocks").asInt());
        assertEquals(1, s.get("ratings").asInt());
        assertEquals(1, s.get("open_reports").asInt());
        assertEquals("Doha", s.get("top_cities").get(0).get("name").asText());
        assertEquals(2, s.get("top_cities").get(0).get("guides").asInt());
        assertTrue(s.get("db_bytes").asLong() > 0);
        assertTrue(s.get("storage_bytes").asLong() > 0);
        assertTrue(s.get("requests_today").asLong() >= 10);
    }

    @Test
    void banAndUnban() throws Exception {
        String a = account("aya"), b = account("bader");
        call("PUT", "/api/guides/guide-0001", a, null, guide("public", "Doha"));
        assertEquals(403, call("POST", "/api/admin/accounts/aya/ban", null, null, null).status());
        assertEquals(404, call("POST", "/api/admin/accounts/nobody/ban", null, "admin-secret", null).status());
        assertEquals(204, call("POST", "/api/admin/accounts/aya/ban", null, "admin-secret", null).status());
        assertEquals(401, call("GET", "/api/me", a, null, null).status(), "the token stops working");
        assertEquals(404, call("GET", "/g/guide-0001", null, null, null).status());
        assertEquals(404, call("GET", "/c/doha", null, null, null).status());
        assertEquals(404, call("GET", "/u/aya", null, null, null).status());
        assertEquals(404, call("GET", "/api/people/aya", b, null, null).status());
        assertEquals(1, call("GET", "/api/admin/stats", null, "admin-secret", null).j().get("accounts").get("banned").asInt());
        assertEquals(204, call("POST", "/api/admin/accounts/aya/unban", null, "admin-secret", null).status());
        assertEquals(200, call("GET", "/api/me", a, null, null).status());
        assertEquals(200, call("GET", "/g/guide-0001", null, null, null).status());
    }

    @Test
    void theAdminSetsAPassword() throws Exception {
        String a = account("aya");
        assertEquals(403, call("POST", "/api/admin/accounts/aya/password", null, null, null).status());
        assertEquals(404, call("POST", "/api/admin/accounts/nobody/password", null, "admin-secret", null).status());
        assertEquals(400, call("POST", "/api/admin/accounts/aya/password", null, "admin-secret", Map.of("password", "short")).status());
        R typed = call("POST", "/api/admin/accounts/aya/password", null, "admin-secret", Map.of("password", "a new password"));
        assertEquals(200, typed.status(), typed.body());
        assertEquals("a new password", typed.j().get("password").asText());
        assertEquals(401, call("GET", "/api/me", a, null, null).status(), "the phones signed in are signed out");
        R in = call("POST", "/api/accounts/recover", null, null, Map.of("name", "aya", "password", "a new password"));
        assertEquals(200, in.status(), in.body());
        R made = call("POST", "/api/admin/accounts/@aya/password", null, "admin-secret", null);
        String pw = made.j().get("password").asText();
        assertTrue(made.j().get("made").asBoolean() && pw.length() >= 8, pw);
        assertEquals(403, call("POST", "/api/accounts/recover", null, null, Map.of("name", "aya", "password", "a new password")).status());
        assertEquals(200, call("POST", "/api/accounts/recover", null, null, Map.of("name", "aya", "password", pw)).status());
    }

    @Test
    void eachTileListsWhatItCounts() throws Exception {
        String a = account("aya"), b = account("bader"), c = account("carl");
        call("PUT", "/api/guides/guide-0001", a, null, guide("public", "Doha"));
        call("PUT", "/api/guides/guide-0002", b, null, guide("link", "Dubai"));
        call("PUT", "/api/guides/guide-0001/photos/1", a, null, JPEG);
        call("POST", "/api/people/aya/follow", b, null, null);
        call("POST", "/api/people/carl/friend", a, null, null);
        call("POST", "/api/people/carl/block", b, null, null);
        call("POST", "/api/guides/guide-0001/like", b, null, null);
        call("POST", "/api/guides/guide-0001/rating", c, null, Map.of("stars", 4));
        call("POST", "/api/guides/guide-0001/report", c, null, Map.of("reason", "spam"));
        call("POST", "/api/admin/accounts/carl/ban", null, "admin-secret", null);
        assertEquals(403, call("GET", "/api/admin/list/accounts", null, null, null).status());
        assertEquals(404, call("GET", "/api/admin/list/nothing", null, "admin-secret", null).status());
        JsonNode acc = call("GET", "/api/admin/list/accounts", null, "admin-secret", null).j();
        assertEquals("account", acc.get("kind").asText());
        assertEquals(3, acc.get("rows").size());
        JsonNode banned = call("GET", "/api/admin/list/banned", null, "admin-secret", null).j().get("rows");
        assertEquals(1, banned.size());
        assertEquals("carl", banned.get(0).get("handle").asText());
        JsonNode pub = call("GET", "/api/admin/list/public", null, "admin-secret", null).j();
        assertEquals("guide", pub.get("kind").asText());
        assertEquals("guide-0001", pub.get("rows").get(0).get("id").asText());
        assertEquals(1, pub.get("rows").get(0).get("reports").asInt());
        assertEquals("guide-0002", call("GET", "/api/admin/list/link", null, "admin-secret", null).j().get("rows").get(0).get("id").asText());
        assertEquals(2, call("GET", "/api/admin/list/guides", null, "admin-secret", null).j().get("rows").size());
        assertEquals("aya", call("GET", "/api/admin/list/pending", null, "admin-secret", null).j().get("rows").get(0).get("asked_by").asText());
        assertEquals("bader", call("GET", "/api/admin/list/follows", null, "admin-secret", null).j().get("rows").get(0).get("follower").asText());
        assertEquals("carl", call("GET", "/api/admin/list/blocks", null, "admin-secret", null).j().get("rows").get(0).get("blocked").asText());
        assertEquals("bader", call("GET", "/api/admin/list/likes", null, "admin-secret", null).j().get("rows").get(0).get("liked_by").asText());
        assertEquals(4, call("GET", "/api/admin/list/ratings", null, "admin-secret", null).j().get("rows").get(0).get("stars").asInt());
        assertEquals("spam", call("GET", "/api/admin/list/reports", null, "admin-secret", null).j().get("rows").get(0).get("reason").asText());
        assertEquals(1, call("GET", "/api/admin/list/photos", null, "admin-secret", null).j().get("rows").get(0).get("photos").asInt());
        String slug = call("GET", "/api/admin/stats", null, "admin-secret", null).j().get("top_cities").get(0).get("slug").asText();
        assertEquals("guide-0001", call("GET", "/api/admin/list/city?city=" + slug, null, "admin-secret", null).j().get("rows").get(0).get("id").asText());
    }
}
