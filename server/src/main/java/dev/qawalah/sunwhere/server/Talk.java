package dev.qawalah.sunwhere.server;

import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 0.8: comments on a guide, what happened to you (activity), and Explore (the newest public guides, for anyone). */
final class Talk {
    private final App app;
    private final Store store;
    static final int MAX_COMMENT = 500;

    Talk(App app) {
        this.app = app;
        this.store = app.store;
    }

    void routes(Javalin web) {
        web.get("/api/guides/{id}/comments", ctx -> {
            String viewer = app.viewer(ctx);
            Store.Guide g = app.visible(ctx.pathParam("id"), viewer);
            ctx.json(comments(g, viewer, ctx.queryParam("before")));
        });
        web.post("/api/guides/{id}/comments", this::comment);
        web.delete("/api/comments/{cid}", ctx -> {
            Store.Account me = app.account(ctx);
            String[] c = store.comment(ctx.pathParam("cid"));
            if (c == null) throw ApiError.notFound();
            Store.Guide g = store.guide(c[0]);
            boolean mine = c[1].equals(me.id), ownersGuide = g != null && g.owner.equals(me.id);
            if (!mine && !ownersGuide) throw ApiError.forbidden("Only its writer, or the guide's owner, can take a comment down.");
            store.deleteComment(ctx.pathParam("cid"));
            ctx.status(204);
        });
        web.get("/api/me/activity", ctx -> {
            Store.Account me = app.account(ctx);
            boolean all = "2".equals(ctx.queryParam("kinds"));      // 0.11: result, save and reply, for an app that knows them
            List<Map<String, Object>> items = new ArrayList<>();
            for (Map<String, Object> r : store.activityOf(me.id, all, app.holdBefore(), 60)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("kind", r.get("kind"));
                m.put("created", r.get("created"));
                m.put("seen", num(r.get("seen")) != 0);
                m.put("handle", r.get("handle"));
                m.put("name", r.get("name"));
                m.put("avatar", num(r.get("avatar")));
                if (r.get("guide") != null) {
                    m.put("guide", r.get("guide"));
                    m.put("title", r.get("title") == null ? "" : r.get("title"));
                }
                items.add(m);
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("unread", store.unread(me.id, all, app.holdBefore()));
            out.put("items", items);
            ctx.json(out);
        });
        web.post("/api/me/activity/seen", ctx -> {
            store.markSeen(app.account(ctx).id);
            ctx.status(204);
        });
        web.get("/api/explore", ctx -> {
            String viewer = app.viewer(ctx);
            ctx.json(app.describe(store.explore(viewer, app.holdBefore(), App.before(ctx), App.after(ctx), App.PAGE), viewer));   // 0.9: pages, ?before=
        });
    }

    private void comment(Context ctx) {
        Store.Account me = app.account(ctx);
        Store.Guide g = app.visible(ctx.pathParam("id"), me.id);
        com.fasterxml.jackson.databind.JsonNode b = app.body(ctx);
        String text = b.path("text").asText("").strip();
        if (text.isEmpty()) throw ApiError.bad("Write something first.");
        // measured and counted before the empty lines are taken out: that takes the square of the length
        if (text.length() > 4 * MAX_COMMENT) throw ApiError.bad("A comment is at most " + MAX_COMMENT + " characters.");
        if (!app.limits.allow("comment:" + me.id, 100, App.DAY)) throw ApiError.tooMany();
        text = text.replaceAll("\\s*\\n\\s*\\n\\s*\\n+", "\n\n");
        if (text.length() > MAX_COMMENT) throw ApiError.bad("A comment is at most " + MAX_COMMENT + " characters.");
        // 0.11: an answer to a comment of the same guide: its writer is told, and the guide's owner once, not twice
        String parent = b.path("parent").asText(null), writer = null;
        if (parent != null && !parent.isEmpty()) {
            String[] p = store.comment(parent);
            if (p == null || !p[0].equals(g.id) || store.blocked(me.id, p[1])) throw ApiError.bad("That comment is gone.");
            writer = p[1];
        } else parent = null;
        store.addComment(g.id, me.id, text, parent);
        if (writer != null) store.activity(writer, me.id, "reply", g.id);
        if (!g.owner.equals(writer)) store.activity(g.owner, me.id, "comment", g.id);
        ctx.status(201).json(comments(g, me.id, null));
    }

    private List<Map<String, Object>> comments(Store.Guide g, String viewer, String before) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : store.comments(g.id, viewer, before, 200)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("handle", r.get("handle"));
            m.put("name", r.get("name"));
            m.put("avatar", num(r.get("avatar")));
            m.put("text", r.get("text"));
            m.put("created", num(r.get("created")));
            if (r.get("parent") != null) m.put("parent", r.get("parent"));
            m.put("mine", num(r.get("mine")) != 0);
            m.put("canDelete", num(r.get("mine")) != 0 || g.owner.equals(viewer));
            out.add(m);
        }
        return out;
    }

    private static long num(Object o) { return o instanceof Number n ? n.longValue() : 0L; }
}
