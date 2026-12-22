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
    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void up() throws Exception {
        anthropic = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        anthropic.createContext("/v1/messages", ex -> {
            gotKey.set(ex.getRequestHeaders().getFirst("x-api-key"));
            gotBeta.set(ex.getRequestHeaders().getFirst("anthropic-beta"));
            gotBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] b = "{\"id\":\"msg_1\",\"type\":\"message\",\"content\":[{\"type\":\"text\",\"text\":\"hi\"}]}".getBytes(StandardCharsets.UTF_8);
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
}
