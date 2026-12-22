package dev.qawalah.sunwhere.server;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Locale;

/**
 * A shot's time zone (0.11): what the app sent with it; for older guides one background question to Open-Meteo (the app's own
 * free service) with the place rounded to 0.1 degree, kept for that square. Until it is known a page says UTC.
 */
final class Zones {
    /** Asks for the zone id at a (rounded) place; null when it cannot say. */
    interface Lookup { String at(double lat, double lon) throws Exception; }

    private final WebCache cache;
    private final Lookup lookup;
    private final RateLimit limits;

    Zones(WebCache cache, Lookup lookup, RateLimit limits) {
        this.cache = cache;
        this.lookup = lookup;
        this.limits = limits;
    }

    /** A zone id as the app sends it, or null when Java does not know it. */
    static ZoneId clean(String id) {
        if (id == null || id.isBlank() || id.length() > 60) return null;
        try {
            return ZoneId.of(id.trim());
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    /** {@code keep}: may the square be written down (a published guide); a shared link's is only remembered while running. */
    ZoneId of(String sent, double lat, double lon, boolean keep) {
        ZoneId z = clean(sent);
        if (z != null) return z;
        double la = Math.round(lat * 10) / 10.0, lo = Math.round(lon * 10) / 10.0;
        WebCache.Job job = lookup == null ? null : () -> {
            // links anyone can make up have their own, smaller share, so they never use up the guides'
            if (!(keep ? limits.allow("zones", 500, App.DAY) : limits.allow("zones-shared", 100, App.DAY))) return null;
            ZoneId found = clean(lookup.at(la, lo));
            return found == null ? null : found.getId();
        };
        return clean(cache.get(String.format(Locale.ROOT, "zone:%.1f,%.1f", la, lo), keep, job));
    }

    /** Open-Meteo, no key, no contact details sent. */
    static Lookup openMeteo() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        ObjectMapper json = new ObjectMapper();
        return (lat, lon) -> {
            HttpRequest r = HttpRequest.newBuilder(URI.create(String.format(Locale.ROOT,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&timezone=auto&forecast_days=1", lat, lon)))
                    .timeout(Duration.ofSeconds(12)).header("User-Agent", "SunWhere-server").build();
            HttpResponse<String> a = http.send(r, HttpResponse.BodyHandlers.ofString());
            return a.statusCode() == 200 ? json.readTree(a.body()).path("timezone").asText(null) : null;
        };
    }
}
