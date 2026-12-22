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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The real server on a random port, a temporary data folder, and Java's own HTTP client. */
class ServerTest {
    @TempDir Path dir;
    App app;
    Config cfg;
    String base;
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void up() throws Exception {
        cfg = new Config();
        cfg.port = 0;
        cfg.dataDir = dir;
        cfg.holdSeconds = 0;
        cfg.adminToken = "admin-secret";
        cfg.backups = false;
        start();
    }

    void start() throws Exception {
        app = new App(cfg).start();
        base = "http://localhost:" + app.port();
        cfg.publicUrl = base;
    }

    @AfterEach
    void down() { app.stop(); }

    // ---- helpers

    record R(int status, String body, java.net.http.HttpHeaders headers, byte[] bytes) {
        JsonNode j() throws Exception { return new ObjectMapper().readTree(body); }
    }

    R call(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpRequest.BodyPublisher p = HttpRequest.BodyPublishers.noBody();
        if (body instanceof byte[] bytes) p = HttpRequest.BodyPublishers.ofByteArray(bytes);
        else if (body != null) {
            p = HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
            b.header("Content-Type", "application/json");
        }
        HttpResponse<byte[]> r = http.send(b.method(method, p).build(), HttpResponse.BodyHandlers.ofByteArray());
        return new R(r.statusCode(), new String(r.body(), java.nio.charset.StandardCharsets.UTF_8), r.headers(), r.body());
    }

    String signUp(String name) throws Exception {
        R r = call("POST", "/api/accounts", null, Map.of("name", name));
        assertEquals(201, r.status(), r.body());
        return r.j().get("token").asText();
    }

    Map<String, Object> guide(String title, String city, boolean listed) {
        return Map.of("title", title, "city", city, "month", 11, "year", 2026, "summary", "Golden hour at the Corniche.",
                "listed", listed, "shots", java.util.List.of(Map.of("name", "Water tower", "code", "AbC_123-xyz")));
    }

    static byte[] png() { return Pictures.PNG; }

    static byte[] jpeg() { return Pictures.JPEG; }

    // ---- accounts

    @Test
    void accountGetsATokenAndARecoveryCodeAndNamesAreUnique() throws Exception {
        R r = call("POST", "/api/accounts", null, Map.of("name", "Sara"));
        assertEquals(201, r.status());
        assertTrue(r.j().get("token").asText().length() >= 40);
        assertTrue(r.j().get("recovery").asText().matches("[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}"));
        assertEquals(409, call("POST", "/api/accounts", null, Map.of("name", "sara")).status());
        assertEquals(400, call("POST", "/api/accounts", null, Map.of("name", "<script>")).status());
        assertEquals("Sara", call("GET", "/api/me", r.j().get("token").asText(), null).j().get("name").asText());
        assertEquals(401, call("GET", "/api/me", "wrong-token-wrong-token", null).status());
    }

    @Test
    void recoverySignsAnotherPhoneInAndLeavesTheFirst() throws Exception {
        R r = call("POST", "/api/accounts", null, Map.of("name", "Omar"));
        String old = r.j().get("token").asText();
        String code = r.j().get("recovery").asText();
        assertEquals(403, call("POST", "/api/accounts/recover", null, Map.of("name", "Omar", "recovery", "AAAA-BBBB-CCCC")).status());
        R ok = call("POST", "/api/accounts/recover", null, Map.of("name", "omar", "recovery", code.toLowerCase()));
        assertEquals(200, ok.status(), ok.body());
        assertEquals(200, call("GET", "/api/me", ok.j().get("token").asText(), null).status());
        assertEquals(200, call("GET", "/api/me", old, null).status(), "0.11: each phone has its own token");
    }

    @Test
    void thePersonChoosesThePassword() throws Exception {
        assertEquals(400, call("POST", "/api/accounts", null, Map.of("name", "Lina", "password", "short")).status());
        R r = call("POST", "/api/accounts", null, Map.of("name", "Lina", "password", "My own Pass 42"));
        assertEquals(201, r.status(), r.body());
        assertFalse(r.j().has("recovery"), "no generated code when the person chose a password");
        assertEquals(403, call("POST", "/api/accounts/recover", null, Map.of("name", "Lina", "password", "my own pass 42")).status());
        R ok = call("POST", "/api/accounts/recover", null, Map.of("name", "Lina", "password", "My own Pass 42"));
        assertEquals(200, ok.status(), ok.body());
    }

