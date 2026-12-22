package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 0.11: results, saves, answers, the wider activity, finding people, cities, guides and places. */
class SharingTest extends Rig {
    private static final String LONDON = code(51.5011, -0.1201, 51.50074, -0.12462), PARIS = code(48.8606, 2.2876, 48.8584, 2.2945);

    private JsonNode get(String path, String token) throws Exception {
        R r = call("GET", path, token, null);
        assertEquals(200, r.status(), path + " " + r.text());
        return r.j();
    }

    @Test
    void aResultUnderAGuide() throws Exception {
        String o = account("owner"), a = account("aya"), b = account("bader");
        publish(o, "guide-0001", "public", "London", LONDON);
        Map<String, Object> body = Map.of("guide", "guide-0001", "shot", 1, "words", "Windy", "taken", 1766422000);
        assertEquals(401, call("PUT", "/api/results/result-0001", null, body).status());
        assertEquals(400, call("PUT", "/api/results/result-0001", o, body).status(), "not on your own guide");
        assertEquals("result-0001", call("PUT", "/api/results/result-0001", a, body).j().get("id").asText());
        assertEquals(200, call("PUT", "/api/results/result-0001", a, body).status(), "sent twice is one");
        assertEquals(403, call("PUT", "/api/results/result-0001", b, body).status());
        assertEquals(0, get("/api/guides/guide-0001/results", null).size(), "not before its photo");
        assertEquals(0, get("/api/me/activity?kinds=2", o).get("unread").asInt());
        assertEquals(400, call("PUT", "/api/results/result-0001/photo", a, "not a picture".getBytes()).status());
        assertEquals(403, call("PUT", "/api/results/result-0001/photo", b, Pictures.JPEG).status());
        R up = call("PUT", "/api/results/result-0001/photo", a, Pictures.JPEG);
        assertTrue(up.j().get("ok").asBoolean());
        call("PUT", "/api/results/result-0001/photo", a, Pictures.JPEG);

        JsonNode r = get("/api/guides/guide-0001/results", null).get(0);
        assertEquals("aya", r.get("handle").asText());
        assertEquals("Windy", r.get("words").asText());
        assertEquals(1766422000, r.get("taken").asLong());
        assertFalse(r.get("canDelete").asBoolean());
        assertTrue(get("/api/guides/guide-0001/results", a).get(0).get("mine").asBoolean());
        assertTrue(get("/api/guides/guide-0001/results", o).get(0).get("canDelete").asBoolean());
        assertArrayEquals(Pictures.JPEG, call("GET", r.get("photo").asText(), null, null).bytes());
        JsonNode g = get("/api/guides/guide-0001", null);
        assertEquals(1, g.get("results").asInt());
        assertEquals("N aya", g.get("resultBy").get(0).asText());
        JsonNode mine = get("/api/people/aya/results", null).get(0);
        assertEquals("T London", mine.get("title").asText());
        assertEquals("guide-0001", mine.get("guide").asText());

        JsonNode act = get("/api/me/activity?kinds=2", o);
        assertEquals(1, act.get("unread").asInt(), "said once, however often the photo came");
        assertEquals("result", act.get("items").get(0).get("kind").asText());
        assertEquals(0, get("/api/me/activity", o).get("items").size(), "an older app is not told what it does not know");

        for (int i = 2; i <= 3; i++) assertEquals(200, call("PUT", "/api/results/result-000" + i, a, body).status());
        assertEquals(400, call("PUT", "/api/results/result-0004", a, body).status(), "three a guide");
        assertEquals(403, call("DELETE", "/api/results/result-0001", b, null).status());
        assertEquals(204, call("DELETE", "/api/results/result-0001", o, null).status(), "the guide's owner may");
        assertEquals(404, call("GET", "/r/result-0001.jpg", null, null).status());
        assertFalse(Files.exists(dir.resolve("media/results/result-0001.jpg")));
    }

    @Test
    void resultsFollowTheGuidesLevelTheHoldAndTheirMakers() throws Exception {
        String o = account("owner"), a = account("aya"), b = account("bader");
        publish(o, "guide-0001", "friends", "London", LONDON);
        assertEquals(404, call("PUT", "/api/results/result-0001", a, Map.of("guide", "guide-0001")).status());
        call("POST", "/api/people/owner/friend", a, null);
        call("POST", "/api/people/aya/friend", o, null);
        assertEquals(200, call("PUT", "/api/results/result-0001", a, Map.of("guide", "guide-0001")).status());
        call("PUT", "/api/results/result-0001/photo", a, Pictures.JPEG);
        assertEquals(404, call("GET", "/r/result-0001.jpg", null, null).status());
        assertEquals(404, call("GET", "/r/result-0001.jpg", b, null).status());
        R mine = call("GET", "/r/result-0001.jpg", o, null);
        assertEquals(200, mine.status());
        assertTrue(mine.head("cache-control").startsWith("private"));
        assertEquals(0, get("/api/people/aya/results", b).size(), "nothing about a guide they cannot see");

        cfg.holdSeconds = 3600;                             // aya and owner are now new
        publish(o, "guide-0001", "public", "London", LONDON);
        assertEquals(0, get("/api/guides/guide-0001/results", b).size());
        assertEquals(1, get("/api/guides/guide-0001/results", a).size(), "their own");
        assertFalse(get("/api/me/activity?kinds=2", o).get("items").findValuesAsText("kind").contains("result"));
        cfg.holdSeconds = 0;
        assertEquals(1, get("/api/guides/guide-0001/results", b).size());
        call("POST", "/api/people/aya/block", b, null);
        assertEquals(0, get("/api/guides/guide-0001/results", b).size());
        assertEquals(0, get("/api/guides/guide-0001", b).get("results").asInt());

        assertEquals(204, call("DELETE", "/api/me", a, null).status());
        assertFalse(Files.exists(dir.resolve("media/results/result-0001.jpg")));
    }

