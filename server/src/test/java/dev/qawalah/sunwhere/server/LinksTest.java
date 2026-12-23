package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 0.12: short links: made without an account, the same for the same shots, previewed in a chat, forgotten when nobody opens them. */
class LinksTest extends Rig {
    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final double[] BEN = {51.50073, -0.12463};
    private static final String ANDROID = "Mozilla/5.0 (Linux; Android 14; Pixel 8) Chrome/130.0 Mobile";

    /** Big Ben from the north-east, the sun at 3° on the evening {@code days} from now. */
    private static long evening(int days) { return Astro.sunPasses(BEN[0], BEN[1], 3, true, System.currentTimeMillis() + days * App.DAY + 3_600_000); }

    private static String shot(String name, long at) { return WebTest.code(name, new double[]{51.5034, -0.1205}, BEN, at, false, "Big Ben"); }

    private static Map<String, Object> link(String title, String... namesAndCodes) {
        List<Map<String, Object>> shots = new ArrayList<>();
        for (int i = 0; i < namesAndCodes.length; i += 2) shots.add(Map.of("name", namesAndCodes[i], "code", namesAndCodes[i + 1], "zone", "Europe/London"));
        return new HashMap<>(Map.of("title", title, "shots", shots));
    }

    private String make(Map<String, Object> l) throws Exception {
        R r = call("POST", "/api/links", null, l);
        assertEquals(201, r.status(), r.text());
        String id = r.j().get("id").asText();
        assertTrue(id.matches("[A-HJ-NP-Za-km-z2-9]{8}"), id);
        assertEquals(cfg.publicUrl + "/s/" + id, r.j().get("url").asText());
        return id;
    }

    /** A page as a chat's robot reads it: no script, plain spaces. */
    private String page(String path, String... headers) throws Exception {
        R r = call("GET", path, null, null, headers);
        assertEquals(200, r.status());
        return r.text().replace('\u00a0', ' ');
    }

    private static String tag(String html, String name) {
        String start = "<meta property=\"" + name + "\" content=\"";
        int i = html.indexOf(start);
        assertTrue(i > 0, name);
        return html.substring(i + start.length(), html.indexOf('"', i + start.length()));
    }

    private static String plain(String s) { return s.replace('\u00a0', ' '); }

    private BufferedImage picture(String path) throws Exception {
        R r = call("GET", path, null, null);
        assertEquals(200, r.status());
        assertEquals("image/jpeg", r.head("Content-Type"));
        assertTrue((r.bytes()[0] & 0xff) == 0xff && (r.bytes()[1] & 0xff) == 0xd8, "a JPEG");
        assertTrue(r.bytes().length < 300_000, "small enough for a chat: " + r.bytes().length);
        String keep = System.getProperty("sunwhere.pictures");              // to look at them
        if (keep != null) java.nio.file.Files.write(java.nio.file.Path.of(keep, path.replaceAll("\\?.*", "").replace("/s/", "").length() == 12 ? "link-" + System.nanoTime() + ".jpg" : "card.jpg"), r.bytes());
        BufferedImage im = ImageIO.read(new ByteArrayInputStream(r.bytes()));
        assertEquals(1200, im.getWidth());
        assertEquals(630, im.getHeight());
        return im;
    }

    @Test
    void theSameShotsGetTheSameAddress() throws Exception {
        String c = shot("Big Ben", evening(3));
        String id = make(link("  Big\n\u202eBen ", "Big Ben", c));
        R again = call("POST", "/api/links", null, link("Big Ben", "Big Ben", c));
        assertEquals(200, again.status());
        assertEquals(id, again.j().get("id").asText());
        assertNotEquals(id, make(link("Big Ben, London", "Big Ben", c)));
        JsonNode j = call("GET", "/api/links/" + id, null, null).j();
        assertEquals(JSON.readTree(JSON.writeValueAsString(Map.of("title", "Big Ben", "shots", List.of(Map.of("name", "Big Ben", "code", c, "zone", "Europe/London"))))), j);   // 6.41.1: the zone, so the app says the chat's times
        assertEquals(404, call("GET", "/api/links/AAAAAAAA", null, null).status());
        assertEquals(404, call("GET", "/api/links/a%27b", null, null).status());
        String longer = make(link("x".repeat(79) + "😀", "y".repeat(200), c));
        j = call("GET", "/api/links/" + longer, null, null).j();
        assertEquals("x".repeat(79), j.get("title").asText(), "never half a character");
        assertEquals(80, j.get("shots").get(0).get("name").asText().length());
    }

