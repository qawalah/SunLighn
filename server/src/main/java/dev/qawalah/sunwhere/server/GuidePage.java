package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.javalin.http.Context;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static dev.qawalah.sunwhere.server.Text.esc;

/**
 * A guide's page and a shared shot's (0.11): when, and, where the publisher was told so (Guide.spot), where to stand, by
 * themselves; the app is the better way, never the only one.
 */
final class GuidePage {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final App app;
    private final Site site;
    private final Config cfg;
    private final WebCache cache;
    private final Zones zones;

    GuidePage(App app, Config cfg, Site site, WebCache cache, Zones zones) {
        this.app = app;
        this.cfg = cfg;
        this.site = site;
        this.cache = cache;
        this.zones = zones;
    }

    /** A guide's shots, soonest first; those over and with no next time known last. */
    List<Moment> moments(Store.Guide g, long now) {
        List<Moment> out = new ArrayList<>();
        try {
            int n = 0;
            for (JsonNode s : JSON.readTree(g.shotsJson)) {
                Shot shot = Shot.decode(s.path("code").asText(""));
                String name = Shot.tidy(s.path("name").asText(""));
                if (name.isEmpty() || name.matches("(?i)shot( \\d+)?")) name = shot != null && !shot.subject.isEmpty() ? shot.subject : name.isEmpty() ? "Shot" : name;
                ZoneId z = shot == null ? null : zones.of(s.path("zone").asText(""), shot.subLat, shot.subLon, true);
                out.add(new Moment(shot, ++n, name, s.path("about").asText("").trim(), s.path("photo").asInt(0), z, cache, true, now));
            }
        } catch (java.io.IOException e) {
            return out;                                     // the shots were checked when they were saved; the page goes without them
        }
        out.sort(soonest(now));
        return out;
    }

    private static Comparator<Moment> soonest(long now) { return Comparator.comparing((Moment m) -> m.shot == null || m.at < now).thenComparingLong(m -> m.at); }

    /** Whose time the times are in, once for all the shots. */
    private static String times(List<Moment> ms) {
        Set<String> zs = new LinkedHashSet<>();
        for (Moment m : ms) if (m.at > 0) zs.add(Say.zone(m.zone));
        return zs.isEmpty() ? "" : "<p class=\"mute small\">" + (zs.size() == 1 ? "Times are " + esc(zs.iterator().next()) + "." : "Each time is in the local time of its place.") + "</p>";
    }

