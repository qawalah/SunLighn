package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.*;

/** The public pages (0.11): each answers by itself, says where to stand only when told to, and holds whatever a stranger types. */
class WebTest {
    private static final String ANDROID = "Mozilla/5.0 (Linux; Android 14; Pixel 8) Chrome/130.0 Mobile";
    private static final String EVIL = "</script><script>alert(1)</script>\"'<img src=x onerror=alert(2)>&";

    @TempDir Path dir;
    App app;
    Config cfg;
    String base, token;
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();
    final ZoneId rome = ZoneId.of("Europe/Rome");
    /** St Peter's from the north-east, as the app plans it: the sun at 5° at a December evening. */
    final double[] you = {41.9101, 12.4669}, sub = {41.9022, 12.4539};
    int asked;

    @BeforeEach
    void up() throws Exception {
        cfg = new Config();
        cfg.port = 0;
        cfg.dataDir = dir;
        cfg.holdSeconds = 0;
        cfg.backups = false;
        cfg.zoneLookup = (lat, lon) -> {
            asked++;
            return "Europe/Rome";
        };
        app = new App(cfg).start();
        base = "http://localhost:" + app.port();
        cfg.publicUrl = base;
        token = json.readTree(call("POST", "/api/accounts", null, Map.of("name", "Sara Conte", "handle", "sara", "password", "a-long-one")).body()).get("token").asText();
    }

    @AfterEach
    void down() { app.stop(); }

