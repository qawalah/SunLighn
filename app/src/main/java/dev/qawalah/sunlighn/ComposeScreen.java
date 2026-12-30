package dev.qawalah.sunlighn;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * Plan a frame: you make the picture first, and the app works out where to stand and when.
 * In the viewfinder you drag the sun or the moon to where you want it, pinch the subject to the size you want
 * it, pick the lens and say how tall the subject is. From that: the subject's size gives the distance, the
 * body's height gives the time of day, and its place beside the subject gives the side to stand on.
 */
final class ComposeScreen extends FrameLayout {
    interface Host {
        void closeCompose();
        /** Stand at this spot (the picture was planned for it) and open the viewfinder at this time. */
        void composed(double lat, double lon, long timeMs, double focalMm, boolean portrait, double height, int kind,
                      double panDeg, double pitch);
        void say(String message);
        /** Ground.LAND, WATER, BUILDING or UNKNOWN at a point; called off the main thread. */
        int ground(double lat, double lon);
        /** On foot / Drone was switched here: remember it (the same setting everywhere). */
        void droneChanged(boolean drone);
        /** Help: the tool's guide (3.20). */
        void showToolGuide();
    }

    /** One answer: a run of days that share a spot. */
    private static final class Run {
        long first, last;
        double bodyAz;        // where the body is then
        double lat, lon;      // where to stand
        double bearing;       // from the subject to there
        double dist;          // how far, with the ground's height taken into account (3.2)
        double rise = -FrameMath.EYE;   // the subject's foot above your eye there
        boolean rises;                  // a sunrise (moonrise) run, for Any light
        int ground;           // what is there
    }

    // Golden hour is a light of its own for the sun (owner, 3.4): the sun no higher than 6° (Light.GOLDEN_TOP)
    private static final String[] SUN_LIGHTS = {"Sunset", "Sunrise", "Sunset golden hour", "Sunrise golden hour", "Any"},
            MOON_LIGHTS = {"Moonset", "Moonrise", "Any"};
    // Where the sun sits (from Where to stand, folded in here in 3.6): keys that snap the body there
    private static final String[] SITS = {"Horizon", "Middle", "On top"};
    private static final String[] SITS_WORDS = {"Horizon", "Middle", "On top"};
    // How full the moon must be (from Where to stand, 3.6): Any, half or more, nearly full
    private static final String[] FULL = {"Any", "Half or more", "Nearly full"};
    private static final double[] FULL_LIT = {0, 0.5, 0.9};

    private final Ui.Palette p;
    private final Host host;
    private final FrameView view;
    private LinearLayout panelBody;   // 3.10: the settings that unfold when the card is pulled up
    private LinearLayout answer;      // 3.22: the answer (Soonest, Distance, When, Stand here), hidden while the settings are open
    private final View gap;                 // between Back and the keys: where the bar says what happened
    private final LinearLayout topBar, lensBar, panel, kinds, runsRow, settingsRow, whenHolder, sitsRow, distRow;
    private int sits;                        // where the body sits: 0 horizon, 1 middle, 2 on top; -1 where you put it
    private int moonFull;                    // into FULL
    private DistSeek distBar;
    private TextView distValue, distLine;
    private Ui.Note distNote;   // distNote: where the slider gives results (3.19.7); distLine: the answer's Distance
    private boolean[] distOk;                // per step of the slider: does that distance give a result (null: not worked out yet)
    private int distReason;                  // 1 water or building in the way, 2 the body out of reach, 3 both (when none gives one)
    private int distGeneration;
    private final Runnable distLater = this::workOutDist;
    private final android.content.SharedPreferences prefs;
    private final Ui.Note reason;
    private boolean settingsOpen;
    private final TextView headline, sub, lensLabel, stand;
    private final double subLat, subLon;
    private final String subjectName;
    private final TimeZone tz;
    private boolean drone;          // On foot / Drone: the same setting as before 3.6, chosen here too
    private final long from;

    // The picture
    private final boolean moonBody;          // the tool's body: the sun or the moon, never both
    private int light;                       // 0 setting, 1 rising
    /** 5.12: the days looked in (Window, Build the shot's own): {from, days}; days 0 when they are past. */
    private long[] look() {
        long[] w = Window.of(getContext(), Window.get(getContext(), Window.BUILD), from);
        return w;
    }
    private boolean[] possible;              // per degree of height: can the body be there (Sky.possible)
    private int skyGeneration;
    private final Runnable skyLater = this::workOutSky;
    private double bodyAlt = 4;              // degrees above the horizon
    private double bodyOff = 0;              // degrees to the right of the subject (negative: left)
    private double panDeg = 0;               // the framing: the camera's bearing less the subject's (3.3)
    private double framePitch = Double.NaN;  // the framing's tilt, degrees; NaN: the usual tilt
    private View centre;                     // the Centre key, shown once the picture is framed
    private double topAngle;                 // how high the subject's top stands in the picture, degrees
    private double height;
    private int kind;
    private double focal;
    private boolean portrait;

    private final List<Run> runs = new ArrayList<>();
    private int pick;

    /** The answer shown: the day picked, or while the building is turned the day under the finger. */
    private Run picked() { return turning != null ? turning : runs.get(Math.min(pick, runs.size() - 1)); }

    // 6.53: the building turned by hand
    private Turns turns = new Turns();
    private Run turning;                     // while a finger turns it: that day, its spot not looked at yet
    private LinearLayout turnRow;
    private TextView turnValue;
    private TurnSeek turnBar;
    private LinearLayout turnMore;           // under the slider: why it stops here, and more days
    private TextView turnWhy, turnKey;
    private boolean turnEnd;                 // turned by hand to an end of the days
    private int turnGeneration;
    private boolean solving;
    private int generation;
    private int insetTop, insetBottom;
    private final Runnable solveLater = this::solve;

    private static final int N = 49;         // four hours of path either side, a point every ten minutes
    private final double[] pAz = new double[N], pAlt = new double[N], hidAz = new double[N], hidAlt = new double[N];
    private final String[] labels = new String[N];

