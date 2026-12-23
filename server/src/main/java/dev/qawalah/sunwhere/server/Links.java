package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 0.12: a shot or a trip sent to someone by a short address, /s/k3Xr9TqB, so that a chat can show what it is. Anyone may make one, no
 * account needed: it holds names and share codes, never a picture. What is sent again gets the same address. Kept here until nobody
 * has opened it for {@link #KEPT_DAYS} days ({@link Store#tidy}).
 */
final class Links {
    static final int KEPT_DAYS = 400, SHOTS = 20;
    static final Pattern ID = Pattern.compile("^[A-Za-z0-9]{8}$");
    private static final int BODY = 64 * 1024, WORDS = 80;
    private static final ObjectMapper JSON = new ObjectMapper();

    /** What an address stands for; each of the shots is {name, code, zone?}, its zone "" until it is known. */
    record Link(String id, String title, ArrayNode shots, long created) {}

    private final App app;
    private final Config cfg;

    Links(App app, Config cfg) {
        this.app = app;
        this.cfg = cfg;
        app.store.update("CREATE TABLE IF NOT EXISTS link(id TEXT PRIMARY KEY, hash TEXT NOT NULL UNIQUE, title TEXT NOT NULL, shots TEXT NOT NULL,"
                + " created INTEGER NOT NULL, seen INTEGER NOT NULL)");
        app.store.update("CREATE INDEX IF NOT EXISTS link_seen ON link(seen)");
    }

    void routes(Javalin web) {
        web.post("/api/links", this::make);
        web.get("/api/links/{id}", ctx -> {
            Link l = open(ctx, ctx.pathParam("id"));
            if (l == null) throw ApiError.notFound();
            List<Map<String, Object>> shots = new ArrayList<>();
            for (JsonNode s : l.shots) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", s.path("name").asText());
                m.put("code", s.path("code").asText());
                if (!s.path("zone").asText("").isEmpty()) m.put("zone", s.path("zone").asText());   // so the app says the page's times at once
                shots.add(m);
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("title", l.title);
            out.put("shots", shots);
            ctx.header("Cache-Control", "no-store").json(out);
        });
    }

    private void make(Context ctx) throws IOException {
        String who = "links:" + app.net(ctx);
        if (!app.limits.allow(who, 60, App.HOUR) || !app.limits.allow(who + ":day", 300, App.DAY)) throw ApiError.tooMany();
        JsonNode b = app.tree(App.bytes(ctx, BODY, "That is too much for one link."));
        JsonNode sent = b.path("shots");
        if (!sent.isArray() || sent.isEmpty() || sent.size() > SHOTS) throw ApiError.bad("A link has 1 to " + SHOTS + " shots.");
        String title = words(b.path("title").asText(""));
        ArrayNode shots = JSON.createArrayNode();
        StringBuilder same = new StringBuilder(title);
        for (JsonNode s : sent) {
            String code = s.path("code").asText(""), name = words(s.path("name").asText(""));
            if (!Text.CODE.matcher(code).matches() || Shot.decode(code) == null) throw ApiError.bad("A shot's code is not right.");
            same.append('\n').append(name).append('\n').append(code);
            ObjectNode o = shots.addObject().put("name", name).put("code", code);
            java.time.ZoneId z = Zones.clean(s.path("zone").asText(""));         // as a guide's: the place's time zone, when the app knows it
            if (z != null) o.put("zone", z.getId());
        }
        String hash = Text.hash(same.toString()), id = app.store.text("SELECT id FROM link WHERE hash=?", hash);
        boolean fresh = id == null;
        if (fresh) {
            if (app.media.full()) throw new ApiError(507, "The server is full. Try again later.");
            for (int i = 0; i < 5 && id == null; i++) {                          // again only when the id was another link's
                app.store.update("INSERT OR IGNORE INTO link(id,hash,title,shots,created,seen) VALUES(?,?,?,?,?,?)", Text.linkId(), hash, title, shots.toString(), Store.now(), Store.now());
                id = app.store.text("SELECT id FROM link WHERE hash=?", hash);
            }
            if (id == null) throw new IllegalStateException("no address left for a link");
            app.pages.ready(new Link(id, title, shots, Store.now()));            // the chat asks for its preview in a second or two
        } else app.store.update("UPDATE link SET seen=? WHERE id=?", Store.now(), id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("url", cfg.publicUrl + "/s/" + id);
        ctx.status(fresh ? 201 : 200).json(out);
    }

    /** The link, noted as opened (at most once a day); null when there is none. One network opens so many an hour, right or wrong. */
    Link open(Context ctx, String id) {
        if (!app.limits.allow("link:" + app.net(ctx), 600, App.HOUR)) throw ApiError.tooMany();
        if (!ID.matcher(id).matches()) return null;
        List<Map<String, Object>> r = app.store.rows("SELECT title, shots, created, seen FROM link WHERE id=?", id);
        if (r.isEmpty()) return null;
        Map<String, Object> m = r.get(0);
        long now = Store.now();
        if (Store.num(m.get("seen")) < now - 86_400) app.store.update("UPDATE link SET seen=? WHERE id=?", now, id);
        try {
            return new Link(id, (String) m.get("title"), (ArrayNode) JSON.readTree((String) m.get("shots")), ((Number) m.get("created")).longValue());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Its shots written again, with the time zones found since. */
    void keepZones(Link l) { app.store.update("UPDATE link SET shots=? WHERE id=?", l.shots.toString(), l.id); }

    boolean delete(String id) { return app.store.update("DELETE FROM link WHERE id=?", id) > 0; }

    /** One tidy line of at most 80 characters, never half a character. */
    private static String words(String s) {
        String t = Shot.tidy(s);
        if (t.length() > WORDS) t = t.substring(0, WORDS);
        if (!t.isEmpty() && Character.isHighSurrogate(t.charAt(t.length() - 1))) t = t.substring(0, t.length() - 1);
        return t.trim();
    }
}
