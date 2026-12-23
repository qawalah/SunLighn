package dev.qawalah.sunwhere.server;

import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The owner's page (0.2 numbers; 0.11 a tool): what waits for a decision with the reasons people gave, guides, people,
 * comments, the numbers and the server's health. Every call needs the admin token; every action is written down.
 */
final class Admin {
    private final App app;
    private final Store store;
    private final Config cfg;
    private final long started = Store.now();
    private final String page;
    static final int ROWS = 50;

    Admin(App app, Config cfg) throws IOException {
        this.app = app;
        this.store = app.store;
        this.cfg = cfg;
        try (InputStream in = Admin.class.getResourceAsStream("/admin.html")) {
            page = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // ---- requests a day: counted here, kept in the database every five minutes and at a stop

    private String day = Claude.today();
    private long unkept;

    /** Fly's own check every half a minute is not a request. */
    synchronized void countRequest(String path) {
        if (path.equals("/healthz")) return;
        if (!day.equals(Claude.today())) keepCount();
        unkept++;
    }

    synchronized void keepCount() {
        if (unkept > 0) store.update("INSERT INTO daily(day,requests) VALUES(?,?) ON CONFLICT(day) DO UPDATE SET requests=requests+excluded.requests", day, unkept);
        unkept = 0;
        day = Claude.today();
    }

    // ---- the token

    private void allow(Context ctx) {
        String key = "admin:" + app.net(ctx), t = ctx.header("X-Admin-Token");
        if (app.limits.full(key, 10, App.HOUR)) throw ApiError.tooMany("Too many wrong tokens. Try again in an hour.");
        if (!cfg.adminToken.isEmpty() && t != null && java.security.MessageDigest.isEqual(Text.hash(t).getBytes(), Text.hash(cfg.adminToken).getBytes())) return;
        if (t != null && !t.isEmpty()) app.limits.allow(key, 10, App.HOUR);
        throw ApiError.forbidden("Not allowed.");
    }

    private void log(String action, String target, String note) {
        store.update("INSERT INTO admin_log(at,action,target,note) VALUES(?,?,?,?)", Store.now(), action, target, note);
    }

    // ---- routes

    private interface Call { Object run(Context ctx) throws Exception; }

    /** What a call gives back as JSON; null is a 204. */
    private io.javalin.http.Handler admin(Call c) {
        return ctx -> {
            allow(ctx);
            Object o = c.run(ctx);
            if (o == null) ctx.status(204);
            else ctx.header("Cache-Control", "no-store").json(o);
        };
    }

    void routes(Javalin web) {
        web.get("/admin", ctx -> {
            // Names and words here are other people's text: the page builds everything with textContent and, as a second lock,
            // its CSP lets only its own script run (a nonce per response), no inline handlers.
            byte[] n = new byte[16];
            new java.security.SecureRandom().nextBytes(n);
            String nonce = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(n);
            ctx.contentType("text/html; charset=utf-8").header("Cache-Control", "no-store")
                    .header("Content-Security-Policy", "default-src 'none'; script-src 'nonce-" + nonce + "'; style-src 'unsafe-inline'; font-src 'self'; "
                            + "img-src blob:; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'")
                    .header("X-Content-Type-Options", "nosniff").header("Referrer-Policy", "no-referrer").result(page.replace("%NONCE%", nonce));
        });
        web.get("/api/admin/stats", admin(ctx -> stats()));
        web.get("/api/admin/reports", admin(ctx -> toDo()));
        web.get("/api/admin/guides", admin(this::guides));
        web.get("/api/admin/people", admin(this::people));
        web.get("/api/admin/people/{handle}", admin(this::person));
        web.get("/api/admin/comments", admin(ctx -> comments("", List.of())));
        web.get("/api/admin/health", admin(ctx -> health()));
        web.get("/api/admin/guides/{id}/picture", ctx -> {
            allow(ctx);
            Store.Guide g = store.guide(ctx.pathParam("id"));
            if (g == null) throw ApiError.notFound();
            if (g.photoMask != 0) Media.send(ctx, app.media.photo(g.id, Integer.numberOfTrailingZeros(g.photoMask) + 1), "image/jpeg", false);
            else Media.send(ctx, app.media.guide(g.id, "card.png"), "image/png", false);
        });
        web.get("/api/admin/results/{id}/picture", ctx -> {
            allow(ctx);
            if (!Text.ID.matcher(ctx.pathParam("id")).matches()) throw ApiError.notFound();
            Media.send(ctx, app.media.result(ctx.pathParam("id")), "image/jpeg", false);
        });

        web.post("/api/admin/accounts/{handle}/ban", admin(ctx -> ban(ctx, true)));
        web.post("/api/admin/accounts/{handle}/unban", admin(ctx -> ban(ctx, false)));
        web.post("/api/admin/backup", admin(ctx -> {
            if (!app.backup.run()) throw new ApiError(500, "The backup failed.");
            log("backup", "database", "");
            return health();
        }));
        // {kind}: guides, comments, results (and people, whose reports can only be cleared)
        web.post("/api/admin/{kind}/{id}/hide", admin(ctx -> decide(ctx, "hide")));
        web.post("/api/admin/{kind}/{id}/unhide", admin(ctx -> decide(ctx, "show")));
        web.post("/api/admin/{kind}/{id}/clear-reports", admin(ctx -> decide(ctx, "clear")));
        web.delete("/api/admin/links/{id}", admin(ctx -> {   // 0.12
            String id = ctx.pathParam("id");
            if (!app.links.delete(id)) throw ApiError.notFound();
            log("delete", "link " + id, "");
            return null;
        }));
        web.delete("/api/admin/comments/{id}", admin(ctx -> decide(ctx, "comment", ctx.pathParam("id"), "hide")));
        web.delete("/api/admin/results/{id}", admin(ctx -> decide(ctx, "result", ctx.pathParam("id"), "hide")));
    }

    private Object ban(Context ctx, boolean on) throws IOException {
        Store.Account a = store.byHandle(ctx.pathParam("handle"));
        if (a == null) throw ApiError.notFound();
        store.setBanned(a.handle, on);
        if (on) app.reports.done("person", a.id);
        else app.reports.undone("person", a.id);
        app.changed();
        log(on ? "ban" : "unban", "@" + a.handle, "");
        return null;
    }

    private Object decide(Context ctx, String what) throws IOException {
        String kind = switch (ctx.pathParam("kind")) {
            case "guides" -> "guide";
            case "comments" -> "comment";
            case "results" -> "result";
            case "people" -> "person";
            default -> throw ApiError.notFound();
        };
        String id = ctx.pathParam("id");
        if (kind.equals("person")) {
            Store.Account a = store.byHandle(id);
            if (a == null || !what.equals("clear")) throw ApiError.notFound();
            app.reports.clear(kind, a.id);
            log("keep", "@" + a.handle, "");
            return null;
        }
        return decide(ctx, kind, id, what);
    }

    private Object decide(Context ctx, String kind, String id, String what) throws IOException {
        if (store.count("SELECT COUNT(*) FROM " + kind + " WHERE id=?", id) == 0) throw ApiError.notFound();       // kind is one of three words
        byte[] b = App.bytes(ctx, App.JSON_MAX, "The request is too big.");
        com.fasterxml.jackson.databind.JsonNode said = b.length == 0 ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : app.tree(b);
        String reason = App.clip(said.path("reason").asText("").strip(), 300);
        switch (what) {
            case "hide" -> app.reports.hide(kind, id, "admin", reason);
            case "show" -> {
                app.reports.show(kind, id);
                if (said.path("undo").asBoolean()) app.reports.undone(kind, id);
            }
            default -> app.reports.clear(kind, id);
        }
        log(what.equals("clear") ? "keep" : what, kind + " " + id, reason);
        return null;
    }

    // ---- to do: everything reported and not yet looked at, the most reports first

    private Map<String, Object> toDo() {
        Map<String, List<Map<String, Object>>> by = new LinkedHashMap<>();
        for (Map<String, Object> r : store.rows("SELECT f.kind AS kind, f.target AS target, f.reason AS reason, f.created AS created, a.handle AS handle, a.name AS name, a.created AS joined"
                + " FROM flag f JOIN account a ON a.id=f.account WHERE f.done=0 ORDER BY f.created DESC LIMIT 1000"))
            by.computeIfAbsent(r.remove("kind") + " " + r.remove("target"), k -> new ArrayList<>()).add(r);
        Map<String, Integer> signed = new java.util.HashMap<>();       // reports without an account come after, however many
        by.forEach((k, l) -> signed.put(k, l.size()));
        for (Map<String, Object> r : store.rows("SELECT guide AS target, reason, created, 1 AS web FROM web_report WHERE done=0 ORDER BY created DESC LIMIT 1000"))
            by.computeIfAbsent("guide " + r.remove("target"), k -> new ArrayList<>()).add(r);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> e : by.entrySet()) {
            String kind = e.getKey().substring(0, e.getKey().indexOf(' ')), id = e.getKey().substring(kind.length() + 1);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", kind);
            m.put("id", id);
            switch (kind) {
                case "guide" -> {
                    Store.Guide g = store.guide(id);
                    if (g == null) continue;
                    m.putAll(row(g));
                }
                case "person" -> {
                    Store.Account a = store.byId(id);
                    if (a == null || a.banned) continue;
                    m.put("author", a.handle);
                    m.put("name", a.name);
                    m.put("words", a.bio);
                }
                default -> {
                    List<Map<String, Object>> r = store.rows(kind.equals("comment")
                            ? "SELECT c.text AS words, c.hidden AS hidden, c.guide AS guide, g.title AS title, a.handle AS author FROM comment c JOIN account a ON a.id=c.account JOIN guide g ON g.id=c.guide WHERE c.id=?"
                            : "SELECT c.words AS words, c.hidden AS hidden, c.guide AS guide, g.title AS title, a.handle AS author, c.photo AS picture FROM result c JOIN account a ON a.id=c.account JOIN guide g ON g.id=c.guide WHERE c.id=?", id);
                    if (r.isEmpty()) continue;
                    m.putAll(r.get(0));
                    m.put("hidden", Store.num(m.get("hidden")) != 0);
                    m.put("picture", Store.num(m.get("picture")) != 0);
                }
            }
            m.put("reports", e.getValue());
            items.add(m);
        }
        items.sort(java.util.Comparator.comparingInt((Map<String, Object> m) -> -signed.getOrDefault(m.get("kind") + " " + m.get("id"), 0))
                .thenComparingInt(m -> -((List<?>) m.get("reports")).size()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("warnings", warnings());
        return out;
    }

    /** A guide as a row of the admin page. */
    private Map<String, Object> row(Store.Guide g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", g.id);
        m.put("title", g.title);
        m.put("city", g.city);
        m.put("words", g.summary);
        m.put("author", g.ownerHandle);
        m.put("level", g.level);
        m.put("hidden", g.hidden);
        m.put("hiddenBy", g.hiddenBy);
        m.put("picture", g.photoMask != 0 || Files.isRegularFile(app.media.guide(g.id, "card.png")));
        m.put("open", !g.hidden && !g.level.equals("friends") && !store.accountBanned(g.owner));
        m.put("updated", g.updated);
        return m;
    }

    private Map<String, Object> guides(Context ctx) {
        String q = People.like(App.clip(or(ctx.queryParam("q")).strip(), 60)), filter = or(ctx.queryParam("filter"));
        String where = switch (filter) {
            case "public", "link", "friends" -> "g.level='" + filter + "'";
            case "hidden" -> "g.hidden=1";
            case "new" -> "g.created>=" + (Store.now() - 7 * 86400L);
            default -> "1";
        };
        List<Store.Guide> gs = store.guides("SELECT " + Store.GUIDE_COLS + Store.GUIDE_FROM + "WHERE " + where
                + " AND (g.title LIKE ?1 ESCAPE '\\' OR g.city LIKE ?1 ESCAPE '\\' OR a.name LIKE ?1 ESCAPE '\\' OR a.handle LIKE ?1 ESCAPE '\\' OR g.id=?2)"
                + " AND (g.updated<?3 OR (g.updated=?3 AND g.id>?4)) ORDER BY g.updated DESC, g.id LIMIT " + (ROWS + 1), "%" + q + "%", q, App.before(ctx), App.after(ctx));
        boolean more = gs.size() > ROWS;
        if (more) gs = gs.subList(0, ROWS);
        return Map.of("items", rows(gs), "more", more);
    }

    private List<Map<String, Object>> rows(List<Store.Guide> gs) {
        store.fill(gs, null, app.holdBefore());
        List<Map<String, Object>> out = new ArrayList<>();
        for (Store.Guide g : gs) {
            Map<String, Object> m = row(g);
            m.put("likes", g.likeCounts[0]);
            m.put("comments", g.comments);
            m.put("reports", store.count("SELECT COUNT(*) FROM flag WHERE kind='guide' AND target=?", g.id));
            out.add(m);
        }
        return out;
    }

    private static final String PERSON = "SELECT a.id AS id, a.handle AS handle, a.name AS name, a.created AS joined, COALESCE(a.banned,0) AS banned,"
            + " a.email IS NOT NULL AS mail, (SELECT COUNT(*) FROM guide WHERE owner=a.id) AS guides, (SELECT COUNT(*) FROM follow WHERE followee=a.id) AS followers,"
            + " (SELECT COUNT(*) FROM flag f WHERE (f.kind='person' AND f.target=a.id) OR (f.kind='guide' AND f.target IN (SELECT id FROM guide WHERE owner=a.id))) AS reports FROM account a ";

    private Object people(Context ctx) {
        String q = People.like(App.clip(or(ctx.queryParam("q")).strip(), 60).replaceFirst("^@", ""));
        return store.rows(PERSON + "WHERE a.handle LIKE ?1 ESCAPE '\\' OR a.name LIKE ?1 ESCAPE '\\' OR a.email LIKE ?1 ESCAPE '\\' ORDER BY a.created DESC, a.handle LIMIT " + ROWS, "%" + q + "%");
    }

    private Object person(Context ctx) {
        List<Map<String, Object>> p = store.rows(PERSON + "WHERE a.handle=?", ctx.pathParam("handle"));
        if (p.isEmpty()) throw ApiError.notFound();
        Map<String, Object> m = p.get(0);
        String id = (String) m.remove("id");
        m.put("guideRows", rows(store.guides("SELECT " + Store.GUIDE_COLS + Store.GUIDE_FROM + "WHERE g.owner=? ORDER BY g.updated DESC LIMIT " + ROWS, id)));
        m.put("commentRows", comments("WHERE c.account=? ", List.of(id)));
        m.put("reportRows", store.rows("SELECT f.reason AS reason, f.created AS created, a.handle AS handle FROM flag f JOIN account a ON a.id=f.account"
                + " WHERE f.kind='person' AND f.target=? ORDER BY f.created DESC", id));
        return m;
    }

    private List<Map<String, Object>> comments(String where, List<Object> args) {
        List<Map<String, Object>> l = store.rows("SELECT c.id AS id, c.text AS words, c.created AS created, c.hidden AS hidden, a.handle AS author, c.guide AS guide, g.title AS title"
                + " FROM comment c JOIN account a ON a.id=c.account JOIN guide g ON g.id=c.guide " + where + "ORDER BY c.created DESC, c.rowid DESC LIMIT " + ROWS, args.toArray());
        for (Map<String, Object> m : l) m.put("hidden", Store.num(m.get("hidden")) != 0);
        return l;
    }

    private static String or(String s) { return s == null ? "" : s; }

    // ---- numbers

    Map<String, Object> stats() {
        keepCount();
        long week = Store.now() - 7L * 86400L;
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> acc = new LinkedHashMap<>();
        acc.put("total", store.count("SELECT COUNT(*) FROM account"));
        acc.put("new_7d", store.count("SELECT COUNT(*) FROM account WHERE created>=?", week));
        acc.put("active_7d", store.count("SELECT COUNT(DISTINCT account) FROM session WHERE last_seen>=?", week));
        acc.put("banned", store.count("SELECT COUNT(*) FROM account WHERE banned=1"));
        m.put("accounts", acc);
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("total", store.count("SELECT COUNT(*) FROM guide"));
        g.put("public", store.count("SELECT COUNT(*) FROM guide WHERE level='public'"));
        g.put("friends", store.count("SELECT COUNT(*) FROM guide WHERE level='friends'"));
        g.put("link", store.count("SELECT COUNT(*) FROM guide WHERE level='link'"));
        g.put("hidden", store.count("SELECT COUNT(*) FROM guide WHERE hidden=1"));
        m.put("guides", g);
        long[] media = media();
        m.put("photos", media[0]);
        m.put("storage_bytes", media[1]);
        m.put("db_bytes", dbBytes());
        m.put("likes", store.count("SELECT COUNT(*) FROM like_"));
        m.put("comments", store.count("SELECT COUNT(*) FROM comment WHERE hidden=0"));
        m.put("results", store.count("SELECT COUNT(*) FROM result WHERE photo>0 AND hidden=0"));
        m.put("saves", store.count("SELECT COUNT(*) FROM save_"));
        m.put("links", store.count("SELECT COUNT(*) FROM link"));
        m.put("follows", store.count("SELECT COUNT(*) FROM follow"));
        m.put("friendships", store.count("SELECT COUNT(*) FROM friend WHERE state='accepted'"));
        m.put("pending_requests", store.count("SELECT COUNT(*) FROM friend WHERE state='pending'"));
        m.put("blocks", store.count("SELECT COUNT(*) FROM block"));
        m.put("ratings", store.count("SELECT COUNT(*) FROM rating"));
        m.put("open_reports", store.count("SELECT (SELECT COUNT(*) FROM flag WHERE done=0)+(SELECT COUNT(*) FROM web_report WHERE done=0)"));
        List<Map<String, Object>> cities = new ArrayList<>();
        for (String[] c : store.topCities(10)) cities.add(Map.of("name", c[0], "guides", Integer.parseInt(c[1])));
        m.put("top_cities", cities);
        m.put("requests_today", store.count("SELECT requests FROM daily WHERE day=?", Claude.today()));
        m.put("claude", claude());
        m.put("days", days());
        return m;
    }

    private Map<String, Object> claude() {
        long[] c = app.claude.spent(Claude.today(), "all");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("set", !cfg.anthropicKey.isEmpty());
        m.put("calls", c[0]);
        m.put("calls_max", cfg.claudePerDay);
        m.put("usd", c[1] / 1e6);
        m.put("usd_max", cfg.claudeUsdPerDay);
        m.put("usd_30d", store.count("SELECT COALESCE(SUM(usd_micros),0)/10000 FROM claude_usage WHERE who='all' AND day>=?", LocalDate.now(ZoneOffset.UTC).minusDays(29).toString()) / 100.0);
        return m;
    }

    /** The last 30 days, oldest first: {day, accounts, guides, comments, requests}. */
    private List<Map<String, Object>> days() {
        LocalDate first = LocalDate.now(ZoneOffset.UTC).minusDays(29);
        long from = first.atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        Map<String, Map<String, Object>> counts = new LinkedHashMap<>();
        for (String t : new String[]{"account", "guide", "comment"}) {
            Map<String, Object> per = new HashMap<>();
            for (Map<String, Object> r : store.rows("SELECT date(created,'unixepoch') AS day, COUNT(*) AS n FROM " + t + " WHERE created>=? GROUP BY 1", from))
                per.put((String) r.get("day"), r.get("n"));
            counts.put(t + "s", per);
        }
        Map<String, Object> requests = new HashMap<>();
        for (Map<String, Object> r : store.rows("SELECT day, requests FROM daily WHERE day>=?", first.toString())) requests.put((String) r.get("day"), r.get("requests"));
        counts.put("requests", requests);
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            Map<String, Object> d = new LinkedHashMap<>();
            String key = first.plusDays(i).toString();
            d.put("day", key);
            counts.forEach((k, v) -> d.put(k, v.getOrDefault(key, 0)));
            out.add(d);
        }
        return out;
    }

    // ---- health

    private Map<String, Object> health() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", App.VERSION);
        m.put("started", started);
        m.put("public_url", String.valueOf(cfg.publicUrl));
        m.put("data_dir", cfg.dataDir.toString());
        m.put("volume", onOwnVolume());
        long[] disk = disk(), media = media();
        m.put("disk_free", disk[0]);
        m.put("disk_total", disk[1]);
        m.put("db_bytes", dbBytes());
        m.put("media_bytes", media[1]);
        long[] b = lastBackup();
        m.put("backup_at", b[0]);
        m.put("backup_bytes", b[1]);
        m.put("mail", app.mailWorks());
        m.put("claude", claude());
        m.put("errors", Errors.last());
        m.put("log", store.rows("SELECT at, action, target, note FROM admin_log ORDER BY id DESC LIMIT 50"));
        m.put("warnings", warnings());
        return m;
    }

    private List<String> warnings() {
        List<String> w = new ArrayList<>();
        if (!onOwnVolume()) w.add("The data is not on a volume of its own: it is lost when the machine is replaced.");
        long at = lastBackup()[0];
        if (at == 0 && Store.now() - started > 3600) w.add("There is no backup yet.");
        else if (at > 0 && Store.now() - at > 26 * 3600) w.add("The last backup is over a day old.");
        long[] disk = disk();
        if (disk[1] > 0 && disk[0] < disk[1] / 5) w.add("The disk is over 80% full.");
        if (!app.mailWorks()) w.add("Mail is not set up for other people's addresses: nobody can reset a forgotten password (RESEND_API_KEY, MAIL_FROM).");
        if (cfg.anthropicKey.isEmpty()) w.add("Claude is not set up (ANTHROPIC_API_KEY): the planner needs each person's own key.");
        else if (!app.claude.ready()) w.add("Today's Claude dollars are used up.");
        if (cfg.adminToken.length() < 24) w.add("The admin token is short: set one of 24 characters or more (ADMIN_TOKEN).");
        return w;
    }

    /** {when, bytes} of the newest copy, zeros when there is none. */
    private long[] lastBackup() {
        Path p = app.backup.newest();
        try {
            return p == null ? new long[2] : new long[]{Files.getLastModifiedTime(p).toMillis() / 1000, Files.size(p)};
        } catch (IOException e) {
            return new long[2];
        }
    }

    /** {free, whole} of the data's disk. */
    private long[] disk() {
        try {
            FileStore f = Files.getFileStore(cfg.dataDir);
            return new long[]{f.getUsableSpace(), f.getTotalSpace()};
        } catch (IOException e) {
            return new long[2];
        }
    }

    /** True when the data folder is on another disk than the root: on Fly that is the volume, so data outlives a restart. */
    private boolean onOwnVolume() {
        try {
            return !Files.getFileStore(cfg.dataDir).equals(Files.getFileStore(Path.of("/")));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private long[] media = {0, 0};
    private long mediaAt;

    /** {photo files, bytes of everything under media}, looked at again every ten minutes at most. */
    private synchronized long[] media() {
        if (mediaAt != 0 && Store.now() - mediaAt < 600) return media;
        long[] out = new long[2];
        try (Stream<Path> s = Files.walk(store.media)) {
            for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                out[1] += Files.size(p);
                if (p.getFileName().toString().startsWith("photo-")) out[0]++;
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            // a number that cannot be read is left as it was counted so far
        }
        mediaAt = Store.now();
        return media = out;
    }

    private long dbBytes() {
        long n = 0;
        for (String suffix : new String[]{"", "-wal", "-shm"}) {
            try {
                Path p = store.file.resolveSibling(store.file.getFileName() + suffix);
                if (Files.isRegularFile(p)) n += Files.size(p);
            } catch (IOException e) {
                // as above
            }
        }
        return n;
    }
}