    HttpResponse<String> call(String method, String path, String agent, Object body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path));
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (agent != null) b.header("User-Agent", agent);
        HttpRequest.BodyPublisher p = HttpRequest.BodyPublishers.noBody();
        if (body instanceof String form) {
            p = HttpRequest.BodyPublishers.ofString(form);
            b.header("Content-Type", "application/x-www-form-urlencoded");
        } else if (body instanceof byte[] bytes) p = HttpRequest.BodyPublishers.ofByteArray(bytes);
        else if (body != null) {
            p = HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
            b.header("Content-Type", "application/json");
        }
        return http.send(b.method(method, p).build(), HttpResponse.BodyHandlers.ofString());
    }

    String get(String path) throws Exception { return call("GET", path, null, null).body(); }

    /** A share code as the app writes it (ShotLink). */
    static String code(String name, double[] you, double[] sub, long at, boolean moon, String subject) {
        String raw = String.join("|", "1", URLEncoder.encode(name, StandardCharsets.UTF_8), "" + you[0], "" + you[1], "" + sub[0], "" + sub[1], "0", "136", "4", "" + at,
                moon ? "1" : "0", URLEncoder.encode(subject, StandardCharsets.UTF_8), "0", "", "", "", "0", "0");
        Deflater d = new Deflater(9, true);
        d.setInput(raw.getBytes(StandardCharsets.UTF_8));
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[512];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    /** The next evening the sun comes down through 5° there. */
    long evening() { return Astro.sunPasses(you[0], you[1], 5, true, System.currentTimeMillis() + 3_600_000); }

    void publish(String id, String title, String level, boolean spot, String about, String... codes) throws Exception {
        List<Map<String, Object>> shots = new java.util.ArrayList<>();
        for (String c : codes) shots.add(Map.of("name", title, "code", c, "about", about, "zone", "Europe/Rome"));
        HttpResponse<String> r = call("PUT", "/api/guides/" + id, null, Map.of("title", title, "city", "Rome", "month", 12, "year", 2026, "summary", about, "level", level, "spot", spot, "shots", shots));
        assertEquals(201, r.statusCode(), r.body());
    }

    @Test
    void theSunAndTheMoonAreTheAppsOwn() throws Exception {
        Path theirs = Path.of("../app/src/main/java/dev/qawalah/sunlighn/Astro.java");
        if (!Files.exists(theirs)) return;                    // the image is built from server/ alone
        String a = Files.readString(theirs), b = Files.readString(Path.of("src/main/java/dev/qawalah/sunwhere/server/Astro.java"));
        assertEquals(a.substring(a.indexOf("class Astro")), b.substring(b.indexOf("class Astro")), "copy app's Astro.java again (only its package line differs)");
    }

    @Test
    void thePostersArtIsTheAppsOwn() throws Exception {
        Path theirs = Path.of("../app/src/main/java/dev/qawalah/sunlighn/Poster.java");
        if (!Files.exists(theirs)) return;
        String a = Files.readString(theirs), b = Files.readString(Path.of("src/main/java/dev/qawalah/sunwhere/server/Poster.java"));
        assertEquals(a.substring(a.indexOf("class Poster")), b.substring(b.indexOf("class Poster")), "copy app's Poster.java again (only its package line and first words differ)");
    }

    @Test
    void aCodeReadsBackAndABadOneIsNoShot() {
        Shot s = Shot.decode(code("Evening & dome", you, sub, 1_800_000_000_000L, true, "St Peter's"));
        assertEquals("Evening & dome", s.name);
        assertEquals("St Peter's", s.subject);
        assertEquals(you[0], s.youLat, 1e-9);
        assertEquals(sub[1], s.subLon, 1e-9);
        assertEquals(1_800_000_000_000L, s.time);
        assertTrue(s.moon);
        for (String bad : new String[]{null, "", "AbC_123-xyz", "%%%", code("x", new double[]{99, 0}, sub, 0, false, ""), "A".repeat(9000)}) assertNull(Shot.decode(bad), bad);
    }

    @Test
    void whereToStandShowsOnlyWhenThePublisherSaidSo() throws Exception {
        long at = evening();
        String c = code("St Peter's", you, sub, at, false, "St Peter's");
        publish("guide-with", "St Peter's", "public", true, "Come early.", c);
        publish("guide-less", "St Peter's", "public", false, "Come early.", c);
        String with = get("/g/guide-with").replace('\u00a0', ' '), less = get("/g/guide-less").replace('\u00a0', ' ');
        for (String s : List.of(with, less)) {
            assertTrue(s.contains(Say.time(at, rome).replace('\u00a0', ' ')) && s.contains(Say.full(Say.day(at, rome)).replace('\u00a0', ' ')), "the day and the time");
            assertTrue(s.contains("Times are Rome time.") && s.contains("the sun 5° up") && s.contains("Come early."));
        }
        assertTrue(with.contains("Stand <b>1.4 km NE</b> of <bdi>St Peter&#39;s</bdi>, looking SW."), with);
        assertTrue(with.contains("class=\"plan\"") && with.contains("google.com/maps/dir") && with.contains("openstreetmap.org") && with.contains("shots.sunwhere") == false);
        assertTrue(less.contains("The exact spot is shown only in the SunWhere app for Android."));
        for (String s : List.of(less, get("/g/guide-less/shot/1.ics"), get("/g/guide-less/all.ics"), get("/c/rome"), get("/u/sara"), get("/")))
            for (String tell : List.of("41.9101", "12.4669", "41.91,", "google.com/maps", "openstreetmap", "LOCATION", "GEO:", "1.4 km"))
                assertFalse(s.replace('\u00a0', ' ').contains(tell), tell);
        assertTrue(get("/g/guide-with/shot/1.ics").contains("GEO:41.910100;12.466900"));
    }

    @Test
    void hostileWordsStayWords() throws Exception {
        String c = code(EVIL, you, sub, evening(), false, EVIL);
        publish("guide-evil", "T " + EVIL.substring(0, 60), "public", true, EVIL, c, c);
        call("POST", "/api/guides/guide-evil/comments", null, Map.of("text", EVIL));
        for (String path : List.of("/g/guide-evil", "/", "/c/rome", "/u/sara", "/s/?d=" + c, "/g/guide-evil/report")) {
            String s = get(path);
            assertFalse(s.contains("<script>alert") || s.contains("<img src=x"), path);
            for (String part : s.split("<script type=\"application/ld\\+json\">")) if (part.startsWith("{")) json.readTree(part.substring(0, part.indexOf("</script>")));
        }
        String ics = get("/g/guide-evil/all.ics");
        for (String line : ics.split("\r\n")) assertTrue(line.startsWith(" ") || line.matches("[A-Z][A-Z-]*[:;].*"), line);
        String two = Ics.text("a\r\nEND:VCALENDAR;b,c\\");
        assertEquals("a\\nEND:VCALENDAR\\;b\\,c\\\\", two);
    }

    @Test
    void aBadCodeStillGivesAPage() throws Exception {
        publish("guide-bad1", "A dome", "public", true, "", "AbC_123-xyz");
        HttpResponse<String> r = call("GET", "/g/guide-bad1", ANDROID, null);
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("A dome") && r.body().contains("intent://shot?d=AbC_123-xyz#Intent"));
        assertEquals(404, call("GET", "/g/guide-bad1/shot/1.ics", null, null).statusCode());
    }

    @Test
    void openInSunWhereIsForAndroidOnly() throws Exception {
        String c = code("Dome", you, sub, evening(), false, "Dome"), d = code("Moon", you, sub, evening(), true, "Dome");
        publish("guide-andr", "Two", "public", false, "", c, d);
        HttpResponse<String> r = call("GET", "/g/guide-andr", ANDROID, null);
        assertTrue(r.body().contains("href=\"intent://guide?id=guide-andr#Intent;scheme=sunwhere;package=dev.qawalah.sunlighn;S.browser_fallback_url="));
        assertEquals("User-Agent", r.headers().firstValue("Vary").orElse(""));
        assertFalse(get("/g/guide-andr").contains("intent:"));
        // the code says where to stand: without spot no page has it, with it each shot opens by itself
        publish("guide-one1", "One", "public", false, "", c);
        publish("guide-spot", "Two", "public", true, "", c, d);
        for (String g : List.of("guide-andr", "guide-one1")) {
            String s = call("GET", "/g/" + g, ANDROID, null).body();
            assertTrue(s.contains("intent://guide?id=" + g));
            assertFalse(s.contains(c) || s.contains(d), g);
        }
        assertTrue(call("GET", "/g/guide-spot", ANDROID, null).body().contains("intent://shot?d=" + d));
        assertTrue(call("GET", "/", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)", null).body().contains("SunWhere is an Android app."));
    }

    @Test
    void pagesLoadNothingFromElsewhereAndRunNoScript() throws Exception {
        publish("guide-safe", "Dome", "public", true, "", code("Dome", you, sub, evening(), false, "Dome"));
        for (String path : List.of("/", "/c/rome", "/u/sara", "/g/guide-safe", "/nothing", "/s/")) {
            HttpResponse<String> r = call("GET", path, null, null);
            String csp = r.headers().firstValue("Content-Security-Policy").orElse("");
            assertTrue(csp.startsWith("default-src 'none'") && !csp.contains("unsafe") && csp.contains("frame-ancestors 'none'"), path + " " + csp);
            assertEquals(path.equals("/s/"), csp.contains("script-src 'sha256-"), path);
            assertFalse(r.body().contains(" style=\"") || r.body().contains("<style"), path);
            assertFalse(java.util.regex.Pattern.compile("(src|<link[^>]*href)=\"https?://(?!localhost)").matcher(r.body()).find(), path);
            assertFalse(r.body().contains("\u2014"), "no long dashes on " + path);
        }
        assertEquals(200, call("GET", "/f/IBMPlexSans-Regular-Latin1.woff2", null, null).statusCode());
        assertEquals(404, call("GET", "/f/..%2fsite.css", null, null).statusCode());
        assertTrue(get("/f/OFL.txt").contains("SIL OPEN FONT LICENSE"));
        assertEquals("dev.qawalah.sunlighn", json.readTree(get("/.well-known/assetlinks.json")).get(0).get("target").get("package_name").asText());
    }

    @Test
    void whatSearchEnginesMayKeep() throws Exception {
        String c = code("Dome", you, sub, evening(), false, "Dome");
        publish("guide-link", "For friends of the link", "link", true, "", c);
        publish("guide-open", "Dome", "public", true, "", c);
        assertTrue(get("/g/guide-link").contains("name=\"robots\" content=\"noindex\"") && !get("/g/guide-link").contains("rel=\"canonical\""));
        assertTrue(!get("/g/guide-open").contains("noindex") && get("/g/guide-open").contains("rel=\"canonical\" href=\"" + base + "/g/guide-open\""));
        assertTrue(get("/s/?d=" + c).contains("noindex"));
        String map = get("/sitemap.xml");
        assertTrue(map.contains("/g/guide-open</loc><lastmod>2") && map.contains("/u/sara") && map.contains("/c/rome") && !map.contains("guide-link"));
        assertFalse(get("/c/rome").contains("For friends of the link"));
    }

    @Test
    void everyWrongAddressIsAPage() throws Exception {
        for (String path : List.of("/nothing", "/g/zzz", "/c/nowhere", "/u/nobody", "/deep/er/still", "/g/guide-none/photo/1.jpg")) {
            HttpResponse<String> r = call("GET", path, null, null);
            assertEquals(404, r.statusCode(), path);
            assertTrue(r.body().contains("The sun has set on this page.") && r.body().contains("noindex"), path);
        }
        HttpResponse<String> api = call("GET", "/api/nothing", null, null);
        assertEquals(404, api.statusCode());
        assertFalse(api.body().contains("<html"));
    }

    @Test
    void headAnswersAsGetDoes() throws Exception {
        publish("guide-head", "Dome", "public", true, "", code("Dome", you, sub, evening(), false, "Dome"));
        for (String path : List.of("/", "/g/guide-head", "/sky/s4.jpg", "/g/guide-head/all.ics", "/sitemap.xml", "/s/")) {
            HttpResponse<String> r = call("HEAD", path, null, null);
            assertEquals(200, r.statusCode(), path);
            assertEquals("", r.body());
            assertTrue(Long.parseLong(r.headers().firstValue("Content-Length").orElse("0")) > 100, path);
        }
        assertEquals(404, call("HEAD", "/g/zzz", null, null).statusCode());
    }

    @Test
    void theShotsFileIsTheAppsOwnAndOnlyWithTheSpot() throws Exception {
        String c = code("Dome", you, sub, evening(), false, "Dome");
        publish("guide-file", "Dome", "public", true, "", c, c);
        String f = get("/g/guide-file/shots.sunwhere");
        assertTrue(f.startsWith("SunWhere shots (2)\n") && f.contains("\nDome\nsunwhere://shot?d=" + c + "\n"), f);
        publish("guide-nofi", "Dome", "public", false, "", c, c);
        assertEquals(404, call("GET", "/g/guide-nofi/shots.sunwhere", null, null).statusCode());
    }

    @Test
    void aPastShotLeadsWithItsNextTime() throws Exception {
        long week = System.currentTimeMillis() - 7 * 86_400_000L, at = Astro.sunPasses(you[0], you[1], 5, true, week);
        double az = Astro.sun(at, you[0], you[1])[0];
        double[] s = {you[0] + 0.009 * Math.cos(Math.toRadians(az)), you[1] + 0.009 * Math.sin(Math.toRadians(az)) / Math.cos(Math.toRadians(you[0]))};
        publish("guide-past", "Dome", "public", true, "", code("Dome", you, s, at, false, "Dome"));
        get("/g/guide-past");                                 // the page does not wait: the first visit asks for the sums
        app.pages.cache().settle();
        String p = get("/g/guide-past");
        assertTrue(p.contains("First planned for ") && (p.contains("Next time: ") || p.contains("does not come again")), p);
        assertFalse(p.contains("This moment has passed.</p><p"));
    }

    @Test
    void anOldGuidesZoneIsAskedOnceAndBeside() throws Exception {
        String c = code("Dome", you, sub, evening(), false, "Dome");
        for (int i = 0; i < 3; i++) call("PUT", "/api/guides/guide-old" + i, null, Map.of("title", "Old " + i, "city", "Rome", "month", 12, "year", 2026, "level", "public", "shots", List.of(Map.of("name", "Dome", "code", c))));
        for (int i = 0; i < 3; i++) get("/g/guide-old" + i);
        app.pages.cache().settle();
        assertEquals(1, asked, "one place, one question");
        assertTrue(get("/g/guide-old1").contains("Times are Rome time."));
    }

    @Test
    void aReportNeedsNoAccountAndHidesNothing() throws Exception {
        publish("guide-repo", "Dome", "public", false, "", code("Dome", you, sub, evening(), false, "Dome"));
        assertTrue(get("/g/guide-repo").contains("/g/guide-repo/report"));
        token = null;
        assertEquals(400, call("POST", "/g/guide-repo/report", null, "reason=").statusCode());
        for (int i = 0; i < 5; i++) assertEquals(200, call("POST", "/g/guide-repo/report", null, "reason=not+theirs").statusCode());
        assertEquals(429, call("POST", "/g/guide-repo/report", null, "reason=again").statusCode());
        assertEquals(200, call("GET", "/g/guide-repo", null, null).statusCode());
        try (var c = app.store.open(); var s = c.createStatement(); var r = s.executeQuery("SELECT COUNT(*) FROM web_report")) {
            assertTrue(r.next());
            assertEquals(5, r.getInt(1));
        }
    }

    /** One request with no length said, and no end, ran the server out of memory. */
    @Test
    void aReportIsMeasuredAsItComes() throws Exception {
        publish("guide-repo", "Dome", "public", false, "", code("Dome", you, sub, evening(), false, "Dome"));
        java.util.concurrent.atomic.AtomicLong sent = new java.util.concurrent.atomic.AtomicLong();
        long all = 3_000_000;
        HttpRequest r = HttpRequest.newBuilder(java.net.URI.create(base + "/g/guide-repo/report")).header("Content-Type", "application/x-www-form-urlencoded").header("Origin", base)
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.InputStream() {
                    @Override public int read() { return sent.getAndIncrement() < all ? 'x' : -1; }
                    @Override public int read(byte[] b, int o, int n) {
                        if (sent.get() >= all) return -1;
                        java.util.Arrays.fill(b, o, o + n, (byte) 'x');
                        sent.addAndGet(n);
                        return n;
                    }
                })).build();
        assertEquals(413, http.send(r, HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(200, call("POST", "/g/guide-repo/report", null, "x=1&reason=caf%C3%A9+%26+more").statusCode());
        assertEquals("café & more", app.store.text("SELECT reason FROM web_report"));
        assertEquals(400, call("POST", "/g/guide-repo/report", null, "reason=%ZZ").statusCode());
    }

    @Test
    void aSharedShotIsDrawnSoManyTimesAnHour() throws Exception {
        for (int i = 0; i < 60; i++) app.limits.allow("shared:" + RateLimit.net("127.0.0.1"), 60, App.HOUR);
        String c = code("Dome", you, sub, evening(), false, "Dome");
        assertEquals(429, call("GET", "/s/?d=" + c, null, null).statusCode());
        assertEquals(429, call("GET", "/s/shot.ics?d=" + c, null, null).statusCode());
        assertEquals(200, call("GET", "/s/", null, null).statusCode());
    }
}