    @Test
    void onlyShotsAndNotTooMany() throws Exception {
        String c = shot("Big Ben", evening(3));
        for (Object bad : new Object[]{"nothing", "[]", "{}", Map.of("title", "x", "shots", List.of()), link("x", "a", "AbC_123-xyz"), link("x", "a", c, "b", "%%%"), link("x", "a", ""),
                Map.of("title", "x", "shots", Collections.nCopies(21, Map.of("name", "a", "code", c)))})
            assertEquals(400, call("POST", "/api/links", null, bad).status(), String.valueOf(bad));
        assertEquals(413, call("POST", "/api/links", null, link("x".repeat(70_000), "a", c)).status());
        assertEquals(0, app.store.count("SELECT COUNT(*) FROM link"));
        from = "10.9.9.9";
        for (int i = 0; i < 60; i++) assertEquals(i == 0 ? 201 : 200, call("POST", "/api/links", null, link("x", "a", c)).status());
        assertEquals(429, call("POST", "/api/links", null, link("x", "a", c)).status());
        from = "10.9.9.10";
        for (int i = 0; i < 600; i++) app.limits.allow("link:10.9.9.10", 600, App.HOUR);
        for (String path : List.of("/api/links/AAAAAAAA", "/s/AAAAAAAA", "/s/AAAAAAAA.jpg", "/s/AAAAAAAA/all.ics")) assertEquals(429, call("GET", path, null, null).status(), path);
    }

    @Test
    void oneShotAsAChatAndAPhoneSeeIt() throws Exception {
        long at = evening(3);
        String c = shot("Shot 2", at), id = make(link("Westminster", "Big Ben", c)), html = page("/s/" + id);
        String when = plain(Say.weekday(Say.day(at, LONDON)) + " at " + Say.time(at, LONDON));
        assertEquals("Big Ben, sunset", tag(html, "og:title"));
        assertEquals(when + ". Stand 412 m NE of Big Ben.", tag(html, "og:description"));
        assertTrue(when.matches("[A-Z][a-z]+day, [A-Z][a-z]{2} \\d+ at \\d+:\\d\\d [AP]M"), when);
        assertEquals(cfg.publicUrl + "/s/" + id, tag(html, "og:url"));
        assertTrue(tag(html, "og:image").matches("\\Q" + cfg.publicUrl + "/s/" + id + "\\E\\.jpg\\?v=[0-9a-f]{8}"));
        assertEquals("1200", tag(html, "og:image:width"));
        assertEquals("630", tag(html, "og:image:height"));
        assertTrue(html.contains("name=\"twitter:card\" content=\"summary_large_image\"") && html.contains("content=\"noindex\"") && !html.contains("<script"));
        assertTrue(html.contains("<h1>Big Ben</h1>") && html.contains("Times are London time.") && html.contains("maps/dir") && html.contains("/s/" + id + "/shot/1.ics\"")
                && html.contains("until nobody has opened it for 400 days") && !html.contains("intent://"), html);
        assertTrue(page("/s/" + id, "User-Agent", ANDROID).contains("intent://link?id=" + id + "#Intent;scheme=sunwhere;"));
        picture(tag(html, "og:image").substring(cfg.publicUrl.length()));
        String ics = page("/s/" + id + "/shot/1.ics");
        assertTrue(ics.contains("SUMMARY:Big Ben: sunset") && ics.replace("\r\n ", "").contains("URL:" + cfg.publicUrl + "/s/" + id + "\r\n"), ics);
        assertEquals(404, call("GET", "/s/" + id + "/shot/2.ics", null, null).status());
        assertFalse(page("/sitemap.xml").contains("/s/"));
        // a name the app gave by itself says less than the title
        assertTrue(page("/s/" + make(link("Westminster", "Shot 2", c))).contains("<h1>Westminster</h1>"));
        assertTrue(page("/s/" + make(link("", "", c))).contains("<h1>Big Ben</h1>"));
    }

    @Test
    void aLongLinkHasItsOwnPreviewToo() throws Exception {
        String c = shot("Big Ben", evening(3)), html = page("/s/?d=" + c);
        assertEquals("Big Ben, sunset", tag(html, "og:title"));
        assertTrue(tag(html, "og:description").endsWith(". Stand 412 m NE of Big Ben."));
        String image = tag(html, "og:image").replace("&amp;", "&");
        assertTrue(image.startsWith(cfg.publicUrl + "/s/card.jpg?d=" + c + "&v="), image);
        assertFalse(html.contains("until nobody has opened it"), "a long link is not kept");
        picture(image.substring(cfg.publicUrl.length()));
        assertEquals(404, call("GET", "/s/card.jpg?d=nothing", null, null).status());
        assertEquals(200, call("GET", "/s/shot.ics?d=" + c, null, null).status());
        assertTrue(page("/s/").contains("location.hash"), "the script that reads /s/#CODE");
        assertEquals(0, app.store.count("SELECT COUNT(*) FROM link"));
    }