    Site.Page page(Context ctx, Store.Guide g, List<Store.Guide> more, String moreTitle, Pages pages) {
        long now = System.currentTimeMillis();
        List<Moment> ms = moments(g, now);
        boolean android = Site.android(ctx), one = ms.size() == 1, elsewhere = elsewhere(g.city);
        String url = cfg.publicUrl + "/g/" + g.id;
        String when = Text.MONTHS[g.month - 1] + " " + g.year;
        StringBuilder b = new StringBuilder(8192);

        b.append("<h1>").append(esc(g.title)).append("</h1><div class=\"by\">").append(Pages.avatar(g.ownerName, g.ownerHandle, g.ownerAvatar, false))
                .append("<span><b>").append(esc(g.ownerName)).append("</b><span><a href=\"/u/").append(Text.url(g.ownerHandle)).append("\">@").append(esc(g.ownerHandle)).append("</a>");
        if (!elsewhere) b.append(" · <a href=\"/c/").append(Text.url(g.citySlug)).append("\">").append(esc(g.city)).append("</a>");
        b.append(" · <span class=\"nb\">").append(when).append("</span></span></span></div>");

        photos(b, g, ms);
        String words = summary(g);
        if (!words.isEmpty()) b.append("<p class=\"lead\">").append(esc(words)).append("</p>");
        int likes = app.store.likeCounts(g.id)[0];
        b.append("<p class=\"cnt\">").append(counts(ms)).append(likes > 0 ? "<span class=\"mute\"> · " + Say.count(likes, "like") + "</span>" : "").append("</p>");
        b.append(times(ms));

        boolean soon = false;
        for (Moment m : ms) soon |= m.shot != null && m.ahead(now);
        if (android || !one && soon) {
            b.append("<div class=\"keys\">");
            if (android) b.append(Site.key(Site.open(one && g.spot ? "shot?d=" + code(g, ms.get(0)) : "guide?id=" + g.id, url + "#get"), "Open in SunWhere", true));
            if (!one && soon) b.append(Site.key("/g/" + g.id + "/all.ics", "Add to calendar", !android));
            b.append("</div>");
        }

        b.append("<h2>").append(one ? "The shot" : "The shots").append("</h2>");
        if (!g.spot) b.append("<p class=\"again\">The exact spot is shown only in the SunWhere app for Android.</p>");
        else {
            String over = Plan.all(ms);
            if (over != null) b.append("<div class=\"over\">").append(over).append("</div>");
        }
        int i = 0;                                          // a shot's code holds where to stand, so without spot the links name the guide
        for (Moment m : ms) shot(b, m, ++i, one, g.spot, now, "/g/" + g.id + "/shot/" + m.n + ".ics",
                android && !one ? Site.open(g.spot ? "shot?d=" + code(g, m) : "guide?id=" + g.id, url + "#get") : null, !android && one);
        if (g.spot && !one) b.append("<p class=\"links\"><a href=\"/g/").append(g.id).append("/shots.sunwhere\">Save all the shots as a file for SunWhere</a></p>");

        List<Map<String, Object>> talk = app.store.comments(g.id, null, null, 500);
        if (!talk.isEmpty()) {
            b.append("<h2>").append(Say.count(talk.size(), "comment")).append("</h2><ul class=\"talk\">");
            for (Map<String, Object> c : talk.subList(Math.max(0, talk.size() - 3), talk.size()))
                b.append("<li><b>").append(esc(String.valueOf(c.get("name")))).append("</b> <span class=\"mute small\">").append(Say.ago(((Number) c.get("created")).longValue(), now / 1000))
                        .append("</span><p>").append(esc(String.valueOf(c.get("text")))).append("</p></li>");
            b.append("</ul><p class=\"again\">Write one in the app.</p>");
        }
        b.append(Site.getApp(ctx, "Plan your own", false));
        if (!more.isEmpty()) b.append("<h2>").append(esc(moreTitle)).append("</h2>").append(pages.tiles(more, now));

        String place = elsewhere || g.title.toLowerCase(Locale.ROOT).contains(g.city.toLowerCase(Locale.ROOT)) ? "" : ", " + g.city;
        Site.Page p = site.new Page(g.title + (g.spot ? ": where to stand and when" : ": when " + lines(ms)) + place + " · SunWhere", describe(g, ms, words, elsewhere), "/g/" + g.id);
        p.type = "article";
        p.css = allMoon(ms) ? "mo" : "";
        p.body = b.toString();
        p.foot = "<p>Worked out on level ground: a hill or a building can hide a low " + (allMoon(ms) ? "moon" : "sun") + ".</p>";
        p.footLinks = "<a href=\"/g/" + g.id + "/report\">Report this guide</a>";
        if (!"public".equals(g.level)) p.noindex();
        image(p, g, ms);
        data(p, g, elsewhere);
        return p;
    }

    /** The app's name for a guide whose shots have no city. */
    static boolean elsewhere(String city) { return city.equals("Other places"); }

    private String code(Store.Guide g, Moment m) {
        if (m.shot != null) return m.shot.code;
        try {
            return JSON.readTree(g.shotsJson).path(m.n - 1).path("code").asText("");
        } catch (java.io.IOException e) {
            return "";
        }
    }

    // ---- pieces

