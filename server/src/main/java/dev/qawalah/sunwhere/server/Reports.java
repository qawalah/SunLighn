package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Reports (0.11: of guides, comments, results and people, in one list with their reasons) and what they do: three from people
 * who can be believed hide a guide, a comment or a result until the admin has looked; a person is only listed.
 */
final class Reports {
    private final App app;
    private final Store store;
    private final Config cfg;

    Reports(App app, Config cfg) {
        this.app = app;
        this.store = app.store;
        this.cfg = cfg;
    }

    void routes(Javalin web) {
        web.post("/api/report", ctx -> {
            JsonNode b = app.body(ctx);
            Store.Account me = app.account(ctx);
            report(ctx, me, b.path("kind").asText(""), b.path("id").asText(""), b.path("reason").asText(""));
            ctx.json(Map.of("ok", true));
        });
        web.post("/api/guides/{id}/report", ctx -> {        // the older way, into the same list
            report(ctx, app.account(ctx), "guide", ctx.pathParam("id"), app.bodyText(ctx, "reason"));
            ctx.status(204);
        });
    }

    private void report(Context ctx, Store.Account me, String kind, String id, String reason) throws IOException {
        String owner;
        switch (kind) {
            case "guide" -> owner = app.visible(id, me.id).owner;
            case "comment" -> {
                String[] c = store.comment(id);
                if (c == null) throw ApiError.notFound();
                app.visible(c[0], me.id);
                owner = c[1];
            }
            case "result" -> {
                List<Map<String, Object>> r = store.rows("SELECT guide, account FROM result WHERE id=? AND hidden=0", id);
                if (r.isEmpty()) throw ApiError.notFound();
                app.visible((String) r.get(0).get("guide"), me.id);
                owner = (String) r.get(0).get("account");
            }
            case "person" -> {
                Store.Account t = store.byHandle(id.startsWith("@") ? id.substring(1) : id);
                if (t == null || t.banned) throw ApiError.notFound();
                id = owner = t.id;
            }
            default -> throw ApiError.bad("kind is guide, comment, result or person.");
        }
        if (owner.equals(me.id)) throw ApiError.bad("You cannot report yourself.");
        reason = App.clip(reason.strip(), 300);
        if (reason.isEmpty()) throw ApiError.bad("Say what is wrong in a few words.");
        if (!app.limits.allow("vote:" + me.id, 200, App.DAY)) throw ApiError.tooMany();
        store.update("INSERT INTO flag(kind,target,account,reason,created,net) VALUES(?,?,?,?,?,?)"
                        + " ON CONFLICT(kind,target,account) DO UPDATE SET reason=excluded.reason, done=0",
                kind, id, me.id, reason, Store.now(), Text.hash("net " + app.net(ctx)).substring(0, 16));
        judge(kind, id);
    }

    /** Hides it when enough of its open reports can be believed and the admin has not kept it before. */
    private void judge(String kind, String id) throws IOException {
        if (kind.equals("person") || believed(kind, id) < cfg.reportsToHide
                || store.exists("SELECT 1 FROM cleared WHERE kind=? AND target=?", kind, id)) return;
        hide(kind, id, "reports", "");
    }

    /**
     * How many reports count: from accounts a week old with an email or a guide of their own, one for each network, so three
     * throwaway accounts cannot take a guide down. The others are in the admin's list all the same.
     */
    private int believed(String kind, String id) {
        long age = cfg.reportAgeSeconds;
        return store.count("SELECT COUNT(DISTINCT CASE f.net WHEN '' THEN f.account ELSE f.net END) FROM flag f JOIN account a ON a.id=f.account"
                + " WHERE f.kind=? AND f.target=? AND f.done=0 AND a.banned=0 AND (?=0 OR (a.created<=?"
                + " AND (a.email IS NOT NULL OR EXISTS(SELECT 1 FROM guide WHERE owner=a.id))))", kind, id, age, Store.now() - age);
    }

