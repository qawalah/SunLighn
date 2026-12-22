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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** The SunWhere server: accounts without email, guides (a shot or a trip shared), their photos and card, ratings,
 *  reports, and the web pages that open in the app. One process, one SQLite file, one folder of media. */
public final class App {
    private final Config cfg;
    final Store store;
    private final Pages pages;
    private final ObjectMapper json = new ObjectMapper();
    final RateLimit limits = new RateLimit();
    private final Mailer mailer;
    final Media media;
    final Backup backup;
    final People people;
    final Results results;
    final Reports reports;
    private final Discover discover;
    final Claude claude;
    private final Javalin web;
    private Admin admin;
    private final ScheduledExecutorService chores = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "chores");
        t.setDaemon(true);
        return t;
    });

    /** 0.11: said by /api/version, /api/status and the admin page. */
    static final String VERSION = "0.11";
    /** What an app may ask of this server beyond 0.10. */
    private static final List<String> FEATURES = List.of("results", "saves", "replies", "suggested", "search", "places", "report", "password", "sessions");
    static final long HOUR = 3_600_000L, DAY = 86_400_000L;
    private static final long STOP_MS = 25_000;
    static final int PHOTO_MAX = 20, PHOTO_BYTES = 3_000_000, CARD_BYTES = 3_000_000, AVATAR_BYTES = 1_000_000;   // 0.6: a trip's photo per shot

    public App(Config cfg) throws SQLException, IOException {
        this.cfg = cfg;
        this.store = new Store(cfg.dataDir);
        this.pages = new Pages(cfg);
        this.mailer = new Mailer(cfg);
        this.media = new Media(cfg);
        this.backup = new Backup(store);
        this.people = new People(this);
        this.results = new Results(this);
        this.reports = new Reports(this, cfg);
        this.discover = new Discover(this);
        this.claude = new Claude(cfg, store, json);
        web = Javalin.create(c -> {
            c.showJavalinBanner = false;
            c.http.maxRequestSize = BODY_MAX;
            c.jetty.modifyServer(server -> {                // 0.11: a stop lets the requests under way finish (a plan takes a minute)
                server.setHandler(new org.eclipse.jetty.server.handler.StatisticsHandler());
                server.setStopTimeout(STOP_MS);
            });
        });
        routes();
        discover.routes(web);                               // before People: "suggested" is not a handle
        people.routes(web);
        new Likes(this).routes(web);
        new Talk(this).routes(web);
        results.routes(web);
        reports.routes(web);
        admin = new Admin(this, cfg);
        admin.routes(web);
    }

    public App start() {
        web.start(cfg.port);
        chores.scheduleAtFixedRate(limits::sweep, 1, 1, TimeUnit.HOURS);
        chores.scheduleAtFixedRate(() -> quietly(store::tidy), 1, 24, TimeUnit.HOURS);
        chores.scheduleAtFixedRate(() -> quietly(admin::keepCount), 5, 5, TimeUnit.MINUTES);
        // 0.11: soon after every start and then every hour, made only when the newest is 20 hours old
        if (cfg.backups) chores.scheduleAtFixedRate(() -> quietly(backup::ifOld), 20, 3600, TimeUnit.SECONDS);
        return this;
    }

    public int port() { return web.port(); }

    public void stop() {
        web.stop();
        chores.shutdownNow();
        quietly(admin::keepCount);
    }

    /** A chore that fails is written down and tried again next time (an exception would end its schedule). */
    private static void quietly(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            Errors.add("A chore failed: " + e);
        }
    }

    // ------------------------------------------------------------------ routes

    private void routes() {
        web.before(ctx -> admin.countRequest(ctx.path()));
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
            Errors.add("error on " + ctx.method() + " " + ctx.matchedPath() + ": " + e);
            ctx.status(500).json(Map.of("error", "Something went wrong on the server."));
        });

        // 0.11: it asks the database; a disk nearly full is said, not a failure (the pages still open)
        web.get("/healthz", ctx -> {
            store.count("SELECT 1");
            ctx.result(Files.getFileStore(cfg.dataDir).getUsableSpace() < 20_000_000 ? "ok, disk nearly full" : "ok");
        });
        web.get("/api/version", ctx -> ctx.json(Map.of("version", VERSION)));
        web.get("/api/status", ctx -> ctx.json(Map.of("version", VERSION, "features", FEATURES, "claude", claude.ready(), "mail", mailer.works())));
        // Server 0.4: Claude for the app, with the owner's key kept here (Claude.java)
        web.post("/api/claude/v1/messages", ctx -> {
            String me = viewer(ctx);
            byte[] raw = bytes(ctx, Claude.MAX_BODY, "The request is too big.");
            claude.messages(ctx, raw, me != null ? "a:" + me : "n:" + Text.hash(Claude.today() + net(ctx)).substring(0, 16), me != null);
        });
        web.get("/robots.txt", ctx -> ctx.contentType("text/plain").result("User-agent: *\nAllow: /\nSitemap: " + cfg.publicUrl + "/sitemap.xml\n"));
        web.get("/sitemap.xml", this::sitemap);

        // The page a shared shot's link opens (5.3.1): it hands the code after the # to the app; the code never reaches the server.
        web.get("/s/", this::openPage);
        web.get("/s", this::openPage);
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
            html(ctx, pages.guide(g, Files.isRegularFile(media(g.id, "card.png")), g.photos(), store.likeCounts(g.id)[0]));
        });
        web.get("/g/{id}/card.png", ctx -> serve(ctx, media(visible(ctx.pathParam("id"), null).id, "card.png"), "image/png"));
        web.get("/g/{id}/photo/{file}", ctx -> {
            String f = ctx.pathParam("file");
            if (!f.matches("([1-9]|1[0-9]|20)\\.jpg")) throw ApiError.notFound();
            Store.Guide g = visible(ctx);                     // 0.6: a friends-only guide's photos for its friends (the app sends its token)
            Media.send(ctx, media(g.id, "photo-" + f), "image/jpeg", !"friends".equals(g.level) && !g.hidden);
        });

        web.post("/api/accounts", this::createAccount);
        // 0.9 (critique S-12, a handle on sign-up): whether a handle can be had, as it is typed: {free, reason}
        web.get("/api/handles/{h}", ctx -> {
            if (!limits.allow("handle:" + net(ctx), 300, HOUR)) throw ApiError.tooMany();
            String h = ctx.pathParam("h").trim().toLowerCase(java.util.Locale.ROOT);
            Map<String, Object> m = new LinkedHashMap<>();
            String why = !h.matches("^[a-z0-9_]{3,20}$") ? "3 to 20 letters, digits or underscores"
                    : !Text.validHandle(h) ? "reserved" : store.byHandle(h) != null || store.handleKept(h, viewer(ctx)) ? "taken" : "";
            m.put("handle", h);
            m.put("free", why.isEmpty());
            m.put("reason", why);
            ctx.json(m);
        });
        web.post("/api/accounts/recover", this::recover);
        web.post("/api/accounts/forgot", this::forgot);
        web.post("/api/accounts/reset", this::reset);
        // 0.11: the password and the phones signed in
        web.put("/api/me/password", this::changePassword);
        web.get("/api/me/sessions", ctx -> {
            List<Map<String, Object>> l = store.sessions(account(ctx).id, token(ctx));
            for (Map<String, Object> x : l) x.put("current", Store.num(x.get("current")) != 0);
            ctx.json(l);
        });
        web.delete("/api/me/sessions/{id}", ctx -> {
            if (!store.endSession(account(ctx).id, ctx.pathParam("id"))) throw ApiError.notFound();
            ctx.status(204);
        });
        web.delete("/api/me/sessions", ctx -> {             // every phone but this one
            store.endOthers(account(ctx).id, token(ctx));
            ctx.status(204);
        });
        web.post("/api/me/signout", ctx -> {                // this phone
            store.signOut(token(ctx));
            ctx.status(204);
        });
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
            ctx.json(describe(store.mine(a.id), a.id));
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
            JsonNode b = tree(bytes(ctx, 64_000, "The cameras are too long."));     // 0.11: the app sends the list itself, which body() refused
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
            JsonNode b = tree(bytes(ctx, BODY_MAX, "Your saved shots are too big to keep online."));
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
            media.keep(store, a.id, media.avatar(a.id), Media.clean(bytes(ctx, AVATAR_BYTES, "An avatar must be a JPEG of at most 1 MB."), "jpeg"));
            long now = Store.now();
            store.setAvatar(a.id, now);
            ctx.json(Map.of("avatar", now));
        });
        web.delete("/api/me/avatar", ctx -> {
            Store.Account a = account(ctx);
            Files.deleteIfExists(media.avatar(a.id));
            store.setAvatar(a.id, 0);
            ctx.status(204);
        });
        web.get("/u/{handle}/avatar.jpg", ctx -> {
            Store.Account a = store.byHandle(ctx.pathParam("handle"));
            if (a == null || a.banned || a.avatar == 0) throw ApiError.notFound();
            Media.send(ctx, media.avatar(a.id), "image/jpeg", true);
        });
        web.delete("/api/me", ctx -> {
            Store.Account a = account(ctx);
            Files.deleteIfExists(media.avatar(a.id));
            List<String> pictures = results.goingWith("account", a.id);
            for (Store.Guide g : store.guides("SELECT " + Store.GUIDE_COLS + Store.GUIDE_FROM + "WHERE g.owner=?", a.id)) pictures.addAll(results.goingWith("guide", g.id));
            for (String gid : store.deleteAccount(a.id)) media.deleteGuide(gid);
            results.deletePictures(pictures);
            changed();
            ctx.status(204);
        });

        web.get("/api/cities", ctx -> {
            List<Map<String, Object>> out = new ArrayList<>();
            for (String[] c : store.cities(holdBefore())) out.add(Map.of("slug", c[0], "name", c[1], "guides", Integer.parseInt(c[2])));
            ctx.json(out);
        });
        web.get("/api/cities/{slug}/guides", ctx -> {
            ctx.json(describe(store.listed(ctx.pathParam("slug"), holdBefore(), 300), viewer(ctx)));
        });
        web.get("/api/guides/{id}", ctx -> ctx.json(describe(visible(ctx), viewer(ctx))));
        web.put("/api/guides/{id}", this::putGuide);
        web.delete("/api/guides/{id}", ctx -> {
            Store.Account a = account(ctx);
            String id = owned(ctx, a).id;
            List<String> pictures = results.goingWith("guide", id);
            store.deleteGuide(id);
            media.deleteGuide(id);
            results.deletePictures(pictures);
            changed();
            ctx.status(204);
        });
        web.put("/api/guides/{id}/card", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = owned(ctx, a);
            writeLimit(a);
            byte[] b = Media.clean(bytes(ctx, CARD_BYTES, "The card must be a PNG of at most 3 MB."), "png");
            reports.refuseCard(g.id, b);
            media.keep(store, a.id, media(g.id, "card.png"), b);
            if (!store.touch(g.id)) gone(g.id);
            ctx.status(204);
        });
        web.put("/api/guides/{id}/photos/{n}", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = owned(ctx, a);
            writeLimit(a);
            int n = photoNo(ctx);
            media.keep(store, a.id, media.photo(g.id, n), Media.clean(bytes(ctx, PHOTO_BYTES, "A photo must be a JPEG of at most 3 MB."), "jpeg"));
            if (!store.setPhoto(g.id, n, true)) gone(g.id);
            changed();
            ctx.status(204);
        });
        web.delete("/api/guides/{id}/photos/{n}", ctx -> {
            Store.Account a = account(ctx);
            Store.Guide g = owned(ctx, a);
            int n = photoNo(ctx);
            Files.deleteIfExists(media.photo(g.id, n));
            store.setPhoto(g.id, n, false);
            changed();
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
    }

    // ------------------------------------------------------------------ accounts

    private void createAccount(Context ctx) {
        if (!limits.allow("new:" + net(ctx), 5, HOUR)) throw ApiError.tooMany();
        JsonNode b = body(ctx);
        String name = b.path("name").asText("").trim();
        if (!Text.NAME.matcher(name).matches())
            throw ApiError.bad("A name is 2 to 30 letters, digits, spaces, dots, dashes or underscores.");
        String handle = null;
        if (b.has("handle")) {
            handle = b.path("handle").asText("").trim().toLowerCase(java.util.Locale.ROOT);
            if (!Text.validHandle(handle)) throw ApiError.bad("A handle is 3 to 20 lowercase letters, digits or underscores, and not a reserved word.");
            if (store.byHandle(handle) != null || store.handleKept(handle, null)) throw new ApiError(409, "That handle is taken. Choose another.");
        }
        // 5.5: the person chooses a password; an older app sends none and is given a recovery code as before
        String password = b.path("password").asText("");
        boolean chosen = b.has("password");
        if (chosen && (password.length() < 8 || password.length() > 100))
            throw ApiError.bad("A password is 8 to 100 characters.");
        String email = cleanEmail(b.path("email").asText(""), true);
        String token = Text.token(), recovery = chosen ? password : Text.recoveryCode();
        Store.Account a = store.createAccount(name, Passwords.hash(chosen ? recovery : Text.normaliseRecovery(recovery)), handle);
        if (a == null) throw new ApiError(409, "That name or handle is taken. Choose another.");
        store.newSession(a.id, token, device(b));
        boolean kept = !email.isEmpty() && store.setEmail(a.id, email);       // taken: the account is made without it, and says so (0.11)
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", a.id);
        out.put("name", a.name);
        out.put("handle", a.handle);
        out.put("token", token);
        if (!chosen) out.put("recovery", recovery);
        if (!email.isEmpty()) out.put("email", kept ? email : null);
        if (!email.isEmpty() && !kept) out.put("emailNote", "That email is used by another account, so it was not added to this one.");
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
        if (!limits.allow("forgot:" + net(ctx), 8, HOUR)) throw ApiError.tooMany();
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
        if (!limits.allow("reset:" + net(ctx), 20, HOUR)) throw ApiError.tooMany();
        JsonNode b = body(ctx);
        String password = b.path("password").asText("");
        if (password.length() < 8 || password.length() > 100) throw ApiError.bad("A password is 8 to 100 characters.");
        String token = Text.token();
        Store.Account a = store.finishReset(cleanEmail(b.path("email").asText(""), false), b.path("code").asText("").trim());
        if (a == null || a.banned) throw new ApiError(403, "That code is wrong or has run out. Ask for a new one.");
        store.setPassword(a.id, Passwords.hash(password));
        store.endOthers(a.id, null);                        // whoever knew the old password is signed out
        store.newSession(a.id, token, device(b));
        ctx.json(Map.of("id", a.id, "name", a.name, "handle", a.handle, "token", token));
    }

    /** Signs a phone in with the name (or handle) and the password. The other phones stay signed in (0.11). */
    private void recover(Context ctx) {
        if (!limits.allow("rec:" + net(ctx), 10, HOUR)) throw ApiError.tooMany();
        JsonNode b = body(ctx);
        String typed = b.has("password") ? b.path("password").asText("") : b.path("recovery").asText("").trim();
        if (typed.length() <= 100) for (Store.Account a : store.named(b.path("name").asText("").trim())) {
            if (!right(a, typed)) continue;
            String token = Text.token();
            store.newSession(a.id, token, device(b));
            ctx.json(Map.of("id", a.id, "name", a.name, "handle", a.handle, "token", token));
            return;
        }
        throw new ApiError(403, "The name and the password do not match.");
    }

    /** Whether it is the account's password: ten wrong ones an hour, then none is looked at. One kept the old way is written the new way. */
    private boolean right(Store.Account a, String typed) {
        String key = "wrong:" + a.id;
        if (limits.full(key, 10, HOUR)) throw ApiError.tooMany("Too many wrong passwords. Try again in an hour.");
        String kept = store.passwordOf(a.id), as = Passwords.match(kept, typed);
        if (as == null) {
            limits.allow(key, 10, HOUR);
            return false;
        }
        if (Passwords.old(kept)) store.setPassword(a.id, Passwords.hash(as));
        return true;
    }

    private void changePassword(Context ctx) {
        Store.Account a = account(ctx);
        JsonNode b = body(ctx);
        String to = b.path("new").asText("");
        if (to.length() < 8 || to.length() > 100) throw ApiError.bad("A password is 8 to 100 characters.");
        String old = b.path("old").asText("");
        if (old.length() > 100 || !right(a, old)) throw ApiError.forbidden("That is not your password.");
        store.setPassword(a.id, Passwords.hash(to));
        store.endOthers(a.id, token(ctx));
        ctx.status(204);
    }

    /** What the phone calls itself ("Pixel 8"), for the list of phones signed in; "" from an app before 0.11. */
    private static String device(JsonNode b) { return clip(b.path("device").asText("").strip().replaceAll("\\p{Cntrl}", ""), 60); }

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
        // 0.10 (app 6.32): when the handle may change again (seconds; 0 = now): the profile page says it
        m.put("handleNext", a.handleChanged > 0 ? a.handleChanged + Store.HANDLE_DAYS * 86400L : 0);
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
        if (old == null) reports.refuseId(id);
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
        g.spot = b.path("spot").asBoolean(false);           // 0.11: the page may show where they stand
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
            String zone = Text.zone(s.path("zone").asText(""));      // 0.11: the place's time zone
            if (!zone.isEmpty()) o.put("zone", zone);
        }
        g.shotsJson = clean.toString();
        double[] at = Where.subject(clean.get(0).path("code").asText());
        if (at != null) {
            g.lat = at[0];
            g.lon = at[1];
        }
        g.created = old != null ? old.created : Store.now();
        g.updated = Store.now();
        store.saveGuide(g);
        changed();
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

    /** Hidden guides are for their owner (0.11: who is told why); friends-level ones for the owner and (task 3) the owner's friends. */
    boolean canSee(Store.Guide g, String viewer) {
        if (store.accountBanned(g.owner)) return false;
        if (viewer != null && viewer.equals(g.owner)) return true;
        if (g.hidden) return false;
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

    /** The guide was deleted while its picture came: the picture goes too. */
    private void gone(String guide) throws IOException {
        media.deleteGuide(guide);
        throw ApiError.notFound();
    }

    boolean mailWorks() { return mailer.works(); }

    /** A guide came, changed or went: the map's list is made again. */
    void changed() { discover.forget(); }

    /** 0.9: a page of the feed or Explore holds this many guides. */
    static final int PAGE = 20;

    /** 0.9: ?before=<seconds, a guide's updated>: the page of guides changed before that; none, the newest. */
    static long before(Context ctx) {
        String b = ctx.queryParam("before");
        if (b == null || b.isBlank()) return Long.MAX_VALUE;
        try {
            long v = Long.parseLong(b.trim());
            return v > 0 ? v : Long.MAX_VALUE;
        } catch (NumberFormatException e) {
            throw ApiError.bad("before is a time in seconds.");
        }
    }

    /** 0.9: &after=<id>: with before, the id of the last guide shown (guides changed in the same second go by id). */
    static String after(Context ctx) {
        String a = ctx.queryParam("after");
        return a == null || ctx.queryParam("before") == null ? "" : a.trim();
    }

    Map<String, Object> describe(Store.Guide g, String viewer) { return describe(List.of(g), viewer).get(0); }

    /** 0.11: a list at once: its counts are asked for together. */
    List<Map<String, Object>> describe(List<Store.Guide> gs, String viewer) {
        long hold = holdBefore();
        store.fill(gs, viewer, hold);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Store.Guide g : gs) out.add(one(g, viewer, hold));
        return out;
    }

    private Map<String, Object> one(Store.Guide g, String viewer, long hold) {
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
        m.put("photos", g.photos());
        m.put("hasCard", Files.isRegularFile(media(g.id, "card.png")));
        m.put("updated", g.updated);
        int last = Math.max(3, 32 - Integer.numberOfLeadingZeros(g.photoMask));       // 0.11: up to the last photo (it was the first three)
        m.put("likes", g.likeCounts[0]);
        m.put("photoLikes", java.util.Arrays.copyOfRange(g.likeCounts, 1, last + 1));
        m.put("liked", g.likedBy[0]);
        m.put("comments", g.comments);
        m.put("photoLiked", java.util.Arrays.copyOfRange(g.likedBy, 1, last + 1));
        m.put("results", g.results);
        m.put("resultBy", g.resultBy);
        m.put("saves", g.saves);
        m.put("saved", g.saved);
        m.put("spot", g.spot);
        if ("public".equals(g.level) && g.lat != null) {    // the subject, to about a kilometre; where they stand is never said
            m.put("lat", g.lat);
            m.put("lon", g.lon);
        }
        if (g.owner.equals(viewer)) {
            boolean held = "public".equals(g.level) && g.ownerCreated > hold;
            m.put("held", held);
            m.put("state", g.hidden ? "hidden" : held ? "held" : "shown");
            m.put("stateReason", g.hidden ? Reports.why(g) : held ? "A new account's guides show to everyone after a short wait." : "");
        }
        m.put("url", cfg.publicUrl + "/g/" + g.id);
        try {
            m.put("shots", json.readTree(g.shotsJson));
        } catch (IOException e) {
            m.put("shots", List.of());
        }
        return m;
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

    private static void html(Context ctx, String page) {
        ctx.contentType("text/html; charset=utf-8").header("Cache-Control", "public, max-age=60").result(page);
    }

    private static void serve(Context ctx, Path p, String type) throws IOException { Media.send(ctx, p, type, true); }

    private Path media(String guide, String name) { return media.guide(guide, name); }

    // ------------------------------------------------------------------ small things

    long holdBefore() { return Store.now() - cfg.holdSeconds; }

    void writeLimit(Store.Account a) {
        if (!limits.allow("write:" + a.id, 300, DAY)) throw ApiError.tooMany();
    }

    /** The network a request comes from (RateLimit.net): what every limit without an account counts. */
    String net(Context ctx) { return RateLimit.net(ip(ctx)); }

    private String ip(Context ctx) {
        if (cfg.trustProxy) {
            String f = ctx.header(cfg.clientIpHeader);
            if (f != null && !f.isBlank()) return f.trim();
            String x = ctx.header("X-Forwarded-For");       // 0.11: the last one is the proxy's own word; the first is whatever the client wrote
            if (x != null && !x.isBlank()) return x.substring(x.lastIndexOf(',') + 1).trim();
        }
        return ctx.ip();
    }

    /** The most any request may hold (saved shots); a picture or a line of text has far less. */
    static final int BODY_MAX = 4_000_000, JSON_MAX = 200_000;

    /** The body, at most {@code max} bytes of it: more is refused as it comes, whatever length was announced (0.11). */
    static byte[] bytes(Context ctx, int max, String tooBig) {
        try {
            java.io.InputStream in = ctx.req().getInputStream();
            byte[] b = in.readNBytes(max + 1);
            if (b.length <= max) return b;
            // read on a little without keeping it, so the phone hears the answer instead of a cut line
            byte[] skip = new byte[16_384];
            for (long n = 0; n < 4_000_000; ) {
                int k = in.read(skip);
                if (k < 0) break;
                n += k;
            }
            throw new ApiError(413, tooBig);
        } catch (IOException e) {
            throw ApiError.bad("The request did not arrive whole.");
        }
    }

    JsonNode tree(byte[] b) {
        try {
            JsonNode n = json.readTree(b);
            if (n != null && !n.isMissingNode()) return n;
        } catch (IOException e) {
            // falls to the error
        }
        throw ApiError.bad("The body is not JSON.");
    }

    JsonNode body(Context ctx) {
        JsonNode n = tree(bytes(ctx, JSON_MAX, "The request is too big."));
        if (!n.isObject()) throw ApiError.bad("Send a JSON object.");
        return n;
    }

    /** As JSON text, for an answer kept and given again. */
    String text(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String need(JsonNode b, String key, int max) {
        String s = b.path(key).asText("").trim();
        if (s.isEmpty()) throw ApiError.bad(key + " is needed.");
        return clip(s, max);
    }

    /** A text field of the request's JSON body ("" when missing). */
    String bodyText(Context ctx, String field) { return body(ctx).path(field).asText(""); }

    static String clip(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }

    private static int photoNo(Context ctx) {
        try {
            int n = Integer.parseInt(ctx.pathParam("n"));
            if (n >= 1 && n <= PHOTO_MAX) return n;
        } catch (NumberFormatException e) {
            // falls to the error
        }
        throw ApiError.bad("A photo's number is 1 to " + PHOTO_MAX + ".");
    }
}