    private void photos(StringBuilder b, Store.Guide g, List<Moment> ms) {
        List<Integer> have = new ArrayList<>();
        for (int i = 1; i <= App.PHOTO_MAX; i++) if (g.hasPhoto(i)) have.add(i);
        if (have.isEmpty()) {
            Moment m = first(ms);
            b.append("<div class=\"svgcover\">").append(Cover.svg(g.id, m != null && m.shot.moon, m == null || m.at == 0 ? 4 : m.alt)).append("</div>");
            return;
        }
        boolean flat = true;
        for (int n : have) {
            int[] wh = Thumbs.size(app.media(g.id, "photo-" + n + ".jpg"));
            flat &= wh != null && wh[0] > wh[1];
        }
        List<Integer> order = new ArrayList<>();            // as the shots stand on the page, then any photo of no shot
        for (Moment m : ms) if (have.contains(m.photo) && !order.contains(m.photo)) order.add(m.photo);
        for (int n : have) if (!order.contains(n)) order.add(n);
        b.append("<div class=\"gal").append(flat ? " flat" : "").append(have.size() == 1 ? " solo\">" : "\" tabindex=\"0\" role=\"region\" aria-label=\"Photos\">");
        int k = 0;
        for (int n : order) {
            Moment m = null;
            int no = 0;
            for (int i = 0; i < ms.size() && m == null; i++) if (ms.get(i).photo == n) {
                m = ms.get(i);
                no = i + 1;
            }
            String src = "/g/" + g.id + "/photo/" + n;
            // a shot that was over when its photo came: the photo's day is the shot's own, not the next one
            String at = m == null || m.shot == null || m.shot.time == 0 || m.next || m.over ? "" : Say.time(m.shot.time, m.zone);
            b.append("<figure><a href=\"").append(src).append(".jpg?v=").append(g.updated).append("\"><img src=\"").append(src).append("-800.jpg?v=").append(g.updated).append("\" alt=\"")
                    .append(esc((m == null ? "Photo" : m.title + (at.isEmpty() ? "" : " at " + at) + ", photo") + " by " + g.ownerName)).append("\" width=\"800\" height=\"").append(flat ? 600 : 1000)
                    .append(k++ == 0 ? "\" fetchpriority=\"high\"></a>" : "\" loading=\"lazy\"></a>");
            if (m != null) b.append("<figcaption>").append(ms.size() > 1 ? no + " · " : "").append(esc(m.title)).append(at.isEmpty() ? "" : ", " + at).append("</figcaption>");
            b.append("</figure>");
        }
        b.append("</div>");
    }

    /** One shot: the time first, then the light, where to stand, the days like it, the plan and its keys. */
    void shot(StringBuilder b, Moment m, int no, boolean one, boolean spot, long now, String ics, String open, boolean main) {
        boolean moon = m.shot != null && m.shot.moon;
        b.append("<article class=\"shot").append(moon ? " moon" : "").append("\" id=\"s").append(m.n).append("\"><div class=\"").append(spot && m.shot != null ? "g" : "p").append("\"><div>");
        if (one) b.append("<div><div>");
        else b.append("<header><span class=\"no\">").append(no).append("</span><div>");
        if (!one) b.append("<h3>").append(esc(m.title)).append("</h3>");
        if (m.shot == null) {
            b.append("</div>").append(one ? "</div>" : "</header>").append("</div></div>");
            if (open != null) b.append("<p class=\"links\"><a href=\"").append(esc(open)).append("\">Open in SunWhere</a></p>");
            b.append("</article>");
            return;
        }
        String c = moon ? "m" : "s", lowTitle = m.title.toLowerCase(Locale.ROOT);
        if (m.at > 0) {
            LocalDate day = Say.day(m.at, m.zone);
            b.append("<p class=\"time\">").append(Say.time(m.at, m.zone)).append("</p><p class=\"day\">").append(m.next ? "Next time: " : "").append(Say.full(day)).append("</p>")
                    .append("<p class=\"kind ").append(c).append("\">").append(m.light()).append("</p>");
            if (m.shot.both) {
                double[] o = Moment.place(m.shot, !moon, m.at);
                b.append("<p class=\"kind ").append(moon ? "s" : "m").append("\">With the ").append(moon ? "sun " : "moon ").append(Say.up(o[1])).append(" in the ").append(Astro.compass(o[0])).append("</p>");
            }
        } else b.append("<p class=\"day\">Any day the ").append(moon ? "moon" : "sun").append(" lines up</p>");
        b.append("</div>").append(one ? "</div>" : "</header>");
        if (!m.shot.subject.isEmpty() && !lowTitle.contains(m.shot.subject.toLowerCase(Locale.ROOT)) && !spot)
            b.append("<p class=\"stand\">Subject: ").append(esc(m.shot.subject)).append("</p>");
        if (spot) b.append("<p class=\"stand\">").append(stand(m)).append("</p>");
        if (!m.about.isEmpty()) b.append("<p class=\"about\">").append(esc(m.about)).append("</p>");
        if (m.next) b.append("<p class=\"again\">First planned for ").append(Say.dated(Say.day(m.shot.time, m.zone))).append(".</p>");
        if (m.over) b.append("<p class=\"again\">This moment has passed").append(m.runs != null ? ", and it does not come again in the next year" : "").append(".</p>");
        String again = m.againWords(now);
        if (!again.isEmpty()) b.append("<p class=\"again\">The same picture also works ").append(again).append(".</p>");
        b.append("</div>");
        if (spot) b.append(Plan.one(m));
        b.append("</div>");
        StringBuilder k = new StringBuilder();
        if (spot) k.append(Site.key("https://www.google.com/maps/dir/?api=1&destination=" + point(m.shot), "Directions", false));
        if (m.ahead(now)) k.append(Site.key(ics, "Add to calendar", main));
        if (k.length() > 0) b.append("<div class=\"keys\">").append(k).append("</div>");
        if (spot) {
            b.append("<p class=\"links\"><a href=\"https://www.google.com/maps/@?api=1&amp;map_action=pano&amp;viewpoint=").append(point(m.shot)).append("&amp;heading=").append(Math.round(m.shot.bearing()))
                    .append("\">Look from there in Street View</a> · <a href=\"").append(esc(osm(m.shot))).append("\">Open on a map</a>");
            if (open != null) b.append(" · <a href=\"").append(esc(open)).append("\">Open in SunWhere</a>");
            b.append("</p>");
        } else if (open != null) b.append("<p class=\"links\"><a href=\"").append(esc(open)).append("\">Open in SunWhere</a></p>");
        b.append("</article>");
    }

