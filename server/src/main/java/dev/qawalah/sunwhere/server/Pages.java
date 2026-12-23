package dev.qawalah.sunwhere.server;

import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.Handler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static dev.qawalah.sunwhere.server.Text.esc;

/**
 * The web pages and everything they load (0.11: the app's look, each page answering by itself): home, a city, a person, a guide
 * ({@link GuidePage}), a shared shot, the calendars and files, small pictures, reports, the not-found and error pages.
 */
final class Pages {
    private static final int PER_PAGE = 24;
    private static final long SOON_MS = 60_000L;

    private final App app;
    private final Config cfg;
    private final Store store;
    private final Site site;
    private final WebCache cache;
    private final GuidePage guides;
    private final Zones zones;
    private final Thumbs thumbs = new Thumbs();
    /** What is coming up, by city ("" for all), for a minute: every guide's shots are read for it. */
    private final Map<String, Soon> soon = new ConcurrentHashMap<>();

    private record Soon(long until, List<Next> list) {}

    /** One coming moment of a public guide. */
    record Next(Store.Guide guide, Moment moment) {}

    Pages(App app, Config cfg) throws SQLException {
        this.app = app;
        this.cfg = cfg;
        this.store = app.store;
        this.site = new Site(cfg);
        this.cache = new WebCache(store);
        this.zones = new Zones(cache, cfg.zoneLookup, app.limits);
        this.guides = new GuidePage(app, cfg, site, cache, zones);
        try (Connection c = store.open(); Statement s = c.createStatement()) {
            // a report from the web, without an account: for the owner to read, never counted towards hiding a guide by itself
            s.execute("CREATE TABLE IF NOT EXISTS web_report(id INTEGER PRIMARY KEY AUTOINCREMENT, guide TEXT NOT NULL REFERENCES guide(id) ON DELETE CASCADE,"
                    + " reason TEXT NOT NULL, created INTEGER NOT NULL, done INTEGER NOT NULL DEFAULT 0)");
        }
    }

    /** Works out the newest guides' next times after a start, and all of them afresh as they age, beside the requests. */
    void start(ScheduledExecutorService chores) {
        chores.scheduleAtFixedRate(() -> {
            try {
                cache.forget("again:", 30);
                for (Store.Guide g : store.listed(null, app.holdBefore(), 200)) guides.moments(g, System.currentTimeMillis());
            } catch (RuntimeException e) {
                System.err.println("pages: the daily round failed: " + e.getClass().getSimpleName());
            }
        }, 20, 86_400, TimeUnit.SECONDS);
    }

    void stop() { cache.stop(); }

    WebCache cache() { return cache; }

    // ------------------------------------------------------------------ routes

    /** GET and HEAD alike: a chat's preview often asks HEAD first. */
    static void both(Javalin web, String path, Handler h) {
        web.get(path, h);
        web.head(path, ctx -> {
            h.handle(ctx);
            byte[] b;
            try (java.io.InputStream in = ctx.resultInputStream()) {
                b = in == null ? new byte[0] : in.readAllBytes();
            }
            ctx.header("Content-Length", String.valueOf(b.length)).result(new byte[0]);
        });
    }

