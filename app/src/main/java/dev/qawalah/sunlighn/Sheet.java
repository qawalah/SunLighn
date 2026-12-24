package dev.qawalah.sunlighn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * The sheet that rises from the bottom of the map. It has a grab bar, a head that always shows (the answer in
 * one line) and a body that scrolls. It rests at three heights: peek (the head only, the map is free), half and
 * full. Drag the head up or down, fling it, or tap the grab bar to step between heights.
 * A sheet with little to say (the first steps) is not pulled: it is as tall as its words.
 */
final class Sheet extends LinearLayout {
    static final int PEEK = 0, HALF = 1, FULL = 2;

    interface Listener {
        void onSheetMoved();
        /** The sheet came to rest at a stop (3.8: the map refits the line in the room left above it). */
        default void onSheetSettled() {}
    }

    private final Ui.Palette p;
    private final View grab;
    final LinearLayout head, body;
    private final ScrollView scroll;
    private final LinearLayout more;          // 3.8: "more below" under a sheet that has more than it shows
    private final android.widget.TextView moreText;
    private final android.widget.ImageView moreUp;
    private final float k;
    private final int slop;
    private Listener listener;

    private boolean pullable;

    /** Pulled up and down by the user: never as a side panel (5.1), which shows its whole height. */
    boolean isPullable() { return pullable && !side; }

    /**
     * 5.1 (landscape): the sheet is a panel down the left of the map, as tall as the screen allows; its body scrolls,
     * nothing is pulled, and every corner is round. The host sets its size and place.
     */
    private boolean side;

    boolean isSide() { return side; }

    void setSide(boolean on) {
        if (side == on) return;
        side = on;
        if (anim != null) anim.cancel();
        setBackground(Ui.shape(getContext(), p.pocketLike() ? p.bg : p.panel, p.line, 22, !on));
        grab.setVisibility(!on && pullable ? VISIBLE : INVISIBLE);
        View grabZone = (View) grab.getParent();
        LayoutParams gl = (LayoutParams) grabZone.getLayoutParams();
        gl.height = Ui.dp(getContext(), on ? 14 : 28);
        grabZone.setLayoutParams(gl);
        LayoutParams sl = (LayoutParams) scroll.getLayoutParams();
        if (on) {
            // 6.34 (tablet audit: Now's "Where are you?" was a short card in a box down the whole screen): the panel is as
            // tall as what it holds, up to the room it has; when it holds more, its foot fades, so it says it scrolls
            sl.height = -2;
            sl.weight = 0;
            more.setVisibility(GONE);
        } else if (!pullable) {
            sl.height = -2;
            sl.weight = 0;
        }
        scroll.setLayoutParams(sl);
        scroll.setVerticalFadingEdgeEnabled(on);
        scroll.setFadingEdgeLength(Ui.dp(getContext(), 32));
        if (!on && pullable) post(() -> setStop(stop, false));
        headChanged();
    }
    private int stop = HALF;
    private int insetTop, insetBottom;
    private ValueAnimator anim;

    private float downY, startH;
    private boolean dragging;
    private VelocityTracker velocity;

