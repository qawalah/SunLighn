package dev.qawalah.sunlighn;

/**
 * The route: which tool the user is in, which body (sun or moon) it is about, and which step of the tool shows.
 * Back walks back one step, from the first step to Home, and only from Home leaves the app. Plain Java, tested.
 */
final class Flow {
    // Two tools since 3.6 (owner, 2026-11-16): Where to stand (2) was folded into Build the shot. Its number stays
    // taken, so a saved route from before opens Build the shot (decode). 3.24 (owner, 2026-11-22): three tools and Now.
    // Find the spot (4) is a new number, so an old saved route never lands in it.
    static final int HOME = 0, LINE = 1, BUILD = 3, FIND = 4, NOW = 5;
    /** 4.2: the AI planner, a card on Home with no steps of its own (a screen like Saved, never a saved route). */
    static final int PLAN = 6;
    /** 6.1: Plan one shot's question (What do you have in mind?), and Where I'll stand (a spot, then the viewfinder). */
    static final int ONE = 7, STAND = 8;
    /** 6.3: Describe it: the shot said in words, then the days found (or Find the spot's Where to stand), then Your shot. */
    static final int AI = 9;
    private static final int OLD_STAND = 2;
    static final int YOU = 0, SUBJECT = 1, WHEN = 2, COMPOSE = 5, SHOT = 6, SPOTS = 7, HERE = 8, SUN = 9, ASK = 10, DESCRIBE = 11, FOUND = 12,
            LOOK = 13;   // 6.32: Where I'll stand's second step: a subject to look at, or look freely

    private static final int[][] STEPS = {
            {},
            {SUBJECT, YOU, WHEN, SHOT},     // 3.8: the far end first, then where you stand (owner, 2026-11-16)
            {},
            {SUBJECT, COMPOSE, SHOT},
            {SUBJECT, SUN, SPOTS, SHOT},     // 3.24: every spot and date, on the map; 3.24.1: how you want the sun first
            {HERE},                          // 3.24: Now, one screen
            {},                              // 4.2: the AI planner, its own screen
            {ASK},                           // 6.1: What do you have in mind?
            {YOU, LOOK},                     // 6.1: Where I'll stand: the spot; 6.32 (owner: "split where I stand first, then
                                             // an option to choose a subject or look freely"): then what to look at
            {DESCRIBE, FOUND, SHOT},         // 6.3: Describe it
    };
    private static final String[] TITLES = {"Your spot", "Your subject", "When", "", "", "Build it", "Your shot",
            "Where to stand", "Now", "How you want it",
            "Shot planner", "Describe it", "The days", "What to look at"};   // 6.10: the question is the sheet's own heading; the bar names the path
    // 6.25 (review W1: the user picks "A subject" or "A street", and then met "Find the spot" and "Line up a street" on
    // Continue and in the guides): each path is called by the answer that opens it on the Shot planner's question
    private static final String[] TOOLS = {"Home", "A street", "", "Compose it yourself", "A subject", "Now", "Trip planner",
            "Shot planner", "Where I'll stand", "Describe it"};

    int tool = HOME;
    boolean moon;
    int step;
    /**
     * 6.0 (owner: "four modes and search are confusing, make it a linear process"): Plan one shot is one path, and Line
     * up a street and Build the shot are branches taken on it. The tool and step the branch left, and the step it came
     * in at: Back from there returns to where it left. {@code fromTool} HOME: not a branch.
     */
    private final java.util.ArrayList<int[]> from = new java.util.ArrayList<>();   // {tool, step, entry}, oldest first

    static int[] steps(int tool) {
        return STEPS[tool].clone();
    }

    static String title(int stepId) { return TITLES[stepId]; }

    /** A step's name in a tool: Line up a street asks for a line, not a subject, so its first step is the far end (3.24). */
    static String title(int tool, int stepId) {
        return tool == LINE && stepId == SUBJECT ? "The street" : TITLES[stepId];
    }

    static String toolName(int tool) { return TOOLS[tool]; }

    int count() { return STEPS[tool].length; }

    /** The step showing, or -1 on Home. */
    int current() { return tool == HOME ? -1 : STEPS[tool][step]; }

    /** 6.47: a finished shot is being changed: its steps have no count, "Edit" stands there. */
    boolean edit;

    void start(int tool) {
        this.tool = tool;
        step = 0;
        edit = false;
        from.clear();
    }

    /** 6.0: leaves this step for another tool's step; Back from there comes back here. */
    void branch(int tool, int stepId) {
        int[] f = {this.tool, step, 0};
        this.tool = tool;
        step = 0;
        go(stepId);
        f[2] = step;
        from.add(f);
    }

    /**
     * 6.37 (Ali, 6.36.0: Change on Where to stand opened from Describe it went back to the words): when this step is
     * the branch's first, the branch now comes in at {@code stepId}, an earlier step of the same tool, and goes there;
     * Back from it still returns to where the branch left. False when it is not a branch's first step.
     */
    boolean reachBack(int stepId) {
        if (from.isEmpty() || step != from.get(from.size() - 1)[2]) return false;
        int[] s = STEPS[tool];
        for (int i = 0; i < step; i++)
            if (s[i] == stepId) {
                step = i;
                from.get(from.size() - 1)[2] = i;
                return true;
            }
        return false;
    }

    /**
     * 6.40: a street whose two ends the app placed goes from the street to its times: Your spot is no step of it (the
     * app says so before a count or a Back is asked for).
     */
    boolean placed;

    private boolean skips() { return placed && tool == LINE; }

    /** 6.0: this tool was branched into from the one-shot path. */
    boolean branched() { return !from.isEmpty(); }

    boolean next() {
        if (tool == HOME || step >= count() - 1) return false;
        step++;
        return true;
    }

