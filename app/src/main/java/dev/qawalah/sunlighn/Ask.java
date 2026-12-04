package dev.qawalah.sunlighn;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 5.0 (owner: "implement all": one question on Home instead of four cards): "What do you want to shoot?" in your own
 * words, sent to the mode that answers it. "now" is Now; a city with days or dates is the AI planner; a street is Line
 * up a street; anything else is a subject, for Find the spot. Plain Java, tested ({@code AskTest}).
 */
final class Ask {
    static final int FIND = 0, LINE = 1, PLAN = 2, NOW = 3;

    /** Where the words go, and what was read from them. */
    static final class Route {
        int mode = FIND;
        /** The place to search for (FIND, LINE), or the city (PLAN). */
        String query = "";
        /** PLAN: the first day (midnight, ms; 0: not said) and how many days (0: not said). */
        long firstDay;
        int days;
        /** The moon was named ("the moon over …", "moonrise"); else the sun. */
        boolean moon;
        /** Sunset (or moonset) asked: Spots.SETS; sunrise: Spots.RISES; else Spots.ANY. */
        int light = Spots.ANY;
    }

    private static final Pattern LIGHT = Pattern.compile(
            "\\b(with|behind|over|at|and|in)?\\s*(the\\s+)?(sunset|sunrise|moonset|moonrise|golden hour|blue hour|full moon|moon|sun|night|dusk|dawn)\\b");

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final Pattern NOW_WORDS = Pattern.compile("^(now|right now|here|here now|live|the light now|what now)\\??$");
    private static final Pattern STREET = Pattern.compile(
            "\\b(street|st|road|rd|avenue|ave|boulevard|blvd|lane|ln|way|drive|dr|alley|corniche|promenade|highway)\\b\\.?");
    private static final Pattern DAYS = Pattern.compile("\\b(\\d{1,2})\\s*(days?|nights?)\\b");
    private static final Pattern MONTH_DATE = Pattern.compile(
            "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2})(?:\\s*(?:to|-|–|until)\\s*(?:(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?\\s+)?(\\d{1,2}))?");
    private static final Pattern DATE_MONTH = Pattern.compile(
            "\\b(\\d{1,2})(?:\\s*(?:to|-|–|until)\\s*(\\d{1,2}))?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\b");
    private static final Pattern TRIP = Pattern.compile("\\b(trip|visit|visiting|holiday|vacation|weekend|plan|tour|week)\\b");
    private static final Pattern FILLER = Pattern.compile(
            "\\b(a |my |the )?(trip|visit|visiting|holiday|vacation|weekend|plan|tour|in|to|at|for|from|on|next|this|week|shots?|photos?|of|until|and)\\b");

    private Ask() { }

    static Route route(String words, long now, TimeZone tz) {
        Route r = new Route();
        String raw = words == null ? "" : words.trim();
        String w = raw.toLowerCase(Locale.ROOT);
        if (NOW_WORDS.matcher(w).matches() || w.isEmpty()) {
            r.mode = NOW;
            return r;
        }
        Calendar today = Calendar.getInstance(tz);
        today.setTimeInMillis(now);
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        String rest = w;
        boolean dated = false;
        Matcher m = MONTH_DATE.matcher(w);
        Matcher d = DATE_MONTH.matcher(w);
        if (m.find()) {
            int month = month(m.group(1));
            int from = Integer.parseInt(m.group(2));
            int toMonth = m.group(3) != null ? month(m.group(3)) : month;
            int to = m.group(4) != null ? Integer.parseInt(m.group(4)) : from;
            setDates(r, today, month, from, toMonth, to);
            rest = rest.replace(m.group(), " ");
            dated = true;
        } else if (d.find()) {
            int month = month(d.group(3));
            int from = Integer.parseInt(d.group(1));
            int to = d.group(2) != null ? Integer.parseInt(d.group(2)) : from;
            setDates(r, today, month, from, month, to);
            rest = rest.replace(d.group(), " ");
            dated = true;
        }
        Matcher n = DAYS.matcher(rest);
        if (n.find()) {
            r.days = Math.max(1, Math.min(14, Integer.parseInt(n.group(1))));
            rest = rest.replace(n.group(), " ");
            dated = true;
        }
        if (dated || TRIP.matcher(w).find() && !STREET.matcher(w).find()) {
            r.mode = PLAN;
            if (r.firstDay == 0 && w.contains("tomorrow")) r.firstDay = today.getTimeInMillis() + 86_400_000L;
            rest = rest.replace("tomorrow", " ").replace("today", " ");
            r.query = cityOf(raw, rest);
            return r;
        }
        r.mode = STREET.matcher(w).find() ? LINE : FIND;
        // "Burj Khalifa at sunset": the light is read, and the search is for the place alone
        Matcher l = LIGHT.matcher(w);
        StringBuilder place = new StringBuilder();
        int last = 0;
        while (l.find()) {
            String what = l.group(3);
            if (what.startsWith("moon") || what.equals("full moon") || what.equals("night")) r.moon = true;
            if (what.endsWith("set") || what.equals("dusk")) r.light = Spots.SETS;
            if (what.endsWith("rise") || what.equals("dawn")) r.light = Spots.RISES;
            place.append(raw, last, l.start());
            last = l.end();
        }
        place.append(raw.substring(last));
        String q = place.toString().replaceAll("[,;:!?]+\\s*$", "").replaceAll("\\s+", " ").trim()
                .replaceFirst("(?i)^(over|behind|with|at|and|in|on|of|from)\\s+", "").replaceFirst("(?i)\\s+(at|with|and|in|on|of)$", "");
        r.query = q.isEmpty() ? raw : q;
        return r;
    }

    /** The words left once the dates and the filler went, in the case they were typed. */
    private static String cityOf(String raw, String rest) {
        String left = FILLER.matcher(rest).replaceAll(" ").replaceAll("[,.;:!?]", " ").replaceAll("\\s+", " ").trim();
        if (left.isEmpty()) return "";
        int at = raw.toLowerCase(Locale.ROOT).indexOf(left);
        return at >= 0 ? raw.substring(at, at + left.length()) : capitalise(left);
    }

    private static String capitalise(String s) {
        StringBuilder b = new StringBuilder();
        for (String part : s.split(" ")) {
            if (part.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return b.toString();
    }

    private static int month(String s) {
        String k = s.substring(0, 3);
        for (int i = 0; i < 12; i++) if (MONTHS[i].equals(k)) return i;
        return 0;
    }

    /** The days asked, in the coming year: a date already past is next year's. */
    private static void setDates(Route r, Calendar today, int month, int from, int toMonth, int to) {
        Calendar a = (Calendar) today.clone();
        a.set(Calendar.MONTH, month);
        a.set(Calendar.DAY_OF_MONTH, Math.max(1, Math.min(from, a.getActualMaximum(Calendar.DAY_OF_MONTH))));
        if (a.before(today)) a.add(Calendar.YEAR, 1);
        Calendar b = (Calendar) a.clone();
        if (toMonth != month) {
            b.set(Calendar.MONTH, toMonth);
            if (toMonth < month) b.add(Calendar.YEAR, 1);
        }
        b.set(Calendar.DAY_OF_MONTH, Math.max(1, Math.min(to, b.getActualMaximum(Calendar.DAY_OF_MONTH))));
        if (b.before(a)) b = (Calendar) a.clone();
        r.firstDay = a.getTimeInMillis();
        r.days = (int) Math.max(1, Math.min(14, Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86_400_000.0) + 1));
    }
}
