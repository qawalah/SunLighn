package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.javalin.http.Context;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Server 0.4 (owner, 2026-12-08: "embed the api key into the app"; a key in a public app is taken and, in a public
 * repository, revoked): the app asks Claude through here, and the owner's Anthropic key stays a Fly secret
 * ({@code ANTHROPIC_API_KEY}). {@code POST /api/claude/v1/messages} takes the Messages API's own body, so the app's
 * Anthropic SDK only changes its base address.
 * <p>0.11: only what the app itself sends goes through (words in, words out: its model, no tools, no files, no fast mode), a
 * day has a cap in dollars, and what was spent is kept in the database, so neither a stranger nor a restart spends more.
 */
final class Claude {
    static final int MAX_BODY = 250_000, MAX_TOKENS = 16_000, MAX_MESSAGES = 60, AT_ONCE = 8, EACH_AT_ONCE = 2;
    /** The row of the callers without an account, all together. */
    private static final String OUT = "out";
    /** The one beta the app uses: an answer refused by its model is given by another. Sent whatever the phone says. */
    private static final String BETA = "server-side-fallback-2026-07-01";
    private static final Set<String> FIELDS = Set.of("model", "max_tokens", "system", "messages", "output_config", "fallbacks", "stream");
    private static final Set<String> EFFORTS = Set.of("low", "medium", "high");
    /** Fly's proxy drops a connection silent for about a minute; a plan can take longer, so spaces keep it open (JSON allows them). */
    private static final long QUIET_MS = 20_000, KEEP_MS = 15_000;

    /** Dollars a million tokens, in and out: a model's price, by the start of its name; anything unknown counts as the dearest. */
    private static final Map<String, double[]> PRICES = new LinkedHashMap<>();
    static {
        PRICES.put("claude-opus-5-5", new double[]{4, 20});
        PRICES.put("claude-opus-5-6", new double[]{4, 20});
        PRICES.put("claude-opus-", new double[]{5, 25});
        PRICES.put("claude-sonnet-", new double[]{3, 15});
        PRICES.put("claude-haiku-", new double[]{1, 5});
        PRICES.put("", new double[]{10, 50});
    }

    private final Config cfg;
    private final Store store;
    private final ObjectMapper json;
    private final Semaphore room = new Semaphore(AT_ONCE);
    /** Who has requests under way or waiting; the lock of itself, of its places and of {@link #queued}. */
    private final Map<String, Place> places = new java.util.HashMap<>();
    private int queued;

    private static final class Place { int in, waiting; }
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    Claude(Config cfg, Store store, ObjectMapper json) {
        this.cfg = cfg;
        this.store = store;
        this.json = json;
    }

    /** Set up, and with some of today's dollars left. */
    boolean ready() { return !cfg.anthropicKey.isEmpty() && spent(today(), "all")[1] < micros(cfg.claudeUsdPerDay); }