    @Test
    void aForgottenPasswordIsResetByEmail() throws Exception {
        java.util.List<String> mails = new java.util.ArrayList<>();
        Mailer.sink = (to, text) -> mails.add(to + "|" + text);
        try {
            R r = call("POST", "/api/accounts", null, Map.of("name", "Maha", "password", "first password", "email", "Maha@Example.com"));
            assertEquals(201, r.status(), r.body());
            String old = r.j().get("token").asText();
            assertEquals("maha@example.com", call("GET", "/api/me", old, null).j().get("email").asText());
            assertEquals(400, call("POST", "/api/accounts/forgot", null, Map.of("email", "nonsense")).status());
            assertEquals(200, call("POST", "/api/accounts/forgot", null, Map.of("email", "nobody@example.com")).status());
            assertTrue(mails.isEmpty(), "no mail for an address nobody has");
            assertEquals(200, call("POST", "/api/accounts/forgot", null, Map.of("email", "maha@example.com")).status());
            assertEquals(1, mails.size());
            String code = mails.get(0).replaceAll("(?s).*code is (\\d{6}).*", "$1");
            assertEquals(403, call("POST", "/api/accounts/reset", null, Map.of("email", "maha@example.com", "code", "000000", "password", "second password")).status());
            R ok = call("POST", "/api/accounts/reset", null, Map.of("email", "maha@example.com", "code", code, "password", "second password"));
            assertEquals(200, ok.status(), ok.body());
            assertEquals(401, call("GET", "/api/me", old, null).status());
            assertEquals(200, call("POST", "/api/accounts/recover", null, Map.of("name", "Maha", "password", "second password")).status());
            assertEquals(403, call("POST", "/api/accounts/reset", null, Map.of("email", "maha@example.com", "code", code, "password", "third password")).status(), "a code works once");
            assertEquals(409, call("PUT", "/api/me/email", signUp("Other"), Map.of("email", "maha@example.com")).status());
        } finally {
            Mailer.sink = null;
        }
    }

    @Test
    void newAccountsAreLimitedPerAddress() throws Exception {
        for (int i = 0; i < 5; i++) signUp("User" + i);
        assertEquals(429, call("POST", "/api/accounts", null, Map.of("name", "User9")).status());
    }

    // ---- 0.6: avatars and a shot's own photo

    @Test
    void anAvatarIsSetShownAndTakenOff() throws Exception {
        String t = signUp("Hamza");
        String handle = call("GET", "/api/me", t, null).j().get("handle").asText();
        assertEquals(0, call("GET", "/api/me", t, null).j().get("avatar").asLong());
        assertEquals(404, call("GET", "/u/" + handle + "/avatar.jpg", null, null).status());
        assertEquals(400, call("PUT", "/api/me/avatar", t, png()).status());
        R put = call("PUT", "/api/me/avatar", t, jpeg());
        assertEquals(200, put.status(), put.body());
        long v = put.j().get("avatar").asLong();
        assertTrue(v > 0);
        assertArrayEquals(jpeg(), call("GET", "/u/" + handle + "/avatar.jpg", null, null).bytes());
        assertEquals(v, call("GET", "/api/people/" + handle, null, null).j().get("avatar").asLong());
        call("PUT", "/api/guides/guide-0101", t, guide("Corniche", "Al Khobar", true));
        assertEquals(v, call("GET", "/api/me/guides", t, null).j().get(0).get("authorAvatar").asLong());
        assertEquals(204, call("DELETE", "/api/me/avatar", t, null).status());
        assertEquals(404, call("GET", "/u/" + handle + "/avatar.jpg", null, null).status());
    }