    ComposeScreen(Context c, Host host, double subLat, double subLon, String subjectName, double height, int kind,
                  double focal, boolean portrait, TimeZone tz, boolean drone, long from, boolean moon) {
        super(c);
        this.moonBody = moon;
        // 6.28 (owner: "make the tools look like Home"): in Pocket map the card under the picture is paper, as Home is,
        // and the accent the day's (it was the night amber in a light session); the picture keeps its planning sky
        int design = Ui.design(c);
        this.p = new Ui.Palette(c, design != Ui.POCKET && design != Ui.ALMANAC);
        this.host = host;
        this.subLat = subLat;
        this.subLon = subLon;
        this.subjectName = subjectName;
        this.kind = kind;
        this.height = height > 0 ? height : FrameMath.KIND_HEIGHTS[kind];   // a usual height until you say
        this.focal = focal;
        this.portrait = portrait;
        this.tz = tz;
        this.drone = drone;
        this.from = from;
        this.topAngle = FrameMath.fovV(focal, portrait) * 0.2;              // the subject a fifth of the frame, to start
        this.bodyAlt = topAngle + 1;                                          // the sun just over its top, to start
        android.content.SharedPreferences fp = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        prefs = fp;
        // 3.23 (phase 3, B-16): the subject's size (so the distance) is kept for this subject when Android closes the app
        if ((subLat + "," + subLon).equals(fp.getString("compose_top_for", ""))) {
            float kept = fp.getFloat("compose_top", 0);
            if (kept > 0) {
                this.topAngle = Math.min(kept, FrameMath.fovV(focal, portrait) * 0.9);
                this.bodyAlt = topAngle + 1;
            }
        }
        sits = Math.max(-1, Math.min(2, fp.getInt("stand_place", 2)));
        moonFull = Math.max(0, Math.min(2, fp.getInt("moon_full", 1)));
        try {                                                                 // framed as it was left
            panDeg = Double.parseDouble(fp.getString("frame_pan", "0"));
            String fpp = fp.getString("frame_pitch", "");
            framePitch = fpp.isEmpty() ? Double.NaN : Double.parseDouble(fpp);
        } catch (NumberFormatException e) {
            panDeg = 0;
            framePitch = Double.NaN;
        }
        setBackgroundColor(0xFF05070D);
        setClickable(true);
        for (int i = 0; i < N; i++) hidAlt[i] = -90;

        view = new FrameView(c);
        view.setListener(new FrameView.Listener() {
            @Override public void onScrubPx(float dx) {}
            @Override public void onTilt(double pitch) {}
            @Override public void onFocal(double f, boolean settled) {}
            @Override public void onAimReset() {}
            @Override public void onBodyAt(double az, double alt, boolean settled) {
                // The body stops at the picture's edge, and never so high the subject must leave it (Ali, 3.3)
                double halfW = halfWidthDeg() * 0.85, fovV = FrameMath.fovV(ComposeScreen.this.focal, ComposeScreen.this.portrait);
                bodyOff = Math.max(panDeg - halfW, Math.min(panDeg + halfW, FrameMath.diff(az, aim())));
                double top = Double.isNaN(framePitch) ? fovV * 0.8 : framePitch + fovV / 2 * 0.8;
                if (golden()) top = Math.min(top, Light.GOLDEN_TOP);   // golden hour: the sun stays low
                bodyAlt = Math.max(0.3, Math.min(Math.min(60, top), alt));
                if (sits >= 0) setSits(-1, false);      // placed by hand: no key is lit
                if (settled) keepPossible();
                changed(settled);
            }
            @Override public void onFrame(double dAz, double dPitch, boolean settled) {
                if (!settled) {
                    panDeg += dAz;
                    // Only a drag that tilts fixes the tilt; a sideways one leaves it following the sun (review)
                    if (dPitch != 0 || !Double.isNaN(framePitch)) framePitch = (Double.isNaN(framePitch) ? autoPitch() : framePitch) + dPitch;
                    clampFrame();
                } else {
                    keepFrame();
                }
                draw();
            }
            @Override public void onSubjectScale(double factor, boolean settled) {
                double max = FrameMath.fovV(ComposeScreen.this.focal, ComposeScreen.this.portrait) * 0.9;
                topAngle = Math.max(0.2, Math.min(max, topAngle * factor));
                snapSits();                           // a body on top stays on top as the subject grows
                changed(settled);
                if (settled) {
                    keepFrame();                      // a framing that ended in a pinch is kept too (review)
                    skyChanged();
                }
            }
        });
        addView(view, new LayoutParams(-1, -1));

        topBar = new LinearLayout(c);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        key(Ui.Icon.BACK, "Back", "Back: one step back").setOnClickListener(v -> host.closeCompose());
        gap = new View(c);
        topBar.addView(gap, new LinearLayout.LayoutParams(0, 1, 1f));
        Ui.IconButton c0 = key(Ui.Icon.LOCATE, "Centre", "Centre: put the subject back in the middle");
        key(Ui.Icon.HEIGHT, "Height", "Subject height").setOnClickListener(v -> askHeight());
        // 6.41: Turn and Help behind the three dots, as in the viewfinder
        key(Ui.Icon.MORE, "More", "More: turn the camera, help").setOnClickListener(v -> PickSheet.open((android.app.Activity) c, p, "More",
                new String[]{"Turn the camera", "Help"}, null, new Ui.Icon[]{Ui.Icon.ROTATE, Ui.Icon.HELP}, null, -1, i -> {
                    if (i == 1) {
                        host.showToolGuide();
                        return;
                    }
                    this.portrait = !this.portrait;
                    changed(true);
                }));
        centre = (View) c0.getParent();
        c0.setOnClickListener(v -> {
            panDeg = 0;
            framePitch = Double.NaN;
            keepFrame();
            draw();
        });
        addView(topBar, new LayoutParams(-1, -2, Gravity.TOP));

        lensBar = new LinearLayout(c);
        lensBar.setGravity(Gravity.CENTER_VERTICAL);
        lensBar.setBackground(p.night ? Ui.shape(c, 0xA60B1220, 0x33FFFFFF, 24, false) : Ui.shape(c, p.panel, p.line, 24, false));
        Ui.IconButton wider = new Ui.IconButton(c, p, Ui.Icon.MINUS, "Wider lens").bare();
        Ui.IconButton longer = new Ui.IconButton(c, p, Ui.Icon.PLUS, "Longer lens").bare();
        lensLabel = Ui.text(c, "", 13.5f, 700, p.night ? 0xFFFFFFFF : p.text);
        lensLabel.setGravity(Gravity.CENTER);
        lensLabel.setMinWidth(Ui.dp(c, 140));
        wider.setOnClickListener(v -> lens(-1));
        longer.setOnClickListener(v -> lens(1));
        lensBar.addView(wider);
        lensBar.addView(lensLabel);
        lensBar.addView(longer);
        addView(lensBar, new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        // 3.10 (owner): the settings are a card that pulls up and down, so the picture can be bigger. Folded, it shows
        // the answer, the settings named in one row, When and Stand here; pulled up, Where the sun sits and the rest.
        panel = new Card(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        // The sheet stands apart from the scene: a lighter edge and a shadow (3.1.1).
        panel.setBackground(p.pocketLike() ? Ui.shape(c, p.bg, p.line, 22, true) : Ui.shape(c, p.panel, 0x40FFFFFF, 22, true));
        panel.setElevation(Ui.dp(c, 12));
        panel.setClickable(true);
        android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
        lt.enableTransitionType(android.animation.LayoutTransition.CHANGING);
        lt.setDuration(220);
        panel.setLayoutTransition(lt);
        FrameLayout grabZone = new FrameLayout(c);
        View grab = new View(c);
        grab.setBackground(Ui.shape(c, p.line, 0, 3, false));
        grabZone.addView(grab, new FrameLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 5), Gravity.CENTER));
        grabZone.setContentDescription("Open or fold the choices");
        grabZone.setOnClickListener(v -> {
            settingsOpen = !settingsOpen;
            showSettings();
        });
        panel.addView(grabZone, new LinearLayout.LayoutParams(-1, Ui.dp(c, 22)));
        panelBody = new LinearLayout(c);
        panelBody.setOrientation(LinearLayout.VERTICAL);
        // 3.19.7 (owner): the settings come first, then the answer: Soonest, its Distance, the details, When, Stand here
        headline = Ui.text(c, "", 20, 700, p.text);
        distLine = Ui.text(c, "", 15, 600, p.text);
        sub = Ui.text(c, "", 14, 400, p.muted);

        // Where the sun sits: three keys that put it there, none lit once you drag it yourself (3.6). 3.22 (owner:
        // "jargon"): named over the keys, so Horizon / Middle / On top say what they are about.
        sitsRow = new LinearLayout(c);
        sitsRow.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);

        // The settings fold into one row that names them; a tap unfolds them in place (owner, 3.4: "collapse")
        settingsRow = new LinearLayout(c);
        // 6.41: More choices, the same row as on When and How you want it (it was words named Settings, as the app's tab)
        settingsRow.setPadding(Ui.dp(c, 16), Ui.dp(c, 4), Ui.dp(c, 16), 0);
        LinearLayout.LayoutParams sr = new LinearLayout.LayoutParams(-1, -2);
        sr.topMargin = Ui.dp(c, 6);

