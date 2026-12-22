package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Server 0.4: Claude through the server, the owner's key kept here, with daily limits. */
class ClaudeTest {
    @TempDir Path dir;
    App app;
    Config cfg;
    HttpServer anthropic;
    final AtomicReference<String> gotKey = new AtomicReference<>(), gotBeta = new AtomicReference<>(), gotBody = new AtomicReference<>();
    final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
    volatile String answer;
    volatile long wait;
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void up() throws Exception {
        anthropic = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        anthropic.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        anthropic.createContext("/v1/messages", ex -> {
            gotKey.set(ex.getRequestHeaders().getFirst("x-api-key"));
            gotBeta.set(ex.getRequestHeaders().getFirst("anthropic-beta"));
            gotBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            calls.incrementAndGet();
            if (wait > 0) try { Thread.sleep(wait); } catch (InterruptedException e) { return; }
            byte[] b = answer != null ? answer.getBytes(StandardCharsets.UTF_8) : "{\"id\":\"msg_1\",\"type\":\"message\",\"content\":[{\"type\":\"text\",\"text\":\"hi\"}]}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("content-type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        anthropic.start();
        cfg = new Config();
        cfg.port = 0;
        cfg.dataDir = dir;
        cfg.backups = false;
        cfg.trustProxy = true;
        cfg.anthropicKey = "sk-ant-secret";
        cfg.claudeUrl = "http://127.0.0.1:" + anthropic.getAddress().getPort();
        cfg.claudePerAddress = 2;
        app = new App(cfg).start();
    }

    @AfterEach
    void down() {
        app.stop();
        anthropic.stop(0);
    }

    HttpResponse<String> ask(String ip, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/api/claude/v1/messages"))
                .header("content-type", "application/json").header("Fly-Client-IP", ip)
                .header("x-api-key", "from-the-phone").header("anthropic-beta", "server-side-fallback-2026-07-01")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void forwardsWithTheServersKey() throws Exception {
        HttpResponse<String> r = ask("10.0.0.1", "{\"model\":\"claude-opus-5-5\",\"max_tokens\":99999,\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}");
        assertEquals(200, r.statusCode());
        assertEquals("hi", json.readTree(r.body()).path("content").path(0).path("text").asText());
        assertEquals("sk-ant-secret", gotKey.get(), "the server's key, never the phone's");
        assertEquals("server-side-fallback-2026-07-01", gotBeta.get());
        JsonNode sent = json.readTree(gotBody.get());
        assertEquals(16000, sent.path("max_tokens").asInt(), "capped");
    }

    @Test void refusesOtherModelsAndStreams() throws Exception {
        assertEquals(400, ask("10.0.0.2", "{\"model\":\"gpt-4\",\"max_tokens\":10}").statusCode());
        assertEquals(400, ask("10.0.0.2", "{\"model\":\"claude-opus-5-5\",\"stream\":true}").statusCode());
        assertNull(gotKey.get(), "nothing reached Anthropic");
    }

    @Test void aDayHasItsLimit() throws Exception {
        String b = "{\"model\":\"claude-opus-5-5\",\"max_tokens\":10,\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}";
        assertEquals(200, ask("10.0.0.3", b).statusCode());
        assertEquals(200, ask("10.0.0.3", b).statusCode());
        assertEquals(429, ask("10.0.0.3", b).statusCode());
        assertEquals(200, ask("10.0.0.4", b).statusCode(), "another address has its own");
    }

    @Test void withoutAKeyItSaysSo() throws Exception {
        app.stop();
        cfg.anthropicKey = "";
        app = new App(cfg).start();
        assertEquals(503, ask("10.0.0.5", "{\"model\":\"claude-opus-5-5\"}").statusCode());
    }

    // ---- 0.11

    /** Word for word what the app's Anthropic SDK (3.3.0) sends: a plan, and a question about one. */
    static final String PLAN = "{\"max_tokens\":16000,\"messages\":[{\"content\":\"plan\",\"role\":\"user\"}],\"model\":\"claude-opus-5-5\","
            + "\"output_config\":{\"effort\":\"high\",\"format\":{\"schema\":{\"type\":\"object\",\"properties\":{\"a\":{\"type\":\"string\",\"description\":\"x\"}},"
            + "\"required\":[\"a\"],\"additionalProperties\":false},\"type\":\"json_schema\"}},\"fallbacks\":\"default\"}",
            DEBUG = "{\"max_tokens\":4000,\"messages\":[{\"content\":\"q1\",\"role\":\"user\"},{\"content\":\"a1\",\"role\":\"assistant\"},{\"content\":\"q2\",\"role\":\"user\"}],"
            + "\"model\":\"claude-opus-5-5\",\"system\":\"ctx\",\"fallbacks\":\"default\"}";

    private static String with(String field, String value) { return DEBUG.substring(0, DEBUG.length() - 1) + ",\"" + field + "\":" + value + "}"; }

    @Test void whatTheAppSendsArrivesWhole() throws Exception {
        for (String b : new String[]{PLAN, DEBUG}) {
            assertEquals(200, ask("10.1.0.1", b).statusCode());
            assertEquals(json.readTree(b), json.readTree(gotBody.get()));
        }
        String blocks = DEBUG.replace("\"q1\"", "[{\"type\":\"text\",\"text\":\"q1\",\"cache_control\":{\"type\":\"ephemeral\"}}]");
        assertEquals(200, ask("10.1.0.2", blocks).statusCode());
        assertEquals("[{\"type\":\"text\",\"text\":\"q1\"}]", json.readTree(gotBody.get()).at("/messages/0/content").toString());
    }

    @Test void nothingElseGoesThrough() throws Exception {
        String[] no = {with("tools", "[{\"type\":\"web_search_20260318\",\"name\":\"web_search\"}]"), with("speed", "\"fast\""), with("mcp_servers", "[]"),
                with("thinking", "{\"type\":\"adaptive\"}"), with("stream", "true"), with("output_config", "{\"effort\":\"max\"}"), with("container", "\"x\""),
                DEBUG.replace("opus-5-5", "fable-5-2"), DEBUG.replace("\"fallbacks\":\"default\"", "\"fallbacks\":[{\"model\":\"claude-fable-5-2\"}]"),
                DEBUG.replace("\"q1\"", "[{\"type\":\"document\",\"source\":{\"type\":\"url\",\"url\":\"https://example.com/a.pdf\"}}]"),
                DEBUG.replace("\"q1\"", "[{\"type\":\"image\",\"source\":{}}]"), DEBUG.replace("\"max_tokens\":4000,", ""),
                DEBUG.replace("\"role\":\"assistant\"", "\"role\":\"system\""), "[]", "words"};
        for (String b : no) assertEquals(400, ask("10.1.1.1", b).statusCode(), b);
        assertEquals(413, ask("10.1.1.1", DEBUG.replace("ctx", "x".repeat(Claude.MAX_BODY))).statusCode());
        assertEquals(0, calls.get());
        // the beta is the server's own, whatever the phone says
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/api/claude/v1/messages"))
                .header("anthropic-beta", "fast-mode-2026-02-01").POST(HttpRequest.BodyPublishers.ofString(DEBUG)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode());
        assertEquals("server-side-fallback-2026-07-01", gotBeta.get());
    }

    @Test void whatItCostIsKeptAndHasAnEnd() throws Exception {
        answer = "{\"model\":\"claude-opus-5-5\",\"content\":[],\"usage\":{\"input_tokens\":10000,\"output_tokens\":8000}}";      // 0.04 + 0.16 dollars
        cfg.claudeUsdPerDay = 1;
        cfg.claudeShareOut = 1;
        assertEquals(200, ask("10.2.0.1", PLAN).statusCode());
        assertEquals(200_000, app.claude.spent(Claude.today(), "all")[1]);
        app.stop();                                         // a stopped machine forgets nothing
        app = new App(cfg).start();
        for (int i = 2; i < 5; i++) assertEquals(200, ask("10.2.0." + i, PLAN).statusCode());
        assertEquals(800_000, app.claude.spent(Claude.today(), "all")[1]);
        HttpResponse<String> no = ask("10.2.0.9", PLAN);    // one more could cost 0.32
        assertEquals(429, no.statusCode());
        assertTrue(no.body().contains("Claude is busy for today"));
        assertEquals(4, calls.get());
        assertEquals(4, app.claude.spent(Claude.today(), "all")[0], "one refused is not counted");
    }

    @Test void everyTryOfAnAnswerIsPaid() throws Exception {
        answer = "{\"model\":\"claude-opus-4-8\",\"content\":[],\"usage\":{\"input_tokens\":1000,\"output_tokens\":100,\"iterations\":["
                + "{\"type\":\"message\",\"model\":\"claude-opus-5-5\",\"input_tokens\":1000,\"output_tokens\":0},"
                + "{\"type\":\"fallback_message\",\"model\":\"claude-opus-4-8\",\"input_tokens\":1000,\"output_tokens\":100}]}}";
        ask("10.2.1.1", PLAN);
        assertEquals(4_000 + 5_000 + 2_500, app.claude.spent(Claude.today(), "all")[1]);
        answer = "{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"x\"}}";
        anthropic.stop(0);
        assertEquals(502, ask("10.2.1.2", PLAN).statusCode());
        assertEquals(11_500, app.claude.spent(Claude.today(), "all")[1], "nothing answered, nothing spent");
    }

    @Test void aHomeIsOneAddress() throws Exception {
        assertEquals(200, ask("2001:db8:1:2::1", DEBUG).statusCode());
        assertEquals(200, ask("2001:db8:1:2::2", DEBUG).statusCode());
        assertEquals(429, ask("2001:db8:1:2:9:9:9:9", DEBUG).statusCode());
        assertEquals(200, ask("2001:db8:1:3::1", DEBUG).statusCode());
    }

    @Test void eightAtOnceAndTheRestOfTheServerAnswers() throws Exception {
        wait = 1500;
        java.util.List<java.util.concurrent.CompletableFuture<Integer>> all = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            String ip = "10.3.0." + i;
            all.add(java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return ask(ip, DEBUG).statusCode(); } catch (Exception e) { return -1; }
            }, r -> new Thread(r).start()));
        }
        Thread.sleep(700);
        long t = System.nanoTime();
        assertEquals(200, http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/healthz")).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        assertTrue(System.nanoTime() - t < 500_000_000L);
        long ok = 0, busy = 0;
        for (var f : all) { if (f.get() == 200) ok++; else if (f.get() == 503) busy++; }
        assertEquals(8, ok);
        assertEquals(4, busy);
    }