    /** "Stand 900 m NE of St Peter's, looking SW." */
    private static String stand(Moment m) {
        double bearing = m.shot.bearing();
        boolean behindYou = Math.abs(FrameMath.diff(m.az, bearing)) > 90;
        return "Stand <b>" + Say.distance(m.shot.distance()) + " " + Astro.compass(bearing + 180) + "</b> of <bdi>" + esc(m.subject()) + "</bdi>, looking " + Astro.compass(bearing) + "."
                + (behindYou ? " The " + (m.shot.moon ? "moon" : "sun") + " is behind you." : "");
    }

    static String point(Shot s) { return String.format(Locale.ROOT, "%.6f,%.6f", s.youLat, s.youLon); }

    static String osm(Shot s) {
        return String.format(Locale.ROOT, "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=17/%.5f/%.5f", s.youLat, s.youLon, s.youLat, s.youLon);
    }

    /** "2 sun · 1 moon shots", each in its colour. */
    static String counts(List<Moment> ms) {
        int sun = 0, moon = 0;
        for (Moment m : ms) if (m.shot != null) { if (m.shot.moon) moon++; else sun++; }
        String s = sun == 0 ? "" : "<span class=\"s\">" + sun + " sun</span>", l = moon == 0 ? "" : "<span class=\"m\">" + moon + " moon</span>";
        int all = sun + moon;
        return all == 0 ? Say.count(ms.size(), "shot") : s + (sun > 0 && moon > 0 ? " · " : "") + l + (all == 1 ? " shot" : " shots");
    }

    static boolean allMoon(List<Moment> ms) {
        boolean any = false;
        for (Moment m : ms) {
            if (m.shot != null && !m.shot.moon) return false;
            any |= m.shot != null;
        }
        return any;
    }

    private static String lines(List<Moment> ms) {
        boolean sun = false, moon = false;
        for (Moment m : ms) if (m.shot != null) { sun |= !m.shot.moon; moon |= m.shot.moon; }
        return sun && moon ? "the sun and the moon line up" : moon ? "the moon lines up" : "the sun lines up";
    }

    private static Moment first(List<Moment> ms) {
        for (Moment m : ms) if (m.shot != null) return m;
        return null;
    }

    /** The author's words, without the ones the app writes by itself ("Sun behind subject of Big Ben.", "3 shots, Dec 24 to 26."). */
    static String summary(Store.Guide g) {
        String s = g.summary.trim();
        return s.matches("(?s)(Sun|Moon) behind (subject|you)\\b.*\\.") && s.length() < 160 || s.matches("\\d+ shots?(, [^.]*)?\\.") ? "" : s;
    }

