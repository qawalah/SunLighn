package dev.qawalah.sunwhere.server;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * A shot at a time, ready to be said on a page (0.11): its next time (its own while that is ahead, else the next day that gives
 * the same picture), where the body is then, and the days that repeat it.
 */
final class Moment {
    static final int AGAIN_DAYS = 400;

    final Shot shot;
    /** The place in the guide's list, from 1: the calendar's and the anchor's number. */
    final int n;
    final String title, about;
    final int photo;
    final ZoneId zone;
    /** The time the page leads with, or 0 when nothing is known yet (a line with no time, not worked out). */
    long at;
    /** The shot's own time is over and {@link #at} is the next day like it. */
    boolean next;
    /** The shot's own time is over and no other is known (yet). */
    boolean over;
    double alt, az, lit;
    boolean rising;
    /** Runs of days in a row {first, last} with the same picture, from now on; null until worked out. */
    List<long[]> runs;

    Moment(Shot shot, int n, String title, String about, int photo, ZoneId zone, WebCache cache, boolean keep, long now) {
        this.shot = shot;
        this.n = n;
        this.title = title;
        this.about = about;
        this.photo = photo;
        this.zone = zone;
        if (shot == null) return;
        long[] times = again(cache, shot, keep, now);
        if (times != null) runs = runs(times, now, zone, shot.moon);
        long soon = 0;
        if (times != null) for (long t : times) if (t >= now) { soon = t; break; }
        if (shot.time >= now) at = shot.time;
        else if (soon > 0) {
            at = soon;
            next = shot.time > 0;
        } else {
            at = shot.time;
            over = shot.time > 0;
        }
        if (at > 0) {
            double[] p = place(shot, shot.moon, at);
            az = p[0];
            alt = p[1];
            rising = place(shot, shot.moon, at + 240_000)[1] > alt;
            lit = shot.moon ? Astro.moonLit(at) : 1;
        } else {
            az = shot.mode == 1 ? Astro.norm360(shot.bearing() + 180) : shot.bearing();
        }
    }

    /** The subject by name, else the kind of thing it is ("the tower"). */
    String subject() {
        if (shot == null) return title;
        if (!shot.subject.isEmpty()) return shot.subject;
        if (shot.gap && !shot.things.isEmpty()) return "the gap";
        return "the " + (shot.height > 0 ? Shot.KINDS[shot.kind] : "subject");
    }

    boolean ahead(long now) { return at >= now; }

    /** "Sunset · the sun 4° up", "Moonrise · the moon 4° up, 96% lit". */
    String light() {
        String body = shot.moon ? "the moon " : "the sun ";
        return Say.side(shot.moon, alt, rising) + " · " + body + Say.up(alt) + (shot.moon ? ", " + Math.round(lit * 100) + "%\u00a0lit" : "");
    }

    static double[] place(Shot s, boolean moon, long t) {
        return moon ? Astro.moon(t, s.youLat, s.youLon) : Astro.sun(t, s.youLat, s.youLon);
    }

    // ---- the same picture again

    /** The times in the coming days that give the shot's picture, or null while they are being worked out. */
    static long[] again(WebCache cache, Shot s, boolean keep, long now) {
        String v = cache.get("again:" + Text.hash(s.code), keep, () -> {
            StringBuilder b = new StringBuilder("0");
            for (long t : repeats(s, System.currentTimeMillis())) b.append(',').append(t / 1000);
            return b.toString();
        });
        if (v == null) return null;
        String[] f = v.split(",");
        long[] out = new long[f.length - 1];
        for (int i = 1; i < f.length; i++) out[i - 1] = Long.parseLong(f[i]) * 1000;
        return out;
    }

    /**
     * Every time from now on that the body stands where it stood in the shot: the same direction (the body's own, so a shot
     * framed beside the line stays right) and within 0.75 degrees of its height; the moon at least 80% as lit. A line with
     * no time: the times the body is on it, up to 20 degrees up, the moon half lit.
     */
    static List<Long> repeats(Shot s, long now) {
        List<Long> out = new ArrayList<>();
        boolean timed = s.time > 0;
        double[] p = timed ? place(s, s.moon, s.time) : null;
        double az = timed ? p[0] : s.mode == 1 ? Astro.norm360(s.bearing() + 180) : s.bearing();
        double alt = timed ? Math.max(0, p[1]) : 10, slack = timed ? 0.75 : 10;
        double lit = !s.moon ? 0 : timed ? 0.8 * Astro.moonLit(s.time) : 0.5;
        if (timed && p[1] < -1) return out;                                      // the body was down: no picture to repeat
        for (Astro.Hit h : Astro.hitsBetween(s.moon, s.youLat, s.youLon, az, now - 3_600_000L, now + AGAIN_DAYS * App.DAY))
            if (Math.abs(h.alt - alt) <= slack && h.lit >= lit) out.add(h.timeMs);
        return out;
    }

    /** Days in a row as one run; the moon comes back to a place about once a month, so each of its days stands alone. */
    static List<long[]> runs(long[] times, long now, ZoneId z, boolean moon) {
        List<long[]> out = new ArrayList<>();
        LocalDate last = null;
        for (long t : times) {
            if (t < now) continue;
            LocalDate d = Say.day(t, z);
            if (!moon && last != null && !d.isAfter(last.plusDays(1))) out.get(out.size() - 1)[1] = t;
            else out.add(new long[]{t, t});
            last = d;
        }
        return out;
    }

    /** "every day to Jan 2, then Dec 10 to 31, 2027"; "" when the picture comes once or is not worked out. */
    String againWords(long now) {
        if (runs == null || shot.time == 0) return "";
        List<String> parts = new ArrayList<>();
        LocalDate today = Say.day(now, zone), lead = Say.day(at, zone);
        for (long[] r : runs) {
            LocalDate a = Say.day(r[0], zone), b = Say.day(r[1], zone);
            if (a.equals(b)) {
                if (!a.equals(lead)) parts.add(day(a, today) + ", " + Say.time(r[0], zone));
            } else if (!a.isAfter(lead) && !b.isBefore(lead)) {
                String to = "every day to " + day(b, today);
                if (b.toEpochDay() - lead.toEpochDay() >= 3) return to;     // 0.12: enough days; next winter's only confused
                parts.add(to);
            } else {
                parts.add(range(a, b, today));
            }
            if (parts.size() == 3) break;
        }
        if (parts.isEmpty()) return "";
        return parts.size() == 1 ? parts.get(0) : String.join(", then ", parts);
    }

    /** The year only when it is another one than the page's day. */
    private static String day(LocalDate d, LocalDate today) {
        return d.getYear() == today.getYear() || d.isBefore(today.plusDays(60)) ? Say.shortDay(d) : Say.dated(d);
    }

    private static String range(LocalDate a, LocalDate b, LocalDate today) {
        String end = a.getMonth() == b.getMonth() && a.getYear() == b.getYear() ? String.valueOf(b.getDayOfMonth()) : Say.shortDay(b);
        return Say.shortDay(a) + " to " + end + (b.getYear() == today.getYear() ? "" : ", " + b.getYear());
    }
}