    /** Hides a guide, a comment or a result. {@code by}: "reports" (until looked at) or "admin". False when there is none. */
    boolean hide(String kind, String id, String by, String reason) throws IOException {
        if (by.equals("admin")) done(kind, id);
        if (!kind.equals("guide")) return store.update("UPDATE " + table(kind) + " SET hidden=1 WHERE id=?", id) > 0;
        if (store.update("UPDATE guide SET hidden=1, hidden_by=?, hidden_reason=? WHERE id=?", by, reason, id) == 0) return false;
        store.update("INSERT INTO moderation(guide_id,owner,reason,by,at,card) SELECT id,owner,?,?,?,? FROM guide WHERE id=?"
                        + " ON CONFLICT(guide_id) DO UPDATE SET reason=excluded.reason, by=excluded.by, at=excluded.at, card=excluded.card",
                reason, by, Store.now(), card(app.media.guide(id, "card.png")), id);
        app.changed();
        return true;
    }

    /** Shows it again. What was said about it is looked at; three new reports would hide it again. */
    boolean show(String kind, String id) {
        done(kind, id);
        if (!kind.equals("guide")) return store.update("UPDATE " + table(kind) + " SET hidden=0 WHERE id=?", id) > 0;
        store.update("DELETE FROM moderation WHERE guide_id=?", id);
        app.changed();
        return store.update("UPDATE guide SET hidden=0, hidden_by='', hidden_reason='' WHERE id=?", id) > 0;
    }

    /** The reports are wrong: they go, it shows, and reports never hide it by themselves again. */
    void clear(String kind, String id) {
        store.update("DELETE FROM flag WHERE kind=? AND target=?", kind, id);
        if (kind.equals("guide")) store.update("DELETE FROM web_report WHERE guide=?", id);
        store.update("INSERT OR IGNORE INTO cleared(kind,target) VALUES(?,?)", kind, id);
        if (!kind.equals("person")) show(kind, id);
    }

    /** What was said about it has been looked at; so have the reports from its web page (Pages, no account, never hide anything). */
    void done(String kind, String id) {
        store.update("UPDATE flag SET done=? WHERE kind=? AND target=? AND done=0", Store.now(), kind, id);
        if (kind.equals("guide")) store.update("UPDATE web_report SET done=? WHERE guide=? AND done=0", Store.now(), id);
    }

    /** Undo in the admin page: the reports just looked at are open again, and hide what they hid before. */
    void undone(String kind, String id) throws IOException {
        long just = Store.now() - 60;
        store.update("UPDATE flag SET done=0 WHERE kind=? AND target=? AND done>=?", kind, id, just);
        if (kind.equals("guide")) store.update("UPDATE web_report SET done=0 WHERE guide=? AND done>=?", id, just);
        judge(kind, id);
    }

    private static String table(String kind) {
        if (kind.equals("comment") || kind.equals("result")) return kind;
        throw ApiError.notFound();
    }

    /** What the owner is told about a guide of theirs that does not show. */
    static String why(Store.Guide g) {
        return g.hiddenBy.equals("reports") ? "Hidden after reports, until we have looked at it."
                : g.hiddenReason.isEmpty() ? "Taken down by SunWhere." : "Taken down by SunWhere: " + g.hiddenReason;
    }

    // ---- a guide taken down does not come back under the same id or with the same card

    void refuseId(String id) {
        if (store.exists("SELECT 1 FROM moderation WHERE guide_id=?", id)) throw ApiError.forbidden("This guide was taken down and cannot be published again.");
    }

    void refuseCard(String guide, byte[] png) {
        if (store.exists("SELECT 1 FROM moderation WHERE card=? AND guide_id<>?", digest(png), guide))
            throw ApiError.forbidden("This guide was taken down and cannot be published again.");
    }

    private static String card(Path p) throws IOException { return Files.isRegularFile(p) ? digest(Files.readAllBytes(p)) : ""; }

    private static String digest(byte[] b) { return Text.hash(java.util.Base64.getEncoder().encodeToString(b)); }
}
