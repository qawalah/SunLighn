package dev.qawalah.sunlighn;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Home: what the app opens on. The sun or the moon (each with its icon; the accent follows it), then the three
 * tools, simplest first (3.24: Line up a street, Find the spot, Build the shot), each a row with its icon, the Now key,
 * and the one the user left unfinished. Each tool is a short series of steps; Back from its first step comes back here.
 */
final class HomeScreen extends FrameLayout {
    interface Host {
        void startTool(int tool);
        void continueTool();
        void setMoon(boolean moon);
        void showSaved();
        void showPeople();
        void showSettings();
        void showHelp();
        void showChooser();
        /** 5.0: "What do you want to shoot?" in your own words. */
        void ask(String words);
    }

    private final Ui.Palette p;
    private final Host host;
    private final LinearLayout content;
    private final CoverDisc disc;
    private int insetTop, insetBottom;
    private boolean moon;
    private String continueText;

    HomeScreen(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        setBackgroundColor(p.bg);
        setClickable(true);
        // Pocket map (3.7): Home is a map booklet's cover, the sun as a quarter disc in its corner (the moon a crescent).
        disc = new CoverDisc(c);
        scroll = new ScrollView(c);
        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        // 4.28.1 (owner, Home slid up: the name went with it and the orange "where" ran over the orange disc): the head
        // (the name) stays put in the paper's colour, and the disc lies over everything, so the page slides under both
        head = new FrameLayout(c);
        head.setBackgroundColor(p.bg);
        title = Ui.text(c, "SunWhere", p.pocketLike() ? 20 : 26, 700, p.text);
        head.addView(title, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START));
        mast = new FrameLayout(c);
        arrange();
    }

    private final ScrollView scroll;
    /** 5.1.1, wide: the masthead over the contents (the name, the words, Sun / Moon, the disc). */
    private final FrameLayout mast;
    /** Where the rows go: the page (upright), or one of the two columns (wide). */
    private LinearLayout target;
    private boolean wide;

    /** Upright: one column under the head. Wide (5.1): the cover in a pane of its own beside the list. */
    private void arrange() {
        Context c = getContext();
        wide = Ui.wide(c);
        for (View v : new View[]{scroll, head, disc}) {
            if (v.getParent() != null) ((android.view.ViewGroup) v.getParent()).removeView(v);
        }
        removeAllViews();
        if (mast.getParent() != null) ((android.view.ViewGroup) mast.getParent()).removeView(mast);
        if (!wide) {
            tall = false;
            scroll.setFillViewport(false);
            if (content.getParent() != scroll) {
                if (content.getParent() != null) ((android.view.ViewGroup) content.getParent()).removeView(content);
                scroll.removeAllViews();
                scroll.addView(content);
            }
            addView(scroll, new LayoutParams(-1, -1));
            addView(head, new LayoutParams(-1, -2, Gravity.TOP));
            if (p.pocketLike()) addView(disc, new LayoutParams(Ui.dp(c, 150), Ui.dp(c, 150), Gravity.TOP | Gravity.END));
            return;
        }
        // 5.1.1 (owner: "remove the 3rd pane, make a better alternative"): one page beside the rail, not a cover pane
        // and a list pane. A masthead across the top (the name, the words, Sun / Moon, the disc in its corner), then the
        // contents in two columns under one rule, as a booklet's contents page.
        if (content.getParent() != null) ((android.view.ViewGroup) content.getParent()).removeView(content);
        // 5.1.2: on a tablet's wide screen the page keeps a booklet's width, centred, not stretched across it
        final int maxW = Ui.dp(c, WIDE_MAX_DP);
        LinearLayout pageCol = new LinearLayout(c) {
            @Override protected void onMeasure(int ws, int hs) {
                int w = MeasureSpec.getSize(ws);
                if (w > maxW) ws = MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.EXACTLY);
                super.onMeasure(ws, hs);
            }
        };
        pageCol.setOrientation(LinearLayout.VERTICAL);
        pageCol.addView(mast, new LinearLayout.LayoutParams(-1, -2));
        // 5.1.3: with the height for it (a tablet), the page reaches the screen's foot: Today takes what is left
        tall = Ui.windowDp(c)[1] >= TALL_DP;
        scroll.setFillViewport(tall);
        pageCol.addView(content, new LinearLayout.LayoutParams(-1, tall ? 0 : -2, tall ? 1f : 0f));
        scroll.removeAllViews();
        scroll.addView(pageCol, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
        addView(scroll, new LayoutParams(-1, -1));
    }

    /** 5.1.3: a window this tall (a tablet) has room under the contents for Today. */
    static final int TALL_DP = 560;
    private boolean tall;

    /** The widest Home's wide page grows (5.1.2, tablets). */
    static final int WIDE_MAX_DP = 1040;

    /** The phone turned (5.1): laid out again for its new shape, with the same words. */
    void relayout() {
        if (wide == Ui.wide(getContext()) && (!wide || tall == Ui.windowDp(getContext())[1] >= TALL_DP)) return;
        arrange();
        build();
    }

    private final FrameLayout head;
    private final TextView title;

    /** The head's height: the status bar, then the name. */
    private int headHeight() { return insetTop + Ui.dp(getContext(), 12 + 34); }

    void setInsets(int top, int bottom) {
        if (top == insetTop && bottom == insetBottom && content.getChildCount() > 0) return;
        if (top == insetTop && content.getChildCount() > 0) {
            // 5.10: only the foot moved (the keyboard came or went): no rebuild, so the ask box keeps its focus and words
            insetBottom = bottom;
            content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(),
                    bottom + Ui.dp(getContext(), wide ? 20 : 24));
            return;
        }
        insetTop = top;
        insetBottom = bottom;
        build();
    }

    /** The body chosen, and the words of the Continue card (null: nothing to continue). */
    void refresh(boolean moon, String continueText) {
        this.moon = moon;
        this.continueText = continueText;
        build();
    }

    private void build() {
        Context c = getContext();
        compact = continueText != null;      // 4.2, 4.8: with Continue showing, everything a little tighter
        if (askField != null) {              // 5.10: a rebuild keeps what was being typed, and the keyboard
            askDraft = askField.getText().toString();
            askFocused = askField.hasFocus();
        }
        content.removeAllViews();
        target = content;
        if (wide) {
            buildWide();
            return;
        }
        int pad = Ui.dp(c, p.pocketLike() ? 20 : 16);
        LinearLayout lead = content;
        content.setPadding(pad, headHeight() + Ui.dp(c, 4), pad, insetBottom + Ui.dp(c, 24));
        head.setPadding(pad, insetTop + Ui.dp(c, 12), pad, Ui.dp(c, 4));
        head.getLayoutParams().height = headHeight();
        head.requestLayout();
        disc.invalidate();

        // 4.0: Saved, People and Settings left the head (crowded over the cover's disc); 4.1: they are tabs, with Plan
        // and Now, in the bar MainActivity puts at the foot. The head is the name alone.
        boolean pocket = p.pocketLike();

        String tagline = "Get the " + body() + " exactly where you want it in your photo.";
        int pickerTop = pocket ? (compact ? 8 : 16) : 12;
        if (pocket && compact) {
            // 5.0: with Continue showing, the ask box says what to do and the tagline gives way, so all fits one screen
            pickerTop = Math.max(Ui.dp(c, 20), Ui.dp(c, 160) - headHeight() - Ui.dp(c, 4));
        } else if (pocket) {
            // 3.13.2 (owner): "sun" (or "moon") and "where" bold and in colour, the rest smaller, on two lines only
            TextView cover = Ui.text(c, "", 19, 500, p.text);
            cover.setText(coverWords(c));
            cover.setLetterSpacing(-0.02f);
            cover.setLineSpacing(0, 1.05f);
            cover.setMaxLines(2);
            // clear of the corner disc (150 dp from the top of the screen), whatever the status bar's height
            int clear = Ui.dp(c, 160) - headHeight() - Ui.dp(c, 4);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.topMargin = Math.max(Ui.dp(c, 20), clear);
            lead.addView(cover, cl);
        } else {
            lead.addView(Ui.text(c, tagline, 15, 400, p.muted), top(4));
        }
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
        pl.topMargin = pocket && compact ? pickerTop : Ui.dp(c, pickerTop);
        lead.addView(bodyPicker(), pl);
        content.addView(askBox(), top(compact ? 8 : 16));

        String b = body();
        // 3.24 (owner, 2026-11-22): three tools, simplest first, each starting from something else: a line, a subject
        // and a height, a picture. Then Now, the light where you are.
        // One line each, so the three, Now and Continue fit one screen
        // 3.25 (phase 3 B-20): with Continue showing, the gaps close up, so How it works and Which mode? stay clear of
        // the navigation bar in Pocket map and Appliance too
        boolean tight = continueText != null;
        compact = tight;                    // 4.2: four cards (with the AI planner) and Continue still fit one screen
        // 4.8 (owner: "make the AI planner top of the list, the rest as manual planner"): the AI planner first, then the
        // three tools under their own heading. (4.1: Now is a tab of its own.)
        // 5.27 (owner: "the app has two major modes, manual and AI; that's not represented properly in the home screen,
        // and the tutorials' place is not clear that it's only for manual"): two sections of the same weight, each under
        // a firm rule with its name large: the AI planner (one tap), and the Manual planner over its three tools, which
        // stand in from a rule down their side as its contents, How it works and Which mode? at their foot
        headTool = true;
        addTool(Flow.PLAN, Ui.Icon.TOOL_PLAN, "A city and your days: a plan of shots.", tight ? 6 : 16);
        headTool = false;
        addManual(tight, "When the " + b + " lines up a street.", "Every spot and day for your subject.",
                "Place the " + b + " in the picture exactly.");
        // 3.22 (Ali, 2026-11-20): Continue comes under the two tools, so they never move when it appears (a tap
        // meant for Build the shot landed on Continue: Line up a street)
        addContinue(tight);
    }

    /**
     * 5.1.1, wide: the masthead (the name and the words on the left, Sun / Moon beside them, the disc in the corner),
     * then two columns under one rule: what you want to shoot and the AI planner on the left, the manual planner and
     * Continue on the right; How it works and Which mode? at the foot of the left one.
     */
    private void buildWide() {
        Context c = getContext();
        boolean pocket = p.pocketLike();
        int pad = Ui.dp(c, 24);
        compact = true;                          // the rows a little lower, so the three tools show without scrolling
        wideOneLine = true;
        // the masthead
        mast.removeAllViews();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int discW = pocket ? Ui.dp(c, 96) : 0;
        row.setPadding(pad, insetTop + Ui.dp(c, 10), pad + discW, Ui.dp(c, 8));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(c, "SunWhere", 22, 700, p.text);
        words.addView(name);
        TextView cover;
        if (pocket) {
            cover = Ui.text(c, "", 16, 500, p.text);
            cover.setText(coverWords(c));
            cover.setLetterSpacing(-0.02f);
        } else {
            cover = Ui.text(c, "Get the " + body() + " exactly where you want it in your photo.", 14, 400, p.muted);
        }
        cover.setMaxLines(2);
        words.addView(cover, top(2));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(Ui.dp(c, 180), -2);
        pl.setMarginStart(Ui.dp(c, 16));
        row.addView(bodyPicker(), pl);         // the small bodies (compact): the masthead stays low
        mast.addView(row, new FrameLayout.LayoutParams(-1, -2));
        if (pocket) mast.addView(disc, new FrameLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 96), Gravity.TOP | Gravity.END));

        // the contents
        content.setPadding(pad, 0, pad, insetBottom + Ui.dp(c, 20));
        View rule = new View(c);
        rule.setBackgroundColor(pocket ? p.text : p.line);
        content.addView(rule, new LinearLayout.LayoutParams(-1, pocket ? Math.max(2, Ui.dp(c, 1.5f)) : Math.max(1, Ui.dp(c, 1))));
        LinearLayout cols = new LinearLayout(c);
        LinearLayout left = new LinearLayout(c), right = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, -2, 1f);
        ll.setMarginEnd(Ui.dp(c, 16));
        cols.addView(left, ll);
        View gutter = new View(c);
        gutter.setBackgroundColor(p.line);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Math.max(1, Ui.dp(c, 1)), -1);
        cols.addView(gutter, gl);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1f);
        rl.setMarginStart(Ui.dp(c, 16));
        cols.addView(right, rl);
        content.addView(cols, new LinearLayout.LayoutParams(-1, -2));

        String b = body();
        target = left;
        compact = false;                         // the ask box keeps its hint here: there is room under it
        left.addView(askBox(), top(12));
        compact = true;
        firstRule = true;
        headTool = true;
        addTool(Flow.PLAN, Ui.Icon.TOOL_PLAN, "A city and your days: a plan of shots.", 6);
        headTool = false;

        target = right;
        addManual(true, "When the " + b + " lines up a street.", "Every spot and day for your subject.",
                "Place the " + b + " in the picture exactly.");
        addContinue(true);
        target = content;
        wideOneLine = false;
        if (tall) {
            // 5.1.3 (owner: half of Home empty on a tablet): today's light where the map is, to the page's foot
            View rule2 = new View(c);
            rule2.setBackgroundColor(pocket ? p.text : p.line);
            LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1)));
            r2.topMargin = Ui.dp(c, 20);
            content.addView(rule2, r2);
            // 5.1.5 (critique: the chart filled the rest of an upright tablet, a sun path to read where Home should answer):
            // Today takes its own height, the answer first, the chart a picture under it
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.dp(c, 12);
            content.addView(new TodayPanel(c, p, () -> host.startTool(Flow.NOW)), tl);
        }
    }

    /** 5.1.1: the masthead's words on one line, and the big words a little smaller. */
    private boolean wideOneLine;

    /** 5.27: a mode's row as a section's head (the AI planner): its name as large as the Manual planner's. */
    private boolean headTool;
    /** 5.27: a manual tool, standing in under the Manual planner's head: its name a step smaller. */
    private boolean nestedTool;

    /**
     * 5.27: the Manual planner as a section: a firm rule, its name as large as the AI planner's and one line of what it
     * is; then its three tools standing in from a rule down their side, and How it works and Which mode? at their foot,
     * inside the section, so they read as the manual tools' help.
     */
    private void addManual(boolean tight, String line, String find, String build) {
        Context c = getContext();
        boolean firm = p.pocketLike();
        View rule = new View(c);
        rule.setBackgroundColor(firm ? p.text : p.line);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, firm ? Math.max(2, Ui.dp(c, 1.5f)) : Math.max(1, Ui.dp(c, 1)));
        rl.topMargin = Ui.dp(c, tight ? 6 : 20);
        target.addView(rule, rl);
        TextView name = Ui.text(c, "Manual planner", headSize(), 700, p.text);
        name.setLetterSpacing(-0.01f);
        if (android.os.Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
        target.addView(name, top(tight ? 4 : 9));
        // with Continue showing on a phone, the head alone, so the section and Continue fit above the tabs
        if (!tight || wideOneLine) {
            TextView what = Ui.text(c, "You pick the subject and the light, step by step.", 13.5f, 400, p.muted);
            what.setMaxLines(wideOneLine ? 1 : 2);
            what.setEllipsize(android.text.TextUtils.TruncateAt.END);
            target.addView(what, top(3));
        }
        // the tools, standing in from a rule down their side
        LinearLayout side = new LinearLayout(c);
        View bar = new View(c);
        bar.setBackgroundColor(p.line);
        side.addView(bar, new LinearLayout.LayoutParams(Math.max(2, Ui.dp(c, 2)), -1));
        LinearLayout group = new LinearLayout(c);
        group.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, -2, 1f);
        gl.setMarginStart(Ui.dp(c, 14));
        side.addView(group, gl);
        target.addView(side, top(tight ? 2 : 8));
        LinearLayout outer = target;
        target = group;
        nestedTool = true;
        addTool(Flow.LINE, Ui.Icon.TOOL_LINE, line, -4);
        addTool(Flow.FIND, Ui.Icon.TOOL_FIND, find, 0);
        addTool(Flow.BUILD, Ui.Icon.TOOL_BUILD, build, 0);
        nestedTool = false;
        group.addView(links(true, tight));
        target = outer;
    }

    private float headSize() { return wideOneLine ? 20 : 22; }

    /** How it works (the short overview) and Which mode? (what each gives), side by side. */
    private View links(boolean tight, boolean tighter) {
        Context c = getContext();
        LinearLayout links = new LinearLayout(c);
        TextView help = Ui.text(c, "How it works", 15, 600, p.accent);
        int lp = Ui.dp(c, tighter ? 6 : tight ? 9 : 12);
        help.setPadding(0, lp, Ui.dp(c, 24), lp);
        help.setClickable(true);
        help.setOnClickListener(v -> host.showHelp());
        links.addView(help);
        TextView which = Ui.text(c, "Which mode?", 15, 600, p.accent);
        which.setPadding(0, lp, 0, lp);
        which.setClickable(true);
        which.setContentDescription("Which mode? What each gives you");
        which.setOnClickListener(v -> host.showChooser());
        links.addView(which);
        return links;
    }


    /** The Continue card, for the tool left unfinished. */
    private void addContinue(boolean tight) {
        Context c = getContext();
        boolean pocket = p.pocketLike();
        if (continueText != null && p.readoutLike()) {
            target.addView(continueReadout(), top(tight ? 10 : 16));
        } else if (continueText != null && pocket) {
            LinearLayout cont = card(null, "Continue", continueText);
            cont.setContentDescription("Continue: " + continueText);
            View dot = new View(c);
            dot.setBackground(Ui.shape(c, p.accent, 0, 99, false));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10));
            dl.setMarginEnd(Ui.dp(c, 12));
            cont.addView(dot, 0, dl);
            cont.setOnClickListener(v -> host.continueTool());
            target.addView(cont, top(tight ? 10 : 16));
        } else if (continueText != null) {
            LinearLayout cont = card(null, "Continue", continueText);
            cont.setContentDescription("Continue: " + continueText);
            cont.setBackground(Ui.shape(c, Ui.withAlpha(p.accent, 30), p.accent, 16, false));
            cont.setOnClickListener(v -> host.continueTool());
            target.addView(cont, top(tight ? 10 : 16));
        }

    }

    private String body() { return moon ? "moon" : "sun"; }

    /** "Get the sun exactly where / you want it in your photo.", the two words that matter large, bold, coloured. */
    private CharSequence coverWords(Context c) {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder("Get the ");
        key(b, body(), c);
        b.append(" exactly ");
        key(b, "where", c);
        b.append("\nyou want it in your photo.");
        return b;
    }

    private void key(android.text.SpannableStringBuilder b, String word, Context c) {
        int at = b.length();
        b.append(word);
        int end = b.length();
        b.setSpan(new android.text.style.AbsoluteSizeSpan(wide ? 20 : 28, true), at, end, 0);
        b.setSpan(new android.text.style.ForegroundColorSpan(moon ? p.violet : p.amber), at, end, 0);
        b.setSpan(new FontSpan(Ui.font(c, 700)), at, end, 0);
    }

    /** A typeface for part of the words (TypefaceSpan(Typeface) needs Android 9; this works from 7). */
    private static final class FontSpan extends android.text.style.MetricAffectingSpan {
        private final android.graphics.Typeface tf;
        FontSpan(android.graphics.Typeface tf) { this.tf = tf; }
        @Override public void updateDrawState(android.text.TextPaint tp) { tp.setTypeface(tf); }
        @Override public void updateMeasureState(android.text.TextPaint tp) { tp.setTypeface(tf); }
    }

    // ---- the change between sun and moon (3.13.2, owner: "a cool transition between the two, with intermediate
    // transition in between"): the chosen body goes out (the sun eclipsed, the moon dimming), the other comes in (the
    // moon glowing up, the sun's rays bursting), the underline sweeps across, the cover's disc turns its colour and
    // gains or loses its craters; then the colours change everywhere as before (Reveal).

    private BigBody sunGlyph, moonGlyph;
    private View sunBar, moonBar;
    private float morph;                   // 0..1 through the change
    private boolean changing;

    private void switchTo(boolean toMoon) {
        if (changing) return;
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            host.setMoon(toMoon);
            return;
        }
        changing = true;
        View from = toMoon ? sunBar : moonBar, to = toMoon ? moonBar : sunBar;
        to.setBackground(Ui.shape(getContext(), toMoon ? p.violet : p.amber, 0, 2, false));
        from.setPivotX(toMoon ? from.getWidth() : 0);        // the bar leaves towards the other name
        to.setPivotX(toMoon ? 0 : to.getWidth());            // and arrives from it
        to.setScaleX(0f);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(620);
        a.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f));
        a.addUpdateListener(v -> {
            morph = (float) v.getAnimatedValue();
            from.setScaleX(Math.max(0f, 1f - morph * 2f));
            to.setScaleX(Math.max(0f, Math.min(1f, morph * 2f - 1f)));
            if (sunGlyph != null) sunGlyph.invalidate();
            if (moonGlyph != null) moonGlyph.invalidate();
            disc.invalidate();
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) {
                changing = false;
                morph = 0f;
                host.setMoon(toMoon);
            }
        });
        a.start();
    }

    // ---- 5.8 (owner: "use impeccable to animate the Home screen too") ----
    // One authored moment, once a launch: the cover's sun (or moon) arcs in from beyond the corner and settles, and the
    // contents settle in under it, top to bottom (each 14 dp up and faded in, at most 300 ms of delay in all). It plays
    // the first time Home is seen (after the first guide, if one is over it), never again until the app starts afresh,
    // so going back to Home never waits on it. With the phone's animations off, or under the screen tests, nothing moves.

    /** Played this launch already. */
    private static boolean entered;
    /** 0..1: how far the cover's body has come into its corner (1: settled). */
    private float rise = 1f;

    /** The screen tests leave it off (their pictures are of the settled page); {@code HomeMotionTest} turns it on. */
    static boolean entranceInTests;

    private static boolean entranceOn() {
        return android.animation.ValueAnimator.areAnimatorsEnabled()
                && (entranceInTests || !"robolectric".equals(android.os.Build.FINGERPRINT));
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) post(this::maybeEnter);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(this::maybeEnter);             // when attached, the window is not yet "shown": look again a frame later
    }

    /** Plays the entrance the first time Home is really on screen (not hidden under a guide or a page). */
    private void maybeEnter() {
        if (entered || content.getChildCount() == 0 || !isShown()) return;
        entered = true;
        if (entranceOn()) entrance();
    }

    private final java.util.List<View> entering = new java.util.ArrayList<>();
    private long enteredAt;
    private static final long DISC_MS = 900, ROW_MS = 460, ROW_FIRST = 140, ROW_STEP = 28, ROW_MAX_DELAY = 300;

    /** Starts the entrance; each frame is set from the clock ({@link #enterFrame}), so it can be checked frame by frame. */
    private void entrance() {
        collectEntering();
        enteredAt = android.os.SystemClock.uptimeMillis();
        enterFrame.run();
    }

    private void collectEntering() {
        entering.clear();
        if (wide) {
            entering.add(mast);
            collect(content, entering);
        } else {
            for (int i = 0; i < content.getChildCount(); i++) entering.add(content.getChildAt(i));
        }
    }

    private final Runnable enterFrame = new Runnable() {
        @Override public void run() {
            boolean more = pose(android.os.SystemClock.uptimeMillis() - enteredAt);
            if (more && isAttachedToWindow()) postOnAnimation(this);
            else finishEntrance();
        }
    };

    /** The entrance at {@code t} ms: the disc on its arc, each row faded and lifted; false once all is settled. */
    private boolean pose(long t) {
        boolean more = false;
        if (disc.getParent() != null) {
            rise = expo(t / (float) DISC_MS);
            more = rise < 1f;
            disc.invalidate();
        } else {
            rise = 1f;
        }
        float lift = Ui.dp(getContext(), 14);
        for (int i = 0; i < entering.size(); i++) {
            long delay = ROW_FIRST + Math.min(i * ROW_STEP, ROW_MAX_DELAY);
            float u = expo((t - delay) / (float) ROW_MS);
            View v = entering.get(i);
            v.setAlpha(Math.min(1f, u * 1.4f));           // shown a little before it has finished moving
            v.setTranslationY(lift * (1f - u));
            if (u < 1f) more = true;
        }
        return more;
    }

    /** For {@code HomeMotionTest}: the entrance as it stands {@code t} ms in (no clock, no frames). */
    boolean poseForTest(long t) {
        if (entering.isEmpty()) collectEntering();
        return pose(t);
    }

    /** Everything in its place, fully shown (also when Home goes before the entrance ends). */
    private void finishEntrance() {
        rise = 1f;
        for (View v : entering) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
        }
        entering.clear();
        disc.invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(enterFrame);
        finishEntrance();
        super.onDetachedFromWindow();
    }

    /** Exponential ease-out: a confident arrival, no bounce (0 before it starts, 1 once done). */
    private static float expo(float v) {
        if (v <= 0f) return 0f;
        return v >= 1f ? 1f : 1f - (float) Math.pow(2, -10 * v);
    }

    /** Wide: the rule, then each column's rows in turn (left, right), so the page fills as it reads. */
    private static void collect(LinearLayout content, java.util.List<View> order) {
        for (int i = 0; i < content.getChildCount(); i++) {
            View v = content.getChildAt(i);
            if (v instanceof LinearLayout && ((LinearLayout) v).getOrientation() == LinearLayout.HORIZONTAL
                    && ((LinearLayout) v).getChildCount() >= 2) {
                LinearLayout cols = (LinearLayout) v;
                for (int k = 0; k < cols.getChildCount(); k++) {
                    View col = cols.getChildAt(k);
                    if (col instanceof LinearLayout && ((LinearLayout) col).getChildCount() > 0) {
                        LinearLayout cl = (LinearLayout) col;
                        for (int j = 0; j < cl.getChildCount(); j++) order.add(cl.getChildAt(j));
                    }
                }
            } else {
                order.add(v);
            }
        }
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return android.graphics.Color.argb(
                Math.round(android.graphics.Color.alpha(a) + (android.graphics.Color.alpha(b) - android.graphics.Color.alpha(a)) * t),
                Math.round(android.graphics.Color.red(a) + (android.graphics.Color.red(b) - android.graphics.Color.red(a)) * t),
                Math.round(android.graphics.Color.green(a) + (android.graphics.Color.green(b) - android.graphics.Color.green(a)) * t),
                Math.round(android.graphics.Color.blue(a) + (android.graphics.Color.blue(b) - android.graphics.Color.blue(a)) * t));
    }

    /**
     * A tool as a row: its name and what it does on the left, its drawn icon on the right, so the tools fit one
     * screen with Continue (owner's sketch, 2026-11-15; was the icon in the middle with the words beneath, 3.1).
     */
    /** 4.2: with Continue showing, each card is 6 dp shorter, so the three tools, the AI planner and Continue fit. */
    private boolean compact;

    private void addTool(int tool, Ui.Icon icon, String words, int gap) {
        addRuledTool(tool, icon, words, gap);   // 4.13: Classic's cards and Appliance's devices went
    }

    /**
     * The Braun designs (3.7): a tool is a ruled row, like a booklet's contents, its line icon on the right. The
     * first row's rule is firm. Readout puts the icon in a round outlined key.
     */
    private boolean firstRule = true;
    private void addRuledTool(int tool, Ui.Icon icon, String words, int gap) {
        Context c = getContext();
        if (tool == Flow.LINE || tool == Flow.PLAN) firstRule = true;   // 4.8: the AI planner, then the manual tools
        if (nestedTool) firstRule = false;   // 5.27: the manual tools stand under their section's head, no rule of their own
        if (firstRule) {                  // the rows share the rule between them; the first has its own, firm in Pocket map
            View rule = new View(c);
            boolean firm = p.pocketLike();
            rule.setBackgroundColor(firm ? p.text : p.line);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1,
                    firm ? Math.max(2, Ui.dp(c, 1.5f)) : Math.max(1, Ui.dp(c, 1)));
            rl.topMargin = Ui.dp(c, gap + 4);
            target.addView(rule, rl);
        }
        firstRule = false;
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int rp = nestedTool && compact ? 4 : compact ? 6 : 9;
        row.setPadding(0, Ui.dp(c, rp), 0, Ui.dp(c, rp));        // 3.24: four modes and Continue on one screen
        row.setClickable(true);
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(c, Flow.toolName(tool), headTool ? headSize() : nestedTool ? (compact ? 16 : 17) : 19,
                headTool ? 700 : 600, p.text);
        name.setLetterSpacing(-0.01f);
        text.addView(name);
        TextView body = Ui.text(c, words, 13.5f, 400, p.muted);
        body.setMaxLines(wideOneLine ? 1 : 3);
        body.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = Ui.dp(c, 3);
        text.addView(body, bl);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginEnd(Ui.dp(c, 14));
        row.addView(text, tl);
        android.widget.ImageView glyph = new android.widget.ImageView(c);
        glyph.setImageDrawable(Ui.toolIcon(c, icon, p.text, p.accent, moon));
        if (p.design == Ui.READOUT) {
            FrameLayout key = new FrameLayout(c);
            android.graphics.drawable.GradientDrawable g = Ui.shape(c, p.panel, p.line, 99, false);
            g.setStroke(Math.max(1, Ui.dp(c, 1.5f)), p.line);
            key.setBackground(g);
            boolean small = nestedTool && compact;      // 5.27: the manual tools a little smaller, so Continue still fits
            key.addView(glyph, new FrameLayout.LayoutParams(Ui.dp(c, small ? 26 : 30), Ui.dp(c, small ? 26 : 30), Gravity.CENTER));
            row.addView(key, new LinearLayout.LayoutParams(Ui.dp(c, small ? 46 : 56), Ui.dp(c, small ? 46 : 56)));
        } else {
            row.addView(glyph, new LinearLayout.LayoutParams(Ui.dp(c, 46), Ui.dp(c, 46)));
        }
        // 5.8: pressed, the row sinks a little (as every card) and its icon leans 5 dp the way the tool goes
        final View mark = row.getChildAt(row.getChildCount() - 1);
        final float lean = Ui.dp(c, 5);
        row.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(100).start();
                    mark.animate().translationX(lean).setDuration(120).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                    mark.animate().translationX(0f).setDuration(220).start();
                    break;
            }
            return false;
        });
        row.setContentDescription(Flow.toolName(tool));
        row.setOnClickListener(v -> host.startTool(tool));
        target.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View under = new View(c);
        under.setBackgroundColor(p.line);
        target.addView(under, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
    }

    /**
     * Sun or moon as in the owner's rendering (3.8): two large drawn bodies side by side, a hairline between, the
     * chosen one in its colour with a bar under its name; the other quiet.
     */
    /**
     * 5.0 (owner: "implement all": one question instead of four cards): what you want to shoot, in your words; the app
     * picks the mode ({@link Ask}): a landmark, a street, a city with its days, or now. The cards stay under it.
     */
    private android.widget.EditText askField;
    private String askDraft = "";
    private boolean askFocused;

    private View askBox() {
        Context c = getContext();
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.shape(c, p.panel, p.accent, 16, false));
        bar.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 4), 0);
        android.widget.EditText field = new android.widget.EditText(c);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setHint("What do you want to shoot?");
        field.setHintTextColor(p.muted);
        field.setTextColor(p.text);
        field.setTextSize(16);
        field.setTypeface(Ui.font(c, 500));
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        field.setContentDescription("What do you want to shoot? A landmark, a street, a city and your days, or now");
        askField = field;
        if (!askDraft.isEmpty()) {
            field.setText(askDraft);
            field.setSelection(askDraft.length());
        }
        if (askFocused) {
            askFocused = false;
            field.post(() -> {
                field.requestFocus();
                android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                        c.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(field, 0);
            });
        }
        Runnable go = () -> {
            String w = field.getText().toString().trim();
            if (w.isEmpty()) {
                field.setHint("For example: Big Ben at sunset");
                return;
            }
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(), 0);
            askDraft = "";
            field.setText("");
            field.clearFocus();
            host.ask(w);
        };
        field.setOnEditorActionListener((v, a, e) -> {
            go.run();
            return true;
        });
        bar.addView(field, new LinearLayout.LayoutParams(0, Ui.dp(c, compact ? 44 : 52), 1f));
        Ui.IconButton key = new Ui.IconButton(c, p, Ui.Icon.SEARCH, "Go: find it").bare();
        key.setOnClickListener(v -> go.run());
        bar.addView(key);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        if (compact) return box;            // with Continue showing the hint goes (it stays in the field's own hint)
        TextView hint = Ui.text(c, "A landmark, a street, a city and your days, or \u201cnow\u201d.", 12.5f, 400, p.muted);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Ui.dp(c, 4);
        hl.setMarginStart(Ui.dp(c, 4));
        box.addView(hint, hl);
        return box;
    }

    private View bodyPicker() {
        Context c = getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < 2; i++) {
            final boolean isMoon = i == 1;
            boolean on = isMoon == moon;
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(0, Ui.dp(c, 4), 0, 0);
            BigBody glyph = new BigBody(c, isMoon, on);
            if (isMoon) moonGlyph = glyph; else sunGlyph = glyph;
            int g = wideOneLine ? 34 : compact ? 42 : 56;            // 4.8: smaller with Continue showing, so the manual planner's heading fits
            col.addView(glyph, new LinearLayout.LayoutParams(Ui.dp(c, g), Ui.dp(c, g)));   // room for the glow (3.24.2: four modes to fit)
            TextView name = Ui.text(c, isMoon ? "Moon" : "Sun", 16, on ? 700 : 500, on ? p.text : p.muted);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
            nl.topMargin = Ui.dp(c, compact ? 2 : 4);
            col.addView(name, nl);
            View bar = new View(c);
            bar.setBackground(on ? Ui.shape(c, p.accent, 0, 2, false) : null);
            if (isMoon) moonBar = bar; else sunBar = bar;
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 3));
            bl.topMargin = Ui.dp(c, compact ? 5 : 8);
            col.addView(bar, bl);
            View.OnClickListener pick = v -> { if (!on) switchTo(isMoon); };
            col.setClickable(true);
            col.setOnClickListener(pick);
            name.setOnClickListener(pick);
            col.setContentDescription(isMoon ? "Moon" : "Sun");
            col.setSelected(on);
            name.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            if (i == 0) {
                View hair = new View(c);
                hair.setBackgroundColor(p.line);
                row.addView(hair, new LinearLayout.LayoutParams(Math.max(1, Ui.dp(c, 1)), Ui.dp(c, wideOneLine ? 40 : 54)));
            }
        }
        return row;
    }

    /** The sun as a full disc, the moon as a crescent, in the body's colour when chosen and quiet when not. */
    private final class BigBody extends View {
        private final boolean isMoon, on;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        BigBody(Context c, boolean isMoon, boolean on) {
            super(c);
            this.isMoon = isMoon;
            this.on = on;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float r = getWidth() / 2f * 0.68f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            int colour = isMoon ? p.violet : p.amber, quiet = mix(p.bg, p.muted, 0.55f);
            float lit = on ? 1f - morph : morph;               // how chosen it is, through the change
            float wave = (float) Math.sin(Math.PI * morph);    // 0 at both ends, 1 half way
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(mix(quiet, colour, lit));
            boolean coming = !on && morph > 0;
            float scale = 1f + (coming ? 0.1f : -0.08f) * wave;
            cv.save();
            cv.scale(scale, scale, cx, cy);
            if (coming) {                                       // arriving: a glow, and for the sun its rays
                android.graphics.Paint glow = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                glow.setColor(Ui.withAlpha(colour, Math.round(80 * wave)));
                cv.drawCircle(cx, cy, r * (1f + 0.25f * wave), glow);
                if (!isMoon) {
                    glow.setColor(Ui.withAlpha(colour, Math.round(255 * wave)));
                    glow.setStrokeWidth(r * 0.12f);
                    glow.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                    for (int i = 0; i < 8; i++) {
                        double ang = Math.PI * 2 * i / 8;
                        float r1 = r * (1.05f + 0.05f * wave), r2 = r * (1.15f + 0.15f * wave);
                        cv.drawLine(cx + (float) Math.cos(ang) * r1, cy + (float) Math.sin(ang) * r1,
                                cx + (float) Math.cos(ang) * r2, cy + (float) Math.sin(ang) * r2, glow);
                    }
                }
            }
            if (!isMoon) {
                cv.drawCircle(cx, cy, r, paint);
                if (on && morph > 0) {                          // leaving: the moon's shadow passes over the sun
                    android.graphics.Paint shade = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    shade.setColor(Ui.withAlpha(p.bg, 235));
                    cv.drawCircle(cx - 2.2f * r + 3.2f * r * morph, cy - r * 0.15f, r * 0.95f, shade);
                }
                cv.restore();
                return;
            }
            android.graphics.Path moonPath = new android.graphics.Path();
            moonPath.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
            android.graphics.Path bite = new android.graphics.Path();
            bite.addCircle(cx + r * 0.55f, cy - r * 0.35f, r * 0.85f, android.graphics.Path.Direction.CW);
            moonPath.op(bite, android.graphics.Path.Op.DIFFERENCE);
            cv.drawPath(moonPath, paint);
            cv.restore();
        }
    }

    /** Readout (3.7): Continue as a graphite readout, the subject and step large, a round key to go on. */
    private View continueReadout() {
        Context c = getContext();
        LinearLayout r = Ui.readout(c, p);
        int comma = continueText.indexOf(", ");
        String tool = comma > 0 ? continueText.substring(0, comma) : continueText;
        String rest = comma > 0 ? continueText.substring(comma + 2) : "";
        r.addView(Ui.readoutLabel(c, p, "Continue · " + tool));
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView big = Ui.text(c, rest.isEmpty() ? tool : rest, 20, 600, p.readoutText);
        big.setLetterSpacing(-0.02f);
        big.setMaxLines(1);                         // 3.24.2: one line, so four modes and Continue fit one screen
        big.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, -2, 1f);
        bl.setMarginEnd(Ui.dp(c, 12));
        row.addView(big, bl);
        FrameLayout go = Ui.roundKey(c, p, Ui.Icon.CHEV_RIGHT, "Continue", 52);
        go.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        go.setOnClickListener(v -> host.continueTool());
        row.addView(go, new LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 52)));
        LinearLayout.LayoutParams rowl = new LinearLayout.LayoutParams(-1, -2);
        rowl.topMargin = Ui.dp(c, 8);
        r.addView(row, rowl);
        r.setClickable(true);
        Ui.pressable(r);
        r.setContentDescription("Continue: " + continueText);
        r.setOnClickListener(v -> host.continueTool());
        return r;
    }

    /** The cover's disc: the sun as a quarter disc in the top corner; the moon as a crescent. */
    private final class CoverDisc extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        CoverDisc(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float r = getWidth(), cx = getWidth(), cy = 0;
            if (rise < 1f) {                                     // 5.8: arriving from beyond the corner, on an arc
                float u = 1f - rise;
                drawBody(cv, cx + 0.9f * r * u, cy - 0.9f * r * u + 0.18f * r * (float) Math.sin(Math.PI * rise), r,
                        moon, p.accent);
                return;
            }
            if (morph <= 0) {
                drawBody(cv, cx, cy, r, moon, p.accent);
                return;
            }
            // 3.13.3 (owner: "the big sun moves fully, to be replaced with the moon"): the body leaving slides off past
            // the screen's edge on a slight arc, and the other one slides down into the corner in its place.
            float e = morph * morph * (3 - 2 * morph);           // smooth start and stop
            drawBody(cv, cx + 1.15f * r * e, cy + 0.25f * r * (float) Math.sin(Math.PI * e), r, moon, moon ? p.violet : p.amber);
            drawBody(cv, cx, cy - 1.15f * r * (1 - e), r, !moon, moon ? p.amber : p.violet);
        }

        /** The sun as a full disc; the moon the same with its soft craters. */
        private void drawBody(android.graphics.Canvas cv, float cx, float cy, float r, boolean asMoon, int colour) {
            paint.setColor(colour);
            cv.drawCircle(cx, cy, r, paint);
            if (!asMoon) return;
            // 3.13.1 (owner: "complete the moon circle and put some moon face minimal details"): a few soft craters
            float[][] craters = {{0.55f, 0.58f, 0.13f}, {0.82f, 0.28f, 0.08f}, {0.36f, 0.34f, 0.07f},
                    {0.80f, 0.74f, 0.06f}, {0.30f, 0.62f, 0.05f}};
            float dx = cx - getWidth(), dy = cy;                 // the craters ride with the disc
            android.graphics.Path disc = new android.graphics.Path();
            disc.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
            cv.save();
            cv.clipPath(disc);
            paint.setColor(Ui.withAlpha(0xFF000000, p.night ? 46 : 34));
            for (float[] q : craters) cv.drawCircle(q[0] * r + dx, q[1] * r + dy, q[2] * r, paint);
            paint.setColor(Ui.withAlpha(0xFFFFFFFF, p.night ? 28 : 40));   // a faint lit rim, upper left
            for (float[] q : craters) cv.drawCircle(q[0] * r - q[2] * r * 0.25f + dx, q[1] * r - q[2] * r * 0.25f + dy, q[2] * r * 0.55f, paint);
            cv.restore();
        }
    }

    /** A row card (Continue): the words, and a chevron to go on. */
    private LinearLayout card(String number, String title, String words) {
        Context c = getContext();
        LinearLayout card = new LinearLayout(c);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14));
        card.setBackground(Ui.shape(c, p.panel, p.line, p.pocketLike() ? 14 : 16, false));
        card.setClickable(true);
        Ui.pressable(card);
        if (number != null) {
            TextView n = Ui.text(c, number, 17, 700, p.accent);
            n.setGravity(Gravity.CENTER);
            n.setBackground(Ui.shape(c, Ui.withAlpha(p.accent, 28), 0, 99, false));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36));
            nl.setMarginEnd(Ui.dp(c, 14));
            card.addView(n, nl);
        }
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(c, title, 18, 700, p.text));
        TextView w = Ui.text(c, words, 14, 400, p.muted);
        w.setSingleLine(true);                      // 3.24.2: one line, so four modes and Continue fit one screen
        w.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(w, top(3));
        card.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.ImageView chev = new android.widget.ImageView(c);
        chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
        card.addView(chev, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
        return card;
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), dp);
        return l;
    }
}
