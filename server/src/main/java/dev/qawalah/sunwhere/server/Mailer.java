package dev.qawalah.sunwhere.server;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.BiConsumer;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Sends the one kind of mail the server has: a password reset code. Through Resend's HTTP API (RESEND_API_KEY, MAIL_FROM). */
final class Mailer {
    /** Tests put a function here to read what would be sent instead of sending it. */
    static BiConsumer<String, String> sink;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Config cfg;

    Mailer(Config cfg) { this.cfg = cfg; }

    boolean ready() { return sink != null || !cfg.resendKey.isEmpty(); }

    /** 0.11: whether mail reaches people: the default sender only reaches the address of the Resend account itself. */
    boolean works() { return sink != null || !cfg.resendKey.isEmpty() && !cfg.mailFrom.contains("@resend.dev"); }

    /** @return true when the mail was handed over */
    boolean send(String to, String subject, String text) {
        if (sink != null) {
            sink.accept(to, text);
            return true;
        }
        if (cfg.resendKey.isEmpty()) return false;
        try {
            String json = new ObjectMapper().writeValueAsString(java.util.Map.of("from", cfg.mailFrom, "to", java.util.List.of(to),
                    "subject", subject, "text", text));
            HttpRequest r = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails")).timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + cfg.resendKey).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json)).build();
            HttpResponse<String> a = HTTP.send(r, HttpResponse.BodyHandlers.ofString());
            if (a.statusCode() / 100 == 2) return true;
            Errors.add("Mail was refused: Resend answered " + a.statusCode() + ".");
            return false;
        } catch (Exception e) {
            Errors.add("Mail could not be sent: " + e.getClass().getSimpleName());
            return false;
        }
    }
}
