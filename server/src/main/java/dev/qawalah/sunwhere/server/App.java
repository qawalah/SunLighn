package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** The SunWhere server: accounts without email, guides (a shot or a trip shared), their photos and card, ratings,
 *  reports, and the web pages that open in the app. One process, one SQLite file, one folder of media. */
public final class App {
    private final Config cfg;
    final Store store;
    private final Pages pages;
    private final ObjectMapper json = new ObjectMapper();
    final RateLimit limits = new RateLimit();
    private final Mailer mailer;
    private final Javalin web;
    private final ScheduledExecutorService chores = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "chores");
        t.setDaemon(true);
        return t;
    });

    static final long HOUR = 3_600_000L, DAY = 86_400_000L;
    static final int PHOTO_MAX = 20, PHOTO_BYTES = 3_000_000, CARD_BYTES = 3_000_000, AVATAR_BYTES = 1_000_000;   // 0.6: a trip's photo per shot

    public App(Config cfg) throws SQLException, IOException {
        this.cfg = cfg;
        this.store = new Store(cfg.dataDir);
        this.pages = new Pages(cfg);
        this.mailer = new Mailer(cfg);
        Files.createDirectories(cfg.dataDir.resolve("media"));
        web = Javalin.create(c -> {
            c.showJavalinBanner = false;
            c.http.maxRequestSize = 4_000_000L;
        });
        routes();
        new People(this).routes(web);
        new Likes(this).routes(web);
        new Admin(this, cfg).routes(web);
    }

    public App start() {
        web.start(cfg.port);
        chores.scheduleAtFixedRate(limits::sweep, 1, 1, TimeUnit.HOURS);
        if (cfg.backups) chores.scheduleAtFixedRate(this::backup, 1, 24, TimeUnit.HOURS);
        return this;
    }

    public int port() { return web.port(); }

    public void stop() {
        chores.shutdownNow();
        web.stop();
    }

    private void backup() {
        try {
            Path dir = cfg.dataDir.resolve("backup");
            store.backupTo(dir.resolve("sunwhere-" + LocalDate.now() + ".db"));
            try (Stream<Path> s = Files.list(dir)) {
                List<Path> all = new ArrayList<>(s.filter(p -> p.getFileName().toString().startsWith("sunwhere-")).sorted().toList());
                while (all.size() > 7) Files.deleteIfExists(all.remove(0));
            }
        } catch (Exception e) {
            System.err.println("backup failed: " + e);
        }
    }

    // ------------------------------------------------------------------ routes

    private void routes() {
        web.before(ctx -> Admin.countRequest());
        web.exception(ApiError.class, (e, ctx) -> {
            ctx.status(e.status);
            if (ctx.path().startsWith("/api/")) ctx.json(Map.of("error", e.getMessage()));
            else ctx.contentType("text/html; charset=utf-8").result(e.status == 404 ? pages.notFound() : e.getMessage());
        });
        web.exception(io.javalin.http.HttpResponseException.class, (e, ctx) -> {
            ctx.status(e.getStatus());
            if (ctx.path().startsWith("/api/")) ctx.json(Map.of("error", e.getMessage()));
        });
        web.exception(Exception.class, (e, ctx) -> {
            System.err.println("error on " + ctx.method() + " " + ctx.path() + ": " + e);
            ctx.status(500).json(Map.of("error", "Something went wrong on the server."));
        });

        web.get("/healthz", ctx -> ctx.result("ok"));
        // Server 0.4: Claude for the app, with the owner's key kept here (Claude.java)
        Claude claude = new Claude(cfg, limits, json);
        web.post("/api/claude/v1/messages", ctx -> claude.messages(ctx, viewer(ctx), ip(ctx)));
        web.get("/robots.txt", ctx -> ctx.contentType("text/plain").result("User-agent: *\nAllow: /\nSitemap: " + cfg.publicUrl + "/sitemap.xml\n"));
        web.get("/sitemap.xml", this::sitemap);

        // The page a shared shot's link opens (5.3.1): it hands the code after the # to the app; the code never reaches the server.
        web.get("/s/", this::openPage);
        web.get("/s", this::openPage);
        // The web map (server 0.8): plan a shot in the browser, with the published guides pinned on it.
        web.get("/map", ctx -> mapFile(ctx, "index.html"));
        web.get("/map/", ctx -> ctx.redirect("/map"));
        web.get("/map/{file}", ctx -> mapFile(ctx, ctx.pathParam("file")));
        web.get("/map/fonts/{file}", ctx -> mapFile(ctx, "fonts/" + ctx.pathParam("file")));
        web.get("/api/map/guides", this::mapGuides);
        web.get("/", ctx -> html(ctx, pages.home(store.cities(holdBefore()))));
        web.get("/c/{slug}", ctx -> {
            String slug = ctx.pathParam("slug");
            List<Store.Guide> gs = store.listed(slug, holdBefore(), 300);
            if (gs.isEmpty()) throw ApiError.notFound();
            html(ctx, pages.city(slug, gs.get(0).city, gs));
        });
        web.get("/u/{handle}", ctx -> {
            Store.Account a = store.byHandle(ctx.pathParam("handle"));
            if (a == null || a.banned) throw ApiError.notFound();
            html(ctx, pages.profile(a, store.stats(a.id), store.publicOf(a.id, holdBefore())));
        });
        web.get("/g/{id}", ctx -> {
            Store.Guide g = visible(ctx.pathParam("id"), null);
            html(ctx, pages.guide(g, Files.isRegularFile(media(g.id, "card.png")), photoCount(g.id), store.likeCounts(g.id)[0]));
        });
        web.get("/g/{id}/card.png", ctx -> serve(ctx, visible(ctx.pathParam("id"), null).id, "card.png", "image/png"));
        web.get("/g/{id}/photo/{file}", ctx -> {
            String f = ctx.pathParam("file");
            if (!f.matches("([1-9]|1[0-9]|20)\\.jpg")) throw ApiError.notFound();
            Store.Guide g = visible(ctx);                     // 0.6: a friends-only guide's photos for its friends (the app sends its token)
            serve(ctx, g.id, "photo-" + f.substring(0, f.indexOf('.')) + ".jpg", "image/jpeg");
            if (!"public".equals(g.level) && !"link".equals(g.level)) ctx.header("Cache-Control", "private, max-age=86400");
        });

        web.post("/api/accounts", this::createAccount);
        web.post("/api/accounts/recover", this::recover);
        web.post("/api/accounts/forgot", this::forgot);
        web.post("/api/accounts/reset", this::reset);
        web.put("/api/me/email", ctx -> {
            Store.Account a = account(ctx);
            String e = cleanEmail(body(ctx).path("email").asText(""), true);
            if (!store.setEmail(a.id, e.isEmpty() ? null : e)) throw new ApiError(409, "That email is used by another account.");
            ctx.json(Map.of("email", e));
        });
        web.get("/api/me", ctx -> {
            Store.Account a = account(ctx);
            Map<String, Object> m = me(a);
            String e = store.emailOf(a.id);
            m.put("email", e == null ? "" : e);
            ctx.json(m);
        });
        web.get("/api/me/guides", ctx -> {
            Store.Account a = account(ctx);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Store.Guide g : store.mine(a.id)) out.add(describe(g, a.id));
            ctx.json(out);
        });
        web.put("/api/me/profile", ctx -> {
            Store.Account a = account(ctx);
            JsonNode b = body(ctx);
            String handle = b.has("handle") ? b.path("handle").asText("").trim().toLowerCase(java.util.Locale.ROOT) : null;
            String name = b.has("name") ? b.path("name").asText("").trim() : null;
            String bio = b.has("bio") ? b.path("bio").asText("").trim() : null;
            if (name != null && !Text.NAME.matcher(name).matches())
                throw ApiError.bad("A name is 2 to 30 letters, digits, spaces, dots, dashes or underscores.");
            if (bio != null && bio.length() > 160) throw ApiError.bad("A bio is at most 160 characters.");
            store.setProfile(a, handle, name, bio);
            ctx.json(me(store.byToken(token(ctx))));
        });
        // 0.3 (owner, 2026-11-28: "cameras can be saved in user profile"): the cameras the AI planner plans for.
        // Private: only the account itself reads them; never on a page.
        web.get("/api/me/cameras", ctx -> ctx.contentType("application/json").result(store.cameras(account(ctx))));
        web.put("/api/me/cameras", ctx -> {
            Store.Account a = account(ctx);
            JsonNode b = body(ctx);
            JsonNode list = b.isArray() ? b : b.path("cameras");
            if (!list.isArray() || list.size() > 12) throw ApiError.bad("Cameras are a list of at most 12.");
            String text = list.toString();
            if (text.length() > 8000) throw ApiError.bad("The cameras are too long.");
            store.setCameras(a, text);
            ctx.contentType("application/json").result(text);
        });
        // 0.5 (owner, 2026-12-08: "Does my shots save to my account?" "Do it"): the saved shots and trips, one document
        // {lines, trips, gone} that each phone merges with its own and puts back. Private, like the cameras.
        web.get("/api/me/saved", ctx -> ctx.contentType("application/json").result(store.saved(account(ctx))));
        web.put("/api/me/saved", ctx -> {
            Store.Account a = account(ctx);
            if (!limits.allow("saved:" + a.id, 1000, DAY)) throw ApiError.tooMany();
            JsonNode b = body(ctx);
            if (!b.isObject() || !b.path("lines").isArray() || !b.path("trips").isArray())
                throw ApiError.bad("Saved is {lines, trips, gone}.");
            if (b.path("lines").size() > 5000 || b.path("trips").size() > 500) throw ApiError.bad("Too many shots or trips.");
            String text = b.toString();
            if (text.length() > 3_000_000) throw ApiError.bad("Your saved shots are too big to keep online.");
            store.setSaved(a, text);
            ctx.contentType("application/json").result(text);
        });
        // 0.6 (owner, 2026-12-08: "I should be able to add an avatar"): a square JPEG, public on the person's page
        web.put("/api/me/avatar", ctx -> {
            Store.Account a = account(ctx);
            writeLimit(a);
            byte[] b = ctx.bodyAsBytes();
            if (b.length > AVATAR_BYTES || !isJpeg(b)) throw ApiError.bad("An avatar must be a JPEG of at most 1 MB.");
            write(avatarFile(a.id), b);
            long now = Store.now();
            store.setAvatar(a.id, now);
            ctx.json(Map.of("avatar", now));
        });
        web.delete("/api/me/avatar", ctx -> {
            Store.Account a = account(ctx);
            Files.deleteIfExists(avatarFile(a.id));
            store.setAvatar(a.id, 0);
            ctx.status(204);
        });
        web.get("/u/{handle}/avatar.jpg", ctx -> {
            Store.Account a = store.byHandle(ctx.pathParam("handle"));
            if (a == null || a.banned || a.avatar == 0) throw ApiError.notFound();
            Path p = avatarFile(a.id);
            if (!Files.isRegularFile(p)) throw ApiError.notFound();
            ctx.contentType("image/jpeg").header("Cache-Control", "public, max-age=86400").result(Files.readAllBytes(p));
        });
        web.delete("/api/me", ctx -> {
            Store.Account a = account(ctx);
            Files.deleteIfExists(avatarFile(a.id));
            for (String gid : store.deleteAccount(a.id)) deleteMedia(gid);
            ctx.status(204);
        });

        web.get("/api/cities", ctx -> {
            List<Map<String, Object>> out = new ArrayList<>();
            for (String[] c : store.cities(holdBefore())) out.add(Map.of("slug", c[0], "name", c[1], "guides", Integer.parseInt(c[2])));
            ctx.json(out);
        });
        web.get("/api/cities/{slug}/guides", ctx -> {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Store.Guide g : store.listed(ctx.pathParam("slug"), holdBefore(), 300)) out.add(describe(g, viewer(ctx)));
            ctx.json(out);
        });
        web.get("/api/guides/{id}", ctx -> ctx.json(describe(visible(ctx), viewer(ctx))));
        web.put("/api/guides/{id}", this::putGuide);
        web.delete("/api/guides/{id}", ctx -> {
            Store.Account a = account(ctx);
            owned(ctx, a);
            store.deleteGuide(ctx.pathParam("id"));
            deleteMedia(ctx.pathParam("id"));
            ctx.status(204);
        });
        web.put("/api/guides/{id}/card", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = owned(ctx, a);
            writeLimit(a);
            byte[] b = ctx.bodyAsBytes();
            if (b.length > CARD_BYTES || !isPng(b)) throw ApiError.bad("The card must be a PNG of at most 3 MB.");
            write(media(g.id, "card.png"), b);
            touch(g);
            ctx.status(204);
        });
        web.put("/api/guides/{id}/photos/{n}", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = owned(ctx, a);
            writeLimit(a);
            int n = photoNo(ctx);
            byte[] b = ctx.bodyAsBytes();
            if (b.length > PHOTO_BYTES || !isJpeg(b)) throw ApiError.bad("A photo must be a JPEG of at most 3 MB.");
            write(media(g.id, "photo-" + n + ".jpg"), b);
            touch(g);
            ctx.status(204);
        });
        web.delete("/api/guides/{id}/photos/{n}", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = owned(ctx, a);
            Files.deleteIfExists(media(g.id, "photo-" + photoNo(ctx) + ".jpg"));
            touch(g);
            ctx.status(204);
        });

        web.post("/api/guides/{id}/rating", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = visible(ctx.pathParam("id"), a.id);
            if (g.owner.equals(a.id)) throw ApiError.forbidden("You cannot rate your own guide.");
            if (!limits.allow("vote:" + a.id, 200, DAY)) throw ApiError.tooMany();
            int stars = body(ctx).path("stars").asInt(0);
            if (stars < 1 || stars > 5) throw ApiError.bad("stars is 1 to 5.");
            store.rate(g.id, a.id, stars);
            ctx.json(describe(store.guide(g.id), a.id));
        });
        web.post("/api/guides/{id}/report", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = visible(ctx.pathParam("id"), a.id);
            if (!limits.allow("vote:" + a.id, 200, DAY)) throw ApiError.tooMany();
            String reason = clip(body(ctx).path("reason").asText(""), 300);
            if (reason.isBlank()) throw ApiError.bad("Say what is wrong in a few words.");
            if (store.report(g.id, a.id, reason) >= cfg.reportsToHide) store.setHidden(g.id, true);
            ctx.status(204);
        });

        web.post("/api/admin/guides/{id}/hide", ctx -> admin(ctx, true));
        web.post("/api/admin/guides/{id}/unhide", ctx -> admin(ctx, false));
    }

    // ------------------------------------------------------------------ accounts

    private void createAccount(Context ctx) {
        if (!limits.allow("new:" + ip(ctx), 5, HOUR)) throw ApiError.tooMany();
        JsonNode b = body(ctx);
        String name = b.path("name").asText("").trim();
        if (!Text.NAME.matcher(name).matches())
            throw ApiError.bad("A name is 2 to 30 letters, digits, spaces, dots, dashes or underscores.");
        String handle = null;
        if (b.has("handle")) {
            handle = b.path("handle").asText("").trim().toLowerCase(java.util.Locale.ROOT);
            if (!Text.validHandle(handle)) throw ApiError.bad("A handle is 3 to 20 lowercase letters, digits or underscores, and not a reserved word.");
            if (store.byHandle(handle) != null) throw new ApiError(409, "That handle is taken. Choose another.");
        }
        // 5.5: the person chooses a password; an older app sends none and is given a recovery code as before
        String password = b.path("password").asText("");
        boolean chosen = b.has("password");
        if (chosen && (password.length() < 8 || password.length() > 100))
            throw ApiError.bad("A password is 8 to 100 characters.");
        String email = cleanEmail(b.path("email").asText(""), true);
        String token = Text.token(), recovery = chosen ? password : Text.recoveryCode();
        Store.Account a = store.createAccount(name, token, chosen ? recovery : Text.normaliseRecovery(recovery), handle);
        if (a == null) throw new ApiError(409, "That name or handle is taken. Choose another.");
        if (!email.isEmpty() && !store.setEmail(a.id, email)) store.setEmail(a.id, null);   // taken: the account is made without it
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", a.id);
        out.put("name", a.name);
        out.put("handle", a.handle);
        out.put("token", token);
        if (!chosen) out.put("recovery", recovery);
        ctx.status(201).json(out);
    }

    private static final java.util.regex.Pattern EMAIL = java.util.regex.Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,200}\\.[^@\\s.]{2,}$");

    /** The email in lower case; "" when empty and {@code mayBeEmpty}; 400 when it is not an address. */
    private static String cleanEmail(String e, boolean mayBeEmpty) {
        e = e == null ? "" : e.trim().toLowerCase(java.util.Locale.ROOT);
        if (e.isEmpty() && mayBeEmpty) return "";
        if (e.length() > 254 || !EMAIL.matcher(e).matches()) throw ApiError.bad("That is not an email address.");
        return e;
    }

    /** Sends a six-digit code to the account's email. Always says "sent", so it cannot be used to find who has an account. */
    private void forgot(Context ctx) {
        if (!limits.allow("forgot:" + ip(ctx), 8, HOUR)) throw ApiError.tooMany();
        if (!mailer.ready()) throw new ApiError(503, "Password reset by email is not set up on this server.");
        String email = cleanEmail(body(ctx).path("email").asText(""), false);
        if (!limits.allow("forgot-to:" + email, 3, HOUR)) throw ApiError.tooMany();
        String code = String.format("%06d", new java.security.SecureRandom().nextInt(1_000_000));
        if (store.startReset(email, code))
            mailer.send(email, "Your SunWhere password code", "Your code is " + code + "\n\nIt works for 30 minutes. "
                    + "If you did not ask for it, ignore this mail: your password is unchanged.");
        ctx.json(Map.of("sent", true));
    }

    private void reset(Context ctx) {
        if (!limits.allow("reset:" + ip(ctx), 20, HOUR)) throw ApiError.tooMany();
        JsonNode b = body(ctx);
        String password = b.path("password").asText("");
        if (password.length() < 8 || password.length() > 100) throw ApiError.bad("A password is 8 to 100 characters.");
        String token = Text.token();
        Store.Account a = store.finishReset(cleanEmail(b.path("email").asText(""), false), b.path("code").asText("").trim(), password, token);
        if (a == null) throw new ApiError(403, "That code is wrong or has run out. Ask for a new one.");
        ctx.json(Map.of("id", a.id, "name", a.name, "handle", a.handle, "token", token));
    }

    private void recover(Context ctx) {
        if (!limits.allow("rec:" + ip(ctx), 10, HOUR)) throw ApiError.tooMany();
        JsonNode b = body(ctx);
        String token = Text.token();
        Store.Account a = store.recover(b.path("name").asText("").trim(), b.has("password") ? b.path("password").asText("") : b.path("recovery").asText("").trim(), token);
        if (a == null) throw new ApiError(403, "The name and the password do not match.");
        ctx.json(Map.of("id", a.id, "name", a.name, "handle", a.handle, "token", token));
    }

    Store.Account account(Context ctx) {
        Store.Account a = store.byToken(token(ctx));
        if (a == null || a.banned) throw ApiError.unauthorized();
        return a;
    }

    private static String token(Context ctx) {
        String h = ctx.header("Authorization");
        if (h == null || !h.startsWith("Bearer ") || h.length() < 20) throw ApiError.unauthorized();
        return h.substring(7).trim();
    }

    private static Map<String, Object> me(Store.Account a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.id);
        m.put("name", a.name);
        m.put("handle", a.handle);
        m.put("bio", a.bio);
        m.put("avatar", a.avatar);
        return m;
    }

    // ------------------------------------------------------------------ guides

    private void putGuide(Context ctx) {
        Store.Account a = account(ctx);
        String id = ctx.pathParam("id");
        if (!Text.ID.matcher(id).matches()) throw ApiError.bad("The guide's id is 8 to 40 letters, digits, - or _.");
        writeLimit(a);
        Store.Guide old = store.guide(id);
        if (old != null && !old.owner.equals(a.id)) throw ApiError.forbidden("This guide belongs to someone else.");
        JsonNode b = body(ctx);
        Store.Guide g = new Store.Guide();
        g.id = id;
        g.owner = a.id;
        g.title = need(b, "title", 100);
        g.city = need(b, "city", 80);
        g.citySlug = Text.slug(g.city);
        g.country = clip(b.path("country").asText(""), 60).trim();
        g.summary = clip(b.path("summary").asText(""), 600).trim();
        g.month = b.path("month").asInt(0);
        g.year = b.path("year").asInt(0);
        if (g.month < 1 || g.month > 12) throw ApiError.bad("month is 1 to 12.");
        if (g.year < 2000 || g.year > 2100) throw ApiError.bad("year is not right.");
        String level = b.has("level") ? b.path("level").asText("") : b.path("listed").asBoolean(false) ? "public" : "link";
        if (!level.equals("link") && !level.equals("public") && !level.equals("friends"))
            throw ApiError.bad("level is link, public or friends.");
        g.level = level;
        g.listed = "public".equals(level);
        JsonNode shots = b.path("shots");
        if (!shots.isArray() || shots.isEmpty() || shots.size() > 20) throw ApiError.bad("A guide has 1 to 20 shots.");
        ArrayNode clean = json.createArrayNode();
        for (JsonNode s : shots) {
            String code = s.path("code").asText("");
            if (!Text.CODE.matcher(code).matches()) throw ApiError.bad("A shot's code is not right.");
            ObjectNode o = clean.addObject().put("name", clip(s.path("name").asText("Shot"), 100)).put("code", code);
            int photo = s.path("photo").asInt(0);           // 0.6: the guide's photo that is this shot's own (1 to 20)
            if (photo >= 1 && photo <= PHOTO_MAX) o.put("photo", photo);
            String about = clip(s.path("about").asText("").trim(), 400);   // 0.7: the picture the shot is, in words
            if (!about.isEmpty()) o.put("about", about);
        }
        g.shotsJson = clean.toString();
        g.created = old != null ? old.created : Store.now();
        g.updated = Store.now();
        store.saveGuide(g);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", g.id);
        out.put("url", cfg.publicUrl + "/g/" + g.id);
        ctx.status(old == null ? 201 : 200).json(out);
    }

    private Store.Guide owned(Context ctx, Store.Account a) {
        Store.Guide g = store.guide(ctx.pathParam("id"));
        if (g == null) throw ApiError.notFound();
        if (!g.owner.equals(a.id)) throw ApiError.forbidden("This guide belongs to someone else.");
        return g;
    }

    /** The guide if this viewer may see it (a viewer id or null for anyone), else 404. */
    Store.Guide visible(String id, String viewer) {
        Store.Guide g = Text.ID.matcher(id).matches() ? store.guide(id) : null;
        if (g == null || !canSee(g, viewer)) throw ApiError.notFound();
        return g;
    }

    private Store.Guide visible(Context ctx) { return visible(ctx.pathParam("id"), viewer(ctx)); }

    /** Hidden guides are for nobody; friends-level ones for the owner and (task 3) the owner's friends. */
    boolean canSee(Store.Guide g, String viewer) {
        if (g.hidden) return false;
        if (store.accountBanned(g.owner)) return false;
        if (viewer != null && viewer.equals(g.owner)) return true;
        switch (g.level) {
            case "friends": return viewer != null && store.areFriends(viewer, g.owner) && !store.blocked(viewer, g.owner);
            default: return viewer == null || !store.blocked(viewer, g.owner);
        }
    }

    /** The signed-in account's id when a valid token came with the request, else null (never an error). */
    String viewer(Context ctx) {
        String h = ctx.header("Authorization");
        if (h == null || !h.startsWith("Bearer ") || h.length() < 20) return null;
        Store.Account a = store.byToken(h.substring(7).trim());
        return a == null || a.banned ? null : a.id;
    }

    private void touch(Store.Guide g) {
        g.updated = Store.now();
        store.saveGuide(g);
    }

    boolean hasPhoto(String guide, int n) { return Files.isRegularFile(media(guide, "photo-" + n + ".jpg")); }

    Map<String, Object> describe(Store.Guide g, String viewer) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", g.id);
        m.put("title", g.title);
        m.put("city", g.city);
        m.put("citySlug", g.citySlug);
        m.put("country", g.country);
        m.put("month", g.month);
        m.put("year", g.year);
        m.put("summary", g.summary);
        m.put("author", g.ownerName);
        m.put("authorHandle", g.ownerHandle);
        m.put("authorAvatar", g.ownerAvatar);
        m.put("listed", g.listed);
        m.put("level", g.level);
        m.put("rating", Math.round(g.avg * 10) / 10.0);
        m.put("votes", g.votes);
        m.put("photos", photoCount(g.id));
        m.put("hasCard", Files.isRegularFile(media(g.id, "card.png")));
        m.put("updated", g.updated);
        int[] lc = store.likeCounts(g.id);
        boolean[] lb = store.likedBy(g.id, viewer);
        m.put("likes", lc[0]);
        m.put("photoLikes", new int[]{lc[1], lc[2], lc[3]});
        m.put("liked", lb[0]);
        m.put("photoLiked", new boolean[]{lb[1], lb[2], lb[3]});
        m.put("url", cfg.publicUrl + "/g/" + g.id);
        try {
            m.put("shots", json.readTree(g.shotsJson));
        } catch (IOException e) {
            m.put("shots", List.of());
        }
        return m;
    }

    void requireAdmin(Context ctx) {
        String t = ctx.header("X-Admin-Token");
        if (cfg.adminToken.isEmpty() || t == null || !java.security.MessageDigest.isEqual(t.getBytes(), cfg.adminToken.getBytes()))
            throw ApiError.forbidden("Not allowed.");
    }

    private void admin(Context ctx, boolean hide) {
        requireAdmin(ctx);
        if (store.setHidden(ctx.pathParam("id"), hide) == 0) throw ApiError.notFound();
        ctx.status(204);
    }

    // ------------------------------------------------------------------ pages and media

    private void sitemap(Context ctx) {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">");
        b.append("<url><loc>").append(cfg.publicUrl).append("/</loc></url>");
        for (String[] c : store.cities(holdBefore()))
            b.append("<url><loc>").append(Text.esc(cfg.publicUrl + "/c/" + Text.url(c[0]))).append("</loc></url>");
        for (Store.Guide g : store.listed(null, holdBefore(), 5000))
            b.append("<url><loc>").append(cfg.publicUrl).append("/g/").append(g.id).append("</loc></url>");
        ctx.contentType("application/xml").result(b.append("</urlset>").toString());
    }

    private void openPage(Context ctx) throws IOException {
        try (java.io.InputStream in = App.class.getResourceAsStream("/open.html")) {
            if (in == null) throw ApiError.notFound();
            ctx.contentType("text/html; charset=utf-8").header("Cache-Control", "public, max-age=300").result(in.readAllBytes());
        }
    }

    private static final java.util.regex.Pattern MAP_FILE = java.util.regex.Pattern.compile("(fonts/)?[A-Za-z0-9-]+\\.(html|js|css|woff2|svg|png|txt)");

    private void mapFile(Context ctx, String file) throws IOException {
        if (!MAP_FILE.matcher(file).matches()) throw ApiError.notFound();
        try (java.io.InputStream in = App.class.getResourceAsStream("/map/" + file)) {
            if (in == null) throw ApiError.notFound();
            String ext = file.substring(file.lastIndexOf('.') + 1);
            String type = switch (ext) {
                case "html" -> "text/html; charset=utf-8";
                case "js" -> "text/javascript; charset=utf-8";
                case "css" -> "text/css; charset=utf-8";
                case "woff2" -> "font/woff2";
                case "svg" -> "image/svg+xml";
                case "png" -> "image/png";
                default -> "text/plain; charset=utf-8";
            };
            boolean page = ext.equals("html");
            ctx.contentType(type).header("Cache-Control", page ? "public, max-age=300" : ext.equals("woff2") ? "public, max-age=2592000" : "public, max-age=3600")
                    .result(in.readAllBytes());
        }
    }

    /** Every public guide's shots with a place, for the web map's pins: the shot's code read here (ShotCode). */
    private void mapGuides(Context ctx) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Store.Guide g : store.listed(null, holdBefore(), 500)) {
            List<Map<String, Object>> shots = new ArrayList<>();
            try {
                for (JsonNode s : json.readTree(g.shotsJson)) {
                    ShotCode.Shot c = ShotCode.read(s.path("code").asText(""));
                    if (c == null) continue;
                    Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("name", s.path("name").asText("Shot"));
                    m.put("code", s.path("code").asText());
                    m.put("you", new double[]{c.youLat(), c.youLon()});
                    m.put("sub", new double[]{c.subLat(), c.subLon()});
                    m.put("t", c.timeMs());
                    m.put("moon", c.moon());
                    m.put("behindYou", c.mode() == 1);
                    m.put("subject", c.subject());
                    m.put("height", c.height());
                    if (s.has("about")) m.put("about", s.path("about").asText());
                    if (s.has("photo")) m.put("photo", s.path("photo").asInt());
                    shots.add(m);
                }
            } catch (IOException e) {
                continue;
            }
            if (shots.isEmpty()) continue;
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", g.id);
            m.put("title", g.title);
            m.put("city", g.city);
            m.put("country", g.country);
            m.put("month", g.month);
            m.put("year", g.year);
            m.put("summary", g.summary);
            m.put("author", g.ownerName);
            m.put("authorHandle", g.ownerHandle);
            m.put("likes", store.likeCounts(g.id)[0]);
            m.put("hasCard", Files.isRegularFile(media(g.id, "card.png")));
            m.put("photos", photoCount(g.id));
            m.put("url", cfg.publicUrl + "/g/" + g.id);
            m.put("shots", shots);
            out.add(m);
        }
        ctx.header("Cache-Control", "public, max-age=120").json(out);
    }

    private static void html(Context ctx, String page) {
        ctx.contentType("text/html; charset=utf-8").header("Cache-Control", "public, max-age=60").result(page);
    }

    private void serve(Context ctx, String guide, String name, String type) throws IOException {
        Path p = media(guide, name);
        if (!Files.isRegularFile(p)) throw ApiError.notFound();
        ctx.contentType(type).header("Cache-Control", "public, max-age=86400").result(Files.readAllBytes(p));
    }

    private Path avatarFile(String account) { return cfg.dataDir.resolve("media").resolve("avatars").resolve(account + ".jpg"); }

    private Path media(String guide, String name) { return cfg.dataDir.resolve("media").resolve(guide).resolve(name); }

    private int photoCount(String guide) {
        int n = 0;
        for (int i = 1; i <= PHOTO_MAX; i++) if (Files.isRegularFile(media(guide, "photo-" + i + ".jpg"))) n++;
        return n;
    }

    private void deleteMedia(String guide) throws IOException {
        Path d = cfg.dataDir.resolve("media").resolve(guide);
        if (!Files.isDirectory(d)) return;
        try (Stream<Path> s = Files.list(d)) {
            for (Path p : s.toList()) Files.deleteIfExists(p);
        }
        Files.deleteIfExists(d);
    }

    private static void write(Path p, byte[] b) throws IOException {
        Files.createDirectories(p.getParent());
        Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
        Files.write(tmp, b);
        Files.move(tmp, p, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    // ------------------------------------------------------------------ small things

    long holdBefore() { return Store.now() - cfg.holdSeconds; }

    private void writeLimit(Store.Account a) {
        if (!limits.allow("write:" + a.id, 300, DAY)) throw ApiError.tooMany();
    }

    private String ip(Context ctx) {
        if (cfg.trustProxy) {
            String f = ctx.header("Fly-Client-IP");
            if (f != null && !f.isBlank()) return f.trim();
            String x = ctx.header("X-Forwarded-For");
            if (x != null && !x.isBlank()) return x.split(",")[0].trim();
        }
        return ctx.ip();
    }

    JsonNode body(Context ctx) {
        try {
            JsonNode n = json.readTree(ctx.bodyAsBytes());
            if (n == null || !n.isObject()) throw ApiError.bad("Send a JSON object.");
            return n;
        } catch (IOException e) {
            throw ApiError.bad("The body is not JSON.");
        }
    }

    private static String need(JsonNode b, String key, int max) {
        String s = b.path(key).asText("").trim();
        if (s.isEmpty()) throw ApiError.bad(key + " is needed.");
        return clip(s, max);
    }

    private static String clip(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }

    private static int photoNo(Context ctx) {
        try {
            int n = Integer.parseInt(ctx.pathParam("n"));
            if (n >= 1 && n <= PHOTO_MAX) return n;
        } catch (NumberFormatException e) {
            // falls to the error
        }
        throw ApiError.bad("A photo's number is 1 to " + PHOTO_MAX + ".");
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 4 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }
}