    void routes(Javalin web) {
        site.routes(web);
        web.error(404, ctx -> {
            if (!ctx.path().startsWith("/api/")) send(ctx, ctx.attribute("no link") == null ? gone(ctx) : guides.noLink(ctx), "no-cache");
        });

        both(web, "/", ctx -> send(ctx, home(ctx), "public, max-age=60"));
        both(web, "/c/{slug}", ctx -> send(ctx, city(ctx, ctx.pathParam("slug")), "public, max-age=60"));
        both(web, "/u/{handle}", ctx -> {
            Store.Account a = store.byHandle(ctx.pathParam("handle"));
            if (a == null || a.banned) throw ApiError.notFound();
            send(ctx, person(ctx, a), "public, max-age=60");
        });

        both(web, "/g/{id}", ctx -> {
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            List<Store.Guide> more = others(g, GuidePage.elsewhere(g.city) ? List.of() : store.listed(g.citySlug, app.holdBefore(), 4));
            String title = "More in " + g.city;
            if (more.isEmpty()) {
                more = others(g, store.publicOf(g.owner, app.holdBefore()));
                title = "More from " + g.ownerName;
            }
            send(ctx, guides.page(ctx, g, more, title, this), "public, max-age=60");
        });
        both(web, "/g/{id}/card.png", ctx -> {
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            picture(ctx, app.media(g.id, "card.png"), "image/png", g);
        });
        both(web, "/g/{id}/card.jpg", ctx -> {
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            small(ctx, app.media(g.id, "card.png"), app.media(g.id, "card.jpg"), 1200, g);
        });
        both(web, "/g/{id}/photo/{file}", ctx -> {
            String f = ctx.pathParam("file");
            if (!f.matches("([1-9]|1[0-9]|20)(-800)?\\.jpg")) throw ApiError.notFound();
            Store.Guide g = app.visible(ctx);                 // 0.6: a friends-only guide's photos for its friends (the app sends its token)
            String n = f.substring(0, f.indexOf(f.contains("-") ? '-' : '.'));
            Path original = app.media(g.id, "photo-" + n + ".jpg");
            if (f.contains("-")) small(ctx, original, app.media(g.id, "photo-" + n + "-800.jpg"), 800, g);
            else picture(ctx, original, "image/jpeg", g);
        });
        both(web, "/sky/{file}", ctx -> {
            String f = ctx.pathParam("file");
            if (!f.matches("[ms]([0-9]|[1-3][0-9]|4[0-5])\\.jpg")) throw ApiError.notFound();
            Site.file(ctx, thumbs.sky(f.charAt(0) == 'm', Integer.parseInt(f.substring(1, f.length() - 4))), "image/jpeg", "public, max-age=604800");
        });

        both(web, "/g/{id}/shot/{file}", ctx -> {
            String f = ctx.pathParam("file");
            if (!f.matches("([1-9]|1[0-9]|20)\\.ics")) throw ApiError.notFound();
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            calendar(ctx, guides.calendar(g, Integer.parseInt(f.substring(0, f.length() - 4))), g.title);
        });
        both(web, "/g/{id}/all.ics", ctx -> {
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            calendar(ctx, guides.calendar(g, 0), g.title);
        });
        both(web, "/g/{id}/shots.sunwhere", ctx -> {
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            if (!g.spot) throw ApiError.notFound();           // the file says where to stand
            download(ctx, guides.shotsFile(g).getBytes(java.nio.charset.StandardCharsets.UTF_8), "application/x-sunwhere", g.title, "sunwhere");
        });

        both(web, "/g/{id}/report", ctx -> send(ctx, report(app.visible(ctx.pathParam("id"), null), ""), "no-store"));
        web.post("/g/{id}/report", ctx -> {
            Store.Guide g = app.visible(ctx.pathParam("id"), null);
            String who = "web-report:" + app.net(ctx);
            // the limit first, then a body measured as it comes: Javalin's own forms read a body with no length whole into the memory
            String reason = app.limits.full(who, 5, App.HOUR) ? "again" : field(App.bytes(ctx, 8_000, "Say it in fewer words."), "reason").trim();
            if (reason.isEmpty()) {
                send(ctx.status(400), report(g, "Say what is wrong in a few words."), "no-store");
                return;
            }
            if (!app.limits.allow(who, 5, App.HOUR)) {
                send(ctx.status(429), report(g, "Too many reports from this network. Try again in an hour."), "no-store");
                return;
            }
            keepReport(g.id, reason.length() > 300 ? reason.substring(0, 300) : reason);
            Site.Page p = site.new Page("Thank you · SunWhere", "The report was sent.", null).noindex();
            p.body = "<h1>Thank you</h1><p class=\"lead\">We will look at this guide.</p><div class=\"keys\">" + Site.key("/g/" + g.id, "Back to the guide", true) + "</div>";
            send(ctx, p, "no-store");
        });

        // A shared shot. /s/#CODE (the app before 0.12): the code never reaches the server. /s/?d=CODE: the server draws it, keeps and logs nothing.
        Handler open = ctx -> {
            String d = ctx.queryParam("d");
            Shot shot = d == null ? null : Shot.decode(d);
            if (shot != null) {
                sharedLimit(ctx);
                send(ctx, guides.shared(ctx, shot), "no-store");
            } else send(ctx, guides.handOver(ctx), "public, max-age=300");
        };
        both(web, "/s", open);                                // and /s/: Javalin takes both
        both(web, "/s/shot.ics", ctx -> {
            Shot shot = Shot.decode(ctx.queryParam("d"));
            if (shot != null) sharedLimit(ctx);
            calendar(ctx, shot == null ? null : guides.sharedCalendar(shot), "shot");
            ctx.header("Cache-Control", "no-store");
        });

        both(web, "/s/card.jpg", ctx -> {
            Shot shot = Shot.decode(ctx.queryParam("d"));
            if (shot == null) throw ApiError.notFound();
            sharedLimit(ctx);
            Moment m = guides.moment(shot);
            card(ctx, m.title, List.of(m), "no-store");
        });
        // 0.12: a short link (Links.java), after the names above: an id is 8 letters and digits, never with a dot
        both(web, "/s/{file}", ctx -> {
            String f = ctx.pathParam("file");
            boolean jpg = f.endsWith(".jpg");
            Links.Link l = link(ctx, jpg ? f.substring(0, f.length() - 4) : f);
            if (!jpg) {
                send(ctx, guides.link(ctx, l), "no-store");
                return;
            }
            List<Moment> ms = guides.moments(l, System.currentTimeMillis());
            card(ctx, guides.title(l, ms), ms, "public, max-age=3600");
        });
        both(web, "/s/{id}/all.ics", ctx -> linkCalendar(ctx, 0));
        both(web, "/s/{id}/shot/{file}", ctx -> {
            String f = ctx.pathParam("file");
            if (!f.matches("([1-9]|1[0-9]|20)\\.ics")) throw ApiError.notFound();
            linkCalendar(ctx, Integer.parseInt(f.substring(0, f.length() - 4)));
        });

        both(web, "/robots.txt", ctx -> ctx.contentType("text/plain").result("User-agent: *\nAllow: /\nDisallow: /api/\nDisallow: /admin\nSitemap: " + cfg.publicUrl + "/sitemap.xml\n"));
        both(web, "/sitemap.xml", this::sitemap);
        // Android asks this before it opens a shared link in the app: the released app's own (public) signature
        both(web, "/.well-known/assetlinks.json", ctx -> ctx.contentType("application/json").header("Cache-Control", "public, max-age=3600").result(APP_LINKS));
    }