    @Test
    void aTripInItsOwnOrder() throws Exception {
        long a = evening(3), b = evening(5);
        String id = make(link("London <weekend>", "Second", shot("x", b), "First", shot("y", a), "Third", WebTest.code("z", new double[]{51.5034, -0.1205}, BEN, evening(4), true, "Big Ben")));
        String html = page("/s/" + id);
        LocalDate from = Say.day(a, LONDON), to = Say.day(b, LONDON);
        assertEquals("London &lt;weekend&gt;", tag(html, "og:title"));
        assertEquals("3 shots, " + plain(Say.days(from, to)), tag(html, "og:description"));
        assertTrue(html.contains("<h1>London &lt;weekend&gt;</h1>") && html.contains("A trip from SunWhere") && html.contains(">" + plain(Say.days(from, to)) + "</p>"));
        assertTrue(html.indexOf("<h3>First") < html.indexOf("<h3>Third") && html.indexOf("<h3>Third") < html.indexOf("<h3>Second") && html.indexOf("<h3>First") > 0);
        assertTrue(html.contains("/s/" + id + "/all.ics") && html.contains("/s/" + id + "/shot/2.ics") && !html.contains("intent://") && !html.contains("/report") && !html.contains("class=\"by\""));
        assertEquals(3, html.split("maps/dir", -1).length - 1);
        assertTrue(page("/s/" + id, "User-Agent", ANDROID).contains("intent://link?id=" + id + "#Intent"));
        picture("/s/" + id + ".jpg");
        assertEquals(3, page("/s/" + id + "/all.ics").split("BEGIN:VEVENT", -1).length - 1);
        assertEquals("Dec 29 to 31", plain(Say.days(LocalDate.of(2026, 12, 29), LocalDate.of(2026, 12, 31))));
        assertEquals("Dec 29 to Jan 2", plain(Say.days(LocalDate.of(2026, 12, 29), LocalDate.of(2027, 1, 2))));
        // letters the typeface does not have, and Arabic
        picture("/s/" + make(link("برج المملكة 東京タワー and a very long name that goes on", "a", shot("x", b), "b", shot("y", a))) + ".jpg");
        assertEquals(List.of(), Errors.last().stream().filter(e -> String.valueOf(e).contains("picture")).toList());
    }

    @Test
    void anAddressThatIsNoLinksSaysSo() throws Exception {
        R r = call("GET", "/s/AAAAAAAA", null, null);
        assertEquals(404, r.status());
        assertTrue(r.text().contains("This link has no shot in it.") && r.text().contains("noindex") && !r.text().contains("<script"));
        assertEquals(404, call("GET", "/s/AAAAAAAA.jpg", null, null).status());
        R other = call("GET", "/s/something-else", null, null);
        assertEquals(404, other.status());
        assertTrue(other.text().contains("The sun has set on this page."));
    }

    @Test
    void aZoneFoundLaterIsKeptWithTheLink() throws Exception {
        app.stop();
        cfg.zoneLookup = (lat, lon) -> "Europe/London";
        start();
        Map<String, Object> l = Map.of("title", "Big Ben", "shots", List.of(Map.of("name", "Big Ben", "code", shot("Big Ben", evening(3)))));
        String id = make(l);
        app.pages.cache().settle();
        assertTrue(page("/s/" + id).contains("Times are London time."));
        assertTrue(app.store.text("SELECT shots FROM link").contains("\"zone\":\"Europe/London\""));
    }

    @Test
    void whatNobodyOpensIsForgottenAndTheAdminCanDeleteOne() throws Exception {
        String c = shot("Big Ben", evening(3)), old = make(link("Old", "a", c)), opened = make(link("Opened", "a", c)), sent = make(link("Sent again", "a", c)), today = make(link("Today", "a", c));
        long day = 86_400, now = Store.now();
        app.store.update("UPDATE link SET seen=?", now - 401 * day);
        app.store.update("UPDATE link SET seen=? WHERE id=?", now - 3600, today);
        page("/s/" + opened);
        page("/s/" + today);
        assertEquals(200, call("POST", "/api/links", null, link("Sent again", "a", c)).status());
        assertEquals(now - 3600, app.store.count("SELECT seen FROM link WHERE id=?", today), "at most once a day");
        app.store.tidy();
        assertEquals(404, call("GET", "/s/" + old, null, null).status());
        for (String id : List.of(opened, sent, today)) assertEquals(200, call("GET", "/s/" + id, null, null).status());

        assertEquals(3, admin("GET", "stats", null).j().get("links").asInt());
        assertEquals(403, call("DELETE", "/api/admin/links/" + sent, null, null).status());
        assertEquals(204, admin("DELETE", "links/" + sent, null).status());
        assertEquals(404, admin("DELETE", "links/" + sent, null).status());
        assertEquals(404, call("GET", "/api/links/" + sent, null, null).status());
        assertTrue(call("GET", "/api/status", null, null).text().contains("\"links\""));
        // the day's copy holds them like the rest
        assertTrue(app.backup.run());
        Store copy = new Store(java.nio.file.Files.createDirectories(dir.resolve("copy")));
        assertEquals(0, copy.count("SELECT COUNT(*) FROM sqlite_master WHERE name='link'"), "made by Links, not by Store");
        try (java.sql.Connection k = java.sql.DriverManager.getConnection("jdbc:sqlite:" + app.backup.newest()); java.sql.ResultSet r = k.createStatement().executeQuery("SELECT COUNT(*) FROM link")) {
            assertEquals(2, r.getInt(1));
        }
    }
}
