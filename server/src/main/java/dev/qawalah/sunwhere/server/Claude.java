package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.javalin.http.Context;

import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Server 0.4 (owner, 2026-12-08: "embed the api key into the app"; a key in a public app is taken and, in a public
 * repository, revoked): the app asks Claude through here, and the owner's Anthropic key stays a Fly secret
 * ({@code ANTHROPIC_API_KEY}). {@code POST /api/claude/v1/messages} takes the Messages API's own body, so the app's
 * Anthropic SDK only changes its base address. Limits: a day's requests per account, fewer per address without one,
 * and a ceiling for everyone together, so a stranger cannot spend the credit.
 */
final class Claude {
    private static final long DAY = 86_400_000L;
    private static final int MAX_BODY = 400_000;
    /** Fly's proxy drops a connection silent for about a minute; a plan can take longer, so spaces keep it open (JSON allows them). */
    private static final long QUIET_MS = 20_000, KEEP_MS = 15_000;

    private final Config cfg;
    private final RateLimit limits;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    Claude(Config cfg, RateLimit limits, ObjectMapper json) {
        this.cfg = cfg;
        this.limits = limits;
        this.json = json;
    }

    void messages(Context ctx, String accountId, String ip) throws Exception {
        if (cfg.anthropicKey.isEmpty()) throw new ApiError(503, "Claude is not set up on this server.");
        byte[] raw = ctx.bodyAsBytes();
        if (raw.length > MAX_BODY) throw new ApiError(413, "The request is too big.");
        JsonNode n;
        try {
            n = json.readTree(raw);
        } catch (Exception e) {
            throw ApiError.bad("The body is not JSON.");
        }
        if (n == null || !n.isObject()) throw ApiError.bad("Send a JSON object.");
        ObjectNode b = (ObjectNode) n;
        if (b.path("stream").asBoolean(false)) throw ApiError.bad("Streaming is not offered.");
        if (!b.path("model").asText("").startsWith("claude-")) throw ApiError.bad("Name a Claude model.");
        if (b.path("max_tokens").asInt(0) > 16000) b.put("max_tokens", 16000);

        String who = accountId != null ? "claude:a:" + accountId : "claude:ip:" + ip;
        int mine = accountId != null ? cfg.claudePerAccount : cfg.claudePerAddress;
        if (!limits.allow(who, mine, DAY))
            throw ApiError.tooMany("Today's Claude requests are used up. Try again tomorrow, or add your own key in Settings.");
        if (!limits.allow("claude:all", cfg.claudePerDay, DAY))
            throw ApiError.tooMany("Claude is busy for today. Try again tomorrow, or add your own key in Settings.");

        HttpRequest.Builder up = HttpRequest.newBuilder(URI.create(cfg.claudeUrl + "/v1/messages"))
                .timeout(Duration.ofMinutes(9))
                .header("content-type", "application/json")
                .header("x-api-key", cfg.anthropicKey)
                .header("anthropic-version", header(ctx, "anthropic-version", "2023-06-01"))
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(b)));
        String beta = ctx.header("anthropic-beta");
        if (beta != null && !beta.isBlank()) up.header("anthropic-beta", beta);
        CompletableFuture<HttpResponse<byte[]>> f = http.sendAsync(up.build(), HttpResponse.BodyHandlers.ofByteArray());

        HttpResponse<byte[]> r;
        try {
            r = f.get(QUIET_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException slow) {
            // A long answer: 200 now, spaces while Claude works, then the answer (an error answer reads as a failure in the app)
            ctx.status(200);
            ctx.res().setContentType("application/json");
            OutputStream out = ctx.res().getOutputStream();
            byte[] body;
            while (true) {
                try {
                    body = f.get(KEEP_MS, TimeUnit.MILLISECONDS).body();
                    break;
                } catch (TimeoutException more) {
                    out.write(' ');
                    out.flush();
                } catch (Exception e) {
                    body = error("Claude could not be reached from the server.");
                    break;
                }
            }
            out.write(body);
            out.flush();
            return;
        } catch (Exception e) {
            ctx.status(502).contentType("application/json").result(error("Claude could not be reached from the server."));
            return;
        }
        ctx.status(r.statusCode()).contentType("application/json").result(r.body());
    }

    private byte[] error(String m) {
        try {
            return json.writeValueAsBytes(Map.of("type", "error", "error", Map.of("type", "api_error", "message", m)));
        } catch (Exception e) {
            return "{}".getBytes(StandardCharsets.UTF_8);
        }
    }

    private static String header(Context ctx, String name, String dflt) {
        String v = ctx.header(name);
        return v == null || v.isBlank() ? dflt : v;
    }
}
