package dev.qawalah.sunwhere.server;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** A calendar file (RFC 5545): half an hour from the moment, a reminder 30 minutes before; the place only where the guide shows it. */
final class Ics {
    private Ics() {}

    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    record Event(String uid, String name, long at, String words, String url, Moment spot) {}

    static byte[] file(List<Event> events, long stamp) {
        StringBuilder b = new StringBuilder();
        line(b, "BEGIN:VCALENDAR");
        line(b, "VERSION:2.0");
        line(b, "PRODID:-//SunWhere//Guides//EN");
        line(b, "METHOD:PUBLISH");
        for (Event e : events) {
            line(b, "BEGIN:VEVENT");
            line(b, "UID:" + text(e.uid));
            line(b, "DTSTAMP:" + UTC.format(Instant.ofEpochSecond(stamp)));
            line(b, "DTSTART:" + UTC.format(Instant.ofEpochMilli(e.at)));
            line(b, "DTEND:" + UTC.format(Instant.ofEpochMilli(e.at + 30 * 60_000L)));
            line(b, "SUMMARY:" + text(e.name));
            line(b, "DESCRIPTION:" + text(e.words + "\n" + e.url));
            if (e.spot != null) {
                Shot s = e.spot.shot;
                line(b, "LOCATION:" + text(String.format(Locale.ROOT, "%s %s of %s (%.5f, %.5f)", Say.distance(s.distance()), Astro.compass(s.bearing() + 180),
                        e.spot.subject(), s.youLat, s.youLon)));
                line(b, String.format(Locale.ROOT, "GEO:%.6f;%.6f", s.youLat, s.youLon));
            }
            line(b, "URL:" + e.url);
            line(b, "BEGIN:VALARM");
            line(b, "ACTION:DISPLAY");
            line(b, "TRIGGER:-PT30M");
            line(b, "DESCRIPTION:" + text(e.name));
            line(b, "END:VALARM");
            line(b, "END:VEVENT");
        }
        line(b, "END:VCALENDAR");
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** A text value: backslash, semicolon, comma and line breaks escaped, so nobody's words can add a property. */
    static String text(String s) {
        return s.replace('\u00a0', ' ').replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replaceAll("\r\n|[\r\n\u2028\u2029\u0085]", "\\\\n")
                .replaceAll("\\p{Cc}", " ");
    }

    /** One content line, folded at 75 bytes without cutting a character. */
    private static void line(StringBuilder b, String s) {
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i), n = cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
            if (bytes + n > 74) {
                b.append("\r\n ");
                bytes = 1;
            }
            b.appendCodePoint(cp);
            bytes += n;
            i += Character.charCount(cp);
        }
        b.append("\r\n");
    }
}