        kinds = new LinearLayout(c);
        kinds.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
        LinearLayout ks = kinds;
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2);
        kl.topMargin = Ui.dp(c, 6);
        panelBody.addView(ks, kl);
        TextView sitsName = Ui.text(c, "Where it sits", 13, 500, p.muted);
        LinearLayout.LayoutParams sn = pad(14);
        panelBody.addView(Ui.withInfo(c, p, sitsName, Ui.SITS_INFO), sn);   // 4.16: what the three keys mean
        LinearLayout.LayoutParams sl0 = new LinearLayout.LayoutParams(-1, -2);
        sl0.topMargin = Ui.dp(c, 6);
        panelBody.addView(sitsRow, sl0);

        // How far from the subject: the pinch's other face, for a distance you already know (3.6)
        distRow = new LinearLayout(c);
        distRow.setOrientation(LinearLayout.VERTICAL);
        distRow.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
        LinearLayout dHead = new LinearLayout(c);
        dHead.addView(Ui.text(c, "Distance from the subject", 13, 500, p.muted), new LinearLayout.LayoutParams(0, -2, 1f));
        distValue = Ui.text(c, "", 14, 700, p.text);
        dHead.addView(distValue);
        distRow.addView(dHead);
        distBar = new DistSeek(c);
        distBar.setMax(100);
        distBar.setProgressTintList(android.content.res.ColorStateList.valueOf(p.accent));
        distBar.setThumbTintList(android.content.res.ColorStateList.valueOf(p.accent));
        distBar.setContentDescription("Distance from the subject");
        distBar.setMinimumHeight(Ui.dp(c, 44));
        distBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int v, boolean fromUser) {
                if (fromUser) setDistance(progressToDist(v), false);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                setDistance(progressToDist(sb.getProgress()), true);
            }
        });
        distRow.addView(distBar, new LinearLayout.LayoutParams(-1, -2));
        // 3.19.7 (owner: "give me a range where the setting will yield results, or no results"): drawn on the slider,
        // and said in words under it
        distNote = Ui.note(c, p, Ui.Icon.INFO, "");
        distRow.addView(distNote, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
        dl.topMargin = Ui.dp(c, 14);
        panelBody.addView(distRow, dl);

        // On foot / Drone here as well: Build the shot said "Fly" with no way to change it (audit 3.2.2)
        footRow = new LinearLayout(c);
        footRow.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
        fl.topMargin = Ui.dp(c, 10);
        panelBody.addView(footRow, fl);
        buildFoot();
        // 3.22: the answer is hidden while the settings are open; Done folds them and shows it again
        TextView done = Ui.button(c, p, "Done", false);
        doneKey = done;
        done.setContentDescription("Done: show the answer");
        done.setOnClickListener(v -> {
            settingsOpen = false;
            showSettings();
        });
        LinearLayout.LayoutParams dn = pad(14);
        panelBody.addView(done, dn);

        // When (the days found) beside the main key: one row, nothing on its own line (owner, 3.4)
        runsRow = new LinearLayout(c);
        runsRow.setGravity(Gravity.CENTER_VERTICAL);
        runsRow.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
        whenHolder = new LinearLayout(c);
        runsRow.addView(whenHolder, new LinearLayout.LayoutParams(0, -2, 1.4f));   // the dates need the room
        stand = Ui.button(c, p, drone ? "Fly here" : "Stand here", true);
        stand.setOnClickListener(v -> go());
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(0, -2, 1f);
        stl.setMarginStart(Ui.dp(c, 8));
        runsRow.addView(stand, stl);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = Ui.dp(c, 12);
        reason = Ui.note(c, p, Ui.Icon.WARNING, "").color(p.bad).size(12.5f, 500);
        // Top to bottom: the settings (named in one row, unfolded in place), then the answer under them. 3.22 (owner:
        // "the options are persistent, which they shouldn't"): open settings take the answer's place, not sit over it.
        panel.addView(settingsRow, sr);
        panel.addView(panelBody, new LinearLayout.LayoutParams(-1, -2));
        answer = new LinearLayout(c);
        answer.setOrientation(LinearLayout.VERTICAL);
        answer.addView(headline, pad(4));
        answer.addView(distLine, pad(2));
        answer.addView(sub, pad(2));
        buildTurn();
        answer.addView(turnRow, pad(8));
        answer.addView(runsRow, rl);
        answer.addView(reason, pad(8));
        panel.addView(answer, new LinearLayout.LayoutParams(-1, -2));
        this.grabZone = grabZone;
        sceneArea = new FrameLayout(c);
        panelScroll = new android.widget.ScrollView(c);
        panelScroll.setVerticalScrollBarEnabled(false);
        panelScroll.setFillViewport(true);
        arrange();
        panel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place());

        applyInsets();
        buildKinds();
        buildSits();
        snapSits();
        draw();
        solve();
        skyChanged();
    }

    /** The card: a drag up opens the settings, a drag down folds them (taps still reach its keys). */
    private final class Card extends LinearLayout {
        private float downX, downY;
        private final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        Card(Context c) { super(c); }
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            if (wide) return false;                  // 5.1: beside the picture the column scrolls; nothing is pulled
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    float dy = e.getRawY() - downY, dx = e.getRawX() - downX;
                    if (Math.abs(dy) > slop * 2 && Math.abs(dy) > Math.abs(dx) * 1.5f && !(e.getY() > getHeight() * 0.5f && distBar != null
                            && distBar.isShown() && hit(distBar, e))) {
                        boolean open = dy < 0;
                        if (open != settingsOpen) {
                            settingsOpen = open;
                            showSettings();
                        }
                        return true;
                    }
                    break;
            }
            return false;
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (wide) return super.onTouchEvent(e);
            // A drag that started on the card's own ground (not on a key) moves it as well.
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                downX = e.getRawX();
                downY = e.getRawY();
            } else if (e.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) {
                float dy = e.getRawY() - downY;
                if (Math.abs(dy) > slop * 2) {
                    boolean open = dy < 0;
                    if (open != settingsOpen) {
                        settingsOpen = open;
                        showSettings();
                    }
                }
            }
            return true;
        }
        private boolean hit(View v, android.view.MotionEvent e) {
            int[] at = new int[2];
            v.getLocationOnScreen(at);
            return e.getRawY() >= at[1] && e.getRawY() <= at[1] + v.getHeight();
        }
    }

    // ---- landscape (5.1) ----

    private View grabZone, doneKey;
    private FrameLayout sceneArea;
    private android.widget.ScrollView panelScroll;
    private boolean wide;

    /**
     * Upright: the picture with the card at its foot, pulled up for the settings. Wide (5.1): the picture on the left
     * and the card as a column on the right, its settings and answer scrolling; nothing is pulled.
     */
    private void arrange() {
        Context c = getContext();
        wide = Ui.sideways(c);              // 5.1.2: a tablet upright keeps the picture over the card
        for (View v : new View[]{view, topBar, lensBar, panel, sceneArea, panelScroll}) {
            if (v.getParent() != null) ((android.view.ViewGroup) v.getParent()).removeView(v);
        }
        grabZone.setVisibility(wide ? GONE : VISIBLE);
        // 5.1.5 (critique: on its side every setting showed unfolded and When was cut): the settings fold behind their
        // row with Done as on the phone; beside the picture When takes the column's width and Stand here sits under it
        settingsRow.setVisibility(VISIBLE);
        if (doneKey != null) doneKey.setVisibility(VISIBLE);
        runsRow.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        whenHolder.setLayoutParams(wide ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1.4f));
        LinearLayout.LayoutParams stl = wide ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1f);
        if (wide) stl.topMargin = Ui.dp(c, 8);
        else stl.setMarginStart(Ui.dp(c, 8));
        stand.setLayoutParams(stl);
        if (!wide) {
            panel.setBackground(p.pocketLike() ? Ui.shape(c, p.bg, p.line, 22, true) : Ui.shape(c, p.panel, 0x40FFFFFF, 22, true));
            addView(view, new LayoutParams(-1, -1));
            addView(topBar, new LayoutParams(-1, -2, Gravity.TOP));
            addView(lensBar, new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
            addView(panel, new LayoutParams(-1, -2, Gravity.BOTTOM));
            return;
        }
        int w = getWidth() > 0 ? getWidth() : c.getResources().getDisplayMetrics().widthPixels;
        int pw = Math.max(Math.min(Ui.dp(c, 320), w / 2), Math.min(Ui.dp(c, 420), Math.round(w * 0.42f)));
        panel.setBackgroundColor(p.panel);
        sceneArea.addView(view, new LayoutParams(-1, -1));
        sceneArea.addView(topBar, new LayoutParams(-1, -2, Gravity.TOP));
        sceneArea.addView(lensBar, new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        LayoutParams al = new LayoutParams(-1, -1);
        al.rightMargin = pw;
        addView(sceneArea, al);
        panelScroll.setBackgroundColor(p.panel);
        panelScroll.addView(panel, new android.widget.ScrollView.LayoutParams(-1, -2));
        addView(panelScroll, new LayoutParams(pw, -1, Gravity.END));
        showSettings();
    }

    /** The phone turned (5.1): laid out again for its new shape; the picture and the choices stay. */
    void relayout() {
        if (wide == Ui.sideways(getContext())) return;
        arrange();
        showSettings();
        applyInsets();
    }

    private Ui.IconButton key(Ui.Icon icon, String label, String description) {
        Context c = getContext();
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.IconButton b = new Ui.IconButton(c, p, icon, description).onScene();
        col.addView(b);
        TextView t = Ui.text(c, label, 11, 600, 0xFFFFFFFF);
        t.setShadowLayer(Ui.dp(c, 2), 0, Ui.dp(c, 1), 0xB3000000);
        t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.dp(c, 3);
        col.addView(t, tl);
        topBar.addView(col, new LinearLayout.LayoutParams(Ui.dp(c, 60), -2));
        return b;
    }

    private LinearLayout.LayoutParams pad(int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), topDp);
        l.setMarginStart(Ui.dp(getContext(), 16));
        l.setMarginEnd(Ui.dp(getContext(), 16));
        return l;
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyInsets();
    }

    private void applyInsets() {
        int s = Ui.dp(getContext(), 12);
        topBar.setPadding(s, insetTop + s, s, 0);
        if (wide) panel.setPadding(0, insetTop + Ui.dp(getContext(), 8), 0, insetBottom + Ui.dp(getContext(), 14));
        else panel.setPadding(0, Ui.dp(getContext(), 2), 0, insetBottom + Ui.dp(getContext(), 14));
        place();
    }

    private void place() {
        if (wide) {
            LayoutParams l = (LayoutParams) lensBar.getLayoutParams();
            int want = insetBottom + Ui.dp(getContext(), 12);
            if (l.bottomMargin != want) {
                l.bottomMargin = want;
                lensBar.setLayoutParams(l);
            }
            view.setInsets(insetTop, want + Ui.dp(getContext(), 52));
            return;
        }
        int ph = panel.getHeight();
        LayoutParams l = (LayoutParams) lensBar.getLayoutParams();
        int want = ph + Ui.dp(getContext(), 12);
        if (l.bottomMargin != want) {
            l.bottomMargin = want;
            lensBar.setLayoutParams(l);
        }
        view.setInsets(insetTop, ph + Ui.dp(getContext(), 64));
    }

    private boolean moon() { return moonBody; }
    private boolean setting() { return moonBody ? light == 0 : light == 0 || light == 2; }

    private boolean golden() { return !moonBody && (light == 2 || light == 3); }

    /** Any light: setting and rising both, the days grouped by which (owner, 3.4). */
    private boolean any() { return light == (moonBody ? 2 : 4); }

    private String lightOf(Run r) {
        return moon() ? (r.rises ? "Moonrise" : "Moonset") : (r.rises ? "Sunrise" : "Sunset");
    }

    private LinearLayout footRow;

    private void buildFoot() {
        footRow.removeAllViews();
        footRow.addView(Ui.segmented(getContext(), p, new String[]{"On foot", "Drone"}, drone ? 1 : 0, i -> {
            drone = i == 1;
            host.droneChanged(drone);
            stand.setText(drone ? "Fly here" : "Stand here");
            buildFoot();
            changed(true);
            skyChanged();
        }), new LinearLayout.LayoutParams(-1, -2));
        if (settingsRow != null) showSettings();
    }

    private void showSettings() {
        Context c = getContext();
        if (panelBody != null) panelBody.setVisibility(settingsOpen ? VISIBLE : GONE);
        if (answer != null) answer.setVisibility(settingsOpen ? GONE : VISIBLE);   // 5.1.5: wide too (the critique)
        if (lensBar != null) lensBar.setVisibility(settingsOpen && !wide ? GONE : VISIBLE);   // wide: it is on the picture, clear of the column   // it covered the sun (3.23, B-14)
        String lights = (moonBody ? MOON_LIGHTS : SUN_LIGHTS)[light];
        // 3.22: plain words ("75 m away", not "Distance 75 m"); open, the row is just a heading
        // 6.41: the distance is the answer's (it was here too)
        String summary = lights + (moonBody ? " · " + (moonFull == 0 ? "any moon" : FULL[moonFull]) : "") + " · " + Window.label(getContext(), Window.get(getContext(), Window.BUILD), tz) + " · " + (drone ? "Drone" : "On foot");
        LinearLayout row = Ui.moreRow(c, p, settingsOpen ? "Fewer choices" : "More choices", summary, settingsOpen);
        row.setContentDescription("More choices: " + summary + (settingsOpen ? ", open" : ""));
        row.setOnClickListener(v -> {
            settingsOpen = !settingsOpen;
            showSettings();
        });
        settingsRow.removeAllViews();
        settingsRow.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void buildKinds() {
        Context c = getContext();
        kinds.removeAllViews();
        kinds.setOrientation(LinearLayout.VERTICAL);
        LinearLayout first = new LinearLayout(c);
        kinds.addView(first, new LinearLayout.LayoutParams(-1, -2));
        if (moonBody) {                          // How full, for the moon only (3.6, from Where to stand)
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
            fl.topMargin = Ui.dp(c, 8);
            kinds.addView(Ui.dropdown(c, p, "How full", FULL, moonFull, k -> {
                moonFull = k;
                prefs.edit().putInt("moon_full", k).apply();
                buildKinds();
                changed(true);
            }), fl);
        }
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1f);
        first.addView(Ui.dropdown(c, p, "Light", moonBody ? MOON_LIGHTS : SUN_LIGHTS, light, k -> {
            light = k;
            buildKinds();
            changed(true);
            skyChanged();
        }), half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, -2, 1f);
        half2.setMarginStart(Ui.dp(c, 8));
        // 5.12 (owner: "more clear to set dates limits in manual planning"): Days, as on Find the spot: the next 2 or 6
        // weeks, the year, a trip's days or days you pick (was Look in: 2 weeks, 6 weeks, a year)
        first.addView(Window.dropdown(c, p, Window.BUILD, tz, () -> {
            buildKinds();
            changed(true);
            skyChanged();
            showSettings();
        }), half2);
        if (settingsRow != null) showSettings();
    }

    // ---- the building turned by hand (6.53) ----

    /**
     * Rotate: one slider under the answer. Each place on it is a day in the days chosen, in the order of the side it shows,
     * so the building turns under the finger and the day, the time and the spot follow; its ends are the days' ends.
     */
    private void buildTurn() {
        Context c = getContext();
        turnRow = new LinearLayout(c);
        turnRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(c);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(Ui.text(c, "Rotate", 13, 500, p.muted));
        turnBar = new TurnSeek(c);
        turnBar.setMax(1000);
        turnBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0));
        turnBar.setThumbTintList(android.content.res.ColorStateList.valueOf(p.accent));
        turnBar.setMinimumHeight(Ui.dp(c, 44));
        turnBar.setKeyProgressIncrement(20);
        turnBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            private boolean held;
            @Override public void onProgressChanged(android.widget.SeekBar sb, int v, boolean fromUser) {
                if (!fromUser) return;
                turnTo(turns.near(v / 1000.0));
                if (!held) turned();                  // TalkBack and keys: each press is a whole turn
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) { held = true; }
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                held = false;
                turned();
            }
        });
        line.addView(turnBar, new LinearLayout.LayoutParams(0, -2, 1f));
        turnValue = Ui.text(c, "", 14, 700, p.text);
        turnValue.setMinWidth(Ui.dp(c, 58));
        turnValue.setGravity(Gravity.END);
        turnValue.setSingleLine(true);
        line.addView(turnValue);
        turnRow.addView(line, new LinearLayout.LayoutParams(-1, -2));
        turnMore = new LinearLayout(c);
        turnMore.setGravity(Gravity.CENTER_VERTICAL);
        turnWhy = Ui.text(c, "", 13, 400, p.muted);
        turnWhy.setMaxLines(2);
        turnMore.addView(turnWhy, new LinearLayout.LayoutParams(0, -2, 1f));
        turnKey = Ui.text(c, "Whole year", 14, 600, p.accent);
        turnKey.setGravity(Gravity.CENTER);
        turnKey.setMinHeight(Ui.dp(c, 44));
        turnKey.setPadding(Ui.dp(c, 12), 0, 0, 0);
        turnKey.setContentDescription("Whole year: look in the coming year, so it turns more");
        turnKey.setClickable(true);
        Ui.pressable(turnKey);
        Ui.asButton(turnKey);
        turnKey.setOnClickListener(v -> turnYear());
        turnMore.addView(turnKey);
        turnRow.addView(turnMore, new LinearLayout.LayoutParams(-1, -2));
    }

    /** The building stands as on this day, at once; the spot is looked at when the finger lets go. */
    private void turnTo(Turns.Stop s) {
        if (s == null || runs.isEmpty() || turning != null && turning.first == s.ms) return;
        turnEnd = false;
        Run was = picked(), r = new Run();
        r.first = r.last = s.ms;
        r.rises = s.rises;
        r.bodyAz = s.bodyAz;
        r.bearing = Astro.norm360(s.aim + 180);
        r.rise = was.rise;
        r.dist = distance();
        double[] at = Astro.destination(subLat, subLon, r.bearing, r.dist);
        r.lat = at[0];
        r.lon = at[1];
        r.ground = s.ground;
        turning = r;
        paths();
        draw();
    }

    /** Let go: that day is the answer, and at an end of the days it says why it goes no further. */
    private void turned() {
        if (turning == null) return;
        keepMs = turning.first;
        int n = turns.stops.size();
        boolean end = n > 1 && (turning.first == turns.stops.get(0).ms || turning.first == turns.stops.get(n - 1).ms);
        turnEnd = end;
        solve();
        showTurn();
    }

    /** The whole year for these days: the same side stays, with more to turn. */
    private void turnYear() {
        Window.set(getContext(), Window.BUILD, "");
        turnEnd = false;
        buildKinds();
        changed(true);
        skyChanged();
    }

    private void showTurn() {
        if (turnRow == null) return;
        boolean some = !runs.isEmpty() && !turns.stops.isEmpty();
        turnRow.setVisibility(some ? VISIBLE : GONE);
        if (!some) return;
        Run r = picked();
        String side = Astro.compass(r.bearing) + " side";
        turnValue.setText(side);
        boolean turnsAtAll = turns.stops.size() > 1;
        turnBar.setEnabled(turnsAtAll);
        turnBar.setAlpha(turnsAtAll ? 1f : 0.4f);
        if (!turnBar.isPressed()) {
            Turns.Stop s = turns.facing(Astro.norm360(r.bearing + 180));
            turnBar.setProgress((int) Math.round(s.at * 1000));
        }
        turnBar.setContentDescription("Rotate: you see its " + Fmt.compassWord(r.bearing) + " side, " + Fmt.when(getContext(), r.first, tz));
        String days = Window.get(getContext(), Window.BUILD);
        String in = days.isEmpty() ? "a year" : days.startsWith("w") ? "the " + Window.label(getContext(), days, tz).toLowerCase(java.util.Locale.ROOT) : "these days";
        turnMore.setVisibility(turnEnd || !turnsAtAll ? VISIBLE : GONE);
        turnWhy.setText((turnsAtAll ? "As far as it turns in " : "The same side in ") + in + "."
                + (days.isEmpty() && !any() ? " Light: Any turns it more." : ""));
        turnKey.setVisibility(days.isEmpty() ? GONE : VISIBLE);
        turnBar.invalidate();
    }

    /** The slider with its days drawn on it: tinted where a day shows that side, red where its spot is on water or in a building. */
    private final class TurnSeek extends Ui.ThumbSeek {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        TurnSeek(Context c) { super(c); }

        @Override protected synchronized void onDraw(android.graphics.Canvas c) {
            float l = getPaddingLeft(), r = getWidth() - getPaddingRight(), cy = getHeight() / 2f, h = Ui.dp(getContext(), 7);
            List<Turns.Stop> all = turns.stops;
            for (int i = 0; i < all.size(); i++) {
                Turns.Stop s = all.get(i);
                double a = i == 0 ? s.at : (all.get(i - 1).at + s.at) / 2, b = i == all.size() - 1 ? s.at : (all.get(i + 1).at + s.at) / 2;
                paint.setColor(Turns.bad(s.ground) ? Ui.withAlpha(p.bad, 0xB0) : Ui.withAlpha(p.accent, 0x55));
                c.drawRect(l + (float) a * (r - l), cy - h, l + (float) b * (r - l), cy + h, paint);
            }
            super.onDraw(c);
        }
    }

    /** On foot: which sides are seen from water or from inside a building (red on the slider), read once the answer stands. */
    private void workOutTurns() {
        final Turns t = turns;
        final int g = ++turnGeneration;
        final double d = distance();
        if (drone || d > DIST_CHECKED || t.stops.size() < 2) return;
        new Thread(() -> {
            int step = Math.max(1, (int) Math.ceil(t.stops.size() / 50.0));
            int[] seen = new int[t.stops.size()];
            for (int i = 0; i < seen.length; i += step) {
                if (g != turnGeneration) return;
                double[] at = Astro.destination(subLat, subLon, Astro.norm360(t.stops.get(i).aim + 180), d);
                int k = host.ground(at[0], at[1]);
                for (int j = i; j < Math.min(seen.length, i + step); j++) seen[j] = k;
            }
            post(() -> {
                if (g != turnGeneration || getParent() == null) return;
                for (int i = 0; i < seen.length; i++) t.stops.get(i).ground = seen[i];
                turnBar.invalidate();
            });
        }).start();
    }

    /** For the screen tests: turn to this place on the slider, 0 to 1, and let go; the way it looks at the subject. */
    void turnForTest(double at, boolean letGo) {
        turnTo(turns.near(at));
        if (letGo) turned();
    }
    double aimForTest() { return aim(); }
    int turnStopsForTest() { return turns.stops.size(); }

    // ---- where the sun sits, and how far (3.6: Where to stand's choices, folded in) ----

    private void buildSits() {
        sitsRow.removeAllViews();
        sitsRow.addView(Ui.segmented(getContext(), p, SITS, sits, i -> {
            setSits(i, true);
            changed(true);
            skyChanged();
        }), new LinearLayout.LayoutParams(-1, -2));
        sitsRow.setContentDescription("Where the " + (moonBody ? "moon" : "sun") + " sits: "
                + (sits < 0 ? "where you put it" : SITS_WORDS[sits]));
    }

    private void setSits(int i, boolean snap) {
        sits = i;
        prefs.edit().putInt("stand_place", i).apply();
        if (snap) snapSits();
        buildSits();
    }

    /** With a key lit, the body follows the subject: on its horizon, behind its middle, or just on its top. */
    private void snapSits() {
        if (sits < 0) return;
        bodyOff = 0;
        bodyAlt = Math.max(0.3, FrameMath.targetAlt(sits, height, distance(), rise()));
        if (golden()) bodyAlt = Math.min(bodyAlt, Light.GOLDEN_TOP);
    }

    private static double progressToDist(int v) {
        double m = 20 * Math.pow(1000, v / 100.0);            // 20 m to 20 km, fine near and coarse far
        return m < 1000 ? Math.round(m / 5) * 5 : Math.round(m / 100) * 100;
    }

    private static int distToProgress(double m) {
        return (int) Math.round(Math.log(Math.max(20, m) / 20.0) / Math.log(1000) * 100);
    }

    /** A distance from the slider: the subject takes the size it has from there. */
    private void setDistance(double m, boolean settled) {
        double up = Math.max(0.25 * height, height + rise());
        double max = FrameMath.fovV(focal, portrait) * 0.9;
        topAngle = Math.max(0.05, Math.min(max, Math.toDegrees(Math.atan2(up, m))));
        snapSits();
        changed(settled);
        if (settled) skyChanged();
    }

    // ---- where the body can never be: shaded in the picture ----

    /** Something that moves the spots changed (light, days, size, lens, height): work the sky out again, soon. */
    private void skyChanged() {
        removeCallbacks(skyLater);
        postDelayed(skyLater, 250);
        distChanged();
    }

    // ---- where the distance slider gives a result (3.19.7) ----

    /** 6.49: what is said here stands between Back and the keys, never on the picture. {left, top, right, bottom}. */
    int[] titleSlot() {
        int x = 0, y = 0;
        for (View v = topBar; v != null && v != this; v = (View) v.getParent()) { x += v.getLeft(); y += v.getTop(); }
        int g = Ui.dp(getContext(), 3);
        return new int[]{x + gap.getLeft() + g, y + topBar.getPaddingTop(), x + gap.getRight() - g, y + topBar.getHeight()};
    }

    private static final double DIST_CHECKED = 3000;   // the ground is read from map pictures: not asked of far spots

    private void distChanged() {
        removeCallbacks(distLater);
        postDelayed(distLater, 350);
    }

    /**
     * Per step of the Distance slider: is there a result there? A result is a spot you can stand on (not water, not
     * inside a building) on the chosen day's bearing, and, with Where the sun sits locked, a body the days reach.
     * Spots beyond 3 km are not looked at (every one is a map picture): they count as results.
     */
    private void workOutDist() {
        if (runs.isEmpty()) {
            distOk = null;
            showRange();
            return;
        }
        final int g = ++distGeneration;
        final Run r = picked();
        final boolean fly = drone, gold = golden(), moon = moon();
        final double tall = height, rs = rise();
        final int sit = sits, days = (int) look()[1];
        final long from = look()[0];
        new Thread(() -> {
            double reach = sit >= 0 && !gold ? Sky.highest(moon, subLat, subLon, from, days) : 90;
            boolean[] ok = new boolean[101];
            int ground = 0, sky = 0;
            for (int v = 0; v <= 100; v++) {
                double d = progressToDist(v);
                boolean land = true, high = true;
                if (!fly && d <= DIST_CHECKED) {
                    double[] at = Astro.destination(subLat, subLon, r.bearing, d);
                    int k = host.ground(at[0], at[1]);
                    land = k != Ground.WATER && k != Ground.BUILDING;
                }
                if (sit >= 0 && !gold) high = FrameMath.targetAlt(sit, tall, d, rs) <= reach + 0.5;
                ok[v] = land && high;
                if (!land) ground++;
                if (!high) sky++;
            }
            final int why = (ground > 0 ? 1 : 0) | (sky > 0 ? 2 : 0);
            post(() -> {
                if (g != distGeneration || getParent() == null) return;
                distOk = ok;
                distReason = why;
                showRange();
            });
        }).start();
    }

    /** The slider's results are worked out (for the screen tests). */
    boolean distanceChecked() { return distOk != null; }

    /** The nearest step to {@code at} on the slider that gives a result, or -1. */
    private int nearestOk(int at) {
        for (int d = 1; d <= 100; d++) {
            if (at - d >= 0 && distOk[at - d] && counted(at - d)) return at - d;
            if (at + d <= 100 && distOk[at + d] && counted(at + d)) return at + d;
        }
        return -1;
    }

    /** Was the ground at this step looked at? On foot, spots beyond 3 km are not (3.23, sweep S6: never offered). */
    private boolean counted(int v) {
        return drone || progressToDist(v) <= DIST_CHECKED;
    }

    private void showRange() {
        if (distNote == null) return;
        distBar.setOk(distOk);
        if (distOk == null) {
            distNote.setText("");
            return;
        }
        // 3.22 (owner: "full of jargon"): the slider shows where it works; the words only speak up for a problem
        int at = Math.max(0, Math.min(100, distToProgress(distance())));
        boolean any = false, all = true, here = distOk[at] && counted(at);
        for (int v = 0; v <= 100; v++) {
            if (!counted(v)) continue;
            any |= distOk[v];
            all &= distOk[v];
        }
        String body = moon() ? "moon" : "sun";
        if (!any) {
            String why = distReason == 1 ? "every spot is on water or inside a building"
                    : distReason == 2 ? "the " + body + " never gets that high" : "every spot is on water, inside a building or needs the " + body + " higher than it gets";
            distNote.setText("No distance works here: " + why + ".");
            distNote.icon(Ui.Icon.WARNING, p.bad).color(p.bad);
        } else if (!counted(at)) {
            distNote.setText("The ground beyond 3 km is not checked: look at the spot on the map.");
            distNote.icon(Ui.Icon.INFO, p.muted).color(p.muted);
        } else if (!here) {
            distNote.setText("Nothing works at " + Fmt.distance(distance()) + ". Nearest that does: "
                    + Fmt.distance(progressToDist(nearestOk(at))) + ".");
            distNote.icon(Ui.Icon.WARNING, p.bad).color(p.bad);
        } else {
            distNote.setText(all ? "" : "Red: distances with no result.");
            distNote.icon(Ui.Icon.INFO, p.muted).color(p.muted);
        }
    }

    /** The Distance slider with its results drawn on the track: tinted where a distance gives one, red where none does. */
    private final class DistSeek extends Ui.ThumbSeek {
        private boolean[] ok;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        DistSeek(Context c) { super(c); }

        void setOk(boolean[] ok) {
            this.ok = ok;
            invalidate();
        }

        @Override protected synchronized void onDraw(android.graphics.Canvas c) {
            if (ok != null) {
                float l = getPaddingLeft(), r = getWidth() - getPaddingRight(), cy = getHeight() / 2f, h = Ui.dp(getContext(), 7);
                for (int v = 0; v <= 100; v++) {
                    int e = v;
                    while (e < 100 && ok[e + 1] == ok[v]) e++;
                    float x0 = l + (r - l) * Math.max(0, v - 0.5f) / 100, x1 = l + (r - l) * Math.min(100, e + 0.5f) / 100;
                    paint.setColor(ok[v] ? Ui.withAlpha(p.accent, 0x55) : Ui.withAlpha(p.bad, 0xB0));
                    c.drawRect(x0, cy - h, x1, cy + h, paint);
                    v = e;
                }
            }
            super.onDraw(c);
        }
    }

    private void workOutSky() {
        final int g = ++skyGeneration;
        final boolean moon = moon(), setting = setting();
        final double dist = distance(), off = bodyOff;
        final int days = (int) look()[1];
        final long from = look()[0];
        final boolean both = any();
        new Thread(() -> {
            boolean[] ok = Sky.possible(moon, both || setting, subLat, subLon, from, days, dist, off, drone,
                    (lat, lon) -> host.ground(lat, lon));
            if (both) {                               // Any light: a height either light reaches is possible
                boolean[] rising = Sky.possible(moon, false, subLat, subLon, from, days, dist, off, drone,
                        (lat, lon) -> host.ground(lat, lon));
                for (int a = 0; a < ok.length && a < rising.length; a++) ok[a] |= rising[a];
            }
            post(() -> {
                if (g != skyGeneration || getParent() == null) return;
                if (golden()) for (int a = (int) Math.ceil(Light.GOLDEN_TOP) + 1; a < ok.length; a++) ok[a] = false;
                possible = ok;
                view.setImpossible(ok, why(ok));
                words();
            });
        }).start();
    }

    /** One line on why the shaded heights cannot be: too high for these days, or no ground to stand on. */
    private String why(boolean[] ok) {
        int top = -1;
        for (int a = 0; a < ok.length; a++) if (ok[a]) top = a;
        boolean blockedBelow = false;
        for (int a = 0; a < top; a++) blockedBelow |= !ok[a];
        String body = moon() ? "moon" : "sun", light = any() ? (moon() ? "moonset or moonrise" : "sunset or sunrise")
                : setting() ? (moon() ? "moonset" : "sunset") : (moon() ? "moonrise" : "sunrise");
        if (golden() && top >= 0 && top <= Light.GOLDEN_TOP + 1 && top < ok.length - 1)
            return "Golden hour is the sun no higher than " + Math.round(Light.GOLDEN_TOP) + "°";
        if (top < 0) return drone ? "The " + body + " is not there at " + light + " in these days"
                : "Every spot for this is on water or in a building";
        if (blockedBelow) return "Never there, or every spot is on water or in a building";
        if (top < ok.length - 1) return "The " + body + " is never that high at " + light + " in these days";
        return null;
    }

    /** Dragged into a shaded height: let go at its edge, and say why. */
    private void keepPossible() {
        if (possible == null) return;
        int a = (int) Math.round(bodyAlt);
        if (a >= 0 && a < possible.length && possible[a]) return;
        int best = -1;
        for (int i = 0; i < possible.length; i++) {
            if (possible[i] && (best < 0 || Math.abs(i - bodyAlt) < Math.abs(best - bodyAlt))) best = i;
        }
        String why = why(possible);
        if (best < 0) {
            if (why != null) host.say(why + ".");
            return;
        }
        bodyAlt = Math.max(0.3, best);
        if (why != null) host.say(why + ".");
    }

    private void lens(int dir) {
        double before = FrameMath.fovV(focal, portrait);
        focal = FrameMath.stepFocal(focal, dir);
        // The picture stays the same picture: what filled a third of the old frame fills a third of the new one.
        double f = FrameMath.fovV(focal, portrait) / before;
        topAngle *= f;
        bodyAlt = Math.max(0.3, bodyAlt * f);
        bodyOff *= f;
        panDeg *= f;                                   // the framing scales with the picture too
        if (!Double.isNaN(framePitch)) framePitch *= f;
        snapSits();
        changed(true);
        skyChanged();
    }

    /** The picture changed: draw it at once, and work out the spot again (a moment later, while fingers move). */
    private void changed(boolean settled) {
        draw();
        if (settled) prefs.edit().putFloat("compose_top", (float) topAngle).putString("compose_top_for", subLat + "," + subLon).apply();
        removeCallbacks(solveLater);
        if (settled) solve();
        else postDelayed(solveLater, 160);
    }

    /** How far to stand for this picture: the chosen day's spot once solved (its ground known), else on level ground. */
    private double distance() {
        // From the picture as it is now (a lens change or a pinch counts at once), with the chosen spot's ground.
        return clampDist(FrameMath.distanceFor(height, topAngle, rise()));
    }

    private double levelDistance() {
        return clampDist(FrameMath.distanceFor(height, topAngle, -FrameMath.EYE));
    }

    private static double clampDist(double d) {
        return Math.max(15, Math.min(30000, d));
    }

    private double rise() {
        return runs.isEmpty() ? -FrameMath.EYE : picked().rise;
    }

    // ---- the framing (3.3): where the camera points, apart from where the subject and the sun are ----

    double panDeg() { return panDeg; }

    double framePitch() { return framePitch; }

    /** The body's place on the subject: {degrees right of it, degrees up}. */
    double[] bodyPlace() { return new double[]{bodyOff, bodyAlt}; }

    double halfWidthDeg() { return FrameMath.fovH(focal, portrait) / 2; }

    private double autoPitch() {
        return FrameMath.aimPitch(FrameMath.fovV(focal, portrait), Math.max(bodyAlt, topAngle));
    }

    /**
     * The shot stays in the picture: the subject and the sun (or moon) both inside, with a little room at the edges.
     * Framing moves the picture, never takes what you placed out of it.
     */
    private void clampFrame() {
        // Room at the edges in proportion to the picture: towards the corners a wide lens bends things outward, and
        // at a long lens a fixed margin would swallow the whole picture (review, 2026-11-15).
        double halfW = halfWidthDeg() * 0.85, halfV = FrameMath.fovV(focal, portrait) / 2 * 0.8;
        double lo = Math.max(-halfW, bodyOff - halfW), hi = Math.min(halfW, bodyOff + halfW);
        panDeg = lo <= hi ? Math.max(lo, Math.min(hi, panDeg)) : bodyOff / 2;
        if (Double.isNaN(framePitch)) return;
        double pLo = Math.max(-halfV, bodyAlt - halfV), pHi = Math.min(topAngle + halfV, bodyAlt + halfV);
        framePitch = pLo <= pHi ? Math.max(pLo, Math.min(pHi, framePitch)) : (bodyAlt + topAngle) / 2;
    }

    /** Remembered, so the picture is framed the same when you come back (and carried to Your shot). */
    private void keepFrame() {
        getContext().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit()
                .putString("frame_pan", Double.toString(panDeg))
                .putString("frame_pitch", Double.isNaN(framePitch) ? "" : Double.toString(framePitch)).apply();
    }

    /** 6.47: the shot being changed: the day its picture is kept on (0: none), so it is a row of its own and stays picked. */
    private long keepMs;

    /** The answer shown, {moment, distance}, and a distance set, for the screen tests. */
    double[] pickedForTest() { return runs.isEmpty() ? new double[]{0, 0} : new double[]{picked().first, distance()}; }
    void distanceForTest(double m) { setDistance(m, true); }

    private static boolean sameDay(long a, long b) { return Math.abs(a - b) < 12 * 3_600_000L; }

    /**
     * 6.47 (owner: "go back and edit all options, including building the shot"): the picture as the shot has it: the
     * subject's size from its distance, the body where it stood then, the side of the day, the lens, the framing and the day.
     */
    void seed(double youLat, double youLon, long ms, double pan, double pitch) {
        double az = Astro.bearing(youLat, youLon, subLat, subLon);
        double[] at = moon() ? Astro.moon(ms, subLat, subLon) : Astro.sun(ms, subLat, subLon);
        double[] later = moon() ? Astro.moon(ms + 600_000L, subLat, subLon) : Astro.sun(ms + 600_000L, subLat, subLon);
        light = later[1] > at[1] ? 1 : 0;
        if (moon()) while (moonFull > 0 && Astro.moonLit(ms) < FULL_LIT[moonFull]) moonFull--;
        double dist = clampDist(Astro.distance(youLat, youLon, subLat, subLon));
        double fovV = FrameMath.fovV(focal, portrait);
        topAngle = Math.max(0.05, Math.min(fovV * 0.9, FrameMath.topAngle(height, dist, Heights.rise(getContext(), youLat, youLon, subLat, subLon, kind == 5 ? height : 0))));
        double off = FrameMath.diff(at[0], Astro.norm360(Astro.bearing(subLat, subLon, youLat, youLon) + 180));
        if (Math.abs(off) < FrameMath.fovH(focal, portrait) && at[1] > 0) {   // not a shot with the body behind you
            bodyOff = off;
            bodyAlt = Math.max(0.3, Math.min(60, at[1]));
            sits = -1;                             // where you put it: no key pulls it away
            panDeg = pan;
            framePitch = pitch;
            keepMs = ms > System.currentTimeMillis() ? ms : 0;
        } else {
            sits = 2;
            panDeg = 0;
            framePitch = Double.NaN;
            snapSits();
        }
        prefs.edit().putInt("stand_place", sits).apply();
        keepFrame();
        buildKinds();
        buildSits();
        changed(true);
        skyChanged();
    }

    /** Which way the camera looks: at the subject. Known once a day is found; until then, any way will do. */
    private double aim() {
        return runs.isEmpty() ? 180 : Astro.norm360(picked().bodyAz - bodyOff);
    }

    // ---- the buildings (6.48, owner: "the composer doesn't show the 3D building, but the general subject") ----

    private Buildings.Area roundSubject, houses;   // round the subject; and with those of the spot in the picture
    private boolean askedRound;
    private Run housesFor;                         // the spot whose buildings are in (or were asked for)
    private boolean housesIn;
    private Runnable askHouses;

    /**
     * The subject in its own mapped shape with what stands round it, as the viewfinder draws them, seen from the spot this
     * picture asks for. Those round the subject are read once, whichever way you will look; those of the spot come once the
     * answer has stood still a moment, and the last ones stay meanwhile.
     */
    private void houses(double aim) {
        Context c = getContext();
        if (!Buildings.on(c)) return;
        if (!askedRound) {
            askedRound = true;
            Buildings.fetchRound(c, subLat, subLon, a -> {
                roundSubject = a;
                houses = Buildings.join(houses, a);
                if (a != null && getParent() != null) draw();
            });
        }
        Run r = runs.isEmpty() ? null : picked();
        if (r != null && !solving && turning == null && (r != housesFor || !housesIn)) {
            double way = Astro.norm360(r.bearing + 180);
            Buildings.Area a = Buildings.get(c, r.lat, r.lon, way);
            if (a != null) {
                houses = Buildings.join(a, roundSubject);
                housesIn = true;
            } else if (r != housesFor) {
                housesIn = false;
                if (askHouses != null) removeCallbacks(askHouses);
                askHouses = () -> Buildings.fetch(c, r.lat, r.lon, way, () -> { if (getParent() != null) draw(); });
                postDelayed(askHouses, 700);
            }
            housesFor = r;
        }
        if (houses == null) return;
        double[] at = Astro.destination(subLat, subLon, Astro.norm360(aim + 180), distance());
        view.setBuildings(houses, at[0], at[1], subLat, subLon);
    }

    private void draw() {
        // Whatever changed (lens, Turn, pinch, a framing remembered from another time), the shot stays in the picture
        double wasPan = panDeg, wasPitch = framePitch;
        clampFrame();
        if (wasPan != panDeg || !(wasPitch == framePitch || (Double.isNaN(wasPitch) && Double.isNaN(framePitch)))) keepFrame();
        double fovV = FrameMath.fovV(focal, portrait), aim = aim();
        boolean solved = !runs.isEmpty();
        view.setLens(focal, portrait);
        view.setAim(aim + panDeg, Double.isNaN(framePitch) ? FrameMath.aimPitch(fovV, Math.max(bodyAlt, topAngle)) : framePitch, false);
        if (centre != null) centre.setVisibility(panDeg != 0 || !Double.isNaN(framePitch) ? VISIBLE : GONE);   // 6.49: its room is for what is said
        view.setSubject(aim, distance(), height, kind, aim + bodyOff, false, rise());
        view.setCompose(moon(), solved);
        houses(aim);
        long t = solved ? picked().first : from;
        double lit = Astro.moonLit(t);
        // The sky takes its colour from the sun: where it really is when the moon is placed, where you put it otherwise.
        double sunAlt = moon() ? Astro.sun(t, subLat, subLon)[1] : bodyAlt;
        if (moon()) view.setBodies(aim + 180, sunAlt, aim + bodyOff, bodyAlt, lit, Astro.moonWaxing(t));   // the sun behind you
        else view.setBodies(aim + bodyOff, bodyAlt, 0, -90, lit, true);
        lensLabel.setText(Math.round(focal) + " mm · " + Spots.phoneZoom(focal));   // 6.40: as the viewfinder
        if (distValue != null) {
            distValue.setText(Fmt.distance(distance()));
            if (!distBar.isPressed()) distBar.setProgress(distToProgress(distance()));
        }
        words();
        showTurn();
    }

    private Runnable askBuildings;

    /**
     * 3.14 (owner: a sunset went behind a block): is a building in the way from this spot, towards the body at its
     * first time? Said, not refused: a height can be a guess. On foot only (a drone flies over). The buildings are
     * asked for once the picture has stood still a moment, not on every drag.
     */
    private String building(Run r, String body) {
        Context c = getContext();
        if (drone || !Buildings.on(c)) return "";
        String sun = hidesBody(r, body);
        if (!sun.isEmpty() || Buildings.ignored(c, subLat, subLon)) return sun;
        // 6.48: the glass building in the picture, said (3.18 left it out here): it stands before the subject
        Buildings.Cover cover = Buildings.cover(Buildings.get(c, r.lat, r.lon, Astro.norm360(r.bearing + 180)), r.lat, r.lon, subLat, subLon, height);
        String told = Buildings.coverTold(cover);
        return told.isEmpty() ? "" : told + " Stand closer or farther (Distance, in More choices), or pick another day.";
    }

    private String hidesBody(Run r, String body) {
        Context c = getContext();
        double[] pos = moon() ? Astro.moon(r.first, r.lat, r.lon) : Astro.sun(r.first, r.lat, r.lon);
        if (Buildings.get(c, r.lat, r.lon, pos[0]) == null) {
            if (askBuildings != null) removeCallbacks(askBuildings);
            askBuildings = () -> Buildings.fetch(c, r.lat, r.lon, pos[0], () -> { if (getParent() != null) words(); });
            postDelayed(askBuildings, 1200);
            return "";
        }
        Buildings.Hit b = Buildings.hides(c, r.lat, r.lon, pos[0], subLat, subLon);
        if (b == null || b.alt < bodyAlt - FrameMath.BODY_RADIUS) return "";
        return "A building " + Fmt.distance(b.dist) + " that way, " + (b.guessed ? "about " : "") + Fmt.height(b.height)
                + " tall, hides the " + body + " from this spot. Stand closer or farther (Distance, in More choices), "
                + "or drag the " + body + " higher than " + Math.round(Math.ceil(b.alt + FrameMath.BODY_RADIUS)) + "°\u00A0up.";
        // 3.25 (Ali, phase 3 B-12): the keys that work are named; another When did not help (it is the same way)
    }

    /**
     * 3.23 (sweep S4, S5): which way to move the body, from the heights it can really be at: lower only when a lower
     * height works, higher under the midnight sun, and Look in when none works in these days (polar night).
     */
    private String neverAdvice(String body) {
        if (possible != null) {
            int at = (int) Math.max(0, Math.min(possible.length - 1, Math.round(bodyAlt)));
            boolean lower = false, higher = false;
            for (int a = 0; a < possible.length; a++) {
                if (!possible[a]) continue;
                if (a < at) lower = true;
                if (a > at) higher = true;
            }
            if (!lower && !higher) return "The " + body + " does not get that high here in these days. Try Days: The coming year, or another light.";
            if (!lower) return "Put the " + body + " higher in the picture, or try another light.";
        }
        return "Put the " + body + " lower in the picture, or try another light.";
    }

    private void words() {
        Context c = getContext();
        String who = subjectName == null ? "the subject" : subjectName;
        String body = moon() ? "moon" : "sun";
        if (runs.isEmpty()) {
            headline.setText(solving ? "Working it out…" : "The " + body + " never gets there here");
            distLine.setVisibility(GONE);
            sub.setText(solving ? "Finding where to stand for this picture." : neverAdvice(body));
            stand.setEnabled(false);
            stand.setAlpha(0.5f);
            whenHolder.removeAllViews();
            reason.setVisibility(GONE);
            showTurn();
            showSettings();
            return;
        }
        Run r = picked();
        double bearing = Astro.bearing(subLat, subLon, r.lat, r.lon);
        // 3.19.7 (owner): the soonest first, then its distance named as Distance (not "Stand 459 m", which read as an order)
        long soonestAt = Long.MAX_VALUE;
        for (Run x : runs) soonestAt = Math.min(soonestAt, x.first);
        String hl = (r.first == soonestAt ? "Soonest · " : "") + (any() ? lightOf(r) + " · " : "") + Fmt.when(c, r.first, tz);
        headline.setText(Ui.keyed(p, hl, Ui.timeIn(hl)));   // 6.28: the time in the body's colour, as Home's key words
        distLine.setVisibility(VISIBLE);
        distLine.setText("Distance " + Fmt.distance(distance()) + " " + Astro.compass(bearing) + " of " + who);
        double dif = Heights.difference(c, r.lat, r.lon, subLat, subLon);
        String level = drone || Double.isNaN(dif) || Math.abs(dif) < 3 ? ""
                : " · " + Fmt.height(Math.abs(dif)) + (dif > 0 ? " below" : " above") + " its ground";
        // Ali (2026-11-20): "pinch" alone left him stuck; the Distance slider in Settings does the same with a finger
        // 3.23 (phase 3, B-13): the same reason as Settings' Distance note, with the distance that works when known
        int near = distOk == null ? -1 : nearestOk(Math.max(0, Math.min(100, distToProgress(distance()))));
        String ground = drone || r.ground == Ground.LAND || r.ground == Ground.UNKNOWN ? ""
                : "That spot is " + (r.ground == Ground.WATER ? "on water" : "inside a building") + ". "
                + (near >= 0 ? "Distance " + Fmt.distance(progressToDist(near)) + " works: set it in More choices."
                : "Pinch the subject, or set the distance in More choices.");
        // The light and the height then, not only "Sunset": a sun 9° up at 2:45 PM is daylight (Ali, 2026-11-15)
        String up = Math.round(bodyAlt) + "°\u00A0up";
        String light = moon() ? up + " · " + Math.round(Astro.moonLit(r.first) * 100) + "% lit" : Light.name(Light.of(bodyAlt)) + ", " + up;
        // One short line: when, the light, the ground; the days are in the When chooser (owner, 3.4: "wasted space")
        sub.setText(Fmt.times(c, r.first, r.last, tz) + " · " + light + level);
        sub.setTextColor(p.muted);
        // A spot no one can stand on: the main key is greyed and the reason is said under it
        boolean usable = ground.isEmpty();
        // 3.23 (sweep S1): while the new answer is worked out the old one is greyed and cannot be taken
        boolean ready = usable && !solving && turning == null;
        stand.setEnabled(ready);
        stand.setAlpha(ready ? 1f : 0.5f);
        for (View v : new View[]{headline, distLine, sub}) v.setAlpha(solving && turning == null ? 0.5f : 1f);
        // Ali (2026-11-20): "Soonest · Tomorrow 16:05" over a greyed Stand here read as an answer. With no spot to stand
        // on, the headline says so; the time stays in the line under it.
        if (!usable) headline.setText(r.ground == Ground.WATER ? "No spot on land for this picture" : "No spot outside a building for this picture");
        // 3.22 (owner): a warning only when something is wrong with this answer. Why the sky is shaded is said on the
        // shading itself, and when the sun is dragged into it; not under every answer.
        if (turning != null) return;                  // 6.53: the building turns under a finger: its spot is looked at after
        String red = !usable ? ground : building(r, body);
        reason.setText(red);
        reason.setVisibility(red.isEmpty() ? GONE : VISIBLE);
        whenHolder.removeAllViews();
        String[] names = new String[runs.size()];
        for (int i = 0; i < names.length; i++) names[i] = (any() ? lightOf(runs.get(i)) + " · " : "")
                + Fmt.days(c, runs.get(i).first, runs.get(i).last, tz);
        whenHolder.addView(Ui.oneLine(Ui.dropdown(c, p, "When", names, Math.min(pick, runs.size() - 1), idx -> {
            pick = idx;
            if (keepMs > 0) keepMs = runs.get(idx).first;
            paths();
            draw();
            words();
            distChanged();
        })), new LinearLayout.LayoutParams(-1, -2));
        showSettings();
    }

    /**
     * From the picture to the place. The body's height in the picture is its height in the sky, so the times are
     * the times it passes that height (going down for a sunset, up for a sunrise). At each, it stands at some
     * compass bearing; the camera must look bodyOff degrees to the left of that to see the subject, so you stand
     * on the opposite side of the subject. Days that give the same spot are one run.
     */
    private void solve() {
        removeCallbacks(solveLater);
        final int g = ++generation;
        final boolean moon = moon(), setting = setting();
        final double alt = bodyAlt, off = bodyOff, dist = levelDistance(), top = topAngle, tall = height;
        final Context app = getContext().getApplicationContext();
        solving = true;
        words();                          // the old answer greys at once (sweep S1)
        final boolean both = any();
        final double minLit = FULL_LIT[moonFull];
        final long[] win = look();
        final long keep = keepMs;
        new Thread(() -> {
            List<Run> out = new ArrayList<>();
            List<Turns.Stop> all = new ArrayList<>();
            for (int side = 0; side < (both ? 2 : 1); side++) {
            boolean sets = both ? side == 0 : setting;
            List<Astro.Hit> hits = win[1] <= 0 ? new ArrayList<>()
                    : Astro.upcomingPasses(moon, subLat, subLon, alt, sets, win[0], (int) win[1]);
            double firstBearing = 0;
            int start = out.size();
            boolean past = false;                              // as many runs as are listed: only the day kept joins them
            for (Astro.Hit h : hits) {
                if (moon && h.lit < minLit) continue;          // How full (3.6)
                double az = (moon ? Astro.moon(h.timeMs, subLat, subLon) : Astro.sun(h.timeMs, subLat, subLon))[0];
                double bearing = Astro.norm360(az - off + 180);
                all.add(new Turns.Stop(h.timeMs, az, Astro.norm360(az - off), !sets));
                // 6.47: the day of the shot being changed starts a run of its own, however many come before it
                if (out.size() == start || Math.abs(FrameMath.diff(bearing, firstBearing)) > 1.0 || keep > 0 && sameDay(h.timeMs, keep)) {
                    past |= out.size() - start >= (both ? 3 : 6);
                    if (past && !(keep > 0 && sameDay(h.timeMs, keep))) continue;   // 6.53: every day counts for Rotate
                    Run r = new Run();
                    r.rises = !sets;
                    r.first = r.last = h.timeMs;
                    r.bodyAz = az;
                    double[] at = Astro.destination(subLat, subLon, bearing, dist);
                    r.lat = at[0];
                    r.lon = at[1];
                    r.bearing = bearing;
                    r.dist = dist;
                    out.add(r);
                    firstBearing = bearing;
                } else if (!past || out.get(out.size() - 1).last > h.timeMs - 40 * 3_600_000L) {
                    out.get(out.size() - 1).last = h.timeMs;
                }
            }
            }
            // The ground (3.2): a subject on higher ground looks taller, so for the same picture you stand farther
            // away. The spot moves, so its ground is asked again once; two rounds settle it.
            for (int round = 0; round < 2 && !out.isEmpty(); round++) {
                if (g != generation) return;
                double[] la = new double[out.size() + 1], lo = new double[out.size() + 1];
                for (int i = 0; i < out.size(); i++) {
                    la[i] = out.get(i).lat;
                    lo[i] = out.get(i).lon;
                }
                la[out.size()] = subLat;
                lo[out.size()] = subLon;
                Heights.fetchNow(app, la, lo);
                if (!Heights.known(app, subLat, subLon)) break;
                for (Run r : out) {
                    if (!Heights.known(app, r.lat, r.lon)) continue;
                    r.rise = Heights.rise(app, r.lat, r.lon, subLat, subLon, kind == 5 ? tall : 0);
                    r.dist = clampDist(FrameMath.distanceFor(tall, top, r.rise));
                    double[] at = Astro.destination(subLat, subLon, r.bearing, r.dist);
                    r.lat = at[0];
                    r.lon = at[1];
                }
            }
            if (!drone) for (Run r : out) {
                if (g != generation) return;
                r.ground = host.ground(r.lat, r.lon);
            }
            post(() -> {
                if (g != generation || getParent() == null) return;
                solving = false;
                if (!turnBar.isPressed()) turning = null;      // a finger is turning it again already
                runs.clear();
                runs.addAll(out);
                turns = Turns.of(all);
                pick = Math.min(pick, Math.max(0, runs.size() - 1));
                int near = -1;                    // both a sunrise and a sunset can be within twelve hours: the nearer
                if (keep > 0) for (int i = 0; i < runs.size(); i++) if (sameDay(runs.get(i).first, keep)
                        && (near < 0 || Math.abs(runs.get(i).first - keep) < Math.abs(runs.get(near).first - keep))) near = i;
                if (near >= 0) pick = near;
                else if (keep > 0) pick = 0;      // its day is not among these any more: the soonest
                paths();
                draw();
                distChanged();
                workOutTurns();
            });
        }).start();
    }

    /** How the body moves through the picture on the chosen day. */
    private void paths() {
        if (runs.isEmpty()) {
            view.setPaths(null, null, null, null, null);
            return;
        }
        long t0 = picked().first / 600000L * 600000L;
        java.text.SimpleDateFormat hf = Fmt.timeFormat(getContext(), tz);
        java.util.Calendar cal = java.util.Calendar.getInstance(tz);
        for (int i = 0; i < N; i++) {
            long t = t0 + (i - N / 2) * 600000L;
            double[] q = moon() ? Astro.moon(t, subLat, subLon) : Astro.sun(t, subLat, subLon);
            pAz[i] = q[0];
            pAlt[i] = q[1];
            cal.setTimeInMillis(t);
            labels[i] = cal.get(java.util.Calendar.MINUTE) == 0 ? hf.format(new java.util.Date(t)) : null;
        }
        if (moon()) view.setPaths(hidAz, hidAlt, pAz, pAlt, labels);
        else view.setPaths(pAz, pAlt, hidAz, hidAlt, labels);
    }

    private void go() {
        if (runs.isEmpty() || solving) return;
        Run r = picked();
        if (!drone && (r.ground == Ground.WATER || r.ground == Ground.BUILDING)) {
            host.say("No place to stand there. Change the distance.");
            return;
        }
        keepFrame();
        host.composed(r.lat, r.lon, r.first, focal, portrait, height, kind, panDeg, framePitch);
    }

    // ---- the subject's height: this picture cannot be planned without it ----

    private android.app.AlertDialog dialog;

    boolean closeDialog() {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
            dialog = null;
            return true;
        }
        return false;
    }

    private void askHeight() {
        dialog = HeightDialog.show(getContext(), p, height, kind, true, (h, k) -> {
            if (h > 0) height = h;
            kind = k;
            snapSits();
            changed(true);
            skyChanged();
        });
    }

}
