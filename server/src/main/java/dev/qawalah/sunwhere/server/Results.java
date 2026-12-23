package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 0.11: "Your result": a person's own photo from a guide's spot, shown under the guide; and guides saved for later. */
final class Results {
    private final App app;
    private final Store store;
    static final int PER_GUIDE = 3, WORDS = 200;

    /** With r the result, a its maker, ?2 the viewer and ?3 the hold: it has its photo, and its maker is past their hold (or looking). */
    static final String SHOWN = " AND r.photo>0 AND r.hidden=0 AND a.banned=0 AND (a.created<=?3 OR a.id=?2)";

    Results(App app) {
        this.app = app;
        this.store = app.store;
    }

    void routes(Javalin web) {
        web.put("/api/results/{rid}", this::put);
        web.put("/api/results/{rid}/photo", ctx -> {
            Store.Account me = app.account(ctx);
            Map<String, Object> r = mine(ctx, me);
            app.writeLimit(me);
            byte[] b = Media.clean(App.bytes(ctx, App.PHOTO_BYTES, "A photo must be a JPEG of at most 3 MB."), "jpeg");
            String id = (String) r.get("id"), guide = (String) r.get("guide");
            app.media.keep(store, me.id, app.media.result(id), b);
            if (store.update("UPDATE result SET photo=? WHERE id=?", Store.now(), id) == 0) {      // taken down meanwhile
                Files.deleteIfExists(app.media.result(id));
                throw ApiError.notFound();
            }
            if (Store.num(r.get("photo")) == 0) store.activity(store.guide(guide).owner, me.id, "result", guide);
            ctx.json(Map.of("ok", true));
        });
        web.delete("/api/results/{rid}", ctx -> {
            Store.Account me = app.account(ctx);
            Map<String, Object> r = row(ctx.pathParam("rid"));
            if (r == null) throw ApiError.notFound();
            Store.Guide g = store.guide((String) r.get("guide"));
            if (!me.id.equals(r.get("account")) && !(g != null && g.owner.equals(me.id)))
                throw ApiError.forbidden("Only its maker, or the guide's owner, can take a result down.");
            delete((String) r.get("id"));
            ctx.status(204);
        });
        web.get("/api/guides/{id}/results", ctx -> {
            String viewer = app.viewer(ctx);
            Store.Guide g = app.visible(ctx.pathParam("id"), viewer);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : list("r.guide=?1", g.id, viewer, 200)) out.add(describe(r, viewer, g.owner));
            ctx.json(out);
        });
        web.get("/api/people/{handle}/results", ctx -> {
            String viewer = app.viewer(ctx);
            Store.Account t = app.people.target(ctx, viewer, false);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : list("r.account=?1", t.id, viewer, 100)) {
                Store.Guide g = store.guide((String) r.get("guide"));
                if (g == null || g.hidden || !app.canSee(g, viewer)) continue;
                Map<String, Object> m = describe(r, viewer, g.owner);
                m.put("guide", g.id);
                m.put("title", g.title);
                m.put("city", g.city);
                out.add(m);
            }
            ctx.json(out);
        });
        web.get("/r/{file}", ctx -> {
            String f = ctx.pathParam("file"), viewer = app.viewer(ctx);
            Map<String, Object> r = f.endsWith(".jpg") ? row(f.substring(0, f.length() - 4)) : null;
            if (r == null || Store.num(r.get("hidden")) != 0) throw ApiError.notFound();
            Store.Guide g = app.visible((String) r.get("guide"), viewer);
            if (viewer != null && store.blocked(viewer, (String) r.get("account")) || store.accountBanned((String) r.get("account"))) throw ApiError.notFound();
            Media.send(ctx, app.media.result((String) r.get("id")), "image/jpeg", !"friends".equals(g.level));
        });

        web.post("/api/guides/{id}/save", ctx -> save(ctx, true));
        web.delete("/api/guides/{id}/save", ctx -> save(ctx, false));
        web.get("/api/me/saves", ctx -> {
            Store.Account me = app.account(ctx);
            List<Store.Guide> seen = new ArrayList<>();
            for (Store.Guide g : store.guides("SELECT " + Store.GUIDE_COLS + Store.GUIDE_FROM + "JOIN save_ s ON s.guide=g.id WHERE s.account=?"
                    + " ORDER BY s.created DESC, s.rowid DESC LIMIT 200", me.id)) if (!g.hidden && app.canSee(g, me.id)) seen.add(g);
            ctx.json(app.describe(seen, me.id));
        });
    }

    // ---- results

    private void put(Context ctx) {
        Store.Account me = app.account(ctx);
        String id = ctx.pathParam("rid");
        if (!Text.ID.matcher(id).matches()) throw ApiError.bad("The result's id is 8 to 40 letters, digits, - or _.");
        JsonNode b = app.body(ctx);
        Store.Guide g = app.visible(b.path("guide").asText(""), me.id);
        if (g.owner.equals(me.id)) throw ApiError.bad("This is your own guide: add the photo to the guide itself.");
        int shot = b.path("shot").asInt(1);
        if (shot < 1 || shot > 20) throw ApiError.bad("shot is 1 to 20.");
        String words = b.path("words").asText("").strip();
        if (words.length() > WORDS) throw ApiError.bad("The words are at most " + WORDS + " characters.");
        long taken = b.path("taken").asLong(0);
        if (taken < 0 || taken > Store.now() + 86400) taken = 0;
        app.writeLimit(me);
        Map<String, Object> old = row(id);
        if (old != null) {
            if (!me.id.equals(old.get("account"))) throw ApiError.forbidden("This result belongs to someone else.");
            if (!g.id.equals(old.get("guide"))) throw ApiError.bad("This result belongs to another guide.");
            store.update("UPDATE result SET shot=?, words=?, taken=? WHERE id=?", shot, words, taken, id);
        } else {
            // counted and written in one step, so two sent at once cannot both be the last one allowed
            if (store.update("INSERT INTO result(id,guide,shot,account,words,taken,created) SELECT ?1,?2,?3,?4,?5,?6,?7"
                    + " WHERE (SELECT COUNT(*) FROM result WHERE guide=?2 AND account=?4)<" + PER_GUIDE, id, g.id, shot, me.id, words, taken, Store.now()) == 0)
                throw ApiError.bad("You can add " + PER_GUIDE + " photos to one guide. Take one down first.");
        }
        ctx.json(Map.of("id", id));
    }

    private Map<String, Object> mine(Context ctx, Store.Account me) {
        Map<String, Object> r = row(ctx.pathParam("rid"));
        if (r == null) throw ApiError.notFound();
        if (!me.id.equals(r.get("account"))) throw ApiError.forbidden("This result belongs to someone else.");
        app.visible((String) r.get("guide"), me.id);
        return r;
    }

    private Map<String, Object> row(String id) {
        List<Map<String, Object>> r = store.rows("SELECT id,guide,account,photo,hidden FROM result WHERE id=?", id);
        return r.isEmpty() ? null : r.get(0);
    }

    void delete(String id) throws java.io.IOException {
        store.update("DELETE FROM result WHERE id=?", id);
        Files.deleteIfExists(app.media.result(id));
    }

    /** The pictures of results that go with a guide or a person: asked before those are deleted. */
    List<String> goingWith(String column, String id) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> r : store.rows("SELECT id FROM result WHERE " + column + "=?", id)) out.add((String) r.get("id"));
        return out;
    }

    void deletePictures(List<String> ids) throws java.io.IOException {
        for (String id : ids) Files.deleteIfExists(app.media.result(id));
    }

    private List<Map<String, Object>> list(String where, String id, String viewer, int limit) {
        return store.rows("SELECT r.id AS id, r.guide AS guide, r.account AS account, r.shot AS shot, r.words AS words, r.taken AS taken, r.created AS created,"
                + " a.handle AS handle, a.name AS name, a.avatar AS avatar FROM result r JOIN account a ON a.id=r.account WHERE " + where + SHOWN + Store.UNBLOCKED
                + " ORDER BY r.created DESC, r.rowid DESC LIMIT " + limit, id, viewer == null ? "" : viewer, app.holdBefore());
    }

    private static Map<String, Object> describe(Map<String, Object> r, String viewer, String owner) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String k : new String[]{"id", "shot", "handle", "name", "avatar", "words", "taken", "created"}) m.put(k, r.get(k));
        m.put("photo", "/r/" + r.get("id") + ".jpg");
        boolean mine = r.get("account").equals(viewer);
        m.put("mine", mine);
        m.put("canDelete", mine || owner.equals(viewer));
        return m;
    }

    // ---- saves

    private void save(Context ctx, boolean on) {
        Store.Account me = app.account(ctx);
        String id = ctx.pathParam("id");
        if (!app.limits.allow("save:" + me.id, 300, App.DAY)) throw ApiError.tooMany();
        if (on) {
            Store.Guide g = app.visible(id, me.id);
            byte[] b = App.bytes(ctx, App.JSON_MAX, "The request is too big.");
            int trip = b.length > 0 && app.tree(b).path("trip").asBoolean(false) ? 1 : 0;
            store.update("INSERT INTO save_(account,guide,trip,created) VALUES(?,?,?,?) ON CONFLICT(account,guide) DO UPDATE SET trip=MAX(trip,excluded.trip)",
                    me.id, g.id, trip, Store.now());
            if (!store.said(g.owner, me.id, "save", g.id)) store.activity(g.owner, me.id, "save", g.id);       // once, however often it is pressed
        } else if (Text.ID.matcher(id).matches()) store.update("DELETE FROM save_ WHERE account=? AND guide=?", me.id, id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saves", store.count("SELECT COUNT(*) FROM save_ s JOIN guide g ON g.id=s.guide WHERE s.guide=? AND s.account<>g.owner", id));
        out.put("saved", on);
        ctx.json(out);
    }
}
