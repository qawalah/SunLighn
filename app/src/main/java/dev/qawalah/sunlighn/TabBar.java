package dev.qawalah.sunlighn;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The tabs at the foot of the top-level screens (4.1, owner: "5 tabs in the main screen"): Plan (Home and its three
 * tools), Now, Saved, People, Settings. Each an icon with its name under it; the one shown has a short line over its
 * icon in the accent (the underline of Home's Sun / Moon) and its name in bold. Hidden inside a tool's steps, the
 * viewfinder, search and the guides, so the map, the sheet and Back work as before.
 */
final class TabBar extends LinearLayout {
    // 4.8 (owner: "make Plan the middle tab, the main one"): Saved and Plan trade places
    static final int SAVED = 0, NOW = 1, PLAN = 2, PEOPLE = 3, SETTINGS = 4;
    static final int HEIGHT_DP = 64;
    private static final String[] NAMES = {"Saved", "Now", "Plan", "People", "Settings"};
    // Now's description is longer than its name: the Now screen has a key of its own called "Now" (back to the time now)
    private static final String[] SAYS = {"Saved", "Now, the light where you are", "Plan", "People", "Settings"};
    private static final Ui.Icon[] ICONS = {Ui.Icon.SAVED, Ui.Icon.NOW, Ui.Icon.PLAN, Ui.Icon.PEOPLE, Ui.Icon.SETTINGS};

    interface Listener { void onTab(int tab); }

    private final Ui.Palette p;
    private final Listener listener;
    private final LinearLayout row;
    private int selected = -1;
    private int insetBottom;

    TabBar(Context c, Ui.Palette p, Listener listener) {
        super(c);
        this.p = p;
        this.listener = listener;
        setOrientation(VERTICAL);
        setClickable(true);                        // taps between the keys never reach the screen under it
        setElevation(Ui.dp(c, 6));
        View rule = new View(c);
        rule.setTag("rule");
        addView(rule, new LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
        row = new LinearLayout(c);
        row.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
        addView(row, new LayoutParams(-1, Ui.dp(c, HEIGHT_DP - 1)));
        build();
    }

    void setInsetBottom(int bottom) {
        if (bottom == insetBottom) return;
        insetBottom = bottom;
        setPadding(0, 0, 0, bottom);
    }

    /** The tab shown; rebuilt each time so a new accent (Sun / Moon) is read, never kept. */
    void select(int tab) {
        selected = tab;
        build();
    }

    int selected() { return selected; }

    private void build() {
        Context c = getContext();
        setBackgroundColor(p.design == Ui.APPLIANCE ? p.panel : p.bg);
        findViewWithTag("rule").setBackgroundColor(p.line);
        row.removeAllViews();
        for (int i = 0; i < NAMES.length; i++) row.addView(key(c, i), new LayoutParams(0, -1, 1f));
    }

    private View key(Context c, int i) {
        boolean on = i == selected;
        LinearLayout k = new LinearLayout(c);
        k.setOrientation(VERTICAL);
        k.setGravity(Gravity.CENTER_HORIZONTAL);
        View line = new View(c);
        line.setBackground(Ui.shape(c, on ? p.accent : 0, 0, 2, false));
        LayoutParams ll = new LayoutParams(Ui.dp(c, 28), Ui.dp(c, 3));
        ll.bottomMargin = Ui.dp(c, 8);
        k.addView(line, ll);
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, ICONS[i], on ? p.accent : p.muted));
        k.addView(ic, new LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
        TextView t = Ui.text(c, NAMES[i], 12, on ? 700 : 500, on ? p.text : p.muted);
        t.setSingleLine(true);
        LayoutParams tl = new LayoutParams(-2, -2);
        tl.topMargin = Ui.dp(c, 3);
        k.addView(t, tl);
        k.setContentDescription(SAYS[i]);
        k.setSelected(on);
        k.setClickable(true);
        Ui.pressable(k);
        final int tab = i;
        k.setOnClickListener(v -> listener.onTab(tab));
        return k;
    }
}
