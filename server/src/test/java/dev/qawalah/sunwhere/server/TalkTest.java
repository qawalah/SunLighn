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

/** 0.8: comments, activity, name search, Explore. */
class TalkTest {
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
        app = new App(cfg).start();
        base = "http://localhost:" + app.port();
    }

    @AfterEach
    void down() { app.stop(); }

    record R(int status, String body) {
        JsonNode j() throws Exception { return new ObjectMapper().readTree(body); }
    }

    R call(String method, String path, String token, Object body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).header("Fly-Client-IP", "10.5.0." + (++n % 250));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpRequest.BodyPublisher p = body instanceof byte[] bytes ? HttpRequest.BodyPublishers.ofByteArray(bytes)
                : body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
        if (body != null && !(body instanceof byte[])) b.header("Content-Type", "application/json");
        HttpResponse<String> r = http.send(b.method(method, p).build(), HttpResponse.BodyHandlers.ofString());
        return new R(r.statusCode(), r.body());
    }

    String account(String handle) throws Exception {
        R r = call("POST", "/api/accounts", null, Map.of("name", "N " + handle, "handle", handle));
        assertEquals(201, r.status(), r.body());
        return r.j().get("token").asText();
    }

    Map<String, Object> guide(String level) {
        return Map.of("title", "T", "city", "Doha", "month", 11, "year", 2026, "level", level,
                "shots", List.of(Map.of("name", "n", "code", "AbC_123-xyz")));
    }

    static final byte[] JPEG = Pictures.JPEG;

    @Test
    void commentsAndActivity() throws Exception {
        String o = account("owner"), a = account("aya"), b = account("bader");
        call("PUT", "/api/guides/guide-0001", o, guide("public"));
        assertEquals(401, call("POST", "/api/guides/guide-0001/comments", null, Map.of("text", "hi")).status());
        assertEquals(400, call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "  ")).status());
        assertEquals(400, call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "x".repeat(501))).status());
        R r = call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "Lovely light"));
        assertEquals(201, r.status(), r.body());
        assertEquals(1, r.j().size());
        assertTrue(r.j().get(0).get("mine").asBoolean());
        String cid = r.j().get(0).get("id").asText();
        JsonNode list = call("GET", "/api/guides/guide-0001/comments", null, null).j();
        assertEquals("aya", list.get(0).get("handle").asText());
        assertFalse(list.get(0).get("canDelete").asBoolean(), "anyone signed out");
        assertEquals(1, call("GET", "/api/guides/guide-0001", null, null).j().get("comments").asInt());
        assertEquals(403, call("DELETE", "/api/comments/" + cid, b, null).status(), "not bader's");

        call("POST", "/api/guides/guide-0001/like", b, null);
        call("POST", "/api/people/owner/follow", b, null);
        call("POST", "/api/people/owner/friend", a, null);
        JsonNode act = call("GET", "/api/me/activity", o, null).j();
        assertEquals(4, act.get("unread").asInt(), act.toString());
        assertEquals("friend_ask", act.get("items").get(0).get("kind").asText());
        assertEquals("comment", act.get("items").get(3).get("kind").asText());
        assertEquals("T", act.get("items").get(3).get("title").asText());

        call("DELETE", "/api/guides/guide-0001/like", b, null);       // an undone like is taken back
        call("POST", "/api/guides/guide-0001/like", b, null);
        call("POST", "/api/guides/guide-0001/like", b, null);         // and never stacks
        assertEquals(4, call("GET", "/api/me/activity", o, null).j().get("items").size());
        call("POST", "/api/people/aya/friend", o, null);              // accepting tells aya
        assertEquals("friend_ok", call("GET", "/api/me/activity", a, null).j().get("items").get(0).get("kind").asText());
        assertEquals(204, call("POST", "/api/me/activity/seen", o, null).status());
        assertEquals(0, call("GET", "/api/me/activity", o, null).j().get("unread").asInt());

        assertEquals(204, call("DELETE", "/api/comments/" + cid, o, null).status(), "the guide's owner may");
        assertEquals(0, call("GET", "/api/guides/guide-0001/comments", null, null).j().size());

        call("POST", "/api/people/bader/block", o, null);              // blocked people's comments are not shown
        call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "Again"));
        assertEquals(404, call("POST", "/api/guides/guide-0001/comments", b, Map.of("text", "x")).status());
    }

    @Test
    void searchByNameAndExplore() throws Exception {
        String o = account("owner"), a = account("aya");
        R put = call("PUT", "/api/guides/guide-0001", o, guide("public"));
        assertTrue(put.status() < 300, put.body());
        call("PUT", "/api/guides/guide-0002", o, guide("friends"));
        call("PUT", "/api/guides/guide-0003", o, guide("link"));
        JsonNode ex = call("GET", "/api/explore", null, null).j();
        assertEquals(1, ex.size(), ex.toString());
        assertEquals("guide-0001", ex.get(0).get("id").asText());
        call("POST", "/api/people/owner/block", a, null);
        assertEquals(0, call("GET", "/api/explore", a, null).j().size(), "blocked people are left out");
        JsonNode found = call("GET", "/api/people?q=N%20aya", account("carim"), null).j();   // the display name is "N aya"
        assertEquals(1, found.size(), found.toString());
        assertEquals("aya", found.get(0).get("handle").asText());
    }

    /** 0.9: the feed and Explore come in pages of 20, the next asked by the last one shown; a handle is checked as typed. */
    @Test
    void pagesAndHandles() throws Exception {
        String o = account("owner"), a = account("aya");
        assertEquals(204, call("POST", "/api/people/owner/follow", a, null).status());
        for (int i = 0; i < 25; i++) assertEquals(200, call("PUT", "/api/guides/guide-" + (1000 + i), o, guide("public")).status() / 100 * 100 == 200 ? 200 : 0);
        for (String path : new String[]{"/api/explore", "/api/feed"}) {
            JsonNode first = call("GET", path, a, null).j();
            assertEquals(20, first.size(), path);
            JsonNode last = first.get(19);
            JsonNode next = call("GET", path + "?before=" + last.get("updated").asLong() + "&after=" + last.get("id").asText(), a, null).j();
            assertEquals(5, next.size(), path);
            java.util.Set<String> ids = new java.util.HashSet<>();
            for (JsonNode g : first) ids.add(g.get("id").asText());
            for (JsonNode g : next) assertTrue(ids.add(g.get("id").asText()), "no guide twice: " + path);
            assertEquals(0, call("GET", path + "?before=1", a, null).j().size());
        }
        assertEquals(400, call("GET", "/api/feed?before=soon", a, null).status());
        JsonNode taken = call("GET", "/api/handles/Owner", null, null).j();
        assertFalse(taken.get("free").asBoolean());
        assertEquals("taken", taken.get("reason").asText());
        assertTrue(call("GET", "/api/handles/sara_k", null, null).j().get("free").asBoolean());
        JsonNode bad = call("GET", "/api/handles/ab", null, null).j();
        assertFalse(bad.get("free").asBoolean());
        assertFalse(bad.get("reason").asText().isEmpty());
    }

    /** One line of 190,000 spaces kept a processor busy for over a minute. */
    @Test
    void aCommentIsMeasuredFirst() throws Exception {
        String o = account("owner"), a = account("aya");
        call("PUT", "/api/guides/guide-0001", o, guide("public"));
        long t = System.nanoTime();
        assertEquals(400, call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "a" + " ".repeat(190_000) + "b")).status());
        assertTrue(System.nanoTime() - t < 2_000_000_000L);
        R r = call("POST", "/api/guides/guide-0001/comments", a, Map.of("text", "one\n\n \n\n\ntwo"));
        assertEquals("one\n\ntwo", r.j().get(0).get("text").asText());
    }
}
