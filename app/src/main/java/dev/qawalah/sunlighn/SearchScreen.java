package dev.qawalah.sunlighn;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Search: find a place by name, or type coordinates, and set it as the Subject or as You.
 * One search per press of the search key (the map service asks for that), never while typing.
 */
final class SearchScreen extends FrameLayout {
    interface Host {
        void closeSearch();
        void placePicked(Places.Place place, boolean asYou);
        /** The middle of the map: results near it come first and say how far they are. Null if unknown. */
        double[] searchNear();
        /**
         * 6.19.1 (owner: "the results should be filtered closest to where I stand"): the point already placed that this
         * search is about (where you stand, when it looks for the subject; the subject, when it looks for where you
         * stand), or null. With one, results are looked for round it and put in order of distance from it.
         */
        default double[] searchFrom(boolean asYou) { return null; }
        /** 6.40: the search closes and the map waits for the tap. */
        void tapInstead();
    }

    private static final double FAR_M = 300_000;   // 6.19.1: beyond this from a placed point, folded under Farther away

    private final Ui.Palette p;
    private final Host host;
    private final EditText field;
    private final LinearLayout content, list, head;
    private boolean asYou;
    private final boolean farEnd;     // Line up a street: the point is the street's far end, not a subject (3.25, B-10)
    private int generation;
    private List<Places.Place> lastPlaces;   // the results shown, to show again after a spot is renamed
    private int insetTop, insetBottom;

    SearchScreen(Context c, Ui.Palette p, Host host, boolean asYou) { this(c, p, host, asYou, false); }

