package dev.qawalah.sunwhere.server;

import java.nio.file.Path;

/** Everything the server reads from its environment. One place, so the same image runs on Fly.io or any machine. */
public final class Config {
    public int port = 8080;
    public Path dataDir = Path.of("data");
    /** Where the pages live on the web, without a trailing slash (used in links and og:image). */
    public String publicUrl = "http://localhost:8080";
    /** The page that opens a shot in the app (the existing share page). */
    public String appLink = "https://qawalah.github.io/SunLighn/s/";
    public String adminToken = "";
    /** Behind Fly's proxy (or any): take the client's address from Fly-Client-IP / X-Forwarded-For. */
    public boolean trustProxy = false;
    /** A new account's listed guides show in the city pages only after this many seconds (a hold against spam). */
    public long holdSeconds = 600;
    public int reportsToHide = 3;
    public boolean backups = true;
    /** 0.4: the MapTiler key for the satellite tiles the server keeps (empty: the phones fetch them themselves). */
    public String mapTilerKey = "";
    /** Where a satellite tile comes from; {z} {x} {y} {key} are filled in. */
    public String tileUpstream = "https://api.maptiler.com/maps/satellite/256/{z}/{x}/{y}.jpg?key={key}";
    /** The tile cache's cap on the volume, and the tiles fetched from MapTiler a day (under the key's monthly quota). */
    public long tileCacheMb = 0;           // 0: no cap (owner, 2026-12-05: "don't cap the size yet")
    public int tileUpstreamDay = 3000;
    /** Each day from this hour (UTC) the fetches the phones left unused fill the cache; the world to this zoom. */
    public boolean seed = true;
    public int seedHour = 22;
    public int seedMaxZoom = 12;

    public static Config fromEnv() {
        Config c = new Config();
        c.port = intEnv("PORT", c.port);
        c.dataDir = Path.of(env("DATA_DIR", "data"));
        c.publicUrl = trimSlash(env("PUBLIC_URL", c.publicUrl));
        c.appLink = env("APP_LINK", c.appLink);
        c.adminToken = env("ADMIN_TOKEN", "");
        c.trustProxy = "true".equalsIgnoreCase(env("TRUST_PROXY", "false"));
        c.holdSeconds = intEnv("HOLD_SECONDS", (int) c.holdSeconds);
        c.mapTilerKey = env("MAPTILER_KEY", "");
        c.tileUpstream = env("TILE_UPSTREAM", c.tileUpstream);
        c.tileCacheMb = intEnv("TILE_CACHE_MB", (int) c.tileCacheMb);
        c.tileUpstreamDay = intEnv("TILE_UPSTREAM_DAY", c.tileUpstreamDay);
        c.seed = !"false".equalsIgnoreCase(env("SEED", "true"));
        c.seedHour = intEnv("SEED_HOUR", c.seedHour);
        c.seedMaxZoom = Math.max(0, Math.min(20, intEnv("SEED_MAX_ZOOM", c.seedMaxZoom)));
        return c;
    }

    private static String env(String k, String d) {
        String v = System.getenv(k);
        return v == null || v.isBlank() ? d : v.trim();
    }

    private static int intEnv(String k, int d) {
        try {
            return Integer.parseInt(env(k, String.valueOf(d)));
        } catch (NumberFormatException e) {
            return d;
        }
    }

    private static String trimSlash(String s) {
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