    private static final String APP_LINKS = "[{\"relation\":[\"delegate_permission/common.handle_all_urls\"],\"target\":{\"namespace\":\"android_app\","
            + "\"package_name\":\"dev.qawalah.sunlighn\",\"sha256_cert_fingerprints\":[\"73:12:2A:6C:EC:B5:AF:E6:1D:F2:E3:D6:0F:15:87:12:C8:F3:39:E7:3C:8A:35:3F:9C:2A:C3:70:64:3E:0E:7C\"]}}]";

    private static void send(Context ctx, Site.Page p, String cache) { Site.send(ctx, p, cache); }

    /** One field of a form as a browser sends it ("a=b&c=d"); "" when it is not there or cannot be read. */
    private static String field(byte[] form, String name) {
        for (String f : new String(form, java.nio.charset.StandardCharsets.UTF_8).split("&"))
            if (f.startsWith(name + "=")) try {
                return java.net.URLDecoder.decode(f.substring(name.length() + 1), java.nio.charset.StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                return "";
            }
        return "";
    }

    /** Each new code is worked out for a year and may ask for a time zone, so one network gets so many an hour. */
    private void sharedLimit(Context ctx) {
        if (!app.limits.allow("shared:" + app.net(ctx), 60, App.HOUR)) throw ApiError.tooMany();
    }

    private Links.Link link(Context ctx, String id) {
        Links.Link l = app.links.open(ctx, id);
        if (l != null) return l;
        if (Links.ID.matcher(id).matches()) ctx.attribute("no link", true);
        throw ApiError.notFound();
    }

    private void linkCalendar(Context ctx, int n) {
        Links.Link l = link(ctx, ctx.pathParam("id"));
        calendar(ctx, guides.calendar(l, n), l.title().isEmpty() ? "shots" : l.title());
        ctx.header("Cache-Control", "no-store");
    }

    private void card(Context ctx, String title, List<Moment> ms, String cache) throws IOException {
        ctx.header("X-Robots-Tag", "noindex");
        Site.file(ctx, thumbs.card(title, ms), "image/jpeg", cache);
    }

    /** A new link: its time zones and next times are worked out before anybody opens it. */
    void ready(Links.Link l) { guides.moments(l, System.currentTimeMillis()); }

    /** An error on a page, as a page: 404 has its own words. */
    void error(Context ctx, int status, String words) {
        ctx.status(status);
        if (status == 404) return;                            // the 404 handler draws it
        Site.Page p = site.new Page("Something went wrong · SunWhere", words, null).noindex();
        p.body = "<h1>" + (status >= 500 ? "Something went wrong here." : "That did not work.") + "</h1><p class=\"lead\">" + esc(words) + "</p><div class=\"keys\">" + Site.key("/", "Home", true) + "</div>";
        send(ctx, p, "no-store");
    }

    private static List<Store.Guide> others(Store.Guide g, List<Store.Guide> all) {
        List<Store.Guide> out = new ArrayList<>();
        for (Store.Guide o : all) if (!o.id.equals(g.id) && out.size() < 3) out.add(o);
        return out;
    }

    // ------------------------------------------------------------------ files

    private void picture(Context ctx, Path p, String type, Store.Guide g) throws IOException {
        Media.send(ctx, p, type, !"friends".equals(g.level) && !g.hidden);
    }

    private void small(Context ctx, Path original, Path small, int width, Store.Guide g) throws IOException {
        if (!Files.isRegularFile(original)) throw ApiError.notFound();
        Path p = thumbs.small(original, small, width);
        picture(ctx, p, p.toString().endsWith(".png") ? "image/png" : "image/jpeg", g);
    }

    private static void calendar(Context ctx, byte[] b, String name) {
        if (b == null) throw ApiError.notFound();
        download(ctx, b, "text/calendar; charset=utf-8", name, "ics");
    }

    private static void download(Context ctx, byte[] b, String type, String name, String ext) {
        String file = Text.slug(name) + "." + ext;
        ctx.header("Content-Disposition", "attachment; filename=\"" + (file.matches("[\\x21-\\x7e]+") ? file : "sunwhere." + ext) + "\"; filename*=UTF-8''" + Text.url(file));
        Site.file(ctx, b, type, "public, max-age=300");
    }

    private void keepReport(String guide, String reason) {
        try (Connection c = store.open(); PreparedStatement s = c.prepareStatement("INSERT INTO web_report(guide,reason,created) VALUES(?,?,?)")) {
            s.setString(1, guide);
            s.setString(2, reason);
            s.setLong(3, Store.now());
            s.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private void sitemap(Context ctx) {
        List<Store.Guide> all = store.listed(null, app.holdBefore(), 5000);
        Map<String, Long> cities = new TreeMap<>(), people = new TreeMap<>();
        long last = 0;
        for (Store.Guide g : all) {
            cities.merge(g.citySlug, g.updated, Math::max);
            people.merge(g.ownerHandle, g.updated, Math::max);
            last = Math.max(last, g.updated);
        }
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">");
        url(b, "/", last);
        cities.forEach((slug, at) -> url(b, "/c/" + Text.url(slug), at));
        people.forEach((h, at) -> url(b, "/u/" + Text.url(h), at));
        for (Store.Guide g : all) url(b, "/g/" + g.id, g.updated);
        ctx.contentType("application/xml").result(b.append("</urlset>").toString());
    }

    private void url(StringBuilder b, String path, long at) {
        b.append("<url><loc>").append(esc(cfg.publicUrl + path)).append("</loc>");
        if (at > 0) b.append("<lastmod>").append(java.time.Instant.ofEpochSecond(at)).append("</lastmod>");
        b.append("</url>");
    }

    // ------------------------------------------------------------------ pieces

    private static final int TONES = 8;

    /** A person's picture, or their initial on the app's own tone for them. */
    static String avatar(String name, String handle, long set, boolean big) {
        if (set > 0) return "<img class=\"ava" + (big ? " big" : "") + "\" src=\"/u/" + Text.url(handle) + "/avatar.jpg?v=" + set + "\" alt=\"\" width=\"" + (big ? 88 : 44) + "\" height=\"" + (big ? 88 : 44) + "\">";
        int tone = Math.floorMod(name.toLowerCase(Locale.ROOT).hashCode(), TONES);
        String first = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        return "<span class=\"ava" + (big ? " big" : "") + " t" + tone + "\" aria-hidden=\"true\">" + esc(first) + "</span>";
    }

    /** Guides as tiles: a photo or the drawn cover, the title, whose and where, its shots. */
    String tiles(List<Store.Guide> list, long now) { return tiles(list, now, true, true); }

    private String tiles(List<Store.Guide> list, long now, boolean withName, boolean withCity) {
        StringBuilder b = new StringBuilder("<ul class=\"tiles\">");
        int k = 0;
        for (Store.Guide g : list) {
            List<Moment> ms = guides.moments(g, now);
            b.append("<li><a class=\"tile\" href=\"/g/").append(g.id).append("\">");
            int photo = 0;
            for (Moment m : ms) if (photo == 0 && m.photo > 0 && g.hasPhoto(m.photo)) photo = m.photo;
            for (int i = 1; i <= App.PHOTO_MAX && photo == 0; i++) if (g.hasPhoto(i)) photo = i;
            if (photo > 0) b.append("<img src=\"/g/").append(g.id).append("/photo/").append(photo).append("-800.jpg?v=").append(g.updated).append("\" alt=\"\" width=\"400\" height=\"300\"")
                    .append(k < 2 ? ">" : " loading=\"lazy\">");
            else {
                Moment m = null;
                for (Moment x : ms) if (m == null && x.shot != null) m = x;
                b.append(Cover.svg(g.id, m != null && m.shot.moon, m == null || m.at == 0 ? 4 : m.alt));
            }
            b.append("<b>").append(esc(g.title)).append("</b><span>").append(withName ? esc(g.ownerName) : "").append(!withCity || GuidePage.elsewhere(g.city) ? "" : (withName ? " · " : "") + esc(g.city)).append("</span><span>")
                    .append(GuidePage.counts(ms)).append("</span><span>").append(Text.MONTHS[g.month - 1]).append(' ').append(g.year).append(stars(g)).append("</span></a></li>");
            k++;
        }
        return b.append("</ul>").toString();
    }

    private static String stars(Store.Guide g) {
        return g.votes == 0 ? "" : String.format(Locale.ROOT, " · %.1f of 5 (%d)", g.avg, g.votes);
    }

    /** The next moments of a city's public guides (null: everywhere), soonest first, each subject and time once. */
    private List<Next> coming(String slug, int max) {
        long now = System.currentTimeMillis();
        String key = slug == null ? "" : slug;
        Soon s = soon.get(key);
        if (s == null || s.until < now) {
            List<Next> all = new ArrayList<>();
            for (Store.Guide g : store.listed(slug, app.holdBefore(), 300))
                for (Moment m : guides.moments(g, now)) if (m.shot != null && m.ahead(now)) all.add(new Next(g, m));
            all.sort(Comparator.comparingLong(n -> n.moment.at));
            if (soon.size() > 600) soon.clear();
            soon.put(key, s = new Soon(now + SOON_MS, List.copyOf(all.subList(0, Math.min(10, all.size())))));
        }
        List<Next> out = new ArrayList<>();
        for (Next n : s.list) if (n.moment.ahead(now) && out.size() < max) out.add(n);
        out.sort(Comparator.comparing(n -> n.moment.zone == null ? "" : java.time.Instant.ofEpochMilli(n.moment.at).atZone(n.moment.zone).toLocalDateTime().toString()));    // as they read: 8 AM in London over 3 PM in Tokyo
        return out;
    }

    private String soonRows(List<Next> list, boolean withCity) {
        StringBuilder b = new StringBuilder("<ol class=\"rows\">");
        for (Next n : list) {
            Moment m = n.moment;
            b.append("<li><a class=\"row\" href=\"/g/").append(n.guide.id).append("#s").append(m.n).append("\"><span class=\"when\">").append(Say.shortDay(Say.day(m.at, m.zone)))
                    .append("<span>").append(Say.time(m.at, m.zone)).append("</span></span><span><b>").append(esc(m.title)).append("</b><span class=\"mute small\">")
                    .append(withCity && !GuidePage.elsewhere(n.guide.city) ? esc(n.guide.city) + " · " : "").append("</span><span class=\"small ").append(m.shot.moon ? "m" : "s").append("\">")
                    .append(Say.side(m.shot.moon, m.alt, m.rising)).append("</span></span></a></li>");
        }
        return b.append("</ol>").toString();
    }

    static Object trail(String base, String[][] steps) {
        List<Object> items = new ArrayList<>();
        for (int i = 0; i < steps.length; i++) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("@type", "ListItem");
            m.put("position", i + 1);
            m.put("name", steps[i][0]);
            m.put("item", base + steps[i][1]);
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("@context", "https://schema.org");
        out.put("@type", "BreadcrumbList");
        out.put("itemListElement", items);
        return out;
    }

    // ------------------------------------------------------------------ home

    private Site.Page home(Context ctx) {
        long now = System.currentTimeMillis();
        boolean apple = Site.apple(ctx);
        List<String[]> cities = new ArrayList<>(store.cities(app.holdBefore()));
        cities.sort(Comparator.comparing(c -> GuidePage.elsewhere(c[1])));    // the guides with no city last
        StringBuilder b = new StringBuilder();
        b.append("<h1>Get the <b>sun</b> exactly <b>where</b> you want it in your photo.</h1><p class=\"lead\">Guides by photographers: where to stand, and when.</p><div class=\"keys\">");
        if (!apple) b.append(Site.key(Site.GET, "Get SunWhere for Android", true));
        if (!cities.isEmpty()) b.append(Site.key("#guides", "See the guides", apple));
        b.append("</div>");
        if (cities.isEmpty()) b.append(how()).append("<p class=\"lead\">No guides yet. Share the first one from the app.</p>");
        else {
            List<Next> next = coming(null, 3);
            if (!next.isEmpty()) b.append("<h2>Coming up</h2>").append(soonRows(next, true)).append("<p class=\"again\">Each time is in the local time of its place.</p>");
            b.append("<h2 id=\"guides\">New guides</h2>").append(tiles(store.explore(null, app.holdBefore(), Long.MAX_VALUE, "", 6), now));
            b.append("<h2 id=\"cities\">Cities</h2><ul class=\"covers\">");
            for (String[] c : cities)
                b.append("<li><a class=\"cover\" href=\"/c/").append(Text.url(c[0])).append("\"><b>").append(esc(c[1])).append("</b><span>").append(Say.count(Integer.parseInt(c[2]), "guide")).append("</span></a></li>");
            b.append("</ul>").append(how());
        }
        b.append(Site.getApp(ctx, "Get the app", false));
        Site.Page p = site.new Page("SunWhere: where to stand and when, for the sun and the moon",
                "Get the sun or the moon exactly where you want it in your photo. Guides by photographers, city by city: where to stand, and when.", "/");
        p.css = "wide home";
        p.body = b.toString();
        p.image = "/sky/s4.jpg";
        p.imageAlt = "The sun low over a tower";
        p.data = new LinkedHashMap<>(Map.of("@context", "https://schema.org", "@type", "WebSite", "name", "SunWhere", "url", cfg.publicUrl + "/"));
        return p;
    }

    private static String how() {
        String open = "<svg viewBox=\"0 0 72 54\" aria-hidden=\"true\" fill=\"none\" stroke=\"var(--ink)\" stroke-width=\"2\" stroke-linejoin=\"round\" stroke-linecap=\"round\">";
        return "<h2>How it works</h2><ol class=\"how\"><li>" + open + "<path d=\"M4 48h64M30 48V20l6-12 6 12v28M10 48V34h12v14M50 48V30h12v18\"/></svg><span>Pick what you photograph.</span></li>"
                + "<li>" + open + "<circle cx=\"36\" cy=\"14\" r=\"9\" fill=\"var(--sun)\" stroke=\"none\"/><path d=\"M4 48h64M30 48V34l6-10 6 10v14\"/></svg><span>Say how you want the sun or the moon.</span></li>"
                + "<li>" + open + "<path d=\"M12 44 58 12\"/><circle cx=\"58\" cy=\"12\" r=\"7\" fill=\"var(--sun)\" stroke=\"none\"/><circle cx=\"36\" cy=\"27.3\" r=\"4\" fill=\"var(--ink)\" stroke=\"none\"/>"
                + "<circle cx=\"12\" cy=\"44\" r=\"6\" fill=\"var(--you)\" stroke=\"none\"/></svg><span>Get where to stand, and when.</span></li></ol>";
    }

    // ------------------------------------------------------------------ a city

    private Site.Page city(Context ctx, String slug) {
        long now = System.currentTimeMillis();
        List<Store.Guide> all = store.listed(slug, app.holdBefore(), 300);
        if (all.isEmpty()) throw ApiError.notFound();
        String name = all.get(0).city;
        boolean elsewhere = GuidePage.elsewhere(name);
        int page = 1, last = (all.size() + PER_PAGE - 1) / PER_PAGE;
        String q = ctx.queryParam("page");
        if (q != null) {
            if (!q.matches("[1-9][0-9]{0,2}") || Integer.parseInt(q) > last) throw ApiError.notFound();
            page = Integer.parseInt(q);
        }
        String path = "/c/" + Text.url(slug);

        List<Moment> every = new ArrayList<>();
        Map<String, List<Next>> subjects = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ZoneId zone = null;
        double lat = 0, lon = 0;
        int points = 0;
        for (Store.Guide g : all) for (Moment m : guides.moments(g, now)) {
            every.add(m);
            if (m.shot == null) continue;
            if (zone == null) zone = m.zone;
            lat += m.shot.subLat;
            lon += m.shot.subLon;
            points++;
            subjects.computeIfAbsent(m.shot.subject.isEmpty() ? m.title : m.shot.subject, k -> new ArrayList<>()).add(new Next(g, m));
        }

        StringBuilder b = new StringBuilder("<p class=\"crumb\"><a href=\"/#cities\">Cities</a></p><h1>");
        b.append(elsewhere ? "Other places" : esc(name) + ", by the sun and the moon").append("</h1><p class=\"cnt\">").append(GuidePage.counts(every))
                .append(" <span class=\"mute\">in ").append(Say.count(all.size(), "guide")).append("</span></p>");
        if (page == 1) {
            if (!elsewhere && zone != null && points > 0) b.append(today(name, zone, lat / points, lon / points, now));
            List<Next> next = coming(slug, 5);
            if (!next.isEmpty()) b.append("<h2>Coming up</h2>").append(soonRows(next, false));
        }
        b.append("<h2 id=\"guides\">Guides</h2>").append(tiles(all.subList((page - 1) * PER_PAGE, Math.min(all.size(), page * PER_PAGE)), now, true, false));
        if (last > 1) {
            b.append("<nav class=\"pages\" aria-label=\"Pages\">").append(page > 1 ? Site.key(page == 2 ? path : path + "?page=" + (page - 1), "Newer guides", false) : "<span></span>")
                    .append(page < last ? Site.key(path + "?page=" + (page + 1), "Older guides", false) : "<span></span>").append("</nav>");
        }
        if (page == 1 && !subjects.isEmpty()) {
            b.append("<h2>Subjects</h2><ul class=\"rows two\">");
            int k = 0;
            for (Map.Entry<String, List<Next>> e : subjects.entrySet()) {
                if (k++ == 60) break;
                b.append("<li class=\"sub\"><b>").append(esc(e.getKey())).append("</b>").append(e.getValue().size() > 1 ? " <span class=\"mute\">· " + e.getValue().size() + " shots</span>" : "").append("<br><span class=\"mute small\">");
                List<String> seen = new ArrayList<>();
                for (Next n : e.getValue()) {
                    if (seen.contains(n.guide.id) || seen.size() == 4) continue;
                    b.append(seen.isEmpty() ? "" : " · ").append("<a href=\"/g/").append(n.guide.id).append("#s").append(n.moment.n).append("\">").append(esc(n.guide.title)).append("</a>");
                    seen.add(n.guide.id);
                }
                b.append("</span></li>");
            }
            b.append("</ul>");
        }
        b.append(Site.getApp(ctx, "Plan your own", false));

        List<String> three = new ArrayList<>(subjects.keySet());
        if (three.size() > 3) three = three.subList(0, 3);
        String names = three.isEmpty() ? "" : " " + (three.size() == 1 ? three.get(0) : String.join(", ", three.subList(0, three.size() - 1)) + " and " + three.get(three.size() - 1)) + ".";
        Site.Page p = site.new Page((elsewhere ? "Guides from other places" : "Where to photograph sunrise, sunset and the moon in " + name) + (page > 1 ? ", page " + page : "") + " · SunWhere",
                Say.count(all.size(), "guide") + (elsewhere ? "" : " for the sun and the moon in " + name) + ":" + (names.isEmpty() ? " where to stand, and when." : names), page > 1 ? path + "?page=" + page : path);
        p.css = "wide" + (GuidePage.allMoon(every) ? " mo" : "");
        p.body = b.toString();
        guides.image(p, all.get(0), guides.moments(all.get(0), now));
        p.trail = trail(cfg.publicUrl, new String[][]{{"SunWhere", "/"}, {name, path}});
        return p;
    }

    /** "Today in London: sunrise 8:04 AM, sunset 3:54 PM." A thousand sums, under a millisecond: no need to keep it. */
    static String today(String city, ZoneId z, double lat, double lon, long now) {
        long start = Say.day(now, z).atStartOfDay(z).toInstant().toEpochMilli();
        long up = Astro.sunPasses(lat, lon, -0.833, false, start), down = Astro.sunPasses(lat, lon, -0.833, true, start), end = start + 25 * App.HOUR;
        boolean rises = up > 0 && up < end && Say.day(up, z).equals(Say.day(now, z)), sets = down > 0 && down < end && Say.day(down, z).equals(Say.day(now, z));
        String s = rises && sets ? "sunrise " + Say.time(up, z) + ", sunset " + Say.time(down, z) : rises ? "sunrise " + Say.time(up, z) : sets ? "sunset " + Say.time(down, z)
                : Astro.sun(now, lat, lon)[1] > 0 ? "the sun stays up all day" : "the sun stays down all day";
        return "<p class=\"lead\">Today in " + esc(city) + ": " + s + ".</p>";
    }

    // ------------------------------------------------------------------ a person

    private Site.Page person(Context ctx, Store.Account a) {
        long now = System.currentTimeMillis();
        Map<String, Object> st = store.stats(a.id);
        List<Store.Guide> list = store.publicOf(a.id, app.holdBefore());
        boolean android = Site.android(ctx);
        String url = cfg.publicUrl + "/u/" + Text.url(a.handle);
        StringBuilder b = new StringBuilder("<div class=\"who\">").append(avatar(a.name, a.handle, a.avatar, true)).append("<div><h1>").append(esc(a.name)).append("</h1><p class=\"mute\">@").append(esc(a.handle)).append("</p></div></div>");
        if (!a.bio.isEmpty()) b.append("<p class=\"lead\">").append(esc(a.bio)).append("</p>");
        b.append("<dl class=\"figs\">");
        String[][] f = {{"guides", "Guide", "Guides"}, {"cities", "City", "Cities"}, {"likes", "Like", "Likes"}, {"followers", "Follower", "Followers"}};
        for (String[] x : f) {
            int n = (Integer) st.get(x[0]);
            b.append("<div><dt>").append(n == 1 ? x[1] : x[2]).append("</dt><dd>").append(n).append("</dd></div>");
        }
        b.append("</dl>");
        if (!Site.apple(ctx)) b.append("<div class=\"keys\">").append(Site.key(android ? Site.open("person?h=" + a.handle, url + "#get") : "#get", "Follow @" + a.handle + " in the app", false)).append("</div>");
        b.append("<h2 id=\"guides\">Guides</h2>").append(list.isEmpty() ? "<p class=\"lead\">No public guides yet.</p>" : tiles(list, now, false, true)).append(Site.getApp(ctx, "Plan your own", false));

        Site.Page p = site.new Page(a.name + " (@" + a.handle + ") · SunWhere", a.bio.isEmpty() ? "Guides by " + a.name + " for the sun and the moon: where to stand, and when." : a.bio, "/u/" + Text.url(a.handle));
        p.type = "profile";
        p.css = "wide";
        p.body = b.toString();
        if (!list.isEmpty()) guides.image(p, list.get(0), guides.moments(list.get(0), now));
        else {
            p.noindex();
            if (a.avatar > 0) {
                p.image = "/u/" + Text.url(a.handle) + "/avatar.jpg?v=" + a.avatar;
                p.imageAlt = a.name;
                p.imageW = p.imageH = 480;
                p.smallImage = true;
            }
        }
        Map<String, Object> who = new LinkedHashMap<>(), m = new LinkedHashMap<>();
        who.put("@type", "Person");
        who.put("name", a.name);
        who.put("alternateName", "@" + a.handle);
        if (!a.bio.isEmpty()) who.put("description", a.bio);
        if (a.avatar > 0) who.put("image", cfg.publicUrl + "/u/" + Text.url(a.handle) + "/avatar.jpg?v=" + a.avatar);
        m.put("@context", "https://schema.org");
        m.put("@type", "ProfilePage");
        m.put("url", url);
        m.put("mainEntity", who);
        p.data = m;
        return p;
    }

    // ------------------------------------------------------------------ reports, and pages that are not there

    private Site.Page report(Store.Guide g, String wrong) {
        Site.Page p = site.new Page("Report a guide · SunWhere", "Say what is wrong with a guide.", null).noindex();
        p.body = "<h1>Report this guide</h1><p class=\"mute\"><a href=\"/g/" + g.id + "\">" + esc(g.title) + "</a></p><form method=\"post\" action=\"/g/" + g.id + "/report\"><label for=\"reason\">What is wrong?</label>"
                + (wrong.isEmpty() ? "" : "<p role=\"alert\" class=\"s\">" + esc(wrong) + "</p>")
                + "<textarea id=\"reason\" name=\"reason\" maxlength=\"300\" required></textarea><div class=\"keys\"><button class=\"key main\">Send</button>" + Site.key("/g/" + g.id, "Cancel", false) + "</div></form>";
        return p;
    }

    private Site.Page gone(Context ctx) {
        List<Store.Guide> few = store.explore(null, app.holdBefore(), Long.MAX_VALUE, "", 3);
        Site.Page p = site.new Page("Not found · SunWhere", "The sun has set on this page.", null).noindex();
        p.css = "wide gone";
        p.body = "<div class=\"set\"></div><h1>The sun has set on this page.</h1><p class=\"lead\">This page was taken down, or the link is not right.</p><div class=\"keys\">"
                + Site.key("/#guides", "See the guides", true) + Site.key("/", "Home", false) + "</div>" + (few.isEmpty() ? "" : "<h2>New guides</h2>" + tiles(few, System.currentTimeMillis()));
        return p;
    }
}
