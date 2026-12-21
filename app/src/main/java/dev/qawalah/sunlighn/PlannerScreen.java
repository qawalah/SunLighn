package dev.qawalah.sunlighn;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The AI planner's screen (4.2, owner 2026-11-28): a short form (where, when, the camera, sun or moon, on foot or a
 * drone, a line of your own words), Make the plan, then the plan to change by hand (another day, remove) or by asking.
 * A question comes back only when Claude cannot plan without it. Save the trip puts the shots in Saved under the city,
 * sets the trip's days and opens Saved. The shots are in time order under their days (4.11, owner; two groups before).
 */
final class PlannerScreen extends FrameLayout {
    interface Host {
        void closePlanner();
        void say(String words);
        /** The plan was saved: open Saved on the Trip. */
        /** 5.0: {@code reminded}: how many of them got their reminder by themselves */
        void plannerSaved(int shots, int reminded);
        /** 4.5: speech to text through the phone's own voice typing; {@code heard} gets the words (main thread). */
        void listen(String prompt, java.util.function.Consumer<String> heard);
    }

    private static final int FORM = 0, WORKING = 1, QUESTION = 2, PLAN = 3, DEBUG = 4, EDIT = 5;
    /** 4.21 (owner: "edit each shot, for example being unrealistic, and save in the same trip"): the shot on the edit page,
     *  its idea as being changed, and whether the page was opened from the trip itself (then Save saves the trip) */
    private Planner.Shot editShot;
    private Planner.Idea draft;
    private boolean editOnly;
    /** 4.21: a trip's shots that could not be worked out again: kept as they are when the changes are saved */
    private final java.util.Set<String> unrebuilt = new java.util.HashSet<>();
    /** 4.20: the debug page's questions to Claude and its answers, {question, answer} ("" while it thinks) */
    private final List<String[]> debugQa = new ArrayList<>();