    SearchScreen(Context c, Ui.Palette p, Host host, boolean asYou, boolean farEnd) {
        super(c);
        this.p = p;
        this.host = host;
        this.asYou = asYou;
        this.farEnd = farEnd;
        setBackgroundColor(p.bg);
        setClickable(true);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        addView(content, new LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.shape(c, p.panel, p.line, 16, false));
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back to the map").bare();
        back.setOnClickListener(v -> host.closeSearch());
        bar.addView(back);
        field = new EditText(c);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setHint("Name, address or map link");
        field.setHintTextColor(p.muted);
        field.setTextColor(p.text);
        field.setTextSize(16);
        field.setTypeface(Ui.font(c, 500));
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setContentDescription("Search for a place");
        field.setOnEditorActionListener((v, action, e) -> {
            search();
            return true;
        });
        bar.addView(field, new LinearLayout.LayoutParams(0, Ui.dp(c, 52), 1f));
        // 6.42 (the sharing run: "no clear key; Back and reopen was the only way"): as Describe it's
        Ui.IconButton clear = new Ui.IconButton(c, p, Ui.Icon.CLOSE, "Clear the words").bare();
        clear.setVisibility(GONE);
        clear.setOnClickListener(v -> {
            generation++;
            lastPlaces = null;
            field.setText("");
            start();
            field.requestFocus();
            InputMethodManager im = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
        bar.addView(clear);
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int n) { clear.setVisibility(s.length() > 0 ? VISIBLE : GONE); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        Ui.IconButton go = new Ui.IconButton(c, p, Ui.Icon.SEARCH, "Search").bare();
        go.setOnClickListener(v -> search());
        bar.addView(go);
        content.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        head = new LinearLayout(c);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Ui.dp(c, 12);
        content.addView(head, hl);

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        buildHead();
        start();
        applyPadding();
        field.requestFocus();
        field.post(() -> {
            InputMethodManager im = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
    }

    private void applyPadding() {
        int s = Ui.dp(getContext(), 12);
        content.setPadding(s, insetTop + s, s, insetBottom);
    }

    private void buildHead() {
        head.removeAllViews();
        // The search sets the point the step asks for; say which, so nobody has to choose.
        head.addView(Ui.text(getContext(), asYou ? "Where will you stand?"
                : farEnd ? "Which street?" : "What do you want to photograph?", 14, 500, p.muted), new LinearLayout.LayoutParams(-1, -2));
    }

    /**
     * Before anything is typed. 6.40 (audit: an empty step stood between the question and this search, with "Search a place"
     * and "Tap the map" on it): the search opens at once, so the map is its first row; then your own spots (6.20).
     */
    private void start() {
        Context c = getContext();
        list.removeAllViews();
        LinearLayout tap = new LinearLayout(c);
        tap.setGravity(Gravity.CENTER_VERTICAL);
        tap.setMinimumHeight(Ui.dp(c, 56));
        tap.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 14), 0);
        tap.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        android.widget.ImageView ic = new android.widget.ImageView(c);
        ic.setImageDrawable(Ui.icon(c, Ui.Icon.LOCATE, p.accent));
        tap.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(c, 12));
        tap.addView(Ui.text(c, "Tap the map instead", 16, 600, p.text), tl);
        tap.setClickable(true);
        Ui.pressable(tap);
        tap.setContentDescription("Tap the map instead");
        tap.setOnClickListener(v -> host.tapInstead());
        list.addView(tap, rowParams(c));
        addSpots("");
    }

    private void note(String s) {
        list.removeAllViews();
        TextView t = Ui.text(getContext(), s, 15, 400, p.muted);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), 20);
        l.setMarginStart(Ui.dp(getContext(), 4));
        list.addView(t, l);
    }

    void hideKeyboard() {
        InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(), 0);
    }

    private void search() { search(true); }

    private long searchAt;

    /** 6.44 (a blind run: "Searching…" for ten seconds, "no sign it had taken the words"): it counts, as the other waits do. */
    private void searching(int g) {
        if (g != generation || getParent() == null) return;
        long s = (System.currentTimeMillis() - searchAt) / 1000;
        note(s < 2 ? "Searching…" : "Searching three maps… " + s + " s");
        postDelayed(() -> { if (!answered(g)) searching(g); }, 1000);
    }

    private int answeredAt = -1;
    private boolean answered(int g) { return g != generation || answeredAt == g; }

    /** {@code again}: with no answer it asks once more by itself (6.42, a blind run: a dead end that a second press solved). */
    private void search(boolean again) {
        String q = field.getText().toString().trim();
        if (q.length() < 2) {
            note("Type at least two letters.");
            return;
        }
        hideKeyboard();
        final int g = ++generation;
        if (again) searchAt = System.currentTimeMillis();
        searching(g);
        double[] from = host.searchFrom(asYou);
        Places.shapes = farEnd;                    // 6.39: a street comes with its line, so both its ends are known
        Places.search(q, from != null ? from : host.searchNear(), from != null, places -> {
            if (g != generation || getParent() == null) return;
            if (places == null && again && Covers.online(getContext())) {
                postDelayed(() -> { if (g == generation && getParent() != null) search(false); }, 1200);
                return;
            }
            answeredAt = g;
            if (farEnd && places != null) Places.streetsFirst(places, q);
            show(places);
        });
    }

    /** 5.0: Home's question, searched at once (the person picks the right one of the results). */
    void ask(String words) {
        field.setText(words);
        field.setSelection(words.length());
        search();
    }

    private LinearLayout.LayoutParams rowParams(Context c) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(c, 8);
        return l;
    }

    private View row(Context c, Places.Place pl, double[] near) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        row.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        row.addView(Ui.text(c, pl.name, 16, 700, p.text));
        // How far from the map: seven places called "London Eye" are told apart at a glance (Ali, 2026-11-15);
        // 5.11: what the map calls it ("Mall", "Tower") and the district, short
        StringBuilder d = new StringBuilder();
        // 5.22 (review: "4939 km away" on every row of a search far from the map said nothing): only when near
        double far = near == null ? Double.MAX_VALUE : Astro.distance(near[0], near[1], pl.lat, pl.lon);
        if (near != null && !pl.detail.equals("Coordinates") && far < 300_000)
            d.append(Fmt.distance(far)).append(" away");
        String type = pl.type == null || pl.type.equals("yes") ? "" : pl.type.replace('_', ' ');
        if (!type.isEmpty()) d.append(d.length() > 0 ? " · " : "").append(Character.toUpperCase(type.charAt(0))).append(type.substring(1));
        if (!pl.detail.isEmpty() && !pl.detail.equals("Coordinates")) d.append(d.length() > 0 ? " · " : "").append(pl.detail);
        if (d.length() > 0) {
            TextView t = Ui.text(c, d.toString(), 13, 400, p.muted);
            t.setMaxLines(2);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = Ui.dp(c, 3);
            row.addView(t, dl);
        }
        row.setClickable(true);
        Ui.pressable(row);
        // 6.14 (Ali: five rows read "Tower Bridge, set as Subject" alike): the row says where it is too
        String where = Places.heading(pl);
        row.setContentDescription(pl.name + (d.length() > 0 ? ", " + d : "") + (where.isEmpty() ? "" : ", " + where)
                + (asYou ? ", set as You" : farEnd && Places.isStreet(pl) ? ", choose this street" : farEnd ? ", set as Far end" : ", set as Subject"));
        row.setOnClickListener(v -> host.placePicked(pl, asYou));
        return row;
    }

    /**
     * 6.20 (owner: "allow me to save a spot, with a label"): your spots whose name holds the words, under "Your spots";
     * a tap sets the point, a press and hold renames or removes it.
     */
    private void addSpots(String words) {
        Context c = getContext();
        List<MySpots.Spot> spots = MySpots.matching(c, words);
        if (spots.isEmpty()) return;
        TextView h = Ui.text(c, "Your spots", 13, 700, p.muted);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Ui.dp(c, list.getChildCount() == 0 ? 12 : 22);
        hl.setMarginStart(Ui.dp(c, 4));
        list.addView(h, hl);
        double[] near = host.searchFrom(asYou);
        if (near == null) near = host.searchNear();
        for (MySpots.Spot sp : spots) {
            Places.Place pl = new Places.Place(sp.name, "Your spot", sp.lat, sp.lon);
            View r = row(c, pl, near);
            r.setOnLongClickListener(v -> {
                spotMenu(sp);
                return true;
            });
            list.addView(r, rowParams(c));
        }
    }

    private void spotMenu(MySpots.Spot sp) {
        Context c = getContext();
        int theme = p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT;
        new android.app.AlertDialog.Builder(c, theme)
                .setTitle(sp.name)
                .setItems(new String[]{"Rename", "Remove"}, (d, w) -> {
                    if (w == 0) MySpots.ask(c, p, sp.name, name -> {
                        MySpots.rename(c, sp, name);
                        refreshSpots();
                    });
                    else {
                        MySpots.remove(c, sp);
                        refreshSpots();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void refreshSpots() {
        if (lastPlaces != null) show(lastPlaces);
        else start();
    }

    /** For tests: the results for these words. */
    void showFor(String words, List<Places.Place> places) {
        field.setText(words);
        show(places);
    }

    /** For tests and for the host: the results as they came. */
    void show(List<Places.Place> places) {
        Context c = getContext();
        lastPlaces = places;
        if (places == null) {
            note("No answer from the map search. Check the connection and search again, "
                    + "or type coordinates like 51.5007, -0.1246.");
            return;
        }
        if (places.isEmpty()) {
            note("Nothing found. Try fewer words, the name in the local language, or paste its Google Maps link.");
            addSpots(field.getText().toString());
            return;
        }
        list.removeAllViews();
        // 5.11 (owner): grouped by city and country, the city named in the words first
        String q = field.getText().toString();
        addSpots(q);   // 6.20: your own spots with those words come first
        double[] from = host.searchFrom(asYou);
        boolean local = from != null;
        double[] near = local ? from : host.searchNear();
        java.util.Map<String, List<Places.Place>> groups = Places.grouped(places, q, near, local);
        // 6.19.1: round a placed point, the places within 300 km of it; the rest folded under one key
        List<View> farther = new java.util.ArrayList<>();
        boolean anyNear = false;
        if (local) for (List<Places.Place> l : groups.values())
            if (Astro.distance(near[0], near[1], l.get(0).lat, l.get(0).lon) < FAR_M) anyNear = true;
        if (local) {
            TextView t = Ui.text(c, anyNear ? (asYou ? "Nearest to your subject first." : "Nearest to where you stand first.")
                    : (asYou ? "Nothing with that name near your subject: the nearest places found."
                    : "Nothing with that name near where you stand: the nearest places found."), 13, 500, p.muted);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.dp(c, 8);
            tl.setMarginStart(Ui.dp(c, 4));
            list.addView(t, tl);
        }
        for (java.util.Map.Entry<String, List<Places.Place>> g : groups.entrySet()) {
            Places.Place first = g.getValue().get(0);
            boolean fold = local && anyNear && Astro.distance(near[0], near[1], first.lat, first.lon) >= FAR_M;
            TextView h = Ui.text(c, g.getKey(), 13, 700, p.muted);
            if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
            hl.topMargin = Ui.dp(c, list.getChildCount() == 0 ? 12 : 22);
            hl.setMarginStart(Ui.dp(c, 4));
            h.setLayoutParams(hl);
            if (fold) farther.add(h); else list.addView(h);
            for (Places.Place pl : g.getValue()) {
                View r = row(c, pl, near);
                r.setLayoutParams(rowParams(c));
                if (fold) farther.add(r); else list.addView(r);
            }
        }
        if (!farther.isEmpty()) {
            int n = 0;
            for (View v : farther) if (!(v instanceof TextView)) n++;
            TextView more = Ui.text(c, "Farther away · " + n + (n == 1 ? " place" : " places") + "  ▾", 14, 600, p.accent);
            more.setPadding(Ui.dp(c, 4), Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 14));
            more.setMinHeight(Ui.dp(c, 48));
            more.setOnClickListener(v -> {
                int at = list.indexOfChild(more);
                list.removeView(more);
                for (View f : farther) list.addView(f, at++);
            });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2);
            ml.topMargin = Ui.dp(c, 16);
            list.addView(more, ml);
        }
        TextView credit = Ui.text(c, "Search by OpenStreetMap (Nominatim, Photon by komoot)", 11.5f, 400, p.muted);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(c, 14);
        cl.bottomMargin = Ui.dp(c, 20);
        cl.setMarginStart(Ui.dp(c, 4));
        list.addView(credit, cl);
    }
}
