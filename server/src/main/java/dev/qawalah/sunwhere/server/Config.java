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
    public int claudePerAccount = 60, claudePerAddress = 20, claudePerDay = 600;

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

    private static String trimSlash(String s) {
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
