package dev.qawalah.sunlighn;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * The list a dropdown opens: a short sheet from the bottom, one row per choice, a tick on the current one.
 * A tap picks and closes; a tap outside or Back closes with nothing changed.
 */
final class PickSheet extends FrameLayout {
    private PickSheet(Context c) { super(c); }

    static PickSheet open(Activity a, Ui.Palette p, String title, String[] options, int[] swatches, int selected,
                          IntConsumer onPick) {
        return open(a, p, title, options, swatches, null, null, selected, onPick);
    }

    /** 4.28.1 (owner, Now's Sun / Moon / Both list: "put icons"): each choice with its icon, in its own colour. */
    static PickSheet open(Activity a, Ui.Palette p, String title, String[] options, int[] swatches, Ui.Icon[] icons, int[] iconColors,
                          int selected, IntConsumer onPick) {
        return open(a, p, title, options, null, swatches, icons, iconColors, selected, onPick);
    }

    /** 6.16.2 (owner, the tours' list: "not easy to read, make it clearly separated"): with lines under the names, each
     *  choice is a card of its own: its icon, its name in bold on one line, its line in grey under it, a chevron. */
    static PickSheet open(Activity a, Ui.Palette p, String title, String[] options, String[] lines, int[] swatches,
                          Ui.Icon[] icons, int[] iconColors, int selected, IntConsumer onPick) {
        PickSheet s = new PickSheet(a);
        s.setTag("pick-sheet");
        s.setBackgroundColor(0x99000000);
        s.setClickable(true);
        s.setOnClickListener(v -> s.close());
        Context c = a;
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.shape(c, p.panel, p.line, 22, true));
        panel.setClickable(true);
        int pad = Ui.dp(c, 16);
        int bottom = 0;
        View content = a.findViewById(android.R.id.content);
        if (content != null && content.getRootWindowInsets() != null) {
            bottom = content.getRootWindowInsets().getSystemWindowInsetBottom();
        }
        panel.setPadding(pad, pad, pad, pad + bottom);
        panel.addView(Ui.text(c, title, 17, 700, p.text));
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            if (lines != null) {
                LinearLayout card = new LinearLayout(c);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setMinimumHeight(Ui.dp(c, 72));
                card.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
                card.setBackground(Ui.shape(c, p.bg, p.line, 16, false));
                card.setClickable(true);
                Ui.pressable(card);
                card.setContentDescription(options[i] + " · " + lines[i]);
                if (icons != null && icons[i] != null) {
                    ImageView ic = new ImageView(c);
                    ic.setImageDrawable(Ui.icon(c, icons[i], iconColors != null ? iconColors[i] : p.text));
                    LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28));
                    il.setMarginEnd(Ui.dp(c, 14));
                    card.addView(ic, il);
                }
                LinearLayout words = new LinearLayout(c);
                words.setOrientation(LinearLayout.VERTICAL);
                TextView name = Ui.text(c, options[i], 16.5f, 700, p.text);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                words.addView(name);
                TextView sub = Ui.text(c, lines[i], 14, 400, p.muted);
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
                sl.topMargin = Ui.dp(c, 2);
                words.addView(sub, sl);
                card.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
                ImageView chev = new ImageView(c);
                chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20));
                cl.setMarginStart(Ui.dp(c, 8));
                card.addView(chev, cl);
                card.setOnClickListener(v -> {
                    s.close();
                    onPick.accept(idx);
                });
                LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2);
                kl.topMargin = Ui.dp(c, i == 0 ? 14 : 10);
                panel.addView(card, kl);
                continue;
            }
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(c, 48));
            row.setClickable(true);
            Ui.pressable(row);
            row.setContentDescription(options[i] + (i == selected ? ", chosen" : ""));
            if (swatches != null) {
                View dot = new View(c);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(swatches[i]);
                dot.setBackground(g);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18));
                dl.setMarginEnd(Ui.dp(c, 12));
                row.addView(dot, dl);
            }
            if (icons != null && icons[i] != null) {
                ImageView ic = new ImageView(c);
                ic.setImageDrawable(Ui.icon(c, icons[i], iconColors != null ? iconColors[i] : p.text));
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24));
                il.setMarginEnd(Ui.dp(c, 14));
                row.addView(ic, il);
            }
            row.addView(Ui.text(c, options[i], 15.5f, i == selected ? 700 : 500, p.text),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            if (i == selected) {
                ImageView tick = new ImageView(c);
                android.graphics.drawable.Drawable d = c.getDrawable(R.drawable.ic_check).mutate();
                d.setTint(p.accent);
                tick.setImageDrawable(d);
                row.addView(tick, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            }
            row.setOnClickListener(v -> {
                s.close();
                if (idx != selected) onPick.accept(idx);
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = Ui.dp(c, i == 0 ? 8 : 0);
            panel.addView(row, rl);
        }
        // 5.1: a long list scrolls (on a phone on its side there is little height), and on a wide screen the list is no
        // wider than a card, at the foot of the screen in the middle
        android.widget.ScrollView sc = new android.widget.ScrollView(c);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(panel, new android.widget.ScrollView.LayoutParams(-1, -2));
        boolean wide = Ui.wide(c);
        LayoutParams pl = new LayoutParams(wide ? Ui.dp(c, 480) : -1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        if (wide) pl.topMargin = Ui.dp(c, 24);
        s.addView(sc, pl);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(s, new LayoutParams(-1, -1));
        return s;
    }

    private Runnable closed;

    /** 6.41: run once the list is gone, whatever closed it (before the choice is acted on). */
    PickSheet onClosed(Runnable r) {
        closed = r;
        return this;
    }

    void close() {
        if (getParent() == null) return;
        ((ViewGroup) getParent()).removeView(this);
        if (closed != null) closed.run();
    }

    /** Closes the list on top, if one is open. True if it closed one (Back stops there). */
    static boolean closeTop(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return false;
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            View v = content.getChildAt(i);
            if (v instanceof PickSheet) {
                ((PickSheet) v).close();
                return true;
            }
        }
        return false;
    }

    static boolean isOpen(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return false;
        for (int i = 0; i < content.getChildCount(); i++) if (content.getChildAt(i) instanceof PickSheet) return true;
        return false;
    }
}