    private static String describe(Store.Guide g, List<Moment> ms, String words, boolean elsewhere) {
        StringBuilder b = new StringBuilder(words);
        if (!words.isEmpty()) b.append(words.matches("(?s).*[.!?]") ? " " : ". ");
        b.append(Say.count(ms.size(), "shot")).append(elsewhere ? "" : " in " + g.city);
        int n = 0;
        for (Moment m : ms) {
            if (m.at == 0 || n == 4) continue;
            b.append(n++ == 0 ? ": " : "; ").append(m.title).append(", ").append(Say.shortDay(Say.day(m.at, m.zone))).append(", ").append(Say.time(m.at, m.zone));
        }
        b.append('.').append(g.spot ? " Where to stand, with a plan." : "");
        String s = b.toString().replace('\u00a0', ' ').replace('\n', ' ');
        return s.length() > 300 ? s.substring(0, 297).trim() + "\u2026" : s;
    }

    /** The preview picture: the card the app drew, else a photo, else the drawn sky. */
    void image(Site.Page p, Store.Guide g, List<Moment> ms) {
        p.imageAlt = g.title + ", " + g.city;
        if (Files.isRegularFile(app.media(g.id, "card.png"))) {
            p.image = "/g/" + g.id + "/card.jpg?v=" + g.updated;
            return;
        }
        for (int i = 1; i <= App.PHOTO_MAX; i++) {
            Path f = app.media(g.id, "photo-" + i + ".jpg");
            int[] wh = Files.isRegularFile(f) ? Thumbs.size(f) : null;
            if (wh == null) continue;
            p.image = "/g/" + g.id + "/photo/" + i + "-800.jpg?v=" + g.updated;
            p.imageW = Math.min(800, wh[0]);
            p.imageH = Math.round((float) wh[1] * p.imageW / wh[0]);
            return;
        }
        Moment m = first(ms);
        p.image = sky(m);
        p.imageAlt = m != null && m.shot.moon ? "The moon over a tower" : "The sun over a tower";
    }

    static String sky(Moment m) {
        if (m == null || m.at == 0) return "/sky/s4.jpg";
        return "/sky/" + (m.shot.moon ? "m" : "s") + Math.max(0, Math.min(45, Math.round(m.alt))) + ".jpg";
    }