    @Test
    void savesAreCountedAndSaidOnce() throws Exception {
        String o = account("owner"), a = account("aya");
        publish(o, "guide-0001", "public", "London", LONDON);
        assertEquals("{\"saves\":1,\"saved\":true}", call("POST", "/api/guides/guide-0001/save", a, null).text());
        assertEquals("{\"saves\":1,\"saved\":true}", call("POST", "/api/guides/guide-0001/save", a, Map.of("trip", true)).text());
        assertTrue(get("/api/guides/guide-0001", a).get("saved").asBoolean());
        assertFalse(get("/api/guides/guide-0001", null).get("saved").asBoolean());
        assertEquals("guide-0001", get("/api/me/saves", a).get(0).get("id").asText());
        assertEquals("{\"saves\":0,\"saved\":false}", call("DELETE", "/api/guides/guide-0001/save", a, null).text());
        call("POST", "/api/guides/guide-0001/save", a, null);
        assertEquals(1, get("/api/me/activity?kinds=2", o).get("items").size());
        publish(o, "guide-0001", "friends", "London", LONDON);
        assertEquals(0, get("/api/me/saves", a).size(), "not theirs to see any more");
        assertEquals(404, call("POST", "/api/guides/guide-0001/save", a, null).status());
    }

    @Test
    void anAnswerIsSaidToItsWriter() throws Exception {
        String o = account("owner"), a = account("aya"), b = account("bader");
        publish(o, "guide-0001", "public", "London", LONDON);
        publish(o, "guide-0002", "public", "Paris", PARIS);
        String first = call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "Where?")).j().get(0).get("id").asText();
        JsonNode l = call("POST", "/api/guides/guide-0001/comments", b, Map.of("text", "By the bridge", "parent", first)).j();
        assertEquals(first, l.get(1).get("parent").asText());
        assertFalse(l.get(0).has("parent"));
        assertEquals(400, call("POST", "/api/guides/guide-0002/comments", b, Map.of("text", "x", "parent", first)).status());
        assertEquals("reply", get("/api/me/activity?kinds=2", a).get("items").get(0).get("kind").asText());
        assertEquals(0, get("/api/me/activity", a).get("unread").asInt());
        assertEquals(2, get("/api/me/activity?kinds=2", o).get("unread").asInt(), "two comments");
        // an answer to the owner's own comment: one line, not two; an older app sees it as the comment it is
        String own = call("POST", "/api/guides/guide-0001/comments", o, Map.of("text", "Thanks")).j().get(2).get("id").asText();
        call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "Welcome", "parent", own));
        JsonNode now = get("/api/me/activity?kinds=2", o);
        assertEquals(3, now.get("items").size());
        assertEquals("reply", now.get("items").get(0).get("kind").asText());
        JsonNode old = get("/api/me/activity", o);
        assertEquals(3, old.get("unread").asInt());
        assertEquals("comment", old.get("items").get(0).get("kind").asText());
        call("POST", "/api/people/owner/block", a, null);       // L1: the dot and the list agree
        assertEquals(1, get("/api/me/activity", o).get("unread").asInt());
        assertEquals(1, get("/api/me/activity", o).get("items").size());
    }

    /** M8: the newest are shown, and the ones before them can be asked for. */
    @Test
    void theNewestCommentsShow() throws Exception {
        String o = account("owner");
        publish(o, "guide-0001", "public", "London", LONDON);
        String id = app.store.byHandle("owner").id;
        for (int i = 0; i < 230; i++) app.store.addComment("guide-0001", id, "c" + i, null);
        JsonNode l = get("/api/guides/guide-0001/comments", null);
        assertEquals(200, l.size());
        assertEquals("c30", l.get(0).get("text").asText());
        assertEquals("c229", l.get(199).get("text").asText());
        JsonNode before = get("/api/guides/guide-0001/comments?before=" + l.get(0).get("id").asText(), null);
        assertEquals(30, before.size());
        assertEquals("c0", before.get(0).get("text").asText());
        assertEquals(230, get("/api/guides/guide-0001", null).get("comments").asInt());
    }

    @Test
    void aGuideSaysItsPlaceItsSpotItsZoneAndWhetherItWaits() throws Exception {
        String o = account("owner"), a = account("aya");
        Map<String, Object> g = guide("public", "London", LONDON);
        g.put("spot", true);
        g.put("shots", List.of(Map.of("name", "n", "code", LONDON, "zone", "Europe/London"), Map.of("name", "m", "code", LONDON, "zone", "Mars/Base")));
        call("PUT", "/api/guides/guide-0001", o, g);
        JsonNode j = get("/api/guides/guide-0001", a);
        assertEquals(51.5, j.get("lat").asDouble());
        assertEquals(-0.12, j.get("lon").asDouble());
        assertFalse(j.has("held") || j.has("state"));
        assertTrue(j.get("spot").asBoolean());
        assertEquals("Europe/London", j.get("shots").get(0).get("zone").asText());
        assertFalse(j.get("shots").get(1).has("zone"));
        publish(o, "guide-0002", "link", "Paris", PARIS);
        assertFalse(get("/api/guides/guide-0002", null).has("lat"), "public guides only");
        cfg.holdSeconds = 3600;
        JsonNode mine = get("/api/me/guides", o);
        for (JsonNode m : mine) assertEquals(m.get("id").asText().equals("guide-0001"), m.get("held").asBoolean());
    }

    @Test
    void findingThings() throws Exception {
        String o = account("owner"), a = account("aya"), b = account("bader"), me = account("me_a");
        publish(o, "guide-0001", "public", "London", LONDON);
        publish(o, "guide-0002", "public", "Al Khobar", PARIS);
        publish(a, "guide-0003", "public", "London", LONDON);
        publish(a, "guide-0004", "friends", "Londonderry", LONDON);
        publish(b, "guide-0005", "link", "London", LONDON);
        call("PUT", "/api/guides/guide-0001/photos/3", o, Pictures.JPEG);

        JsonNode s = get("/api/search?q=lond", null);
        assertEquals(1, s.get("cities").size());
        assertEquals(2, s.get("cities").get(0).get("guides").asInt());
        assertEquals(2, s.get("guides").size(), s.get("guides").findValuesAsText("id").toString());
        assertEquals(3, get("/api/search?q=lond", a).get("guides").size(), "and one's own");
        assertEquals("aya", get("/api/search?q=n%20ay", null).get("people").get(0).get("handle").asText());
        assertEquals("al-khobar", get("/api/search?q=KHOBAR", null).get("cities").get(0).get("slug").asText());
        assertEquals(0, get("/api/search?q=%25%25", null).get("people").size());
        assertEquals(400, call("GET", "/api/search?q=x", null, null).status());

        JsonNode sug = get("/api/people/suggested", null);
        assertEquals(2, sug.size(), "only people with a public guide");
        assertEquals("owner", sug.get(0).get("handle").asText(), "the most guides first");
        assertEquals(3, sug.get(0).get("photos").get(0).get("n").asInt());
        call("POST", "/api/people/bader/follow", me, null);
        call("POST", "/api/people/aya/follow", b, null);
        call("POST", "/api/guides/guide-0002/save", me, null);
        sug = get("/api/people/suggested", me);
        assertEquals("followed by N bader", sug.get(0).get("why").asText());
        assertEquals("shoots in Al Khobar", sug.get(1).get("why").asText());
        call("POST", "/api/people/aya/follow", me, null);
        call("POST", "/api/people/owner/block", me, null);
        assertEquals(0, get("/api/people/suggested", me).size());

        JsonNode p = get("/api/places", null);
        assertEquals(3, p.size());
        assertEquals(1, p.findValues("photos").stream().mapToInt(JsonNode::asInt).sum());
        assertFalse(p.toString().contains("51.5011"), "never where they stand");
        call("DELETE", "/api/guides/guide-0003", a, null);
        assertEquals(2, get("/api/places", null).size());
    }

    /** M7: blocked people are left out before the page is cut. */
    @Test
    void exploreIsWholeForWhoBlocksSomeone() throws Exception {
        String o = account("owner"), a = account("aya"), me = account("me_a");
        for (int i = 0; i < 25; i++) publish(i % 2 == 0 ? o : a, "guide-10" + (10 + i), "public", "London", LONDON);
        for (int i = 0; i < 15; i++) publish(a, "guide-20" + (10 + i), "public", "London", LONDON);
        call("POST", "/api/people/owner/block", me, null);
        JsonNode l = get("/api/explore", me);
        assertEquals(20, l.size());
        for (JsonNode g : l) assertEquals("aya", g.get("authorHandle").asText());
    }

    /** L3: every photo can be liked. */
    @Test
    void theTwelfthPhotoIsLiked() throws Exception {
        String o = account("owner"), a = account("aya");
        publish(o, "guide-0001", "public", "London", LONDON);
        call("PUT", "/api/guides/guide-0001/photos/12", o, Pictures.JPEG);
        assertEquals(1, call("POST", "/api/guides/guide-0001/photos/12/like", a, null).j().get("likes").asInt());
        assertEquals(1, get("/api/guides/guide-0001", null).get("photoLikes").get(11).asInt());
        assertEquals(400, call("POST", "/api/guides/guide-0001/photos/21/like", a, null).status());
    }
}
