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

    /** 4.21: where the body sits, as Claude's word ("any_height": you set the height only, on the edit page). */
    static String sitsWord(Idea i) { return i.sits >= 0 && i.sits < SITS_WORDS.length ? SITS_WORDS[i.sits] : "any_height"; }
    static final String[] LIGHT_WORDS = {"any", "sunset", "sunrise"};
    /** Two shots closer in time than this cannot both be made. */
    static final long APART = 90 * 60000L;
    static final int MAX_IDEAS = 16;    // 12 until 5.8 (owner: "try harder")

    /** What the form says. */
    static final class Request {
        String city = "";
        double lat, lon;                 // the city's middle, from the search
        long firstDay;                   // the first day, local midnight where the city is
        int days = 3;
        TimeZone tz = TimeZone.getDefault();
        Cameras.Camera camera;           // the first of them (4.2's single camera)
        /** 4.8: every camera taken; the plan uses what they reach together */
        List<Cameras.Camera> cameras = new ArrayList<>();

        double[] range() {
            if (!cameras.isEmpty()) return Cameras.range(cameras);
            return camera == null ? new double[]{24, 24} : camera.range();
        }

        String cameraWords() {
            List<Cameras.Camera> all = cameras.isEmpty() && camera != null ? java.util.Collections.singletonList(camera) : cameras;
            if (all.isEmpty()) return "a phone, 1x only";
            StringBuilder b = new StringBuilder();
            for (Cameras.Camera c : all) b.append(b.length() > 0 ? "; " : "").append(c.name).append(" (").append(c.describe()).append(')');
            return b.toString();
        }
        int bodies;                      // 0 the sun, 1 the moon, 2 both
        boolean drone;
        String wishes = "";
        /** 4.5 (owner: "gets more information if the user has a plan already for the attractions"): what they have
         *  planned already, in their words ("Louvre Tuesday morning, boat tour Wednesday 5 pm"). */
        String plans = "";
        /** Questions asked and answered so far: {question, answer}. */
        final List<String[]> answers = new ArrayList<>();
        /** A change asked of the plan before (null: a new plan), with the ideas it had. */
        String change;
        List<Idea> before;
        /** 5.8 (owner: "self learn from user planned shots"): the shots they planned by hand, in words ({@link Taste}). */
        String taste = "";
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
        /** 4.5: the date they are at this place by their own plans ("2027-06-04"), or "" */
        String day = "";
        /** 4.5: the place is one of their plans */
        boolean fromPlan;
        /** 4.7 (owner: "the tower is much shorter than what the AI assumed"): where the height came from: "map" (the
         *  map's own height tag), "claude" (published, Claude sure), "estimate" (Claude's guess) or "you" (typed). */
        String heightFrom = "estimate";
        /** 4.11 (owner: "each shot to show the landmark, from a real picture"): its English Wikipedia article, or "" */
        String wiki = "";
        /** 4.20 (owner: "ridiculously far shots"): the farthest the spot may be from the subject (on foot, {@link #ON_FOOT_MAX}). */
        double maxDist = Spots.FARTHEST;
        /** 4.20: a shot rebuilt from a saved one with no idea kept: the distance it had, kept as it is (metres; 0: none). */
        double fixedDist;
        /** 4.21 (owner: "edit each shot, for example being unrealistic"): the distances you set, metres (0: from the lens) */
        double distLo, distHi;
        /** 5.8 (owner: "find a famous street and when the sun or moon lines up"): the idea is a street's line, not a
         *  landmark: {@link #lat}/{@link #lon} is one end, {@link #toLat}/{@link #toLon} the other; you stand at either end
         *  and the body sits at the far one ({@link #streetDays}). */
        boolean street;
        double toLat, toLon;
        /** 5.15: how lit the moon must be (half; a saved moon shot thinner than that keeps its own moon: 0) */
        double minLit = 0.5;

        Idea copy() {
            Idea i = new Idea();
            i.name = name; i.why = why; i.lat = lat; i.lon = lon; i.height = height; i.kind = kind; i.moon = moon;
            i.behindYou = behindYou; i.sits = sits; i.light = light; i.lo = lo; i.hi = hi; i.lensLo = lensLo; i.lensHi = lensHi;
            i.day = day; i.fromPlan = fromPlan; i.heightFrom = heightFrom; i.wiki = wiki; i.maxDist = maxDist;
            i.fixedDist = fixedDist; i.distLo = distLo; i.distHi = distHi;
            i.street = street; i.toLat = toLat; i.toLon = toLon; i.minLit = minLit;
            return i;
        }
    }

    /** 4.20: on foot, no spot farther than this from its subject. */
    static final double ON_FOOT_MAX = 1500;

    /** 4.5: a time their plans already take (a tour, a museum, a dinner), so no shot is put in it. */
    static final class Busy {
        String date = "", from = "", to = "", what = "";
    }

    /** Claude's answer: a question to ask first, or the ideas. */
    static final class Answer {
        String question = "", note = "";
        final List<String> options = new ArrayList<>();
        final List<Idea> ideas = new ArrayList<>();
        final List<Busy> busy = new ArrayList<>();
    }

    /** One shot of the plan: the idea, the day chosen, and every day it works (for Another day). */
    static final class Shot {
        final Idea idea;
        final List<Spots.Spot> days;
        int pick;
        double lens;
        /** 4.20: the saved shot this one is (a trip being changed): saving keeps its id, so its photos and reminder stay */
        String lineId;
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
        /** 4.27: the ideas left out, beside their words: kept in the trip to plan by hand. 4.27.1 (owner: "it only gave
         *  one subject"): every idea, not one per landmark; only the same shot twice (landmark, body, side, light, where it
         *  sits) is kept once. Each one's why is in {@link #leftOutWhy}, in the same order. */
        final List<Idea> leftOutIdeas = new ArrayList<>();
        final List<String> leftOutWhy = new ArrayList<>();
        /** 5.8: how many ideas were kept only once widened by themselves */
        int widenedOne;

        void leave(Idea i, String why) {
            leftOut.add(new String[]{i.name, why});
            for (Idea o : leftOutIdeas) if (sameShot(o, i)) return;
            leftOutIdeas.add(i);
            leftOutWhy.add(why);
        }
        String note = "";
        /** 4.5: the times their plans take, {from, to} ms, and what each is */
        final List<long[]> busy = new ArrayList<>();
        final List<String> busyWhat = new ArrayList<>();
        /** 4.20 (debugging): for each idea, what Claude asked and what the app made of it */
        final List<String> trace = new ArrayList<>();

        /** 4.11 (owner: "make the shots to be in time order, not split by moon or sun"): every shot, soonest first. */
        List<Shot> byTime() {
            List<Shot> out = new ArrayList<>(shots);
            out.sort((a, b) -> Long.compare(a.spot().timeMs, b.spot().timeMs));
            return out;
        }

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
        a.dMax = Math.min(Spots.distanceForLens(i.height, lens[1], false), i.maxDist);
        a.dMin = Math.min(Spots.distanceForLens(i.height, lens[0], false), a.dMax);
        if (i.distHi > 0) {                              // 4.21: the distances you set win over the lens's
            a.dMin = Math.max(Spots.NEAREST, Math.min(i.distLo, i.distHi));
            a.dMax = Math.max(a.dMin, i.distHi);
        }
        if (i.fixedDist > 0) {                           // 4.20: an old saved shot keeps its distance
            a.sits = Spots.HEIGHT;
            a.dMin = a.dMax = i.fixedDist;
        }
        return a;
    }

    /** The idea's lengths within what the camera has; the camera's own when they do not meet. */
    static double[] lenses(Idea i, double[] camera) {
        double lo = Math.max(camera[0], Math.min(i.lensLo, i.lensHi)), hi = Math.min(camera[1], Math.max(i.lensLo, i.lensHi));
        return lo <= hi ? new double[]{lo, hi} : camera.clone();
    }

    /** Every day each idea works, then one day for each, the ideas first named first, no two in the same hour and a half. */
    static Plan assemble(List<Idea> ideas, long firstDay, int days, double[] camera) {
        return assemble(ideas, firstDay, days, camera, TimeZone.getDefault(), new ArrayList<>());
    }

    /** Half an hour to get there and away round a time their plans take. */
    static final long BUSY_MARGIN = 30 * 60000L;

    /**
     * 4.5: the same, with their plans: a shot never falls in a busy time (with half an hour either side), and an idea
     * with a day of their own ("we are at the Louvre on Tuesday") takes that day first when it works then.
     */
    static Plan assemble(List<Idea> ideas, long firstDay, int days, double[] camera, TimeZone tz, List<Busy> busy) {
        return assemble(ideas, firstDay, days, camera, tz, busy, null);
    }

    /** 4.9: whether the subject can be seen from a spot (a building in the way says no); null: every spot is clear. */
    interface Sight {
        boolean clear(Idea i, Spots.Spot s);
        /** 6.42: most of the subject shows too; a spot that is only just clear is kept when none better is near. */
        default boolean open(Idea i, Spots.Spot s) { return true; }
    }

    /** A spot's view is asked of at most this many days an idea (each can mean reading the buildings there). */
    static final int VIEW_TRIES = 20;   // 8 until 5.8

    /** 4.27.1: one idea tried with one range of lenses: the shot, or why not, and the working. */
    static final class Placed {
        Shot shot;
        String why = "", trace = "";
    }

    /** Midnight to 5 in the morning, at the place. */
    static boolean smallHours(long ms, TimeZone tz) {
        Calendar k = Calendar.getInstance(tz);
        k.setTimeInMillis(ms);
        return k.get(Calendar.HOUR_OF_DAY) < 5;
    }

    /** Apart from the shots taken, and out of every time they have planned. */
    private static boolean free(long t, List<Long> taken, List<long[]> busy) {
        for (long o : taken) if (Math.abs(o - t) < APART) return false;
        for (long[] b : busy) if (t >= b[0] - BUSY_MARGIN && t <= b[1] + BUSY_MARGIN) return false;
        return true;
    }

    static Placed place(Idea i, double[] lens, long firstDay, int days, TimeZone tz, List<Long> taken, List<long[]> busy, Sight view) {
        Placed r = new Placed();
        Spots.Ask a = ask(i, lens);
        double[] works = a.works();
        r.trace = traceAsk(i, lens, a, works);
        if (i.street) {
            view = null;                                    // the street itself is the view: open down its length
            r.trace = String.format(Locale.US, "%s · street %s · %s · heights %.1f°–%.1f°", i.name,
                    Fmt.distance(Astro.distance(i.lat, i.lon, i.toLat, i.toLon)), body(i), a.lo, a.hi);
        } else if (works[0] > works[1] + 1e-6) {
            r.why = i.maxDist < Spots.FARTHEST && Spots.distanceFor(a.sits, i.height, a.hi) > i.maxDist
                    ? "the " + body(i) + " that high on it needs you farther than " + Fmt.distance(i.maxDist) + " away"
                    : "the " + body(i) + " cannot sit there at the distances your lenses frame it";
            return r;
        }
        double minLit = i.moon ? i.minLit : 0;
        List<Spots.Spot> all = new ArrayList<>();
        if (i.light != Spots.RISES) all.addAll(findFor(i, a, false, firstDay, days, minLit));
        if (i.light != Spots.SETS) all.addAll(findFor(i, a, true, firstDay, days, minLit));
        all.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
        // 6.39 (Ali: a trip from Monday opened with the moon at 12:29 AM, the night before he comes): a moon in the small
        // hours is taken only when no other time works, and never before the first morning
        if (i.moon && !i.street) {
            List<Spots.Spot> late = new ArrayList<>();
            for (Spots.Spot o : all) if (smallHours(o.timeMs, tz)) late.add(o);
            List<Spots.Spot> awake = new ArrayList<>(all);
            awake.removeAll(late);
            if (!awake.isEmpty()) all = awake;
            else {
                String first = date(firstDay, tz);
                all.removeIf(o -> date(o.timeMs, tz).equals(first));
                if (all.isEmpty() && !late.isEmpty()) {
                    r.why = "the moon stands that way only in the night before your first day";
                    return r;
                }
            }
        }
        if (all.isEmpty()) {
            r.why = i.street ? streetWhy(i, a.lo, a.hi, firstDay, days, tz)
                    : i.moon ? moonWhy(i, a, firstDay, days) : "the sun never stands that way on these days";
            return r;
        }
        int pick = -1;
        boolean anyFree = false, anyOpen = false;
        int tries = 0, moved = 0;
        java.util.Set<Integer> looked = new java.util.HashSet<>(), bad = new java.util.HashSet<>();
        for (int pass = 0; pass < 2 && pick < 0; pass++) {      // their day first, then any day
            for (int k = 0; k < all.size() && pick < 0; k++) {
                long t0 = all.get(k).timeMs;
                if (pass == 0 && (i.day.isEmpty() || !i.day.equals(date(t0, tz)))) continue;
                boolean free = true;
                for (long t : taken) free &= Math.abs(t - t0) >= APART;
                boolean clear = true;
                for (long[] b : busy) clear &= t0 < b[0] - BUSY_MARGIN || t0 > b[1] + BUSY_MARGIN;
                anyFree |= free;
                if (!free || !clear) continue;
                anyOpen = true;
                // 4.9: a building between the spot and the subject rules the spot out
                // 4.11.1: a day ruled out on the first pass stays out on the second (it was picked unchecked)
                if (bad.contains(k)) continue;
                if (view != null && looked.add(k)) {
                    if (tries++ >= VIEW_TRIES) break;
                    if (!view.clear(i, all.get(k))) {
                        // 4.27: on water, in a building or behind one: walk along the line, nearer and farther
                        Spots.Spot along = null;
                        for (Spots.Spot alt : alternates(i, a, all.get(k), tz)) {
                            if (view.clear(i, alt)) {
                                along = alt;
                                break;
                            }
                        }
                        if (along == null) {
                            bad.add(k);
                            continue;
                        }
                        all.set(k, along);
                        moved++;
                    }
                    // 6.42 (a blind run: "a building hides the lower two thirds of the Eiffel Tower", from a spot the plan
                    // chose): the top was clear, which is all "on top" asks; a place that shows most of it is taken first
                    if (!view.open(i, all.get(k))) {
                        for (Spots.Spot alt : alternates(i, a, all.get(k), tz)) {
                            if (view.clear(i, alt) && view.open(i, alt) && free(alt.timeMs, taken, busy)) {
                                all.set(k, alt);
                                moved++;
                                break;
                            }
                        }
                    }
                }
                pick = k;
            }
        }
        String ground = bad.isEmpty() ? "" : " (" + bad.size() + " spots ruled out on the ground)";
        if (pick < 0) {
            r.why = anyOpen ? "every spot that works on your days is on water, inside a building or behind one"
                    : anyFree ? "every time it works falls in something you have planned"
                    : "every time it works another shot is planned";
            r.trace += "\n  → " + all.size() + " days work" + ground;
            return r;
        }
        // 4.11.1: the days found unfit are not offered again under Another day
        List<Spots.Spot> fit = new ArrayList<>();
        for (int k = 0; k < all.size(); k++) if (!bad.contains(k)) fit.add(all.get(k));
        Shot s = new Shot(i, fit);
        s.pick = fit.indexOf(all.get(pick));
        s.lens = Spots.lens(lens[0], lens[1], i.height, s.spot().dist, false);
        r.shot = s;
        r.trace += "\n  → " + all.size() + " days work" + (bad.isEmpty() ? "" : ", " + bad.size() + " spots ruled out on the ground")
                + (moved > 0 ? ", moved along the line (or just beside it) to a clear spot" : "");
        return r;
    }

    static Plan assemble(List<Idea> ideas, long firstDay, int days, double[] camera, TimeZone tz, List<Busy> busy, Sight view) {
        Plan plan = new Plan();
        for (Busy b : busy) {
            long[] t = busyMs(b, tz);
            if (t != null) {
                plan.busy.add(t);
                plan.busyWhat.add(b.what);
            }
        }
        List<Long> taken = new ArrayList<>();
        for (Idea i : ideas) {
            // 4.27.1 (owner: "narrow first, then expand"): Claude's lenses first; when they give no shot for any reason (no
            // distance, no day, every spot on water, in or behind a building, every time taken), the camera's whole range
            double[] narrow = lenses(i, camera);
            boolean canWiden = narrow[0] > camera[0] + 0.5 || narrow[1] < camera[1] - 0.5;
            Placed first = place(i, narrow, firstDay, days, tz, taken, plan.busy, view);
            Placed got = first;
            if (first.shot == null && canWiden) {
                Placed wide = place(i, camera.clone(), firstDay, days, tz, taken, plan.busy, view);
                wide.trace = first.trace + "\n  → with Claude's lenses: " + first.why + "\n  app: your camera's whole range tried"
                        + "\n" + wide.trace;
                got = wide;
            }
            if (got.shot == null) {
                // 5.8 (owner: "try harder, and widen the search much more"): this idea alone, wider, before it is left out:
                // the same light and side, any height from the horizon to 20° (on the top or middle: anywhere behind it),
                // the camera's whole range and any distance it frames
                Idea w = widened(java.util.Collections.singletonList(i), camera).get(0);
                w.light = i.light;
                {
                    Placed wide = place(w, camera.clone(), firstDay, days, tz, taken, plan.busy, view);
                    if (wide.shot != null) {
                        wide.trace = got.trace + "\n  → as asked: " + got.why + "\n  app: widened (any height to 20°, any distance)"
                                + "\n" + wide.trace;
                        got = wide;
                        plan.widenedOne++;
                    }
                }
            }
            if (got.shot == null) {
                plan.leave(i, got.why);
                plan.trace.add(got.trace + "\n  → left out: " + got.why);
                continue;
            }
            taken.add(got.shot.spot().timeMs);
            plan.shots.add(got.shot);
            plan.trace.add(got.trace + "; picked " + date(got.shot.spot().timeMs, tz) + ": " + traceSpot(got.shot));
        }
        return plan;
    }

    /** At most this many other places round a failed spot are tried (each a check on the ground; 6 until 5.0.2). */
    static final int ALONG_TRIES = 30;

    /**
     * 4.27: other places for a day's spot that failed on the ground, nearest first. With the body on the horizon, behind
     * you or at any height, the distance does not set the time: the same moment, on the same line, nearer and farther
     * within the distances that work. With the body on the subject's top or middle each height is its own distance and
     * time: the day's moments at the other heights of the range.
     */
    static List<Spots.Spot> alternates(Idea i, Spots.Ask a, Spots.Spot s, TimeZone tz) {
        List<Spots.Spot> out = new ArrayList<>();
        if (!a.heightSetsDistance()) {
            // 5.0.2 (owner's Seville plan): six places on one line all fell in old-town streets a building hides. Every
            // 30 m or so of the distances that work, nearest the first first, and a little to either side: on the horizon
            // the body may sit just beside the subject (1.5° and 3°); behind you it only lights it (5° and 10°)
            double lo = Math.max(Spots.NEAREST, a.dMin), hi = Math.max(lo, a.dMax);
            double step = Math.max(30, (hi - lo) / 24);
            double[] sides = a.behindYou ? new double[]{0, 5, -5, 10, -10} : new double[]{0, 1.5, -1.5, 3, -3};
            List<double[]> tries = new ArrayList<>();         // {cost, distance, turn}
            for (double d = lo; d <= hi + 1e-6; d += step) {
                for (double turn : sides) {
                    if (turn == 0 && Math.abs(d - s.dist) < step / 2) continue;
                    double cost = Math.abs(d - s.dist) / Math.max(1, s.dist) + Math.abs(turn) / (a.behindYou ? 20 : 6);
                    tries.add(new double[]{cost, d, turn});
                }
            }
            tries.sort((x, y) -> Double.compare(x[0], y[0]));
            for (double[] t : tries) {
                double bearing = (s.bearing + t[2] + 360) % 360;
                double[] at = Astro.destination(i.lat, i.lon, bearing, t[1]);
                Spots.Spot o = new Spots.Spot(s.timeMs, s.alt, s.bodyAz, bearing, at[0], at[1], s.lit, s.rises);
                o.dist = t[1];
                o.near = s.near;
                o.far = s.far;
                out.add(o);
                if (out.size() >= ALONG_TRIES) break;
            }
            return out;
        }
        long day = midnight(s.timeMs, tz);
        double minLit = i.moon ? i.minLit : 0;
        List<Double> hs = new ArrayList<>();
        for (int n = 1; n <= 4; n++) for (int sign = -1; sign <= 1; sign += 2) {
            double h = s.alt + sign * n * Math.max(0.5, (a.hi - a.lo) / 8);
            if (h >= a.lo - 1e-6 && h <= a.hi + 1e-6) hs.add(h);
        }
        for (double h : hs) {
            Spots.Ask one = a.copy();                         // 6.12: the sky and beside kept too
            one.lo = one.hi = h;
            for (Spots.Spot o : findFor(i, one, s.rises, day, 1, minLit)) {
                if (Math.abs(o.timeMs - s.timeMs) < 6 * 3_600_000L) out.add(o);
            }
            if (out.size() >= ALONG_TRIES) break;
        }
        return out;
    }

    /** 4.20 (debugging): what Claude asked of an idea and the distances the app allows it, in one block of plain words. */
    static String traceAsk(Idea i, double[] lens, Spots.Ask a, double[] works) {
        return String.format(Locale.US, "%s · %s %.0f m (%s) · %s %s, %s · %s · heights %.1f°–%.1f° · lens %.0f–%.0f mm\n"
                        + "  app: lenses used %.0f–%.0f mm frame it from %s to %s%s; the heights put you %s",
                i.name, KIND_WORDS[i.kind], i.height, i.heightFrom, body(i), sitsWord(i),
                i.behindYou ? "behind_you" : "behind_subject", LIGHT_WORDS[i.light], i.lo, i.hi, i.lensLo, i.lensHi,
                lens[0], lens[1], Fmt.distance(a.dMin), Fmt.distance(a.dMax),
                i.maxDist < Spots.FARTHEST ? " (on foot, at most " + Fmt.distance(i.maxDist) + ")" : "",
                works[0] > works[1] + 1e-6 ? "nowhere in that range" : a.heightSetsDistance()
                        ? Fmt.distance(works[0]) + " to " + Fmt.distance(works[1]) + " away"
                        : Fmt.distance(Math.sqrt(a.dMin * a.dMax)) + " away (the height does not set it)");
    }

    /** 4.20: a shot's chosen day in numbers. */
    static String traceSpot(Shot s) {
        Spots.Spot sp = s.spot();
        return String.format(Locale.US, "%s, %.1f°\u00A0up, distance %s, lens %.0f mm", sp.rises ? "rising" : "setting", sp.alt,
                Fmt.distance(sp.dist), s.lens);
    }

    /**
     * 4.20 (owner: "changing the plan should not start from scratch"): a saved shot of a trip as a shot of the plan again,
     * from the idea kept when it was saved, or (a shot saved before 4.20) one made from the shot itself: its subject, its
     * side, the body's height at its moment and its distance. Its days are every day of the trip it works on its side
     * (or both, by the idea's light), the one shown the saved moment's. Null when it works on none.
     */
    static Shot fromLine(Trip.Line l, Idea kept, long firstDay, int days, double[] camera, boolean drone) {
        double dist = Astro.distance(l.youLat, l.youLon, l.subLat, l.subLon);
        double[] at = l.moon ? Astro.moon(l.timeMs, l.subLat, l.subLon) : Astro.sun(l.timeMs, l.subLat, l.subLon);
        double[] later = l.moon ? Astro.moon(l.timeMs + 600000, l.subLat, l.subLon) : Astro.sun(l.timeMs + 600000, l.subLat, l.subLon);
        boolean rises = later[1] > at[1];
        Idea i = kept;
        if (i != null && (i.moon != l.moon || i.behindYou != (l.mode == 1))) {
            // 5.10 (owner: "it says sun while it's a moon shot"): the shot was changed after it was planned (the other body
            // on Your shot or in the viewfinder, Replace it); the shot itself is the truth, the kept idea follows it
            i.moon = l.moon;
            i.behindYou = l.mode == 1;
            i.lo = Math.max(0, at[1] - 1);
            i.hi = Math.max(i.lo + 0.5, at[1] + 1);
            i.light = rises ? Spots.RISES : Spots.SETS;
        }
        if (i == null) {
            i = new Idea();
            i.name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name;
            i.lat = l.subLat;
            i.lon = l.subLon;
            i.kind = Math.max(0, Math.min(FrameMath.KIND_HEIGHTS.length - 1, l.kind));
            i.height = l.height > 0 ? l.height : FrameMath.KIND_HEIGHTS[i.kind];
            i.moon = l.moon;
            i.behindYou = l.mode == 1;
            i.fixedDist = Math.max(Spots.NEAREST, dist);
            i.lo = Math.max(0, at[1] - 1);
            i.hi = Math.max(i.lo + 0.5, at[1] + 1);
            i.light = rises ? Spots.RISES : Spots.SETS;
        }
        // 5.15: a moon shot saved thinner than half keeps its own moon (the owner chose it): no half-lit rule for it
        if (l.moon && Astro.moonLit(l.timeMs) < 0.5) i.minLit = 0;
        // a shot already planned is never dropped for the on-foot reach (it was planned before the reach was kept)
        i.maxDist = drone ? Spots.FARTHEST : Math.max(ON_FOOT_MAX, dist + 1);
        double[] lens = lenses(i, camera);
        Spots.Ask a = ask(i, lens);
        double minLit = i.moon ? i.minLit : 0;
        List<Spots.Spot> all = new ArrayList<>();
        if (i.light != Spots.RISES) all.addAll(findFor(i, a, false, firstDay, days, minLit));
        if (i.light != Spots.SETS) all.addAll(findFor(i, a, true, firstDay, days, minLit));
        // 5.15 (owner: a 0% lit moon shot asked "make it later" on Your shot and got the whole plan): a shot already saved
        // is never lost for the planner's own rules (the moon half lit, its heights): it stands as it is, its own moment
        if (all.isEmpty() && l.timeMs > 0) {
            double fromSubject = Astro.bearing(l.subLat, l.subLon, l.youLat, l.youLon);
            Spots.Spot own = new Spots.Spot(l.timeMs, Math.max(0, at[1]), at[0], fromSubject, l.youLat, l.youLon,
                    l.moon ? Astro.moonLit(l.timeMs) : 1, rises);
            own.dist = dist;
            own.near = new double[]{l.youLat, l.youLon};
            own.far = new double[]{l.youLat, l.youLon};
            all.add(own);
        }
        if (all.isEmpty()) return null;
        all.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
        Shot s = new Shot(i, all);
        s.pick = nearest(all, l.timeMs);
        s.lens = Spots.lens(lens[0], lens[1], i.height, s.spot().dist, false);
        s.lineId = l.id;
        return s;
    }

    /** 4.27.1: two ideas that ask for the same shot: one landmark, one body, the same side, light and place on the subject. */
    static boolean sameShot(Idea a, Idea b) {
        return a.name.equalsIgnoreCase(b.name) && a.moon == b.moon && a.behindYou == b.behindYou && a.light == b.light
                && (a.behindYou || a.sits == b.sits);
    }

    /**
     * 4.28.4 (audit: "Moon over the Roman Theatre" gave nothing, with no reason): why the moon gives no shot, said with
     * numbers: thinner than half on the days it stands there, or never that way at those heights.
     */
    static String moonWhy(Idea i, Spots.Ask a, long firstDay, int days) {
        List<Spots.Spot> any = new ArrayList<>();
        if (i.light != Spots.RISES) any.addAll(findAhead(true, i.lat, i.lon, a, false, firstDay, days, 0));
        if (i.light != Spots.SETS) any.addAll(findAhead(true, i.lat, i.lon, a, true, firstDay, days, 0));
        if (any.isEmpty()) return "the moon never stands that way at those heights on these days";
        double lo = 1, hi = 0;
        for (Spots.Spot x : any) {
            lo = Math.min(lo, x.lit);
            hi = Math.max(hi, x.lit);
        }
        String lit = Math.round(lo * 100) == Math.round(hi * 100) ? Math.round(hi * 100) + "%"
                : Math.round(lo * 100) + "% to " + Math.round(hi * 100) + "%";
        return "the moon is only " + lit + " lit when it stands there on these days (half lit or more is needed)";
    }

    /** The clock the planner reads (a test can set it; 0: the phone's). */
    static long clockForTests;

    static long now() { return clockForTests > 0 ? clockForTests : System.currentTimeMillis(); }

    /**
     * 4.28.4 (audit: at 15:04 the plan offered 07:30 and 09:18 today): the spots of {@link Spots#find}, without those
     * already past (or less than ten minutes away: too soon to get there).
     */
    /** 5.8: an idea's days on one side of the day: a landmark's from {@link Spots#find}, a street's from {@link #streetDays}. */
    static List<Spots.Spot> findFor(Idea i, Spots.Ask a, boolean rises, long from, int days, double minLit) {
        if (i.street) return streetDays(i, a.lo, a.hi, rises, from, days, minLit);
        return findAhead(i.moon, i.lat, i.lon, a, rises, from, days, minLit);
    }

    /**
     * 5.8: the moments the sun or moon stands straight down a street, between {@code lo} and {@code hi} degrees up,
     * rising or setting: looking from either end towards the other (the body at the far end). Each spot is where you stand
     * (the near end), its bearing from the far end, which is the shot's subject.
     */
    static List<Spots.Spot> streetDays(Idea i, double lo, double hi, boolean rises, long from, int days, double minLit) {
        List<Spots.Spot> out = new ArrayList<>();
        long soon = now() + 10 * 60_000L;
        long start = Math.max(from, soon), end = from + days * Spots.DAY;
        if (end <= start) return out;
        double dist = Astro.distance(i.lat, i.lon, i.toLat, i.toLon);
        if (dist < 30) return out;
        for (int k = 0; k < 2; k++) {
            double sLat = k == 0 ? i.toLat : i.lat, sLon = k == 0 ? i.toLon : i.lon;      // where you stand
            double fLat = k == 0 ? i.lat : i.toLat, fLon = k == 0 ? i.lon : i.toLon;      // the far end
            double toFar = Astro.bearing(sLat, sLon, fLat, fLon), fromFar = Astro.bearing(fLat, fLon, sLat, sLon);
            for (Astro.Hit h : Astro.searchAll(i.moon, sLat, sLon, toFar, start, end)) {
                if (h.alt < lo - 0.01 || h.alt > hi + 0.01 || h.lit < minLit) continue;
                double[] p0 = i.moon ? Astro.moon(h.timeMs, sLat, sLon) : Astro.sun(h.timeMs, sLat, sLon);
                double[] p1 = i.moon ? Astro.moon(h.timeMs + 120_000, sLat, sLon) : Astro.sun(h.timeMs + 120_000, sLat, sLon);
                boolean up = p1[1] > p0[1];
                if (up != rises) continue;
                Spots.Spot sp = new Spots.Spot(h.timeMs, h.alt, toFar, fromFar, sLat, sLon, h.lit, up);
                sp.dist = dist;
                sp.near = new double[]{sLat, sLon};
                sp.far = new double[]{sLat, sLon};
                out.add(sp);
            }
        }
        out.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
        return out;
    }

    /** 5.8: a street that does not line up on the trip's days: the next days it does this year, said as dates. */
    static String streetWhy(Idea i, double lo, double hi, long firstDay, int days, TimeZone tz) {
        double minLit = i.moon ? i.minLit : 0;
        List<Spots.Spot> later = new ArrayList<>();
        long after = firstDay + days * Spots.DAY;
        if (i.light != Spots.RISES) later.addAll(streetDays(i, lo, hi, false, after, 366, minLit));
        if (i.light != Spots.SETS) later.addAll(streetDays(i, lo, hi, true, after, 366, minLit));
        later.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
        if (later.isEmpty()) return "the " + body(i) + " never stands straight down it that low in the coming year";
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("MMM d", Locale.US);
        f.setTimeZone(tz);
        long first = later.get(0).timeMs;
        String b = f.format(new java.util.Date(first));
        for (int k = 1; k < later.size(); k++) {          // the next stretch of days it lines up, after a gap
            if (later.get(k).timeMs - later.get(k - 1).timeMs > 5 * Spots.DAY) {
                b += " and " + f.format(new java.util.Date(later.get(k).timeMs));
                break;
            }
        }
        return "it lines up on other days: next " + b + " (not on your days)";
    }

    static List<Spots.Spot> findAhead(boolean moon, double lat, double lon, Spots.Ask a, boolean rises, long from, int days,
                                      double minLit) {
        List<Spots.Spot> out = new ArrayList<>(Spots.find(moon, lat, lon, a, rises, from, days, minLit));
        long soon = now() + 10 * 60_000L;
        out.removeIf(x -> x.timeMs < soon);
        return out;
    }

    /** 4.27.1: what an idea asks for, in a few words: "Sunset · the sun on top", "Moonrise · behind you". */
    static String intent(Idea i) {
        String body = i.moon ? "Moon" : "Sun";
        String when = i.light == Spots.SETS ? body + "set" : i.light == Spots.RISES ? body + "rise" : body;
        String where;
        if (i.behindYou) where = "behind you";
        else if (i.sits == Spots.HORIZON) where = "on the horizon";
        else if (i.sits == Spots.MIDDLE) where = "behind the middle";
        else if (i.sits == Spots.ON_TOP) where = "on top";
        else where = Math.round(i.lo) + "° to " + Math.round(i.hi) + "°\u00A0up";
        return when + " · " + where;
    }

    /** 4.20: an idea as kept beside its saved shot (Claude's words for it, the time zone, where its height came from). */
    static String keep(Idea i, TimeZone tz) {
        try {
            JSONObject o = ideasJsonArray(java.util.Collections.singletonList(i)).getJSONObject(0);
            return o.put("tz", tz.getID()).put("height_from", i.heightFrom).put("fixed_dist", i.fixedDist)
                    .put("dist_lo", i.distLo).put("dist_hi", i.distHi).put("sits_code", i.sits).toString();
        } catch (JSONException e) {
            return "";
        }
    }

    /** 4.20: the idea kept beside a saved shot, or null. */
    static Idea kept(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(json);
            Answer a = parse(new JSONObject().put("ideas", new JSONArray().put(o)).toString(), 2);
            if (a.ideas.isEmpty()) return null;
            Idea i = a.ideas.get(0);
            i.heightFrom = o.optString("height_from", i.heightFrom);
            i.fixedDist = o.optDouble("fixed_dist", 0);
            i.distLo = o.optDouble("dist_lo", 0);
            i.distHi = o.optDouble("dist_hi", 0);
            if (o.has("sits_code")) i.sits = o.optInt("sits_code", i.sits);    // "Any" (height only) has no word in the schema
            return i;
        } catch (JSONException e) {
            return null;
        }
    }

    /** 4.20: the last request to Claude and its answer, as sent and as read (for the planner's debug page). */
    static volatile String lastPrompt = "", lastAnswer = "";

    /**
     * 4.11.1: what is wrong with standing at this spot on foot, in words, or null when nothing is known to be: on water,
     * inside a building (the map's colours, {@link Ground}), or a building hiding the part of the subject the shot is about
     * (when Settings counts the buildings). Asks the network: never on the main thread. Unknown (offline) is no problem.
     */
    static String problem(android.content.Context c, Idea i, Spots.Spot s) { return problem(c, i, s, null); }

    /** Less of the subject than this hidden is an open view. */
    static final double OPEN_SHARE = 0.4;

    /** The same; {@code hidden[0]}: how much of the subject a building hides from there (0 to 1), blocked or not. */
    static String problem(android.content.Context c, Idea i, Spots.Spot s, double[] hidden) {
        int g = Ground.at(s.lat, s.lon, c.getPackageName());
        if (g == Ground.WATER) return "This spot is on water";
        Buildings.Area area = Buildings.loadNow(c, s.lat, s.lon, i.lat, i.lon, true);
        // 5.0.2 (owner's Seville plan: six of eight left out): the map's colours read a narrow old-town street as "inside
        // a building" (most of the 25 m round it is roofs); the buildings' real outlines decide when they are known
        if (Ground.inBuilding(g, area != null, Buildings.standsIn(area, s.lat, s.lon, 2))) return "This spot is inside a building";
        if (!Buildings.on(c)) return null;
        if (Buildings.ignored(c, i.lat, i.lon)) return null;    // 5.14 (owner): a building you said is not in the way
        Buildings.Cover cover = Buildings.cover(area, s.lat, s.lon, i.lat, i.lon, i.height);
        if (hidden != null && cover != null) hidden[0] = cover.whole ? 1 : i.height > 0 ? cover.hides / i.height : 0;
        return Buildings.blocks(cover, i.height, i.behindYou ? Spots.HORIZON : i.sits) ? Buildings.coverWords(cover) : null;
    }

    /** "2027-06-04": a moment's date where the city is. */
    /** 6.16: "Dec 21". */
    static String shortDay(long ms, TimeZone tz) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("MMM d", Locale.US);
        f.setTimeZone(tz);
        return f.format(new java.util.Date(ms));
    }

    static String date(long ms, TimeZone tz) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(tz);
        return f.format(new java.util.Date(ms));
    }

    /** A busy time as {from, to} ms where the city is; null when its date or times cannot be read. No end: an hour. */
    static long[] busyMs(Busy b, TimeZone tz) {
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            f.setTimeZone(tz);
            f.setLenient(false);
            String from = b.from.isEmpty() ? "09:00" : b.from;
            long a = f.parse(b.date + " " + from).getTime();
            long z = b.to.isEmpty() ? a + 3600000L : f.parse(b.date + " " + b.to).getTime();
            if (z < a) z += Spots.DAY;
            return new long[]{a, z};
        } catch (java.text.ParseException | RuntimeException e) {
            return null;
        }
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
        List<Spots.Spot> found = findFor(s.idea, ask(s.idea, lenses(s.idea, camera)), rises,
                from, days, s.idea.moon ? s.idea.minLit : 0);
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
        List<Spots.Spot> found = findFor(s.idea, ask(s.idea, lenses(s.idea, camera)),
                s.spot().rises, dayStart, 1, s.idea.moon ? s.idea.minLit : 0);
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

    /**
     * 4.7: the subject's real height, typed: the shot is worked out again (for Middle and On top the height sets the
     * distance), on its side of the day over its days, the nearest to the day it was on. False when nothing works then
     * (the height is kept, the shot's old days stay).
     */
    static boolean setHeight(Shot s, double metres, long from, int days, double[] camera) {
        s.idea.height = metres;
        s.idea.heightFrom = "you";
        List<Spots.Spot> found = new ArrayList<>();
        Spots.Ask a = ask(s.idea, lenses(s.idea, camera));
        double minLit = s.idea.moon ? s.idea.minLit : 0;
        boolean rises = s.spot().rises;
        found.addAll(findFor(s.idea, a, rises, from, days, minLit));
        if (found.isEmpty()) return false;
        long was = s.spot().timeMs;
        s.days.clear();
        s.days.addAll(found);
        pickDay(s, nearest(s.days, was), camera);
        return true;
    }

    /**
     * 4.21: the days an edited idea works on one side of the day over the trip, soonest first (none: it never does). The
     * shot is not changed: the edit page shows the answer before Save.
     */
    static List<Spots.Spot> rework(Idea i, boolean rises, long from, int days, double[] camera) {
        double minLit = i.moon ? i.minLit : 0;
        List<Spots.Spot> found = new ArrayList<>(findFor(i, ask(i, lenses(i, camera)), rises, from, days, minLit));
        found.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
        return found;
    }

    /**
     * 4.24 (owner: "the applicable ranges don't appear"): the highest the body gets on the trip's days, every 15 minutes
     * (the moon only while half lit or more, as the plan asks of it); every height from the horizon to it is reached on
     * each side of the day.
     */
    static double highest(boolean moon, double lat, double lon, long from, int days) {
        double top = -90;
        for (long t = from; t < from + days * Spots.DAY; t += 15 * 60_000L) {
            if (moon && Astro.moonLit(t) < 0.5) continue;
            double alt = (moon ? Astro.moon(t, lat, lon) : Astro.sun(t, lat, lon))[1];
            if (alt > top) top = alt;
        }
        return top;
    }

    /** 4.21: an edited idea and the days it works become the shot's, on the day nearest the one it had. */
    static void apply(Shot s, Idea i, List<Spots.Spot> found, double[] camera) {
        apply(s, i, found, camera, s.spot().timeMs);
    }

    /** 4.30: the same, on the day nearest a moment chosen on the edit page. */
    static void apply(Shot s, Idea i, List<Spots.Spot> found, double[] camera, long want) {
        long was = want;
        Idea o = s.idea;
        o.height = i.height; o.heightFrom = i.heightFrom; o.behindYou = i.behindYou; o.sits = i.sits; o.lo = i.lo; o.hi = i.hi;
        o.moon = i.moon;
        o.fixedDist = i.fixedDist; o.distLo = i.distLo; o.distHi = i.distHi; o.lensLo = i.lensLo; o.lensHi = i.lensHi;
        s.days.clear();
        s.days.addAll(found);
        pickDay(s, nearest(s.days, was), camera);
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
        l.lens = s.lens;                                   // 6.42: the card's own lens, not the last one used
        l.city = city;
        if (i.street) {                                    // 5.8: a street reopens in Line up a street, the far end its end
            boolean atTo = Astro.distance(sp.lat, sp.lon, i.toLat, i.toLon) < Astro.distance(sp.lat, sp.lon, i.lat, i.lon);
            Trip.Line st = new Trip.Line("plan", i.name, sp.lat, sp.lon, atTo ? i.lat : i.toLat, atTo ? i.lon : i.toLon, 0);
            st.height = 0;
            st.kind = l.kind;
            st.timeMs = sp.timeMs;
            st.moon = i.moon;
            st.subjectName = i.name;
            st.named = l.named;
            st.tool = Flow.LINE;
            st.city = city;
            return st;
        }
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
        double[] range = r.range();
        b.append("You plan a photographer's visit for SunWhere, an app that finds where to stand so the sun or the moon "
                + "sits exactly where they want it on a subject. You choose the subjects and how to shoot them; the app "
                + "works out every time and every spot from real sun and moon positions. Never give times or say where "
                + "the sun will be: the app does that and drops ideas that do not work.\n\n");
        b.append("City: ").append(r.city).append(String.format(Locale.US, " (near %.4f, %.4f)\n", r.lat, r.lon));
        b.append("Visit: ").append(first).append(r.days > 1 ? " to " + last : "").append(" (").append(r.days)
                .append(r.days == 1 ? " day)\n" : " days)\n");
        b.append(r.cameras.size() > 1 ? "Cameras (they bring all of them): " : "Camera: ").append(r.cameraWords())
                .append(String.format(Locale.US, "; in full-frame terms %.0f to %.0f mm (a phone's 1x is about 24 mm)\n", range[0], range[1]));
        b.append("Light: ").append(r.bodies == 0 ? "the sun only" : r.bodies == 1 ? "the moon only" : "the sun and the moon").append('\n');
        b.append(r.drone ? "They fly a drone: a spot may be over water or a roof.\n" : "On foot: spots must be on land, and the "
                + "app keeps none farther than " + Math.round(ON_FOOT_MAX) + " m from its subject.\n");
        b.append("Distance: for on_top the photographer stands about height_m / tan(body height) from the subject (middle: "
                + "half that); a 140 m tower with the body on top at 5 degrees means 1.6 km away, at 15 degrees 520 m. So for "
                + "a tall subject choose higher bodies, or horizon or behind_you; aim for 150 m to 1.2 km. The longest lens "
                + "only matters for framing, never pick heights that need a long walk away.\n");
        b.append("Crowded old towns hide most spots inside or behind buildings: prefer views across a river, a square, a park "
                + "or a wide avenue, and give a height range of several degrees so the app can move along the line to a "
                + "clear spot. For on_top and middle the lens range must reach wide enough for that close distance.\n");
        b.append("Streets: a long straight street, avenue, bridge or path the body sets or rises straight down (as "
                + "Manhattanhenge) is an idea too: street true, lat and lon at one end of its straight stretch and "
                + "street_end_lat and street_end_lon at the other (follow the street itself, at least 300 m apart, exact), "
                + "kind building, sits horizon, side behind_subject, the body's height range low (0 to 6, or to 12 when the "
                + "buildings along it are tall); the app finds the days it lines up, looking from either end. When they ask "
                + "for a street lining up, give two or three such streets.\n");
        b.append("Give more ideas rather than fewer: the app drops what does not work on the days, so offer several "
                + "angles of the best landmarks and some alternatives.\n");
        if (!r.wishes.trim().isEmpty()) b.append("Their words: ").append(r.wishes.trim()).append('\n');
        if (!r.taste.trim().isEmpty()) b.append("Shots this photographer planned by hand before (learn their taste: the "
                + "subjects, sun or moon, the side of the day, how high and how far; lean your ideas that way unless their "
                + "words say otherwise):\n").append(r.taste.trim()).append('\n');
        if (!r.plans.trim().isEmpty()) {
            b.append("What they have planned already (attractions, tours, meals; their words): ").append(r.plans.trim())
                    .append("\nUse it: when a planned attraction can be photographed from outside, make it an idea (from_plan "
                            + "true) with the date they are there as day (YYYY-MM-DD, within the visit; empty when they gave "
                            + "none); prefer other ideas near where they will be. List every planned time as busy (date, from "
                            + "and to as HH:MM in the city's time, what), so no shot is put in it; a morning is 09:00 to 12:00, "
                            + "an afternoon 13:00 to 17:00, an evening 18:00 to 21:00 when they give no hour. If a planned "
                            + "place or day is unclear and it matters, ask about it.\n");
        }
        for (String[] qa : r.answers) b.append("You asked: ").append(qa[0]).append(" They answered: ").append(qa[1]).append('\n');
        if (r.change != null && r.before != null) {
            b.append("\nThe plan had these ideas: ").append(ideasJson(r.before)).append("\nThey ask to change it: ")
                    .append(r.change).append("\nGive the whole new list of ideas (keep the ones they did not ask to change).\n");
        }
        b.append("\nGive 8 to ").append(MAX_IDEAS).append(" ideas, the best first (the app keeps the first ones when two "
                + "want the same hour). For each: a real landmark a visitor can see from outside (towers, bridges, domes, "
                + "minarets, monuments, a peak), its exact coordinates, its kind and real height in metres; the body; where "
                + "the body sits on it (horizon: on the skyline beside or behind it; middle: behind its middle; on_top: just "
                + "on its top) and the side (behind_subject: the body behind it, a silhouette or a glow; behind_you: the "
                + "body lights it, low warm light on its face); sunset, sunrise or any; the body's height range in degrees "
                + "(0 to 40; low, 1 to 6, for golden light and big moons); the lens range in full-frame mm within the camera's. "
                + "Heights matter: the app works out the distance from them, so give the published height and say when "
                + "you are not sure (height_sure false); never round a building up to a famous tower's height. "
                + "Their words come first: when they ask for sunsets (or sunrises, the moon, a time of day), every idea "
                + "is that, with light set to match (sunsets: light \"sunset\", never \"any\"); only when their words "
                + "say nothing about it, spread the ideas over evenings and mornings. Spread them over the city. "
                + "If the city cannot be placed or their words "
                + "cannot be read, give no ideas and one short question with two to four answers to choose from; otherwise "
                + "the question is empty. Write 'why' and 'note' in short plain sentences, no jargon");
        String lang = words == null ? "" : words.getDisplayLanguage(Locale.ENGLISH);
        b.append(lang.isEmpty() || lang.equals("English") ? ".\n" : ", in English.\n");
        return b.toString();
    }

    static String ideasJson(List<Idea> ideas) {
        return ideasJsonArray(ideas).toString();
    }

    private static JSONArray ideasJsonArray(List<Idea> ideas) {
        JSONArray a = new JSONArray();
        try {
            for (Idea i : ideas) {
                a.put(new JSONObject().put("name", i.name).put("lat", i.lat).put("lon", i.lon).put("kind", KIND_WORDS[i.kind])
                        .put("height_m", i.height).put("body", i.moon ? "moon" : "sun").put("sits", sitsWord(i))
                        .put("side", i.behindYou ? "behind_you" : "behind_subject").put("light", LIGHT_WORDS[i.light])
                        .put("height_low", i.lo).put("height_high", i.hi).put("lens_low_mm", i.lensLo).put("lens_high_mm", i.lensHi)
                        .put("why", i.why).put("day", i.day).put("from_plan", i.fromPlan)
                        .put("height_sure", !"estimate".equals(i.heightFrom)).put("wiki", i.wiki)
                        .put("street", i.street).put("street_end_lat", i.street ? i.toLat : 0).put("street_end_lon", i.street ? i.toLon : 0));
            }
        } catch (JSONException ignored) {
        }
        return a;
    }

    /** The JSON schema of the answer, by hand (the SDK's derivation needs a method Android lacks; 3.31). */
    static JsonOutputFormat.Schema schema() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("name", prop("string", "The landmark's name, as a visitor knows it"));
        p.put("lat", prop("number", "Latitude of the landmark itself, 5 decimals"));
        p.put("lon", prop("number", "Longitude of the landmark itself, 5 decimals"));
        p.put("kind", choice("What it is: tower only for a slim tower, mast or minaret; an office, hotel or bank block is a building", KIND_WORDS));
        p.put("height_m", prop("number", "Its real height in metres, to the roof or tip, as published"));
        p.put("height_sure", prop("boolean", "true only when you know the published height; false when it is your estimate"));
        p.put("body", choice("The sun or the moon", "sun", "moon"));
        p.put("sits", choice("Where the body sits on the subject", SITS_WORDS));
        p.put("side", choice("Body behind the subject, or behind the photographer lighting it", "behind_subject", "behind_you"));
        p.put("light", choice("Which side of the day", LIGHT_WORDS));
        p.put("height_low", prop("number", "Lowest height of the body, degrees above the horizon, 0 to 40"));
        p.put("height_high", prop("number", "Highest height of the body, degrees, at least height_low"));
        p.put("lens_low_mm", prop("number", "Shortest lens, full-frame mm, within the camera's"));
        p.put("lens_high_mm", prop("number", "Longest lens, full-frame mm, within the camera's"));
        p.put("why", prop("string", "One short sentence: why this shot"));
        p.put("wiki", prop("string", "The exact title of the landmark's English Wikipedia article; empty if it has none"));
        p.put("day", prop("string", "The date they are at this place by their own plans, YYYY-MM-DD; empty if none"));
        p.put("from_plan", prop("boolean", "true when the place is one of the attractions they have planned"));
        p.put("street", prop("boolean", "true when the idea is a straight street (or avenue, bridge, path) to look down, "
                + "the body at its far end; lat and lon are then one end of its straight stretch"));
        p.put("street_end_lat", prop("number", "For a street: latitude of the other end of the straight stretch; else 0"));
        p.put("street_end_lon", prop("number", "For a street: longitude of the other end of the straight stretch; else 0"));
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
        Map<String, Object> bp = new LinkedHashMap<>();
        bp.put("date", prop("string", "YYYY-MM-DD"));
        bp.put("from", prop("string", "Start, HH:MM in the city's time"));
        bp.put("to", prop("string", "End, HH:MM in the city's time"));
        bp.put("what", prop("string", "What they do then, in a few words"));
        Map<String, Object> busyItem = new LinkedHashMap<>();
        busyItem.put("type", "object");
        busyItem.put("properties", bp);
        busyItem.put("required", new ArrayList<>(bp.keySet()));
        busyItem.put("additionalProperties", false);
        Map<String, Object> busy = new LinkedHashMap<>();
        busy.put("type", "array");
        busy.put("description", "Every time their own plans already take; empty when they gave none");
        busy.put("items", busyItem);
        Map<String, Object> top = new LinkedHashMap<>();
        top.put("busy", busy);
        top.put("question", prop("string", "One short question, only when you cannot plan without it; else empty"));
        top.put("options", options);
        top.put("note", prop("string", "One short sentence about the plan as a whole; may be empty"));
        top.put("ideas", ideas);
        return JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(top))
                .putAdditionalProperty("required", JsonValue.from(Arrays.asList("question", "options", "note", "ideas", "busy")))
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
            i.name = plainName(x.optString("name", ""));
            i.lat = x.optDouble("lat", Double.NaN);
            i.lon = x.optDouble("lon", Double.NaN);
            if (i.name.isEmpty() || Double.isNaN(i.lat) || Double.isNaN(i.lon) || Math.abs(i.lat) > 85 || Math.abs(i.lon) > 180) continue;
            i.kind = Math.max(0, Arrays.asList(KIND_WORDS).indexOf(x.optString("kind", "building")));
            double h = x.optDouble("height_m", 0);
            i.height = h >= 1 && h <= 9000 ? h : FrameMath.KIND_HEIGHTS[i.kind];
            i.heightFrom = h >= 1 && h <= 9000 && x.optBoolean("height_sure", false) ? "claude" : "estimate";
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
            i.wiki = x.optString("wiki", "").trim();
            String day = x.optString("day", "").trim();
            i.day = day.matches("\\d{4}-\\d{2}-\\d{2}") ? day : "";
            i.fromPlan = x.optBoolean("from_plan", false);
            if (x.optBoolean("street", false)) {
                double tl = x.optDouble("street_end_lat", Double.NaN), tn = x.optDouble("street_end_lon", Double.NaN);
                if (!Double.isNaN(tl) && !Double.isNaN(tn) && Math.abs(tl) <= 85 && Math.abs(tn) <= 180
                        && Astro.distance(i.lat, i.lon, tl, tn) >= 30 && Astro.distance(i.lat, i.lon, tl, tn) <= 20000) {
                    i.street = true;
                    i.toLat = tl;
                    i.toLon = tn;
                    i.sits = Spots.HEIGHT;
                    i.behindYou = false;
                    i.lo = Math.max(0, Math.min(i.lo, 30));
                    i.hi = Math.max(i.lo + 1, Math.min(i.hi, 30));
                }
            }
            a.ideas.add(i);
        }
        JSONArray busy = o.optJSONArray("busy");
        if (busy != null) for (int k = 0; k < busy.length() && k < 40; k++) {
            JSONObject x = busy.optJSONObject(k);
            if (x == null) continue;
            Busy bz = new Busy();
            bz.date = x.optString("date", "").trim();
            bz.from = x.optString("from", "").trim();
            bz.to = x.optString("to", "").trim();
            bz.what = x.optString("what", "").trim();
            if (bz.date.matches("\\d{4}-\\d{2}-\\d{2}")) a.busy.add(bz);
        }
        return a;
    }

    /** How long Claude thinks ({@code ClaudeLiveTest} times the choices). */
    static OutputConfig.Effort EFFORT = OutputConfig.Effort.MEDIUM;

    /** One request to Claude, on this thread. */
    static Answer ask(String apiKey, Request r) throws JSONException {
        if (fake != null) return fake.answer(r);
        AnthropicClient client = Covers.client(apiKey);
        try {
            MessageCreateParams params = MessageCreateParams.builder()
                    .model(Covers.CLAUDE_MODEL)
                    .maxTokens(16000L)
                    .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    .outputConfig(OutputConfig.builder().effort(EFFORT)
                            .format(JsonOutputFormat.builder().schema(schema()).build()).build())
                    .addUserMessage(lastPrompt = prompt(r, Locale.getDefault()))
                    .build();
            Message m = client.messages().create(params);
            if (m.stopReason().map(StopReason.REFUSAL::equals).orElse(false)) {
                Answer a = new Answer();
                a.note = "Claude declined to plan this. Try other words.";
                return a;
            }
            StringBuilder text = new StringBuilder();
            m.content().forEach(cb -> cb.text().ifPresent(t -> text.append(t.text())));
            lastAnswer = text.toString();
            return parse(lastAnswer, r.bodies);
        } finally {
            client.close();
        }
    }

    /**
     * 4.20 (owner: "allow debugging in the AI planner, to check with Claude directly what's happening"): a plain question
     * to Claude about the plan, with what it was asked, what it answered and how the app worked each idea out. History is
     * {question, answer} pairs, the oldest first. On this thread.
     */
    static String debugAsk(String apiKey, String context, List<String[]> history, String question) {
        if (fake != null) return "(test) " + question;
        AnthropicClient client = Covers.client(apiKey);
        try {
            MessageCreateParams.Builder b = MessageCreateParams.builder()
                    .model(Covers.CLAUDE_MODEL)
                    .maxTokens(4000L)
                    .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    .system("You help the owner of SunWhere, a photography app, debug its AI planner. You planned the ideas; "
                            + "the app worked out every time, spot and distance from them. Below is everything: your request, "
                            + "your answer and the app's working. Explain plainly and briefly what happened and why, point at "
                            + "the number that causes a problem, and say what to change (in your ideas, the prompt or the "
                            + "app). Plain text: no headings, no bold, no markdown.\n\n" + context);
            for (String[] qa : history) b.addUserMessage(qa[0]).addAssistantMessage(qa[1]);
            Message m = client.messages().create(b.addUserMessage(question).build());
            StringBuilder text = new StringBuilder();
            m.content().forEach(cb -> cb.text().ifPresent(t -> text.append(t.text())));
            return plainText(text.toString());
        } finally {
            client.close();
        }
    }

    /** 4.25 (audit: debug answers showed "**17:20**"): Claude's markdown as plain words for a text view. */
    static String plainText(String md) {
        return md.replaceAll("\\*\\*(.+?)\\*\\*", "$1").replaceAll("__(.+?)__", "$1").replaceAll("(?m)^#{1,6}\\s*", "")
                .replaceAll("(?m)^\\s*[*-]\\s+", "• ").replace("`", "").trim();
    }

    /** Words for a failure: Covers' for the key and the service, the planner's own for the rest. */
    static String reason(Throwable e) {
        for (Throwable c = e.getCause(); c != null && c != c.getCause(); c = c.getCause())   // 5.27: a dropped connection
            if (c instanceof java.io.IOException) return "The connection to Claude dropped. Try again.";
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

    /**
     * Says what the planner is doing, on the worker's thread (4.5, owner: "tell the user more of what's happening"):
     * a step starts (the one before is done), and the step under way says more ({@link #detail}).
     */
    interface Progress {
        void step(String words);
        default void detail(String words) {}
    }

    /**
     * The whole of it, on a worker thread: Claude's ideas, each landmark's place checked against the map (Claude's
     * coordinates can be a street off), then the app's sums. A question comes back as an Answer with no plan.
     */
    static Object plan(Context c, String apiKey, Request r, Progress progress) throws JSONException {
        if (fake == null && r.taste.isEmpty()) r.taste = Taste.words(c, r.lat, r.lon);
        progress.step("Claude is choosing what to shoot in " + r.city);
        progress.detail(r.plans.trim().isEmpty() ? "Reading your words, your camera and your days"
                : "Reading your words, your camera, your days and your plans");
        Answer a = ask(apiKey, r);
        return a.ideas.isEmpty() ? a : work(c, r, a, progress);
    }

    /**
     * 6.42 (measured: after Claude's 40 s the app's own half took as long again, one request after another): what the sums
     * read of each place (its buildings, the map's picture, the forecast) is fetched while the places are still looked
     * up, a few at a time. Only what they would ask for anyway; a failure here is asked again there.
     */
    private static void readAhead(Context c, Request r, Idea i, java.util.concurrent.Executor ex) {
        final double lat = i.lat, lon = i.lon;
        final boolean street = i.street;
        ex.execute(() -> {
            try {
                Weather.blocking(c, lat, lon);
                if (r.drone || street) return;
                for (double b = 45; b < 360; b += 90) {          // the squares round it, where the spots will be
                    double[] at = Astro.destination(lat, lon, b, 450);
                    Ground.at(at[0], at[1], c.getPackageName());
                    Buildings.loadNow(c, at[0], at[1], lat, lon, true);
                }
            } catch (RuntimeException e) {
                CrashLog.caught(c, "planner read ahead", e);
            }
        });
    }

    /** The app's half: the places on the map, then every sum. Tried on its own against the real network by PlannerLiveTest. */
    static Plan work(Context c, Request r, Answer a, Progress progress) {
        java.util.concurrent.ExecutorService ahead = java.util.concurrent.Executors.newFixedThreadPool(3);
        try {
            return work(c, r, a, progress, ahead);
        } finally {
            ahead.shutdownNow();
        }
    }

    private static Plan work(Context c, Request r, Answer a, Progress progress, java.util.concurrent.Executor ahead) {
        for (Idea i : a.ideas) i.maxDist = r.drone ? Spots.FARTHEST : ON_FOOT_MAX;
        StringBuilder names = new StringBuilder();
        for (Idea i : a.ideas) names.append(names.length() > 0 ? ", " : "").append(i.name);
        progress.detail(a.ideas.size() + " ideas: " + names);
        if (!a.busy.isEmpty()) progress.detail(a.ideas.size() + " ideas: " + names + ". Kept clear: "
                + a.busy.size() + (a.busy.size() == 1 ? " planned time" : " planned times"));
        int n = 0;
        progress.step("Finding the places on the map");
        if (fake == null) for (Idea i : a.ideas) {
            progress.detail(i.name + " (" + (++n) + " of " + a.ideas.size() + ")");
            readAhead(c, r, i, ahead);
            if (i.street) continue;                          // 5.8: a street's ends are its own; the map's point is its middle
            long asked = System.currentTimeMillis();
            List<Places.Place> found = Places.searchNow(i.name, new double[]{r.lat, r.lon});
            if (found != null) for (Places.Place p : found) {
                if (Astro.distance(p.lat, p.lon, i.lat, i.lon) < 3000) {     // the map's point for the same thing
                    i.lat = p.lat;
                    i.lon = p.lon;
                    if (p.height > 0) {                                    // the map's own tag wins (4.7)
                        i.height = p.height;
                        i.heightFrom = "map";
                    }
                    break;
                }
            }
            try {
                // Nominatim: one search a second, counted from when it was asked (6.42: it slept after the answer too)
                if (n < a.ideas.size()) Thread.sleep(Math.max(0, 1100 - (System.currentTimeMillis() - asked)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        else progress.detail(a.ideas.size() + " places");
        String body = r.bodies == 0 ? "sun" : r.bodies == 1 ? "moon" : "sun and moon";
        progress.step("Working out the " + body + " for each day");
        progress.detail("Where to stand and when, for " + r.days + (r.days == 1 ? " day" : " days") + ", from real "
                + body + " positions");
        double[] range = r.range();
        // 4.9: on foot, a spot is kept only when no building hides the subject's part the shot is about;
        // 4.11.1 (owner: "still suggesting places in the water"): and only when it is on land, not in a building
        java.util.Map<String, Double> seen = new java.util.HashMap<>();   // 5.0.2: the days share their places (~10 m)
        Sight view = fake != null || r.drone ? null : new Sight() {
            /** How much of the subject is hidden from there; 2 when nobody can stand there or it hides the shot's part. */
            private double hidden(Idea i, Spots.Spot s) {
                String key = System.identityHashCode(i) + ":" + Math.round(s.lat * 1e4) + ":" + Math.round(s.lon * 1e4);
                Double got = seen.get(key);
                if (got != null) return got;
                progress.detail("Checking " + i.name + "'s spot: on land, and nothing in the way");
                double[] h = {0};
                got = problem(c, i, s, h) == null ? Math.min(1, h[0]) : 2.0;
                seen.put(key, got);
                return got;
            }

            @Override public boolean clear(Idea i, Spots.Spot s) { return hidden(i, s) <= 1; }

            @Override public boolean open(Idea i, Spots.Spot s) { return hidden(i, s) < OPEN_SHARE; }
        };
        Plan p = assemble(a.ideas, r.firstDay, r.days, range, r.tz, a.busy, view);
        if (p.shots.isEmpty() && !a.ideas.isEmpty()) {
            // 4.30 (owner: "all recommendations": a planner that never comes back empty): nothing worked as asked, so the
            // same ideas are tried again wider, and the plan says what was widened
            progress.detail("Nothing worked as asked: trying any light, more heights and any distance");
            Plan wide = assemble(widened(a.ideas, range), r.firstDay, r.days, range, r.tz, a.busy, view);
            if (!wide.shots.isEmpty()) {
                wide.note = WIDENED;
                wide.trace.addAll(0, p.trace);
                p = wide;
            }
        }
        // 6.41 (three blind runs: "what should I do about it?"): how many ideas were widened is in Debug the plan, not on the plan
        if (fake == null && !p.shots.isEmpty()) {
            progress.detail("Looking at the forecast for each day");
            String w = preferWeather(p, (s, t) -> {
                Weather.Forecast f = Weather.blocking(c, s.idea.lat, s.idea.lon);
                return f == null ? null : f.at(t);
            }, range, r.tz);
            if (!w.isEmpty()) p.note = p.note.isEmpty() ? w : p.note + " " + w;
        }
        progress.step("Sharing out the days");
        progress.detail(p.shots.size() + (p.shots.size() == 1 ? " shot" : " shots") + ", no two in the same hour"
                + (p.busy.isEmpty() ? "" : ", none in your plans") + (p.leftOut.isEmpty() ? "" : "; " + p.leftOut.size() + " left out"));
        // 6.42 (blind runs: a sentence of praise, cut): Claude's words on the plan as a whole only when there is no shot to show
        if (p.shots.isEmpty() && !a.note.isEmpty()) p.note = p.note.isEmpty() ? a.note : p.note + " " + a.note;
        return p;
    }

    /**
     * 5.0 (owner: "implement all": weather picks the day): each shot with other days that work moves to the one with the
     * better sky (a clear sky or glowing high clouds over a spoiling one), keeping 90 minutes from every other shot and
     * out of the busy times. {@code sky} gives the forecast hour at a shot's moment, or null (beyond the forecast,
     * offline). Returns the words for the plan's note ("" when nothing moved); each moved shot's day is said in it.
     */
    static String preferWeather(Plan plan, java.util.function.BiFunction<Shot, Long, Weather.Hour> sky, double[] camera, TimeZone tz) {
        List<String> moved = new ArrayList<>();
        for (Shot s : plan.shots) {
            if (s.days.size() < 2) continue;
            Weather.Hour now = sky.apply(s, s.spot().timeMs);
            if (now == null) continue;
            int was = Weather.verdict(now, s.idea.moon).kind;
            if (was >= 1) continue;
            int best = -1, bestKind = was;
            for (int k = 0; k < s.days.size(); k++) {
                if (k == s.pick) continue;
                long t = s.days.get(k).timeMs;
                boolean clash = false;
                for (Shot o : plan.shots) if (o != s && Math.abs(o.spot().timeMs - t) < APART) clash = true;
                for (long[] b : plan.busy) if (t > b[0] - BUSY_MARGIN && t < b[1] + BUSY_MARGIN) clash = true;
                if (clash) continue;
                Weather.Hour h = sky.apply(s, t);
                if (h == null) continue;
                int kind = Weather.verdict(h, s.idea.moon).kind;
                if (kind > bestKind) {
                    bestKind = kind;
                    best = k;
                }
            }
            if (best < 0) continue;
            String from = date(s.spot().timeMs, tz), fromDay = shortDay(s.spot().timeMs, tz);
            pickDay(s, best, camera);
            // 6.16 (first-use review: the note read as jargon): "Big Ben to Dec 21 (Dec 20 looks cloudy)"
            moved.add(s.idea.name + " to " + shortDay(s.spot().timeMs, tz) + " (" + fromDay + " looks " + (was < 0 ? "bad" : "cloudy") + ")");
            plan.trace.add(s.idea.name + ": moved for the weather from " + from + " to " + date(s.spot().timeMs, tz));
        }
        if (moved.isEmpty()) return "";
        return "Moved for a better sky: " + String.join("; ", moved) + ".";
    }

    /** 6.41.1 (a blind run: "Sunset behind Big Ben (Elizabeth"): a landmark's name without its other name in brackets. */
    static String plainName(String s) {
        String n = s.trim(), cut = n.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
        return cut.isEmpty() ? n : cut;
    }

    static final String WIDENED = "Nothing worked as asked, so the plan was widened: any light (sunset or sunrise), "
            + "the sun or moon anywhere from the horizon to 20°\u00A0up, and any distance your camera frames.";

    /** 4.30: the ideas with the light, the heights, where the body sits and the distances let go (the body, the side
     *  and the subject kept): the second try when nothing worked as asked. */
    static List<Idea> widened(List<Idea> ideas, double[] camera) {
        List<Idea> out = new ArrayList<>();
        for (Idea i : ideas) {
            Idea w = i.copy();
            w.light = Spots.ANY;
            w.lo = 0;
            w.hi = Math.max(20, i.hi);
            if (w.sits == Spots.ON_TOP || w.sits == Spots.MIDDLE) w.sits = Spots.HEIGHT;
            w.lensLo = camera[0];
            w.lensHi = camera[1];
            w.distLo = 0;
            w.distHi = 0;
            w.fixedDist = 0;
            out.add(w);
        }
        return out;
    }
}
