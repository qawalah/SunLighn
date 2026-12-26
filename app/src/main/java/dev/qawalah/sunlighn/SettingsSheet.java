package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Settings, a page of its own (4.9, owner: "the settings should be a full page, and need cleanup: group as cards, move most
 * of the descriptions to a ? info bubble"; was a sheet over the map since 2.0). Cards: Account, Look, Map, Claude, People,
 * Guides and tours (6.41: Buildings and Weather are rows of Map). Each setting is its name and its control, and a ? where the name does not say it. Back or Close: Home.
 */
final class SettingsSheet extends FrameLayout {
    interface Listener {
        void onTheme(int theme);
        void onDesign(int design);
        void onAccent(int accent);
        void onMapLook();
        void onHelp();
        /** A tool's or the viewfinder's guide again (3.20). */
        void onGuide(Tutorial.Kind kind);
        void onTour(int which);              // 6.11: the first-shot tours
        void onClose();
    }

    private final Ui.Palette p;
    private final Listener listener;
    private final String[] mapStyles;
    private int mapStyle;
    private final LinearLayout content;
    private final android.widget.ScrollView scroll;
    private int insetTop, insetBottom;
    /** The card being filled. */
    private LinearLayout card;
    /**
     * 5.1.4 (owner: "do the not done"): on a tablet on its side the cards stand in two columns, the look and the map on
     * the left, Claude, sharing and the guides on the right, so the page is not one narrow strip in a wide window.
     */
    private boolean two;
    /** The column the next card goes into (the page itself, with one column). */
    private LinearLayout target;
    /** Two columns from this much room beside the rail. */
    static final int TWO_COLUMNS_DP = 640;
    /** The widest the page grows with two columns. */
    static final int TWO_MAX_DP = 1040;

    SettingsSheet(Context c, Ui.Palette p, String[] mapStyles, int mapStyle, Listener listener) {
        super(c);
        this.p = p;
        this.listener = listener;
        this.mapStyles = mapStyles;
        this.mapStyle = mapStyle;
        setBackgroundColor(p.bg);
        setClickable(true);                         // the screen underneath must not get taps
        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll = new android.widget.ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        addView(scroll, new LayoutParams(-1, -1));
        insetTop = statusBar(c);
        applyPadding();
        build();
    }

    private static int statusBar(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : Ui.dp(c, 24);
    }

    void setInsets(int bottom) {
        insetBottom = bottom;
        applyPadding();
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
        Ui.statusScrim(this, p, top);             // 6.30: nothing scrolls under the status bar
    }

    private void applyPadding() {
        int d = Ui.dp(getContext(), 16);
        content.setPadding(d, insetTop + Ui.dp(getContext(), 12), d, insetBottom + Ui.dp(getContext(), 24));
    }

    void setMapStyle(int style) {
        mapStyle = style;
        build();
    }

    void setMapColours(int k) { build(); }

    // ---- the page's parts ----

    /** A card: its title, then its settings. */
    private void card(String title) {
        Context c = getContext();
        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 16));
        card.setBackground(Ui.shape(c, p.panel, p.line, 18, false));
        // 5.22 (review: "LOOK" in spaced capitals was an eyebrow): the card's name in sentence case beside its icon,
        // as People's headings
        LinearLayout head = new LinearLayout(c);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.widget.ImageView ic = new android.widget.ImageView(c);
        ic.setImageDrawable(Ui.icon(c, iconFor(title), p.muted));
        head.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        TextView t = Ui.text(c, title, 17, 700, p.text);
        t.setAccessibilityHeading(true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(Ui.dp(c, 10));
        head.addView(t, tl);
        card.addView(head);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(c, 12);
        (target != null ? target : content).addView(card, l);
    }

    private static Ui.Icon iconFor(String title) {
        switch (title) {
            case "Look": return Ui.Icon.SUN;
            case "Map": return Ui.Icon.LAYERS;
            case "Claude": return Ui.Icon.TOOL_PLAN;
            case "Account": return Ui.Icon.PEOPLE;
            case "People": return Ui.Icon.GLOBE;
            default: return Ui.Icon.HELP;          // Guides
        }
    }

    /** Two columns of cards or one; the page is built again when it changes. */
    void setTwoColumns(boolean on) {
        if (two == on) return;
        two = on;
        build();
    }

    boolean twoColumns() { return two; }

    /** With two columns: the next cards go into the right one. */
    private void nextColumn() {
        if (!two || target == null) return;
        LinearLayout cols = (LinearLayout) target.getParent();
        target = (LinearLayout) cols.getChildAt(1);
        addAccount(getContext());                  // 6.40: the account leads its column, beside Look
    }

    /**
     * 5.1.1 (owner: "a lot of bad alignments for the info bubble, even in portrait"): every setting has one shape. Its
     * name on a line, the ? right after the name (never in a column of its own beside a control, where it met the
     * control's edge), then the control across the whole card. 6.40: a ? only where the name does not say it.
     */
    private void named(String name, String info, android.view.View control) {
        Context c = getContext();
        // 6.40: a name with a ? is 48 dp tall already, so it takes no room of its own; without one, 6 dp to the control
        card.addView(nameLine(name, info), full(info == null ? 12 : 2));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = info == null ? Ui.dp(c, 6) : -Ui.dp(c, 6);
        card.addView(control, cl);
    }

    /** A name with its ? just after it. */
    private LinearLayout nameLine(String name, String info) {
        Context c = getContext();
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.text(c, name, 15, 600, p.text));
        if (info != null) {
            android.view.View q = infoKey(name, info);
            r.addView(q);
        }
        return r;
    }

    /** The ? key: what the setting does, in a bubble beside it. */
    private android.view.View infoKey(String name, String info) {
        Ui.IconButton q = new Ui.IconButton(getContext(), p, Ui.Icon.HELP, "What " + name + " does").small();
        q.setOnClickListener(v -> Ui.bubble(v, p, info));
        return q;
    }

    private void build() {
        Context c = getContext();
        content.removeAllViews();

        content.addView(Ui.pageTitle(c, p, "Settings"));   // 4.13: a tab's page has its title only, as Saved and People
        target = null;
        if (two) {
            LinearLayout cols = new LinearLayout(c);
            for (int i = 0; i < 2; i++) {
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
                if (i == 1) l.setMarginStart(Ui.dp(c, 16));
                cols.addView(col, l);
            }
            content.addView(cols, new LinearLayout.LayoutParams(-1, -2));
            target = (LinearLayout) cols.getChildAt(0);
        }

        if (!two) addAccount(c);
        // ---- Look ----
        card("Look");
        // 4.13: two designs left, so an either/or switch (the Controls table), not a dropdown
        named("Design", "How the whole app looks. Pocket map: a printed city map. Readout: a handheld navigator. Almanac: a quiet grey page.",
                Ui.segmented(c, p, Ui.DESIGN_CHOICES, Ui.designIndex(Ui.design(c)), i -> listener.onDesign(Ui.DESIGN_VALUES[i])));
        int theme = Ui.theme(c);
        named("Theme", null, Ui.unlabelled(Ui.dropdown(c, p, "Theme", new String[]{"System", "Light", "Dark"}, theme, listener::onTheme)));
        boolean moon = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("moon", false);
        String[] names = new String[Ui.ACCENT_NAMES.length + 1];
        int[] colours = new int[names.length];
        names[0] = "Sun and moon";
        colours[0] = Ui.accentColor(Ui.resolveAccent(Ui.ACCENT_FOLLOW, moon), p.night);
        for (int i = 0; i < Ui.ACCENT_NAMES.length; i++) {
            names[i + 1] = Ui.ACCENT_NAMES[i];
            colours[i + 1] = Ui.accentColor(i, p.night);
        }
        named("Accent", null, Ui.unlabelled(Ui.dropdown(c, p, "Accent", names, colours, Ui.accentIndex(c) + 1, i -> listener.onAccent(i - 1))));
        named("Viewfinder", null, Ui.unlabelled(Ui.dropdown(c, p, "Viewfinder", Ui.VIEWFINDER_NAMES, Ui.viewfinder(c), i -> {
            c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putInt("viewfinder", i).apply();
            build();
        })));
        // 5.1 (owner: "a landscape mode"): the screen turns with the phone, or stays upright
        boolean upright = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("portrait_only", false);
        named("Turn with the phone", null,
                Ui.segmented(c, p, new String[]{"On", "Off"}, upright ? 1 : 0, i -> {
                    c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putBoolean("portrait_only", i == 1).apply();
                    if (c instanceof MainActivity) ((MainActivity) c).applyTurning();
                }));

        // ---- Map ----
        card("Map");
        int mapColours = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getInt("map_colours", 0);
        // 6.41: one row for both, which opens the thumbnails the map's layers key opens
        LinearLayout look = Ui.dropdown(c, p, "Map look", new String[]{mapStyles[mapStyle] + ", " + MainActivity.MAP_COLOURS[mapColours]}, 0, i -> {});
        look.setOnClickListener(v -> listener.onMapLook());
        named("Map look", null, Ui.unlabelled(look));
        if (GeoMap.canRun(c) && GeoMap.libreAllowed) {
            named("3D map", "On: tilt the map with two fingers or the 3D key, and the buildings stand up. Off: a flat map. "
                    + "Changing it restarts the screen.", Ui.segmented(c, p, new String[]{"On", "Off"},
                    GeoMap.wanted(c) ? 0 : 1, i -> {
                        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putBoolean("map3d", i == 0).apply();
                        if (c instanceof android.app.Activity) ((android.app.Activity) c).recreate();
                    }));
        }
        named("Shadows", "On: hills and mountains shade the map at the time shown. Your subject and the buildings cast shadows "
                + "in the viewfinder and on the tilted 3D map (buildings only while Count buildings is on). "
                + "Terrain data: " + Terrain.CREDIT, Ui.segmented(c, p,
                new String[]{"On", "Off"}, Shadows.on(c) ? 0 : 1, i -> {
                    Shadows.set(c, i == 0);
                    build();
                }));

        // 6.41: Buildings and Weather were cards of one switch each
        named("Count buildings", "On: the app leaves out times when a building hides the sun or moon, and spots where one hides your "
                + "subject. The viewfinder draws the buildings. If a height is not on the map, about three floors is guessed. "
                + "Data: OpenFreeMap, © OpenMapTiles, © OpenStreetMap contributors.", Ui.segmented(c, p, new String[]{"On", "Off"},
                c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("buildings", true) ? 0 : 1, i -> {
                    Buildings.set(c, i == 0);
                    build();
                }));
        named("Weather on planned shots", "On: each planned shot shows the forecast for its hour: clouds, rain and temperature. Green helps "
                + "the shot, red may spoil it. Up to 16 days ahead. Data: Open-Meteo.", Ui.segmented(c, p, new String[]{"On", "Off"},
                Weather.on(c) ? 0 : 1, i -> {
                    Weather.set(c, i == 0);
                    build();
                }));

        addCovers(c);
        addPeople(c);
        addGuides(c);
    }

    /**
     * City covers (3.30; Claude only since 3.31, owner: "api only for now"): a banner over each city in Saved, drawn
     * from Claude's design. Uses the owner's own Anthropic API key, kept on this phone; each new city spends a little
     * of its credit, and a cover is made once and kept.
     */
    private void addCovers(Context c) {
        nextColumn();
        card("Claude");
        boolean has = !Covers.ownKey(c).isEmpty();
        TextView key = Ui.button(c, p, has ? "Change the key" : "Enter the key", false);
        key.setContentDescription(has ? "Change the Anthropic key" : "Enter the Anthropic key");
        key.setOnClickListener(v -> Covers.askOwnKey(c, p, this::build));
        named("Your own key (optional)", "Claude is the AI behind the Trip planner, Describe it and City covers. Without a "
                + "key you can use it a limited number of times a day. With your own Anthropic API key there is no such limit, and "
                + "Anthropic charges you for each use. The key stays on this phone and is sent only to Anthropic.", key);
        if (has) {
            TextView clear = Ui.button(c, p, "Remove the key", false);
            clear.setOnClickListener(v -> {
                Covers.setKey(c, Covers.CLAUDE, "");      // 6.41: covers stay as they are, drawn through the server
                build();
            });
            card.addView(clear, full(10));
        }
        boolean claude = Covers.source(c) == Covers.CLAUDE;
        named("City covers", "On: each city in Saved gets a cover with its skyline, drawn by Claude. "
                + "Each one is made once and kept on this phone.", Ui.segmented(c, p, Covers.NAMES, claude ? 0 : 1, i -> {
            Covers.setSource(c, i == 0 ? Covers.CLAUDE : Covers.OFF);
            build();
        }));
        if (Covers.lastError != null) card.addView(Ui.note(c, p, Ui.Icon.WARNING, Covers.lastError), full(8));
    }

    /**
     * Your account (server 0.1, owner: "for the time being also allow offline use"): optional, and the app is whole without
     * it. 6.40 (a blind run scrolled past five cards for it, under "Sharing online"): a card of its own, the first.
     */
    private void addAccount(Context c) {
        card("Account");
        LinearLayout who = new LinearLayout(c);
        who.setGravity(Gravity.CENTER_VERTICAL);
        who.addView(Ui.text(c, Social.signedIn(c) ? "Signed in as " + Social.name(c) : "No account on this phone", 15, 600, p.text),
                new LinearLayout.LayoutParams(-2, -2, 0f));     // 5.1.1: the ? right after the words, as every setting
        who.addView(infoKey("Account", "Optional: you can plan and save without one. With an account you can publish "
                + "guides, and your saved shots and trips are on every phone you sign in on (not the photos or reminders). An email is "
                + "optional too: it is only to reset a forgotten password."));
        card.addView(who, full(10));
        if (Social.signedIn(c)) {
            TextView mail = Ui.button(c, p, Social.email(c).isEmpty() ? "Add an email to reset your password" : "Email: " + Social.email(c), false);
            mail.setContentDescription(Social.email(c).isEmpty() ? "Add an email" : "Change the email");
            mail.setOnClickListener(v -> askEmail(c));
            card.addView(mail, full(8));
            TextView out = Ui.button(c, p, "Sign out on this phone", false);
            out.setOnClickListener(v -> {
                Social.signOut(c);
                build();
            });
            card.addView(out, full(8));
            TextView del = Ui.button(c, p, "Delete my account and guides", false);
            del.setOnClickListener(v -> confirm(c, "Delete your account?", "This deletes your account, your guides, photos and comments, "
                    + "and the shots and trips kept online. Your shots on this phone stay. You cannot undo it.", "Delete", () -> Social.deleteAccount(c, (err, x) -> onMain(() -> {
                if (err != null) android.widget.Toast.makeText(c, err, android.widget.Toast.LENGTH_LONG).show();
                build();
            }))));
            card.addView(del, full(8));
        } else {
            TextView make = Ui.button(c, p, "Make an account", true);
            make.setOnClickListener(v -> AccountSheet.open((android.app.Activity) c, p, "Make an account", false, this::build));
            card.addView(make, full(10));
            TextView back = Ui.button(c, p, "I have an account", false);
            back.setOnClickListener(v -> AccountSheet.open((android.app.Activity) c, p, "Sign in", true, this::build));
            card.addView(back, full(8));
        }
        if (Social.lastError != null) card.addView(Ui.note(c, p, Ui.Icon.WARNING, Social.lastError), full(8));
    }

    /** People: where its pages are, and the quiet notifications, each with its own switch. */
    private void addPeople(Context c) {
        card("People");
        // 6.31 (owner, of critique S-7: "do the alternative for me to see it"): People's own pages at the top (a title row
        // with search, the bell and your picture; Friends inside your profile) or at the foot (5.25's Feed, Friends, Me)
        boolean top = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("people_top", true);
        named("People's pages", "At the top: your picture opens your profile, with your friends in it. "
                + "At the foot: Feed, Friends and Me have a bar of their own.",
                Ui.segmented(c, p, new String[]{"At the top", "At the foot"}, top ? 0 : 1, i ->
                        c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putBoolean("people_top", i == 0).apply()));
        // 6.40: the quiet notifications, each with its own switch
        android.content.SharedPreferences sp = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        named("Ask how it came out", "On: two hours after a shot with a reminder, or in a trip, a quiet notification asks for "
                + "the photo you took. At most one a day.", Ui.segmented(c, p, new String[]{"On", "Off"}, AfterShoot.on(c) ? 0 : 1, i -> {
            sp.edit().putBoolean("after_on", i == 0).apply();
            Notes.planLater(c);
        }));
        named("Light at guides you saved", "On: a notification the evening before the light is right again at a guide you saved, "
                + "if it is within 150 km of you or on one of your trips. At most once a week.", Ui.segmented(c, p, new String[]{"On", "Off"}, LightBack.on(c) ? 0 : 1, i -> {
            sp.edit().putBoolean("light_on", i == 0).apply();
            Notes.planLater(c);
        }));
        if (Social.signedIn(c)) named("Tell me about likes and comments", "On: one quiet notification with what is new in People, at "
                + "most twice a day.", Ui.segmented(c, p, new String[]{"On", "Off"}, PeopleCheck.on(c) ? 0 : 1, i -> {
            if (c instanceof MainActivity) ((MainActivity) c).peopleNotes(i == 0);
        }));
        // 6.41: a line of words, not a key as big as the switches over it: hardly anyone needs it
        TextView srv = Ui.text(c, "Server: " + Social.base(c).replace("https://", ""), 13, 400, p.muted);
        srv.setGravity(Gravity.CENTER_VERTICAL);
        srv.setMinHeight(Ui.dp(c, 48));
        srv.setClickable(true);
        Ui.pressable(srv);
        Ui.asButton(srv);
        srv.setContentDescription("Change the server address");
        srv.setOnClickListener(v -> {
            android.widget.EditText f = new android.widget.EditText(c);
            Ui.ink(f, p);
            f.setSingleLine(true);
            f.setText(Social.base(c));
            android.widget.FrameLayout w = new android.widget.FrameLayout(c);
            w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
            w.addView(f);
            dialog(c).setTitle("Server address").setView(w)
                    .setPositiveButton("Save", (d, i) -> {
                        Social.setBase(c, f.getText().toString());
                        build();
                    }).setNegativeButton("Cancel", null)
                    // 5.29 (phone audit of 5.26, 12): Back closed it in silence; a changed address left unsaved says so
                    .setOnCancelListener(d -> {
                        if (!f.getText().toString().trim().equals(Social.base(c)))
                            android.widget.Toast.makeText(c, "The server address was not changed.", android.widget.Toast.LENGTH_SHORT).show();
                    }).show();
        });
        card.addView(srv, full(8));
    }

    private android.app.AlertDialog.Builder dialog(Context c) {
        return new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT);
    }

    private void confirm(Context c, String title, String message, String yes, Runnable go) {
        dialog(c).setTitle(title).setMessage(message).setPositiveButton(yes, (d, i) -> go.run()).setNegativeButton("Keep it", null).show();
    }

    private void onMain(Runnable r) { new android.os.Handler(android.os.Looper.getMainLooper()).post(r); }

    /** 5.6: the email on the account, so a forgotten password can be reset by mail. */
    private void askEmail(Context c) {
        android.widget.EditText f = new android.widget.EditText(c);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        f.setText(Social.email(c));
        f.setHint("you@example.com");
        android.widget.FrameLayout w = new android.widget.FrameLayout(c);
        w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
        w.addView(f);
        dialog(c).setTitle("Your email").setMessage("Used only to email you a code if you forget your password.").setView(w)
                .setPositiveButton("Save", (d, i) -> Social.setEmail(c, f.getText().toString(), (err, x) -> onMain(() -> {
                    if (err != null) android.widget.Toast.makeText(c, err, android.widget.Toast.LENGTH_LONG).show();
                    build();
                }))).setNegativeButton("Cancel", null).show();
    }

    private static android.app.AlertDialog.Builder dialog(Context c, Ui.Palette p) {
        return new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT);
    }

    private static void main(Runnable r) { new android.os.Handler(android.os.Looper.getMainLooper()).post(r); }

    /** 5.6: Forgot password: the email, then the mailed code with a new password. */
    static void forgotPassword(Context c, Ui.Palette p, Runnable after) {
        android.widget.EditText f = new android.widget.EditText(c);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        f.setHint("The email on your account");
        android.widget.FrameLayout w = new android.widget.FrameLayout(c);
        w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
        w.addView(f);
        dialog(c, p).setTitle("Forgot your password?").setMessage("We email you a code. It works for 30 minutes.").setView(w)
                .setPositiveButton("Send the code", (d, i) -> {
                    String email = f.getText().toString().trim();
                    Social.forgot(c, email, (err, x) -> main(() -> {
                        if (err != null) android.widget.Toast.makeText(c, err, android.widget.Toast.LENGTH_LONG).show();
                        else askReset(c, p, email, after);
                    }));
                }).setNegativeButton("Cancel", null).show();
    }

    private static void askReset(Context c, Ui.Palette p, String email, Runnable after) {
        LinearLayout w = new LinearLayout(c);
        w.setOrientation(LinearLayout.VERTICAL);
        w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
        android.widget.EditText code = new android.widget.EditText(c);
        Ui.ink(code, p);
        code.setSingleLine(true);
        code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        code.setHint("The six-digit code");
        w.addView(code);
        android.widget.EditText pw = new android.widget.EditText(c);
        Ui.ink(pw, p);
        pw.setSingleLine(true);
        pw.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pw.setTypeface(Ui.font(c, 400));                   // a password field falls back to monospace
        pw.setHint(AccountFields.CHOOSE);
        w.addView(pw);
        dialog(c, p).setTitle("Check your email").setMessage("If an account has " + email + ", a code is on its way.").setView(w)
                .setPositiveButton("Set the password", (d, i) -> {
                    if (pw.getText().length() < 8) {
                        android.widget.Toast.makeText(c, "A password is 8 or more characters.", android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    Social.reset(c, email, code.getText().toString(), pw.getText().toString(), (err, x) -> main(() -> {
                        if (err != null) android.widget.Toast.makeText(c, err, android.widget.Toast.LENGTH_LONG).show();
                        after.run();
                    }));
                }).setNegativeButton("Cancel", null).show();
    }

    static void recoveryCode(Context c, Ui.Palette p, String code) {
        dialog(c, p).setTitle("Your recovery code").setMessage(code + "\n\nWrite it down. It is shown once. With your name it gives the "
                + "account back on a new phone; nobody can look it up for you.")
                .setPositiveButton("I have it", null)
                .setNeutralButton("Copy", (d, i) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("SunWhere recovery code", code));
                }).show();
    }

    /**
     * The guides, at the foot (owner, 3.26: "make the guides at the bottom"): the settings come first, the guides are
     * there to see again. How it works heads the list, the way the first start opens with it.
     */
    private boolean guidesOpen;

    private void addGuides(Context c) {
        card("Guides and tours");
        // 6.40: one row that opens the list (18 rows were longer than all the settings together)
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        head.setMinimumHeight(Ui.dp(c, 48));
        card.setPadding(Ui.dp(c, 16), Ui.dp(c, 4), Ui.dp(c, 16), Ui.dp(c, guidesOpen ? 12 : 4));
        head.addView(new android.view.View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        android.widget.ImageView fold = new android.widget.ImageView(c);
        fold.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_DOWN, p.muted));
        fold.setRotation(guidesOpen ? 180 : 0);
        head.addView(fold, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        head.setClickable(true);
        Ui.pressable(head);
        Ui.asButton(head);
        head.setContentDescription(guidesOpen ? "Hide the guides and tours" : "Show the guides and tours");
        head.setOnClickListener(v -> {
            guidesOpen = !guidesOpen;
            build();
            if (guidesOpen) scroll.post(() -> scroll.smoothScrollBy(0, Ui.dp(c, 320)));
        });
        if (!guidesOpen) return;
        LinearLayout guides = new LinearLayout(c);
        guides.setOrientation(LinearLayout.VERTICAL);
        // 3.24.2: one guide per thing, each said once
        // 6.8: in the order Home leads to them: the Trip planner, the Shot planner's answers, then Now (6.41: the Shot
        // planner's own went: Which mode? says the same)
        Tutorial.Kind[] kinds = {Tutorial.Kind.INTRO, Tutorial.Kind.CHOOSE, Tutorial.Kind.TRIP,
                Tutorial.Kind.DESCRIBE, Tutorial.Kind.FIND, Tutorial.Kind.BUILD, Tutorial.Kind.LINE, Tutorial.Kind.STAND,
                Tutorial.Kind.NOW, Tutorial.Kind.MAP, Tutorial.Kind.SHOT, Tutorial.Kind.FRAME};
        Ui.Icon[] icons = {Ui.Icon.INFO, Ui.Icon.HELP, Ui.Icon.TOOL_PLAN, Ui.Icon.MIC,
                Ui.Icon.TOOL_FIND, Ui.Icon.TOOL_BUILD, Ui.Icon.TOOL_LINE, Ui.Icon.LOCATE, Ui.Icon.NOW,
                Ui.Icon.LAYERS, Ui.Icon.SAVED, Ui.Icon.VIEWFINDER};
        for (int i = 0; i < kinds.length; i++) {
            final Tutorial.Kind kind = kinds[i];
            String title = kind == Tutorial.Kind.INTRO ? "How it works" : Tutorial.title(kind);
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
            row.setMinimumHeight(Ui.dp(c, 48));
            android.widget.ImageView ic = new android.widget.ImageView(c);
            ic.setImageDrawable(Ui.icon(c, icons[i], p.accent));
            row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            TextView name = Ui.text(c, title, 15, 500, p.text);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
            nl.setMarginStart(Ui.dp(c, 12));
            row.addView(name, nl);
            android.widget.ImageView chev = new android.widget.ImageView(c);
            chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
            row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
            row.setClickable(true);
            row.setContentDescription(kind == Tutorial.Kind.INTRO ? "How it works" : "Guide: " + title);
            if (kind == Tutorial.Kind.INTRO) row.setOnClickListener(v -> listener.onHelp());
            else row.setOnClickListener(v -> listener.onGuide(kind));
            guides.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        // 6.11 (owner: "a step by step tour to make the first shots, from start to finish"): the tours, after the guides
        guides.addView(Ui.text(c, "Tours of a first shot", 13, 600, p.muted), full(14));
        for (int i = 0; i < Tour.NAMES.length; i++) {
            final int which = i;
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
            row.setMinimumHeight(Ui.dp(c, 48));
            android.widget.ImageView ic = new android.widget.ImageView(c);
            ic.setImageDrawable(Ui.icon(c, Tour.ICONS[i], p.accent));
            row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            TextView name = Ui.text(c, "Tour: " + Tour.NAMES[i], 15, 500, p.text);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
            nl.setMarginStart(Ui.dp(c, 12));
            row.addView(name, nl);
            android.widget.ImageView play = new android.widget.ImageView(c);
            play.setImageDrawable(Ui.icon(c, Ui.Icon.PLAY, p.muted));
            row.addView(play, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
            row.setClickable(true);
            row.setContentDescription("Tour: " + Tour.NAMES[i]);
            row.setOnClickListener(v -> listener.onTour(which));
            guides.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        card.addView(guides, full(4));
    }

    private LinearLayout.LayoutParams full(int dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), dp);
        return l;
    }

}
