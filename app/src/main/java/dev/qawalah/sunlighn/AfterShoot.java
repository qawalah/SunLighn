package dev.qawalah.sunlighn;

import android.content.Context;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 6.40 (a shot was planned, reminded of and shot, and then the app never spoke of it again): "How did it come out?", once,
 * after a shot that had a reminder or is in a trip and has no photo yet: two hours after the day's last one, or the next
 * morning when that is late. A day's shots are asked about together.
 */
final class AfterShoot {
    private static final long HOUR = 3_600_000L;

    /** What to ask, and when. */
    static final class Ask {
        long at;
        final List<Trip.Line> shots = new ArrayList<>();
    }

    private AfterShoot() {}

    static boolean on(Context c) { return Notes.prefs(c).getBoolean("after_on", true); }

    private static Set<String> set(Context c, String key) { return new HashSet<>(Notes.prefs(c).getStringSet(key, new HashSet<>())); }

    /** A reminder was set for this saved line, or taken off. */
    static void reminded(Context c, String line, boolean on) {
        Set<String> s = set(c, "after_ids");
        if (on ? s.add(line) : s.remove(line)) Notes.prefs(c).edit().putStringSet("after_ids", s).apply();
    }

    /** "It didn't work out": not asked again. */
    static void done(Context c, String id) {
        Set<String> s = set(c, "after_done");
        s.add(id);
        Notes.prefs(c).edit().putStringSet("after_done", s).apply();
    }

    /** Is this shot over, planned for real, and still without its photo? */
    static boolean asks(Context c, Trip.Line l, long now) {
        return l != null && l.timeMs > 0 && l.timeMs < now && !l.todo && (l.trip != null || set(c, "after_ids").contains(l.id))
                && !set(c, "after_done").contains(l.id) && Photos.list(c, l.id).isEmpty();
    }

    /**
     * The next question from {@code lines} (each a shot to ask about), or null. {@code told}: the day last asked about
     * ({@link Notes#day}); a day more than a day and a half gone is let go. {@code quiet}: a notice was shown today.
     */
    static Ask next(List<Trip.Line> lines, long told, boolean quiet, long now) {
        Ask best = null;
        java.util.Map<Long, Ask> days = new java.util.HashMap<>();
        for (Trip.Line l : lines) {
            long day = Notes.day(l.timeMs);
            if (day <= told) continue;
            Ask a = days.get(day);
            if (a == null) days.put(day, a = new Ask());
            a.shots.add(l);
            a.at = Math.max(a.at, l.timeMs + 2 * HOUR);
        }
        for (Ask a : days.values()) {
            if (now - a.at > 36 * HOUR) continue;
            a.at = decent(Math.max(a.at, now + 60_000));
            if (quiet && Notes.day(a.at) == Notes.day(now)) a.at = morning(a.at, 1);
            a.shots.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
            if (best == null || a.at < best.at) best = a;
        }
        return best;
    }

    /** Between 9:30 in the morning and 21:30 as it is, else the next 9:30. */
    static long decent(long at) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(at);
        int m = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
        return m > 21 * 60 + 30 ? morning(at, 1) : m < 9 * 60 + 30 ? morning(at, 0) : at;
    }

    private static long morning(long at, int days) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(at);
        k.add(Calendar.DAY_OF_YEAR, days);
        k.set(Calendar.HOUR_OF_DAY, 9);
        k.set(Calendar.MINUTE, 30);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    /** The shots worth asking about, past and to come (a shot to come is asked about once it is past). */
    private static List<Trip.Line> shots(Context c, long now) {
        List<Trip.Line> out = new ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c))
            if (l.timeMs > now ? !l.todo && (l.trip != null || set(c, "after_ids").contains(l.id)) : asks(c, l, now)) out.add(l);
        return out;
    }

    static void plan(Context c, long now) {
        Ask a = on(c) && Notes.may(c) ? next(shots(c, now), Notes.prefs(c).getLong("after_told", 0), Notes.toldToday(c, now), now) : null;
        Notes.alarm(c, Notes.AFTER, a == null ? 0 : a.at);
    }

    /** The alarm went: asked, unless the photo came meanwhile or it is not the time after all. */
    static void fire(Context c, long now) {
        if (!on(c) || !Notes.may(c) || Notes.toldToday(c, now)) return;
        Ask a = next(shots(c, now), Notes.prefs(c).getLong("after_told", 0), false, now);
        if (a == null || a.at > now + 2 * 60_000) return;
        Trip.Line l = a.shots.get(a.shots.size() - 1);
        int n = a.shots.size();
        boolean today = Notes.day(l.timeMs) == Notes.day(now);
        String name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name;
        if (n == 1) Notes.show(c, Notes.AFTER, "How did " + name + " come out?", "Add the photo you took. You can publish it too.", "shot", l.id);
        else Notes.show(c, Notes.AFTER, "How did " + (today ? "today's " : "yesterday's ") + n + " shots come out?",
                "Add the photos you took. You can publish them too.", "trip", l.trip == null ? "" : l.trip);
        Notes.prefs(c).edit().putLong("after_told", Notes.day(l.timeMs)).apply();
        Notes.told(c, now);
    }
}
