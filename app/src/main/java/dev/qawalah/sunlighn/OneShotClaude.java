package dev.qawalah.sunlighn;

import com.anthropic.client.AnthropicClient;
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
 * Describe it's Claude half (6.3): the words read as one shot ({@link OneShot.Want}). As the AI planner, Claude only says
 * what the shot is (the subjects, how it should look); every time and spot is the app's.
 */
final class OneShotClaude {
    private OneShotClaude() {}

    static final String[] MODES = {"subject", "between", "sun_and_moon", "street"};
    static final String[] SITS = {"horizon", "middle", "on_top", "any_height"};
    /** 6.12: the moon's lit share and the sky, as Spots.FULL_LIT and Spots.SKY_SUN. */
    static final String[] FULL = {"any", "half_or_more", "nearly_full", "full"};
    static final String[] SKY = {"any", "blue_hour_or_darker", "dark"};

    /** What came back: a shot, or a question to ask first. */
    static final class Answer {
        OneShot.Want want;
        String question = "";
        List<String> options = new ArrayList<>();
    }

    /** What Claude is told. {@code answers}: {question, answer} pairs asked before. */
    static String prompt(String words, double lat, double lon, String place, double[] lens, boolean drone, long today,
                         TimeZone tz, List<String[]> answers) {
        Calendar c = Calendar.getInstance(tz, Locale.US);
        c.setTimeInMillis(today);
        StringBuilder b = new StringBuilder();
        b.append("You read a photographer's words for SunWhere, an app that finds where to stand and when, so the sun or "
                + "the moon sits exactly where they want it. Read their words as ONE shot. You say what the shot is (the "
                + "subjects and how it should look); the app works out every day, time and spot from real sun and moon "
                + "positions, so never give times or spots.\n\n");
        b.append(String.format(Locale.US, "Today: %1$tA %1$te %1$tB %1$tY (%1$tF).\n", c));
        b.append(String.format(Locale.US, "Their map is at %.4f, %.4f", lat, lon))
                .append(place == null || place.isEmpty() ? "" : " (" + place + ")")
                .append(": a landmark with no city named is near there.\n");
        b.append(String.format(Locale.US, "Their cameras reach %.0f to %.0f mm full-frame (a phone's 1x is about 24 mm).\n", lens[0], lens[1]));
        b.append(drone ? "They fly a drone.\n" : "On foot: spots must be on land, at most " + Math.round(Planner.ON_FOOT_MAX) + " m from the subject.\n");
        b.append("Modes:\n"
                + "- subject: the sun or the moon on one subject (horizon beside or behind it, behind its middle, on its top, "
                + "or any height), behind it or behind the photographer lighting it.\n"
                + "- between: the body in the gap between TWO subjects they name (two towers, a gate's two pillars): give "
                + "both, in subjects; sits is horizon or any_height, the body low (0 to 6 degrees) unless they say higher.\n"
                + "- sun_and_moon: the sun and the moon both in the picture with a subject: body is the one behind the "
                + "subject (the sun unless they say the moon), the other is anywhere in the frame; a lens range wide "
                + "enough to hold both (start from their widest lens).\n"
                + "- street: the body straight down a street, avenue or bridge they name (at its end): one subject, the "
                + "street, its name as the map writes it, coordinates on it. Only when they want it down the street itself.\n");
        b.append("Their words: ").append(words.trim()).append('\n');
        for (String[] qa : answers) b.append("You asked: ").append(qa[0]).append(" They answered: ").append(qa[1]).append('\n');
        b.append("\nFor each subject: a real thing they can see from outside, its exact coordinates (5 decimals), its kind "
                + "and its published height in metres (say height_sure false when you estimate). Light: sunset, sunrise or "
                + "any, as their words say (for the moon, sunset means it is going down, sunrise going up). Heights: the "
                + "body's height range in degrees, 0 to 40, in the app's words: low 0 to 6 (when they say nothing), medium 6 "
                + "to 20, high 20 to 40; 'at the height of its top' with on_top or middle sets the distance, so keep the "
                + "range their words give; when they give no height for on_top or middle, pick one the lens can frame from where "
                + "the body sits there (the closer you stand, the higher it must be: a 60 m subject with a phone's 1x lens is "
                + "about 8 to 20 degrees, not low). Where it sits: at the height of the subject's top (a little higher or lower) is "
                + "on_top, of its middle is middle, on the skyline is horizon; beside is true when they want the body next to "
                + "or beside the subject rather than right behind it (beside the tip: on_top and beside). Lens range within "
                + "their cameras, as their words say or their whole range. Days: from as YYYY-MM-DD and how many (1 to 365): "
                + "the coming year (empty from, 365) unless they name dates.\n"
                + "Every condition in their words must be kept; none may be dropped. For the moon: moon_full is full for "
                + "'full moon' (within about a day of it), nearly_full for 'almost full', 'bright' or 'big' round moon, "
                + "half_or_more for a well lit moon they do not call full, any only for a crescent or when they say any; sky "
                + "is dark when they want night, a dark sky, or the moon lit up or glowing against the sky, blue_hour_or_darker "
                + "for dusk or blue hour, or when they say nothing (a moon in daylight is pale), any only for a daytime moon. "
                + "For the sun, moon_full and sky are any. If the words ask for two things that cannot both happen (a full "
                + "moon low at noon), keep their main wish and say so in said. said: one short plain sentence saying the shot "
                + "back to them, naming each condition kept (the moon's fullness, how high, the sky). If the subjects cannot "
                + "be placed or the words cannot be read as a shot, ask one short question with two to four answers; else "
                + "question is empty.\n");
        return b.toString();
    }