    @Test
    void aTripsShotsKeepTheirOwnPhotos() throws Exception {
        String t = signUp("Nora");
        Map<String, Object> g = Map.of("title", "Jeddah", "city", "Jeddah", "month", 12, "year", 2026, "level", "public",
                "shots", java.util.List.of(Map.of("name", "Fountain", "code", "AbC_1", "photo", 1),
                        Map.of("name", "Flagpole", "code", "AbC_2"), Map.of("name", "Tower", "code", "AbC_3", "photo", 12, "about", "A slim tower beside a low red sun.")));
        assertEquals(201, call("PUT", "/api/guides/guide-0102", t, g).status());
        assertEquals(204, call("PUT", "/api/guides/guide-0102/photos/12", t, jpeg()).status());
        JsonNode shots = call("GET", "/api/me/guides", t, null).j().get(0).get("shots");
        assertEquals(1, shots.get(0).get("photo").asInt());
        assertFalse(shots.get(1).has("photo"));
        assertEquals(12, shots.get(2).get("photo").asInt());
        assertEquals("A slim tower beside a low red sun.", shots.get(2).get("about").asText());   // 0.7
        assertFalse(shots.get(0).has("about"));
        assertArrayEquals(jpeg(), call("GET", "/g/guide-0102/photo/12.jpg", null, null).bytes());
    }

    // ---- guides

    @Test
    void publishPageCityAndSitemap() throws Exception {
        String t = signUp("Layla");
        R put = call("PUT", "/api/guides/guide-0001", t, guide("Khobar at sunset", "Al Khobar", true));
        assertEquals(201, put.status(), put.body());
        assertEquals(base + "/g/guide-0001", put.j().get("url").asText());
        assertEquals(204, call("PUT", "/api/guides/guide-0001/card", t, png()).status());
        assertEquals(204, call("PUT", "/api/guides/guide-0001/photos/1", t, jpeg()).status());

        R page = call("GET", "/g/guide-0001", null, null);
        assertEquals(200, page.status());
        assertTrue(page.body().contains("<meta property=\"og:title\" content=\"Khobar at sunset · Al Khobar · SunWhere\">"), page.body());
        assertTrue(page.body().contains("twitter:card\" content=\"summary_large_image\""));
        assertTrue(page.body().contains(base + "/g/guide-0001/card.png?v="));
        assertTrue(page.body().contains("/g/guide-0001/photo/1.jpg"));
        assertTrue(page.body().contains("#AbC_123-xyz"), "the key that opens the app carries the shot's code");
        R card = call("GET", "/g/guide-0001/card.png", null, null);
        assertArrayEquals(png(), card.bytes());
        assertEquals("image/png", card.headers().firstValue("content-type").orElse(""));

        R city = call("GET", "/c/al-khobar", null, null);
        assertEquals(200, city.status());
        assertTrue(city.body().contains("November 2026") && city.body().contains("Khobar at sunset"));
        assertTrue(call("GET", "/", null, null).body().contains("Al Khobar"));
        String map = call("GET", "/sitemap.xml", null, null).body();
        assertTrue(map.contains("/g/guide-0001") && map.contains("/c/al-khobar"));
        assertEquals(404, call("GET", "/c/nowhere", null, null).status());
    }

    @Test
    void unlistedGuideOpensByLinkButIsNotInTheCity() throws Exception {
        String t = signUp("Noor");
        call("PUT", "/api/guides/guide-0002", t, guide("Private-ish", "Riyadh", false));
        assertEquals(200, call("GET", "/g/guide-0002", null, null).status());
        assertEquals(404, call("GET", "/c/riyadh", null, null).status());
        assertFalse(call("GET", "/sitemap.xml", null, null).body().contains("guide-0002"));
    }

    @Test
    void newAccountsWaitInTheirHold() throws Exception {
        app.stop();
        cfg.holdSeconds = 3600;
        start();
        String t = signUp("Fresh");
        call("PUT", "/api/guides/guide-0003", t, guide("Waiting", "Dubai", true));
        assertEquals(404, call("GET", "/c/dubai", null, null).status(), "listed pages wait for the hold");
        assertEquals(200, call("GET", "/g/guide-0003", null, null).status(), "the link works at once");
    }