    private final Ui.Palette p;
    private final Host host;
    private final SharedPreferences prefs;
    private final ScrollView scroll;
    private final LinearLayout body;
    private final Handler main = new Handler(Looper.getMainLooper());
    private int insetTop, insetBottom;
    private int stage = FORM;
    private int generation;
    private String error;
    /** 4.5: what the planner is doing, step by step: {words, more}; the last is under way. */
    private final List<String[]> steps = new ArrayList<>();
    private long stepStarted;
    private LinearLayout stepsBox;
    private PlannerAnim anim;
    private TextView elapsed;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (stage != WORKING || elapsed == null) return;
            elapsed.setText(((System.currentTimeMillis() - stepStarted) / 1000) + " s");
            main.postDelayed(this, 1000);
        }
    };
    /** 4.5: read aloud (the answer, the question, what is under way); turned on by speaking, off with the speaker key. */
    private boolean voice;
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady;
    private String toSay;

    // the form, kept as you go
    private String city, wishes, plans;
    private long firstDay;
    private int days, bodies;
    private boolean drone;
    private Planner.Request request;
    private Planner.Answer question;
    private Planner.Plan plan;
    /** 4.20 (owner: "changing the plan should not start from scratch"): a trip's own shots are being changed */
    private boolean editing;

    PlannerScreen(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        setBackgroundColor(p.bg);
        setClickable(true);                         // the screen underneath must not get taps
        city = prefs.getString("plan_city", "");
        wishes = prefs.getString("plan_wishes", "");
        plans = prefs.getString("plan_plans", "");
        voice = prefs.getBoolean("plan_voice", false);
        long today = Planner.midnight(System.currentTimeMillis(), TimeZone.getDefault());
        firstDay = Math.max(today, prefs.getLong("plan_first", today));
        days = Math.max(1, Math.min(14, prefs.getInt("plan_days", 3)));
        bodies = Math.max(0, Math.min(2, prefs.getInt("plan_bodies", 2)));
        drone = prefs.getBoolean("plan_drone", false);
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, -1));
        applyPadding();
        Trip.TripDef again = replacing(c);
        if (again != null) openTrip(again);
        render();
        Social.pullCameras(c, () -> { if (stage == FORM) render(); });   // a new phone, the same account
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
        Ui.statusScrim(this, p, top);             // 6.30: nothing scrolls under the status bar
    }

    private void applyPadding() {
        int s = Ui.dp(getContext(), 16);
        // 4.25 (audit: Ask Claude and the form's note sat under the phone's Back / Home bar): the page ends above that
        // bar, which shows the page's own colour, so nothing scrolls under it
        // 5.29 (phone audit of 5.26, 8): and starts under the status bar, so nothing scrolls behind the clock
        body.setPadding(s, Ui.dp(getContext(), 12), s, Ui.dp(getContext(), 24));
        FrameLayout.LayoutParams sl = (FrameLayout.LayoutParams) scroll.getLayoutParams();
        if (sl != null && (sl.bottomMargin != insetBottom || sl.topMargin != insetTop)) {
            sl.topMargin = insetTop;
            sl.bottomMargin = insetBottom;
            scroll.setLayoutParams(sl);
        }
    }

    @Override protected void onDetachedFromWindow() {
        generation++;                               // a plan still being worked out is dropped
        main.removeCallbacks(tick);
        if (tts != null) tts.shutdown();
        tts = null;
        ttsReady = false;
        super.onDetachedFromWindow();
    }

    // ---- voice (4.5, owner: "make the AI work with voice input and return voice if possible") ----

    /** Reads the words aloud when read-aloud is on; the phone's own voice, in its language. */
    private void speak(String words) {
        if (!voice || words == null || words.isEmpty()) return;
        if (tts == null) {
            toSay = words;
            tts = new android.speech.tts.TextToSpeech(getContext().getApplicationContext(), status -> main.post(() -> {
                if (tts == null) return;
                if (status != android.speech.tts.TextToSpeech.SUCCESS) {
                    host.say("This phone cannot read aloud (no text-to-speech voice). Turn one on in Android's settings.");
                    setVoice(false);
                    return;
                }
                int lang = tts.setLanguage(java.util.Locale.getDefault());
                if (lang < 0) tts.setLanguage(java.util.Locale.ENGLISH);
                ttsReady = true;
                if (toSay != null) tts.speak(toSay, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "plan");
                toSay = null;
            }));
            return;
        }
        if (!ttsReady) {
            toSay = words;
            return;
        }
        tts.speak(words, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "plan");
    }

    private void setVoice(boolean on) {
        voice = on;
        prefs.edit().putBoolean("plan_voice", on).apply();
        if (!on && tts != null) tts.stop();
        render();
    }

    /**
     * A text field with a microphone beside it: the words heard go in (added to what is there, or in its place). Speaking
     * turns read-aloud on, so a spoken question gets a spoken answer.
     */
    private LinearLayout withMic(EditText f, String prompt, boolean append) {
        Context c = getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(f, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.IconButton mic = new Ui.IconButton(c, p, Ui.Icon.MIC, "Speak: " + prompt);
        mic.setOnClickListener(v -> host.listen(prompt, heard -> {
            if (heard == null || heard.trim().isEmpty()) return;
            String was = f.getText().toString().trim();
            f.setText(append && !was.isEmpty() ? was + (was.endsWith(".") || was.endsWith(",") ? " " : ", ") + heard.trim() : heard.trim());
            f.setSelection(f.getText().length());
            if (!voice) {
                voice = true;
                prefs.edit().putBoolean("plan_voice", true).apply();
                host.say("Read aloud is on. Tap the speaker at the top to turn it off.");
                render();                               // the speaker key shows it (the words are saved already)
            }
        }));
        row.addView(mic);
        return row;
    }

    /** Back: from the plan or a question, the form (kept); from the form, out. True when it stepped back here. */
    boolean back() {
        if (stage == FORM && editing && plan != null) {           // 5.10: a trip's form goes back to its plan
            stage = PLAN;
            render();
            return true;
        }
        if (stage == FORM) return false;
        // 4.28.4 (audit: Back while the plan was being made dropped it without a word): asked first
        if (stage == WORKING) {
            new android.app.AlertDialog.Builder(getContext(), p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                    : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                    .setTitle("Stop making the plan?")
                    .setMessage("Claude is still working on it. Stopping drops it; your form stays as it is.")
                    .setPositiveButton("Keep waiting", null)
                    .setNegativeButton("Stop", (dl, i) -> {
                        if (stage != WORKING) return;
                        generation++;
                        stage = editing && plan != null ? PLAN : FORM;
                        render();
                    })
                    .show();
            return true;
        }
        if (stage == DEBUG) {                                   // 4.20: the debug page goes back to the plan
            stage = PLAN;
            render();
            return true;
        }
        if (stage == EDIT) {                                    // 4.21: the edit page: nothing kept; from the trip, the trip
            if (editOnly) return false;
            stage = PLAN;
            render();
            return true;
        }
        if (editing) {                                          // 4.20: a trip being changed: its plan, then the trip
            if (stage == PLAN) return false;
            generation++;
            stage = plan != null ? PLAN : FORM;
            render();
            return true;
        }
        generation++;
        stage = FORM;
        render();
        return true;
    }

    private void saveForm() {
        prefs.edit().putString("plan_city", city).putString("plan_wishes", wishes).putString("plan_plans", plans).putLong("plan_first", firstDay)
                .putInt("plan_days", days).putInt("plan_bodies", bodies).putBoolean("plan_drone", drone).apply();
    }

    // ---- drawing ----

    private void render() {
        Context c = getContext();
        body.removeAllViews();
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back");
        back.setOnClickListener(v -> { if (!back()) host.closePlanner(); });
        head.addView(back);
        TextView title = Ui.text(c, Flow.toolName(Flow.PLAN), 24, true, p.text);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(c, 12));
        head.addView(title, tl);
        Ui.IconButton speaker = new Ui.IconButton(c, p, voice ? Ui.Icon.SPEAKER : Ui.Icon.SPEAKER_OFF,
                voice ? "Read aloud: on. Press to turn it off" : "Read aloud: off. Press to turn it on");
        speaker.setOnClickListener(v -> {
            setVoice(!voice);
            host.say(voice ? "Read aloud is on. Press the speaker again to turn it off." : "Read aloud is off.");
        });
        head.addView(speaker);
        body.addView(head);
        stepsBox = null;
        anim = null;
        elapsed = null;
        if (stage == FORM) renderForm();
        else if (stage == WORKING) renderWorking();
        else if (stage == QUESTION) renderQuestion();
        else if (stage == DEBUG) renderDebug();
        else if (stage == EDIT) renderEdit();
        else renderPlan();
    }

    private void add(View v, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), topDp);
        body.addView(v, l);
    }

    private void label(String words, int topDp) { add(Ui.text(getContext(), words, 14, 600, p.text), topDp); }

    private EditText field(String hint, String value, boolean lines) {
        Context c = getContext();
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setHint(hint);
        f.setText(value);
        f.setTextColor(p.text);
        f.setHintTextColor(p.muted);
        f.setTypeface(Ui.font(c, 400));
        f.setTextSize(15);
        if (lines) {
            f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            f.setMinLines(2);
            f.setMaxLines(5);
            f.setGravity(Gravity.TOP | Gravity.START);
        } else {
            f.setSingleLine(true);
            f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        }
        return f;
    }

    /** 6.39: the form's Camera, light and plans are open. */
    private boolean formMore;

    private void renderForm() {
        Context c = getContext();
        // 4.14: the title says it; what it does is in Which mode? (no paragraph before the form)
        Trip.TripDef again = replacing(c);
        if (again != null) add(Ui.note(c, p, Ui.Icon.TRIP, "Changing " + again.name + ": Save the trip replaces its shots."), 4);
        // 4.15 (Ali on the phone: the key was asked only at Make the plan, after the whole form): say it first
        if (Planner.fake == null && Covers.key(c, Covers.CLAUDE).isEmpty()) {
            add(Ui.note(c, p, Ui.Icon.WARNING, "Needs your Anthropic API key (from console.anthropic.com, paid per use).")
                    .color(p.bad), 4);
            TextView addKey = Ui.button(c, p, "Add the key", false);
            addKey.setOnClickListener(v -> Covers.askKey(c, p, this::render, false));
            add(addKey, 8);
        }

        label("Where are you going?", 18);
        EditText where = field("Type a city (for example, Lisbon)", city, false);
        where.addTextChangedListener(new Watch(s -> { city = s; saveForm(); }));
        add(withMic(where, "Say the city", false), 4);

        label("When", 14);
        LinearLayout when = new LinearLayout(c);
        when.setGravity(Gravity.CENTER_VERTICAL);
        TextView date = Ui.button(c, p, Fmt.day(c, firstDay, TimeZone.getDefault()), false);
        date.setContentDescription("First day");
        date.setOnClickListener(v -> quickDate());
        when.addView(date, new LinearLayout.LayoutParams(0, -2, 1.3f));
        String[] counts = new String[14];
        for (int i = 0; i < 14; i++) counts[i] = (i + 1) + (i == 0 ? " day" : " days");
        LinearLayout n = Ui.dropdown(c, p, null, counts, days - 1, i -> {
            days = i + 1;
            saveForm();
            render();
        });
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
        nl.setMarginStart(Ui.dp(c, 10));
        when.addView(n, nl);
        add(when, 4);

        label("How do you want the shots?", 14);
        EditText wish = field("For example: silhouettes at sunset, nothing before 7 am…", wishes, true);
        wish.addTextChangedListener(new Watch(s -> { wishes = s; saveForm(); }));
        add(withMic(wish, "How do you want the shots?", true), 4);

        // 6.39 (Ali: the form was the most of the Trip planner's steps): the city, the days and your words are the form; the
        // cameras, sun or moon, on foot and your plans are one row that says what they are now, and opens
        List<Cameras.Camera> mine = Cameras.load(c);
        List<String> set = new ArrayList<>();
        set.add(mine.isEmpty() ? Cameras.usualPhone().name : mine.size() == 1 ? mine.get(0).name
                : Cameras.chosenSet(c, mine.size()).size() + " cameras");
        set.add(bodies == 0 ? "sun" : bodies == 1 ? "moon" : "sun and moon");
        set.add(drone ? "drone" : "on foot");
        if (!plans.trim().isEmpty()) set.add("your plans");
        LinearLayout more = Ui.moreRow(c, p, "Camera, light and plans", String.join(" · ", set), formMore);
        more.setOnClickListener(v -> {
            formMore = !formMore;
            render();
        });
        add(more, 16);
        if (formMore) {
            // 4.8 (owner: "allow selection of multiple cameras"): every camera a row to tick; the plan uses what the ticked
            // ones reach together, and each shot says which to take
            label("Your cameras", 14);
            List<Cameras.Camera> saved = Cameras.load(c);
            // none saved yet: the phone most people have, said as a guess, until Edit says which (never saved unasked, so
            // a profile's cameras are not overwritten before they come down)
            boolean guess = saved.isEmpty();
            List<Cameras.Camera> cams = guess ? java.util.Collections.singletonList(Cameras.usualPhone()) : saved;
            List<Integer> chosen = guess ? java.util.Collections.singletonList(0) : Cameras.chosenSet(c, cams.size());
            for (int i = 0; i < cams.size(); i++) {
                final int idx = i;
                Cameras.Camera cam = cams.get(i);
                boolean on = chosen.contains(i);
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10));
                row.setBackground(Ui.shape(c, on ? Ui.withAlpha(p.accent, 26) : p.panel, on ? p.accent : p.line, 14, false));
                row.setClickable(true);
                Ui.pressable(row);
                FrameLayout box = new FrameLayout(c);
                box.setBackground(Ui.shape(c, on ? p.accent : 0, on ? 0 : p.muted, 6, false));
                if (on) {
                    android.widget.ImageView tick = new android.widget.ImageView(c);
                    tick.setImageDrawable(Ui.icon(c, Ui.Icon.CHECK, p.ink));
                    box.addView(tick, new FrameLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16), Gravity.CENTER));
                }
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22));
                bl.setMarginEnd(Ui.dp(c, 12));
                row.addView(box, bl);
                LinearLayout words = new LinearLayout(c);
                words.setOrientation(LinearLayout.VERTICAL);
                words.addView(Ui.text(c, cam.name, 15.5f, 700, p.text));
                double[] r = cam.range();
                String range = Math.round(r[0]) == Math.round(r[1]) ? Math.round(r[0]) + " mm"
                        : Math.round(r[0]) + " to " + Math.round(r[1]) + " mm";
                words.addView(Ui.text(c, cam.describe() + " · " + range + " full frame" + (guess ? " · a guess (Edit to set yours)" : ""),
                        12.5f, false, p.muted));
                row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView edit = Ui.smallButton(c, p, "Edit");
                edit.setContentDescription("Edit " + cam.name);
                edit.setOnClickListener(v -> editCamera(guess ? -1 : idx));
                row.addView(edit);
                row.setContentDescription(cam.name + (on ? ", ticked. Press to leave it out" : ", not ticked. Press to tick it"));
                row.setOnClickListener(v -> {
                    if (guess) {
                        editCamera(-1);
                        return;
                    }
                    List<Integer> now = new ArrayList<>(Cameras.chosenSet(c, cams.size()));
                    if (now.contains(idx)) {
                        if (now.size() == 1) {
                            host.say("Take at least one camera.");
                            return;
                        }
                        now.remove(Integer.valueOf(idx));
                    } else now.add(idx);
                    java.util.Collections.sort(now);
                    Cameras.chooseSet(c, now);
                    render();
                });
                add(row, i == 0 ? 4 : 6);
            }
            TextView addCam = Ui.smallButton(c, p, "Add a camera");
            addCam.setOnClickListener(v -> editCamera(-1));
            LinearLayout addRow = new LinearLayout(c);
            addRow.addView(addCam);
            add(addRow, 8);
            if (!guess && chosen.size() > 1) {
                double[] all = Cameras.range(pick(cams, chosen));
                add(Ui.note(c, p, Ui.Icon.VIEWFINDER, "Together: " + Math.round(all[0]) + " to " + Math.round(all[1])
                        + " mm full frame. Each shot says which camera to take."), 6);
            }
            if (Social.signedIn(c)) add(Ui.note(c, p, Ui.Icon.PEOPLE, "Kept in your profile too, for your other phones."), 4);

            label("Sun or moon", 14);
            add(Ui.segmented(c, p, new String[]{"Sun", "Moon", "Both"}, bodies, i -> {
                bodies = i;
                saveForm();
            }), 4);
            label("How you get there", 14);
            add(Ui.segmented(c, p, new String[]{"On foot", "Drone"}, drone ? 1 : 0, i -> {
                drone = i == 1;
                saveForm();
            }), 4);

            // 4.5 (owner: "gets more information if the user has a plan already for the attractions")
            label("Already planned? (optional)", 14);
            EditText planned = field("For example: a museum on Tuesday morning, a tour on Wednesday at 5 pm…", plans, true);
            planned.addTextChangedListener(new Watch(s -> { plans = s; saveForm(); }));
            add(withMic(planned, "What have you planned already?", true), 4);
            add(Ui.note(c, p, Ui.Icon.CLOCK, "No shot is put in a time you have planned. A planned place that can be photographed joins the plan on its day."), 6);
        }

        if (error != null) add(Ui.note(c, p, Ui.Icon.WARNING, error), 12);
        TextView go = Ui.button(c, p, "Make the plan", true);
        go.setOnClickListener(v -> start(null));
        add(go, 16);
        // 4.15: one note under the key (each was a line of its own); the rest is in its bubble
        add(Ui.note(c, p, Ui.Icon.INFO, (Covers.ownKey(c).isEmpty() ? "Sent to Anthropic through SunWhere's server: " : "Sent to Anthropic: ")
                + "the city, the days, the camera, your words and your plans, never where you are. Claude picks the places; every time and spot is worked out by the app. The microphones use "
                + "your phone's voice typing; the speaker key reads the plan aloud."), 12);
    }

    /**
     * 4.5 (owner: "let the AI show animation and tell the user more of what's happening, like finding places"): the scene,
     * then every step so far, done ones ticked, the one under way with what it is doing and how long it has taken.
     */
    private void renderWorking() {
        Context c = getContext();
        anim = new PlannerAnim(c, p, request != null && request.bodies == 1);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, Ui.dp(c, 168));
        al.topMargin = Ui.dp(c, 12);
        body.addView(anim, al);
        stepsBox = new LinearLayout(c);
        stepsBox.setOrientation(LinearLayout.VERTICAL);
        add(stepsBox, 8);
        fillSteps();
        add(Ui.note(c, p, Ui.Icon.CLOCK, "About a minute. Nothing is saved until Save the trip."), 14);
        TextView stop = Ui.button(c, p, "Stop", false);
        stop.setOnClickListener(v -> back());
        add(stop, 14);
    }

    /** The steps' rows, again (only they change while it works: the scene keeps moving). */
    private void fillSteps() {
        if (stepsBox == null) return;
        Context c = getContext();
        stepsBox.removeAllViews();
        elapsed = null;
        for (int i = 0; i < steps.size(); i++) {
            boolean now = i == steps.size() - 1;
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.TOP);
            android.widget.ImageView icon = new android.widget.ImageView(c);
            icon.setImageDrawable(Ui.icon(c, now ? Ui.Icon.CLOCK : Ui.Icon.CHECK, now ? p.accent : p.muted));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20));
            il.topMargin = Ui.dp(c, 2);
            il.setMarginEnd(Ui.dp(c, 10));
            row.addView(icon, il);
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(Ui.text(c, steps.get(i)[0] + (now ? "…" : ""), now ? 16 : 14.5f, now ? 700 : 500, now ? p.text : p.muted));
            if (!steps.get(i)[1].isEmpty() && (now || steps.get(i)[1].length() < 140)) {
                TextView more = Ui.text(c, steps.get(i)[1], 13, false, p.muted);
                LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2);
                ml.topMargin = Ui.dp(c, 2);
                words.addView(more, ml);
            }
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
            if (now) {
                elapsed = Ui.text(c, ((System.currentTimeMillis() - stepStarted) / 1000) + " s", 13, 600, p.muted);
                row.addView(elapsed);
            }
            row.setContentDescription(steps.get(i)[0] + (now ? ", under way. " : ", done. ") + steps.get(i)[1]);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = Ui.dp(c, i == 0 ? 4 : 12);
            stepsBox.addView(row, rl);
        }
        if (anim != null) anim.setStep(steps.size() - 1);   // 5.7: one stage a step, the city first
        main.removeCallbacks(tick);
        main.postDelayed(tick, 1000);
    }

    private void step(String words) {
        steps.add(new String[]{words, ""});
        stepStarted = System.currentTimeMillis();
        if (stage == WORKING) fillSteps();
        speak(words);
    }

    private void detail(String words) {
        if (steps.isEmpty()) return;
        steps.get(steps.size() - 1)[1] = words;
        if (stage == WORKING) fillSteps();
    }

    private void renderQuestion() {
        Context c = getContext();
        add(Ui.text(c, question.question, 18, 600, p.text), 20);
        final String[] pick = {question.options.isEmpty() ? "" : question.options.get(0)};
        if (!question.options.isEmpty()) {
            add(Ui.dropdown(c, p, "Your answer", question.options.toArray(new String[0]), 0, i -> pick[0] = question.options.get(i)), 12);
        }
        EditText own = field(question.options.isEmpty() ? "Your answer" : "Or say it in your words", "", false);
        add(withMic(own, question.question, false), 10);
        TextView go = Ui.button(c, p, "Go on", true);
        go.setOnClickListener(v -> {
            String a = own.getText().toString().trim();
            if (a.isEmpty()) a = pick[0];
            if (a.isEmpty()) {
                host.say("Choose or write an answer first.");
                return;
            }
            request.answers.add(new String[]{question.question, a});
            run(request);
        });
        add(go, 16);
    }

    private TextView saveKey() {
        Context c = getContext();
        String saveWords = editing ? "Save the changes" : "Save the trip";
        // 4.28.4 (audit: Save dimmed with no reason when no shot worked): with none, the landmarks can still be kept to plan
        // by hand; with nothing at all the key says so when tapped
        int toPlan = editing ? 0 : plan.leftOutIdeas.size();
        String saveLabel = !plan.shots.isEmpty() ? saveWords + " · " + plan.shots.size() + (plan.shots.size() == 1 ? " shot" : " shots")
                : toPlan > 0 ? saveWords + " · " + toPlan + " to plan by hand" : saveWords;
        TextView save = Ui.button(c, p, saveLabel, true);
        save.setAlpha(plan.shots.isEmpty() && toPlan == 0 ? 0.5f : 1f);
        save.setOnClickListener(v -> saveTrip());
        return save;
    }

    /** 6.16: the city's own zone was found (not the phone's stand-in). */
    private boolean zoneFound() {
        return request != null && request.tz != null && Zones.known(getContext(), request.lat, request.lon);
    }

    /** 6.16: "Times are Paris time, 1 h ahead of this phone.", or "" when the city keeps the phone's time. */
    private String zoneWords() {
        if (request == null || request.tz == null) return "";
        long at = request.firstDay;
        int diff = request.tz.getOffset(at) - TimeZone.getDefault().getOffset(at);
        if (diff == 0) return "";
        int min = Math.abs(diff) / 60000;
        String gap = min % 60 == 0 ? (min / 60) + " h" : (min / 60) + " h " + (min % 60) + " min";
        return "Times are " + Fmt.zoneName(request.tz) + ", " + gap + (diff > 0 ? " ahead of" : " behind") + " this phone.";
    }

    private void renderPlan() {
        Context c = getContext();
        String summary = (city.trim().isEmpty() ? "" : city.trim() + " · ") + Fmt.dayShort(c, firstDay, TimeZone.getDefault())
                + (days > 1 ? " to " + Fmt.dayShort(c, firstDay + (days - 1) * Spots.DAY, TimeZone.getDefault()) : "")
                + " · " + cameraNames(request);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView s = Ui.text(c, summary, 14, false, p.muted);
        row.addView(s, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView change = Ui.smallButton(c, p, "Change");
        change.setContentDescription("Change the form");
        change.setOnClickListener(v -> {                    // 5.10: the form, whether the plan is new or a trip's
            generation++;
            stage = FORM;
            render();
            scroll.scrollTo(0, 0);
        });
        row.addView(change);
        add(row, 6);
        // 6.16 (first-use review: Save the trip took 9 to 26 scrolls to reach): the main key also under the summary
        if (!plan.shots.isEmpty() || (!editing && !plan.leftOutIdeas.isEmpty())) add(saveKey(), 12);
        if (!plan.shots.isEmpty()) add(remindTick(), 4);
        String zw = zoneWords();
        if (!zw.isEmpty()) add(Ui.note(c, p, Ui.Icon.CLOCK, zw), 8);
        Trip.TripDef again = editing ? replacing(c) : null;
        if (again != null) add(Ui.note(c, p, Ui.Icon.TRIP, "Changing " + again.name + ": move or remove a shot below, or ask for more."), 8);
        if (!plan.note.isEmpty()) add(Ui.note(c, p, Ui.Icon.INFO, plan.note), 8);
        for (int k = 0; k < plan.busy.size(); k++) {          // 4.5: what their plans take, kept clear
            long[] b = plan.busy.get(k);
            add(Ui.note(c, p, Ui.Icon.CLOCK, "Kept clear: " + (plan.busyWhat.get(k).isEmpty() ? "your plan" : plan.busyWhat.get(k)) + ", "
                    + Fmt.dayShort(c, b[0], request.tz) + " " + Fmt.time(c, b[0], request.tz) + " to " + Fmt.time(c, b[1], request.tz) + "."), 4);
        }
        if (plan.shots.isEmpty()) add(Ui.note(c, p, Ui.Icon.WARNING, "No shot works on these days. Try more days, or other words."), 14);
        // 4.11 (owner: "make the shots to be in time order, not split by moon or sun"): one list, a heading per day
        String lastDay = "";
        for (Planner.Shot shot : plan.byTime()) {
            String day = Planner.date(shot.spot().timeMs, request.tz);
            if (!day.equals(lastDay)) {
                lastDay = day;
                TextView dh = Ui.text(c, Fmt.day(c, shot.spot().timeMs, request.tz), 17, 700, p.text);
                dh.setContentDescription("Day: " + dh.getText());
                add(dh, 20);
            }
            addShot(shot);
        }
        if (!plan.leftOut.isEmpty()) {
            add(Ui.text(c, "Left out", 15, 700, p.text), 20);
            // 4.28.4 (audit: Left out said the Roman Theatre line three times): the same landmark for the same reason once
            java.util.Set<String> said = new java.util.HashSet<>();
            for (String[] lo : plan.leftOut)
                if (said.add((lo[0] + "|" + lo[1]).toLowerCase(Locale.ROOT))) add(Ui.note(c, p, Ui.Icon.INFO, lo[0] + ": " + lo[1] + "."), 6);
            add(Ui.note(c, p, Ui.Icon.TRIP, "Saving keeps them in the trip under To plan, to plan by hand."), 6);
        }

        add(Ui.text(c, "Change it by asking", 15, 700, p.text), 22);
        EditText ask = field(editing ? "Add a moon shot, drop a shot, two more sunsets…"
                : "Swap a sunrise for a sunset, add a moon shot, closer to the old town…", "", true);
        add(withMic(ask, "What should change?", false), 4);
        TextView redo = Ui.button(c, p, "Change the plan", false);
        redo.setOnClickListener(v -> {
            String words = ask.getText().toString().trim();
            if (words.isEmpty()) {
                host.say("Say what to change first.");
                return;
            }
            List<Planner.Idea> before = new ArrayList<>();
            for (Planner.Shot sh : plan.shots) before.add(sh.idea);
            start(words, before);
        });
        add(redo, 8);
        add(saveKey(), 18);
        add(Ui.note(c, p, Ui.Icon.HILL, "Worked out on level ground, like the Shot planner. Open a saved shot to count the hills and buildings."), 10);
        // 4.20 (owner: "allow debugging in the AI planner"): what Claude was asked and how the app worked it out
        TextView debug = Ui.smallButton(c, p, "Debug the plan");
        debug.setContentDescription("Debug the plan: what Claude was asked, its answer, and the app's working");
        debug.setOnClickListener(v -> {
            stage = DEBUG;
            render();
            scroll.scrollTo(0, 0);
        });
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.dp(c, 14);
        body.addView(debug, dl);
    }

    /** 6.39: a saved trip's shots are reminded (5.0): kept as last ticked. */
    private boolean remindAll() { return prefs.getBoolean("plan_remind", true); }

    /**
     * 6.39 (Ali, every run: "reminders set on shots I never set"): 5.0's reminders are said before Save the trip, as a box
     * to tick (ticked at first), not after it in the bar.
     */
    private View remindTick() {
        Context c = getContext();
        boolean on = remindAll();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(c, 48));
        FrameLayout box = new FrameLayout(c);
        box.setBackground(Ui.shape(c, on ? p.accent : 0, on ? 0 : p.muted, 6, false));
        if (on) {
            android.widget.ImageView tick = new android.widget.ImageView(c);
            tick.setImageDrawable(Ui.icon(c, Ui.Icon.CHECK, p.ink));
            box.addView(tick, new FrameLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16), Gravity.CENTER));
        }
        row.addView(box, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
        TextView t = Ui.text(c, "Remind me 30 minutes before each shot", 14, 500, p.text);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(c, 10));
        row.addView(t, tl);
        Ui.pressable(row);
        row.setContentDescription("Remind me 30 minutes before each shot, " + (on ? "ticked" : "not ticked"));
        row.setOnClickListener(v -> {
            prefs.edit().putBoolean("plan_remind", !on).apply();
            render();
        });
        return row;
    }

    /** 4.20: the plan laid bare: each shot's numbers, the app's working, the prompt and Claude's answer; and Ask Claude. */
    private void renderDebug() {
        Context c = getContext();
        add(Ui.text(c, "Debug the plan", 17, 700, p.text), 6);
        EditText q = field("Why is the Alamillo shot 2 km away?", "", true);
        add(withMic(q, "Ask Claude about the plan", false), 8);
        LinearLayout keys = new LinearLayout(c);
        TextView ask = Ui.button(c, p, "Ask Claude", true);
        ask.setOnClickListener(v -> {
            String words = q.getText().toString().trim();
            if (words.isEmpty()) {
                host.say("Type or say a question first.");
                return;
            }
            askDebug(words);
        });
        keys.addView(ask, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView copy = Ui.button(c, p, "Copy all", false);
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("SunWhere plan", debugText()));
            host.say("Copied: the plan's working, the prompt and Claude's answer.");
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginStart(Ui.dp(c, 8));
        keys.addView(copy, cl);
        add(keys, 8);
        for (String[] qa : debugQa) {
            add(Ui.text(c, qa[0], 14, 700, p.text), 14);
            TextView a = Ui.text(c, qa[1].isEmpty() ? "Claude is reading the plan…" : qa[1], 14, false, qa[1].isEmpty() ? p.muted : p.text);
            a.setTextIsSelectable(true);
            add(a, 4);
        }
        TextView t = Ui.text(c, debugText(), 11, false, p.text);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        add(t, 18);
    }

    private void askDebug(String question) {
        Context app = getContext().getApplicationContext();
        String key = Covers.key(app, Covers.CLAUDE);
        String context = debugText();
        List<String[]> history = new ArrayList<>();
        for (String[] qa : debugQa) if (!qa[1].isEmpty()) history.add(qa.clone());
        String[] entry = {question, ""};
        debugQa.add(entry);
        render();
        new Thread(() -> {
            String answer;
            try {
                answer = Planner.debugAsk(key, context, history, question);
                if (answer.isEmpty()) answer = "(Claude said nothing.)";
            } catch (Throwable e) {
                answer = Planner.reason(e);
            }
            final String said = answer;
            main.post(() -> {
                entry[1] = said;
                if (stage == DEBUG) render();
                speak(said);
            });
        }, "planner-debug").start();
    }

    /** Everything about the plan as plain text: the request, each shot now, the working at planning, the prompt, the answer. */
    private String debugText() {
        Context c = getContext();
        StringBuilder b = new StringBuilder();
        double[] cam = request.range();
        b.append(String.format(java.util.Locale.US, "REQUEST\n%s · %d days from %s · %s (%.0f–%.0f mm full frame) · %s\n",
                city, days, Planner.date(request.firstDay, request.tz), cameraNames(request), cam[0], cam[1],
                request.drone ? "drone" : "on foot"));
        b.append("\nSHOTS NOW\n");
        for (Planner.Shot s : plan.byTime()) {
            double[] lens = Planner.lenses(s.idea, cam);
            Spots.Ask a = Planner.ask(s.idea, lens);
            b.append(Planner.traceAsk(s.idea, lens, a, a.works())).append("\n  → ")
                    .append(Planner.date(s.spot().timeMs, request.tz)).append(' ').append(Fmt.time(c, s.spot().timeMs, request.tz))
                    .append(": ").append(Planner.traceSpot(s)).append(" (").append(s.days.size()).append(" days work)\n");
        }
        if (!plan.trace.isEmpty()) b.append("\nWORKING AT PLANNING\n").append(String.join("\n", plan.trace)).append('\n');
        b.append("\nPROMPT SENT TO CLAUDE\n").append(Planner.lastPrompt.isEmpty() ? "(none kept: made before this start of the app)" : Planner.lastPrompt);
        b.append("\n\nCLAUDE'S ANSWER\n").append(Planner.lastAnswer.isEmpty() ? "(none kept)" : Planner.lastAnswer);
        return b.toString();
    }

    /** One shot: when, the subject, how; Another day and Remove. */
    private void addShot(Planner.Shot shot) {
        Context c = getContext();
        TimeZone tz = request.tz;
        Spots.Spot sp = shot.spot();
        Planner.Idea i = shot.idea;
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 10));
        card.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        addPhoto(card, i);
        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        // the time, with the body drawn before it in its colour (the list is no longer split by sun and moon)
        LinearLayout when = new LinearLayout(c);
        when.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView bi = new android.widget.ImageView(c);
        bi.setImageDrawable(Ui.icon(c, i.moon ? Ui.Icon.MOON : Ui.Icon.SUN, bodyColour(i.moon)));
        when.addView(bi, new LinearLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16)));
        TextView wt = Ui.text(c, (i.moon ? "Moon · " : "Sun · ") + Fmt.time(c, sp.timeMs, tz), 13, 600, bodyColour(i.moon));
        LinearLayout.LayoutParams wtl = new LinearLayout.LayoutParams(-2, -2);
        wtl.setMarginStart(Ui.dp(c, 6));
        when.addView(wt, wtl);
        View mark = Ui.horizonMark(c, p, sp.alt, i.moon);   // 4.31 Almanac: the horizon mark in place of the body's icon
        if (mark != null) {
            bi.setVisibility(View.GONE);
            wtl.setMarginStart(0);
            Ui.figures(c, wt, 500);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20));
            ml.setMarginStart(Ui.dp(c, 8));
            when.addView(mark, ml);
        }
        words.addView(when);
        words.addView(Ui.text(c, i.name, 17, 700, p.text));
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.IconButton remove = new Ui.IconButton(c, p, Ui.Icon.TRASH, "Remove " + i.name);
        remove.setOnClickListener(v -> {
            plan.shots.remove(shot);
            render();
        });
        Ui.IconButton edit = new Ui.IconButton(c, p, Ui.Icon.EDIT, "Edit " + i.name);
        edit.setOnClickListener(v -> openEdit(shot, false));
        if (!i.street) top.addView(edit);           // 5.8: a street has no heights or distance to edit: its line is the shot
        top.addView(remove);
        card.addView(top);
        // 6.38 (Ali: "Just on top · 0.6x on My phone" read as jargon): a sentence about the body, then the lens
        String sits = (i.moon ? "The moon " : "The sun ") + (i.street ? "straight down the street" : i.behindYou ? "behind you, lighting it"
                : i.sits == Spots.HORIZON ? "on the horizon behind it" : i.sits == Spots.MIDDLE ? "behind its middle"
                : i.sits == Spots.HEIGHT ? "behind it" : "just above its top");
        // 4.8: which camera, and its own setting (a phone's zoom, or the length on that camera's sensor)
        Cameras.Camera which = Cameras.forLens(request.cameras, shot.lens);
        String lens = which == null ? Math.round(shot.lens) + " mm (" + Spots.phoneZoom(shot.lens) + ")" : which.say(shot.lens);
        // 4.30: the same words as Your shot and a trip's card (Fmt.shotLine), then how it is framed
        String detail = Fmt.shotLine(i.moon, sp.rises, sp.alt, sp.lit, sp.dist, "") + "\n" + sits + " · " + lens;
        TextView d = Ui.text(c, detail, 13.5f, false, p.text);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
        dl.topMargin = Ui.dp(c, 4);
        card.addView(d, dl);
        // 6.39: the height is said only when Claude guessed it (a tap sets it); Edit has it always
        if (!i.street && "estimate".equals(i.heightFrom)) {
            Ui.Note ht = Ui.note(c, p, Ui.Icon.HEIGHT, "Height " + Math.round(i.height) + " m is Claude's guess. Tap to set it.").color(p.bad);
            ht.setContentDescription("Set the height of " + i.name);
            ht.setOnClickListener(v -> askHeight(shot));
            LinearLayout.LayoutParams hl2 = new LinearLayout.LayoutParams(-1, -2);
            hl2.topMargin = Ui.dp(c, 4);
            card.addView(ht, hl2);
        }
        // 4.22: the forecast at the shot's hour (up to 16 days ahead), live
        Ui.Note sky = Weather.note(c, p, i.lat, i.lon, sp.timeMs, tz, i.moon, p.muted);
        LinearLayout.LayoutParams skl = new LinearLayout.LayoutParams(-1, -2);
        skl.topMargin = Ui.dp(c, 4);
        card.addView(sky, skl);
        addSpotCheck(card, shot);
        if (i.fromPlan) {                        // 4.5: one of their own plans
            boolean onDay = !i.day.isEmpty() && i.day.equals(Planner.date(sp.timeMs, tz));
            TextView mine = Ui.text(c, onDay ? "From your plans · the day you are there" : "From your plans", 12.5f, 700, p.accent);
            LinearLayout.LayoutParams ml2 = new LinearLayout.LayoutParams(-1, -2);
            ml2.topMargin = Ui.dp(c, 4);
            card.addView(mine, ml2);
        }
        if (!i.why.isEmpty()) {
            // 5.26 (owner: "this paragraph is important to show, it must not be hidden as an info bubble"): the picture
            // Claude has in mind, in full (4.14 had made it one line, the rest in a bubble); kept on the trip's card
            TextView why = Ui.text(c, i.why, 14, 400, p.text);
            why.setLineSpacing(Ui.dp(c, 2), 1f);
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
            wl.topMargin = Ui.dp(c, 8);
            card.addView(why, wl);
        }
        // 6.39: the other side of the day, another day and the height are Edit's first choices (4.30); a street, which has
        // no Edit, keeps them here
        if (i.street) {
            // 4.4 (owner: "reschedule a shot in the plan"): the other side of the day, another day of the trip, or any date
            double[] cam = request.range();
            // the sides named by the height, as everywhere (3.25, B-11): Sunset and Sunrise when low, else going down / up
            String[] sideNames = !Fmt.low(sp.alt) ? new String[]{"Going down", "Going up"}
                    : i.moon ? new String[]{"Moonset", "Moonrise"} : new String[]{"Sunset", "Sunrise"};
            LinearLayout sides = Ui.segmented(c, p, sideNames,
                    sp.rises ? 1 : 0, k -> {
                        if ((k == 1) == shot.spot().rises) return;
                        if (!Planner.switchSide(shot, k == 1, request.firstDay, request.days, cam)) {
                            host.say("The " + (i.moon ? "moon" : "sun") + (k == 1 ? " going up" : " going down")
                                    + " never gives this shot of " + i.name + " on your days.");
                            render();
                            return;
                        }
                        rescheduled(shot);
                    });
            LinearLayout.LayoutParams sl2 = new LinearLayout.LayoutParams(-1, -2);
            sl2.topMargin = Ui.dp(c, 8);
            sl2.setMarginEnd(Ui.dp(c, 4));
            card.addView(sides, sl2);
            String[] other = new String[shot.days.size() + 1];
            for (int k = 0; k < shot.days.size(); k++) other[k] = Fmt.whenShort(c, shot.days.get(k).timeMs, tz);
            other[shot.days.size()] = "Any day of the trip…";   // 5.12: never a day off the trip
            LinearLayout pick = Ui.dropdown(c, p, "Another day", other, shot.pick, k -> {
                if (k == shot.days.size()) {
                    pickAnyDate(shot, cam);
                    return;
                }
                Planner.pickDay(shot, k, cam);
                rescheduled(shot);
            });
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
            pl.topMargin = Ui.dp(c, 8);
            pl.setMarginEnd(Ui.dp(c, 4));
            card.addView(pick, pl);
        }
        card.setContentDescription(i.name + ", " + Fmt.whenShort(c, sp.timeMs, tz));
        add(card, 10);
    }

    /**
     * 4.11 (owner: "each shot to show the landmark, from a real picture, somewhat consistent"): the landmark's photo across
     * the top of its card, 16:9, every one cut and graded alike ({@link Landmarks}), with its credit on it. While it is
     * found a quiet panel holds its place; with none to be had (offline, or no free photo) the card has none.
     */
    private void addPhoto(LinearLayout card, Planner.Idea i) {
        Context c = getContext();
        Landmarks.Photo have = Landmarks.now(c, i);
        if (have == null && (!Landmarks.enabled || failedPhotos.contains(Landmarks.key(i)))) return;
        FrameLayout box = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(width * Landmarks.H / Landmarks.W, MeasureSpec.EXACTLY));
            }
        };
        box.setBackground(Ui.shape(c, p.raised, 0, 10, false));
        box.setClipToOutline(true);
        android.widget.ImageView img = new android.widget.ImageView(c);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        img.setContentDescription("Photo of " + i.name);
        box.addView(img, new FrameLayout.LayoutParams(-1, -1));
        TextView credit = Ui.text(c, "", 10, 500, 0xFFFFFFFF);
        credit.setShadowLayer(Ui.dp(c, 3), 0, 0, 0xCC000000);
        credit.setSingleLine(true);
        credit.setEllipsize(android.text.TextUtils.TruncateAt.END);
        credit.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), Ui.dp(c, 5));
        box.addView(credit, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.setMarginEnd(Ui.dp(c, 4));
        bl.bottomMargin = Ui.dp(c, 10);
        card.addView(box, bl);
        // 5.25 (owner: "request new photos for the attractions when I long press their photos"): hold for another
        box.setOnLongClickListener(v -> {
            Landmarks.offerAnother((android.app.Activity) c, p, i.name, i.wiki, Places.cleanCity(request.city), i.lat, i.lon,
                    false, host::say, ph -> {
                        img.setImageBitmap(ph.bitmap);
                        credit.setText(ph.credit);
                    });
            return true;
        });
        if (have != null) {
            img.setImageBitmap(have.bitmap);
            credit.setText(have.credit);
            return;
        }
        final String k = Landmarks.key(i);
        Landmarks.get(c, i, Places.cleanCity(request.city), ph -> {
            if (ph == null) {
                failedPhotos.add(k);
                if (box.getParent() != null) ((android.view.ViewGroup) box.getParent()).removeView(box);
                return;
            }
            img.setImageBitmap(ph.bitmap);
            credit.setText(ph.credit);
        });
    }

    /** 4.11.1: what each spot was found to be (problem words, or "" for fine), by landmark and moment. */
    private final java.util.Map<String, String> spotChecked = new java.util.HashMap<>();
    private static final java.util.concurrent.ExecutorService CHECKS = java.util.concurrent.Executors.newSingleThreadExecutor();

    /**
     * 4.11.1 (owner: "the app is still suggesting places in the water"): the plan's own spots are checked as it is made,
     * but Sunset / Sunrise, Another day, Any date and Height pick new ones here. Each card's spot is checked in the
     * background (on land, not in a building, nothing hiding the subject) and a problem is said in red on the card.
     */
    private void addSpotCheck(LinearLayout card, Planner.Shot shot) {
        if (request.drone || !Ground.enabled) return;
        Context c = getContext();
        Spots.Spot sp = shot.spot();
        final String k = Landmarks.key(shot.idea) + "@" + sp.timeMs;
        Ui.Note warn = Ui.note(c, p, Ui.Icon.WARNING, "").color(p.bad).size(13, 600);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.topMargin = Ui.dp(c, 6);
        card.addView(warn, wl);
        // 5.14 (owner: "make the AI planner respect ignored buildings too"): the cover can be overruled here as well
        final Planner.Idea idea = shot.idea;
        TextView ign = Ui.button(c, p, "Ignore this building", false);
        ign.setContentDescription("Ignore this building: it does not hide " + idea.name);
        ign.setVisibility(View.GONE);
        ign.setOnClickListener(v -> {
            Buildings.setIgnored(getContext(), idea.lat, idea.lon, true);
            spotChecked.clear();
            render();
            host.say("Buildings in the way of " + idea.name + " are ignored.");
        });
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2);
        il.topMargin = Ui.dp(c, 6);
        card.addView(ign, il);
        String known = spotChecked.get(k);
        if (known != null) {
            show(warn, known);
            ign.setVisibility(known.startsWith("A building") ? View.VISIBLE : View.GONE);
            return;
        }
        warn.setVisibility(View.GONE);
        final Context app = c.getApplicationContext();
        CHECKS.execute(() -> {
            String words;
            try {
                words = Planner.problem(app, idea, sp);
            } catch (RuntimeException e) {
                words = null;
            }
            final String w = words == null ? "" : words;
            new Handler(Looper.getMainLooper()).post(() -> {
                spotChecked.put(k, w);
                show(warn, w);
                ign.setVisibility(w.startsWith("A building") ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void show(Ui.Note warn, String problem) {
        if (problem.isEmpty()) {
            warn.setVisibility(View.GONE);
            return;
        }
        String w = problem.endsWith(".") ? problem.substring(0, problem.length() - 1) : problem;
        warn.setText(w + ": pick another day, or the other side of the day.");
        warn.setContentDescription(warn.text.getText());
        warn.setVisibility(View.VISIBLE);
    }

    /** Landmarks with no photo this visit, so their cards stop holding a place for one. */
    private final java.util.Set<String> failedPhotos = new java.util.HashSet<>();

    /** A shot moved: the plan again, and a word when it now shares its hour with another (you cannot be at both). */
    private void rescheduled(Planner.Shot shot) {
        render();
        Planner.Shot other = Planner.clash(plan, shot);
        if (other != null) host.say(shot.idea.name + " is now within 90 minutes of " + other.idea.name + ": you cannot be at both.");
        else host.say(shot.idea.name + ": " + Fmt.whenShort(getContext(), shot.spot().timeMs, request.tz) + ".");
    }

    /** 4.7: type the subject's real height; the shot is worked out again for it. */
    private void askHeight(Planner.Shot shot) {
        Context c = getContext();
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        f.setSingleLine(true);
        f.setText(String.valueOf(Math.round(shot.idea.height)));
        f.setSelectAllOnFocus(true);
        FrameLayout wrap = new FrameLayout(c);
        int pad = Ui.dp(c, 20);
        wrap.setPadding(pad, Ui.dp(c, 4), pad, 0);
        wrap.addView(f);
        new AlertDialog.Builder(c, p.night ? AlertDialog.THEME_DEVICE_DEFAULT_DARK : AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Height of " + shot.idea.name)
                .setMessage("In metres, to the roof or the tip. The distance is worked out from it, so a wrong height puts you in the wrong place.")
                .setView(wrap)
                .setPositiveButton("Set", (d, w) -> {
                    double m;
                    try {
                        m = Double.parseDouble(f.getText().toString().trim().replace(',', '.'));
                    } catch (NumberFormatException e) {
                        return;
                    }
                    if (m < 1 || m > 9000) {
                        host.say("A height is 1 to 9000 metres.");
                        return;
                    }
                    double[] cam = request.range();
                    double was = shot.spot().dist;
                    if (!Planner.setHeight(shot, m, request.firstDay, request.days, cam)) {
                        host.say("At " + Math.round(m) + " m nothing works on your days for " + shot.idea.name + ". Try Sunset / Sunrise or Any date.");
                        render();
                        return;
                    }
                    render();
                    host.say(shot.idea.name + ": " + Math.round(m) + " m. Distance " + Fmt.distance(was) + " → " + Fmt.distance(shot.spot().dist) + ".");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Any date (4.4): the shot that day, on its side of the day. 5.12 (owner: "the applicable date was outside my trip
     * days"): only a day of the trip (a shot off its days left the trip's book); to go further, change the trip's days.
     */
    private LinearLayout.LayoutParams segL2() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), 12);
        return l;
    }

    private void pickAnyDate(Planner.Shot shot, double[] cam) {
        Calendar k = Calendar.getInstance(request.tz);
        k.setTimeInMillis(shot.spot().timeMs);
        DatePickerDialog d = new DatePickerDialog(getContext(), (v, y, mo, dd) -> {
            Calendar day = Calendar.getInstance(request.tz);
            day.clear();
            day.set(y, mo, dd, 0, 0, 0);
            if (!Planner.onDate(shot, day.getTimeInMillis(), cam)) {
                host.say("That day the " + Planner.body(shot.idea) + " does not stand that way for " + shot.idea.name + ".");
                render();
                return;
            }
            rescheduled(shot);
        }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH));
        long today = Planner.midnight(System.currentTimeMillis(), TimeZone.getDefault());
        long tripEnd = request.firstDay + request.days * Spots.DAY - 1;
        d.getDatePicker().setMinDate(Math.min(tripEnd, Math.max(today, request.firstDay)));
        d.getDatePicker().setMaxDate(tripEnd);
        d.setTitle("A day of the trip");
        d.setOnCancelListener(x -> render());
        d.show();
    }

    private static String cameraNames(Planner.Request r) {
        if (r.cameras.isEmpty()) return r.camera == null ? "phone" : r.camera.name;
        StringBuilder b = new StringBuilder();
        for (Cameras.Camera c : r.cameras) b.append(b.length() > 0 ? " + " : "").append(c.name);
        return b.toString();
    }

    private static List<Cameras.Camera> pick(List<Cameras.Camera> cams, List<Integer> set) {
        List<Cameras.Camera> out = new ArrayList<>();
        for (int i : set) if (i >= 0 && i < cams.size()) out.add(cams.get(i));
        return out;
    }

    /** The body's own colour (amber sun, violet moon, as in Saved), in this design and theme. */
    private int bodyColour(boolean moon) {
        return Ui.accentColor(Ui.ACCENT_FOLLOW, moon, p.night, p.design);
    }

    // ---- the form's dialogs ----

    /**
     * 6.38 (Ali, 6.37 round 2: "starting next week" took four tries in a date picker): the usual first days in a list,
     * then the picker.
     */
    private void quickDate() {
        if (!(getContext() instanceof android.app.Activity)) { pickDate(); return; }
        TimeZone tz = TimeZone.getDefault();
        long today = Planner.midnight(System.currentTimeMillis(), tz);
        Calendar k = Calendar.getInstance(tz);
        k.setTimeInMillis(today);
        int dow = k.get(Calendar.DAY_OF_WEEK);
        int toSat = (Calendar.SATURDAY - dow + 7) % 7;
        if (toSat == 0) toSat = 7;
        int toMon = (Calendar.MONDAY - dow + 7) % 7;
        if (toMon == 0) toMon = 7;
        long[] days = {plusDays(today, 1, tz), plusDays(today, toSat, tz), plusDays(today, toMon, tz), plusDays(today, toMon + 7, tz)};
        String[] heads = {"Tomorrow", "This weekend", "Next week", "In two weeks"};
        String[] names = new String[days.length + 1];
        for (int i = 0; i < days.length; i++)
        {
            String d = Fmt.weekday(getContext(), days[i], tz);
            String when = (d.isEmpty() ? "" : d.substring(0, Math.min(3, d.length())) + ", ") + Fmt.dayShort(getContext(), days[i], tz);
            // "Tomorrow · Tomorrow" (Ali, round 3): a near day says its name once
            names[i] = when.equals(heads[i]) ? heads[i] : heads[i] + " · " + when;
        }
        names[days.length] = "Pick a date…";
        PickSheet.open((android.app.Activity) getContext(), p, "First day", names, null, -1, which -> {
            if (which < 0) return;
            if (which >= days.length) { pickDate(); return; }
            firstDay = days[which];
            saveForm();
            render();
        });
    }

    private static long plusDays(long midnight, int n, TimeZone tz) {
        Calendar k = Calendar.getInstance(tz);
        k.setTimeInMillis(midnight);
        k.add(Calendar.DAY_OF_MONTH, n);
        return k.getTimeInMillis();
    }

    private void pickDate() {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(firstDay);
        DatePickerDialog d = new DatePickerDialog(getContext(), (v, y, mo, dd) -> {
            Calendar n = Calendar.getInstance();
            n.set(y, mo, dd, 0, 0, 0);
            n.set(Calendar.MILLISECOND, 0);
            firstDay = n.getTimeInMillis();
            saveForm();
            render();
        }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH));
        d.getDatePicker().setMinDate(Planner.midnight(System.currentTimeMillis(), TimeZone.getDefault()));
        d.show();
    }

    /** A camera, new ({@code index} -1) or saved: a phone's zooms, or a sensor and lenses. */
    private void editCamera(int index) {
        CameraDialog.show(getContext(), p, index, host::say, this::render);
    }

    // ---- making the plan ----

    private void start(String change) { start(change, null); }

    private void start(String change, List<Planner.Idea> before) {
        Context c = getContext();
        error = null;
        if (city.trim().isEmpty()) {
            error = "Write the city first.";
            stage = FORM;
            render();
            return;
        }
        if (!Covers.online(c) && Planner.fake == null) {
            error = "The Trip planner needs a network. Saved shots work without one.";
            stage = FORM;
            render();
            return;
        }
        if (Planner.fake == null && Covers.key(c, Covers.CLAUDE).isEmpty()) {
            Covers.askKey(c, p, () -> start(change, before), false);
            return;
        }
        List<Cameras.Camera> cams = Cameras.load(c);
        List<Integer> chosen = Cameras.chosenSet(c, cams.size());
        Planner.Request r = new Planner.Request();
        r.city = city.trim();
        r.days = days;
        r.cameras = cams.isEmpty() ? new ArrayList<>(java.util.Collections.singletonList(Cameras.usualPhone())) : pick(cams, chosen);
        r.camera = r.cameras.get(0);
        r.bodies = bodies;
        r.drone = drone;
        r.wishes = wishes;
        r.plans = plans == null ? "" : plans;
        r.change = change;
        r.before = before;
        if (change != null && request != null) r.answers.addAll(request.answers);
        request = r;
        run(r);
    }

    private void run(Planner.Request r) {
        Context app = getContext().getApplicationContext();
        String key = Covers.key(app, Covers.CLAUDE);
        int gen = ++generation;
        stage = WORKING;
        steps.clear();
        render();
        step("Finding " + r.city + " on the map");
        long first = firstDay;
        new Thread(() -> {
            Object out;
            try {
                if (r.lat == 0 && r.lon == 0) {
                    List<Places.Place> found = Planner.fake != null ? null : Places.searchNow(r.city, null);
                    if (found != null && !found.isEmpty()) {
                        r.lat = found.get(0).lat;
                        r.lon = found.get(0).lon;
                    } else if (Planner.fake == null) {
                        throw new IllegalStateException(found == null ? "The city could not be looked up (no network?)."
                                : "No place called " + r.city + " was found. Try its name in English.");
                    }
                    TimeZone tz = Planner.fake != null ? null : Zones.fetchNow(app, r.lat, r.lon);
                    r.tz = tz == null ? TimeZone.getDefault() : tz;
                    // 6.25 (review B13: "Its time zone: Etc/UTC"): the zone said by its place, and a failed look-up said
                    String zw = tz == null ? "Times are in this phone's time zone (the city's could not be looked up)."
                            : "Times are " + r.city + " time.";
                    main.post(() -> { if (gen == generation) detail(zw); });
                }
                // the first day as the phone's calendar shows it, from midnight where the city is
                Calendar phone = Calendar.getInstance();
                phone.setTimeInMillis(first);
                Calendar there = Calendar.getInstance(r.tz);
                there.clear();
                there.set(phone.get(Calendar.YEAR), phone.get(Calendar.MONTH), phone.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
                r.firstDay = there.getTimeInMillis();
                out = Planner.plan(app, key, r, new Planner.Progress() {
                    @Override public void step(String words) {
                        main.post(() -> { if (gen == generation) PlannerScreen.this.step(words); });
                    }
                    @Override public void detail(String words) {
                        main.post(() -> { if (gen == generation) PlannerScreen.this.detail(words); });
                    }
                });
            } catch (Throwable e) {
                if (!(e instanceof IllegalStateException) && !Covers.expected(e)) CrashLog.caught(app, "planner", e);
                out = e;
            }
            final Object result = out;
            main.post(() -> {
                if (gen != generation) return;
                main.removeCallbacks(tick);
                if (result instanceof Planner.Plan) {
                    Planner.Plan was = plan;
                    plan = (Planner.Plan) result;
                    if (editing && was != null) keepShots(was, plan);
                    stage = PLAN;
                    speak(spoken(plan));
                } else if (result instanceof Planner.Answer) {
                    question = (Planner.Answer) result;
                    if (question.question.isEmpty()) {
                        error = question.note.isEmpty() ? "Claude gave no ideas. Try other words." : question.note;
                        stage = FORM;
                        speak(error);
                    } else {
                        stage = QUESTION;
                        speak(question.question + (question.options.isEmpty() ? "" : " " + String.join(", or ", question.options) + "?"));
                    }
                } else {
                    Throwable e = (Throwable) result;
                    error = e instanceof IllegalStateException ? e.getMessage() : Planner.reason(e);
                    stage = FORM;
                    speak(error);
                }
                render();
                scroll.scrollTo(0, 0);
            });
        }, "planner").start();
    }

    /** 4.20: a plan asked again while a trip is changed: a shot of the same subject stays that shot, on the day it had. */
    private static void keepShots(Planner.Plan was, Planner.Plan now) {
        for (Planner.Shot n : now.shots) for (Planner.Shot o : was.shots) {
            if (o.lineId == null || !o.idea.name.equalsIgnoreCase(n.idea.name)) continue;
            boolean taken = false;
            for (Planner.Shot m : now.shots) taken |= o.lineId.equals(m.lineId);
            if (taken) continue;
            n.lineId = o.lineId;
            for (int k = 0; k < n.days.size(); k++) if (Math.abs(n.days.get(k).timeMs - o.spot().timeMs) < 3600000L) n.pick = k;
            break;
        }
    }

    /** The plan in a few spoken sentences: how many shots, then the first three, when and where. */
    private String spoken(Planner.Plan p) {
        Context c = getContext();
        if (p.shots.isEmpty()) return "No shot works on these days. Try more days, or other words.";
        int sun = p.group(false).size(), moon = p.group(true).size();
        StringBuilder b = new StringBuilder("Your plan is ready: ");
        if (sun > 0) b.append(sun).append(sun == 1 ? " sun shot" : " sun shots");
        if (sun > 0 && moon > 0) b.append(" and ");
        if (moon > 0) b.append(moon).append(moon == 1 ? " moon shot" : " moon shots");
        b.append(". ");
        List<Planner.Shot> all = new ArrayList<>(p.shots);
        all.sort((x, y) -> Long.compare(x.spot().timeMs, y.spot().timeMs));
        for (int i = 0; i < Math.min(3, all.size()); i++) {
            Planner.Shot s = all.get(i);
            b.append(i == 0 ? "First, " : i == 1 ? "Then " : "And ").append(s.idea.name).append(", ")
                    .append(Fmt.day(c, s.spot().timeMs, request.tz)).append(" at ").append(Fmt.time(c, s.spot().timeMs, request.tz))
                    .append(", ").append(Fmt.distance(s.spot().dist)).append(" away. ");
        }
        if (!p.leftOut.isEmpty()) b.append(p.leftOut.size()).append(p.leftOut.size() == 1 ? " idea was left out." : " ideas were left out.");
        return b.toString();
    }

    /**
     * 4.20 (owner: "it should allow me to move the shot to a different day, or sunset or sunrise, or delete or add more
     * shots using AI"): the trip's shots as the plan, each with its keys (Another day, Sunset / Sunrise, Height, Remove);
     * Change it by asking adds or changes shots with Claude; Save the changes keeps each shot's id.
     */
    /** The city a trip is in: its shots' city most named, else its name without the dates ("Dubai, Dec 2 to 4" is Dubai). */
    static String tripCity(Context c, Trip.TripDef t) {
        java.util.Map<String, Integer> n = new java.util.HashMap<>();
        String best = null;
        for (Trip.Line l : Trip.loadLines(c)) {
            if (!Trip.holds(t, l) || l.city == null || l.city.trim().isEmpty()) continue;
            int k = n.merge(l.city.trim(), 1, Integer::sum);
            if (best == null || k > n.get(best)) best = l.city.trim();
        }
        if (best != null) return best;
        String name = t.name == null ? "" : t.name.trim();
        int comma = name.indexOf(',');
        return comma > 0 ? name.substring(0, comma).trim() : name;
    }

    private void openTrip(Trip.TripDef t) {
        Context c = getContext();
        List<Cameras.Camera> cams = Cameras.load(c);
        // 5.10 (owner: the plan of a Dubai trip said "Marakesh", the city last typed in the form): the trip's own city
        city = tripCity(c, t);
        Planner.Request r = new Planner.Request();
        r.city = city.trim();
        r.days = t.days;
        r.firstDay = t.start;
        r.cameras = cams.isEmpty() ? new ArrayList<>(java.util.Collections.singletonList(Cameras.usualPhone()))
                : pick(cams, Cameras.chosenSet(c, cams.size()));
        r.camera = r.cameras.get(0);
        r.bodies = bodies;
        r.drone = drone;
        r.wishes = wishes;
        r.plans = plans == null ? "" : plans;
        Planner.Plan pl = new Planner.Plan();
        long end = t.start + t.days * Spots.DAY;
        List<Trip.Line> lines = new ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c)) if (l.timeMs > 0 && Trip.holds(t, l)) lines.add(l);   // 4.25: its own
        lines.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        double lat = 0, lon = 0;
        for (Trip.Line l : lines) {
            String json = prefs.getString("plan_idea_" + l.id, "");
            if (r.tz == TimeZone.getDefault() && !json.isEmpty()) {
                try {
                    r.tz = TimeZone.getTimeZone(new org.json.JSONObject(json).optString("tz", TimeZone.getDefault().getID()));
                } catch (org.json.JSONException ignored) {
                }
            }
            Planner.Shot s = Planner.fromLine(l, Planner.kept(json), t.start, t.days, r.range(), r.drone);
            if (s == null) {
                pl.leftOut.add(new String[]{l.name, "it could not be worked out again on the trip's days: kept as it was"});
                unrebuilt.add(l.id);
            }
            else pl.shots.add(s);
            lat += l.subLat / lines.size();
            lon += l.subLon / lines.size();
        }
        r.lat = lat;
        r.lon = lon;
        request = r;
        plan = pl;
        firstDay = t.start;
        days = t.days;
        editing = true;
        stage = PLAN;
        // 5.10 (owner: "it doesn't start from beginning"): a trip with nothing to change opens on the form, its city and
        // days filled in, every choice open
        if (pl.shots.isEmpty() && pl.leftOut.isEmpty()) {
            plan = null;
            stage = FORM;
        }
        // 4.21: the trip's Edit key on one shot opens that shot's edit page straight away
        String one = prefs.getString("plan_edit_shot", null);
        if (one != null) {
            prefs.edit().remove("plan_edit_shot").apply();
            for (Planner.Shot s : pl.shots) if (one.equals(s.lineId)) {
                editShot = s;
                draft = startDraft(s);
                editRises = null;
                editWant = 0;
                editMore = false;
                editOnly = true;
                stage = EDIT;
                // 5.0: words typed on Your shot ("Make it later…") are asked of Claude as the page opens
                String ask = prefs.getString("plan_edit_ask", null);
                if (ask != null) {
                    final Planner.Idea d = draft;
                    main.post(() -> askOne(d, ask));
                }
            }
            prefs.edit().remove("plan_edit_ask").apply();
        }
    }

    /** 4.30 (owner: "all recommendations": fewer knobs on the edit page): the side and day chosen, and the folded choices. */
    private Boolean editRises;
    private long editWant;
    private boolean editMore;

    private void openEdit(Planner.Shot shot, boolean fromTrip) {
        editRises = null;
        editWant = 0;
        editMore = false;
        editShot = shot;
        draft = startDraft(shot);
        editOnly = fromTrip;
        stage = EDIT;
        render();
        scroll.scrollTo(0, 0);
    }

    /** The idea to change: a copy, with an old shot's one distance opened into a range round it (so it can move). */
    private Planner.Idea startDraft(Planner.Shot shot) {
        Planner.Idea d = shot.idea.copy();
        if (d.fixedDist > 0) {
            d.fixedDist = 0;
            d.sits = Spots.HEIGHT;
        }
        // 4.26: the page starts from the shot as it is: its distance and its height, one value each
        d.lo = Math.max(0, shot.spot().alt - 0.5);
        d.hi = shot.spot().alt + 0.5;
        setDistance(d, shot.spot().dist);
        return d;
    }

    /**
     * 4.26: one distance. With the body on the subject's top or middle the height goes with it (a narrow band round the
     * height that distance asks for, so each day finds its moment); otherwise the distance alone is set.
     */
    private static void setDistance(Planner.Idea d, double m) {
        boolean coupled = !d.behindYou && (d.sits == Spots.ON_TOP || d.sits == Spots.MIDDLE);
        if (coupled) {
            double a = FrameMath.targetAlt(d.sits, d.height, m, -FrameMath.EYE);
            double near = FrameMath.targetAlt(d.sits, d.height, m * 1.08, -FrameMath.EYE),
                    far = FrameMath.targetAlt(d.sits, d.height, m / 1.08, -FrameMath.EYE);
            d.lo = Math.max(0, Math.min(near, a));
            d.hi = Math.max(d.lo + 0.1, Math.max(far, a));
            d.distLo = m / 1.1;
            d.distHi = m * 1.1;
        } else {
            d.distLo = d.distHi = m;
        }
    }

    /** 20 m to 10 km on a slider of 0 to 100, evenly in proportion. */
    /** 4.28.4: the slider's distances (every 5 of its 100) at which the edited shot works, as the answer works it out. */
    private java.util.List<Double> workingDistances(Planner.Idea d, boolean rises, double[] cam) {
        String key = d.moon + "|" + d.sits + "|" + d.behindYou + "|" + d.height + "|" + rises + "|" + d.lensLo + "|" + d.lensHi
                + "|" + request.firstDay + "|" + request.days + "|" + (Planner.now() / 600_000L);
        if (key.equals(workKey) && workD != null) return workD;
        java.util.List<Double> ok = new java.util.ArrayList<>();
        for (double v = 0; v <= 100; v += 5) {
            Planner.Idea t = d.copy();
            setDistance(t, distAt(v));
            if (!Planner.rework(t, rises, request.firstDay, request.days, cam).isEmpty()) {
                for (double w = Math.max(0, v - 2.5); w <= Math.min(100, v + 2.5) + 1e-9; w += 0.5) {
                    double r = Math.round(w * 2) / 2.0;
                    if (!ok.contains(r)) ok.add(r);
                }
            }
        }
        java.util.Collections.sort(ok);
        workKey = key;
        workD = ok;
        return ok;
    }

    private String workKey;
    private java.util.List<Double> workD;

    /** 4.28.4 (audit: "never gets that high" for a moon at 0.8° up): why nothing works, said as it is. */
    private String noneWorks(Planner.Idea d, boolean rises, double top) {
        String side = rises ? (d.moon ? "moonrise" : "sunrise") : (d.moon ? "moonset" : "sunset");
        if (d.moon) {
            double lo = 1, hi = 0;
            for (long t = request.firstDay; t < request.firstDay + request.days * Spots.DAY; t += 3_600_000L) {
                double l = Astro.moonLit(t);
                lo = Math.min(lo, l);
                hi = Math.max(hi, l);
            }
            if (hi < 0.5) return "The moon is only " + Math.round(lo * 100) + "% to " + Math.round(hi * 100)
                    + "% lit on your days: half lit or more is needed.";
        }
        if (top < 0) return "The " + (d.moon ? "moon" : "sun") + " is not up on your days.";
        return "Nothing works at " + side + " on your days: try the other side of the day, or where it sits.";
    }

    /** 5.8: which of the four ready-made choices the edited shot is now, or -1. */
    static int presetOf(Planner.Idea d, boolean rises) {
        if (d.behindYou) return Presets.LIT;
        if (d.sits == Spots.ON_TOP) return Presets.ON_TOP;
        if (d.sits == Spots.MIDDLE) return Presets.SILHOUETTE;
        if (d.sits == Spots.HORIZON && !rises) return Presets.SETTING;
        return -1;
    }

    /**
     * 5.8: a ready-made choice put on the edited shot. On the top or middle the distance is where the body stands at the
     * middle of the choice's heights, moved to the nearest that works on the trip's days; on the horizon or behind you
     * the heights are set and the distance kept. Sunset behind takes the evening side.
     */
    void applyPreset(Planner.Idea d, int k, boolean rises, double[] cam) {
        double keep = Math.sqrt(Math.max(1, d.distLo) * Math.max(1, d.distHi));
        int[] s = Presets.SITS[k];
        d.behindYou = s[0] == 1;
        if (!d.behindYou) d.sits = s[1];
        if (k == Presets.SETTING) editRises = false;
        editWant = 0;
        boolean coupled = !d.behindYou && (d.sits == Spots.ON_TOP || d.sits == Spots.MIDDLE);
        if (!coupled) {
            d.lo = Presets.HEIGHTS[k][0];
            d.hi = Presets.HEIGHTS[k][1];
            setDistance(d, keep);
            return;
        }
        double want = (Presets.HEIGHTS[k][0] + Presets.HEIGHTS[k][1]) / 2.0;
        double m = distanceFor(d, want);
        boolean side = editRises != null ? editRises : rises;
        java.util.List<Double> ok = workingDistances(d, side, cam);
        if (!ok.isEmpty()) {
            double v = sliderAt(m), best = ok.get(0);
            for (double o : ok) if (Math.abs(o - v) < Math.abs(best - v)) best = o;
            m = distAt(best);
        }
        setDistance(d, m);
    }

    /** The distance at which the body on the subject's top or middle stands {@code alt} degrees up (the closer, the higher). */
    static double distanceFor(Planner.Idea d, double alt) {
        double lo = Spots.NEAREST, hi = Math.max(lo + 1, d.maxDist > 0 ? d.maxDist : 10000);
        if (FrameMath.targetAlt(d.sits, d.height, hi, -FrameMath.EYE) >= alt) return hi;
        if (FrameMath.targetAlt(d.sits, d.height, lo, -FrameMath.EYE) <= alt) return lo;
        for (int n = 0; n < 50; n++) {
            double mid = Math.sqrt(lo * hi);
            if (FrameMath.targetAlt(d.sits, d.height, mid, -FrameMath.EYE) > alt) lo = mid; else hi = mid;
        }
        return Math.sqrt(lo * hi);
    }

    private static double distAt(double v) { return 20 * Math.pow(500, v / 100); }

    private static double sliderAt(double metres) { return 100 * Math.log(Math.max(20, metres) / 20) / Math.log(500); }

    /**
     * 4.21: one shot, every choice that makes it: where you stand (behind it or with the body behind you), where the body
     * sits on it, its height, how far you stand, the subject's height; the answer under them, worked out as they change;
     * Ask Claude to change it in words; Save (into the trip when opened from it) or Done (back to the plan).
     */
    private void renderEdit() {
        Context c = getContext();
        Planner.Shot shot = editShot;
        Planner.Idea d = draft;
        double[] cam = request.range();
        boolean rises = editRises != null ? editRises : shot.spot().rises;
        long wantMs = editWant > 0 ? editWant : shot.spot().timeMs;
        add(Ui.text(c, "Edit the shot", 13, 600, p.muted), 6);
        add(Ui.text(c, d.name, 22, 700, p.text), 2);
        final int simpleAt = body.getChildCount();          // 4.30: the three plain choices go here, the rest folds below

        // 4.24 (owner: "I don't see an option anywhere to change from moon to sun"): the body first
        add(Ui.segmented(c, p, new String[]{"Sun", "Moon"}, d.moon ? 1 : 0, k -> {
            d.moon = k == 1;
            redrawEdit();
        }), 12);

        label("Where the " + (d.moon ? "moon" : "sun") + " is", 16);
        add(Ui.segmented(c, p, new String[]{"Behind subject", "Behind you"}, d.behindYou ? 1 : 0, k -> {
            double keep = Math.sqrt(d.distLo * d.distHi);
            d.behindYou = k == 1;
            setDistance(d, keep);
            redrawEdit();
        }), 6);
        if (!d.behindYou) {
            label("Where it sits", 16);
            add(Ui.segmented(c, p, new String[]{"Horizon", "Middle", "On top", "Any"}, Math.min(3, d.sits), k -> {
                double keep = Math.sqrt(d.distLo * d.distHi);
                d.sits = k;
                setDistance(d, keep);
                redrawEdit();
            }), 6);
        }
        // 4.26 (owner: "I don't get this From the lens, I don't get the sliders, what is driving what, and range is
        // difficult"): one value each, no ranges. With the body on the subject's top or middle, where you stand and how
        // high the body is are one choice (the closer, the higher), so there is one slider: the distance, the height said
        // beside it. Otherwise the distance, and (Any, Behind you) the body's height, each its own slider.
        String body = d.moon ? "moon" : "sun";
        double top = Planner.highest(d.moon, d.lat, d.lon, request.firstDay, request.days);
        boolean coupled = !d.behindYou && (d.sits == Spots.ON_TOP || d.sits == Spots.MIDDLE);
        double dist = Math.sqrt(Math.max(1, d.distLo) * Math.max(1, d.distHi));
        double alt = (d.lo + d.hi) / 2;
        // 4.28.4 (audit: "works 20 m to 10 km" above "Nothing works at sunset"): the marks come from the same working as
        // the answer under them: the distances tried one by one on the trip's days and this side of the day
        java.util.List<Double> okD = coupled ? workingDistances(d, rises, cam) : new java.util.ArrayList<>();
        TextView dlab = Ui.text(c, "", 14, 600, p.text);
        add(dlab, 16);
        java.util.function.DoubleFunction<String> distWords = m -> coupled
                ? String.format(Locale.US, "Distance %s · the %s %.1f°\u00A0up", Fmt.distance(m), body,
                FrameMath.targetAlt(d.sits, d.height, m, -FrameMath.EYE))
                : "Distance " + Fmt.distance(m);
        dlab.setText(distWords.apply(dist));
        RangeBar db = new RangeBar(c, p, 0, 100);
        db.setSingle(true);
        db.set(sliderAt(dist), sliderAt(dist));
        db.setContentDescription("Distance");
        db.setSpoken(v -> Fmt.distance(distAt(v)));
        if (coupled) db.setAvailability(toArray(okD), -90);
        db.setListener((lo, hi, done) -> {
            dlab.setText(distWords.apply(distAt(lo)));
            if (!done) return;
            double v = lo;
            if (coupled && !okD.isEmpty() && !okD.contains(Math.round(v * 2) / 2.0)) {   // let go off the marks: the nearest
                double best = okD.get(0);
                for (double o : okD) if (Math.abs(o - v) < Math.abs(best - v)) best = o;
                v = best;
            }
            setDistance(d, distAt(v));
            redrawEdit();
        });
        add(db, 4);
        if (coupled) add(Ui.note(c, p, Ui.Icon.CHART, okD.isEmpty()
                ? noneWorks(d, rises, top)
                : "Closer, higher " + body + " · works " + Fmt.distance(distAt(okD.get(0))) + " to "
                + Fmt.distance(distAt(okD.get(okD.size() - 1))))
                .color(okD.isEmpty() ? p.bad : p.muted), 2);
        if (!coupled && d.sits != Spots.HORIZON || d.behindYou) {
            TextView hl = Ui.text(c, String.format(Locale.US, "%s height %.1f°", d.moon ? "Moon" : "Sun", alt), 14, 600, p.text);
            add(hl, 16);
            java.util.List<Double> okH = new java.util.ArrayList<>();
            for (double h = 0; h <= Math.min(40, top); h += 0.25) okH.add(h);
            RangeBar hb = new RangeBar(c, p, 0, 40);
            hb.setSingle(true);
            hb.set(alt, alt);
            hb.setContentDescription((d.moon ? "Moon" : "Sun") + " height");
            hb.setSpoken(v -> Math.round(v * 10) / 10.0 + " degrees");
            hb.setAvailability(toArray(okH), -90);
            hb.setListener((lo, hi, done) -> {
                hl.setText(String.format(Locale.US, "%s height %.1f°", d.moon ? "Moon" : "Sun", lo));
                if (!done) return;
                d.lo = Math.max(0, lo - 0.5);
                d.hi = lo + 0.5;
                redrawEdit();
            });
            add(hb, 4);
            add(top < 0 ? Ui.note(c, p, Ui.Icon.WARNING, noneWorks(d, rises, top)).color(p.bad)
                    : Ui.note(c, p, Ui.Icon.CHART, String.format(Locale.US, "Marked: the %s reaches up to %.0f° on your days.", body,
                    Math.min(40, top))), 2);
        }

        LinearLayout hr = new LinearLayout(c);
        hr.setGravity(Gravity.CENTER_VERTICAL);
        hr.addView(Ui.text(c, "Subject's height " + Math.round(d.height) + " m", 14, 600, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView hk = Ui.smallButton(c, p, "Height");
        hk.setContentDescription("Set the height of " + d.name);
        hk.setOnClickListener(v -> askDraftHeight());
        hr.addView(hk);
        add(hr, 16);
        final int moreTo = this.body.getChildCount();

        // the answer, worked out from the choices above
        java.util.List<Spots.Spot> found = Planner.rework(d, rises, request.firstDay, request.days, cam);
        // 4.30 (owner: "all recommendations": the edit page had too many knobs): three plain choices first (the day, the
        // side of the day, closer or farther); everything else folds under More choices
        for (int k = simpleAt; k < moreTo && !editMore; k++) this.body.getChildAt(k).setVisibility(View.GONE);
        LinearLayout simple = new LinearLayout(c);
        simple.setOrientation(LinearLayout.VERTICAL);
        String body0 = d.moon ? "Moon" : "Sun";
        // 5.8 (owner: "show these 4 options for a quick edit of the shot from the AI planner"): How you want it's four
        // ready-made choices first; a tap sets the side, where it sits, the side of the day and the height, then the answer
        simple.addView(Presets.grid(c, p, d.moon, presetOf(d, rises), k -> {
            applyPreset(d, k, rises, cam);
            redrawEdit();
        }));
        LinearLayout.LayoutParams segL = new LinearLayout.LayoutParams(-1, -2);
        segL.topMargin = Ui.dp(c, 14);
        simple.addView(Ui.segmented(c, p, new String[]{d.moon ? "Moonset" : "Sunset", d.moon ? "Moonrise" : "Sunrise"}, rises ? 1 : 0, k -> {
            editRises = k == 1;
            editWant = 0;
            redrawEdit();
        }), segL);
        // 5.12 (owner): the days it looks in, said, so a day is never thought to be off the trip
        simple.addView(Ui.note(c, p, Ui.Icon.CLOCK, (editOnly ? "Your trip: " : "Your days: ")
                + Fmt.days(c, request.firstDay, request.firstDay + (request.days - 1) * Spots.DAY, request.tz)
                + " · only these days"), segL2());
        if (!found.isEmpty()) {
            String[] dayWords = new String[found.size()];
            int pick = 0;
            for (int k = 0; k < found.size(); k++) {
                dayWords[k] = Fmt.dayShort(c, found.get(k).timeMs, request.tz) + " · " + Fmt.time(c, found.get(k).timeMs, request.tz);
                if (Math.abs(found.get(k).timeMs - wantMs) < Math.abs(found.get(pick).timeMs - wantMs)) pick = k;
            }
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = Ui.dp(c, 12);
            simple.addView(Ui.dropdown(c, p, "Day", dayWords, pick, k -> {
                editWant = found.get(k).timeMs;
                redrawEdit();
            }), dl);
        }
        LinearLayout near = new LinearLayout(c);
        TextView closer = Ui.button(c, p, "Closer", false), farther = Ui.button(c, p, "Farther", false);
        closer.setContentDescription("Stand closer (a higher " + body0.toLowerCase(Locale.ROOT) + " when it sits on the subject)");
        farther.setContentDescription("Stand farther");
        java.util.function.DoubleConsumer step = f -> {
            double now = Math.sqrt(Math.max(1, d.distLo) * Math.max(1, d.distHi));
            setDistance(d, Math.max(Spots.NEAREST, Math.min(d.maxDist, now * f)));
            redrawEdit();
        };
        closer.setOnClickListener(v -> step.accept(1 / 1.3));
        farther.setOnClickListener(v -> step.accept(1.3));
        near.addView(closer, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, -2, 1f);
        fl.setMarginStart(Ui.dp(c, 8));
        near.addView(farther, fl);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = Ui.dp(c, 12);
        simple.addView(near, nl);
        TextView moreRow = Ui.text(c, (editMore ? "Fewer choices ▴" : "More choices ▾") , 14, 600, p.accent);
        moreRow.setContentDescription(editMore ? "Fold the other choices" : "More choices: the body, where it is and sits, the sliders, the height");
        moreRow.setPadding(0, Ui.dp(c, 10), 0, 0);
        moreRow.setMinHeight(Ui.dp(c, 48));         // 6.28 (audit P2-4)
        moreRow.setGravity(Gravity.CENTER_VERTICAL);
        moreRow.setOnClickListener(v -> {
            editMore = !editMore;
            redrawEdit();
        });
        simple.addView(moreRow);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Ui.dp(c, 14);
        this.body.addView(simple, simpleAt, sl);
        String sideName = rises ? (d.moon ? "Moonrise" : "Sunrise") : (d.moon ? "Moonset" : "Sunset");
        if (found.isEmpty()) {
            add(Ui.note(c, p, Ui.Icon.WARNING, (coupled && !okD.isEmpty() ? "Not at this distance: pick one of the marked ones."
                    : top < 0 || okD.isEmpty() && coupled ? noneWorks(d, rises, top)
                    : "Nothing works at " + sideName.toLowerCase(Locale.ROOT) + " on your days: try another distance or height."))
                    .color(p.bad), 18);
        } else {
            Spots.Spot best = found.get(0);
            long was = wantMs;
            for (Spots.Spot sp : found) if (Math.abs(sp.timeMs - was) < Math.abs(best.timeMs - was)) best = sp;
            // 4.25 (audit: "Going down" on the card, "Sunset" here for the same 16:54): named by the height, as everywhere
            String named = !Fmt.low(best.alt) ? (rises ? "Going up" : "Going down") : sideName;
            TextView ans = Ui.text(c, Fmt.whenShort(c, best.timeMs, request.tz) + " · " + named, 17, 700, p.text);
            add(ans, 18);
            add(Ui.text(c, String.format(Locale.US, "Distance %s · %.1f°\u00A0up · works on %d %s", Fmt.distance(best.dist), best.alt,
                    found.size(), found.size() == 1 ? "day" : "days"), 14, false, p.muted), 2);
        }
        TextView save = Ui.button(c, p, editOnly ? "Save to the trip" : "Done", true);
        save.setAlpha(found.isEmpty() ? 0.5f : 1f);
        save.setOnClickListener(v -> {
            java.util.List<Spots.Spot> f = Planner.rework(d, rises, request.firstDay, request.days, cam);
            if (f.isEmpty()) {
                host.say("Nothing works with these choices on your days: try another distance or height.");
                return;
            }
            double wasDist = shot.spot().dist;
            Planner.apply(shot, d, f, cam, wantMs);
            if (editOnly) {
                saveOne(shot);
                return;
            }
            stage = PLAN;
            render();
            host.say(d.name + ": distance " + Fmt.distance(wasDist) + " → " + Fmt.distance(shot.spot().dist) + ".");
        });
        add(save, 16);

        add(Ui.text(c, "Or ask Claude to change it", 15, 700, p.text), 22);
        EditText words = field("Closer, from the river, a higher sun…", "", true);
        add(withMic(words, "How should this shot change?", false), 4);
        TextView askK = Ui.button(c, p, "Ask Claude", false);
        askK.setOnClickListener(v -> {
            String w = words.getText().toString().trim();
            if (w.isEmpty()) {
                host.say("Say how it should change first.");
                return;
            }
            askOne(d, w);
        });
        add(askK, 8);
    }

    /**
     * 4.28.4 (audit: "make it a sunrise, closer" on one shot reopened "Changing Amman" and sent another saved shot to Left
     * out): Claude is sent this one idea alone, and what comes back changes this page only; the rest of the trip is not
     * touched, and nothing is saved until Save to the trip (or Done).
     */
    private void askOne(Planner.Idea d, String words) {
        Context c = getContext();
        if (!Covers.online(c) && Planner.fake == null) {
            host.say("Asking Claude needs a network.");
            return;
        }
        if (Planner.fake == null && Covers.key(c, Covers.CLAUDE).isEmpty()) {
            Covers.askKey(c, p, () -> askOne(d, words), false);
            return;
        }
        Planner.Request r = new Planner.Request();
        r.city = request.city;
        r.lat = request.lat;
        r.lon = request.lon;
        r.firstDay = request.firstDay;
        r.days = request.days;
        r.tz = request.tz;
        r.camera = request.camera;
        r.cameras.addAll(request.cameras);
        r.bodies = d.moon ? 1 : 0;
        r.drone = request.drone;
        r.wishes = "";
        r.plans = "";
        r.change = "This is one shot of a trip. Change only this shot of " + d.name + ": " + words
                + ". Answer with this one idea alone, the same landmark.";
        r.before = new ArrayList<>(java.util.Collections.singletonList(d));
        String key = Covers.key(c, Covers.CLAUDE);
        host.say("Asking Claude about " + d.name + "…");
        double[] cam = request.range();
        new Thread(() -> {
            Planner.Idea got = null;
            String fail = null;
            try {
                Planner.Answer a = Planner.ask(key, r);
                for (Planner.Idea i : a.ideas) if (got == null || i.name.equalsIgnoreCase(d.name)) got = i;
                if (got == null) fail = a.question.isEmpty() ? "Claude gave nothing back for this shot." : a.question;
            } catch (Exception e) {
                fail = "Claude could not be asked: " + e.getMessage();
            }
            final Planner.Idea idea = got;
            final String why = fail;
            main.post(() -> {
                if (stage != EDIT || draft != d) return;
                if (idea == null) {
                    host.say(why);
                    return;
                }
                d.moon = idea.moon;
                d.behindYou = idea.behindYou;
                d.sits = idea.sits;
                d.light = idea.light;
                d.lo = idea.lo;
                d.hi = idea.hi;
                d.lensLo = idea.lensLo;
                d.lensHi = idea.lensHi;
                if (!idea.why.isEmpty()) d.why = idea.why;
                double keep = Math.sqrt(d.distLo * d.distHi);
                d.distLo = d.distHi = 0;                 // the distances Claude's heights and lenses give, not the old one
                d.fixedDist = 0;
                double[] w = Planner.ask(d, Planner.lenses(d, cam)).works();
                double dist = w[0] <= w[1] ? Math.sqrt(Math.max(Spots.NEAREST, w[0]) * Math.max(Spots.NEAREST, w[1])) : keep;
                setDistance(d, Math.min(d.maxDist, dist));
                redrawEdit();
                host.say("Claude changed this shot: " + Planner.intent(d) + ". Save it when it looks right.");
            });
        }).start();
    }

    /** 4.21: the one shot edited from the trip goes back into it (the same id: its photos and reminder stay); nothing else moves. */
    private void saveOne(Planner.Shot shot) {
        Context c = getContext();
        List<Trip.Line> all = Trip.loadLines(c);
        for (int k = 0; k < all.size(); k++) {
            Trip.Line o = all.get(k);
            if (!o.id.equals(shot.lineId)) continue;
            Trip.Line n = Planner.line(shot, o.city);
            Trip.Line m = new Trip.Line(o.id, o.name, n.youLat, n.youLon, n.subLat, n.subLon, n.mode);
            m.height = n.height;
            m.kind = o.kind;
            m.timeMs = n.timeMs;
            m.moon = n.moon;
            m.named = o.named;
            m.subjectName = o.subjectName;
            m.panDeg = o.panDeg;
            m.pitch = o.pitch;
            m.tool = n.tool;
            m.city = o.city;
            m.trip = o.trip;
            all.set(k, m);
            String was = Reminders.key(o.id, o.moon, o.timeMs);
            if (o.timeMs != m.timeMs && Reminders.has(c, was)) {
                Reminders.remove(c, was);
                if (m.timeMs > System.currentTimeMillis())
                    Reminders.add(c, new Reminders.Item(Reminders.key(m.id, m.moon, m.timeMs), m.timeMs,
                            m.remindWhere() + " at " + Fmt.time(c, m.timeMs, request.tz), m.name));
            }
            Trip.saveLines(c, all);
            prefs.edit().putString("plan_idea_" + o.id, Planner.keep(shot.idea, request.tz)).apply();
            double dist = Astro.distance(m.youLat, m.youLon, m.subLat, m.subLon);
            host.closePlanner();                                   // back to the trip's book
            host.say(shot.idea.name + " saved: " + Fmt.whenShort(c, m.timeMs, request.tz) + ", distance " + Fmt.distance(dist) + ".");
            return;
        }
        host.say("That shot is no longer in the trip.");
    }

    /**
     * 4.25 (audit on the phone: dragging the distance crashed the app, a NullPointerException in Android's layout pass):
     * the page was rebuilt inside the slider's own touch event, while Android still walked the old views. It is rebuilt
     * on the next frame now, at the same scroll.
     */
    private void redrawEdit() {
        main.post(() -> {
            if (stage != EDIT) return;
            int y = scroll.getScrollY();
            render();
            scroll.post(() -> scroll.scrollTo(0, y));
        });
    }

    private static double[] toArray(java.util.List<Double> l) {
        double[] a = new double[l.size()];
        for (int k = 0; k < a.length; k++) a[k] = l.get(k);
        return a;
    }

    private void askDraftHeight() {
        Context c = getContext();
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        f.setSingleLine(true);
        f.setText(String.valueOf(Math.round(draft.height)));
        f.setSelectAllOnFocus(true);
        FrameLayout wrap = new FrameLayout(c);
        int pad = Ui.dp(c, 20);
        wrap.setPadding(pad, Ui.dp(c, 4), pad, 0);
        wrap.addView(f);
        new AlertDialog.Builder(c, p.night ? AlertDialog.THEME_DEVICE_DEFAULT_DARK : AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Height of " + draft.name)
                .setMessage("In metres, to the roof or the tip.")
                .setView(wrap)
                .setPositiveButton("Set", (dlg, w) -> {
                    try {
                        double m = Double.parseDouble(f.getText().toString().trim().replace(',', '.'));
                        if (m < 1 || m > 9000) {
                            host.say("A height is 1 to 9000 metres.");
                            return;
                        }
                        double keep = Math.sqrt(draft.distLo * draft.distHi);
                        draft.height = m;
                        setDistance(draft, keep);
                        draft.heightFrom = "you";
                        render();
                    } catch (NumberFormatException ignored) {
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** 4.17: the trip this plan replaces (opened from its Change the plan), or null for a new trip. */
    private Trip.TripDef replacing(Context c) {
        String id = prefs.getString("plan_replace", null);
        if (id == null) return null;
        for (Trip.TripDef t : Trip.loadTrips(c)) if (t.id.equals(id)) return t;
        return null;
    }

    private void saveTrip() {
        Context c = getContext();
        if (plan.shots.isEmpty() && (editing || plan.leftOutIdeas.isEmpty())) {
            host.say("No shot to save: make the plan again with more days or other words.");
            return;
        }
        String cityName = Places.cleanCity(request.city);
        List<Planner.Shot> order = plan.byTime();
        int span = Math.min(Trip.MAX_DAYS, days);
        // 4.17 (owner: "the ability to re-plan"): opened from a trip's Change the plan, the trip keeps its name and takes
        // the new days, and the shots it had on its old days make way for the new plan's
        Trip.TripDef old = replacing(c);
        java.util.Set<String> keep = new java.util.HashSet<>();
        for (Planner.Shot s : order) if (s.lineId != null) keep.add(s.lineId);
        if (old != null) {                       // 4.25: only the trip's own shots make way, never another trip's
            for (Trip.Line l : Trip.loadLines(c))
                if (l.timeMs > 0 && Trip.holds(old, l) && !keep.contains(l.id) && !unrebuilt.contains(l.id)) Trip.removeShot(c, l.id);
        }
        // 4.25 (audit: a new Amman plan took the Qassim trip's shots on the same days): the trip is made first, and every
        // shot saved is named for it
        Trip.TripDef into = old != null ? old
                : Trip.addTrip(c, cityName + ", " + Trip.dateRange(firstDay, span), firstDay, span);
        android.content.SharedPreferences.Editor ideas = prefs.edit();
        List<Trip.Line> all = Trip.loadLines(c);
        List<Planner.Shot> fresh = new ArrayList<>();
        for (Planner.Shot s : order) {
            int at = -1;
            for (int k = 0; k < all.size() && s.lineId != null; k++) if (all.get(k).id.equals(s.lineId)) at = k;
            if (at < 0) {
                fresh.add(s);
                continue;
            }
            // 4.20: a shot the trip had stays itself (its id, name, photos and framing); its moment and spot follow the plan
            Trip.Line o = all.get(at), n = Planner.line(s, cityName);
            Trip.Line m = new Trip.Line(o.id, o.name, n.youLat, n.youLon, n.subLat, n.subLon, n.mode);
            m.height = n.height;
            m.kind = n.kind;
            m.timeMs = n.timeMs;
            m.moon = n.moon;
            m.named = o.named;
            m.subjectName = n.subjectName;
            m.panDeg = o.panDeg;
            m.pitch = o.pitch;
            m.tool = n.tool;
            m.city = o.city != null ? o.city : n.city;
            m.trip = into.id;
            all.set(at, m);
            String was = Reminders.key(o.id, o.moon, o.timeMs);
            if (o.timeMs != m.timeMs && Reminders.has(c, was)) {     // the reminder goes with it
                Reminders.remove(c, was);
                if (m.timeMs > System.currentTimeMillis())
                    Reminders.add(c, new Reminders.Item(Reminders.key(m.id, m.moon, m.timeMs), m.timeMs,
                            m.remindWhere() + " at " + Fmt.time(c, m.timeMs, request.tz), m.name));
            }
            ideas.putString("plan_idea_" + o.id, Planner.keep(s.idea, request.tz));
        }
        Trip.saveLines(c, all);
        // 6.16 (first-use review: a card said 2:35 AM, the saved trip 1:35 AM): the trip says its shots in the city's time,
        // as the plan did; the zone found for the city is kept for each landmark (not the phone's, when none was found)
        if (zoneFound()) for (Planner.Shot s : plan.shots) Zones.remember(c, s.idea.lat, s.idea.lon, request.tz);
        int reminded = 0;
        for (Planner.Shot s : fresh) {
            Trip.Line made = Planner.line(s, cityName);
            made.trip = into.id;
            Trip.Line l = Trip.addShot(c, made);
            ideas.putString("plan_idea_" + l.id, Planner.keep(s.idea, request.tz));
            // 5.0 (owner: "implement all": one tap fewer per shot): a saved trip's shots are reminded, 30 minutes before
            if (l.timeMs > System.currentTimeMillis() && remindAll()) {
                String key = Reminders.key(l.id, l.moon, l.timeMs);
                if (!Reminders.has(c, key)) {
                    Reminders.add(c, new Reminders.Item(key, l.timeMs,
                            l.remindWhere() + " at " + Fmt.time(c, l.timeMs, request.tz), l.name));
                    Shoots.put(c, key, l.timeMs, l, s.lens, true);
                    reminded++;
                }
            }
        }
        // 4.27 (owner: "save the monument even if no spots were identified, for manual planning"): each idea left out is
        // kept in the trip under To plan. 4.27.1 (owner: "it only gave one subject"): every idea, even of a landmark with
        // another shot planned (a sunrise left out beside a sunset kept); only one the trip already holds is not kept twice
        java.util.List<Planner.Idea> have = new java.util.ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c))
            if (l.todo && into.id.equals(l.trip)) {
                Planner.Idea k = Planner.kept(prefs.getString("plan_idea_" + l.id, null));
                if (k != null) have.add(k);
            }
        int kept = 0;
        for (int n = 0; n < plan.leftOutIdeas.size(); n++) {
            Planner.Idea i = plan.leftOutIdeas.get(n);
            boolean dup = false;
            for (Planner.Idea h : have) if (Planner.sameShot(h, i)) dup = true;
            if (dup) continue;
            have.add(i);
            Trip.Line t = new Trip.Line("todo", i.name, i.lat, i.lon, i.lat, i.lon, i.behindYou ? 1 : 0);
            t.height = i.height;
            t.kind = i.kind;
            t.moon = i.moon;
            t.subjectName = i.name;
            t.named = true;
            t.tool = Flow.FIND;
            t.city = cityName;
            t.trip = into.id;
            t.todo = true;
            Trip.Line l = Trip.addShot(c, t);
            ideas.putString("plan_idea_" + l.id, Planner.keep(i, request.tz));
            ideas.putString("todo_why_" + l.id, plan.leftOutWhy.get(n));
            kept++;
        }
        ideas.apply();
        if (old != null) {
            List<Trip.TripDef> trips = Trip.loadTrips(c);
            for (Trip.TripDef t : trips) if (t.id.equals(old.id)) {
                t.start = firstDay;
                t.days = span;
            }
            Trip.saveTrips(c, trips, old.id);
            prefs.edit().remove("plan_replace").apply();
        } else {
            // 4.12 (owner: "make it possible to name the trip"): the visit is a trip of its own, named by its city and days
            // (made above, 4.25); it is the one shown
            Trip.saveTrips(c, Trip.loadTrips(c), into.id);
        }
        prefs.edit().putInt("saved_tab3", 1).putBoolean("trip_reading", true).apply();   // 4.19: the trip opens as its book
        host.plannerSaved(order.size(), reminded);
    }

    /** A text watcher in one line. */
    private static final class Watch implements android.text.TextWatcher {
        private final java.util.function.Consumer<String> on;
        Watch(java.util.function.Consumer<String> on) { this.on = on; }
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) {}
        @Override public void onTextChanged(CharSequence s, int a, int b, int n) {}
        @Override public void afterTextChanged(android.text.Editable s) { on.accept(s.toString()); }
    }
}