    static JsonOutputFormat.Schema schema() {
        Map<String, Object> sp = new LinkedHashMap<>();
        sp.put("name", prop("string", "Its name, as a visitor knows it"));
        sp.put("lat", prop("number", "Latitude, 5 decimals"));
        sp.put("lon", prop("number", "Longitude, 5 decimals"));
        sp.put("kind", choice("What it is: tower only for a slim tower, mast or minaret", Planner.KIND_WORDS));
        sp.put("height_m", prop("number", "Its real height in metres, as published"));
        sp.put("height_sure", prop("boolean", "true only when you know the published height"));
        sp.put("wiki", prop("string", "Its English Wikipedia article's exact title; empty if none"));
        Map<String, Object> subject = new LinkedHashMap<>();
        subject.put("type", "object");
        subject.put("properties", sp);
        subject.put("required", new ArrayList<>(sp.keySet()));
        subject.put("additionalProperties", false);
        Map<String, Object> subjects = new LinkedHashMap<>();
        subjects.put("type", "array");
        subjects.put("description", "The subjects: one, or two for between; empty when a question is asked");
        subjects.put("items", subject);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("type", "array");
        options.put("description", "Two to four short answers to the question; empty when there is none");
        options.put("items", prop("string", "An answer"));
        Map<String, Object> top = new LinkedHashMap<>();
        top.put("question", prop("string", "One short question, only when you cannot read the shot without it; else empty"));
        top.put("options", options);
        top.put("mode", choice("What the shot is", MODES));
        top.put("said", prop("string", "One short sentence: the shot, said back to them"));
        top.put("subjects", subjects);
        top.put("body", choice("The body behind the subject (or in the gap)", "sun", "moon"));
        top.put("sits", choice("Where the body sits on the subject", SITS));
        top.put("side", choice("Body behind the subject, or behind the photographer lighting it", "behind_subject", "behind_you"));
        top.put("light", choice("Which side of the day", Planner.LIGHT_WORDS));
        top.put("height_low", prop("number", "Lowest height of the body, degrees, 0 to 40"));
        top.put("height_high", prop("number", "Highest height of the body, degrees, at least height_low"));
        top.put("moon_full", choice("How full the moon must be: full within about a day; any for the sun", FULL));
        top.put("sky", choice("How dark the sky must be for a moon shot; any for the sun", SKY));
        top.put("beside", prop("boolean", "true when the body is next to or beside the subject, not right behind it"));
        top.put("lens_low_mm", prop("number", "Shortest lens, full-frame mm"));
        top.put("lens_high_mm", prop("number", "Longest lens, full-frame mm"));
        top.put("from", prop("string", "The first day, YYYY-MM-DD; empty for today"));
        top.put("days", prop("integer", "How many days to look at, 1 to 365"));
        top.put("drone", prop("boolean", "true when they say they fly a drone"));
        return JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(top))
                .putAdditionalProperty("required", JsonValue.from(new ArrayList<>(top.keySet())))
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

    private static double clamp(double v, double lo, double hi, double fallback) {
        return Double.isNaN(v) ? fallback : Math.max(lo, Math.min(hi, v));
    }