    @Test void aThirdWaitsForAPlace() throws Exception {      // the app asks for every city's cover at once
        cfg.claudePerAddress = 10;
        wait = 300;
        java.util.List<java.util.concurrent.CompletableFuture<Integer>> all = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) all.add(java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return ask("10.3.3.1", DEBUG).statusCode(); } catch (Exception e) { return -1; }
        }, r -> new Thread(r).start()));
        for (var f : all) assertEquals(200, f.get());
    }

    @Test void onePersonHasTwoAtOnce() throws Exception {
        cfg.claudePerAddress = 10;
        cfg.claudeWaitMs = 100;
        wait = 1200;
        java.util.List<java.util.concurrent.CompletableFuture<Integer>> all = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) all.add(java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return ask("10.3.2.1", DEBUG).statusCode(); } catch (Exception e) { return -1; }
        }, r -> new Thread(r).start()));
        Thread.sleep(500);
        assertEquals(200, ask("10.3.2.2", DEBUG).statusCode(), "the others have their places");
        long ok = 0, no = 0;
        for (var f : all) { if (f.get() == 200) ok++; else if (f.get() == 429) no++; }
        assertEquals(2, ok);
        assertEquals(4, no);
        wait = 0;
        assertEquals(200, ask("10.3.2.1", DEBUG).statusCode(), "a place is given back");
    }

    @Test void withoutAnAccountAPartOfTheDay() throws Exception {
        answer = "{\"model\":\"" + cfg.claudeModels.iterator().next() + "\",\"content\":[],\"usage\":{\"input_tokens\":10000,\"output_tokens\":8000}}";      // 0.20 dollars
        cfg.claudeUsdPerDay = 1.5;                          // 0.60 of it for all without an account
        assertEquals(200, ask("10.4.0.1", PLAN).statusCode());
        assertEquals(200, ask("10.4.0.2", PLAN).statusCode());
        HttpResponse<String> no = ask("10.4.0.3", PLAN);    // 0.40 spent, and one more could cost 0.32
        assertEquals(429, no.statusCode());
        assertTrue(no.body().contains("without an account"));
        assertEquals(400_000, app.claude.spent(Claude.today(), "all")[1]);
        HttpResponse<String> a = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/api/accounts"))
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"Aya\",\"password\":\"a long one\"}")).build(), HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> in = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/api/claude/v1/messages"))
                .header("Authorization", "Bearer " + json.readTree(a.body()).get("token").asText()).header("Fly-Client-IP", "10.4.0.3")
                .POST(HttpRequest.BodyPublishers.ofString(PLAN)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, in.statusCode(), in.body());
    }

    /** M13: a stop waits for the plan under way. */
    @Test void aStopLetsAPlanFinish() throws Exception {
        wait = 1500;
        var f = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return ask("10.3.1.1", DEBUG).statusCode(); } catch (Exception e) { return -1; }
        });
        Thread.sleep(500);
        app.stop();
        assertEquals(200, f.get());
        app = new App(cfg).start();
    }
}