    private void data(Site.Page p, Store.Guide g, boolean elsewhere) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("@context", "https://schema.org");
        m.put("@type", "Article");
        m.put("headline", g.title);
        m.put("description", p.desc);
        m.put("author", Map.of("@type", "Person", "name", g.ownerName, "url", cfg.publicUrl + "/u/" + Text.url(g.ownerHandle)));
        m.put("datePublished", java.time.Instant.ofEpochSecond(g.created).toString());
        m.put("dateModified", java.time.Instant.ofEpochSecond(g.updated).toString());
        m.put("image", cfg.publicUrl + p.image);
        m.put("mainEntityOfPage", cfg.publicUrl + p.path);
        if (!elsewhere) m.put("contentLocation", Map.of("@type", "Place", "name", g.city + (g.country.isEmpty() ? "" : ", " + g.country)));
        p.data = m;
        p.trail = Pages.trail(cfg.publicUrl, elsewhere ? new String[][]{{"SunWhere", "/"}, {g.title, p.path}} : new String[][]{{"SunWhere", "/"}, {g.city, "/c/" + Text.url(g.citySlug)}, {g.title, p.path}});
    }

    // ---- files

    /** The calendar of one shot (from 1) or of all of them; null when there is no moment to put in one. */
    byte[] calendar(Store.Guide g, int n) {
        return calendar(moments(g, System.currentTimeMillis()), n, g.id, cfg.publicUrl + "/g/" + g.id + "#s", g.spot, g.updated);
    }

    /** {@code url} ends in #s where the shot's number belongs. */
    private byte[] calendar(List<Moment> ms, int n, String id, String url, boolean spot, long stamp) {
        long now = System.currentTimeMillis();
        List<Ics.Event> ev = new ArrayList<>();
        boolean ahead = ms.stream().anyMatch(m -> m.ahead(now));
        for (Moment m : ms) {
            if (m.shot == null || m.at == 0 || n > 0 && m.n != n || n == 0 && ahead && !m.ahead(now)) continue;
            ev.add(event(m, id + "-" + m.n + "@" + host(), url.endsWith("#s") ? url + m.n : url, spot));
        }
        return ev.isEmpty() ? null : Ics.file(ev, stamp);
    }

    Ics.Event event(Moment m, String uid, String url, boolean spot) {
        String words = m.light() + "." + (spot ? "\n" + Plan.words(m) : "") + (m.about.isEmpty() ? "" : "\n" + m.about);
        return new Ics.Event(uid, m.title + ": " + Say.side(m.shot.moon, m.alt, m.rising).toLowerCase(Locale.ROOT), m.at, words, url, spot ? m : null);
    }

    String host() { return cfg.publicUrl.replaceFirst("^https?://", "").replaceAll("[:/].*$", ""); }

    /** The app's own shots file (ShotFile): a name and a sunwhere:// line for each. */
    String shotsFile(Store.Guide g) {
        List<Moment> ms = new ArrayList<>(moments(g, System.currentTimeMillis()));
        StringBuilder b = new StringBuilder(ms.size() == 1 ? "SunWhere shot" : "SunWhere shots (" + ms.size() + ")").append("\nOpen this file with SunWhere, or in SunWhere: Saved, Open a file.\n");
        for (Moment m : ms) b.append('\n').append(m.title).append("\nsunwhere://shot?d=").append(code(g, m)).append('\n');
        return b.toString();
    }

    // ---- a shared shot

    private static final String JS = new String(Site.resource("/open.js"), java.nio.charset.StandardCharsets.UTF_8);

    /** A name the app gave by itself ("Shot 2") says nothing. */
    private static boolean unnamed(String s) { return s.isEmpty() || s.matches("(?i)shot( \\d+)?"); }

    /** A shared shot's moment, named by the first of these that says something: {@code names}, its own name, its subject. */
    private Moment moment(Shot shot, int n, ZoneId z, long now, String... names) {
        String title = unnamed(shot.name) ? shot.subject.isEmpty() ? "A shot" : shot.subject : shot.name;
        for (int i = names.length - 1; i >= 0; i--) if (!unnamed(names[i])) title = names[i];
        return new Moment(shot, n, title, "", 0, z, cache, false, now);
    }

    Moment moment(Shot shot) { return moment(shot, 1, zones.of("", shot.subLat, shot.subLon, false), System.currentTimeMillis()); }

    /** /s/?d=CODE: the shot drawn whole by the server; not kept, not logged, not for search engines. */
    Site.Page shared(Context ctx, Shot shot) {
        Moment m = moment(shot);
        Site.Page p = shared(ctx, m, "shot?d=" + shot.code, "/s/?d=" + shot.code, "/s/shot.ics?d=" + shot.code);
        p.image = "/s/card.jpg?d=" + shot.code + "&v=" + version(m.title, List.of(m));
        return p;
    }

    private Site.Page shared(Context ctx, Moment m, String app, String self, String ics) {
        Shot shot = m.shot;
        boolean android = Site.android(ctx);
        StringBuilder b = new StringBuilder();
        b.append("<h1>").append(esc(m.title)).append("</h1><p class=\"mute\">A shot from SunWhere</p>");
        if (android) b.append("<div class=\"keys\">").append(Site.key(Site.open(app, cfg.publicUrl + self + "#get"), "Open in SunWhere", true)).append("</div>");
        shot(b, m, 1, true, true, System.currentTimeMillis(), ics, null, !android);
        if (m.at > 0 && m.zone != null) b.append("<p class=\"again\">Times are ").append(esc(Say.zone(m.zone))).append(".</p>");
        b.append(Site.getApp(ctx, "Plan your own", false));
        // 0.12: as a chat shows it: "Big Ben, sunset" over "Saturday, Nov 28 at 5:12 PM. Stand 410 m NE of Big Ben."
        String side = m.at == 0 ? "" : ", " + Say.side(shot.moon, m.alt, m.rising).toLowerCase(Locale.ROOT);
        String when = when(m), stand = "Stand " + Say.distance(shot.distance()) + " " + Astro.compass(shot.bearing() + 180) + " of " + m.subject() + ".";
        Site.Page p = site.new Page(m.title + side, (when + ". " + stand).replace('\u00a0', ' '), null).noindex();
        p.css = shot.moon ? "mo" : "";
        p.body = b.toString();
        p.foot = level(shot.moon);
        p.imageAlt = (m.title + side + (m.at == 0 ? "" : ". " + when)).replace('\u00a0', ' ');
        p.imageW = LinkCard.W;
        p.imageH = LinkCard.H;
        return p;
    }

    private static String level(boolean moon) { return "<p>Worked out on level ground: a hill or a building can hide a low " + (moon ? "moon" : "sun") + ".</p>"; }

    private static String when(Moment m) {
        if (m.at == 0) return "Any day the " + (m.shot.moon ? "moon" : "sun") + " lines up";
        LocalDate d = Say.day(m.at, m.zone);                    // the year when the day is over or far away
        boolean far = m.over || m.at > System.currentTimeMillis() + 300 * App.DAY;
        return (m.next ? "Next time: " : "") + (far ? Say.full(d) : Say.weekday(d)) + " at " + Say.time(m.at, m.zone);
    }

    byte[] sharedCalendar(Shot shot) {
        long now = System.currentTimeMillis();
        Moment m = moment(shot, 1, null, now);
        return m.at == 0 ? null : Ics.file(List.of(event(m, Text.hash(shot.code).substring(0, 20) + "@" + host(), cfg.publicUrl + "/s/#" + shot.code, true)), now / 1000);
    }

    // ---- a short link (0.12)

    /** Its shots, soonest first, as a guide's; a time zone found since is kept with it. */
    List<Moment> moments(Links.Link l, long now) {
        List<Moment> out = new ArrayList<>();
        boolean found = false;
        for (JsonNode s : l.shots()) {
            Shot shot = Shot.decode(s.path("code").asText());
            if (shot == null) continue;                         // each was read when the link was made
            String known = s.path("zone").asText("");
            ZoneId z = zones.of(known, shot.subLat, shot.subLon, false);
            if (known.isEmpty() && z != null) {
                ((ObjectNode) s).put("zone", z.getId());
                found = true;
            }
            out.add(l.shots().size() == 1 ? moment(shot, 1, z, now, s.path("name").asText(), l.title()) : moment(shot, out.size() + 1, z, now, s.path("name").asText()));
        }
        if (found) app.links.keepZones(l);
        out.sort(soonest(now));
        return out;
    }

    String title(Links.Link l, List<Moment> ms) { return ms.size() == 1 ? ms.get(0).title : l.title().isEmpty() ? Say.count(ms.size(), "shot") : l.title(); }

    /** The days a trip was planned for, "Dec 29 to 31"; "" when none of its shots has a time. */
    static String days(List<Moment> ms) {
        LocalDate a = null, b = null;
        for (Moment m : ms) if (m.shot.time > 0) {
            LocalDate d = Say.day(m.shot.time, m.zone);
            if (a == null || d.isBefore(a)) a = d;
            if (b == null || d.isAfter(b)) b = d;
        }
        return a == null ? "" : Say.days(a, b);
    }

    private static String version(String title, List<Moment> ms) { return Thumbs.cardKey(title, ms).substring(0, 8); }

    /** /s/k3Xr9TqB: one shot as /s/?d= shows it, or a trip: its days and each shot, without an author. */
    Site.Page link(Context ctx, Links.Link l) {
        long now = System.currentTimeMillis();
        List<Moment> ms = moments(l, now);
        String self = "/s/" + l.id(), title = title(l, ms), app = "link?id=" + l.id();
        Site.Page p;
        if (ms.size() == 1) p = shared(ctx, ms.get(0), app, self, self + "/shot/1.ics");
        else {
            boolean android = Site.android(ctx), moon = allMoon(ms);
            String days = days(ms);
            StringBuilder b = new StringBuilder(8192);
            b.append("<h1>").append(esc(title)).append("</h1><p class=\"mute\">A trip from SunWhere</p>");
            if (!days.isEmpty()) b.append("<p class=\"lead\">").append(days).append("</p>");
            b.append("<p class=\"cnt\">").append(counts(ms)).append("</p>").append(times(ms)).append("<div class=\"keys\">");
            if (android) b.append(Site.key(Site.open(app, cfg.publicUrl + self + "#get"), "Open in SunWhere", true));
            if (ms.stream().anyMatch(m -> m.ahead(now))) b.append(Site.key(self + "/all.ics", "Add to calendar", !android));
            b.append("</div><h2>The shots</h2>");
            String over = Plan.all(ms);
            if (over != null) b.append("<div class=\"over\">").append(over).append("</div>");
            int i = 0;
            for (Moment m : ms) shot(b, m, ++i, false, true, now, self + "/shot/" + m.n + ".ics", android ? Site.open("shot?d=" + m.shot.code, cfg.publicUrl + self + "#get") : null, false);
            b.append(Site.getApp(ctx, "Plan your own", false));
            String said = Say.count(ms.size(), "shot") + (days.isEmpty() ? "" : ", " + days.replace('\u00a0', ' '));
            p = site.new Page(title, said, null).noindex();
            p.css = moon ? "mo" : "";
            p.body = b.toString();
            p.foot = level(moon);
            p.imageAlt = title.equals(said) ? title : title + ". " + said;
            p.imageW = LinkCard.W;
            p.imageH = LinkCard.H;
        }
        p.path = self;
        p.image = self + ".jpg?v=" + version(title, ms);
        p.foot += "<p>This link keeps " + (ms.size() == 1 ? "the shot, where to stand and the time," : "the shots, where to stand and the times,") + " until nobody has opened it for " + Links.KEPT_DAYS + " days.</p>";
        return p;
    }

    /** The calendar of one of its shots (from 1) or of all; null when there is no moment to put in one. */
    byte[] calendar(Links.Link l, int n) {
        String url = cfg.publicUrl + "/s/" + l.id();
        List<Moment> ms = moments(l, System.currentTimeMillis());
        return calendar(ms, n, l.id(), ms.size() == 1 ? url : url + "#s", true, l.created());
    }

    /** An address that is no link's (any more): said as /s/ says it when there is no shot in it. */
    Site.Page noLink(Context ctx) {
        Site.Page p = site.new Page("A shot from SunWhere", "This link has no shot in it.", null).noindex();
        p.body = "<h1>A shot from SunWhere</h1><p class=\"lead\">" + NO_SHOT + "</p><div class=\"keys\">" + Site.key("/#guides", "See the guides", true) + "</div>" + Site.getApp(ctx, "Get the app", false);
        return p;
    }

    private static final String NO_SHOT = "This link has no shot in it. Ask the person who sent it to share the shot again.";

    /** /s/#CODE: the code never reaches the server, so the page's one script reads it here and fills in the shot. */
    Site.Page handOver(Context ctx) {
        boolean android = Site.android(ctx);
        Site.Page p = site.new Page("A shot from SunWhere", "Where to stand and when, for the sun or the moon in a photo.", null).noindex();
        p.image = "/sky/s4.jpg";
        p.imageAlt = "The sun over a tower";
        p.script = JS;
        p.body = "<h1 id=\"title\">A shot from SunWhere</h1><p class=\"mute\" id=\"sub\">Open it in the app to see where to stand, and when.</p>"
                + "<div class=\"keys\" id=\"keys\">" + (android ? "<a class=\"key main\" id=\"open\" href=\"#get\">Open in SunWhere</a>" : "") + "</div>"
                + "<article class=\"shot\" id=\"shot\" hidden><p class=\"time\" id=\"time\"></p><p class=\"day\" id=\"day\"></p><p class=\"kind\" id=\"kind\"></p><p class=\"stand\" id=\"stand\"></p>"
                + "<p class=\"again\" id=\"zone\"></p><div class=\"keys\"><a class=\"key\" id=\"go\" href=\"#get\">Directions</a><a class=\"key" + (android ? "" : " main") + "\" id=\"ics\" href=\"#get\">Add to calendar</a></div>"
                + "<p class=\"links\"><a id=\"look\" href=\"#get\">Look from there in Street View</a> · <a id=\"map\" href=\"#get\">Open on a map</a></p></article>"
                + "<div id=\"none\" hidden><p class=\"lead\">" + NO_SHOT + "</p><div class=\"keys\">" + Site.key("/#guides", "See the guides", true) + "</div></div>"
                + "<noscript><p class=\"lead\">Turn on JavaScript to see this shot, or open the link in SunWhere.</p></noscript>"
                + Site.getApp(ctx, "Get the app", false);
        return p;
    }
}
