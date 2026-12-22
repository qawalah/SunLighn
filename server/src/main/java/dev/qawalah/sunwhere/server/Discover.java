package dev.qawalah.sunwhere.server;

import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 0.11: finding things: people to follow, one search over people, cities and guides, and every public guide's place on a map. */
final class Discover {
    private final App app;
    private final Store store;
    private static final int EACH = 10;
    /** The map's list, made at most every 5 minutes, sooner when a guide changed. */
    private volatile Object places;
    private volatile long placesAt;

    Discover(App app) {
        this.app = app;
        this.store = app.store;
    }

    void routes(Javalin web) {
        web.get("/api/people/suggested", this::suggested);
        web.get("/api/search", this::search);
        web.get("/api/places", ctx -> {
            String v = app.viewer(ctx);
            if (v != null && store.count("SELECT COUNT(*) FROM block WHERE blocker=? OR blocked=?", v, v) > 0) {      // the kept list is everyone's
                ctx.contentType("application/json").header("Cache-Control", "private, max-age=300").result(places(v));
                return;
            }
            Object p = places;
            if (p == null || Store.now() - placesAt > 300) {
                placesAt = Store.now();
                places = p = places("");
            }
            ctx.contentType("application/json").header("Cache-Control", "public, max-age=300").result((String) p);
        });
    }

    private String places(String viewer) {
        return app.text(store.rows("SELECT g.id AS id, g.lat AS lat, g.lon AS lon, g.city AS city, g.title AS title, g.updated AS updated, g.photos AS photos"
                + " FROM guide g JOIN account a ON a.id=g.owner WHERE g.level='public' AND g.hidden=0 AND a.banned=0 AND a.created<=?1 AND g.lat IS NOT NULL" + Store.UNBLOCKED
                + " ORDER BY g.updated DESC LIMIT 20000", app.holdBefore(), viewer).stream().peek(m -> m.put("photos", Integer.bitCount(Store.num(m.get("photos"))))).toList());
    }

    void forget() { places = null; }

    private void suggested(Context ctx) {
        String v = app.viewer(ctx) == null ? "" : app.viewer(ctx);
        long hold = app.holdBefore();
        // the people followed by the ones I follow first, then those who shoot in my cities, then the most guides
        List<Map<String, Object>> rows = store.rows("SELECT a.id AS id, a.handle AS handle, a.name AS name, COALESCE(a.bio,'') AS bio, COALESCE(a.avatar,0) AS avatar, n.guides AS guides,"
                + " (SELECT g.city FROM guide g WHERE g.owner=a.id AND g.level='public' AND g.hidden=0 GROUP BY g.city_slug ORDER BY COUNT(*) DESC, MAX(g.updated) DESC LIMIT 1) AS city,"
                + " (SELECT m.name FROM follow f JOIN follow mine ON mine.followee=f.follower AND mine.follower=?1 JOIN account m ON m.id=f.follower"
                + "   WHERE f.followee=a.id AND m.banned=0 ORDER BY f.created LIMIT 1) AS followed,"
                + " (SELECT COUNT(*) FROM follow f JOIN follow mine ON mine.followee=f.follower AND mine.follower=?1 WHERE f.followee=a.id) AS friends,"
                + " (SELECT g.city FROM guide g WHERE g.owner=a.id AND g.level='public' AND g.hidden=0 AND g.city_slug IN"
                + "   (SELECT city_slug FROM guide WHERE owner=?1 UNION SELECT b.city_slug FROM save_ s JOIN guide b ON b.id=s.guide WHERE s.account=?1) ORDER BY g.updated DESC LIMIT 1) AS near"
                + " FROM account a JOIN (SELECT owner, COUNT(*) AS guides, MAX(updated) AS last FROM guide WHERE level='public' AND hidden=0 GROUP BY owner) n ON n.owner=a.id"
                + " WHERE a.banned=0 AND a.created<=?3 AND a.id<>?2 AND a.id NOT IN (SELECT followee FROM follow WHERE follower=?1)" + Store.UNBLOCKED
                + " ORDER BY friends DESC, near IS NULL, n.guides DESC, n.last DESC, a.handle LIMIT " + EACH, v, v, hold);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (String k : new String[]{"handle", "name", "bio", "avatar", "guides", "city"}) m.put(k, r.get(k));
            m.put("why", r.get("followed") != null ? "followed by " + r.get("followed") : r.get("near") != null ? "shoots in " + r.get("near") : "");
            List<Map<String, Object>> photos = new ArrayList<>();
            for (Map<String, Object> g : store.rows("SELECT id, photos FROM guide WHERE owner=? AND level='public' AND hidden=0 AND photos<>0 ORDER BY updated DESC LIMIT 3", r.get("id")))
                photos.add(Map.of("guide", g.get("id"), "n", Integer.numberOfTrailingZeros(Store.num(g.get("photos"))) + 1));
            m.put("photos", photos);
            out.add(m);
        }
        ctx.json(out);
    }

    private void search(Context ctx) {
        String q = ctx.queryParam("q") == null ? "" : ctx.queryParam("q").strip();
        if (q.length() < 2) throw ApiError.bad("Type at least 2 characters.");
        if (!app.limits.allow("search:" + app.net(ctx), 120, 60_000)) throw ApiError.tooMany();
        String viewer = app.viewer(ctx), like = People.like(App.clip(q, 60)), slug = Text.slug(App.clip(q, 60));
        if (like.isBlank()) like = slug = "\u0001";         // only signs: nothing is called that
        List<Map<String, Object>> cities = new ArrayList<>();
        for (Map<String, Object> r : store.rows("SELECT MIN(g.city) AS city, g.city_slug AS slug, COUNT(*) AS guides FROM guide g JOIN account a ON a.id=g.owner"
                + " WHERE g.level='public' AND g.hidden=0 AND a.banned=0 AND a.created<=? AND g.city_slug LIKE ? GROUP BY g.city_slug"
                + " ORDER BY g.city_slug LIKE ? DESC, COUNT(*) DESC LIMIT " + EACH, app.holdBefore(), "%" + slug + "%", slug + "%")) cities.add(r);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("people", app.people.named(like, viewer, EACH));
        out.put("cities", cities);
        out.put("guides", app.describe(store.searchGuides(like, slug, viewer, app.holdBefore(), EACH), viewer));
        ctx.json(out);
    }
}
