package dev.qawalah.sunwhere.server;

import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Server 0.4 (owner, 2026-12-05: "make the server store cities generated graphics, and be the server for the satellite
 * layout, for faster connections, and pictures of monuments; fall back is online fetching"). Three shared stores:
 * <ul>
 *   <li><b>Satellite tiles</b>: the app's Satellite look through the server, fetched from MapTiler with the server's key
 *   and passed straight on: never kept (owner: the whole world would be about 20 PB). Fetches are capped a day ({@code TILE_UPSTREAM_DAY}) to stay under the key's monthly quota; past it the server
 *   says so in {@code /api/mirror} and the phones go to MapTiler themselves.</li>
 *   <li><b>City covers</b>: the cover Claude drew on one phone (a PNG), for every phone. The first sent is the city's
 *   for good: nobody replaces it (the admin can remove it, and the next phone draws it again).</li>
 *   <li><b>Landmark photos</b>: the photo a phone found (Wikipedia, Commons), cut and graded, with its credit, by the
 *   app's landmark key. The first kept; the admin can remove one.</li>
 * </ul>
 * Neither reading nor sending needs an account; sending is limited per address. Everything here is a cache: the phone works without it.
 */
final class Mirror {
    static final Pattern COVER = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}-]{0,79}");
    static final Pattern LANDMARK = Pattern.compile("[\\p{L}\\p{N}-]{1,40}_-?\\d{1,6}_-?\\d{1,6}");
    static final int COVER_BYTES = 1_500_000, LANDMARK_BYTES = 1_000_000, TILE_BYTES = 2_000_000;

    private final App app;
    private final Config cfg;
    private final Path covers, landmarks;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private final ConcurrentHashMap<String, CompletableFuture<byte[]>> fetching = new ConcurrentHashMap<>();
    private final Object dayLock = new Object();
    private LocalDate day = LocalDate.now(ZoneOffset.UTC);
    private int upstreamToday;
    /** Tiles served today (for the admin page). */
    final AtomicLong tilesServed = new AtomicLong();

    Mirror(App app, Config cfg) throws IOException {
        this.app = app;
        this.cfg = cfg;
        Path root = cfg.dataDir.resolve("mirror");
        covers = root.resolve("covers");
        landmarks = root.resolve("landmarks");
        Files.createDirectories(covers);
        Files.createDirectories(landmarks);
    }

    /** True while the server will serve satellite tiles (a key, and today's fetches under the cap). */
    boolean satellite() {
        if (cfg.mapTilerKey.isEmpty()) return false;
        synchronized (dayLock) {
            roll();
            return upstreamToday < cfg.tileUpstreamDay;
        }
    }

    private void roll() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (!today.equals(day)) {
            day = today;
            upstreamToday = 0;
            tilesServed.set(0);
        }
    }

    void routes(Javalin web) {
        web.get("/api/mirror", ctx -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("satellite", satellite());
            m.put("covers", true);
            m.put("landmarks", true);
            ctx.header("Cache-Control", "no-store").json(m);
        });

        web.get("/tiles/sat/{z}/{x}/{file}", this::tile);

        web.get("/api/covers/{slug}", ctx -> {
            String slug = coverSlug(ctx);
            Path p = covers.resolve(slug + ".png");
            if (!Files.isRegularFile(p)) throw ApiError.notFound();
            ctx.contentType("image/png").header("Cache-Control", "public, max-age=3600").result(Files.readAllBytes(p));
        });
        web.put("/api/covers/{slug}", ctx -> {
            String slug = coverSlug(ctx);
            limit(ctx);
            byte[] b = ctx.bodyAsBytes();
            if (b.length > COVER_BYTES || !App.isPng(b)) throw ApiError.bad("A cover must be a PNG of at most 1.5 MB.");
            Path p = covers.resolve(slug + ".png");
            if (!Files.isRegularFile(p)) App.write(p, b);   // the first is the city's for good (owner: nobody changes it)
            ctx.status(204);
        });

        web.get("/api/landmarks/{key}", ctx -> {
            String key = landmarkKey(ctx);
            Path p = landmarks.resolve(key + ".jpg");
            if (!Files.isRegularFile(p)) throw ApiError.notFound();
            ctx.contentType("image/jpeg").header("Cache-Control", "public, max-age=86400")
                    .header("X-Credit", URLEncoder.encode(read(landmarks.resolve(key + ".txt")), StandardCharsets.UTF_8))
                    .result(Files.readAllBytes(p));
        });
        web.put("/api/landmarks/{key}", ctx -> {
            String key = landmarkKey(ctx);
            limit(ctx);
            byte[] b = ctx.bodyAsBytes();
            if (b.length > LANDMARK_BYTES || !App.isJpeg(b)) throw ApiError.bad("A landmark photo must be a JPEG of at most 1 MB.");
            String credit = URLDecoder.decode(String.valueOf(ctx.header("X-Credit")), StandardCharsets.UTF_8).trim();
            if (credit.isEmpty() || "null".equals(credit) || credit.length() > 300)
                throw ApiError.bad("A landmark photo needs its credit (X-Credit, at most 300 characters).");
            Path p = landmarks.resolve(key + ".jpg");
            if (Files.isRegularFile(p)) {               // the first is kept: the same landmark from many phones
                ctx.status(204);
                return;
            }
            App.write(landmarks.resolve(key + ".txt"), credit.getBytes(StandardCharsets.UTF_8));
            App.write(p, b);
            ctx.status(204);
        });

        web.delete("/api/admin/covers/{slug}", ctx -> {
            app.requireAdmin(ctx);
            String slug = coverSlug(ctx);
            if (!Files.deleteIfExists(covers.resolve(slug + ".png"))) throw ApiError.notFound();
            ctx.status(204);
        });
        web.delete("/api/admin/landmarks/{key}", ctx -> {
            app.requireAdmin(ctx);
            String key = landmarkKey(ctx);
            if (!Files.deleteIfExists(landmarks.resolve(key + ".jpg"))) throw ApiError.notFound();
            Files.deleteIfExists(landmarks.resolve(key + ".txt"));
            ctx.status(204);
        });
    }

    /** Sending needs no account (owner): limited per address instead. */
    private void limit(Context ctx) {
        if (!app.limits.allow("mirror:" + app.ip(ctx), 200, App.DAY)) throw ApiError.tooMany();
    }

    private static String coverSlug(Context ctx) {
        String s = ctx.pathParam("slug");
        if (s.endsWith(".png")) s = s.substring(0, s.length() - 4);
        if (!COVER.matcher(s).matches()) throw ApiError.notFound();
        return fileName(s);
    }

    private static String landmarkKey(Context ctx) {
        String s = ctx.pathParam("key");
        if (s.endsWith(".jpg")) s = s.substring(0, s.length() - 4);
        if (!LANDMARK.matcher(s).matches()) throw ApiError.notFound();
        return fileName(s);
    }

    /** A name safe on any file system whatever the JVM's file name encoding (a POSIX locale in a container cannot write
     *  "الرياض.png"): ASCII names as they are, others as "u-" and the hex of their UTF-8. */
    static String fileName(String name) {
        if (name.matches("[A-Za-z0-9_-]+")) return name;
        StringBuilder b = new StringBuilder("u-");
        for (byte x : name.getBytes(StandardCharsets.UTF_8)) b.append(String.format("%02x", x & 0xFF));
        return b.toString();
    }

    private static String read(Path p) throws IOException {
        return Files.isRegularFile(p) ? new String(Files.readAllBytes(p), StandardCharsets.UTF_8) : "";
    }

    // ------------------------------------------------------------------ satellite tiles

    private void tile(Context ctx) throws Exception {
        int z, x, y;
        try {
            z = Integer.parseInt(ctx.pathParam("z"));
            x = Integer.parseInt(ctx.pathParam("x"));
            String f = ctx.pathParam("file");
            if (!f.endsWith(".jpg")) throw ApiError.notFound();
            y = Integer.parseInt(f.substring(0, f.length() - 4));
        } catch (NumberFormatException e) {
            throw ApiError.notFound();
        }
        if (z < 0 || z > 20 || x < 0 || y < 0 || x >= (1 << z) || y >= (1 << z)) throw ApiError.notFound();
        if (!app.limits.allow("tile:" + app.ip(ctx), 6000, App.HOUR)) throw ApiError.tooMany();
        // Passed through, never kept on the volume (owner, 2026-12-05: the whole world would be about 20 PB).
        byte[] b;
        {
            if (cfg.mapTilerKey.isEmpty()) throw new ApiError(503, "Satellite tiles are not set up on this server.");
            String k = z + "/" + x + "/" + y;
            CompletableFuture<byte[]> mine = new CompletableFuture<>();
            CompletableFuture<byte[]> other = fetching.putIfAbsent(k, mine);
            if (other != null) {
                b = other.get();                         // the same tile asked twice at once: one fetch
            } else {
                try {
                    b = fetchTile(z, x, y);
                    mine.complete(b);
                } catch (Exception e) {
                    mine.complete(null);
                    throw e;
                } finally {
                    fetching.remove(k);
                }
            }
            if (b == null) throw new ApiError(502, "The satellite tile could not be fetched.");
            tilesServed.incrementAndGet();
        }
        ctx.contentType("image/jpeg").header("Cache-Control", "public, max-age=2592000").result(b);
    }

    private byte[] fetchTile(int z, int x, int y) throws Exception {
        synchronized (dayLock) {
            roll();
            if (upstreamToday >= cfg.tileUpstreamDay) throw new ApiError(503, "Today's satellite tiles are used up: the phone fetches them itself.");
            upstreamToday++;
        }
        String url = cfg.tileUpstream.replace("{z}", "" + z).replace("{x}", "" + x).replace("{y}", "" + y)
                .replace("{key}", URLEncoder.encode(cfg.mapTilerKey, StandardCharsets.UTF_8));
        // MapTiler accepts the owner's key only with "SunWhere" in the User-Agent (3.27), as the app sends.
        HttpRequest rq = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "SunWhere-server/0.4 (https://github.com/qawalah/SunLighn)").GET().build();
        HttpResponse<byte[]> r = http.send(rq, HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() == 404 || r.statusCode() == 204) throw ApiError.notFound();
        if (r.statusCode() != 200) return null;
        byte[] b = r.body();
        if (b.length == 0 || b.length > TILE_BYTES || !(App.isJpeg(b) || App.isPng(b))) return null;
        return b;
    }

    /** For the admin page. */
    Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("satellite_on", satellite());
        synchronized (dayLock) {
            roll();
            m.put("tiles_fetched_today", upstreamToday);
        }
        m.put("tiles_served_today", tilesServed.get());
        m.put("covers", count(covers, ".png"));
        m.put("landmark_photos", count(landmarks, ".jpg"));
        return m;
    }

    private static long count(Path dir, String ext) {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(ext)).count();
        } catch (IOException e) {
            return 0;
        }
    }
}
