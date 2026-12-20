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
            ctx.json(comments(g, viewer));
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
            List<Map<String, Object>> items = new ArrayList<>();
            for (Map<String, Object> r : store.activityOf(me.id, 60)) {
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
            out.put("unread", store.unread(me.id));
            out.put("items", items);
            ctx.json(out);
        });
        web.post("/api/me/activity/seen", ctx -> {
            store.markSeen(app.account(ctx).id);
            ctx.status(204);
        });
        web.get("/api/explore", ctx -> {
            String viewer = app.viewer(ctx);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Store.Guide g : store.explore(app.holdBefore(), App.before(ctx), App.after(ctx), App.PAGE)) {   // 0.9: pages, ?before=
                if (!app.canSee(g, viewer)) continue;
                out.add(app.describe(g, viewer));
            }
            ctx.json(out);
        });
    }

    private void comment(Context ctx) {
        Store.Account me = app.account(ctx);
        Store.Guide g = app.visible(ctx.pathParam("id"), me.id);
        String text = app.bodyText(ctx, "text").strip().replaceAll("\\s*\\n\\s*\\n\\s*\\n+", "\n\n");
        if (text.isEmpty()) throw ApiError.bad("Write something first.");
        if (text.length() > MAX_COMMENT) throw ApiError.bad("A comment is at most " + MAX_COMMENT + " characters.");
        if (!app.limits.allow("comment:" + me.id, 100, App.DAY)) throw ApiError.tooMany();
        store.addComment(g.id, me.id, text);
        store.activity(g.owner, me.id, "comment", g.id);
        ctx.status(201).json(comments(g, me.id));
    }

    private List<Map<String, Object>> comments(Store.Guide g, String viewer) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : store.comments(g.id, viewer, 200)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("handle", r.get("handle"));
            m.put("name", r.get("name"));
            m.put("avatar", num(r.get("avatar")));
            m.put("text", r.get("text"));
            m.put("created", num(r.get("created")));
            m.put("mine", num(r.get("mine")) != 0);
            m.put("canDelete", num(r.get("mine")) != 0 || g.owner.equals(viewer));
            out.add(m);
        }
        return out;
    }

    private static long num(Object o) { return o instanceof Number n ? n.longValue() : 0L; }
}