    /** {@code who}: "a:" and the account, or "n:" and a hash of the address. */
    void messages(Context ctx, byte[] raw, String who, boolean signedIn) throws Exception {
        if (cfg.anthropicKey.isEmpty()) throw new ApiError(503, "Claude is not set up on this server.");
        ObjectNode b = clean(raw);
        long most = cost(b.path("model").asText(), raw.length / 3L, b.path("max_tokens").asLong());
        if (!enter(who)) throw ApiError.tooMany("Two requests to Claude are already under way. Wait for one to finish.");
        if (!room.tryAcquire()) {
            left(who);
            throw new ApiError(503, "Claude is busy, try again in a minute.");
        }
        String day = today();
        long held = 0;                                      // what this request is counted as until its answer says what it cost
        try {
            begin(day, who, signedIn ? cfg.claudePerAccount : cfg.claudePerAddress, most);
            held = most;
            String version = ctx.header("anthropic-version");
            HttpRequest up = HttpRequest.newBuilder(URI.create(cfg.claudeUrl + "/v1/messages")).timeout(Duration.ofMinutes(9))
                    .header("content-type", "application/json").header("x-api-key", cfg.anthropicKey)
                    .header("anthropic-version", version != null && version.matches("\\d{4}-\\d{2}-\\d{2}") ? version : "2023-06-01")
                    .header("anthropic-beta", BETA)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(b))).build();
            CompletableFuture<HttpResponse<byte[]>> f = http.sendAsync(up, HttpResponse.BodyHandlers.ofByteArray());
            HttpResponse<byte[]> r = null;
            boolean slow = false;
            OutputStream out = null;
            while (r == null) {
                try {
                    r = f.get(slow ? KEEP_MS : QUIET_MS, TimeUnit.MILLISECONDS);
                } catch (TimeoutException wait) {
                    // A long answer: 200 now, spaces while Claude works, then the answer (an error answer reads as a failure in the app)
                    if (!slow) {
                        slow = true;
                        ctx.status(200);
                        ctx.res().setContentType("application/json");
                        out = ctx.res().getOutputStream();
                    }
                    try {
                        out.write(' ');
                        out.flush();
                    } catch (IOException left) {            // the phone is gone: no answer to wait for; it stays counted as the most it could cost
                        f.cancel(true);
                        held = 0;
                        return;
                    }
                } catch (InterruptedException stop) {
                    f.cancel(true);
                    held = 0;
                    throw stop;
                } catch (Exception e) {                     // never reached Claude, or nine minutes went by
                    if (e.getCause() instanceof java.net.http.HttpTimeoutException && !(e.getCause() instanceof java.net.http.HttpConnectTimeoutException)) held = 0;
                    Errors.add("Claude could not be reached: " + e.getCause());
                    byte[] sorry = error("Claude could not be reached from the server.");
                    if (slow) out.write(sorry);
                    else ctx.status(502).contentType("application/json").result(sorry);
                    return;
                }
            }
            settle(day, who, held, r.statusCode() == 200 ? r.body() : null);
            held = 0;
            if (r.statusCode() != 200) Errors.add("Claude answered " + r.statusCode() + " " + type(r.body()));
            if (slow) {
                out.write(r.body());
                out.flush();
            } else {
                r.headers().firstValue("retry-after").ifPresent(v -> ctx.header("Retry-After", v));
                ctx.status(r.statusCode()).contentType("application/json").result(r.body());
            }
        } finally {
            room.release();
            left(who);
            if (held > 0) settle(day, who, held, null);
        }
    }

    /**
     * Takes one of the two places each has, so one person never has all eight. The app asks for every city's cover at once, so a
     * third waits a while for a place instead of failing (under Fly's minute of silence; the app then tries again); but only a few
     * wait, since each holds a thread.
     */
    private boolean enter(String who) throws InterruptedException {
        long end = System.nanoTime() + cfg.claudeWaitMs * 1_000_000;
        synchronized (places) {
            Place p = places.computeIfAbsent(who, k -> new Place());
            if (p.in >= EACH_AT_ONCE) {
                if (p.waiting >= 6 || queued >= 40) return false;
                p.waiting++;
                queued++;
                try {
                    for (long ms; p.in >= EACH_AT_ONCE; places.wait(ms)) if ((ms = (end - System.nanoTime()) / 1_000_000) <= 0) return false;
                } finally {
                    p.waiting--;
                    queued--;
                }
            }
            p.in++;
            return true;
        }
    }

    private void left(String who) {
        synchronized (places) {
            Place p = places.get(who);
            if (--p.in == 0 && p.waiting == 0) places.remove(who);
            places.notifyAll();
        }
    }

    /** The rows a request is counted in: its sender's, everyone's and, without an account, that of all without one. */
    private static List<String> rows(String who) { return who.startsWith("a:") ? List.of(who, "all") : List.of(who, "all", OUT); }

    // ---- what goes through

    /** The body to send: built from the parts the app uses, never the one that came. Anything else is refused. */
    private ObjectNode clean(byte[] raw) {
        JsonNode n;
        try {
            n = json.readTree(raw);
        } catch (IOException e) {
            throw ApiError.bad("The body is not JSON.");
        }
        if (n == null || !n.isObject()) throw ApiError.bad("Send a JSON object.");
        for (Iterator<String> it = n.fieldNames(); it.hasNext(); ) {
            String k = it.next();
            if (!FIELDS.contains(k)) throw ApiError.bad("\"" + App.clip(k, 40) + "\" is not offered.");
        }
        if (n.path("stream").asBoolean(false)) throw ApiError.bad("Streaming is not offered.");
        ObjectNode b = json.createObjectNode();
        String model = n.path("model").asText("");
        if (!cfg.claudeModels.contains(model)) throw ApiError.bad("That model is not offered.");
        b.put("model", model);
        int max = n.path("max_tokens").asInt(0);
        if (max < 1) throw ApiError.bad("max_tokens is needed.");
        b.put("max_tokens", Math.min(max, MAX_TOKENS));
        if (n.has("system")) b.set("system", words(n.get("system")));
        JsonNode ms = n.path("messages");
        if (!ms.isArray() || ms.isEmpty() || ms.size() > MAX_MESSAGES) throw ApiError.bad("messages are 1 to " + MAX_MESSAGES + ".");
        ArrayNode out = b.putArray("messages");
        for (JsonNode m : ms) {
            String role = m.path("role").asText("");
            if (!m.isObject() || m.size() != 2 || !role.equals("user") && !role.equals("assistant")) throw ApiError.bad("A message has a role and content.");
            out.addObject().put("role", role).set("content", words(m.path("content")));
        }
        if (n.has("output_config")) {
            JsonNode o = n.get("output_config");
            ObjectNode c = b.putObject("output_config");
            if (o.has("effort")) {
                if (!EFFORTS.contains(o.path("effort").asText(""))) throw ApiError.bad("effort is low, medium or high.");
                c.put("effort", o.path("effort").asText());
            }
            if (o.has("format")) {
                JsonNode f = o.get("format");
                if (!f.path("type").asText("").equals("json_schema") || !f.path("schema").isObject()) throw ApiError.bad("format is a json_schema.");
                c.putObject("format").put("type", "json_schema").set("schema", f.get("schema"));
            }
        }
        if (n.has("fallbacks")) {
            if (!n.get("fallbacks").isTextual() || !n.get("fallbacks").asText().equals("default")) throw ApiError.bad("fallbacks is \"default\".");
            b.put("fallbacks", "default");
        }
        return b;
    }

    /** Text, or a list of text blocks (their words only); no pictures, files, addresses or tools. */
    private JsonNode words(JsonNode n) {
        if (n.isTextual()) return n;
        if (!n.isArray() || n.isEmpty()) throw ApiError.bad("Only text is offered.");
        ArrayNode out = json.createArrayNode();
        for (JsonNode t : n) {
            if (!t.path("type").asText("").equals("text") || !t.path("text").isTextual()) throw ApiError.bad("Only text is offered.");
            out.addObject().put("type", "text").put("text", t.get("text").asText());
        }
        return out;
    }

    // ---- what it costs

    static String today() { return LocalDate.now(ZoneOffset.UTC).toString(); }

    private static long micros(double usd) { return Math.round(usd * 1_000_000); }

    /** In millionths of a dollar: a million tokens at a dollar are a million of them, so it is tokens times dollars. */
    private static long cost(String model, long in, long out) {
        for (Map.Entry<String, double[]> p : PRICES.entrySet())
            if (model.startsWith(p.getKey())) return Math.round(in * p.getValue()[0] + out * p.getValue()[1]);
        throw new IllegalStateException();
    }

    /** {calls, millionths of a dollar} of a day. */
    long[] spent(String day, String who) {
        for (Map<String, Object> r : store.rows("SELECT calls, usd_micros AS usd FROM claude_usage WHERE day=? AND who=?", day, who))
            return new long[]{((Number) r.get("calls")).longValue(), ((Number) r.get("usd")).longValue()};
        return new long[2];
    }

    /** Counts a request, at the most it can cost, or says why it cannot go. Looked at and written in one step. */
    private void begin(String day, String who, int mine, long most) {
        try (Connection c = store.open()) {
            c.setAutoCommit(false);
            // the write comes first, so two at once wait for each other instead of both reading the old sum
            try (PreparedStatement p = c.prepareStatement("INSERT INTO claude_usage(day,who,calls,usd_micros) VALUES(?,?,1,?)"
                    + " ON CONFLICT(day,who) DO UPDATE SET calls=calls+1, usd_micros=usd_micros+excluded.usd_micros")) {
                for (String w : rows(who)) {
                    p.setString(1, day);
                    p.setString(2, w);
                    p.setLong(3, most);
                    p.executeUpdate();
                }
            }
            long[] me = new long[2], all = new long[2], out = new long[2];
            try (PreparedStatement p = c.prepareStatement("SELECT who,calls,usd_micros FROM claude_usage WHERE day=? AND who IN (?,'all','out')")) {
                p.setString(1, day);
                p.setString(2, who);
                try (ResultSet r = p.executeQuery()) {
                    while (r.next()) {
                        long[] to = r.getString(1).equals("all") ? all : r.getString(1).equals(OUT) ? out : me;
                        to[0] = r.getLong(2);
                        to[1] = r.getLong(3);
                    }
                }
            }
            long cap = micros(cfg.claudeUsdPerDay);
            // one person gets at most half of a day's dollars, so nobody shuts the others out
            String no = me[0] > mine || me[1] > cap / 2 && me[0] > 1 ? "Today's Claude requests are used up. Try again tomorrow, or add your own key in Settings."
                    : all[0] > cfg.claudePerDay || all[1] > cap ? "Claude is busy for today. Try again tomorrow, or add your own key in Settings."
                    : !who.startsWith("a:") && out[1] > cap * cfg.claudeShareOut ? "Claude without an account is used up for today. Make an account, or add your own key in Settings." : null;
            if (no != null) {
                c.rollback();
                throw ApiError.tooMany(no);
            }
            c.commit();
        } catch (SQLException e) {
            throw Store.wrap(e);
        }
    }

    /** Puts what the answer cost in place of the most it could have; {@code answer} null: nothing was answered, so nothing was spent. */
    private void settle(String day, String who, long held, byte[] answer) {
        long in = 0, out = 0, usd = 0;
        if (answer != null) try {
            JsonNode a = json.readTree(answer), u = a.path("usage");
            // an answer passed on to another model lists every try: each is paid
            JsonNode tries = u.path("iterations").isArray() && !u.path("iterations").isEmpty() ? u.path("iterations") : json.createArrayNode().add(u);
            for (JsonNode t : tries) {
                long i = t.path("input_tokens").asLong(0) + t.path("cache_creation_input_tokens").asLong(0) + t.path("cache_read_input_tokens").asLong(0);
                long o = t.path("output_tokens").asLong(0);
                in += i;
                out += o;
                usd += cost(t.path("model").asText(a.path("model").asText("")), i, o);
            }
        } catch (IOException e) {
            usd = held;
        }
        for (String w : rows(who))
            store.update("UPDATE claude_usage SET tokens_in=tokens_in+?, tokens_out=tokens_out+?, usd_micros=MAX(0,usd_micros+?) WHERE day=? AND who=?", in, out, usd - held, day, w);
    }

    /** An error answer's type ("overloaded_error"), never its words. */
    private String type(byte[] body) {
        try {
            return App.clip(json.readTree(body).path("error").path("type").asText(""), 60);
        } catch (IOException e) {
            return "";
        }
    }

    private byte[] error(String m) {
        try {
            return json.writeValueAsBytes(Map.of("type", "error", "error", Map.of("type", "api_error", "message", m)));
        } catch (Exception e) {
            return "{}".getBytes(StandardCharsets.UTF_8);
        }
    }
}
