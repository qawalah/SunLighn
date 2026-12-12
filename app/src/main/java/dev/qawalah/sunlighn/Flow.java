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
    private static final int OLD_STAND = 2;
    static final int YOU = 0, SUBJECT = 1, WHEN = 2, COMPOSE = 5, SHOT = 6, SPOTS = 7, HERE = 8, SUN = 9;

    private static final int[][] STEPS = {
            {},
            {SUBJECT, YOU, WHEN, SHOT},     // 3.8: the far end first, then where you stand (owner, 2026-11-16)
            {},
            {SUBJECT, COMPOSE, SHOT},
            {SUBJECT, SUN, SPOTS, SHOT},     // 3.24: every spot and date, on the map; 3.24.1: how you want the sun first
            {HERE},                          // 3.24: Now, one screen
            {},                              // 4.2: the AI planner, its own screen
    };
    private static final String[] TITLES = {"Where you stand", "Your subject", "When", "", "", "Build it", "Your shot",
            "Where to stand", "Now", "How you want it"};
    private static final String[] TOOLS = {"Home", "Line up a street", "", "Build the shot", "Plan one shot", "Now", "AI planner"};

    int tool = HOME;
    boolean moon;
    int step;
    /**
     * 6.0 (owner: "four modes and search are confusing, make it a linear process"): Plan one shot is one path, and Line
     * up a street and Build the shot are branches taken on it. The tool and step the branch left, and the step it came
     * in at: Back from there returns to where it left. {@code fromTool} HOME: not a branch.
     */
    private int fromTool = HOME, fromStep, entry;

    static int[] steps(int tool) {
        return STEPS[tool].clone();
    }

    static String title(int stepId) { return TITLES[stepId]; }

    /** A step's name in a tool: Line up a street asks for a line, not a subject, so its first step is the far end (3.24). */
    static String title(int tool, int stepId) {
        return tool == LINE && stepId == SUBJECT ? "The far end" : TITLES[stepId];
    }

    static String toolName(int tool) { return TOOLS[tool]; }

    int count() { return STEPS[tool].length; }

    /** The step showing, or -1 on Home. */
    int current() { return tool == HOME ? -1 : STEPS[tool][step]; }

    void start(int tool) {
        this.tool = tool;
        step = 0;
        fromTool = HOME;
    }

    /** 6.0: leaves this step for another tool's step; Back from there comes back here. */
    void branch(int tool, int stepId) {
        fromTool = this.tool;
        fromStep = step;
        this.tool = tool;
        step = 0;
        go(stepId);
        entry = step;
    }

    /** 6.0: this tool was branched into from the one-shot path. */
    boolean branched() { return fromTool != HOME; }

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
        if (fromTool != HOME && step <= entry) {     // 6.0: a branch's first step goes back to where it left
            tool = fromTool;
            step = Math.max(0, Math.min(fromStep, count() - 1));
            fromTool = HOME;
            return true;
        }
        if (step > 0) step--;
        else tool = HOME;
        return true;
    }

    /** The name of the step it is on: "Where you stand", "Your shot". */
    String stepTitle() {
        // 3.24.3: "How you want it" was cut in the step bar on the phone; the step is about the body
        if (current() == SUN) return moon ? "The moon" : "The sun";
        return title(tool, current());
    }

    /** What the step bar says: "2 of 3 · Build it"; a tool of one screen (Now) just its name. */
    String bar() {
        if (count() == 1) return stepTitle();
        return (step + 1) + " of " + count() + " · " + stepTitle();
    }

    /** "3,0,1"; Find the spot's routes end in "+" since it has the sun step (3.24.1), so a 3.24.0 one is told apart. */
    String encode() {
        return tool + "," + (moon ? 1 : 0) + "," + step + (tool == FIND ? "+" : "")
                + (fromTool != HOME ? ",b" + fromTool + "." + fromStep + "." + entry : "");
    }

    static Flow decode(String s) {
        Flow f = new Flow();
        if (s == null) return f;
        String[] a = s.split(",");
        if (a.length != 3 && a.length != 4) return f;
        try {
            int t = Integer.parseInt(a[0].trim());
            if (t < HOME || t > NOW) return f;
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
                String[] b = a[3].trim().substring(1).split("\\.");
                int from = Integer.parseInt(b[0]);
                if (b.length == 3 && from > HOME && from <= NOW && from != OLD_STAND) {
                    f.fromTool = from;
                    f.fromStep = Integer.parseInt(b[1]);
                    f.entry = Integer.parseInt(b[2]);
                }
            }
        } catch (NumberFormatException e) {
            return new Flow();
        }
        return f;
    }
}
