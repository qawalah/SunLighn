package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static dev.qawalah.sunwhere.server.Text.esc;

/** What every public page shares (0.11): the frame, the head, the footer, Get the app, the style sheet, fonts and icons, the headers. */
final class Site {
    static final String GET = "https://github.com/qawalah/SunLighn/releases/latest";
    private static final String PACKAGE = "dev.qawalah.sunlighn";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Config cfg;
    private final byte[] css = resource("/site.css");
    private final String cssVersion = Text.hash(new String(css, StandardCharsets.UTF_8)).substring(0, 10);

    Site(Config cfg) { this.cfg = cfg; }

    static byte[] resource(String name) {
        try (InputStream in = Site.class.getResourceAsStream(name)) {
            if (in == null) throw new IllegalStateException(name + " is missing");
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- files

    private static final Set<String> FONTS = Set.of("IBMPlexSans-Regular-Latin1.woff2", "IBMPlexSans-SemiBold-Latin1.woff2", "IBMPlexSans-Bold-Latin1.woff2",
            "IBMPlexSans-Regular-Latin2.woff2", "IBMPlexSans-SemiBold-Latin2.woff2", "IBMPlexSans-Bold-Latin2.woff2",
            "IBMPlexSansArabic-Regular.woff2", "IBMPlexSansArabic-SemiBold.woff2", "IBMPlexSansArabic-Bold.woff2");

    void routes(Javalin web) {
        String year = "public, max-age=31536000, immutable", week = "public, max-age=604800";
        Pages.both(web, "/site.css", ctx -> file(ctx, css, "text/css; charset=utf-8", year));
        Pages.both(web, "/f/OFL.txt", ctx -> file(ctx, resource("/fonts/OFL.txt"), "text/plain; charset=utf-8", week));
        Pages.both(web, "/f/{name}", ctx -> {
            String n = ctx.pathParam("name");
            if (!FONTS.contains(n)) throw ApiError.notFound();
            file(ctx, resource("/fonts/" + n), "font/woff2", year);
        });
        Pages.both(web, "/favicon.svg", ctx -> file(ctx, resource("/favicon.svg"), "image/svg+xml", week));
        Pages.both(web, "/icon.png", ctx -> file(ctx, resource("/icon.png"), "image/png", week));
        Pages.both(web, "/favicon.ico", ctx -> file(ctx, resource("/icon.png"), "image/png", week));
    }

    static void file(Context ctx, byte[] b, String type, String cache) {
        ctx.contentType(type).header("Cache-Control", cache).header("X-Content-Type-Options", "nosniff").result(b);
    }

    // ---- who is reading

    static boolean android(Context ctx) { return agent(ctx).contains("Android"); }

    static boolean apple(Context ctx) { return agent(ctx).matches("(?s).*(iPhone|iPad|iPod).*"); }

    private static String agent(Context ctx) {
        String u = ctx.header("User-Agent");
        return u == null ? "" : u;
    }

    /** An address that opens the app on Android, or lands on {@code fallback} when it is not there. No script. */
    static String open(String hostAndQuery, String fallback) {
        return "intent://" + hostAndQuery + "#Intent;scheme=sunwhere;package=" + PACKAGE + ";S.browser_fallback_url=" + Text.url(fallback) + ";end";
    }

    // ---- a page

    /** What a page says about itself. */
    final class Page {
        String title, desc, path, type = "website", image, imageAlt = "", body = "", css = "", script, noindex;
        int imageW = 1200, imageH = 675;
        boolean smallImage;
        Object data, trail;

        Page(String title, String desc, String path) {
            this.title = title;
            this.desc = desc;
            this.path = path;
        }

        Page noindex() {
            noindex = "noindex";
            return this;
        }

        String html(Context ctx) {
            StringBuilder b = new StringBuilder(8192);
            b.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                    .append("<title>").append(esc(title)).append("</title>").append("<meta name=\"description\" content=\"").append(esc(desc)).append("\">");
            if (noindex != null) b.append("<meta name=\"robots\" content=\"noindex\">");
            else b.append("<link rel=\"canonical\" href=\"").append(esc(cfg.publicUrl + path)).append("\">");
            meta(b, "og:site_name", "SunWhere");
            meta(b, "og:type", type);
            meta(b, "og:title", title);
            meta(b, "og:description", desc);
            if (path != null) meta(b, "og:url", cfg.publicUrl + path);
            if (image != null) {
                meta(b, "og:image", cfg.publicUrl + image);
                meta(b, "og:image:width", String.valueOf(imageW));
                meta(b, "og:image:height", String.valueOf(imageH));
                meta(b, "og:image:alt", imageAlt);
            }
            b.append("<meta name=\"twitter:card\" content=\"").append(image == null || smallImage ? "summary" : "summary_large_image").append("\">");
            b.append("<meta name=\"theme-color\" media=\"(prefers-color-scheme:light)\" content=\"#ECEBE7\"><meta name=\"theme-color\" media=\"(prefers-color-scheme:dark)\" content=\"#121722\">")
                    .append("<link rel=\"icon\" href=\"/favicon.svg\" type=\"image/svg+xml\"><link rel=\"apple-touch-icon\" href=\"/icon.png\">")
                    .append("<link rel=\"stylesheet\" href=\"/site.css?v=").append(cssVersion).append("\">");
            if (noindex == null) {
                ld(b, data);
                ld(b, trail);
            }
            b.append("</head><body").append(css.isEmpty() ? "" : " class=\"" + css + "\"").append("><div class=\"disc\"></div><div class=\"page\"><header class=\"top\"><a class=\"brand\" href=\"/\">")
                    .append("<svg width=\"30\" height=\"20\" viewBox=\"0 0 30 20\" aria-hidden=\"true\"><path d=\"M3 17 23 6\" stroke=\"currentColor\" stroke-width=\"1.6\"/><circle cx=\"3\" cy=\"17\" r=\"2.8\" fill=\"currentColor\"/><circle cx=\"12\" cy=\"12\" r=\"2.8\" fill=\"currentColor\"/><circle cx=\"23.5\" cy=\"5.7\" r=\"5.3\" fill=\"var(--sun)\"/></svg>SunWhere</a></header><main>")
                    .append(body).append("</main>");
            footer(b);
            b.append("</div>");
            if (script != null) b.append("<script>").append(script).append("</script>");
            return b.append("</body></html>").toString();
        }

        /** Extra words and links for the footer, before the site's own. */
        String foot = "", footLinks = "";

        private void footer(StringBuilder b) {
            b.append("<footer>").append(foot).append("<p>SunWhere: where to stand, and when, for the sun or the moon in your photo.</p><nav aria-label=\"SunWhere\"><a href=\"")
                    .append(body.contains("id=\"get\"") ? "#get" : "/#get").append("\">Get the app</a><a href=\"/#cities\">Cities</a>").append(footLinks).append("</nav></footer>");
        }
    }

    private static void meta(StringBuilder b, String name, String value) {
        b.append("<meta property=\"").append(name).append("\" content=\"").append(esc(value)).append("\">");
    }

    /** JSON-LD that cannot end its own script element, whatever a title holds. */
    private static void ld(StringBuilder b, Object data) {
        if (data == null) return;
        b.append("<script type=\"application/ld+json\">").append(json(data)).append("</script>");
    }

    static String json(Object data) {
        try {
            return JSON.writeValueAsString(data).replace("&", "\\u0026").replace("<", "\\u003c").replace(">", "\\u003e").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Get the app: where it is and what it does; on an iPhone, that there is none. */
    static String getApp(Context ctx, String title, boolean main) {
        StringBuilder b = new StringBuilder("<section class=\"app\" id=\"get\"><h2>").append(esc(title)).append("</h2>");
        if (apple(ctx)) return b.append("<p>SunWhere is an Android app. There is no iPhone app yet. You can read every guide here.</p></section>").toString();
        return b.append("<p>SunWhere tells you where to stand and when the sun or the moon sits exactly behind what you photograph. Free, for Android.</p>")
                .append("<a class=\"key one").append(main ? " main" : "").append("\" href=\"").append(GET).append("\" rel=\"noopener\">Get SunWhere for Android</a>")
                .append("<p class=\"small\">On that page, download the file that ends in .apk, then open it. Android asks once if your browser may install apps. Already have SunWhere? Get the newest version there, so links open in the app.</p></section>").toString();
    }

    /** Sends a page with the headers every public page has; {@code scriptHash} lets the page's one script run. */
    static void send(Context ctx, Page p, String cache) {
        String script = "";
        if (p.script != null) script = " script-src 'sha256-" + sha256(p.script) + "';";
        ctx.header("Content-Security-Policy", "default-src 'none';" + script + " img-src 'self'; font-src 'self'; style-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'")
                .header("X-Content-Type-Options", "nosniff").header("Referrer-Policy", "strict-origin-when-cross-origin").header("Vary", "User-Agent")
                .header("Cache-Control", cache).contentType("text/html; charset=utf-8").result(p.html(ctx));
    }

    private static String sha256(String s) {
        try {
            return java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String key(String href, String words, boolean main) {
        return "<a class=\"key" + (main ? " main" : "") + "\" href=\"" + esc(href) + "\">" + esc(words) + "</a>";
    }
}