    @Test
    void onlyTheOwnerChangesAGuide() throws Exception {
        String a = signUp("Aya"), b = signUp("Bader");
        assertEquals(201, call("PUT", "/api/guides/guide-0004", a, guide("Mine", "Doha", true)).status());
        assertEquals(403, call("PUT", "/api/guides/guide-0004", b, guide("Stolen", "Doha", true)).status());
        assertEquals(403, call("DELETE", "/api/guides/guide-0004", b, null).status());
        assertEquals(401, call("PUT", "/api/guides/guide-0004", null, guide("None", "Doha", true)).status());
        assertEquals(200, call("PUT", "/api/guides/guide-0004", a, guide("Mine, edited", "Doha", true)).status());
        assertEquals("Mine, edited", call("GET", "/api/guides/guide-0004", null, null).j().get("title").asText());
        assertEquals(204, call("DELETE", "/api/guides/guide-0004", a, null).status());
        assertEquals(404, call("GET", "/g/guide-0004", null, null).status());
    }

    @Test
    void badGuidesAreRefusedWithAReason() throws Exception {
        String t = signUp("Careful");
        Map<String, Object> bad = new java.util.HashMap<>(guide("x", "Doha", true));
        bad.put("month", 13);
        assertEquals(400, call("PUT", "/api/guides/guide-0005", t, bad).status());
        bad = new java.util.HashMap<>(guide("x", "Doha", true));
        bad.put("shots", java.util.List.of(Map.of("name", "n", "code", "<bad>")));
        assertEquals(400, call("PUT", "/api/guides/guide-0005", t, bad).status());
        bad.put("shots", java.util.List.of());
        assertEquals(400, call("PUT", "/api/guides/guide-0005", t, bad).status());
        assertEquals(400, call("PUT", "/api/guides/short", t, guide("x", "Doha", true)).status());
        assertEquals(404, call("GET", "/g/guide-0005", null, null).status());
    }

    @Test
    void titlesAreEscapedOnThePage() throws Exception {
        String t = signUp("Hacker");
        call("PUT", "/api/guides/guide-0006", t, guide("<img src=x onerror=alert(1)>", "Doha", true));
        String body = call("GET", "/g/guide-0006", null, null).body();
        assertFalse(body.contains("<img src=x"), "the title must not become a tag");
        assertTrue(body.contains("&lt;img src=x"));
    }

    // ---- media

    @Test
    void mediaMustBeWhatItSaysAndFitTheLimits() throws Exception {
        String t = signUp("Media");
        call("PUT", "/api/guides/guide-0007", t, guide("M", "Doha", true));
        assertEquals(400, call("PUT", "/api/guides/guide-0007/card", t, jpeg()).status());
        assertEquals(400, call("PUT", "/api/guides/guide-0007/photos/1", t, png()).status());
        assertEquals(400, call("PUT", "/api/guides/guide-0007/photos/21", t, jpeg()).status());
        byte[] big = new byte[3_100_000];
        System.arraycopy(jpeg(), 0, big, 0, jpeg().length);
        assertEquals(413, call("PUT", "/api/guides/guide-0007/photos/2", t, big).status());
        assertEquals(204, call("PUT", "/api/guides/guide-0007/photos/2", t, jpeg()).status());
        assertEquals(1, call("GET", "/api/guides/guide-0007", null, null).j().get("photos").asInt());
        assertEquals(204, call("DELETE", "/api/guides/guide-0007/photos/2", t, null).status());
        assertEquals(0, call("GET", "/api/guides/guide-0007", null, null).j().get("photos").asInt());
        assertEquals(404, call("GET", "/g/guide-0007/photo/2.jpg", null, null).status());
        assertEquals(404, call("GET", "/g/guide-0007/photo/..%2f1.jpg", null, null).status());
    }

    // ---- ratings, reports, admin

