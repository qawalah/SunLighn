package dev.qawalah.sunlighn;

import android.content.Context;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The AI planner (4.2, owner 2026-11-28: "you tell it the city and time of your visit and it creates a plan of shots,
 * the camera you have, how you want the shots"). Two halves:
 * <ol>
 *   <li><b>Claude</b> ({@link #ask}): reads the form and the wishes, knows the city, and names the subjects worth shooting
 *   and how each wants the light: the body, where it sits, the side, the heights, the lens. It may ask one question
 *   back, only when it must (owner: "short form plus edits, or back and forth if only required").</li>
 *   <li><b>The app</b> ({@link #assemble}): every sun and moon fact. Each idea goes through Find the spot's own sums
 *   ({@link Spots#find}) over the days of the visit, and the days are shared out so no two shots fall in the same hour.
 *   Claude never says when or where the sun is.</li>
 * </ol>
 * Sun and moon shots come as two groups (owner). Plain Java apart from {@link #ask} and {@link #plan}; tested.
 */
final class Planner {
    private Planner() {}

    static final String[] KIND_WORDS = {"person", "tree", "house", "building", "tower", "peak"};
    static final String[] SITS_WORDS = {"horizon", "middle", "on_top"};
    static final String[] LIGHT_WORDS = {"any", "sunset", "sunrise"};
    /** Two shots closer in time than this cannot both be made. */
    static final long APART = 90 * 60000L;
    static final int MAX_IDEAS = 12;

    /** What the form says. */
    static final class Request {
        String city = "";
        double lat, lon;                 // the city's middle, from the search
        long firstDay;                   // the first day, local midnight where the city is
        int days = 3;
        TimeZone tz = TimeZone.getDefault();
        Cameras.Camera camera;
        int bodies;                      // 0 the sun, 1 the moon, 2 both
        boolean drone;
        String wishes = "";
        /** Questions asked and answered so far: {question, answer}. */
        final List<String[]> answers = new ArrayList<>();
        /** A change asked of the plan before (null: a new plan), with the ideas it had. */
        String change;
        List<Idea> before;
    }

    /** One subject and how Claude would shoot it. */
    static final class Idea {
        String name = "", why = "";
        double lat, lon, height = 30;
        int kind = 3;
        boolean moon, behindYou;
        int sits = Spots.ON_TOP;         // Spots.HORIZON, MIDDLE, ON_TOP
        int light = Spots.ANY;           // Spots.ANY, SETS, RISES
        double lo = 2, hi = 8;           // the body's heights, degrees
        double lensLo = 24, lensHi = 200;
    }

    /** Claude's answer: a question to ask first, or the ideas. */
    static final class Answer {
        String question = "", note = "";
        final List<String> options = new ArrayList<>();
        final List<Idea> ideas = new ArrayList<>();
    }

    /** One shot of the plan: the idea, the day chosen, and every day it works (for Another day). */
    static final class Shot {
        final Idea idea;
        final List<Spots.Spot> days;
        int pick;
        double lens;
        Shot(Idea idea, List<Spots.Spot> days) {
            this.idea = idea;
            this.days = days;
        }
        Spots.Spot spot() { return days.get(pick); }
    }

    static final class Plan {
        final List<Shot> shots = new ArrayList<>();
        /** Ideas that do not work on these days, each with why: {name, reason}. */
        final List<String[]> leftOut = new ArrayList<>();
        String note = "";

        List<Shot> group(boolean moon) {
            List<Shot> out = new ArrayList<>();
            for (Shot s : shots) if (s.idea.moon == moon) out.add(s);
            out.sort((a, b) -> Long.compare(a.spot().timeMs, b.spot().timeMs));
            return out;
        }
    }

    // ---- the app's half: every sun and moon fact ----

    /** The question Find the spot asks, from an idea and the camera's lengths. */
    static Spots.Ask ask(Idea i, double[] lens) {
        Spots.Ask a = new Spots.Ask();
        a.behindYou = i.behindYou;
        a.sits = i.behindYou ? Spots.HEIGHT : i.sits;
        a.height = i.height;
        if (!i.behindYou && i.sits == Spots.HORIZON) {
            a.lo = FrameMath.LOWEST;
            a.hi = FrameMath.LOWEST + 1.5;
        } else {
            a.lo = Math.max(0, Math.min(40, Math.min(i.lo, i.hi)));
            a.hi = Math.max(a.lo + 0.5, Math.min(40, Math.max(i.lo, i.hi)));
        }
        a.dMin = Spots.distanceForLens(i.height, lens[0], false);
        a.dMax = Spots.distanceForLens(i.height, lens[1], false);
        return a;
    }

    /** The idea's lengths within what the camera has; the camera's own when they do not meet. */
    static double[] lenses(Idea i, double[] camera) {
        double lo = Math.max(camera[0], Math.min(i.lensLo, i.lensHi)), hi = Math.min(camera[1], Math.max(i.lensLo, i.lensHi));
        return lo <= hi ? new double[]{lo, hi} : camera.clone();
    }

    /** Every day each idea works, then one day for each, the ideas first named first, no two in the same hour and a half. */
    static Plan assemble(List<Idea> ideas, long firstDay, int days, double[] camera) {
        Plan plan = new Plan();
        List<Long> taken = new ArrayList<>();
        for (Idea i : ideas) {
            double[] lens = lenses(i, camera);
            Spots.Ask a = ask(i, lens);
            double[] works = a.works();
            if (works[0] > works[1] + 1e-6) {
                plan.leftOut.add(new String[]{i.name, "the " + body(i) + " cannot sit there at the distances your lenses frame it"});
                continue;
            }
            double minLit = i.moon ? 0.5 : 0;
            List<Spots.Spot> all = new ArrayList<>();
            if (i.light != Spots.RISES) all.addAll(Spots.find(i.moon, i.lat, i.lon, a, false, firstDay, days, minLit));
            if (i.light != Spots.SETS) all.addAll(Spots.find(i.moon, i.lat, i.lon, a, true, firstDay, days, minLit));
            all.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
            if (all.isEmpty()) {
                plan.leftOut.add(new String[]{i.name, i.moon ? "the moon is never that high and half lit on these days"
                        : "the sun never stands that way on these days"});
                continue;
            }
            int pick = -1;
            for (int k = 0; k < all.size() && pick < 0; k++) {
                boolean free = true;
                for (long t : taken) free &= Math.abs(t - all.get(k).timeMs) >= APART;
                if (free) pick = k;
            }
            if (pick < 0) {
                plan.leftOut.add(new String[]{i.name, "every time it works another shot is planned"});
                continue;
            }
            Shot s = new Shot(i, all);
            s.pick = pick;
            s.lens = Spots.lens(lens[0], lens[1], i.height, s.spot().dist, false);
            taken.add(s.spot().timeMs);
            plan.shots.add(s);
        }
        return plan;
    }

    /** Another day for a shot (the user's edit), the lens worked out again for its distance. */
    static void pickDay(Shot s, int k, double[] camera) {
        s.pick = Math.max(0, Math.min(s.days.size() - 1, k));
        double[] lens = lenses(s.idea, camera);
        s.lens = Spots.lens(lens[0], lens[1], s.idea.height, s.spot().dist, false);
    }

    /**
     * 4.4 (owner: "reschedule a shot in the plan"): the shot's days on the other side of the day (Sunset / Sunrise), over
     * {@code days} days from {@code from}. They replace its days, the nearest to the day it was on picked; false (nothing
     * changed) when that side never works then.
     */
    static boolean switchSide(Shot s, boolean rises, long from, int days, double[] camera) {
        List<Spots.Spot> found = Spots.find(s.idea.moon, s.idea.lat, s.idea.lon, ask(s.idea, lenses(s.idea, camera)), rises,
                from, days, s.idea.moon ? 0.5 : 0);
        if (found.isEmpty()) return false;
        long was = s.spot().timeMs;
        s.days.clear();
        s.days.addAll(found);
        s.idea.light = rises ? Spots.RISES : Spots.SETS;
        pickDay(s, nearest(s.days, was), camera);
        return true;
    }

    /**
     * 4.4: any date, not only the trip's days: the shot on that day (its side of the day kept), added to its days and
     * picked; false when the body does not stand that way that day.
     */
    static boolean onDate(Shot s, long dayStart, double[] camera) {
        List<Spots.Spot> found = Spots.find(s.idea.moon, s.idea.lat, s.idea.lon, ask(s.idea, lenses(s.idea, camera)),
                s.spot().rises, dayStart, 1, s.idea.moon ? 0.5 : 0);
        if (found.isEmpty()) return false;
        Spots.Spot day = found.get(0);
        int at = -1;
        for (int k = 0; k < s.days.size(); k++) if (Math.abs(s.days.get(k).timeMs - day.timeMs) < 12 * 3600000L) at = k;
        if (at < 0) {
            s.days.add(day);
            s.days.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
            at = s.days.indexOf(day);
        }
        pickDay(s, at, camera);
        return true;
    }

    private static int nearest(List<Spots.Spot> days, long t) {
        int best = 0;
        for (int k = 1; k < days.size(); k++)
            if (Math.abs(days.get(k).timeMs - t) < Math.abs(days.get(best).timeMs - t)) best = k;
        return best;
    }

    /** Another shot of the plan within {@link #APART} of this one (you cannot be at both), or null. */
    static Shot clash(Plan p, Shot s) {
        for (Shot o : p.shots) if (o != s && Math.abs(o.spot().timeMs - s.spot().timeMs) < APART) return o;
        return null;
    }

    /** Local midnight of a day where the city is. */
    static long midnight(long ms, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static String body(Idea i) { return i.moon ? "moon" : "sun"; }

    /** A shot of the plan as a saved shot (Find the spot's: it reopens there), in the city named. */
    static Trip.Line line(Shot s, String city) {
        Spots.Spot sp = s.spot();
        Idea i = s.idea;
        Trip.Line l = new Trip.Line("plan", i.name, sp.lat, sp.lon, i.lat, i.lon, i.behindYou ? 1 : 0);
        l.height = i.height;
        l.kind = i.kind;
        l.timeMs = sp.timeMs;
        l.moon = i.moon;
        l.subjectName = i.name;
        l.named = !i.name.isEmpty();
        l.tool = Flow.FIND;
        l.city = city;
        return l;
    }

    // ---- Claude's half: the places and how to shoot them ----

    /** What Claude is told. Every fact about the sun and moon is left to the app (said to Claude too). */
    static String prompt(Request r, Locale words) {
        StringBuilder b = new StringBuilder();
        Calendar c = Calendar.getInstance(r.tz, Locale.US);
        c.setTimeInMillis(r.firstDay);
        String first = String.format(Locale.US, "%1$tA %1$te %1$tB %1$tY", c);
        c.add(Calendar.DAY_OF_MONTH, r.days - 1);
        String last = String.format(Locale.US, "%1$tA %1$te %1$tB %1$tY", c);
        double[] range = r.camera == null ? new double[]{24, 24} : r.camera.range();
        b.append("You plan a photographer's visit for SunWhere, an app that finds where to stand so the sun or the moon "
                + "sits exactly where they want it on a subject. You choose the subjects and how to shoot them; the app "
                + "works out every time and every spot from real sun and moon positions. Never give times or say where "
                + "the sun will be: the app does that and drops ideas that do not work.\n\n");
        b.append("City: ").append(r.city).append(String.format(Locale.US, " (near %.4f, %.4f)\n", r.lat, r.lon));
        b.append("Visit: ").append(first).append(r.days > 1 ? " to " + last : "").append(" (").append(r.days)
                .append(r.days == 1 ? " day)\n" : " days)\n");
        b.append("Camera: ").append(r.camera == null ? "a phone, 1x only" : r.camera.describe())
                .append(String.format(Locale.US, "; in full-frame terms %.0f to %.0f mm (a phone's 1x is about 24 mm)\n", range[0], range[1]));
        b.append("Light: ").append(r.bodies == 0 ? "the sun only" : r.bodies == 1 ? "the moon only" : "the sun and the moon").append('\n');
        b.append(r.drone ? "They fly a drone: a spot may be over water or a roof.\n" : "On foot: spots must be on land.\n");
        if (!r.wishes.trim().isEmpty()) b.append("Their words: ").append(r.wishes.trim()).append('\n');
        for (String[] qa : r.answers) b.append("You asked: ").append(qa[0]).append(" They answered: ").append(qa[1]).append('\n');
        if (r.change != null && r.before != null) {
            b.append("\nThe plan had these ideas: ").append(ideasJson(r.before)).append("\nThey ask to change it: ")
                    .append(r.change).append("\nGive the whole new list of ideas (keep the ones they did not ask to change).\n");
        }
        b.append("\nGive 4 to ").append(MAX_IDEAS).append(" ideas, the best first (the app keeps the first ones when two "
                + "want the same hour). For each: a real landmark a visitor can see from outside (towers, bridges, domes, "
                + "minarets, monuments, a peak), its exact coordinates, its kind and real height in metres; the body; where "
                + "the body sits on it (horizon: on the skyline beside or behind it; middle: behind its middle; on_top: just "
                + "on its top) and the side (behind_subject: the body behind it, a silhouette or a glow; behind_you: the "
                + "body lights it, low warm light on its face); sunset, sunrise or any; the body's height range in degrees "
                + "(0 to 40; low, 1 to 6, for golden light and big moons); the lens range in full-frame mm within the camera's. "
                + "Spread them over the city and over evenings and mornings. If the city cannot be placed or their words "
                + "cannot be read, give no ideas and one short question with two to four answers to choose from; otherwise "
                + "the question is empty. Write 'why' and 'note' in short plain sentences, no jargon");
        String lang = words == null ? "" : words.getDisplayLanguage(Locale.ENGLISH);
        b.append(lang.isEmpty() || lang.equals("English") ? ".\n" : ", in English.\n");
        return b.toString();
    }

    static String ideasJson(List<Idea> ideas) {
        JSONArray a = new JSONArray();
        try {
            for (Idea i : ideas) {
                a.put(new JSONObject().put("name", i.name).put("lat", i.lat).put("lon", i.lon).put("kind", KIND_WORDS[i.kind])
                        .put("height_m", i.height).put("body", i.moon ? "moon" : "sun").put("sits", SITS_WORDS[i.sits])
                        .put("side", i.behindYou ? "behind_you" : "behind_subject").put("light", LIGHT_WORDS[i.light])
                        .put("height_low", i.lo).put("height_high", i.hi).put("lens_low_mm", i.lensLo).put("lens_high_mm", i.lensHi)
                        .put("why", i.why));
            }
        } catch (JSONException ignored) {
        }
        return a.toString();
    }

    /** The JSON schema of the answer, by hand (the SDK's derivation needs a method Android lacks; 3.31). */
    static JsonOutputFormat.Schema schema() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("name", prop("string", "The landmark's name, as a visitor knows it"));
        p.put("lat", prop("number", "Latitude of the landmark itself, 5 decimals"));
        p.put("lon", prop("number", "Longitude of the landmark itself, 5 decimals"));
        p.put("kind", choice("What it is", KIND_WORDS));
        p.put("height_m", prop("number", "Its real height in metres"));
        p.put("body", choice("The sun or the moon", "sun", "moon"));
        p.put("sits", choice("Where the body sits on the subject", SITS_WORDS));
        p.put("side", choice("Body behind the subject, or behind the photographer lighting it", "behind_subject", "behind_you"));
        p.put("light", choice("Which side of the day", LIGHT_WORDS));
        p.put("height_low", prop("number", "Lowest height of the body, degrees above the horizon, 0 to 40"));
        p.put("height_high", prop("number", "Highest height of the body, degrees, at least height_low"));
        p.put("lens_low_mm", prop("number", "Shortest lens, full-frame mm, within the camera's"));
        p.put("lens_high_mm", prop("number", "Longest lens, full-frame mm, within the camera's"));
        p.put("why", prop("string", "One short sentence: why this shot"));
        Map<String, Object> idea = new LinkedHashMap<>();
        idea.put("type", "object");
        idea.put("properties", p);
        idea.put("required", new ArrayList<>(p.keySet()));
        idea.put("additionalProperties", false);
        Map<String, Object> ideas = new LinkedHashMap<>();
        ideas.put("type", "array");
        ideas.put("description", "The ideas, best first; empty when a question is asked");
        ideas.put("items", idea);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("type", "array");
        options.put("description", "Two to four short answers to the question; empty when there is none");
        options.put("items", prop("string", "An answer"));
        Map<String, Object> top = new LinkedHashMap<>();
        top.put("question", prop("string", "One short question, only when you cannot plan without it; else empty"));
        top.put("options", options);
        top.put("note", prop("string", "One short sentence about the plan as a whole; may be empty"));
        top.put("ideas", ideas);
        return JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(top))
                .putAdditionalProperty("required", JsonValue.from(Arrays.asList("question", "options", "note", "ideas")))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build();
    }

    private static Map<String, Object> prop(String type, String description) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("description", description);
        return m;
    }

    private static Map<String, Object> choice(String description, String... values) {
        Map<String, Object> m = prop("string", description);
        m.put("enum", Arrays.asList(values));
        return m;
    }

    /** Claude's answer read back; anything out of range is brought into it, an unreadable idea is dropped. */
    static Answer parse(String json, int bodies) throws JSONException {
        JSONObject o = new JSONObject(json);
        Answer a = new Answer();
        a.question = o.optString("question", "").trim();
        a.note = o.optString("note", "").trim();
        JSONArray opts = o.optJSONArray("options");
        if (opts != null) for (int k = 0; k < opts.length() && k < 4; k++) {
            String s = opts.optString(k, "").trim();
            if (!s.isEmpty()) a.options.add(s);
        }
        JSONArray ideas = o.optJSONArray("ideas");
        if (ideas != null) for (int k = 0; k < ideas.length() && a.ideas.size() < MAX_IDEAS; k++) {
            JSONObject x = ideas.optJSONObject(k);
            if (x == null) continue;
            Idea i = new Idea();
            i.name = x.optString("name", "").trim();
            i.lat = x.optDouble("lat", Double.NaN);
            i.lon = x.optDouble("lon", Double.NaN);
            if (i.name.isEmpty() || Double.isNaN(i.lat) || Double.isNaN(i.lon) || Math.abs(i.lat) > 85 || Math.abs(i.lon) > 180) continue;
            i.kind = Math.max(0, Arrays.asList(KIND_WORDS).indexOf(x.optString("kind", "building")));
            double h = x.optDouble("height_m", 0);
            i.height = h >= 1 && h <= 9000 ? h : FrameMath.KIND_HEIGHTS[i.kind];
            i.moon = "moon".equals(x.optString("body"));
            if (bodies == 0) i.moon = false;
            if (bodies == 1) i.moon = true;
            i.sits = Math.max(0, Arrays.asList(SITS_WORDS).indexOf(x.optString("sits", "on_top")));
            i.behindYou = "behind_you".equals(x.optString("side"));
            i.light = Math.max(0, Arrays.asList(LIGHT_WORDS).indexOf(x.optString("light", "any")));
            i.lo = x.optDouble("height_low", 2);
            i.hi = x.optDouble("height_high", 8);
            i.lensLo = x.optDouble("lens_low_mm", 24);
            i.lensHi = x.optDouble("lens_high_mm", 200);
            i.why = x.optString("why", "").trim();
            a.ideas.add(i);
        }
        return a;
    }

    /** One request to Claude, on this thread. */
    static Answer ask(String apiKey, Request r) throws JSONException {
        if (fake != null) return fake.answer(r);
        AnthropicClient client = AnthropicOkHttpClient.builder().apiKey(apiKey).build();
        try {
            MessageCreateParams params = MessageCreateParams.builder()
                    .model(Covers.CLAUDE_MODEL)
                    .maxTokens(16000L)
                    .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM)
                            .format(JsonOutputFormat.builder().schema(schema()).build()).build())
                    .addUserMessage(prompt(r, Locale.getDefault()))
                    .build();
            Message m = client.messages().create(params);
            if (m.stopReason().map(StopReason.REFUSAL::equals).orElse(false)) {
                Answer a = new Answer();
                a.note = "Claude declined to plan this. Try other words.";
                return a;
            }
            StringBuilder text = new StringBuilder();
            m.content().forEach(cb -> cb.text().ifPresent(t -> text.append(t.text())));
            return parse(text.toString(), r.bodies);
        } finally {
            client.close();
        }
    }

    /** Words for a failure: Covers' for the key and the service, the planner's own for the rest. */
    static String reason(Throwable e) {
        if (Covers.expected(e) && !(e instanceof java.io.IOException || e instanceof com.anthropic.errors.AnthropicIoException))
            return Covers.reason(e).replace(" It is tried again next time Saved opens.", " Try again in a while.");
        if (e instanceof java.io.IOException || e instanceof com.anthropic.errors.AnthropicIoException)
            return "Claude could not be reached (no network?).";
        if (e instanceof JSONException) return "Claude's plan could not be read. Try again.";
        String m = String.valueOf(e.getMessage());
        return "The plan could not be made: " + (m.length() > 120 ? m.substring(0, 120) + "…" : m);
    }

    /** The screen tests answer for Claude (no key, no network). */
    interface Fake { Answer answer(Request r) throws JSONException; }
    static Fake fake;

    /** Says what the planner is doing, on the worker's thread. */
    interface Progress { void step(String words); }

    /**
     * The whole of it, on a worker thread: Claude's ideas, each landmark's place checked against the map (Claude's
     * coordinates can be a street off), then the app's sums. A question comes back as an Answer with no plan.
     */
    static Object plan(Context c, String apiKey, Request r, Progress progress) throws JSONException {
        progress.step("Claude is choosing what to shoot in " + r.city + "…");
        Answer a = ask(apiKey, r);
        if (a.ideas.isEmpty()) return a;
        int n = 0;
        if (fake == null) for (Idea i : a.ideas) {
            progress.step("Finding " + i.name + " on the map (" + (++n) + " of " + a.ideas.size() + ")…");
            List<Places.Place> found = Places.searchNow(i.name, new double[]{r.lat, r.lon});
            if (found != null) for (Places.Place p : found) {
                if (Astro.distance(p.lat, p.lon, i.lat, i.lon) < 3000) {     // the map's point for the same thing
                    i.lat = p.lat;
                    i.lon = p.lon;
                    if (p.height > 0) i.height = p.height;
                    break;
                }
            }
            try {
                Thread.sleep(1100);                                        // Nominatim: one search a second
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        progress.step("Working out the " + (r.bodies == 0 ? "sun" : r.bodies == 1 ? "moon" : "sun and moon")
                + " for each day of your visit…");
        double[] range = r.camera == null ? new double[]{24, 24} : r.camera.range();
        Plan p = assemble(a.ideas, r.firstDay, r.days, range);
        p.note = a.note;
        return p;
    }
}