    Sheet(Context c, Ui.Palette p) {
        super(c);
        this.p = p;
        k = Ui.dp(c, 1);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setOrientation(VERTICAL);
        setBackground(Ui.shape(c, p.pocketLike() ? p.bg : p.panel, p.line, 22, true));
        setClickable(true); // taps on the sheet must not reach the map

        FrameLayout grabZone = new FrameLayout(c);
        grab = new View(c);
        grab.setBackground(Ui.shape(c, p.line, 0, 3, false));
        grab.setVisibility(INVISIBLE);   // shown once the sheet can be pulled
        grabZone.addView(grab, new FrameLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 5), Gravity.CENTER));
        grabZone.setContentDescription("Pull the sheet up or down");
        // 6.28 (audit P3-2): TalkBack hears how tall the sheet is and can grow or shrink it; nothing while it cannot be pulled
        grabZone.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        grabZone.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
                String at = stop == PEEK ? "small" : stop == HALF ? "half height" : "full height";
                if (android.os.Build.VERSION.SDK_INT >= 30) info.setStateDescription(at);
                else info.setContentDescription("Pull the sheet up or down, " + at);
                if (stop != FULL) info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
                if (stop != PEEK) info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE);
            }
            @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                if (pullable && action == android.view.accessibility.AccessibilityNodeInfo.ACTION_EXPAND && stop != FULL) {
                    setStop(stop + 1, true);
                    return true;
                }
                if (pullable && action == android.view.accessibility.AccessibilityNodeInfo.ACTION_COLLAPSE && stop != PEEK) {
                    setStop(stop - 1, true);
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        grabZone.setOnClickListener(v -> {
            if (pullable) setStop(stop == PEEK ? HALF : stop == HALF ? FULL : PEEK, true);
        });
        addView(grabZone, new LayoutParams(-1, Ui.dp(c, 28)));   // 6.28 (audit P2-4): a little taller to grab

        head = new LinearLayout(c);
        head.setOrientation(VERTICAL);
        head.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 12));
        addView(head, new LayoutParams(-1, -2));

        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        body = new LinearLayout(c);
        body.setOrientation(VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, 0, 1f));

        // The hint that there is more to see (owner, 3.8): a hairline, a chevron and words; a tap pulls the sheet up.
        more = new LinearLayout(c);
        more.setOrientation(VERTICAL);
        more.setGravity(Gravity.CENTER_HORIZONTAL);
        View hair = new View(c);
        hair.setBackgroundColor(p.line);
        more.addView(hair, new LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
        LinearLayout moreRow = new LinearLayout(c);
        moreRow.setGravity(Gravity.CENTER);
        moreUp = new android.widget.ImageView(c);
        moreUp.setRotation(180);
        recolour();
        moreRow.addView(moreUp, new LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        moreText = Ui.text(c, "Pull up for more", 13.5f, 600, p.text);
        LayoutParams ml = new LayoutParams(-2, -2);
        ml.setMarginStart(Ui.dp(c, 6));
        moreRow.addView(moreText, ml);
        moreRow.setMinimumHeight(Ui.dp(c, 44));
        more.addView(moreRow, new LayoutParams(-1, -2));
        more.setClickable(true);
        more.setOnClickListener(v -> { if (pullable) setStop(stop == PEEK ? HALF : FULL, true); });
        more.setVisibility(GONE);
        addView(more, new LayoutParams(-1, -2));
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(this::updateMore);
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> updateMore());
        applyPadding();
    }

    /** 6.41 (audit: the chevron stayed orange for the moon): the hint's chevron takes the accent of the body chosen. */
    void recolour() { moreUp.setImageDrawable(Ui.icon(getContext(), Ui.Icon.CHEV_DOWN, p.accent)); }

    /** What the hint says, by step ("All the times below"). */
    void setMoreWords(String words) {
        recolour();
        moreText.setText(words);
        moreText.setContentDescription(words);
    }

    /**
     * 6.33 (owner, Now: "Pull up for the whole day" over a cut chart, "useless, remove it"): a step whose half height
     * already holds what matters says nothing about pulling, and its half height is its half mark's, up to 78% of the
     * window (the 6.31 cap of 66% cut Now's chart, and the hint's own room was taken from it).
     */
    void setHint(boolean on) {
        if (hint == on) return;
        hint = on;
        if (!on && more.getVisibility() != GONE) {
            more.setVisibility(GONE);
            scrollMargin();
        }
    }

    private boolean hint = true;

    /** The hint shows while the sheet hides some of its body and is not pulled to full. */
    private void updateMore() {
        // 5.32.1 (owner: Now's chart "sometimes disappears"): the half height was worked out before the body was laid out
        // (its mark at 0), so it fell back to half the screen and the chart sat under the "Pull up" line. Once the mark is
        // laid out, the half height is set again from it.
        if (pullable && !side && stop == HALF && (anim == null || !anim.isRunning()) && halfMark != null
                && halfMark.getParent() == body && halfMark.getTop() > 0 && getLayoutParams() != null
                && getLayoutParams().height > 0 && getLayoutParams().height != heightOf(HALF)) {
            post(() -> { if (stop == HALF && (anim == null || !anim.isRunning())) setH(heightOf(HALF)); });
        }
        boolean hidden = false;
        if (hint && pullable && !side && stop != FULL && body.getChildCount() > 0) {
            int below = body.getHeight() - scroll.getHeight() - scroll.getScrollY();
            hidden = below > Ui.dp(getContext(), 24) || scroll.getHeight() < Ui.dp(getContext(), 8);
        }
        int want = hidden ? VISIBLE : GONE;
        if (more.getVisibility() != want) {
            more.setVisibility(want);
            LayoutParams ml = (LayoutParams) more.getLayoutParams();
            ml.bottomMargin = insetBottom;
            more.setLayoutParams(ml);
            scrollMargin();
        }
    }

    /**
     * 5.31.1 (owner, Now: the day chart gone under an empty band): the scroll stops above the navigation bar only when
     * nothing else does; with the "Pull up" line showing, that line stands on the bar and the scroll ends on it. 5.29 gave
     * both the bar's height, so a band as tall as the bar and the tabs lay empty over the chart.
     */
    private void scrollMargin() {
        LayoutParams sl = (LayoutParams) scroll.getLayoutParams();
        int want = more != null && more.getVisibility() == VISIBLE ? 0 : insetBottom;
        if (sl != null && sl.bottomMargin != want) {
            sl.bottomMargin = want;
            scroll.setLayoutParams(sl);
        }
    }

    void setListener(Listener l) { listener = l; }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
        if (pullable) post(() -> setStop(stop, false));
    }

    private void applyPadding() {
        if (more != null) {
            LayoutParams ml = (LayoutParams) more.getLayoutParams();
            // 3.23 (phase 3, B-11): applied, not only stored: the hint sat on the navigation bar until the next layout
            if (ml != null && ml.bottomMargin != insetBottom) {
                ml.bottomMargin = insetBottom;
                more.setLayoutParams(ml);
            }
        }
        // 5.29 (phone audit of 5.26, 7): the body scrolled under a clear navigation bar, its words read on the bar's keys
        // ("Moon" sat at the foot). The scroll now stops above the bar; the sheet's paper still runs under it.
        body.setPadding(Ui.dp(getContext(), 16), 0, Ui.dp(getContext(), 16), Ui.dp(getContext(), 16));
        scrollMargin();
    }

    /** A sheet that can be pulled has the three heights; one that cannot is as tall as its words. */
    void setPullable(boolean on) {
        if (pullable == on) return;
        pullable = on;
        if (side) return;                  // a side panel keeps its size; the flag is used when it is a sheet again
        grab.setVisibility(on ? VISIBLE : INVISIBLE);
        ((View) grab.getParent()).setImportantForAccessibility(on ? IMPORTANT_FOR_ACCESSIBILITY_YES : IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) getLayoutParams();
        LayoutParams sl = (LayoutParams) scroll.getLayoutParams();
        if (on) {
            sl.height = 0;
            sl.weight = 1f;
            scroll.setLayoutParams(sl);
            post(() -> setStop(stop, false));
        } else {
            if (anim != null) anim.cancel();
            sl.height = -2;
            sl.weight = 0;
            scroll.setLayoutParams(sl);
            l.height = -2;
            setLayoutParams(l);
        }
    }

    int stop() { return stop; }

    private float halfShare = 0.47f;

    /** How much of the screen the half height takes (3.9: more for the Day chart, so the chart and the map both show). */
    /**
     * 4.10 (owner, Now: "when expanding the timeline remove the text beneath unless pulled further up"): the half height
     * ends where this view of the body begins, so what lies under it shows only when the sheet is pulled up all the way.
     * Ignored when the view is not in the body (a new step was built).
     */
    private View halfMark;

    void setHalfMark(View v) { halfMark = v; }

    /**
     * 6.30 (review P0-2: pulled up, a 40 dp strip of map was left under the masthead, the credit and a label piled in it):
     * with a masthead the sheet pulled all the way meets it, a page under its head; 0 keeps 84 dp of map.
     */
    private int topLimit;

    void setTopLimit(int px) {
        if (topLimit == px) return;
        topLimit = px;
        if (pullable && stop == FULL) post(() -> setStop(FULL, false));
    }

    void setHalfShare(float share) {
        if (halfShare == share) return;
        halfShare = share;
        if (pullable && stop == HALF) post(() -> setStop(HALF, true));
    }

    private int screen() {
        View parent = (View) getParent();
        return parent == null || parent.getHeight() == 0 ? getResources().getDisplayMetrics().heightPixels : parent.getHeight();
    }

    private int heightOf(int s) {
        int peek = Math.round(24 * k) + head.getHeight() + insetBottom;
        if (head.getHeight() == 0) peek = Math.round(120 * k) + insetBottom;
        if (s == PEEK) return peek;
        // 3.11 (owner crossed out the empty space under Your shot's keys): never taller than what the sheet holds
        int content = Math.round(24 * k) + head.getHeight() + body.getHeight() + insetBottom;   // 5.29: the bar is a margin now
        int full = Math.max(peek, screen() - (topLimit > 0 ? topLimit : insetTop + Math.round(84 * k)));
        if (head.getHeight() > 0 && body.getHeight() > 0) full = Math.max(peek, Math.min(full, content));
        // 6.31 (critique P0-2: at the half stop the map was a strip under the masthead on the steps about the map): the
        // half stop always leaves the map at least 38% of the window; what does not fit scrolls in the sheet
        int most = Math.round(screen() * 0.62f);
        if (s == HALF && !hint && halfMark != null && halfMark.getParent() == body && halfMark.getTop() > 0)
            return Math.max(peek, Math.min(Math.min(full, Math.round(screen() * 0.78f)), Math.round(24 * k)
                    + head.getHeight() + halfMark.getTop() + insetBottom + Math.round(6 * k)));   // 6.46: 20 left a band under the hours, taken from the map
        if (s == HALF && halfMark != null && halfMark.getParent() == body && halfMark.getTop() > 0)
            // the tabs and the navigation bar under it (insetBottom), and the "Pull up" line over its foot
            return Math.max(peek, Math.min(Math.min(full, Math.max(most, Math.round(screen() * 0.66f))), Math.round(24 * k)
                    + head.getHeight() + halfMark.getTop() + insetBottom + Math.round(52 * k)));
        if (s == HALF) return Math.max(peek, Math.min(Math.min(full, most), Math.round(screen() * halfShare)));
        return full;
    }

    void setStop(int s, boolean animate) {
        stop = s;
        if (!pullable || side || getLayoutParams() == null) return;
        int from = getLayoutParams().height > 0 ? getLayoutParams().height : getHeight(), to = heightOf(s);
        if (anim != null) anim.cancel();
        if (!animate || from <= 0 || !ValueAnimator.areAnimatorsEnabled()) {
            setH(to);
            post(this::settled);
            return;
        }
        anim = ValueAnimator.ofInt(from, to);
        anim.setDuration(260);
        anim.setInterpolator(new PathInterpolator(0.16f, 1f, 0.3f, 1f));   // quick out, soft landing
        anim.addUpdateListener(a -> setH((int) a.getAnimatedValue()));
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) { if (!cancelled) settled(); }
        });
        anim.start();
    }

    private void settled() {
        updateMore();
        if (listener != null) listener.onSheetSettled();
    }

    private void setH(int h) {
        if (side) return;
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) getLayoutParams();
        if (l.height == h) return;
        l.height = h;
        setLayoutParams(l);
        if (listener != null) listener.onSheetMoved();
    }

    /** After the head's words changed: the peek height is the head's height, so settle again. */
    void headChanged() {
        // A sheet that cannot be pulled and has no body is as tall as its head: no empty band under the keys (3.8).
        scroll.setVisibility(!pullable && !side && body.getChildCount() == 0 ? GONE : VISIBLE);
        if (pullable && !side) post(() -> setStop(stop, false));
        post(this::updateMore);
    }

    void scrollToTop() { scroll.scrollTo(0, 0); }

    // ---- pulling: a drag that starts on the grab bar or the head moves the sheet ----

    private boolean inHead(MotionEvent e) {
        return e.getY() < head.getBottom();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!pullable || side) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getRawY();
                startH = getHeight();
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                // From the head, or from the body when it is at its top and the pull is downwards.
                float dy = e.getRawY() - downY;
                boolean fromBody = !inHead(e) && scroll.getScrollY() == 0 && dy > slop && stop != PEEK;
                // 4.16 (Ali): a pull up from the body grows the sheet first while it can, as Android's sheets do
                if (!inHead(e) && dy < -slop && stop != FULL && getHeight() < heightOf(FULL) - slop) fromBody = true;
                if ((inHead(e) && Math.abs(dy) > slop) || fromBody) {
                    dragging = true;
                    if (anim != null) anim.cancel();
                    downY = e.getRawY();
                    startH = getHeight();
                    return true;
                }
                break;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!pullable || side) return super.onTouchEvent(e);
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getRawY() - downY) > slop) {
                    dragging = true;
                    downY = e.getRawY();
                    startH = getHeight();
                }
                if (dragging) {
                    int h = Math.round(startH - (e.getRawY() - downY));
                    setH(Math.max(heightOf(PEEK), Math.min(heightOf(FULL), h)));
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                velocity.computeCurrentVelocity(1000);
                float v = velocity.getYVelocity();
                velocity.recycle();
                velocity = null;
                if (dragging) {
                    dragging = false;
                    int h = getHeight(), best = PEEK;
                    if (Math.abs(v) > 900 * k) {                       // a fling goes one stop in its direction
                        best = v < 0 ? (h > heightOf(HALF) ? FULL : HALF) : (h < heightOf(HALF) ? PEEK : HALF);
                    } else {
                        for (int s = PEEK; s <= FULL; s++) {
                            if (Math.abs(heightOf(s) - h) < Math.abs(heightOf(best) - h)) best = s;
                        }
                    }
                    setStop(best, true);
                }
                return true;
        }
        return true;
    }
}