    /** Jumps to a step of this tool; ignored if the tool has no such step. */
    void go(int stepId) {
        int[] s = STEPS[tool];
        for (int i = 0; i < s.length; i++) if (s[i] == stepId) step = i;
    }

    /** One step back, then Home. False when already Home: the caller leaves the app. */
    boolean back() {
        if (tool == HOME) return false;
        if (!from.isEmpty() && step <= from.get(from.size() - 1)[2]) {   // 6.0: a branch's first step goes back to where it left
            int[] f = from.remove(from.size() - 1);
            tool = f[0];
            step = Math.max(0, Math.min(f[1], count() - 1));
            return true;
        }
        if (skips() && current() == WHEN) {
            go(SUBJECT);
            return true;
        }
        if (step > 0) step--;
        else tool = HOME;
        return true;
    }

    /** The name of the step it is on: "Your spot", "Your shot". */
    String stepTitle() {
        // 3.24.3: "How you want it" was cut in the step bar on the phone; the step is about the body
        if (current() == SUN) return moon ? "The moon" : "The sun";
        return title(tool, current());
    }

    /** 6.40: the step in the middle of a sentence, for Home's Continue: "Big Ben \u00b7 how you want the sun". */
    String goOn() {
        switch (current()) {
            case SUBJECT: return tool == LINE ? "the street" : "your subject";
            case YOU: return "your spot";
            case WHEN: return "when";
            case SUN: return "how you want the " + (moon ? "moon" : "sun");
            case SPOTS: return "where to stand";
            case COMPOSE: return "compose it";
            case SHOT: return "your shot";
            case DESCRIBE: return "in your words";
            case FOUND: return "the days";
            case LOOK: return "what to look at";
            default: return "";
        }
    }

    /** 6.40: the answer of the Shot planner's question this path began with (a tool), wherever it went since. */
    int answer() { return from.size() > 1 && from.get(0)[0] == ONE ? from.get(1)[0] : tool; }

    /** 6.40: the steps whose answer the sun or the moon changes: the bar's key shows on these only. */
    boolean asksBody() {
        int s = current();
        return s == SUN || s == COMPOSE || s == HERE;
    }

    /** 6.43 (every blind run pressed the sun beside the house once by mistake): on an answer the other body is in the three dots. */
    boolean bodyInMore() { return current() == SPOTS || current() == WHEN; }

    /** What the step bar says: "2 of 3 · Build it"; a tool of one screen (Now) just its name. */
    String bar() {
        if (current() == SHOT) return stepTitle();     // 6.40: the path ends on the step before; Your shot is the shot itself
        if (edit) return "Edit · " + stepTitle();
        if (count() == 1 && from.isEmpty()) return stepTitle();
        return position() + " of " + total() + " · " + stepTitle();
    }

    /**
     * 6.25 (review W1: "1 of 3 · Describe it", then "3 of 4 · Where to stand"): a branch counts on from the steps taken
     * before it, so the Shot planner's question is step 1 and the count runs on through every branch.
     */
    private int before() {
        int n = 0;
        for (int[] f : from) n += f[1] + 1 - f[2];
        return n;
    }

    int position() {
        boolean cameIn = !from.isEmpty() && from.get(from.size() - 1)[2] >= 2;    // the branch came in at the times
        return before() + step + 1 - (skips() && step >= 2 && !cameIn ? 1 : 0);
    }

    int total() {
        int[] s = STEPS[tool];
        boolean cameIn = !from.isEmpty() && from.get(from.size() - 1)[2] >= 2;
        return before() + s.length - (s[s.length - 1] == SHOT ? 1 : 0) - (skips() && !cameIn ? 1 : 0);
    }

    /** "3,0,1"; Find the spot's routes end in "+" since it has the sun step (3.24.1), so a 3.24.0 one is told apart. */
    String encode() {
        return tool + "," + (moon ? 1 : 0) + "," + step + (tool == FIND ? "+" : "")
                + (from.isEmpty() ? "" : ",b" + branches());
    }

    private String branches() {
        StringBuilder b = new StringBuilder();
        for (int[] f : from) b.append(b.length() > 0 ? ";" : "").append(f[0]).append('.').append(f[1]).append('.').append(f[2]);
        return b.toString();
    }

    static Flow decode(String s) {
        Flow f = new Flow();
        if (s == null) return f;
        String[] a = s.split(",");
        if (a.length != 3 && a.length != 4) return f;
        try {
            int t = Integer.parseInt(a[0].trim());
            if (t < HOME || t > AI || t == PLAN) return f;
            int step = Integer.parseInt(a[2].trim().replace("+", ""));
            if (t == OLD_STAND) {                  // subject, how you want it, spots, your shot: the same places here
                t = BUILD;
                step = step == 0 ? 0 : step >= 3 ? 2 : 1;
            }
            if (t == FIND && step >= 1 && !a[2].trim().endsWith("+")) step++;   // a 3.24.0 route had no sun step
            f.tool = t;
            f.moon = "1".equals(a[1].trim());
            f.step = Math.max(0, Math.min(step, Math.max(0, f.count() - 1)));
            if (a.length == 4 && a[3].trim().startsWith("b")) {     // 6.0: a branch, and where it left
                for (String one : a[3].trim().substring(1).split(";")) {
                    String[] b = one.split("\\.");
                    int t0 = Integer.parseInt(b[0]);
                    if (b.length == 3 && t0 > HOME && t0 <= AI && t0 != OLD_STAND && t0 != PLAN)
                        f.from.add(new int[]{t0, Integer.parseInt(b[1]), Integer.parseInt(b[2])});
                }
            }
        } catch (NumberFormatException e) {
            return new Flow();
        }
        return f;
    }
}