    /** Claude's answer read back; out of range brought in range. {@code lens}: the cameras' range. */
    static Answer parse(String json, double[] lens, long today, TimeZone tz, boolean drone) throws JSONException {
        JSONObject o = new JSONObject(json);
        Answer a = new Answer();
        a.question = o.optString("question", "").trim();
        JSONArray opts = o.optJSONArray("options");
        if (opts != null) for (int k = 0; k < opts.length() && k < 4; k++) {
            String s = opts.optString(k, "").trim();
            if (!s.isEmpty()) a.options.add(s);
        }
        OneShot.Want w = new OneShot.Want();
        JSONArray subs = o.optJSONArray("subjects");
        if (subs != null) for (int k = 0; k < subs.length() && w.things.size() < 2; k++) {
            JSONObject x = subs.optJSONObject(k);
            if (x == null) continue;
            OneShot.Thing t = new OneShot.Thing();
            t.name = Planner.plainName(x.optString("name", ""));
            t.lat = x.optDouble("lat", Double.NaN);
            t.lon = x.optDouble("lon", Double.NaN);
            if (t.name.isEmpty() || Double.isNaN(t.lat) || Double.isNaN(t.lon) || Math.abs(t.lat) > 85 || Math.abs(t.lon) > 180) continue;
            t.kind = Math.max(0, Arrays.asList(Planner.KIND_WORDS).indexOf(x.optString("kind", "building")));
            t.height = clamp(x.optDouble("height_m", Double.NaN), 1, 1000, FrameMath.KIND_HEIGHTS[t.kind]);
            t.heightFrom = x.optBoolean("height_sure", false) ? "published" : "estimate";
            t.wiki = x.optString("wiki", "").trim();
            w.things.add(t);
        }
        if (!a.question.isEmpty() || w.things.isEmpty()) {
            if (a.question.isEmpty()) a.question = "Which subject do you mean? Name it, and its city.";
            return a;
        }
        w.mode = Math.max(0, Arrays.asList(MODES).indexOf(o.optString("mode", "subject")));
        if (w.mode == OneShot.BETWEEN && w.things.size() < 2) w.mode = OneShot.SUBJECT;
        w.said = o.optString("said", "").trim();
        w.moon = "moon".equals(o.optString("body", "sun"));
        int sits = Arrays.asList(SITS).indexOf(o.optString("sits", "horizon"));
        w.sits = sits == 3 ? Spots.HEIGHT : Math.max(0, sits);
        w.behindYou = "behind_you".equals(o.optString("side", "behind_subject")) && w.mode == OneShot.SUBJECT;
        w.light = Math.max(0, Arrays.asList(Planner.LIGHT_WORDS).indexOf(o.optString("light", "any")));
        w.lo = clamp(o.optDouble("height_low", 0), 0, 40, 0);
        w.hi = Math.max(w.lo, clamp(o.optDouble("height_high", 6), 0, 40, 6));
        w.beside = o.optBoolean("beside", false) && w.mode == OneShot.SUBJECT && !w.behindYou;
        if (w.moon || w.mode == OneShot.TOGETHER)                           // the moon is in the picture
            w.full = Math.max(0, Arrays.asList(FULL).indexOf(o.optString("moon_full", "any")));
        if (w.moon && w.mode != OneShot.TOGETHER)                           // with the sun in it, it is day
            w.sky = Math.max(0, Arrays.asList(SKY).indexOf(o.optString("sky", "any")));
        w.lensLo = clamp(o.optDouble("lens_low_mm", lens[0]), lens[0], lens[1], lens[0]);
        w.lensHi = Math.max(w.lensLo, clamp(o.optDouble("lens_high_mm", lens[1]), lens[0], lens[1], lens[1]));
        w.drone = drone || o.optBoolean("drone", false);
        long midnight = Planner.midnight(today, tz);
        w.from = Math.max(today, dayOf(o.optString("from", ""), tz, midnight));
        w.days = (int) clamp(o.optInt("days", 365), 1, 365, 365);
        if (w.said.isEmpty()) w.said = w.things.get(0).name;
        a.want = w;
        return a;
    }

    private static long dayOf(String ymd, TimeZone tz, long fallback) {
        if (ymd == null || !ymd.matches("\\d{4}-\\d{2}-\\d{2}")) return fallback;
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(Integer.parseInt(ymd.substring(0, 4)), Integer.parseInt(ymd.substring(5, 7)) - 1, Integer.parseInt(ymd.substring(8)));
        return c.getTimeInMillis();
    }

    /** The screen tests answer for Claude. */
    interface Fake { String answer(String prompt); }
    static Fake fake;
    static String lastPrompt = "", lastAnswer = "";

    /** How long Claude thinks ({@code ClaudeLiveTest} times the choices). */
    static OutputConfig.Effort EFFORT = OutputConfig.Effort.MEDIUM;

    /** One request to Claude, on this thread; the JSON it answered. */
    static String ask(String apiKey, String prompt) {
        lastPrompt = prompt;
        if (fake != null) return lastAnswer = fake.answer(prompt);
        AnthropicClient client = Covers.client(apiKey);
        try {
            MessageCreateParams params = MessageCreateParams.builder()
                    .model(Covers.CLAUDE_MODEL)
                    .maxTokens(4000L)
                    .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    .outputConfig(OutputConfig.builder().effort(EFFORT)
                            .format(JsonOutputFormat.builder().schema(schema()).build()).build())
                    .addUserMessage(prompt)
                    .build();
            Message m = client.messages().create(params);
            if (m.stopReason().map(StopReason.REFUSAL::equals).orElse(false))
                return lastAnswer = "{\"question\":\"Claude did not read that as a shot. Say it another way?\",\"options\":[],\"subjects\":[]}";
            StringBuilder text = new StringBuilder();
            m.content().forEach(cb -> cb.text().ifPresent(t -> text.append(t.text())));
            return lastAnswer = text.toString();
        } finally {
            client.close();
        }
    }
}
