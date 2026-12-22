package dev.qawalah.sunlighn;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 6.40: a page laid over whatever shows (publishing, making an account, a photo whole): a head with ✕, a body that scrolls
 * and a foot that stays above the keyboard. {@code sheet}: only as tall as its words, from the bottom, the page under it
 * still seen. Back closes it and what was under it stands as it was.
 */
class OverPage extends FrameLayout {
    final Activity a;
    final Ui.Palette p;
    final LinearLayout body, foot;
    private final LinearLayout panel;
    private final boolean sheet;
    private final TextView title;
    private boolean closing;

    OverPage(Activity a, Ui.Palette p, String words, boolean sheet) {
        super(a);
        this.a = a;
        this.p = p;
        this.sheet = sheet;
        setClickable(true);
        setBackgroundColor(sheet ? 0x99000000 : p.bg);
        if (sheet) setOnClickListener(v -> close());
        panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setBackground(sheet ? Ui.shape(a, p.bg, p.line, 22, true) : Ui.shape(a, p.bg, 0, 0, false));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 4));
        title = Ui.text(a, words, sheet ? 20 : 24, 700, p.text);
        Ui.asHeading(title);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.IconButton x = new Ui.IconButton(a, p, Ui.Icon.CLOSE, "Close").small();
        x.setOnClickListener(v -> close());
        head.addView(x);
        panel.addView(head);
        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        body = column(a);
        body.setPadding(Ui.dp(a, 16), Ui.dp(a, 4), Ui.dp(a, 16), Ui.dp(a, 16));
        scroll.addView(body);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, sheet ? -2 : 0, sheet ? 0f : 1f));
        foot = column(a);
        foot.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 16));
        panel.addView(foot);
        int most = Ui.dp(a, Ui.PAGE_MAX_DP);
        boolean wide = Ui.wide(a);
        addView(panel, new LayoutParams(wide ? most : -1, sheet ? -2 : -1, (sheet ? Gravity.BOTTOM : Gravity.TOP) | Gravity.CENTER_HORIZONTAL));
        if (android.os.Build.VERSION.SDK_INT >= 28) setAccessibilityPaneTitle(words);
        setOnApplyWindowInsetsListener((v, in) -> {
            inset(in);
            return in;
        });
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    void title(String words) { title.setText(words); }

    @SuppressWarnings("deprecation")
    private void inset(android.view.WindowInsets in) {
        if (in == null) return;
        int top = in.getSystemWindowInsetTop(), bottom = in.getSystemWindowInsetBottom();
        int left = in.getSystemWindowInsetLeft(), right = in.getSystemWindowInsetRight();
        if (android.os.Build.VERSION.SDK_INT >= 30)
            bottom = Math.max(bottom, in.getInsets(android.view.WindowInsets.Type.ime()).bottom);
        setPadding(left, sheet ? top + Ui.dp(a, 24) : 0, right, sheet ? 0 : bottom);
        panel.setPadding(0, sheet ? Ui.dp(a, 8) : top + Ui.dp(a, 4), 0, sheet ? bottom : 0);
    }

    static LinearLayout.LayoutParams under(Context c, float dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(c, dp);
        return l;
    }

    void show() {
        ViewGroup content = a.findViewById(android.R.id.content);
        for (int i = 0; i < content.getChildCount(); i++)          // TalkBack reads this page, not what lies under it
            content.getChildAt(i).setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        content.addView(this, new LayoutParams(-1, -1));
        inset(content.getRootWindowInsets());
        if (!Reveal.motion(a)) return;
        setAlpha(0f);
        panel.setTranslationY(Ui.dp(a, sheet ? 120 : 24));
        animate().alpha(1f).setDuration(200).setInterpolator(Ui.EASE_OUT).start();
        panel.animate().translationY(0).setDuration(320).setInterpolator(Ui.EASE_OUT).start();
    }

    /** What Back does first; true when it was the page's own business. */
    boolean back() { return false; }

    void closed() { }

    void close() {
        if (closing || getParent() == null) return;
        closing = true;
        Ui.hideKeyboard(this);
        ViewGroup content = (ViewGroup) getParent();
        OverPage below = null;
        for (int i = 0; i < content.getChildCount(); i++) {
            View v = content.getChildAt(i);
            if (v instanceof OverPage && v != this && !((OverPage) v).closing) below = (OverPage) v;
        }
        for (int i = 0; i < content.getChildCount(); i++)
            if (below == null || content.getChildAt(i) == below)
                content.getChildAt(i).setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        closed();
        if (!Reveal.motion(a)) {
            content.removeView(this);
            return;
        }
        setClickable(false);
        animate().alpha(0f).setDuration(160).setInterpolator(Ui.EASE_IN).withEndAction(() -> content.removeView(this)).start();
    }

    /** Back: the page on top closes. True when there was one. */
    static boolean closeTop(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return false;
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            View v = content.getChildAt(i);
            if (!(v instanceof OverPage) || ((OverPage) v).closing) continue;
            if (!((OverPage) v).back()) ((OverPage) v).close();
            return true;
        }
        return false;
    }

    static boolean isOpen(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        for (int i = 0; content != null && i < content.getChildCount(); i++)
            if (content.getChildAt(i) instanceof OverPage && !((OverPage) content.getChildAt(i)).closing) return true;
        return false;
    }
}
