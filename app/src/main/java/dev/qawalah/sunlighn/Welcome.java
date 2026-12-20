package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The first start (6.9, owner: "make a proper fresh install startup process, asking the user to sign up, setting up his
 * gear, a skip signup option, setting his gear then sign up while still keeping his changes and shots, playing the
 * tutorial once at home, an animated startup screen at the sign up option"). A page of its own over everything, shown
 * once on a fresh install: **Welcome** (an animated picture, Make an account, I have an account, Skip for now), the
 * account's form on the same page, then **Your gear**, then Home (where How it works plays once). Nothing here is lost
 * on a later sign-up: the shots and trips merge into the account (`SavedSync`), and so does the gear (`Cameras.merge`).
 */
final class Welcome extends FrameLayout {
    interface Host {
        /** The gear is done: Home, then the overview once. */
        void welcomeDone();
        /** Signed in or the account made: the account's shots and trips come down now. */
        void accountReady();
    }

    static final int START = 0, MAKE = 1, SIGN_IN = 2, GEAR = 3;
    static final String STEP = "welcome_step", DONE = "welcome_done";

    /**
     * Shown only on a fresh install, or to finish one cut short: a phone that has the app already (its overview seen, an
     * account, a shot or a camera) never sees it, and is marked so it never will.
     */
    static boolean due(Context c) {
        SharedPreferences sp = prefs(c);
        if (sp.getBoolean(DONE, false)) return false;
        if (sp.contains(STEP)) return true;                     // set up was under way: finish it
        boolean fresh = !sp.getBoolean("tutorial_done", false) && !Social.signedIn(c) && Cameras.load(c).isEmpty()
                && Trip.loadLines(c).isEmpty();
        if (!fresh) sp.edit().putBoolean(DONE, true).apply();
        return fresh;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    private final Ui.Palette p;
    private final Host host;
    private final Scene scene;
    private final ScrollView scroll;
    private final LinearLayout body;
    private int step;
    private int insetTop, insetBottom;
    /** What was typed in the form, kept when it is rebuilt (a turn of the phone, a failed try). */
    private String typedName = "", typedMail = "", typedHandle = "";

    Welcome(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        setBackgroundColor(p.bg);
        setClickable(true);
        scene = new Scene(c, p);
        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        step = Math.max(START, Math.min(GEAR, prefs(c).getInt(STEP, START)));
        if (step == MAKE || step == SIGN_IN) step = Social.signedIn(c) ? GEAR : START;   // a password is never kept
        if (step == START && Social.signedIn(c)) step = GEAR;
        prefs(c).edit().putInt(STEP, step).apply();
        arrange();
        render();
    }

    int step() { return step; }

    /** The phone turned or the window changed: laid out again for its shape, the same step. */
    void relayout() {
        if (sideways != Ui.sideways(getContext())) arrange();   // the form's words stay: only the frame is laid out again
        else pad();
    }

    /**
     * The status bar and the foot (the keyboard is one): only the padding and the picture's height follow, nothing is
     * built again, so a field keeps its focus and the keyboard stays (LESSONS.md, 2026-12-08).
     */
    void setInsets(int top, int bottom) {
        if (top == insetTop && bottom == insetBottom) return;
        insetTop = top;
        insetBottom = bottom;
        pad();
    }

    /** Back: the form or the gear go back to Welcome; on Welcome it is not ours (the app leaves). */
    boolean back() {
        if (step == START) return false;
        go(START);
        return true;
    }

    private boolean sideways;

    /** Upright: the picture across the top (tall on Welcome, a band after), the words under it. On its side: beside. */
    private void arrange() {
        Context c = getContext();
        for (View v : new View[]{scene, scroll}) {
            if (v.getParent() != null) ((android.view.ViewGroup) v.getParent()).removeView(v);
        }
        removeAllViews();
        sideways = Ui.sideways(c);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(sideways ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        addView(box, new LayoutParams(-1, -1));
        if (sideways) {
            box.addView(scene, new LinearLayout.LayoutParams(0, -1, 1f));
            box.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1f));
        } else {
            box.addView(scene, new LinearLayout.LayoutParams(-1, 1));
            box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        pad();
    }

    private void pad() {
        Context c = getContext();
        int s = Ui.dp(c, 24);
        scene.setPadding(0, insetTop, 0, 0);
        if (sideways) {
            scene.labels = true;
            body.setPadding(s, insetTop + Ui.dp(c, 16), s, insetBottom + Ui.dp(c, 20));
            return;
        }
        int screen = Math.max(getResources().getDisplayMetrics().heightPixels, Ui.dp(c, 480));
        int h = step == START ? (int) (screen * 0.46f) : Ui.dp(c, 148) + insetTop;
        scene.labels = step == START;
        android.view.ViewGroup.LayoutParams l = scene.getLayoutParams();
        if (l != null && l.height != h) {
            l.height = h;
            scene.setLayoutParams(l);
        }
        body.setPadding(s, Ui.dp(c, step == START ? 20 : 16), s, insetBottom + Ui.dp(c, 20));
    }

    private void go(int to) {
        boolean resize = (step == START) != (to == START);
        step = to;
        prefs(getContext()).edit().putInt(STEP, step).apply();
        if (resize) pad();
        render();
        scroll.scrollTo(0, 0);
    }

    private void render() {
        body.removeAllViews();
        switch (step) {
            case MAKE: form(false); break;
            case SIGN_IN: form(true); break;
            case GEAR: gear(); break;
            default: start();
        }
    }

    // ---- Welcome ----

    private void start() {
        Context c = getContext();
        TextView name = Ui.text(c, "SunWhere", 36, 700, p.text);
        heading(name);
        add(name, 0);
        TextView line = Ui.text(c, "Know where to stand, and when the sun or the moon will sit right there.", 17, 400, p.muted);
        line.setLineSpacing(0, 1.15f);
        add(line, 6);
        View fill = new View(c);
        body.addView(fill, new LinearLayout.LayoutParams(1, 0, 1f));
        if (Social.signedIn(c)) {                                   // signed in, then Back from the gear
            add(Ui.note(c, p, Ui.Icon.PEOPLE, "Signed in as " + Social.name(c) + "."), 20);
            TextView on = Ui.button(c, p, "Set up your gear", true);
            on.setOnClickListener(v -> go(GEAR));
            add(on, 10);
            return;
        }
        TextView first = Ui.button(c, p, "Skip for now", true);       // 6.15: the way in first; an account is optional
        // 6.25 (review W6: "skip didn't skip"): straight Home; the planner asks for the gear when it needs it
        first.setOnClickListener(v -> finish());
        add(first, 24);
        TextView why = Ui.text(c, "An account is optional: it keeps your shots and gear on every phone, and lets you share guides.", 13, 400, p.muted);
        why.setGravity(Gravity.CENTER_HORIZONTAL);
        add(why, 14);
        TextView make = Ui.button(c, p, "Make an account", false);
        make.setOnClickListener(v -> go(MAKE));
        add(make, 8);
        TextView have = Ui.text(c, "I have an account", 15, 600, p.text);
        have.setGravity(Gravity.CENTER);
        have.setMinHeight(Ui.dp(c, 48));
        have.setClickable(true);
        have.setContentDescription("I have an account");
        Ui.pressable(have);
        have.setOnClickListener(v -> go(SIGN_IN));
        add(have, 4);
    }

    /** Skip for now: straight Home (6.25; it was the gear); an account can be made later in Settings, nothing lost. */
    private TextView skip() {
        Context c = getContext();
        TextView k = Ui.text(c, "Skip for now", 15, 600, p.text);
        k.setGravity(Gravity.CENTER);
        k.setMinHeight(Ui.dp(c, 48));
        k.setClickable(true);
        k.setContentDescription("Skip for now");
        Ui.pressable(k);
        k.setOnClickListener(v -> finish());
        return k;
    }

    // ---- the account ----

    private void form(boolean signIn) {
        Context c = getContext();
        add(head(signIn ? "Welcome back" : "Make an account", null), 0);
        add(Ui.note(c, p, Ui.Icon.SAVED, "Your shots stay on this phone either way."), 8);
        EditText name = field(signIn ? "Your name or @handle" : "Your name (shown on your guides)");
        name.setText(typedName);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        add(name, 12);
        HandleField handle = signIn ? null : new HandleField(c, p, name);    // 6.31 (critique S-12): the handle, checked as typed
        if (handle != null) {
            handle.field.setText(typedHandle.isEmpty() ? HandleField.suggest(typedName) : typedHandle);
            handle.field.setImeOptions(EditorInfo.IME_ACTION_NEXT);
            add(handle.view, 8);
        }
        EditText pw = field(signIn ? "Your password" : "Choose a password (8 or more characters)");
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pw.setTypeface(Ui.font(c, 400));                        // a password field falls back to monospace
        add(pw, 8);
        EditText mail = field("Email, to reset the password (optional)");
        mail.setText(typedMail);
        mail.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (!signIn) add(mail, 8);
        name.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        pw.setImeOptions(signIn ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
        mail.setImeOptions(EditorInfo.IME_ACTION_DONE);
        TextView problem = Ui.text(c, "", 14, 500, p.bad);
        problem.setVisibility(GONE);
        add(problem, 10);
        TextView go = Ui.button(c, p, signIn ? "Sign in" : "Make my account", true);
        add(go, 14);
        java.util.function.Consumer<String> say = words -> {
            problem.setText(words);
            problem.setTextColor(p.bad);
            problem.setVisibility(VISIBLE);
            go.setEnabled(true);
            go.setAlpha(1f);
        };
        Runnable send = () -> {
            String n = name.getText().toString().trim();
            typedName = n;
            typedMail = mail.getText().toString().trim();
            if (handle != null) typedHandle = handle.handle();
            if (!Social.validName(n.startsWith("@") ? n.substring(1) : n)) {
                say.accept("A name is 2 to 30 letters, digits, spaces, dots or dashes.");
                return;
            }
            if (handle != null && !HandleField.problem(handle.handle()).isEmpty()) {
                say.accept("A handle: " + HandleField.problem(handle.handle()));
                return;
            }
            String word = pw.getText().toString();
            if (!signIn && word.length() < 8) {
                say.accept("A password is 8 or more characters.");
                return;
            }
            if (signIn && word.isEmpty()) {
                say.accept("Type your password.");
                return;
            }
            go.setEnabled(false);
            go.setAlpha(0.5f);
            problem.setText(signIn ? "Signing in…" : "Making it…");
            problem.setTextColor(p.muted);
            problem.setVisibility(VISIBLE);
            Social.Done done = (err, recovery) -> post(() -> {
                if (err != null) {
                    say.accept(err);
                    return;
                }
                typedName = "";
                typedMail = "";
                typedHandle = "";
                host.accountReady();
                go(GEAR);
                if (recovery != null) SettingsSheet.recoveryCode(getContext(), p, recovery);
            });
            if (signIn) Social.recover(c, n.startsWith("@") ? n.substring(1) : n, word, done);
            else Social.signUp(c, n, typedHandle, word, typedMail, done);
        };
        go.setOnClickListener(v -> {
            if (!signIn && mail.getText().toString().trim().isEmpty() && Social.validName(name.getText().toString().trim())
                    && pw.getText().length() >= 8) {
                // as in Settings (5.10): without an email a forgotten password is the end of the account, said before
                new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                        : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                        .setTitle("No email?")
                        .setMessage("Without an email, a forgotten password cannot be reset and the account and its guides are lost. You can add one later in Settings.")
                        .setPositiveButton("Make it without", (d, i) -> send.run())
                        .setNegativeButton("Add an email", (d, i) -> mail.requestFocus()).show();
                return;
            }
            send.run();
        });
        (signIn ? pw : mail).setOnEditorActionListener((v, action, e) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            go.performClick();
            return true;
        });
        if (signIn) {
            TextView forgot = Ui.smallButton(c, p, "Forgot password");
            forgot.setOnClickListener(v -> SettingsSheet.forgotPassword(c, p, () -> { }));
            LinearLayout r = new LinearLayout(c);
            r.setGravity(Gravity.CENTER_HORIZONTAL);
            r.addView(forgot);
            add(r, 10);
        }
        add(skip(), 6);
    }

    private EditText field(String hint) {
        EditText e = new EditText(getContext());
        Ui.ink(e, p);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setTextSize(16);
        return e;
    }

    // ---- Your gear ----

    private void gear() {
        Context c = getContext();
        add(head("Your gear", "Step 2 of 2"), 0);
        TextView ask = Ui.text(c, "What do you shoot with? Each plan then says which lens or zoom to use.",
                15, 400, p.muted);
        ask.setLineSpacing(0, 1.12f);
        add(ask, 6);
        List<Cameras.Camera> saved = Cameras.load(c);
        boolean guess = saved.isEmpty();
        List<Cameras.Camera> cams = guess ? java.util.Collections.singletonList(Cameras.usualPhone()) : saved;
        List<Integer> chosen = guess ? java.util.Collections.singletonList(0) : Cameras.chosenSet(c, cams.size());
        for (int i = 0; i < cams.size(); i++) {
            final int idx = i;
            Cameras.Camera cam = cams.get(i);
            boolean on = chosen.contains(i);
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12));   // 6.10: Edit off the row's edge
            row.setBackground(Ui.shape(c, on ? Ui.withAlpha(p.accent, 26) : p.panel, on ? p.accent : p.line, 14, false));
            row.setClickable(true);
            Ui.pressable(row);
            FrameLayout box = new FrameLayout(c);
            box.setBackground(Ui.shape(c, on ? p.accent : 0, on ? 0 : p.muted, 6, false));
            if (on) {
                ImageView tick = new ImageView(c);
                tick.setImageDrawable(Ui.icon(c, Ui.Icon.CHECK, p.ink));
                box.addView(tick, new FrameLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16), Gravity.CENTER));
            }
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22));
            bl.setMarginEnd(Ui.dp(c, 12));
            row.addView(box, bl);
            ImageView kind = new ImageView(c);
            kind.setImageDrawable(Ui.icon(c, cam.phone ? Ui.Icon.PHONE : Ui.Icon.CAMERA, p.text));
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22));
            kl.setMarginEnd(Ui.dp(c, 10));
            row.addView(kind, kl);
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(Ui.text(c, cam.name, 16, 700, p.text));
            double[] r = cam.range();
            String range = Math.round(r[0]) == Math.round(r[1]) ? Math.round(r[0]) + " mm"
                    : Math.round(r[0]) + " to " + Math.round(r[1]) + " mm";
            StringBuilder what = new StringBuilder();
            if (cam.phone) for (double z : cam.zooms) what.append(what.length() > 0 ? " " : "").append(Cameras.zoom(z));
            else what.append(cam.describe());
            words.addView(Ui.text(c, what + " · " + range, 13, 400, p.muted));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
            wl.setMarginEnd(Ui.dp(c, 8));
            row.addView(words, wl);
            TextView edit = Ui.smallButton(c, p, "Edit");
            edit.setContentDescription("Edit " + cam.name);
            edit.setOnClickListener(v -> CameraDialog.show(c, p, guess ? -1 : idx, this::say, this::render));
            row.addView(edit);
            row.setContentDescription(cam.name + (on ? ", ticked. Press to leave it out" : ", not ticked. Press to tick it"));
            row.setOnClickListener(v -> {
                if (guess) return;                          // the one camera: it stays taken
                List<Integer> now = new ArrayList<>(Cameras.chosenSet(c, cams.size()));
                if (now.contains(idx)) {
                    if (now.size() == 1) {
                        say("Take at least one camera.");
                        return;
                    }
                    now.remove(Integer.valueOf(idx));
                } else now.add(idx);
                java.util.Collections.sort(now);
                Cameras.chooseSet(c, now);
                render();
            });
            add(row, i == 0 ? 16 : 8);
        }
        TextView addCam = Ui.smallButton(c, p, "Add a camera");
        addCam.setOnClickListener(v -> CameraDialog.show(c, p, -1, this::say, this::render));
        LinearLayout addRow = new LinearLayout(c);
        addRow.addView(addCam);
        add(addRow, 10);
        add(Ui.note(c, p, Social.signedIn(c) ? Ui.Icon.PEOPLE : Ui.Icon.SAVED, Social.signedIn(c)
                ? "Also saved to your account."
                : "Kept here; it joins an account made later."), 14);
        View fill = new View(c);
        body.addView(fill, new LinearLayout.LayoutParams(1, 0, 1f));
        TextView done = Ui.button(c, p, "Done", true);
        done.setOnClickListener(v -> finish());
        add(done, 20);
    }

    /** Done: the guessed phone becomes a real camera (it was confirmed), then Home. */
    private void finish() {
        Context c = getContext();
        if (Cameras.load(c).isEmpty()) {
            Cameras.save(c, java.util.Collections.singletonList(Cameras.usualPhone()));
            Cameras.chooseSet(c, java.util.Collections.singletonList(0));
        }
        prefs(c).edit().putBoolean(DONE, true).remove(STEP).apply();
        host.welcomeDone();
    }

    private void say(String words) {
        android.widget.Toast.makeText(getContext(), words, android.widget.Toast.LENGTH_LONG).show();
    }

    /** A step's head: Back, then its title (and a small line over it). */
    private View head(String title, String over) {
        Context c = getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back");
        back.setOnClickListener(v -> back());
        row.addView(back, new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        if (over != null) words.addView(Ui.text(c, over, 13, 500, p.muted));
        TextView t = Ui.text(c, title, 26, 700, p.text);
        heading(t);
        words.addView(t);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 14));
        row.addView(words, wl);
        return row;
    }

    private static void heading(TextView t) {
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
    }

    private void add(View v, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), topDp);
        body.addView(v, l);
    }

    // ---- the picture ----

    /**
     * The animated picture (6.9): a city on a ruled line, a pin dropping where you stand, a dashed line from it over a
     * tower's top, and the sun coming down that line to sit exactly on the tower ("Lined up"); dusk falls, the sun goes
     * down, and the moon rises into the same place. A loop of {@link #LOOP} seconds; exponential ease-out, no bounce. With
     * the phone's animations off it stands still on the sun lined up.
     */
    static final class Scene extends View {
        static final float LOOP = 13f;
        private final Ui.Palette p;
        private final boolean moving;
        private final long born = SystemClock.uptimeMillis();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Tests draw a moment of their own; below zero, the clock. */
        float at = -1;
        private final Path spire = new Path();
        /** The "lined up" labels: on the tall picture only (6.28). */
        boolean labels = true;

        Scene(Context c, Ui.Palette p) {
            super(c);
            this.p = p;
            moving = Reveal.motion(c);
            text.setTypeface(Ui.font(c, 600));
            setContentDescription("The sun coming down to sit on a tower's top, seen from your pin; then the moon in the same place.");
        }

        private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

        /** 0 before {@code a}, 1 after {@code b}, an exponential ease-out between. */
        private static float out(float t, float a, float b) {
            float u = clamp((t - a) / (b - a));
            return u >= 1 ? 1 : (float) (1 - Math.pow(2, -10 * u)) / (1 - (float) Math.pow(2, -10));
        }

        private static float smooth(float t, float a, float b) {
            float u = clamp((t - a) / (b - a));
            return u * u * (3 - 2 * u);
        }

        private static int mix(int a, int b, float k) {
            k = clamp(k);
            return android.graphics.Color.argb(
                    Math.round(android.graphics.Color.alpha(a) + (android.graphics.Color.alpha(b) - android.graphics.Color.alpha(a)) * k),
                    Math.round(android.graphics.Color.red(a) + (android.graphics.Color.red(b) - android.graphics.Color.red(a)) * k),
                    Math.round(android.graphics.Color.green(a) + (android.graphics.Color.green(b) - android.graphics.Color.green(a)) * k),
                    Math.round(android.graphics.Color.blue(a) + (android.graphics.Color.blue(b) - android.graphics.Color.blue(a)) * k));
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            float t = at >= 0 ? at : moving ? ((SystemClock.uptimeMillis() - born) / 1000f) % LOOP : 5.2f;
            draw(cv, t);
            if (at < 0 && moving && isShown()) postInvalidateOnAnimation();
        }

        private void draw(Canvas cv, float t) {
            Context c = getContext();
            float d = getResources().getDisplayMetrics().density;
            int top = getPaddingTop();
            float w = getWidth(), h = getHeight() - top;
            if (w <= 0 || h <= 0) return;
            cv.save();
            cv.translate(0, top);
            // dusk: from the paper's day to a deep blue night, and back at the loop's end
            float night = smooth(t, 6.0f, 7.6f) * (1 - smooth(t, 11.6f, 12.8f));
            int dayTop = mix(p.bg, p.amber, 0.10f), dayLow = mix(p.bg, p.amber, 0.30f);
            int nightTop = 0xFF141A33, nightLow = 0xFF2E2A52;
            paint.setColor(0xFF000000);                         // a shader is drawn with the paint's alpha: full
            paint.setShader(new LinearGradient(0, 0, 0, h, mix(dayTop, nightTop, night), mix(dayLow, nightLow, night), Shader.TileMode.CLAMP));
            cv.drawRect(0, -top, w, h, paint);
            paint.setShader(null);
            // the status bar's strip over the picture keeps the sky's colour
            float ground = h * 0.74f;
            // stars, only at night
            if (night > 0.02f) {
                paint.setColor(Ui.withAlpha(0xFFFFFFFF, (int) (200 * night)));
                java.util.Random r = new java.util.Random(7);
                for (int i = 0; i < 26; i++) cv.drawCircle(r.nextFloat() * w, r.nextFloat() * ground * 0.7f, (0.6f + r.nextFloat()) * d, paint);
            }
            // where you stand, and the tower the shot is about
            float pinX = w * 0.18f, pinY = h * 0.92f;
            float towerX = w * 0.64f, towerTop = ground - h * 0.40f;
            float dx = towerX - pinX, dy = towerTop - pinY, len = (float) Math.hypot(dx, dy);
            float ux = dx / len, uy = dy / len;
            float r = Math.min(w, h) * 0.075f;
            float sunX = towerX + ux * r * 1.08f, sunY = towerTop + uy * r * 1.08f - r * 0.05f;
            // the sun and the moon first, so they go down and come up behind the city. The sun comes down the sky on an
            // arc and settles on the tower's top, on the line
            if (t < 7.6f) {
                float come = out(t, 2.4f, 4.6f);
                // 6.10: it waits wholly out of the picture, glow and all (its glow showed in the corner before it came)
                float sx0 = w + r * 3.4f, sy0 = -r * 3.4f;
                float sx = sx0 + (sunX - sx0) * come;
                float sy = sy0 + (sunY - sy0) * come - (float) Math.sin(Math.PI * come) * h * 0.10f;
                float sink = smooth(t, 6.1f, 7.5f);
                sy += sink * (ground - sunY + r * 1.2f);
                drawBody(cv, sx, sy, r, false, ground);
            }
            // then the moon rises into the same place
            if (t >= 7.4f) {
                float rise = out(t, 7.6f, 9.8f);
                float my = ground + r * 1.2f + (sunY - ground - r * 1.2f) * rise;
                float fade = 1 - smooth(t, 11.6f, 12.4f);
                paint.setAlpha(255);
                cv.saveLayerAlpha(0, -top, w, h, (int) (255 * fade));
                drawBody(cv, sunX, my, r, true, ground);
                cv.restore();
            }
            // the far city, paler
            int far = mix(mix(p.bg, 0xFF8C8A84, 0.45f), 0xFF2A2C48, night);
            int near = mix(0xFF8F8D87, 0xFF1C1F36, night);
            paint.setColor(far);
            float[][] back = {{0.02f, 0.12f, 0.16f}, {0.13f, 0.09f, 0.22f}, {0.21f, 0.10f, 0.13f}, {0.33f, 0.08f, 0.27f},
                    {0.44f, 0.12f, 0.18f}, {0.70f, 0.10f, 0.24f}, {0.80f, 0.12f, 0.15f}, {0.90f, 0.10f, 0.21f}};
            for (float[] b : back) cv.drawRect(b[0] * w, ground - b[2] * h, (b[0] + b[1]) * w, ground, paint);
            // the near city: blocks, a dome, a minaret
            paint.setColor(near);
            float[][] blocks = {{0.00f, 0.10f, 0.10f}, {0.10f, 0.07f, 0.16f}, {0.30f, 0.11f, 0.12f}, {0.47f, 0.09f, 0.19f},
                    {0.74f, 0.12f, 0.13f}, {0.88f, 0.12f, 0.09f}};
            for (float[] b : blocks) cv.drawRect(b[0] * w, ground - b[2] * h, (b[0] + b[1]) * w, ground, paint);
            float domeX = w * 0.235f, domeR = w * 0.055f;
            cv.drawRect(domeX - domeR, ground - h * 0.08f, domeX + domeR, ground, paint);
            cv.drawCircle(domeX, ground - h * 0.08f, domeR, paint);
            cv.drawRect(w * 0.415f, ground - h * 0.28f, w * 0.43f, ground, paint);
            cv.drawCircle(w * 0.4225f, ground - h * 0.28f, w * 0.012f, paint);
            // the tower: a shaft, a pod and its spire, the subject
            int tower = mix(0xFF5E5C58, 0xFF0E1124, night);
            paint.setColor(tower);
            float sw = w * 0.026f;
            cv.drawRect(towerX - sw, ground - h * 0.30f, towerX + sw, ground, paint);
            cv.drawRoundRect(towerX - sw * 2.1f, ground - h * 0.33f, towerX + sw * 2.1f, ground - h * 0.27f, sw, sw, paint);
            Path spire = this.spire;          // 6.28 (audit P3-3): one path, reset each frame
            spire.reset();
            spire.moveTo(towerX - sw * 0.6f, ground - h * 0.33f);
            spire.lineTo(towerX, towerTop);
            spire.lineTo(towerX + sw * 0.6f, ground - h * 0.33f);
            spire.close();
            cv.drawPath(spire, paint);
            // the ground and its ruled line
            paint.setColor(mix(mix(p.bg, 0xFF000000, 0.06f), 0xFF101428, night));
            cv.drawRect(0, ground, w, h, paint);
            paint.setColor(mix(Ui.withAlpha(p.text, 140), Ui.withAlpha(0xFFFFFFFF, 90), night));
            cv.drawRect(0, ground, w, ground + Math.max(1, d), paint);

            float fadeAll = 1 - smooth(t, 12.3f, 12.95f);
            // the pin drops where you stand, its halo spreads
            float drop = out(t, 0.4f, 1.3f);
            float pu = d * 1.45f;
            if (drop > 0) {
                Ui.drawPinHalo(cv, pinX, pinY, pu, p.you, out(t, 1.1f, 2.0f) * fadeAll);
                Ui.drawPin(cv, pinX, pinY, pu, -(1 - drop) * h * 0.9f, drop * fadeAll);
            }
            // the line from you over the tower's top, drawn out
            float lineK = out(t, 1.6f, 2.8f);
            boolean moonNow = t >= 7.0f;
            int body = moonNow ? p.violet : p.amber;
            if (lineK > 0) {
                float far2 = len + r * 6;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f * d);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setPathEffect(new DashPathEffect(new float[]{7 * d, 6 * d}, 0));
                paint.setColor(Ui.withAlpha(body, (int) (210 * fadeAll)));
                float ex = pinX + ux * far2 * lineK, ey = pinY + uy * far2 * lineK;
                cv.drawLine(pinX, pinY, ex, ey, paint);
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.FILL);
            }
            // the moment each sits on the line, said over everything
            // 6.28 (critique P2-9): only on the tall picture; in the band over a form the label bled into its corner
            boolean say = labels;
            if (say && t >= 4.6f && t < 6.2f) lined(cv, sunX, sunY, r, t - 4.6f, p.amber, "Sunset · lined up", d);
            if (say && t >= 9.8f && t < 11.6f) lined(cv, sunX, sunY, r, t - 9.8f, p.violet, "Moonrise · lined up", d);
            cv.restore();
        }

        /** The sun with its glow, or the moon with its craters, cut at the ground (it goes behind the city). */
        private void drawBody(Canvas cv, float x, float y, float r, boolean moon, float ground) {
            cv.save();
            cv.clipRect(0, -getPaddingTop(), getWidth(), ground);
            int col = moon ? p.violet : p.amber;
            paint.setColor(0xFF000000);
            paint.setShader(new RadialGradient(x, y, r * 3f, Ui.withAlpha(col, moon ? 70 : 110), Ui.withAlpha(col, 0), Shader.TileMode.CLAMP));
            cv.drawCircle(x, y, r * 3f, paint);
            paint.setShader(null);
            paint.setColor(moon ? 0xFFEDEAF7 : col);
            cv.drawCircle(x, y, r, paint);
            if (moon) {
                paint.setColor(Ui.withAlpha(p.violet, 90));
                float[][] craters = {{0.2f, 0.15f, 0.22f}, {-0.35f, -0.25f, 0.15f}, {-0.1f, 0.45f, 0.12f}, {0.42f, -0.35f, 0.1f}};
                for (float[] q : craters) cv.drawCircle(x + q[0] * r, y + q[1] * r, q[2] * r, paint);
            }
            cv.restore();
        }

        /** The moment it sits on the line: a ring spreads from it and "Lined up" is said beside it. */
        private void lined(Canvas cv, float x, float y, float r, float since, int col, String words, float d) {
            float k = out(since, 0f, 0.9f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * d);
            paint.setColor(Ui.withAlpha(col, (int) (220 * (1 - k))));
            cv.drawCircle(x, y, r * (1.1f + 1.4f * k), paint);
            paint.setStyle(Paint.Style.FILL);
            float a = Math.min(1, since / 0.35f);
            text.setTextSize(12.5f * d);
            float tw = text.measureText(words);
            float pad = 8 * d;
            // 6.10: the label's box holds its dot and its words (the words ran past its right end and were cut)
            float bw = tw + pad * 2.7f;
            float bx = Math.max(6 * d, Math.min(x + r * 1.5f, getWidth() - bw - 6 * d)), by = Math.max(14 * d, y - r * 1.9f);
            paint.setColor(Ui.withAlpha(p.panel, (int) (235 * a)));
            cv.drawRoundRect(bx, by - 11 * d, bx + bw, by + 9 * d, 6 * d, 6 * d, paint);
            paint.setColor(Ui.withAlpha(col, (int) (255 * a)));
            cv.drawCircle(bx + pad * 0.9f, by - 1 * d, 3 * d, paint);
            text.setColor(Ui.withAlpha(p.text, (int) (255 * a)));
            cv.drawText(words, bx + pad * 1.7f, by + 3.5f * d, text);
        }
    }
}