    @Test
    void ratingsAverageAndYouCannotRateYourOwn() throws Exception {
        String a = signUp("Owner1"), b = signUp("Fan1"), c = signUp("Fan2");
        call("PUT", "/api/guides/guide-0008", a, guide("Rated", "Doha", true));
        assertEquals(403, call("POST", "/api/guides/guide-0008/rating", a, Map.of("stars", 5)).status());
        assertEquals(400, call("POST", "/api/guides/guide-0008/rating", b, Map.of("stars", 6)).status());
        call("POST", "/api/guides/guide-0008/rating", b, Map.of("stars", 5));
        call("POST", "/api/guides/guide-0008/rating", c, Map.of("stars", 4));
        R r = call("POST", "/api/guides/guide-0008/rating", c, Map.of("stars", 3));      // c changes their mind
        assertEquals(2, r.j().get("votes").asInt());
        assertEquals(4.0, r.j().get("rating").asDouble(), 0.01);
        assertTrue(call("GET", "/c/doha", null, null).body().contains("4.0 of 5 (2)"));
    }

    @Test
    void threeReportsHideAGuideAndAdminCanBringItBack() throws Exception {
        // five new accounts an hour is the limit, so the reporters come from different "addresses"
        app.stop();
        cfg.trustProxy = true;
        cfg.reportAgeSeconds = 0;
        start();
        String o = signUpFrom("Owner2", "10.0.0.1");
        call("PUT", "/api/guides/guide-0009", o, guide("Spam", "Doha", true));
        for (int i = 0; i < 3; i++) {
            String t = signUpFrom("Reporter" + i, "10.0.1." + i);
            assertEquals(400, call("POST", "/api/guides/guide-0009/report", t, Map.of("reason", " ")).status());
            HttpRequest report = HttpRequest.newBuilder(URI.create(base + "/api/guides/guide-0009/report")).header("Authorization", "Bearer " + t)
                    .header("Fly-Client-IP", "10.0.1." + i).POST(HttpRequest.BodyPublishers.ofString("{\"reason\":\"spam\"}")).build();
            assertEquals(204, http.send(report, HttpResponse.BodyHandlers.discarding()).statusCode());
        }
        assertEquals(404, call("GET", "/g/guide-0009", null, null).status());
        assertEquals(404, call("GET", "/c/doha", null, null).status());
        assertEquals(403, call("POST", "/api/admin/guides/guide-0009/unhide", null, null).status());
        HttpRequest unhide = HttpRequest.newBuilder(URI.create(base + "/api/admin/guides/guide-0009/unhide"))
                .header("X-Admin-Token", "admin-secret").POST(HttpRequest.BodyPublishers.noBody()).build();
        assertEquals(204, http.send(unhide, HttpResponse.BodyHandlers.discarding()).statusCode());
        assertEquals(200, call("GET", "/g/guide-0009", null, null).status());
    }

    String signUpFrom(String name, String ip) throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create(base + "/api/accounts")).header("Fly-Client-IP", ip)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("name", name)))).build();
        HttpResponse<String> s = http.send(r, HttpResponse.BodyHandlers.ofString());
        assertEquals(201, s.statusCode(), s.body());
        return json.readTree(s.body()).get("token").asText();
    }

    @Test
    void deletingTheAccountRemovesItsGuidesAndMedia() throws Exception {
        String t = signUp("Leaver");
        call("PUT", "/api/guides/guide-0010", t, guide("Gone", "Doha", true));
        call("PUT", "/api/guides/guide-0010/card", t, png());
        assertTrue(Files.isDirectory(dir.resolve("media/guide-0010")));
        assertEquals(204, call("DELETE", "/api/me", t, null).status());
        assertEquals(404, call("GET", "/g/guide-0010", null, null).status());
        assertFalse(Files.exists(dir.resolve("media/guide-0010")));
        assertEquals(401, call("GET", "/api/me", t, null).status());
        signUp("Leaver");                       // the name is free again
    }

    @Test
    void healthAndBackup() throws Exception {
        assertEquals("ok", call("GET", "/healthz", null, null).body());
        signUp("Backup");
        Path target = dir.resolve("backup/copy.db");
        new Store(dir).backupTo(target);
        assertTrue(Files.size(target) > 0);
    }
}
