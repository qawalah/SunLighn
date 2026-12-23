package dev.qawalah.sunlighn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 6.11 (owner: "make a step by step tour for the user to make his first shots, from start to finish, for at least two
 * modes"): a tour over the real app. It never acts for you: it rings the control to press next and says why in a small
 * card; when you press it (or set the point it asks for), it moves on by itself. Everything under it still works: a
 * touch outside its card goes to the app. Back, a wrong turn or a step taken twice are followed: the tour always shows
 * the step that fits where you are.
 *
 * <p>Three tours: {@link #SUBJECT} (A subject, to Your shot, Save and the viewfinder), {@link #STREET} (A street, to the
 * viewfinder and Save) and {@link #STAND} (Where I'll stand, to the view from your spot and Save).
 */
final class Tour extends FrameLayout {
    static final int SUBJECT = 0, STREET = 1, STAND = 2;

    static final String[] NAMES = {"A subject", "A street", "Where I'll stand"};
    static final String[] LINES = {"Where to stand, and when.", "The sun right down a street.",
            "The view from a spot you know."};
    static final Ui.Icon[] ICONS = {Ui.Icon.TOOL_FIND, Ui.Icon.TOOL_LINE, Ui.Icon.LOCATE};

    /** What the tour reads of the app. */
    interface Host {
        int tool();
        int step();
        boolean hasYou();
        boolean hasSubject();
        boolean frameOpen();
        int saves();                       // shots saved since the app started
        boolean covered();                 // a list, the search, a guide or a page is over the step: the tour waits
        void tourEnded(boolean finished);
    }

    interface Cond { boolean ok(); }

    /** One step: where it applies, when it is done, what it says and which control it rings. */
    static final class Step {
        final String words;
        final String[] targets;
        final Cond at, done;
        boolean manual, finish;

        Step(String words, Cond at, Cond done, String... targets) {
            this.words = words;
            this.at = at;
            this.done = done;
            this.targets = targets;
        }

        Step manual() { manual = true; return this; }
        Step finish() { finish = true; return this; }
    }

    /** The steps of a tour. {@code base}: the saves made before it started. */
    static List<Step> steps(int which, Host h, int base, boolean moon) {
        String b = moon ? "moon" : "sun";
        List<Step> s = new ArrayList<>();
        s.add(new Step("Tap Shot planner. It plans one shot, step by step.",
                () -> h.tool() == Flow.HOME, () -> h.tool() != Flow.HOME, Flow.toolName(Flow.ONE)));
        switch (which) {
            case STREET:
                s.add(new Step("Tap A street: the " + b + " sits right down it on some days.",
                        () -> h.tool() == Flow.ONE, () -> h.tool() == Flow.LINE, "A street"));
                s.add(new Step("Search for your street by its name. Its two ends go on the map.",
                        () -> h.tool() == Flow.LINE && h.step() == Flow.SUBJECT && !h.hasSubject(), h::hasSubject,
                        "Search a place"));
                s.add(new Step("That is the far end. Tap Next.",
                        () -> h.tool() == Flow.LINE && h.step() == Flow.SUBJECT, () -> h.step() != Flow.SUBJECT, "Next"));
                // 6.40: only when the far end was tapped by hand: a street by name goes straight to its times
                s.add(new Step("Now tap your spot, further along the same street.",
                        () -> h.tool() == Flow.LINE && h.step() == Flow.YOU && !h.hasYou(), h::hasYou));
                s.add(new Step("Tap Next to see when the " + b + " is at the far end.",
                        () -> h.tool() == Flow.LINE && h.step() == Flow.YOU, () -> h.step() == Flow.WHEN, "Next"));
                s.add(new Step("Here is when it lines up. Tap Open the viewfinder. If it never does, tap the filled key first.",
                        () -> h.tool() == Flow.LINE && h.step() == Flow.WHEN, () -> h.frameOpen() || h.step() == Flow.SHOT,
                        // 6.41: with no time this way the filled key is the other way, or along the street
                        "See the soonest in the viewfinder", "Look the other way", "Move along the street", "Line it up"));
                s.add(new Step("This is your shot. Tap Save to keep it.",
                        () -> h.step() == Flow.SHOT && !h.frameOpen() && h.saves() == base, () -> h.saves() > base, "Save this shot"));
                s.add(new Step("This is the photo at that moment. Tap Save to keep it.",
                        () -> h.frameOpen() && h.saves() == base, () -> h.saves() > base,
                        "Save this shot", "Take the shot", "Save"));
                break;
            case STAND:
                s.add(new Step("Tap Where I'll stand: you choose the spot, then look from it.",
                        () -> h.tool() == Flow.ONE, () -> h.tool() == Flow.STAND, "Where I'll stand"));
                s.add(new Step("Tap the map where you will stand. Far out, the first tap zooms in.",
                        () -> h.tool() == Flow.STAND && !h.frameOpen() && !h.hasYou(), h::hasYou));
                s.add(new Step("Tap Next: then choose what to look at.",
                        () -> h.tool() == Flow.STAND && h.step() == Flow.YOU && !h.frameOpen() && h.hasYou(),
                        () -> h.step() == Flow.LOOK, "Next"));
                // 6.32: the second step, a subject or none
                s.add(new Step("Tap Look freely to look round from your spot. (A subject lines the sun up with it.)",
                        () -> h.tool() == Flow.STAND && h.step() == Flow.LOOK && !h.frameOpen(), h::frameOpen,
                        "Look freely", "Next"));
                s.add(new Step("Drag sideways on the picture to turn. Tap ▶ to play the hours, ▶▶ to run the days.",
                        () -> h.frameOpen() && h.saves() == base, () -> false,
                        "Play the hours", "Stop the hours").manual());
                s.add(new Step("Found a view you like? Tap Save to keep it.",
                        () -> h.frameOpen() && h.saves() == base, () -> h.saves() > base,
                        "Save this shot", "Take the shot", "Save"));
                break;
            default:
                s.add(new Step("Tap A subject: a building, a peak or a tree.",
                        () -> h.tool() == Flow.ONE, () -> h.tool() == Flow.FIND, "A subject"));
                s.add(new Step("Find your subject: search for it by name, or tap it on the map.",
                        () -> h.tool() == Flow.FIND && h.step() == Flow.SUBJECT && !h.hasSubject(), h::hasSubject,
                        "Search a place"));
                s.add(new Step("Check What is it?, so its height is right. Then tap Next.",
                        () -> h.tool() == Flow.FIND && h.step() == Flow.SUBJECT, () -> h.step() == Flow.SUN, "Next"));
                s.add(new Step("Tap the picture you want: the " + b + " on top, a silhouette…",
                        () -> h.tool() == Flow.FIND && h.step() == Flow.SUN, () -> h.step() == Flow.SPOTS,
                        (moon ? "Moon" : "Sun") + " on top"));
                s.add(new Step("The shaded area is everywhere you could stand. Pick a day in the list or a dot, then tap Save.",
                        () -> h.tool() == Flow.FIND && h.step() == Flow.SPOTS, () -> h.step() == Flow.SHOT,
                        "Save this spot's shot"));
                s.add(new Step("This is your shot: when, and where to stand. Tap Save to keep it.",
                        () -> h.step() == Flow.SHOT && !h.frameOpen() && h.saves() == base, () -> h.saves() > base, "Save this shot"));
                s.add(new Step("Now see the photo it makes: tap Open the viewfinder.",
                        () -> h.step() == Flow.SHOT && !h.frameOpen(), h::frameOpen, "Open the viewfinder"));
                s.add(new Step("This is the photo it makes. Tap Save to keep it.",
                        () -> h.frameOpen() && h.saves() == base, () -> h.saves() > base,
                        "Save this shot", "Take the shot", "Save"));
                s.add(new Step("This is your photo. Drag the time scale to try other times. Your shot is in Saved.",
                        () -> h.frameOpen() && h.saves() > base, () -> false).finish());
                return s;
        }
        s.add(new Step("Saved. Your first shot is in Saved, with a reminder one tap away.",
                () -> h.saves() > base, () -> false).finish());
        return s;
    }

    private final Ui.Palette p;
    private final Host host;
    private final int which;
    private final List<Step> steps;
    private int at;
    private final ViewGroup root;
    private final LinearLayout card;
    private final TextView count, words, main;
    private final RectF hole = new RectF();
    private boolean hasHole;
    private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float pulse = 1f;
    private ValueAnimator pulser;
    private int insetTop, insetBottom;
    private boolean touchInCard;

    Tour(Context c, Ui.Palette p, ViewGroup root, Host host, int which, boolean moon) {
        super(c);
        this.p = p;
        this.root = root;
        this.host = host;
        this.which = which;
        this.steps = steps(which, host, host.saves(), moon);
        setWillNotDraw(false);
        setContentDescription("Tour: " + NAMES[which]);
        dim.setColor(0x73000000);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Ui.dp(c, 3));
        ring.setColor(p.accent);

        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(c, p.panel, p.accent, 16, false));
        card.setElevation(Ui.dp(c, 8));
        int pad = Ui.dp(c, 16);
        card.setPadding(pad, Ui.dp(c, 6), Ui.dp(c, 6), pad);
        card.setClickable(true);
        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        count = Ui.text(c, "", 12, 600, p.accent);
        top.addView(count, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.IconButton end = new Ui.IconButton(c, p, Ui.Icon.CLOSE, "End the tour").small();
        end.setOnClickListener(v -> end(false));
        top.addView(end, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        card.addView(top, new LinearLayout.LayoutParams(-1, -2));
        words = Ui.text(c, "", 16, 500, p.text);
        words.setLineSpacing(Ui.dp(c, 2), 1f);
        words.setPadding(0, 0, Ui.dp(c, 10), 0);
        card.addView(words, new LinearLayout.LayoutParams(-1, -2));
        main = Ui.button(c, p, "Next", true);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
        ml.topMargin = Ui.dp(c, 12);
        ml.gravity = Gravity.END;
        ml.rightMargin = Ui.dp(c, 10);
        main.setOnClickListener(v -> {
            Step st = steps.get(at);
            if (st.finish) end(true);
            else { at = Math.min(steps.size() - 1, at + 1); show(); }
        });
        card.addView(main, ml);
        addView(card, new LayoutParams(-1, -2));
        show();
    }

    int which() { return which; }

    /** The step showing, for the tests. */
    int stepIndex() { return at; }

    String wordsForTest() { return words.getText().toString(); }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        requestLayout();
    }

    private void end(boolean finished) {
        if (pulser != null) pulser.cancel();
        removeCallbacks(tick);
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        host.tourEnded(finished);
    }

    private void show() {
        Step st = steps.get(at);
        int shown = 0, all = 0;
        for (int i = 0; i < steps.size(); i++) if (!steps.get(i).finish) { all++; if (i <= at) shown = all; }
        count.setText(st.finish ? "Your first shot · done" : "Your first shot · " + shown + " of " + all);
        words.setText(st.words);
        main.setVisibility(st.manual || st.finish ? VISIBLE : GONE);
        main.setText(st.finish ? "Done" : "Next");
        card.announceForAccessibility(st.words);
        place();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            step();
            postDelayed(this, 250);
        }
    };

    /** Follows the app: done steps are passed, and a step that no longer fits gives way to the one that does. */
    void step() {
        if (host.covered()) {
            if (getVisibility() == VISIBLE) setVisibility(INVISIBLE);
            return;
        }
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
        if (root.getChildAt(root.getChildCount() - 1) != this) bringToFront();
        int was = at;
        Step st = steps.get(at);
        if (!st.at.ok() || st.done.ok()) {
            if (st.finish && !st.at.ok()) { end(true); return; }
            int next = -1;
            for (int i = 0; i < steps.size() && next < 0; i++) {
                Step o = steps.get(i);
                if (o.at.ok() && !o.done.ok() && !(o.manual && i < at)) next = i;
            }
            if (next < 0) for (int i = 0; i < steps.size() && next < 0; i++) if (steps.get(i).at.ok()) next = i;
            if (next >= 0) at = next;
        }
        if (at != was) show();
        else place();
    }

    /** Rings the step's control and puts the card where it does not cover it. */
    private void place() {
        View target = null;
        for (String t : steps.get(at).targets) {
            target = find(root, t);
            if (target != null) break;
        }
        hasHole = target != null;
        if (hasHole) {
            int[] me = new int[2], it = new int[2];
            getLocationInWindow(me);
            target.getLocationInWindow(it);
            float m = Ui.dp(getContext(), 6);
            hole.set(it[0] - me[0] - m, it[1] - me[1] - m, it[0] - me[0] + target.getWidth() + m,
                    it[1] - me[1] + target.getHeight() + m);
            startPulse();
        } else if (pulser != null) pulser.cancel();
        requestLayout();
        invalidate();
    }

    private void startPulse() {
        if (pulser != null && pulser.isRunning() || !Reveal.motion(getContext())) return;
        pulser = ValueAnimator.ofFloat(0f, 1f);
        pulser.setDuration(1400);
        pulser.setRepeatCount(ValueAnimator.INFINITE);
        pulser.addUpdateListener(a -> { pulse = (float) a.getAnimatedValue(); invalidate(); });
        pulser.start();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int side = Ui.dp(getContext(), 16), gap = Ui.dp(getContext(), 14);
        int w = Math.min(r - l - 2 * side, Ui.dp(getContext(), 440));
        card.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(b - t, MeasureSpec.AT_MOST));
        int h = card.getMeasuredHeight(), x = ((r - l) - w) / 2, y;
        int topMost = insetTop + Ui.dp(getContext(), 76), bottomMost = (b - t) - insetBottom - h - side;
        // under the step bar, so the sheet and the keys at the foot stay in sight; under the control when it is high
        if (!hasHole || hole.centerY() > (b - t) / 2f) {
            y = topMost;
            if (hasHole && y + h > hole.top - gap) y = (int) hole.top - gap - h;
        } else y = (int) hole.bottom + gap;
        y = Math.max(insetTop + side, Math.min(bottomMost, y));
        card.layout(x, y, x + w, y + h);
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
    }

    @Override protected void onDraw(Canvas c) {
        if (!hasHole) return;
        float r = Ui.dp(getContext(), 14);
        path.reset();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
        path.addRoundRect(hole, r, r, Path.Direction.CW);
        c.drawPath(path, dim);
        ring.setAlpha(255);
        c.drawRoundRect(hole, r, r, ring);
        if (pulser != null && pulser.isRunning()) {                       // a ring that widens and fades: press here
            float g = pulse * Ui.dp(getContext(), 10);
            ring.setAlpha(Math.round(200 * (1 - pulse)));
            c.drawRoundRect(hole.left - g, hole.top - g, hole.right + g, hole.bottom + g, r + g, r + g, ring);
        }
    }

    /** Only the card takes a touch: everything else goes to the app under the tour. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchInCard = e.getX() >= card.getLeft() && e.getX() <= card.getRight()
                    && e.getY() >= card.getTop() && e.getY() <= card.getBottom();
        }
        return touchInCard && super.dispatchTouchEvent(e);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(tick);
        post(tick);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(tick);
        if (pulser != null) pulser.cancel();
    }

    /** The topmost shown view named {@code label}: its words, or what it says to a screen reader. */
    View find(View v, String label) {
        if (v == this || v.getVisibility() != VISIBLE || v.getAlpha() == 0f) return null;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View f = find(g.getChildAt(i), label);
                if (f != null) return f;
            }
        }
        CharSequence d = v.getContentDescription();
        boolean named = d != null && (d.toString().equals(label) || d.toString().startsWith(label + ":"));
        if (!named && v instanceof TextView) {
            named = label.contentEquals(((TextView) v).getText());
        }
        if (!named || !v.isShown()) return null;
        android.graphics.Rect seen = new android.graphics.Rect();
        if (!v.getGlobalVisibleRect(seen) || seen.width() == 0 || seen.height() == 0) return null;
        // words inside a row: the row that takes the press is what is ringed
        View key = v;
        for (int up = 0; up < 3 && !key.isClickable() && key.getParent() instanceof View && key.getParent() != root; up++)
            key = (View) key.getParent();
        return key.isClickable() ? key : v;
    }
}
