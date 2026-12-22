package dev.qawalah.sunwhere.server;

import java.nio.file.Path;

/** Everything the server reads from its environment. One place, so the same image runs on Fly.io or any machine. */
public final class Config {
    public int port = 8080;
    public Path dataDir = Path.of("data");
    /** Where the pages live on the web, without a trailing slash (used in links and og:image). */
    public String publicUrl = "http://localhost:8080";
    public String adminToken = "";
    /** Behind Fly's proxy (or any): take the client's address from Fly-Client-IP / X-Forwarded-For. */
    public boolean trustProxy = false;
    /** A new account's listed guides show in the city pages only after this many seconds (a hold against spam). */
    public long holdSeconds = 600;
    public int reportsToHide = 3;
    public boolean backups = true;
    /** Resend (resend.com) key and the From address for password reset mail; without them reset says it is not set up. */
    public String resendKey = "";
    public String mailFrom = "SunWhere <onboarding@resend.dev>";
    /** Server 0.4: the owner's Anthropic key (a Fly secret); without it /api/claude says it is not set up. */
    public String anthropicKey = "";
    public String claudeUrl = "https://api.anthropic.com";
    /** Claude requests a day: per account, per address without one, and for everyone together. */
    public int claudePerAccount = 60, claudePerAddress = 10, claudePerDay = 600;
    /** 0.11: the most a day of Claude may cost, whatever the counts say. The Anthropic Console's monthly limit is the second lock. */
    public double claudeUsdPerDay = 10;
    /** 0.11: the part of a day's dollars all callers without an account may use together: an address costs a stranger nothing. */
    public double claudeShareOut = 0.4;
    /** 0.11: how long somebody's third request waits for one of their two places. */
    public long claudeWaitMs = 45_000;
    /** 0.11: the models an app of ours has asked for; another is refused. */
    public java.util.Set<String> claudeModels = java.util.Set.of("claude-opus-5-5");
    /** 0.11: a report helps to hide something only from an account at least this old (0: from any). */
    public long reportAgeSeconds = 7 * 86400L;
    /** 0.11: the header the proxy in front puts the phone's address in (with TRUST_PROXY). */
    public String clientIpHeader = "Fly-Client-IP";
    /** 0.11: the room an account's pictures have, and the free disk below which none are taken. */
    public long bytesPerAccount = 200_000_000, minFreeBytes = 100_000_000;

    /** 0.11: asks a place's time zone for guides that came without one; null (the tests, ZONE_LOOKUP=off): never asks. */
    Zones.Lookup zoneLookup;

    public static Config fromEnv() {
        Config c = new Config();
        c.port = intEnv("PORT", c.port);
        c.dataDir = Path.of(env("DATA_DIR", "data"));
        c.publicUrl = trimSlash(env("PUBLIC_URL", c.publicUrl));
        c.adminToken = env("ADMIN_TOKEN", "");
        c.trustProxy = "true".equalsIgnoreCase(env("TRUST_PROXY", "false"));
        c.resendKey = env("RESEND_API_KEY", "");
        c.mailFrom = env("MAIL_FROM", c.mailFrom);
        c.anthropicKey = env("ANTHROPIC_API_KEY", "");
        c.claudeUrl = trimSlash(env("CLAUDE_URL", c.claudeUrl));
        c.claudePerAccount = intEnv("CLAUDE_PER_ACCOUNT", c.claudePerAccount);
        c.claudePerAddress = intEnv("CLAUDE_PER_ADDRESS", c.claudePerAddress);
        c.claudePerDay = intEnv("CLAUDE_PER_DAY", c.claudePerDay);
        c.claudeUsdPerDay = numEnv("CLAUDE_USD_PER_DAY", c.claudeUsdPerDay);
        c.claudeModels = java.util.Set.copyOf(java.util.List.of(env("CLAUDE_MODELS", String.join(",", c.claudeModels)).split("\\s*,\\s*")));
        c.reportAgeSeconds = Math.round(numEnv("REPORT_AGE_DAYS", c.reportAgeSeconds / 86400.0) * 86400);
        c.clientIpHeader = env("CLIENT_IP_HEADER", c.clientIpHeader);
        c.holdSeconds = intEnv("HOLD_SECONDS", (int) c.holdSeconds);
        c.zoneLookup = "off".equalsIgnoreCase(env("ZONE_LOOKUP", "on")) ? null : Zones.openMeteo();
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

    private static double numEnv(String k, double d) {
        try {
            double v = Double.parseDouble(env(k, String.valueOf(d)));
            return v >= 0 && v < 1e9 ? v : d;
        } catch (NumberFormatException e) {
            return d;
        }
    }

    private static String trimSlash(String s) {
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
