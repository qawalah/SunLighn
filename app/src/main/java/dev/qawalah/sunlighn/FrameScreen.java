package dev.qawalah.sunlighn;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.provider.CalendarContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The viewfinder, on the whole screen, in one of two layouts (3.16, Settings): Answer band (the moment in a band of the
 * body's colour, the picture, a tuning scale for time, the lens, the keys) or Camera (the picture on the whole screen,
 * the time over the sky, the controls over the land, one orange Lined up key). Always dark, like the back of a camera.
 */
final class FrameScreen extends FrameLayout implements SensorEventListener {
    interface Host {
        void closeFrame();
        /** Help: how the viewfinder works (3.20). */
        void showFrameGuide();
        /** The time under the ruler changed: the map shows the sun and moon at that time. */
        void frameTime(long ms);
        void frameLens(double focalMm, boolean portrait);
        void subjectHeight(double metres, int kind);
        void say(String message);
        /** With one key. */
        default void say(String message, String action, Runnable run) { say(message); }
        /** Is this moment a planned shoot? */
        boolean planned(long ms);
        /** Plan this moment as a shoot (with its reminder), or take it off the list. */
        void planShoot(long ms, Runnable changed);
        /** You moved (the Move map): the same point everywhere in the app. False if refused (too close). */
        boolean moveYou(double lat, double lon);
        /** 6.42: is this very moment a saved shot? The key says so. */
        default boolean kept(long ms) { return false; }
        /** Save this moment as a shot, in one press. */
        void saveShot(long ms);
        /** The words and the link that open this moment on another phone (6.41); null with no line. */
        void shareWords(long ms, boolean moon, double panDeg, double pitch, java.util.function.Consumer<String> go);
        /** The map look the user chose, for the Move map. */
        void styleMap(org.osmdroid.views.MapView m);
        /** AR (3.5): may the camera be used? If not asked yet, ask, and call back with the answer. */
        void askCamera(java.util.function.Consumer<Boolean> answer);
        /** May the phone's location be read without asking? (3.26: calibrating from where you are) */
        boolean mayLocate();
        /** Where the phone is, {lat, lon}, or null; asks for the location first when {@code ask}. */
        void myLocation(boolean ask, java.util.function.Consumer<double[]> got);
    }

    /** Everything the screen needs to know about the line. */
    static final class Line {
        double youLat, youLon, subLat, subLon;
        int mode;                 // 0 = behind subject, 1 = behind you
        double height;            // metres, 0 = not known
        int kind;
        String name;              // the subject's name, or null
        TimeZone tz;
        long sunNext = -1, moonNext = -1;   // the next time each is on the line, -1 if never
        boolean moon;                       // the shot's body: the viewfinder shows only it (owner, 3.4)
        boolean free;                       // Now (3.24): no subject, no line; the subject point only says where to aim
        /** 6.1, Where I'll stand (free too): drag turns, a day row jumps through the year, Move walks, Save keeps it. */
        boolean roam;
        /** 4.10: show the other body too (Now's Both; else the viewfinder's own Both key, remembered) */
        Boolean both;
        double panDeg = 0;                  // the framing from Build the shot (3.3)
        /** 6.3, Describe it: other subjects to draw, each {lat, lon, height, kind}, and their names; the gap's point unseen */
        double[][] extras;
        String[] extraNames;
        boolean hideSubject;
        double pitch = Double.NaN;          // its tilt; NaN: aimed as usual
        /** 6.12: the body's place beside the subject, degrees to the right of it (0: right behind it) */
        double offsetDeg = 0;
    }

    private static final int N = 97;                 // sixteen hours of path, a point every ten minutes
    private static final long TEN_MIN = 600000L;

    // 3.16 colours: the case of the Answer band, the bands of the body, the needle.
    private static final int CASE = 0xFF1C1C1B, CARD = 0xFF262624, KEY_FILL = 0xFF2E2E2B;
    private static final int TEXT = 0xFFEDEAE3, SOFT = 0xFFC9C5BC, MUTED = 0xFFA7A39A;
    private static final int BAND_SUN = 0xFFEE7A1A, BAND_MOON = 0xFF6E5BD6, INK_SUN = 0xFF1A1208, INK_MOON = 0xFFFFFFFF;

    private final Ui.Palette p;
    private final Host host;
    private final Line line;
    private final int layout;
    private int body;                        // the body the words are about: orange sun, violet moon (6.22: the one shown)
    private Ui.IconButton saveKey;            // 6.22: takes the colour of the body shown
    private boolean seeking;                  // 6.22: a search for the next or the last lined-up moment is under way
    private int showing;                     // 5.14: the bodies shown: 0 the sun, 1 the moon, -1 both
    private final FrameView view;
    private final FrameLayout sceneBox;      // the picture (and the camera behind it in AR)
    private final TimeRuler ruler;
    private final LinearLayout panel, topBar;
    private final TextView title;
    private LinearLayout column, topBlock;   // Answer band: everything top to bottom; Camera: the words over the sky
    private View lensBar;                    // the lens control: a stepper (band) or a scale (camera)
    private TextView lensLabel, hint;
    private TextView bandLabel, bandTime, bandNums;   // Answer band
    private LinearLayout band;
    private TextView headline, status, read;                                        // Camera
    private LinedKey linedKey;
    private LinearLayout linedCol;
    private LensScale lensScale;
    private TextView houseRead;              // what the buildings are doing (3.14.1), one quiet line
    private final Ui.IconButton liveKey;
    private final List<Long> hits = new ArrayList<>();       // the lined-up moments near the time shown

    private long cursorMs;
    private double focal;
    private boolean portrait;
    private boolean winPortrait;               // 6.26: the window's own way round, to tell a real turn of the phone
    private double manualPitch = Double.NaN;
    /** 6.4: the body's height the picture was aimed at; kept while the time moves (owner: no tilting after it) */
    private double aimBody = Double.NaN;
    private long pathCenter = Long.MIN_VALUE, marksCenter = Long.MIN_VALUE;
    private final double[] sunAz = new double[N], sunAlt = new double[N], moonAz = new double[N], moonAlt = new double[N];
    private final String[] labels = new String[N];
    private int insetTop, insetBottom;

    // Live: the view follows the phone's compass and tilt.
    private boolean live;
    private SensorManager sensors;
    private double liveAz = Double.NaN, livePitch;
    private float declination;

    FrameScreen(Context c, Host host, Line line, long startMs, double focal, boolean portrait) {
        super(c);
        this.p = new Ui.Palette(c, true);
        this.host = host;
        this.line = line;
        this.cursorMs = startMs;
        this.focal = focal;
        this.portrait = portrait;
        this.layout = Ui.viewfinder(c);
        this.body = line.moon ? 0xFFAE9FFF : 0xFFF7A33A;
        setBackgroundColor(layout == Ui.VF_BAND ? CASE : 0xFF05070D);
        setClickable(true);

        view = new FrameView(c);
        view.setOnly(line.moon);
        // 5.14 (owner: "that button should be a toggle: sun, moon, both"): which bodies show. 6.32 (owner: "I was
        // planning a sun shot and the viewfinder opened in moon mode"): every viewfinder opens on the shot's own body
        // (Both for a sun-and-moon shot, Now's choice from Now); the key's choice is no longer carried to the next shot
        int rel = line.both != null && line.both ? 2 : 0;
        showing = rel == 2 ? -1 : rel == 1 ? (line.moon ? 0 : 1) : (line.moon ? 1 : 0);
        view.setShowing(showing);
        view.setListener(new FrameView.Listener() {
            @Override public void onScrubPx(float dx) { ruler.dragBy(dx); }
            @Override public void onLook(boolean moon) { look(moon); }
            @Override public void onLookBack() { if (framed != null) unlook(); else turnTo(0, Double.NaN); }
            @Override public void onTap() { if (playing != 0) play(0); }
            @Override public void onYearHit(long t) { if (playing != 0) play(0); unlook(); jump(t); }   // 6.45: a tap anywhere on the picture stops the play
            @Override public void onTilt(double pitch) {
                stopTurn();
                manualPitch = Math.max(-30, Math.min(89, pitch));
                update();
            }
            @Override public void onFocal(double f, boolean settled) {
                FrameScreen.this.focal = f;
                if (settled) host.frameLens(f, FrameScreen.this.portrait);
                update();
            }
            @Override public void onAimReset() { aimAgain(); }
            @Override public void onTurn(double d) {
                stopTurn();
                line.panDeg = Astro.norm360(line.panDeg + d + 180) - 180;
                update();
            }
        });
        view.setChip(layout == Ui.VF_CAMERA);  // 6.40: the band says "Lined up" already
        view.setName(line.name);
        view.setTurns(true);                  // 6.5 (owner: "swiping left and right change composition, not time, in all")
        sceneBox = new FrameLayout(c);
        sceneBox.addView(view, new LayoutParams(-1, -1));
        sceneBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (fitBox && (b - t != ob - ot || r - l != or - ol)) sceneBox.post(this::fitPicture);
        });

        ruler = new TimeRuler(c, p);
        ruler.setStyle(layout == Ui.VF_BAND ? TimeRuler.TUNING : TimeRuler.SLIM);
        ruler.setPlace(line.youLat, line.youLon, line.tz);
        ruler.setListener(this::scrubbed);
        ruler.setHint();

        // 6.44 (owner: "simplify the viewfinder"; a blind run: "twenty keys … I expected to see the picture and one time
        // control"): Back, whose picture it is, and ⋯, which holds what is done once in a while (Remind me, Share, the
        // subject's height, Turn, Help). Remind me and Share are on Your shot too, one Back away.
        topBar = new LinearLayout(c);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        Ui.IconButton close = key(topBar, Ui.Icon.BACK, "Back", "Back");
        close.setOnClickListener(v -> host.closeFrame());
        title = Ui.text(c, line.free ? (line.roam ? "From your spot" : "Now") : line.name == null ? "Your shot" : line.name,
                16, 600, layout == Ui.VF_BAND ? TEXT : 0xFFF5F2EC);
        title.setGravity(Gravity.CENTER);
        steady(title);
        if (layout == Ui.VF_CAMERA) title.setShadowLayer(Ui.dp(c, 4), 0, Ui.dp(c, 1), 0x80000000);
        topBar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        // 6.59 (owner: "a button to show all alignment as multiple instances, and all paths of moon and sun through the year")
        yearKey = key(topBar, Ui.Icon.YEAR, "Year", line.free ? "Year: the sun's and moon's paths through the year"
                : "Year: every time it lines up this year, and the paths through the year");
        yearKey.setOnClickListener(v -> toggleYear());
        key(topBar, Ui.Icon.MORE, "More", line.free ? "More: turn the camera, help"
                : "More: remind me, share, height, turn, help").setOnClickListener(v -> moreMenu());

        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setClickable(true);

        calibrate = Ui.smallButton(c, p, "Calibrate the compass");
        calibrate.setContentDescription("Calibrate the compass");
        calibrate.setOnClickListener(v -> openCalibrate());
        calibrate.setVisibility(GONE);                // only while AR is on
        hint = Ui.text(c, "", 12, 400, 0xFFA3A09A);
        hint.setGravity(Gravity.CENTER);
        hint.setVisibility(GONE);                     // shows with AR on

        LinearLayout keys = new LinearLayout(c);
        keys.setGravity(Gravity.CENTER);
        keys.setTag("weighted");
        liveKey = key(keys, Ui.Icon.LIVE, "AR", "AR: follow the way the phone points");   // was Compass (owner, 3.26)
        liveKey.setOnClickListener(v -> setLive(!live));
        // 6.45 (owner: "make the moon easier to find"; it was the hardest thing in three rounds of blind runs, folded under More
        // choices): the sun and the moon stand either side of Save, and pressing one turns the picture to it
        showKeys[0] = key(keys, Ui.Icon.SUN, "Sun", "Show the sun");
        showKeys[0].setOnClickListener(v -> toggle(false));
        // 6.2 (owner): Save is the main key, in the middle of the row at the foot, filled in the body's colour.
        // The Camera layout keeps its shutter ("Take the shot", 3.19.6) for it.
        if (layout != Ui.VF_CAMERA) {
            Ui.IconButton save = key(keys, Ui.Icon.SAVED, "Save", "Save this shot");
            save.setBackground(Ui.shape(c, line.moon ? BAND_MOON : BAND_SUN, 0, 99, false));
            save.tint(line.moon ? INK_MOON : INK_SUN);
            ((TextView) ((LinearLayout) save.getParent()).getChildAt(1)).setTextColor(TEXT);
            save.setOnClickListener(v -> {
                host.saveShot(cursorMs);
                update();      // the key says Saved
            });
            save.setTag("save");
            saveKey = save;
        }
        if (layout == Ui.VF_CAMERA) keys.addView(linedKey(c), new LinearLayout.LayoutParams(Ui.dp(c, 92), -2));
        showKeys[1] = key(keys, Ui.Icon.MOON, "Moon", "Show the moon");
        showKeys[1].setOnClickListener(v -> toggle(true));
        Ui.IconButton move = key(keys, Ui.Icon.MOVE, "Move", "Move: walk where you stand");
        move.setOnClickListener(v -> { if (walkPanel == null) openWalk(); else closeWalk(); });

        if (line.free && !line.roam) {      // Now (3.24): nothing to save or walk round; 6.1: Where I'll stand does both
            ((View) move.getParent()).setVisibility(GONE);
            View save = keys.findViewWithTag("save");
            if (save != null) ((View) save.getParent()).setVisibility(GONE);
        }
        keysRow = keys;
        if (layout == Ui.VF_BAND) buildBand(c, keys); else buildCamera(c, keys);
        // 6.44: one control for time: the day over its scale. The lens, the sun or moon shown, the lined-up moments and
        // the play keys fold under one More choices row, as everywhere else in the app; open or folded, it is kept.
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 48));
        dl.leftMargin = dl.rightMargin = Ui.dp(c, 12);
        View days = dayRow(c);
        rows.add(days);
        panel.addView(days, Math.max(0, panel.indexOfChild(layout == Ui.VF_BAND ? rulerCard : ruler)), dl);
        // 6.54 (owner, the empty strip under the picture circled: "Next and previous within the same line, the focal length a
        // small button there"): ‹ Last time · the lens · Next time ›, right under the picture; More choices went (nothing was
        // left in it)
        View times = timesRow(c);
        if (times != null) {
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 44));
            tl.leftMargin = tl.rightMargin = Ui.dp(c, 12);
            tl.bottomMargin = Ui.dp(c, 4);
            rows.add(times);
            panel.addView(times, panel.indexOfChild(days), tl);
        }
        sayMore();

        panel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place());
        if (topBlock != null) topBlock.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place());
        side = new android.widget.ScrollView(c);
        side.setVerticalScrollBarEnabled(false);
        side.setFillViewport(true);
        sideCol = new LinearLayout(c);
        sideCol.setOrientation(LinearLayout.VERTICAL);
        side.addView(sideCol, new android.widget.ScrollView.LayoutParams(-1, -2));
        sideBox = new LinearLayout(c);
        sideBox.setOrientation(LinearLayout.VERTICAL);
        sideBox.addView(side, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (Ui.sideways(c) || Ui.windowDp(c)[1] < SHORT_DP) arrange();
        else if (layout == Ui.VF_BAND && Ui.wide(c)) fitBox = true;   // 6.35: an upright tablet (laid out above)
        // 5.1: the phone on its side is the camera on its side; 5.1.2: the window's own shape (split screen, a tablet)
        // 6.26 (owner: "always start the viewfinder in landscape"): the picture opens as a landscape frame, whichever way the
        // phone is held; Turn changes it, and turning the phone itself still turns it (relayout)
        this.winPortrait = !Ui.landscape(c);
        this.portrait = false;
        host.frameLens(focal, false);
        applyInsets();
        if (focusMoon() != line.moon) paintBody(); else update();   // 6.22: shown alone, the other body leads the words
        askGround();
    }

    /**
     * Answer band (3.16): the case, the moment in a band of the body's colour, the picture, then the tuning scale, the
     * lens and the keys. A tap on the band goes to the moment it names.
     */
    private void buildBand(Context c, LinearLayout keys) {
        column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        addView(column, new LayoutParams(-1, -1));
        topBar.setBackgroundColor(CASE);
        column.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        int ink = line.moon ? INK_MOON : INK_SUN;
        band = new LinearLayout(c);
        band.setOrientation(LinearLayout.VERTICAL);
        band.setBackgroundColor(line.moon ? BAND_MOON : BAND_SUN);
        // 3.22 (owner, the third time: "the upper card still takes a lot of space"): one row, about half the height.
        // The time on the left; beside it three short lines: lined up and the day, the light and how soon, the numbers.
        band.setOrientation(LinearLayout.HORIZONTAL);
        band.setGravity(Gravity.CENTER_VERTICAL);
        band.setPadding(Ui.dp(c, 16), Ui.dp(c, 6), Ui.dp(c, 16), Ui.dp(c, 6));
        band.setClickable(true);
        band.setContentDescription(line.moon ? "Moon lined up" : "Sun lined up");
        // 6.15 (first-use review: a tap on the band did nothing in a view with no subject): it always answers
        band.setOnClickListener(v -> {
            if (line.free) { host.say("Nothing lines up here: this view has no subject."); return; }
            long t = homeHit();
            if (t > 0) { unlook(); jump(t); }
            else host.say("The " + (focusMoon() ? "moon" : "sun") + " does not line up here in these days.");
        });
        bandTime = Ui.text(c, "", 26, 700, ink);
        Ui.figures(c, bandTime, 500);
        bandTime.setLetterSpacing(-0.02f);
        bandTime.setFontFeatureSettings("tnum");
        bandTime.setIncludeFontPadding(false);
        bandTime.setMinWidth(timeWidth(c, bandTime));   // 6.24: the words beside it never move as the time runs
        band.addView(bandTime, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL);
        bandLabel = Ui.text(c, "", 13, 700, ink);
        // 6.31 (critique P1-6): two lines in the band's own ink at full strength
        bandNums = Ui.text(c, "", 12.5f, 500, ink);
        bandNums.setFontFeatureSettings("tnum");
        for (TextView t : new TextView[]{bandLabel, bandNums}) {
            t.setMaxLines(1);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (android.os.Build.VERSION.SDK_INT >= 26) {   // a long line gets smaller before it is cut
                t.setAutoSizeTextTypeUniformWithConfiguration(10, (int) t.getTextSize() / Math.max(1, (int) c.getResources()
                        .getDisplayMetrics().scaledDensity), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            // 6.24 (owner: "when playing fast forward the viewfinder shakes"): each line keeps one height, so the band, and
            // the picture under it, never change size as the words do
            right.addView(t, new LinearLayout.LayoutParams(-1, t.getLineHeight() + Ui.dp(c, 1)));
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1f);
        rl.setMarginStart(Ui.dp(c, 14));
        band.addView(right, rl);
        column.addView(band, new LinearLayout.LayoutParams(-1, -2));

        column.addView(sceneBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        view.setHeadroom(0);

        panel.setBackgroundColor(CASE);
        int s12 = Ui.dp(c, 12);
        // 3.14.1 (owner saw no buildings and no reason): what the buildings are doing, in one quiet line
        houseRead = Ui.text(c, "", 12, 400, MUTED);
        houseRead.setVisibility(GONE);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.leftMargin = Ui.dp(c, 16);
        hl.rightMargin = Ui.dp(c, 16);   // it ran to the screen edge (3.23, B-20)
        hl.topMargin = Ui.dp(c, 4);
        panel.addView(houseRead, hl);
        // The tuning scale on its card.
        FrameLayout card = new FrameLayout(c);
        card.setBackground(Ui.shape(c, CARD, 0, 10, false));
        card.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), 0);
        card.addView(ruler, new LayoutParams(-1, -2));
        rulerCard = card;
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.leftMargin = cl.rightMargin = s12;
        panel.addView(card, cl);
        // The lens: − 35 mm + (6.44: under More choices; a pinch on the picture does the same).
        // 6.31 put it as a pill over the picture's lower left corner; 6.32 (owner: "the focal length location is not
        // good": it covered the frame's corner and the subject's label): a slim row of its own, centred, right under the
        // picture, on the case and not on the scene
        // 6.54 (owner): a small key in the row of the lined-up times; a tap lists the lengths, a pinch still zooms
        lensLabel = jumpKey(c, "", "Lens");
        lensLabel.setSingleLine(true);
        lensLabel.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
        lensLabel.setOnClickListener(v -> pickLens());
        lensBar = lensLabel;
        panel.addView(calibrate, pad(8));
        panel.addView(hint, pad(6));
        panel.addView(keys, pad(4));
        column.addView(panel, new LinearLayout.LayoutParams(-1, -2));
    }

    /**
     * Camera (3.16): laid out like the phone's own camera. The picture fills the screen; the time and where the body is
     * sit over the sky; the lens scale, the time and the keys over the land, with the one orange Lined up key in the
     * shutter's place.
     */
    private void buildCamera(Context c, LinearLayout keys) {
        addView(sceneBox, new LayoutParams(-1, -1));
        view.setHeadroom(0);
        topBlock = new LinearLayout(c);
        topBlock.setOrientation(LinearLayout.VERTICAL);
        topBlock.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xA60D1420, 0x660D1420, 0x000D1420}));
        topBlock.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        // 3.19.6 (owner: "too much space, make it much smaller"): the time and "Lined up" share a row, the rest is small
        headline = Ui.text(c, "", 34, 300, 0xFFF7F4EE);
        Ui.figures(c, headline, 400);
        headline.setLetterSpacing(-0.02f);
        headline.setFontFeatureSettings("tnum");
        headline.setIncludeFontPadding(false);
        headline.setMinWidth(timeWidth(c, headline));   // 6.24: the words beside it never move as the time runs
        headline.setShadowLayer(Ui.dp(c, 6), 0, Ui.dp(c, 1), 0x66000000);
        status = Ui.text(c, "", 13, 600, body);
        status.setClickable(true);                     // the jump to the moment the body is on the line (was the shutter's)
        status.setContentDescription(line.moon ? "Moon lined up" : "Sun lined up");
        status.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 6));
        status.setOnClickListener(v -> { long t2 = homeHit(); if (t2 > 0) { unlook(); jump(t2); } });
        read = Ui.text(c, "", 12, 400, 0xFFD3D7DE);
        read.setFontFeatureSettings("tnum");
        for (TextView t : new TextView[]{headline, status, read}) t.setShadowLayer(Ui.dp(c, 4), 0, Ui.dp(c, 1), 0x80000000);
        for (TextView t : new TextView[]{status, read}) steady(t);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(Ui.dp(c, 20), 0, Ui.dp(c, 20), Ui.dp(c, 8));
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(headline);
        words.addView(head);
        // 6.32 (the owner's "Camera layout" after 6.31's critique fixes): how far from lined up has a line of its own under
        // the time; squeezed between the time and the two keys it was cut ("62 min a…")
        status.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 2));
        status.setMinHeight(Ui.dp(c, 32));
        status.setGravity(Gravity.CENTER_VERTICAL);
        words.addView(status, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.dp(c, 1);
        words.addView(read, rl);
        houseRead = Ui.text(c, "", 12, 400, 0xFFB9BDC4);       // what the buildings are doing (3.14.1)
        houseRead.setShadowLayer(Ui.dp(c, 4), 0, Ui.dp(c, 1), 0x80000000);
        houseRead.setVisibility(GONE);
        words.addView(houseRead, new LinearLayout.LayoutParams(-2, -2));
        topBlock.addView(words, new LinearLayout.LayoutParams(-1, -2));
        addView(topBlock, new LayoutParams(-1, -2, Gravity.TOP));

        panel.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xB3000000, 0xEB000000, 0xF5000000}));
        lensScale = new LensScale(c);
        lensBar = lensScale;
        panel.addView(lensScale, pad(0));
        LinearLayout.LayoutParams ru = new LinearLayout.LayoutParams(-1, -2);
        ru.topMargin = Ui.dp(c, 6);
        panel.addView(ruler, ru);
        panel.addView(calibrate, pad(4));
        panel.addView(hint, pad(6));
        panel.addView(keys, pad(4));
        addView(panel, new LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    /** Camera: the one coloured key, the Lined up key, with its name under it. */
    private View linedKey(Context c) {
        linedCol = new LinearLayout(c);
        linedCol.setOrientation(LinearLayout.VERTICAL);
        linedCol.setGravity(Gravity.CENTER_HORIZONTAL);
        linedKey = new LinedKey(c);
        linedCol.addView(linedKey, new LinearLayout.LayoutParams(Ui.dp(c, 68), Ui.dp(c, 68)));
        TextView t = Ui.text(c, "Take the shot", 11, 600, body);
        t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.dp(c, 3);
        linedCol.addView(t, tl);
        linedCol.setClickable(true);
        // 3.19.6 (owner): the shutter takes the shot (Save moved here); the coloured disc still shows it is lined up
        linedCol.setContentDescription("Save this shot");
        linedCol.setOnClickListener(v -> host.saveShot(cursorMs));
        return linedCol;
    }

    /** A key with its name under it: an icon alone is a riddle the first time. */
    private Ui.IconButton key(LinearLayout parent, Ui.Icon icon, String label, String description) {
        Context c = getContext();
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.IconButton b = new Ui.IconButton(c, p, icon, description).onScene().size(44);
        b.bare();
        b.tint(layout == Ui.VF_BAND ? TEXT : 0xFFF5F2EC);
        col.addView(b);
        TextView t = Ui.text(c, label, 11, 500, layout == Ui.VF_BAND ? SOFT : 0xFFE4E7EC);
        if (layout == Ui.VF_CAMERA) t.setShadowLayer(Ui.dp(c, 2), 0, Ui.dp(c, 1), 0xB3000000);
        t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        col.addView(t, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams l = "weighted".equals(parent.getTag()) ? new LinearLayout.LayoutParams(0, -2, 1f)
                : new LinearLayout.LayoutParams(Ui.dp(c, 64), -2);
        parent.addView(col, l);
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

    // ---- landscape (5.1) ----

    private android.widget.ScrollView side;
    private LinearLayout sideCol;
    /** The side column (wide): the words and scales scroll, the keys stay at its foot, always in reach. */
    private LinearLayout sideBox;
    /**
     * 6.34 (tablet and landscape audit: on a phone on its side the time scale was a sliver under the keys, and the Camera
     * layout's lens scale and time were not on the screen at all): in a short side column they go under the picture, in
     * the picture's own part of the screen, where a horizontal scale has the room it needs.
     */
    private LinearLayout leftPane, footBox;
    private View rulerCard;
    private boolean footed;
    private LinearLayout keysRow;
    private boolean wide;

    /** The column of controls beside the picture, on a wide screen. */
    private int sideW() {
        Context c = getContext();
        int w = getWidth() > 0 ? getWidth() : c.getResources().getDisplayMetrics().widthPixels;
        return Math.max(Math.min(Ui.dp(c, 340), w / 2), Math.min(Ui.dp(c, 420), Math.round(w * 0.42f)));
    }

    /** 6.34: the picture over a strip that holds the scales (a short side column), in the picture's part of the screen. */
    private View foot(Context c, int color, View... under) {
        if (leftPane == null) {
            leftPane = new LinearLayout(c);
            leftPane.setOrientation(LinearLayout.VERTICAL);
            footBox = new LinearLayout(c);
            footBox.setOrientation(LinearLayout.VERTICAL);
        }
        detach(leftPane);
        leftPane.removeAllViews();
        footBox.removeAllViews();
        detach(sceneBox);
        leftPane.addView(sceneBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        footBox.setBackgroundColor(color);
        footBox.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), insetBottom + Ui.dp(c, 4));
        for (View v : under) {
            if (v == null) continue;
            detach(v);
            footBox.addView(v, new LinearLayout.LayoutParams(-1, -2));
        }
        leftPane.addView(footBox, new LinearLayout.LayoutParams(-1, -2));
        return leftPane;
    }

    /** 6.34: the scales back in the panel, where they were built (before the compass's setting). */
    private void unfoot() {
        if (leftPane == null) return;
        detach(leftPane);
        leftPane.removeAllViews();
        footBox.removeAllViews();
        View[] back = layout == Ui.VF_BAND ? new View[]{rulerCard} : new View[]{lensScale, ruler};
        for (View v : back) {
            if (v == null || v.getParent() == panel) continue;
            detach(v);
            int at = panel.indexOfChild(calibrate);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (v == rulerCard) lp.leftMargin = lp.rightMargin = Ui.dp(getContext(), 12);
            else if (v == ruler) lp.topMargin = Ui.dp(getContext(), 6);
            panel.addView(v, at < 0 ? panel.getChildCount() : at, lp);
        }
    }

    private static void detach(View v) {
        if (v != null && v.getParent() != null) ((android.view.ViewGroup) v.getParent()).removeView(v);
    }

    /**
     * Upright: the picture with the words and keys over and under it. Wide (5.1): the picture on the left, its whole
     * height, and every word and key in a column on the right (scrolling when the screen is short), as a camera held on
     * its side keeps its controls at one end.
     */
    /** Shorter than this, upright (a split screen), the controls under the picture scroll (5.1.2). */
    static final int SHORT_DP = 560;
    /** 5.1.5: a side column at least this tall keeps its keys under the lens, not at its foot. */
    static final int TALL_SIDE_DP = 640;
    /** 6.40: the rows under the picture, 48 dp tall; 44 in the short column beside it, or the last one was cut. */
    private final List<View> rows = new ArrayList<>();
    private boolean shortWin, keysFollowing;
    private android.widget.ScrollView panelScroll;

    private void arrange() {
        Context c = getContext();
        wide = Ui.sideways(c);
        shortWin = !wide && Ui.windowDp(c)[1] < SHORT_DP;
        int sw = sideW();
        sideCol.removeAllViews();
        // (wide below is Ui.sideways since 5.1.2)
        detach(sideBox);
        detach(keysRow);
        // 5.1.5 (critique: a tablet's column had ~600 dp of nothing between the lens and the keys at its foot): in a
        // tall window the keys follow the lens; only a short one (a phone on its side) pins them to the foot
        boolean keysFollow = wide && Ui.windowDp(c)[1] >= TALL_SIDE_DP;
        keysFollowing = keysFollow;
        unfit();
        footed = wide && !keysFollow;
        unfoot();
        for (View r : rows) if (r.getLayoutParams() != null) r.getLayoutParams().height = Ui.dp(c, footed ? 44 : 48);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2);
        kl.topMargin = Ui.dp(c, keysFollow ? 16 : 4);
        kl.bottomMargin = insetBottom + Ui.dp(c, 6);
        if (wide) {
            if (!keysFollow) sideBox.addView(keysRow, kl);
        } else {
            panel.addView(keysRow, pad(layout == Ui.VF_BAND ? 8 : 4));
        }
        fitBox = layout == Ui.VF_BAND && !wide && !shortWin && Ui.wide(c);
        if (layout == Ui.VF_BAND) {
            for (View v : new View[]{topBar, band, sceneBox, panel}) detach(v);
            if (panelScroll != null) detach(panelScroll);
            column.removeAllViews();
            if (wide) {
                column.setOrientation(LinearLayout.HORIZONTAL);
                if (footed) column.addView(foot(c, CASE, rulerCard), new LinearLayout.LayoutParams(0, -1, 1f));
                else column.addView(sceneBox, new LinearLayout.LayoutParams(0, -1, 1f));
                sideCol.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
                sideCol.addView(band, new LinearLayout.LayoutParams(-1, -2));
                bandLines(c, true);
                sideCol.addView(panel, new LinearLayout.LayoutParams(-1, -2));
                sideBox.setBackgroundColor(CASE);
                column.addView(sideBox, new LinearLayout.LayoutParams(sw, -1));
            } else {
                column.setOrientation(LinearLayout.VERTICAL);
                column.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
                column.addView(band, new LinearLayout.LayoutParams(-1, -2));
                bandLines(c, false);
                column.addView(sceneBox, new LinearLayout.LayoutParams(-1, 0, 1f));
                if (shortWin) {
                    // 5.1.2: a short window (a split screen): the picture keeps its share, the controls under it scroll
                    if (panelScroll == null) {
                        panelScroll = new android.widget.ScrollView(c);
                        panelScroll.setFillViewport(true);
                        panelScroll.setVerticalScrollBarEnabled(false);
                    }
                    panelScroll.addView(panel, new LayoutParams(-1, -2));
                    column.addView(panelScroll, new LinearLayout.LayoutParams(-1, 0, 0.8f));
                } else {
                    column.addView(panel, new LinearLayout.LayoutParams(-1, -2));
                }
            }
        } else {
            for (View v : new View[]{sceneBox, topBlock, panel}) detach(v);
            if (wide) {
                LayoutParams sl = new LayoutParams(-1, -1);
                sl.rightMargin = sw;
                addView(footed ? foot(c, 0xFF05070D, lensScale, ruler) : sceneBox, 0, sl);
                topBlock.setBackground(null);
                panel.setBackground(null);
                sideCol.addView(topBlock, new LinearLayout.LayoutParams(-1, -2));
                sideCol.addView(panel, new LinearLayout.LayoutParams(-1, -2));
                sideBox.setBackgroundColor(0xFF05070D);
                addView(sideBox, new LayoutParams(sw, -1, Gravity.END));
            } else {
                addView(sceneBox, 0, new LayoutParams(-1, -1));
                topBlock.setBackground(new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xA60D1420, 0x660D1420, 0x000D1420}));
                panel.setBackground(new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0x00000000, 0xB3000000, 0xEB000000, 0xF5000000}));
                addView(topBlock, new LayoutParams(-1, -2, Gravity.TOP));
                addView(panel, new LayoutParams(-1, -2, Gravity.BOTTOM));
            }
        }
        if (keysFollow) sideCol.addView(keysRow, kl);
    }

    /**
     * The phone turned (5.1): the screen is laid out again, and the picture turns with it (the phone is the camera:
     * on its side it takes a landscape picture). Walking and the compass's setting close first; the time stays.
     */
    void relayout() {
        boolean nowWide = Ui.sideways(getContext()), nowPortrait = !Ui.landscape(getContext());
        boolean nowShort = !nowWide && Ui.windowDp(getContext())[1] < SHORT_DP;
        boolean nowFollow = nowWide && Ui.windowDp(getContext())[1] >= TALL_SIDE_DP;
        if (nowWide == wide && nowPortrait == winPortrait && nowShort == shortWin && nowFollow == keysFollowing) return;   // 5.1.2: resized within its shape
        closeWalk();
        closeCalibrate();
        if (nowWide != wide || nowShort != shortWin || nowFollow != keysFollowing) arrange();
        if (nowPortrait != winPortrait) portrait = nowPortrait;
        winPortrait = nowPortrait;
        manualPitch = Double.NaN;
        applyInsets();
        update();
    }

    private void applyInsets() {
        Context c = getContext();
        topBar.setPadding(Ui.dp(c, 4), insetTop + Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 6));
        if (layout == Ui.VF_BAND) {
            panel.setPadding(0, 0, 0, insetBottom + Ui.dp(c, 6));
        } else {
            panel.setPadding(0, Ui.dp(c, wide ? 8 : 36), 0, insetBottom + Ui.dp(c, 8));
        }
        place();
    }

    /** 6.35: an upright tablet's Answer band: the picture's part is fitted to its frame (see {@link #fitPicture}). */
    private boolean fitBox;

    /**
     * 6.35 (audit P2: on an upright tablet the landscape frame sat in a part of the screen half again as tall, between
     * two dark bands): the picture's part is as tall as its frame and a little of the scene round it (12% above and
     * below); the room left parts the lens, the time's controls and the keys. A frame turned upright takes it back.
     */
    private void fitPicture() {
        if (!fitBox || sceneBox.getHeight() == 0 || panel.getChildCount() < 2) return;
        int fw = sceneBox.getWidth() - Ui.dp(getContext(), 24);
        float fh = portrait ? fw * 1.5f : fw / 1.5f;
        int need = Math.round(fh * 1.24f);
        int now = Math.max(0, fitExtra + sceneBox.getHeight() - need);
        if (Math.abs(now - fitExtra) < 2) return;
        // the room goes in two places, so the controls read as groups: the lens with the picture, then the time (the
        // day, the lined-up keys, the scale) together, then the keys at the foot
        java.util.List<View> gaps = new java.util.ArrayList<>();
        for (int i = 1; i < panel.getChildCount(); i++) {
            View v = panel.getChildAt(i);
            if (v.getVisibility() == VISIBLE && v.getLayoutParams() instanceof MarginLayoutParams) { gaps.add(v); break; }
        }
        if (keysRow.getParent() == panel && keysRow.getLayoutParams() instanceof MarginLayoutParams && !gaps.contains(keysRow))
            gaps.add(keysRow);
        if (gaps.isEmpty()) return;
        int per = now / gaps.size();
        unfit();
        for (View v : gaps) {
            MarginLayoutParams lp = (MarginLayoutParams) v.getLayoutParams();
            fitBase.put(v, lp.topMargin);
            lp.topMargin += per;
            v.setLayoutParams(lp);
        }
        fitExtra = per * gaps.size();
    }

    private int fitExtra;
    private final java.util.Map<View, Integer> fitBase = new java.util.HashMap<>();

    /** 6.35: the controls' own gaps back (before the room is shared out again, or the screen laid out another way). */
    private void unfit() {
        for (java.util.Map.Entry<View, Integer> e : fitBase.entrySet()) {
            if (!(e.getKey().getLayoutParams() instanceof MarginLayoutParams)) continue;
            MarginLayoutParams lp = (MarginLayoutParams) e.getKey().getLayoutParams();
            lp.topMargin = e.getValue();
            e.getKey().setLayoutParams(lp);
        }
        fitBase.clear();
        fitExtra = 0;
    }

    /** 6.35: whether the band's numbers take two lines (beside the picture, where the band is a column wide). */
    private boolean bandTwo;

    /**
     * 6.35 (audit P2: on a phone on its side the band's second line was cut, "distanc…"): in the side column the
     * numbers take two lines, the light and the height, then the way and the distance; the band keeps one height.
     */
    private void bandLines(Context c, boolean two) {
        if (bandNums == null || bandTwo == two) return;
        bandTwo = two;
        bandNums.setMaxLines(two ? 2 : 1);
        // the band keeps its height: the line it gains comes out of its padding (the keys under it kept their room)
        if (band != null) band.setPadding(band.getPaddingLeft(), Ui.dp(c, two ? 1 : 6), band.getPaddingRight(), Ui.dp(c, two ? 1 : 6));
        android.view.ViewGroup.LayoutParams lp = bandNums.getLayoutParams();
        if (lp != null) {
            lp.height = bandNums.getLineHeight() * (two ? 2 : 1) + Ui.dp(c, 1);
            bandNums.setLayoutParams(lp);
        }
    }

    /** Where the picture may sit: the Answer band gives it its own part; the Camera keeps it clear of the words. */
    private void place() {
        if (walkPanel != null) return;               // walking: the map and the stick hold the lower part
        if (wide) {                                  // 5.1: the picture has its own part of the screen, its whole height
            view.setInsets(insetTop, footed ? 0 : insetBottom);   // 6.34: the strip under it keeps the navigation bar's room
            if (footBox != null) footBox.setPadding(footBox.getPaddingLeft(), footBox.getPaddingTop(), footBox.getPaddingRight(),
                    insetBottom + Ui.dp(getContext(), 4));
            return;
        }
        if (layout == Ui.VF_BAND) {
            view.setInsets(0, -Ui.dp(getContext(), 12));
        } else {
            int top = topBlock == null ? 0 : topBlock.getHeight() - Ui.dp(getContext(), 20);
            view.setInsets(Math.max(0, top), Math.max(0, panel.getHeight() - Ui.dp(getContext(), 30)));
        }
    }

    long time() { return cursorMs; }

    private boolean linedUp;

    /** Whether the time on screen is a lined-up moment. */
    boolean linedUp() { return linedUp; }

    /** The next time each body is on the line became known (the search runs in the background). */
    void setNext(long sunNext, long moonNext) {
        line.sunNext = sunNext;
        line.moonNext = moonNext;
        update();
    }

    private long homeMs = -1;
    private String homeOf;

    private String whose() { return focusMoon() + "," + line.youLat + "," + line.youLon + "," + line.subLat + "," + line.subLon; }

    /**
     * 6.44: where "Lined up" goes back to: the lined-up moment you came from (this body, this spot), else the nearest. A blind
     * run let the time play into the next day, pressed it, and saved tomorrow's shot for today's.
     */
    private long homeHit() { return homeMs > 0 && whose().equals(homeOf) ? homeMs : nearestHit(); }

    /** The lined-up moment nearest the time shown (two days either side), or the next one; -1 if none. */
    private long nearestHit() {
        long best = -1, bestD = Long.MAX_VALUE;
        List<Long> all = new ArrayList<>(hits);
        long next = focusMoon() ? line.moonNext : line.sunNext;
        if (next > 0) all.add(next);
        for (long t : all) {
            long d = Math.abs(t - cursorMs);
            if (d < bestD) { best = t; bestD = d; }
        }
        return best;
    }

    /** "7 min", "2 h", "3 days": how far one moment is from another. */
    private static String apart(long d) {
        long min = Math.abs(d) / 60000;
        if (min < 90) return Math.max(1, min) + " min";
        if (min < 36 * 60) return Math.round(min / 60.0) + " h";
        return Math.round(min / 1440.0) + " days";
    }

    /** "9 h before lined up"; a look at the other body names it (6.45: "4 h before lined up" on a look at the moon: of what?). */
    private String fromLinedUp(long hit) {
        String far = apart(hit - cursorMs);
        if (focusMoon() == line.moon) return far + (hit > cursorMs ? " before lined up" : " after lined up");
        String who = focusMoon() ? "Moon " : "Sun ";
        return hit > cursorMs ? who + "lines up in " + far : who + "lined up " + far + " ago";
    }

    /** A height in degrees, to a tenth when low (where a tenth is what you see). */
    private static String up(double alt) {
        if (alt < 0.5 && alt >= -1) return "on the horizon";
        if (alt < -1) return "below the horizon";
        return (alt < 10 ? String.format(Locale.getDefault(), "%.1f", alt) : String.valueOf(Math.round(alt))) + "°\u00A0up";
    }

    /** Double tap: aimed at the subject again, centred, at the usual tilt (the framing goes). */
    void aimAgain() {
        stopTurn();
        framed = null;
        manualPitch = Double.NaN;
        aimBody = Double.NaN;
        line.panDeg = 0;
        line.pitch = Double.NaN;
        if (live) setLive(false);
        update();
    }

    /** The framing now (for saving the shot). */
    double panDeg() { return framed != null ? framed[0] : line.panDeg; }

    double framePitch() {                                    // 6.5: the tilt as framed
        double by = framed != null ? framed[1] : manualPitch;
        return !Double.isNaN(by) ? by : line.pitch;
    }

    // ---- 6.45: looking at the sun or the moon ----

    /** The shot's own framing {turn, tilt by hand}, kept while the picture is turned to a body out of it; else null. */
    private double[] framed;
    /** 6.53: with both bodies shown, the one last put in the picture by its key: the words and Remind me are about it. */
    private Boolean aimed;
    private android.animation.ValueAnimator turning;

    private void stopTurn() {
        if (turning != null) turning.cancel();
        turning = null;
    }

    /** The picture's turn and tilt go to these; a tilt of NaN is the usual one. */
    private void turnTo(double pan, double pitch) {
        stopTurn();
        double from = line.panDeg, by = FrameMath.diff(pan, from), tilt0 = view.pitch();
        if (!Reveal.motion(getContext()) || !isShown() || Math.abs(by) < 0.5) {
            line.panDeg = pan;
            manualPitch = pitch;
            update();
            return;
        }
        turning = android.animation.ValueAnimator.ofFloat(0f, 1f);
        turning.setDuration(Math.round(300 + Math.min(180, Math.abs(by)) * 1.5));
        turning.setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f));
        turning.addUpdateListener(an -> {
            float t = (float) an.getAnimatedValue();
            line.panDeg = t >= 1 ? pan : Astro.norm360(from + by * t + 180) - 180;
            manualPitch = t >= 1 ? pitch : Double.isNaN(pitch) ? tilt0 : tilt0 + (pitch - tilt0) * t;
            update();
        });
        turning.start();
    }

    /** Back to the shot's own framing, if the picture was turned to a body. */
    private void unlook() {
        if (framed == null) return;
        double[] was = framed;
        framed = null;
        turnTo(was[0], was[1]);
    }

    /**
     * Shows the sun or the moon, and turns the picture to it when it is out of it. The shot's framing is kept: its own body, a
     * lined-up moment and Save bring it back. Below the horizon there is nothing to turn to: the bar says when it rises, with
     * a key that goes there.
     */
    /** 6.52 (owner, the Sun, Moon and "Sun and moon" keys circled: "what?"): the two keys at the foot are the only ones;
     *  each puts its body in the picture or takes it out, so both lit is both shown. The last one lit stays, and a press on
     *  it turns the picture to it. Putting one in turns the picture to it, as 6.45. */
    private void toggle(boolean moon) {
        int me = moon ? 1 : 0, other = moon ? 0 : 1;
        if (showing == -1) {                          // both shown: this one goes
            show(other);
            if (framed != null) unlook();
        } else if (showing == other) {                // the other alone: this one joins it
            show(-1);
            look(moon);
        } else look(moon);                            // this one alone: turn to it
    }

    private void look(boolean moon) {
        boolean own = !line.free && moon == line.moon;
        if (showing != -1 && showing != (moon ? 1 : 0)) show(moon ? 1 : 0);   // with both shown, both stay
        if (showing == -1 && !line.free && focusMoon() != moon) {
            aimed = moon;                                    // both shown: Remind me and the words are the moon's while it is looked at (6.46)
            paintBody();
        }
        if (own && framed != null) { unlook(); return; }
        if (live) return;                                    // the phone is the camera: the picture's chip says which way
        double[] at = moon ? Astro.moon(cursorMs, line.youLat, line.youLon) : Astro.sun(cursorMs, line.youLat, line.youLon);
        if (at[1] < -1) { sayDown(moon); return; }
        double az = subjectAz() + line.panDeg, halfH = FrameMath.fovH(focal, portrait) / 2, halfV = FrameMath.fovV(focal, portrait) / 2;
        if (Math.abs(FrameMath.diff(at[0], az)) < halfH * 0.85 && Math.abs(at[1] - view.pitch()) < halfV * 0.85) return;
        if (!line.free && framed == null) framed = new double[]{line.panDeg, manualPitch};
        turnTo(Astro.norm360(at[0] - subjectAz() + 180) - 180, FrameMath.aimPitch(halfV * 2, at[1]));
    }

    /** The body is under the horizon at the time on screen: when it comes up, and the way there. */
    void sayDown(boolean moon) {
        String name = moon ? "The moon" : "The sun";
        long up = risesAfter(moon, cursorMs);
        if (up < 0) { host.say(name + " is down for the next two days."); return; }
        double az = (moon ? Astro.moon(up, line.youLat, line.youLon) : Astro.sun(up, line.youLat, line.youLon))[0];
        boolean today = Fmt.midnight(up, line.tz) == Fmt.midnight(cursorMs, line.tz);
        host.say(name + " is down. It rises " + (today ? "" : "the next day ") + "at " + Fmt.time(getContext(), up, line.tz) + " in the "
                + Astro.compass(az) + ".", "Go there", () -> { play(0); jump(up); look(moon); });
    }

    /** 6.46: the picture as it is seen now, turned to the sun or the moon or not. */
    double lookPan() { return line.panDeg; }
    double lookPitch() { return view.pitch(); }

    /** When the body next comes half a degree over the horizon, within two days; -1 if it does not. */
    private long risesAfter(boolean moon, long from) {
        long step = 600000L;
        for (long t = from; t < from + 2 * 86400000L; t += step) {
            if (altAt(moon, t + step) < 0.5 || altAt(moon, t) >= 0.5) continue;
            long lo = t, hi = t + step;
            while (hi - lo > 20000) { long m = (lo + hi) / 2; if (altAt(moon, m) >= 0.5) hi = m; else lo = m; }
            return hi;
        }
        return -1;
    }

    private double altAt(boolean moon, long t) {
        return (moon ? Astro.moon(t, line.youLat, line.youLon) : Astro.sun(t, line.youLat, line.youLon))[1];
    }

    /** The usual tilt again (the lens, the height or the spot changed), not while the picture is turned to a body. */
    private void retilt() { if (framed == null) manualPitch = Double.NaN; }

    /** The time changed under a finger, on either scale. */
    private void scrubbed(long ms) {
        if (!ticking && playing != 0) play(0);   // 6.2: a hand on the scale stops the play
        cursorMs = ms;
        if (dayText != null) dayText.setText(Fmt.dayShort(getContext(), ms, line.tz));
        update();
        host.frameTime(ms);
    }

    /** The host found a new moment (You moved): show it. */
    void jumpTo(long ms) { jump(ms); }

    private void jump(long ms) {
        cursorMs = ms;
        if (dayText != null) dayText.setText(Fmt.dayShort(getContext(), ms, line.tz));
        update();
        host.frameTime(ms);
    }

    /** 6.22: the body the words, the band, the lined-up moments and Save are about: the one shown alone, else the shot's. */
    boolean focusMoon() { return showing == -1 ? aimed != null ? aimed : line.moon : showing == 1; }

    /** 6.22: the band, Save and the marks take the colour of the body shown, and its lined-up moments. */
    private void paintBody() {
        boolean fm = focusMoon();
        body = fm ? 0xFFAE9FFF : 0xFFF7A33A;
        final int[] to = {fm ? BAND_MOON : BAND_SUN, fm ? INK_MOON : INK_SUN, body};
        if (bodyFade != null) bodyFade.cancel();
        // 6.24 (owner: switching sun and moon "flicks like it is redrawing, I want smooth animation"): the band's and
        // Save's colours turn from the one body's to the other's
        if (painted == null || !Reveal.motion(getContext()) || !isShown()) {
            paintColours(to);
        } else {
            final int[] from = painted.clone();
            final android.animation.ArgbEvaluator ev = new android.animation.ArgbEvaluator();
            bodyFade = android.animation.ValueAnimator.ofFloat(0f, 1f);
            bodyFade.setDuration(320);
            bodyFade.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            bodyFade.addUpdateListener(an -> {
                float t = (float) an.getAnimatedValue();
                int[] now = new int[to.length];
                for (int i = 0; i < to.length; i++) now[i] = (int) ev.evaluate(t, from[i], to[i]);
                paintColours(now);
            });
            bodyFade.start();
        }
        if (band != null) band.setContentDescription(fm ? "Moon lined up" : "Sun lined up");
        marksCenter = Long.MIN_VALUE;            // the ruler's Lined up pins are the other body's now
        update();
    }

    private android.animation.ValueAnimator bodyFade;
    private boolean keptNow;                     // 6.43: the moment on screen is saved: Save is a state then, with no disc
    private int[] painted;                       // the band, its ink and the body's colour, as shown

    private void paintColours(int[] col) {
        painted = col.clone();
        if (band != null) {
            band.setBackgroundColor(col[0]);
            bandTime.setTextColor(col[1]);
            bandLabel.setTextColor(col[1]);
            bandNums.setTextColor(col[1]);
        }
        if (status != null) status.setTextColor(col[2]);
        if (saveKey != null && !keptNow) {
            android.graphics.drawable.Drawable bg = saveKey.getBackground();
            if (bg instanceof android.graphics.drawable.GradientDrawable) ((android.graphics.drawable.GradientDrawable) bg).setColor(col[0]);
            else saveKey.setBackground(Ui.shape(getContext(), col[0], 0, 99, false));
            saveKey.tint(col[1]);
        }
    }

    /**
     * 6.22 (owner: "I need a button to jump to line up moments one after another"): the next (or the last) moment the body
     * shown is lined up and above the horizon, looked for a month at a time up to a year away, then shown.
     */
    private void seekLined(boolean forward) {
        if (line.free) { host.say("Nothing lines up here: this view has no subject."); return; }
        if (seeking) return;
        seeking = true;
        final boolean fm = focusMoon();
        final double lat = line.youLat, lon = line.youLon, az = lineAz();
        final long from = cursorMs;
        new Thread(() -> {
            long found = -1;
            long month = 30 * 86400000L;
            for (int i = 0; i < 13 && found < 0; i++) {
                long a = forward ? from + 120000L + i * month : from - 120000L - (i + 1) * month;
                long b = a + month;
                List<Astro.Hit> hs = Astro.hitsBetween(fm, lat, lon, az, a, b);
                if (forward) { for (Astro.Hit h : hs) if (h.timeMs > from + 60000L) { found = h.timeMs; break; } }
                else for (int k = hs.size() - 1; k >= 0; k--) if (hs.get(k).timeMs < from - 60000L) { found = hs.get(k).timeMs; break; }
            }
            final long t = found;
            post(() -> {
                seeking = false;
                if (t > 0) { unlook(); jump(t); }
                else host.say("The " + (fm ? "moon" : "sun") + " does not line up here " + (forward ? "in the coming year." : "in the year before."));
            });
        }, "seek-lined").start();
    }

    // ---- 6.59: the year at once ----

    private Ui.IconButton yearKey;
    private boolean yearOn, yearWorking;
    private double yearLat = Double.NaN, yearLon = Double.NaN, yearAz = Double.NaN;

    private void toggleYear() {
        yearOn = !yearOn;
        paintYearKey();
        if (!yearOn) { view.setYear(false, null, null, null); return; }
        yearLat = Double.NaN;
        view.setYear(true, null, null, null);
        refreshYear();
    }

    private void paintYearKey() {
        if (yearKey == null) return;
        int ink = layout == Ui.VF_BAND ? TEXT : 0xFFF5F2EC;
        yearKey.tint(yearOn ? p.accent : ink);
        yearKey.setBackground(yearOn ? Ui.shape(getContext(), 0x26FFFFFF, 0, 10, false) : null);
        ((TextView) ((LinearLayout) yearKey.getParent()).getChildAt(1)).setTextColor(yearOn ? p.accent : layout == Ui.VF_BAND ? SOFT : 0xFFE4E7EC);
        yearKey.setContentDescription(yearOn ? "Year: on. Tap to hide it" : "Year: every time it lines up this year, and the paths through the year");
    }

    /** Works the year out again when you (or the line) moved since: the paths and the lined-up moments, off the main thread. */
    private void refreshYear() {
        if (!yearOn || yearWorking) return;
        final double lat = line.youLat, lon = line.youLon, az = line.free ? Double.NaN : lineAz();
        if (lat == yearLat && lon == yearLon && (line.free || Math.abs(FrameMath.diff(az, yearAz)) < 0.05)) return;
        yearWorking = true;
        if (Double.isNaN(yearLat)) host.say(line.free ? "Drawing the year's paths…" : "Finding every time it lines up this year…");
        final TimeZone tz = line.tz;
        final long from = Fmt.midnight(System.currentTimeMillis(), tz == null ? TimeZone.getDefault() : tz);
        final Context c = getContext();
        new Thread(() -> {
            List<FrameView.DayPath> sun = yearPaths(false, lat, lon, from, 7), moon = yearPaths(true, lat, lon, from, 2);
            List<FrameView.YearHit> hits = new ArrayList<>();
            int nSun = 0, nMoon = 0;
            double[] lo = {99, 99}, hi = {-99, -99};
            if (!line.free) {
                long end = from + 366 * 86400000L;
                for (int m = 0; m < 2; m++) {
                    boolean moonB = m == 1;
                    for (Astro.Hit h : Astro.searchAll(moonB, lat, lon, az, from, end)) {
                        if (moonB && h.lit < 0.02) continue;              // a moon nobody can see
                        double[] q = moonB ? Astro.moon(h.timeMs, lat, lon) : Astro.sun(h.timeMs, lat, lon);
                        hits.add(new FrameView.YearHit(h.timeMs, q[0], q[1], moonB, Fmt.shortDate(c, h.timeMs, tz)));
                        if (moonB) nMoon++; else nSun++;
                        lo[m] = Math.min(lo[m], q[1]); hi[m] = Math.max(hi[m], q[1]);
                    }
                }
            }
            final int ns = nSun, nm = nMoon;
            post(() -> {
                yearWorking = false;
                if (!yearOn) return;
                boolean first = Double.isNaN(yearLat);
                yearLat = lat; yearLon = lon; yearAz = az;
                view.setYear(true, sun, moon, hits);
                if (first) host.say(yearWords(ns, nm, lo, hi));
                refreshYear();                                          // you walked meanwhile
            });
        }, "year").start();
    }

    private String yearWords(int sun, int moon, double[] lo, double[] hi) {
        if (line.free) return "Faint lines: the sun's path every week of the year, the moon's every other day.";
        boolean s = showing != 1, m = showing != 0;
        String says = s && m ? "The sun lines up " + times(sun) + " this year, the moon " + times(moon) + "."
                : m ? "The moon lines up " + times(moon) + span(moon, lo[1], hi[1]) + " this year."
                : "The sun lines up " + times(sun) + span(sun, lo[0], hi[0]) + " this year.";
        if ((s ? sun : 0) + (m ? moon : 0) == 0) says = (s && m ? "Neither the sun nor the moon lines up" : m ? "The moon never lines up" : "The sun never lines up")
                + " here this year: the faint paths show how near they come.";
        else says += " Tap a dot to go there.";
        return says;
    }

    private static String span(int n, double lo, double hi) {
        if (n == 0) return "";
        long a = Math.round(Math.max(0, lo)), b = Math.round(Math.max(0, hi));
        return a == b ? ", " + a + "°\u00A0up" : ", " + a + "° to " + b + "°\u00A0up";
    }

    private static String times(int n) { return n == 0 ? "never" : n == 1 ? "once" : n + " times"; }

    /** The body's path on every {@code every}-th day of the coming year, every 15 minutes. */
    private static List<FrameView.DayPath> yearPaths(boolean moon, double lat, double lon, long from, int every) {
        List<FrameView.DayPath> out = new ArrayList<>();
        int n = 97;
        for (int d = 0; d < 366; d += every) {
            double[] az = new double[n], alt = new double[n];
            boolean up = false;
            for (int i = 0; i < n; i++) {
                long t = from + d * 86400000L + i * 900000L;
                double[] q = moon ? Astro.moon(t, lat, lon) : Astro.sun(t, lat, lon);
                az[i] = q[0]; alt[i] = q[1];
                if (q[1] > -1) up = true;
            }
            if (up) out.add(new FrameView.DayPath(az, alt));
        }
        return out;
    }

    /** 6.22: the nearest lined-up moment of the body shown, or -1 (Save offers it instead of a wrong moment). */
    long nearestLinedUp() { return homeHit(); }

    private void stepLens(int dir) {
        setFocal(FrameMath.stepFocal(focal, dir));
    }

    private void setFocal(double f) {
        focal = f;
        retilt();
        host.frameLens(focal, portrait);
        update();
    }

    private double subjectAz() {
        return Astro.bearing(line.youLat, line.youLon, line.subLat, line.subLon);
    }

    private double lineAz() {
        return line.mode == 0 ? Astro.norm360(subjectAz() + line.offsetDeg) : Astro.norm360(subjectAz() + 180);
    }

    private double[] bodyAt(long ms) {
        return line.moon ? Astro.moon(ms, line.youLat, line.youLon) : Astro.sun(ms, line.youLat, line.youLon);
    }

    /** Works out the scene for the chosen time and puts the words over and under it. */
    private void update() {
        if (yearOn) refreshYear();
        Context c = getContext();
        double lat = line.youLat, lon = line.youLon;
        double[] s = Astro.sun(cursorMs, lat, lon), m = Astro.moon(cursorMs, lat, lon);
        double lit = Astro.moonLit(cursorMs);
        double fovV = FrameMath.fovV(focal, portrait);

        // Aim: the phone's own direction when live, else along the line, tilted to show the body that is up.
        double az, pitch;
        if (live && !Double.isNaN(liveAz)) {
            az = liveAz;
            pitch = livePitch;
        } else {
            az = subjectAz() + line.panDeg;                 // framed in Build the shot: the same picture (3.3)
            double b = line.mode == 0 ? (line.moon ? m[1] : s[1]) : -1;   // the shot's body; behind you: nothing to aim at
            double top = FrameMath.topAngle(line.height, distance(), rise());
            if (Double.isNaN(aimBody)) aimBody = b;      // aimed once; a moving body is pointed to, not followed
            pitch = !Double.isNaN(manualPitch) ? manualPitch : !Double.isNaN(line.pitch) ? line.pitch
                    : FrameMath.aimPitch(fovV, Math.max(aimBody, top));
        }
        view.setLens(focal, portrait);
        view.setAim(az, pitch, live);
        shownAz = Astro.norm360(az);
        if (walkMap != null) {                 // 6.19: the small map turns with the way you look
            headUp();
            walkMap.invalidate();
            sayWhere();
        }
        view.setSubject(subjectAz(), distance(), line.height, line.kind, lineAz(), line.mode == 1, rise());
        view.setFree(line.free);
        if (line.extras != null) {
            double[][] ex = new double[line.extras.length][];
            for (int i = 0; i < ex.length; i++) {
                double[] e = line.extras[i];
                ex[i] = new double[]{Astro.bearing(line.youLat, line.youLon, e[0], e[1]),
                        Math.max(1, Astro.distance(line.youLat, line.youLon, e[0], e[1])), e[2], e[3], -FrameMath.EYE};
            }
            view.setExtras(ex, line.extraNames, line.hideSubject);
        }
        view.setBodies(s[0], s[1], m[0], m[1], lit, Astro.moonWaxing(cursorMs));
        houses();
        paths();
        marks();
        ruler.setTime(cursorMs);
        if (walkRuler != null) walkRuler.setTime(cursorMs);

        long now = System.currentTimeMillis(), hit = nearestHit();
        boolean at = hit > 0 && Math.abs(hit - cursorMs) < 60000;
        linedUp = at;
        if (at) {
            homeMs = hit;
            homeOf = whose();
        } else hit = homeHit();                           // "9 h after lined up" counts from where the key goes back to
        if (homeKey != null) {
            if (line.free) homeKey.setVisibility(Math.abs(now - cursorMs) > 90000 ? VISIBLE : INVISIBLE);
            else {
                homeNext = at || hit <= 0;
                homeKey.setText(homeNext ? "Next time ›" : "Lined up");
                homeKey.setContentDescription(homeNext ? "The next time it lines up from here" : "Back to the lined-up moment");
            }
        }
        sayMore();
        view.setBehindSaid(false);
        String light = Light.name(Light.of(s[1]));
        boolean fm = focusMoon();                 // 6.22: the words are about the body shown (the moon shown alone: the moon)
        double[] here = fm ? m : s;
        double back = Astro.bearing(line.subLat, line.subLon, line.youLat, line.youLon);
        // 3.19.7: "stand 99 m back" was not clear; 6.37 (Ali: "16° up · W · distance 169 m E" read as a contradiction):
        // the body's way is said "in the W", where you stand "you stand E of it"
        // 6.38 (Ali, 6.37: "25° up in the ESE · … you stand WNW of it", hard to picture): with the body beyond the subject you
        // stand the other way from it, which says nothing new; said only when the body is not the way you look
        // round 1 (Ali: the band's line cut at "Distance 1.0 k…"): behind you, the picture's chip says "Sun behind you"
        String stand = "Distance " + Fmt.distance(distance());
        if (line.free) {
            // Now (3.24): no line, so no moment to name; the band says the time on screen and the body then
            String litWords = fm ? " · " + Math.round(lit * 100) + "% lit" : "";
            if (layout == Ui.VF_BAND) {
                bandLabel.setText(Fmt.dayShort(c, cursorMs, line.tz) + (line.roam ? "" : ", where you are"));
                bandTime.setText(small(Fmt.time(c, cursorMs, line.tz)));
                bandNums.setText((fm ? litWords.substring(3) : light) + " · " + up(here[1]) + " · " + Math.round(here[0]) % 360 + "° " + Astro.compass(here[0]));
                sayLens();
            } else {
                headline.setText(small(Fmt.time(c, cursorMs, line.tz)));
                status.setText(light + litWords);
                read.setText(up(here[1]) + " · " + Math.round(here[0]) % 360 + "° " + Astro.compass(here[0]));
                linedKey.setAt(false);
                lensScale.invalidate();
            }
            hint.setVisibility(live ? VISIBLE : GONE);
            hint.setText("AR is on: turn and tilt the phone to look around.");
            return;
        }
        if (layout == Ui.VF_BAND) {
            // 6.6 (owner, with the band at 11:32 and the picture at 07:58: "Answer card having a different time is
            // confusing, better show current chosen time and that's it"): the band says the time on screen, its day,
            // light and the body then; the line under the picture says only how far that is from lined up (no clock
            // time). A tap on the band still goes to the lined-up moment.
            String litNow = fm ? " · " + Math.round(lit * 100) + "% lit" : "";
            // 6.43 (a blind run: "Lined up" beside the chip "Sun behind you" read as a contradiction)
            boolean behind = Math.abs(FrameMath.diff(here[0], Astro.bearing(line.youLat, line.youLon, line.subLat, line.subLon))) > 120;
            view.setBehindSaid(at && behind);
            String rel = at ? (behind ? "Lined up behind you" : "Lined up") : hit < 0 ? "Not lined up these days"
                    : fromLinedUp(hit);
            String on = Fmt.dayShort(c, cursorMs, line.tz);
            // 6.45 (a blind run: "Moon lines up in 4 h · Tomorrow" at 11:59 PM tomorrow): the day is the picture's, so it comes first
            bandLabel.setText(!at && hit > 0 && fm != line.moon ? on + " · " + rel : rel + " · " + on);
            bandTime.setText(small(Fmt.time(c, cursorMs, line.tz)));
            // 6.43 (blind runs: "Golden hour" on a moon shot): the light's name is the sun's; the moon says how lit it is
            bandNums.setText((fm ? litNow.substring(3) : light) + " · " + up(here[1])      // 6.39: the way is on the compass in the picture; it cut the distance
                    + (fm != line.moon ? " in the " + Astro.compass(here[0])       // 6.44: a look at the other body: which way it is, not the shot's distance
                    : (bandTwo ? " in the " + Astro.compass(here[0]) + "\n" : " · ") + stand));
            sayLens();
        } else {
            headline.setText(small(Fmt.time(c, cursorMs, line.tz)));
            // 6.6.1 (owner: "do the same for the Camera layout"): no second clock time; how far from lined up only.
            // 6.40 (visual audit 6): at the moment the chip on the picture says it, so this line says the light; the day
            // is in the day row
            String lightNow = fm ? Math.round(lit * 100) + "% lit" : light;
            status.setText(at ? lightNow : (hit > 0 ? fromLinedUp(hit)
                    : "Not lined up these days") + " · " + lightNow);
            read.setText(up(here[1]) + " in the " + Astro.compass(here[0]) + " · " + stand);
            linedKey.setAt(at);
            lensScale.invalidate();
            lensScale.setContentDescription("Lens: " + Math.round(focal) + " mm. Tap a length.");
        }
        if (saveKey != null) {   // 6.42 (both blind runs: Save on a shot already saved "gave no visible result")
            boolean kept = keptNow = host.kept(cursorMs);
            ((TextView) ((LinearLayout) saveKey.getParent()).getChildAt(1)).setText(kept ? "Saved" : "Save");
            saveKey.setContentDescription(kept ? "Saved" : "Save this shot");
            // 6.43 (three blind runs: the lit Saved "looks like a key to press again"): kept, it is a state, not the main key
            int[] col = focusMoon() ? new int[]{BAND_MOON, INK_MOON} : new int[]{BAND_SUN, INK_SUN};
            saveKey.setBackground(kept ? null : Ui.shape(getContext(), col[0], 0, 99, false));
            saveKey.setIcon(kept ? Ui.Icon.SAVED_ON : Ui.Icon.SAVED);
            saveKey.tint(kept ? TEXT : col[1]);
        }
        hint.setVisibility(live ? VISIBLE : GONE);
        hint.setText("AR is on: turn the phone to look around. Double tap the picture to end it.");
    }

    /** The lens in one short line: its length, and the phone zoom like it. */
    private void sayLens() {
        android.text.SpannableString s = new android.text.SpannableString(Math.round(focal) + " mm · " + Spots.phoneZoom(focal));
        int dot = s.toString().indexOf(" · ");
        s.setSpan(new android.text.style.ForegroundColorSpan(SOFT), dot, s.length(), 0);
        lensLabel.setText(s);
        lensLabel.setContentDescription("Lens: " + Math.round(focal) + " mm, " + Spots.phoneZoom(focal) + " on a phone. Tap to change it");
    }

    /** What the \u22ef key holds (6.40: Turn and Help; 6.44: Remind me, Share and the subject's height too). */
    private void moreMenu() {
        List<String> names = new ArrayList<>(), under = new ArrayList<>();
        List<Ui.Icon> icons = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        if (!line.free) {
            boolean on = host.planned(cursorMs);
            names.add(on ? "Reminder set" : "Remind me");
            boolean fm = focusMoon();                 // 6.46: which body it is for, when the shot's other one is shown
            under.add(on ? "Tap to take it off" : fm == line.moon ? "30 minutes before; keeps the shot"
                    : "For the " + (fm ? "moon" : "sun") + " at " + Fmt.time(getContext(), cursorMs, line.tz));
            icons.add(on ? Ui.Icon.BELL_ON : Ui.Icon.BELL);
            runs.add(() -> host.planShoot(cursorMs, this::update));
            names.add("Share");
            under.add("To someone, or to your calendar");
            icons.add(Ui.Icon.SHARE);
            runs.add(this::shareMenu);
            names.add("Subject's height");
            under.add(line.height > 0 ? Fmt.height(line.height) + " tall" : "Not set");
            icons.add(Ui.Icon.HEIGHT);
            runs.add(this::askHeight);
        }
        names.add("Turn the camera");
        under.add(portrait ? "To a landscape picture" : "To an upright picture");
        icons.add(Ui.Icon.ROTATE);
        runs.add(this::turn);
        names.add("Help");
        under.add("How the viewfinder works");
        icons.add(Ui.Icon.HELP);
        runs.add(host::showFrameGuide);
        PickSheet.open((android.app.Activity) getContext(), p, "Viewfinder", names.toArray(new String[0]), under.toArray(new String[0]),
                null, icons.toArray(new Ui.Icon[0]), null, -1, i -> runs.get(i).run());
    }

    /** The camera turned on its side, or back upright. */
    private void turn() {
        portrait = !portrait;
        retilt();
        host.frameLens(focal, portrait);
        update();
        if (fitBox) sceneBox.post(this::fitPicture);
    }

    // ---- 6.44: More choices ----

    private final Ui.IconButton[] showKeys = new Ui.IconButton[2];

    /** ‹ Last time · the lens · Next time › (the lens only in the Answer band; with no subject, the lens alone). */
    private View timesRow(Context c) {
        boolean lens = layout == Ui.VF_BAND;
        if (line.free && !lens) return null;
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (!line.free) row.addView(lastTime(c), new LinearLayout.LayoutParams(0, Ui.dp(c, 40), 1f));
        else row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        if (lens) {
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, Ui.dp(c, 40));
            ll.leftMargin = ll.rightMargin = Ui.dp(c, 8);
            row.addView(lensLabel, ll);
        }
        if (!line.free) row.addView(homeKey, new LinearLayout.LayoutParams(0, Ui.dp(c, 40), 1f));
        else row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        return row;
    }

    /** The lengths to pick from, each with the phone's zoom like it. */
    private void pickLens() {
        int[] f = {14, 24, 35, 50, 72, 85, 120, 200, 400};   // with a phone's 2x, 3x and 5x
        String[] names = new String[f.length];
        int sel = -1;
        for (int i = 0; i < f.length; i++) {
            names[i] = f[i] + " mm · " + Spots.phoneZoom(f[i]) + " on a phone";
            if (Math.abs(f[i] - focal) < 0.5) sel = i;
        }
        PickSheet.open((android.app.Activity) getContext(), p, "Lens", names, null, sel, i -> setFocal(f[i]));
    }

    /** The shot's body shown again (6.44: Save or Remind me went back to its moment). */
    void showBody(boolean moon) { unlook(); show(moon ? 1 : 0); }

    private void show(int what) {
        showing = what;
        if (what != -1) aimed = null;
        view.setShowing(showing);
        paintBody();                              // 6.22: the words, the band and Save follow the body shown
        sayMore();
    }

    private void fastKey(Context c, LinearLayout row) {
        playDays = playKey(c, row, Ui.Icon.PLAY_DAYS, "Fast forward");
        playDays.setOnClickListener(v -> play(playing == 2 ? 0 : 2));
    }

    /** What More choices says, and which of the three bodies' keys is lit. */
    private void sayMore() {
        if (showKeys[0] == null) return;
        int[] ink = {0xFFF7A33A, 0xFFAE9FFF};
        for (int i = 0; i < 2; i++) {
            boolean on = showing == i || showing == -1;
            showKeys[i].tint(on ? ink[i] : SOFT);
            showKeys[i].setBackground(on ? Ui.shape(getContext(), 0x26FFFFFF, 0, 10, false) : null);
            ((TextView) ((LinearLayout) showKeys[i].getParent()).getChildAt(1)).setTextColor(on ? ink[i] : SOFT);
            showKeys[i].setSelected(on);
        }
    }

    /** 6.22: to the last lined-up moment (6.44: the next one is the key by the day). */
    private View lastTime(Context c) {
        TextView t = jumpKey(c, "\u2039 Last time", "The last time it lined up from here");
        t.setOnClickListener(v -> { play(0); seekLined(false); });
        t.setLayoutParams(new LinearLayout.LayoutParams(-2, Ui.dp(c, 40)));
        return t;
    }

    private TextView jumpKey(Context c, String words, String says) {
        TextView t = Ui.text(c, words, 13, 600, TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
        t.setBackground(jumpShape(c));
        t.setClickable(true);
        t.setFocusable(true);
        Ui.asButton(t);
        t.setContentDescription(says);
        return t;
    }

    /** 6.30: the keys that jump in time (Last, Next, Now) share one look: a faint fill in a hairline. */
    private static android.graphics.drawable.Drawable jumpShape(Context c) {
        android.graphics.drawable.GradientDrawable g = Ui.shape(c, 0x1FFFFFFF, 0, 10, false);
        g.setStroke(Math.max(1, Ui.dp(c, 1)), 0x59FFFFFF);
        return g;
    }

    /** 6.24: one line, cut with "…" when long, so a line's height never changes while the time runs. */
    private static void steady(TextView t) {
        t.setMaxLines(1);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    /** 6.24: as wide as the widest time this phone writes ("12:58 PM" or "23:58"), so what is beside it stays put. */
    private int timeWidth(Context c, TextView t) {
        java.util.Calendar cal = java.util.Calendar.getInstance(line.tz);
        cal.set(2026, 0, 1, 23, 58);
        CharSequence wide = small(Fmt.time(c, cal.getTimeInMillis(), line.tz).replaceAll("\\d", "0"));
        return (int) Math.ceil(android.text.Layout.getDesiredWidth(wide, t.getPaint())) + Ui.dp(c, 2);
    }

    /** "4:12 PM" with the PM small: the figures are the answer. */
    private static CharSequence small(String time) {
        android.text.SpannableString out = new android.text.SpannableString(time);
        int i = time.length();
        while (i > 0 && !Character.isDigit(time.charAt(i - 1))) i--;
        if (i < time.length()) out.setSpan(new android.text.style.RelativeSizeSpan(0.38f), i, time.length(), 0);
        return out;
    }

    /** Camera: the one coloured key. Filled at the moment; a ring in the body's colour when the time is elsewhere. */
    private final class LinedKey extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean at;

        LinedKey(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setAt(boolean on) {
            if (on == at) return;
            at = on;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float k = getResources().getDisplayMetrics().density, cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - k;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * k);
            paint.setColor(0xE6F3EFE4);
            c.drawCircle(cx, cy, r, paint);
            float inner = r - 6 * k;
            int disc = line.moon ? BAND_MOON : BAND_SUN, glyph;
            if (at) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(disc);
                c.drawCircle(cx, cy, inner, paint);
                glyph = line.moon ? INK_MOON : INK_SUN;
            } else {
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(disc);
                c.drawCircle(cx, cy, inner, paint);
                glyph = body;
            }
            // a target: the body on the line
            paint.setColor(glyph);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * k);
            float g = inner * 0.42f;
            c.drawCircle(cx, cy, g, paint);
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(cx, cy - g - 5 * k, cx, cy - g + 1 * k, paint);
            c.drawLine(cx, cy + g - 1 * k, cx, cy + g + 5 * k, paint);
            c.drawLine(cx - g - 5 * k, cy, cx - g + 1 * k, cy, paint);
            c.drawLine(cx + g - 1 * k, cy, cx + g + 5 * k, cy, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, 2.6f * k, paint);
        }
    }

    /** Camera: the lens as a printed scale of focal lengths, a yellow mark under the one in use; tap a length. */
    private final class LensScale extends View {
        private final int[] stops = {14, 24, 35, 50, 85, 135, 200, 400};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float k;

        LensScale(Context c) {
            super(c);
            k = getResources().getDisplayMetrics().density;
            setClickable(true);
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), Math.round(44 * k));
        }

        private float xs(int i) {
            float left = 14 * k, right = 36 * k;            // room for "mm" after the last stop
            return left + i * (getWidth() - left - right) / (stops.length - 1);
        }

        private int chosen() {
            int best = 0;
            for (int i = 1; i < stops.length; i++)
                if (Math.abs(Math.log(stops[i] / focal)) < Math.abs(Math.log(stops[best] / focal))) best = i;
            return best;
        }

        @Override protected void onDraw(Canvas c) {
            float sp = getResources().getDisplayMetrics().scaledDensity, base = 26 * k;
            int on = chosen();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x4DF3EFE4);
            c.drawRect(xs(0), base, xs(stops.length - 1), base + k, paint);
            text.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < stops.length; i++) {
                boolean is = i == on;
                paint.setColor(is ? 0xFFF7F4EE : 0x8CF3EFE4);
                c.drawRect(xs(i) - 0.5f * k, base - 5 * k, xs(i) + 0.5f * k, base + k, paint);
                text.setTypeface(Ui.font(getContext(), is ? 600 : 400));
                text.setTextSize((is ? 13 : 11.5f) * sp);
                text.setColor(is ? 0xFFF7F4EE : 0xFFB9BDC4);
                c.drawText(String.valueOf(stops[i]), xs(i), base - 9 * k, text);
            }
            // the lens in use, between the stops when pinched
            double f = Math.max(stops[0], Math.min(stops[stops.length - 1], focal));
            int i0 = 0;
            while (i0 < stops.length - 2 && stops[i0 + 1] <= f) i0++;
            double frac = Math.log(f / stops[i0]) / Math.log((double) stops[i0 + 1] / stops[i0]);
            float mx = xs(i0) + (float) frac * (xs(i0 + 1) - xs(i0));
            android.graphics.Path tri = new android.graphics.Path();
            tri.moveTo(mx, base + 3 * k);
            tri.lineTo(mx - 6 * k, base + 10 * k);
            tri.lineTo(mx + 6 * k, base + 10 * k);
            tri.close();
            paint.setColor(TimeRuler.NEEDLE);
            c.drawPath(tri, paint);
            text.setTypeface(Ui.font(getContext(), 400));
            text.setTextSize(10 * sp);
            text.setTextAlign(Paint.Align.LEFT);
            text.setColor(0xFF9DA2AA);
            c.drawText("mm", xs(stops.length - 1) + 12 * k, base - 9 * k, text);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                int best = 0;
                for (int i = 1; i < stops.length; i++) if (Math.abs(xs(i) - e.getX()) < Math.abs(xs(best) - e.getX())) best = i;
                setFocal(stops[best]);
            }
            return true;
        }
    }

    private String where(double[] pos, String extra) {
        // Just under 0 is still sunset or moonrise to the eye (the air lifts it): "on the horizon", never
        // "below the horizon · lined up" together (Ali's test, 2026-11-15).
        String out = pos[1] >= 0.5 ? Math.round(pos[1]) + "°\u00A0up, " + Math.round(pos[0]) % 360 + "° " + Astro.compass(pos[0])
                : pos[1] >= -1 ? "on the horizon, " + Math.round(pos[0]) % 360 + "° " + Astro.compass(pos[0])
                : "below the horizon";
        if (extra != null) out += " · " + extra;
        if (pos[1] >= -1 && Math.abs(FrameMath.diff(pos[0], lineAz())) < 0.3) out += " · lined up";
        return out;
    }

    private double distance() {
        return Astro.distance(line.youLat, line.youLon, line.subLat, line.subLon);
    }

    /** The paths the sun and moon travel, eight hours either side; worked out again when the time has moved far. */
    private void paths() {
        if (pathCenter != Long.MIN_VALUE && Math.abs(cursorMs - pathCenter) < 3 * 3600000L) return;
        pathCenter = cursorMs / TEN_MIN * TEN_MIN;
        java.text.SimpleDateFormat hf = Fmt.timeFormat(getContext(), line.tz);
        java.util.Calendar cal = java.util.Calendar.getInstance(line.tz);
        for (int i = 0; i < N; i++) {
            long t = pathCenter + (i - N / 2) * TEN_MIN;
            double[] s = Astro.sun(t, line.youLat, line.youLon), m = Astro.moon(t, line.youLat, line.youLon);
            sunAz[i] = s[0];
            sunAlt[i] = s[1];
            moonAz[i] = m[0];
            moonAlt[i] = m[1];
            cal.setTimeInMillis(t);
            labels[i] = cal.get(java.util.Calendar.MINUTE) == 0 ? hf.format(new Date(t)) : null;
        }
        view.setPaths(sunAz, sunAlt, moonAz, moonAlt, labels);
    }

    /** The moments the ruler stops at, two days either side. */
    private void marks() {
        if (marksCenter != Long.MIN_VALUE && Math.abs(cursorMs - marksCenter) < 86400000L) return;
        marksCenter = cursorMs;
        long from = cursorMs - 2 * 86400000L, to = cursorMs + 2 * 86400000L;
        double lat = line.youLat, lon = line.youLon;
        List<TimeRuler.Mark> marks = new ArrayList<>();
        hits.clear();
        for (Astro.Hit h : line.free ? new ArrayList<Astro.Hit>() : Astro.hitsBetween(focusMoon(), lat, lon, lineAz(), from, to)) {
            marks.add(new TimeRuler.Mark(h.timeMs, "Lined up", body));
            hits.add(h.timeMs);
        }
        boolean fm = focusMoon();                 // 6.43 (four blind runs: "Sun rises" on a moon shot): the body's own rise and set
        for (int k = 0; k < 2; k++) {
            long t = from;
            for (int guard = 0; guard < 8; guard++) {
                t = Astro.bodyPasses(fm, lat, lon, -0.833, k == 1, t);
                if (t < 0 || t > to) break;
                // 5.29 (phone audit of 5.26, 10): "Sunset 17:32" here and "Sunset · 17:21" on the shot's card read as two
                // sunsets; the card's word is the side of the day, so the ruler names the sun's own going down
                marks.add(new TimeRuler.Mark(t, (fm ? "Moon " : "Sun ") + (k == 1 ? "sets" : "rises"), 0xFFD8D5CE));
                t += 3600000L;
            }
        }
        marks.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        shownMarks = marks;
        ruler.setMarks(marks);
        if (walkRuler != null) walkRuler.setMarks(marks);
    }

    // ---- Live: the phone's compass and tilt aim the view ----

    private void setLive(boolean on) {
        if (on == live) return;
        if (on) {
            sensors = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
            Sensor rot = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rot == null) {
                host.say("This device has no compass to follow.");
                return;
            }
            declination = new GeomagneticField((float) line.youLat, (float) line.youLon, 0, System.currentTimeMillis())
                    .getDeclination();
            liveAz = rawAz = Double.NaN;
            compassOffset = loadOffset();
            sensors.registerListener(this, rot, SensorManager.SENSOR_DELAY_GAME);
        } else {
            if (sensors != null) sensors.unregisterListener(this);
            stopCamera();
            closeCalibrate();
        }
        live = on;
        calibrate.setVisibility(on ? VISIBLE : GONE);
        if (on) host.askCamera(ok -> { if (ok && live) startCamera(); });   // AR: the camera behind, when allowed
        liveKey.setLit(on);
        liveKey.setContentDescription(on ? "AR is on. Tap to aim at the subject again" : "AR: follow the way the phone points");
        update();
    }

    @Override public void onSensorChanged(SensorEvent e) {
        float[] r = new float[9];
        SensorManager.getRotationMatrixFromVector(r, e.values);
        // Where the back camera points, in east, north, up.
        double east = -r[2], north = -r[5], up = -r[8];
        double az = Astro.norm360(Math.toDegrees(Math.atan2(east, north)) + declination);
        double alt = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, up))));
        if (Double.isNaN(rawAz)) {
            rawAz = az;
            livePitch = alt;
        } else {                                    // smooth the needle so the picture does not shake
            rawAz = Astro.norm360(rawAz + FrameMath.diff(az, rawAz) * 0.18);
            livePitch += (alt - livePitch) * 0.18;
        }
        liveAz = Astro.norm360(rawAz + compassOffset);   // set from a landmark (3.5)
        update();
    }

    /** A compass reading, as the sensor would give it (tests; the smoothing is skipped). */
    void feedRaw(double az, double alt) {
        rawAz = az;
        livePitch = alt;
        liveAz = Astro.norm360(rawAz + compassOffset);
        update();
    }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) {}

    // ---- AR (3.5): the camera behind the scene, and the compass set from a landmark ----

    private double rawAz = Double.NaN;          // the compass as read, before the correction
    private double compassOffset;               // degrees to add to the compass (from a landmark), kept in prefs
    private CameraFeed camera;
    private double focalBeforeAr = Double.NaN;
    private boolean portraitBeforeAr;
    private TextView calibrate;

    private double loadOffset() {
        try {
            return Double.parseDouble(getContext().getSharedPreferences("sunlighn", Context.MODE_PRIVATE)
                    .getString("compass_offset", "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void startCamera() {
        if (camera != null) return;
        focalBeforeAr = focal;
        portraitBeforeAr = portrait;
        camera = new CameraFeed(getContext(), f -> {
            focal = Math.max(FrameMath.FOCAL_MIN, Math.min(FrameMath.FOCAL_MAX, f));
            update();
        });
        sceneBox.addView(camera, 0, new LayoutParams(-1, -1));   // behind the picture, in its own part of the screen
        portrait = !Ui.landscape(getContext());         // the window upright, or on its side (5.1, 5.1.2)
        view.setAr(true);
        lensBar.setVisibility(GONE);                    // the camera's lens is the lens; and the cross stays in sight
        update();
    }

    private void stopCamera() {
        if (camera == null) return;
        camera.close();
        sceneBox.removeView(camera);
        camera = null;
        view.setAr(false);
        if (walkPanel == null) lensBar.setVisibility(VISIBLE);
        if (!Double.isNaN(focalBeforeAr)) {
            focal = focalBeforeAr;
            portrait = portraitBeforeAr;
        }
        update();
    }

    private FrameLayout calPanel;
    private LinearLayout calBody;
    private org.osmdroid.views.MapView calMap;
    private double lmLat = Double.NaN, lmLon;
    private TextView calSet;
    /** What the compass is set from (3.26, owner: "by choosing the sun or moon"): the sun, the moon, or a landmark. */
    static final int CAL_SUN = 0, CAL_MOON = 1, CAL_LANDMARK = 2;
    private int calWith = CAL_LANDMARK;
    /** Where the landmark is seen from (3.26, owner: "and my actual location"): where you are, or the shot's spot. */
    private boolean calFromHere;
    private double hereLat = Double.NaN, hereLon = Double.NaN;
    /** The time the sun and moon are read at; tests set it, else the clock. */
    long calClockMs = -1;

    private long calNow() { return calClockMs >= 0 ? calClockMs : System.currentTimeMillis(); }
    private double calLat() { return calFromHere && !Double.isNaN(hereLat) ? hereLat : line.youLat; }
    private double calLon() { return calFromHere && !Double.isNaN(hereLat) ? hereLon : line.youLon; }

    /** {azimuth, altitude} of the sun or moon now, from where the compass is set. */
    private double[] calBody(boolean moon) {
        // From where you are when it is known: the sun hardly moves across a town, but it is the honest place.
        double la = !Double.isNaN(hereLat) ? hereLat : line.youLat, lo = !Double.isNaN(hereLat) ? hereLon : line.youLon;
        return moon ? Astro.moon(calNow(), la, lo) : Astro.sun(calNow(), la, lo);
    }

    /** A body counts once its centre is a little above the horizon (low haze is fine; under it, nothing to point at). */
    private boolean calUp(boolean moon) { return calBody(moon)[1] > 0.5; }

    /** The landmark chosen on the small map (the map's tap, and tests). */
    void pickLandmark(double lat, double lon) {
        lmLat = lat;
        lmLon = lon;
        enableSet();
        if (calMap != null) calMap.invalidate();
    }

    /** Sun, Moon or Landmark (the switch, and tests). */
    void calibrateWith(int with) {
        calWith = with;
        if (calPanel != null) buildCalBody();
    }

    /** Where you are, as the phone knows it (tests; the phone's location otherwise). */
    void hereIs(double lat, double lon) {
        hereLat = lat;
        hereLon = lon;
        if (calPanel != null) buildCalBody();
    }

    private void enableSet() {
        if (calSet == null) return;
        boolean ok;
        if (calWith == CAL_LANDMARK) ok = !Double.isNaN(lmLat) && (!calFromHere || !Double.isNaN(hereLat));
        else ok = calUp(calWith == CAL_MOON);
        calSet.setEnabled(ok);
        calSet.setAlpha(ok ? 1f : 0.4f);
    }

    private void openCalibrate() {
        if (calPanel != null) return;
        Context c = getContext();
        calPanel = new FrameLayout(c);
        calPanel.setElevation(Ui.dp(c, 16));
        calPanel.setClickable(true);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), insetBottom + Ui.dp(c, 12));
        col.setBackground(Ui.shape(c, p.panel, 0x40FFFFFF, 22, true));
        col.addView(Ui.text(c, "Calibrate the compass", 15, 700, p.text), new LinearLayout.LayoutParams(-1, -2));
        // The sun first when it is up: nothing to find on a map, and it is the body the shot is about (3.26)
        boolean sunUp = calUp(false), moonUp = calUp(true);
        calWith = sunUp ? CAL_SUN : moonUp ? CAL_MOON : CAL_LANDMARK;
        calBody = new LinearLayout(c);
        calBody.setOrientation(LinearLayout.VERTICAL);
        col.addView(calBody, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(c);
        TextView reset = Ui.smallButton(c, p, "Reset");
        reset.setOnClickListener(v -> setOffset(0, "Compass as the phone reads it."));
        row.addView(reset, new LinearLayout.LayoutParams(0, -2, 1f));
        calSet = Ui.button(c, p, "Set", true);
        calSet.setOnClickListener(v -> setFromCalibration());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 2f);
        sl.setMarginStart(Ui.dp(c, 8));
        row.addView(calSet, sl);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = Ui.dp(c, 10);
        col.addView(row, rl);
        if (wide) {
            // 5.1: in the controls' column, scrolling; the cross stays in sight on the picture
            android.widget.ScrollView cs = new android.widget.ScrollView(c);
            cs.setFillViewport(true);
            col.setBackground(Ui.shape(c, p.panel, 0x40FFFFFF, 0, false));
            col.setPadding(Ui.dp(c, 14), insetTop + Ui.dp(c, 12), Ui.dp(c, 14), insetBottom + Ui.dp(c, 12));
            cs.addView(col, new android.widget.ScrollView.LayoutParams(-1, -2));
            calPanel.addView(cs, new LayoutParams(-1, -1));
            addView(calPanel, new LayoutParams(sideW(), -1, Gravity.END));
        } else {
            calPanel.addView(col, new LayoutParams(-1, -2));
            addView(calPanel, new LayoutParams(-1, -2, Gravity.BOTTOM));
        }
        // Where you are, when the phone already may say it (never asked here: only "Where I am" asks)
        calFromHere = host.mayLocate();
        if (calFromHere) host.myLocation(false, g -> { if (g != null && calPanel != null) hereIs(g[0], g[1]); });
        // The subject is offered first: often the easiest thing to point at, but any landmark will do (owner, 3.5)
        lmLat = line.free ? Double.NaN : line.subLat;
        lmLon = line.subLon;
        buildCalBody();
        view.setCross(true);
    }

    /** The part under the switch: what to point at, and from where. */
    private void buildCalBody() {
        Context c = getContext();
        if (calMap != null) calMap.onDetach();
        calMap = null;
        calBody.removeAllViews();
        // The switch is rebuilt with the part under it, so the raised part follows the pick
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.topMargin = Ui.dp(c, 8);
        calBody.addView(Ui.segmented(c, p, new String[]{"Sun", "Moon", "Landmark"},
                new Ui.Icon[]{Ui.Icon.SUN, Ui.Icon.MOON, Ui.Icon.LAYERS}, calWith, this::calibrateWith), wl);
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(-1, -2);
        first.topMargin = Ui.dp(c, 10);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = Ui.dp(c, 5);
        if (calWith != CAL_LANDMARK) {
            boolean moon = calWith == CAL_MOON;
            String bn = moon ? "moon" : "sun";
            double[] b = calBody(moon);
            if (b[1] > 0.5) {
                calBody.addView(Ui.note(c, p, moon ? Ui.Icon.MOON : Ui.Icon.SUN, "Point the cross at the real " + bn + ", then Set.")
                        .color(p.text).size(13, 500), first);
                calBody.addView(Ui.note(c, p, Ui.Icon.INFO, "The " + bn + " is now "
                        + String.format(java.util.Locale.US, "%.0f°\u00A0up, %.0f° %s", b[1], Astro.norm360(b[0]), Astro.compass(b[0]))
                        + (Double.isNaN(hereLat) ? " from the shot's spot." : " from where you are.")), nl);
                if (!moon) calBody.addView(Ui.note(c, p, Ui.Icon.WARNING, "Look at the screen, never straight at the sun."), nl);
                if (b[1] > 65) calBody.addView(Ui.note(c, p, Ui.Icon.WARNING, "The " + bn + " is high: a landmark is "
                        + "more exact.").color(p.bad), nl);
            } else {
                calBody.addView(Ui.note(c, p, Ui.Icon.WARNING, "The " + bn + " is down now. Use the "
                        + (moon ? "sun" : "moon") + " or a landmark.").color(p.bad).size(13, 600), first);
            }
        } else {
            calBody.addView(Ui.note(c, p, Ui.Icon.LAYERS, "Tap a landmark you can see.")
                    .color(p.text).size(13, 500), first);
            calBody.addView(Ui.note(c, p, Ui.Icon.LOCATE, "Point the cross at it, then Set.").color(p.text).size(13, 500), nl);
            // From where you really stand: the shot's spot is often not where you are (3.26, owner)
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
            fl.topMargin = Ui.dp(c, 8);
            calBody.addView(Ui.segmented(c, p, new String[]{"Where I am", "The shot's spot"},
                    new Ui.Icon[]{Ui.Icon.LOCATE, Ui.Icon.VIEWFINDER}, calFromHere ? 0 : 1, i -> {
                        calFromHere = i == 0;
                        if (calFromHere && Double.isNaN(hereLat)) {
                            host.myLocation(true, g -> {
                                if (calPanel == null) return;
                                if (g == null) {
                                    calFromHere = false;
                                    host.say("The landmark is seen from the shot's spot.");
                                    buildCalBody();
                                } else {
                                    hereIs(g[0], g[1]);
                                }
                            });
                        }
                        buildCalBody();
                    }), fl);
            if (calFromHere && Double.isNaN(hereLat)) {
                calBody.addView(Ui.note(c, p, Ui.Icon.LOCATE, "Finding where you are…"), nl);
            }
            calMap = new org.osmdroid.views.MapView(c);
            calMap.setTilesScaledToDpi(true);
            calMap.setMultiTouchControls(true);
            calMap.getZoomController().setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER);
            host.styleMap(calMap);
            calMap.setContentDescription("Map: tap a landmark you can see");
            calMap.getController().setZoom(15.5);
            calMap.getController().setCenter(new org.osmdroid.util.GeoPoint(calLat(), calLon()));
            calMap.getOverlays().add(new org.osmdroid.views.overlay.MapEventsOverlay(new org.osmdroid.events.MapEventsReceiver() {
                @Override public boolean singleTapConfirmedHelper(org.osmdroid.util.GeoPoint g) {
                    pickLandmark(g.getLatitude(), g.getLongitude());
                    return true;
                }
                @Override public boolean longPressHelper(org.osmdroid.util.GeoPoint g) { return false; }
            }));
            calMap.getOverlays().add(new CalOverlay());
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, Ui.dp(c, 190));
            ml.topMargin = Ui.dp(c, 8);
            calBody.addView(calMap, ml);
            final org.osmdroid.views.MapView m = calMap;
            calMap.addOnFirstLayoutListener((v, l, t, r, b) -> {      // you and the landmark both in sight
                if (calMap != m || Double.isNaN(lmLat)) return;
                double oLat = calLat(), oLon = calLon();
                double n = Math.max(oLat, lmLat), s0 = Math.min(oLat, lmLat);
                double e = Math.max(oLon, lmLon), w = Math.min(oLon, lmLon);
                double pad = Math.max(n - s0, (e - w) * Math.cos(Math.toRadians(n))) * 0.3 + 0.001;
                m.zoomToBoundingBox(new org.osmdroid.util.BoundingBox(n + pad, e + pad, s0 - pad, w - pad), false, Ui.dp(c, 16));
            });
        }
        enableSet();
    }

    private void closeCalibrate() {
        if (calPanel == null) return;
        if (calMap != null) calMap.onDetach();
        removeView(calPanel);
        calPanel = null;
        calBody = null;
        calMap = null;
        calSet = null;
        view.setCross(false);
    }

    /** Set: the cross is on the sun, the moon or the landmark, so the compass should read its true bearing. */
    private void setFromCalibration() {
        if (Double.isNaN(rawAz)) {
            host.say("Point the phone at it first.");
            return;
        }
        double truth;
        if (calWith == CAL_LANDMARK) {
            if (Double.isNaN(lmLat)) {
                host.say("Tap a landmark on the map first.");
                return;
            }
            truth = Astro.bearing(calLat(), calLon(), lmLat, lmLon);
        } else {
            double[] b = calBody(calWith == CAL_MOON);
            if (b[1] <= 0.5) {
                host.say("The " + (calWith == CAL_MOON ? "moon" : "sun") + " is down now.");
                return;
            }
            truth = b[0];
        }
        double off = FrameMath.headingOffset(truth, rawAz);
        setOffset(off, "Compass set" + (calWith == CAL_SUN ? " from the sun" : calWith == CAL_MOON ? " from the moon" : "")
                + ": " + Math.round(Math.abs(off)) + "° to the " + (off >= 0 ? "right" : "left") + ".");
        closeCalibrate();
    }

    private void setOffset(double off, String said) {
        compassOffset = off;
        getContext().getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit()
                .putString("compass_offset", Double.toString(off)).apply();
        if (!Double.isNaN(rawAz)) liveAz = Astro.norm360(rawAz + compassOffset);
        update();
        host.say(said);
    }

    /** You on a small map that turns or has no pin to place: a round blue mark on a halo. */
    static void youDot(Canvas c, Paint paint, float x, float y, float k) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x401F5FD1);
        c.drawCircle(x, y, 16 * k, paint);              // the halo
        paint.setColor(0x55000000);
        c.drawCircle(x, y + 1 * k, 9 * k, paint);       // a small shadow
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(x, y, 9 * k, paint);
        paint.setColor(0xFF1F5FD1);
        c.drawCircle(x, y, 6.5f * k, paint);
    }

    /** On the calibration map: where it is seen from, and the landmark picked, with the line to it. */
    private final class CalOverlay extends org.osmdroid.views.overlay.Overlay {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas c, org.osmdroid.views.MapView m, boolean shadow) {
            if (shadow) return;
            float k = getResources().getDisplayMetrics().density;
            android.graphics.Point a = m.getProjection().toPixels(new org.osmdroid.util.GeoPoint(calLat(), calLon()), null);
            paint.setStyle(Paint.Style.FILL);
            if (!Double.isNaN(lmLat)) {
                android.graphics.Point b = m.getProjection().toPixels(new org.osmdroid.util.GeoPoint(lmLat, lmLon), null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(p.accent);
                c.drawLine(a.x, a.y, b.x, b.y, paint);
                FrameView.subjectDot(c, paint, b.x, b.y, k);       // 6.40: one mark a thing on every map
            }
            youDot(c, paint, a.x, a.y, k);
        }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(tick);                 // 6.2: the play stops with the viewfinder
        playing = 0;
        if (sensors != null) sensors.unregisterListener(this);
    }

    // ---- the subject's height ----

    private AlertDialog dialog;

    /** True if a dialog was open and is now closed (Back closes the top thing first). */
    boolean closeDialog() {
        if (calPanel != null) {
            closeCalibrate();
            return true;
        }
        if (walkPanel != null) {
            closeWalk();
            return true;
        }
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
            dialog = null;
            return true;
        }
        return false;
    }

    private void askHeight() {
        dialog = HeightDialog.show(getContext(), p, line.height, line.kind, false, this::setHeight);
    }

    private void setHeight(double h, int kind) {
        line.height = h;
        line.kind = kind;
        retilt();
        host.subjectHeight(h, kind);
        update();
    }

    // ---- sharing the moment ----

    private void shareMenu() {
        PickSheet.open((android.app.Activity) getContext(), p, "Share this moment", new String[]{"Send to someone", "Add to calendar"},
                new String[]{"A link that opens this shot", "Starts 30 minutes before"}, null,
                new Ui.Icon[]{Ui.Icon.SEND, Ui.Icon.CLOCK}, null, -1, i -> {
            host.shareWords(cursorMs, focusMoon(), line.panDeg, framePitch(), words -> {
                try {
                    if (i == 0) getContext().startActivity(Ui.chooser(getContext(), new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, words), "Share this moment"));
                    else getContext().startActivity(new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, title())
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, cursorMs - 30 * 60000L)
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, cursorMs + 15 * 60000L)
                            .putExtra(CalendarContract.Events.EVENT_LOCATION,
                                    String.format(Locale.US, "%.5f, %.5f", line.youLat, line.youLon))
                            .putExtra(CalendarContract.Events.DESCRIPTION, words));
                } catch (android.content.ActivityNotFoundException e) {
                    host.say(i == 0 ? "No app on this phone can share text." : "No calendar app on this phone.");
                }
            });
        });
    }

    private String title() {
        double[] s = Astro.sun(cursorMs, line.youLat, line.youLon), m = Astro.moon(cursorMs, line.youLat, line.youLon);
        boolean moon = Math.abs(FrameMath.diff(m[0], lineAz())) < Math.abs(FrameMath.diff(s[0], lineAz())) && m[1] > -1;
        String subject = line.name == null ? "subject" : line.name;
        return (moon ? "Moon " : "Sun ") + (line.mode == 0 ? "behind " + subject : "behind you, on " + subject);
    }

    // ---- Move: a small map over the lower part, to drag where you stand ----

    /** How much higher the subject's foot is than your eye (the grounds, when known; else level). */
    private double rise() {
        return Heights.rise(getContext(), line.youLat, line.youLon, line.subLat, line.subLon, line.kind == 5 ? line.height : 0);
    }

    /**
     * The buildings round where you stand (3.14, optional: Settings, Buildings). While you walk the last ones fetched
     * are drawn; they are asked for again where you let go.
     */
    private void houses() {
        Context c = getContext();
        if (!Buildings.on(c)) {
            view.setBuildings(null, line.youLat, line.youLon, line.subLat, line.subLon);
            if (houseRead != null) houseRead.setVisibility(GONE);
            return;
        }
        Buildings.Area a = Buildings.get(c, line.youLat, line.youLon, lineAz());
        if (a == null) {
            a = Buildings.around(line.youLat, line.youLon, 250);
            if (walkPanel == null) {
                Buildings.fetch(c, line.youLat, line.youLon, lineAz(), () -> { if (getParent() != null) update(); });
            }
        }
        view.setBuildings(a, line.youLat, line.youLon, line.subLat, line.subLon);
        if (houseRead == null) return;
        int state = Buildings.state(c, line.youLat, line.youLon, lineAz());
        String words;
        if (a != null && (state == Buildings.READY || walkPanel != null)) {
            int n = a.list.size(), g = a.guessed();
            words = n == 0 ? "No buildings mapped here" : "Buildings: " + n + " near" + (g == 0 ? ""
                    : g == n ? " · heights not mapped, about " + Fmt.height(Buildings.GUESS) + " used" : " · " + g + " heights not mapped");
        } else if (state == Buildings.FAILED_) {
            words = "Buildings could not be fetched (no network?)";
        } else {
            words = "Getting the buildings…";
        }
        String cover = a == null || line.free ? "" : Buildings.coverTold(Buildings.cover(a, line.youLat, line.youLon, line.subLat, line.subLon,
                line.height > 0 ? line.height : FrameMath.KIND_HEIGHTS[line.kind]));
        // 6.24 (owner: "reduce the amount of information in one screen"): only what needs you is said here (a building
        // hiding the subject, or no buildings to count); the count of buildings is When's to say
        // 6.43 (a blind run: "it says what is wrong but not what to do")
        String say = !cover.isEmpty() ? nearCover(cover) : state == Buildings.FAILED_ ? words : "";
        if (!say.contentEquals(houseRead.getText())) houseRead.setText(say);
        houseRead.setVisibility(say.isEmpty() ? GONE : VISIBLE);
    }

    /** "A building hides the lower third. Move steps past it.": one line, what is wrong and what to do (6.44). */
    private static String nearCover(String cover) {
        return cover.replace(" Its top is clear.", "").replaceFirst("^A building \\S+ \\S+ from you", "A building")
                .replace(" of the subject", "").replace(" from here", "") + " Move steps past it.";
    }

    private TextView dayText, homeKey;
    private boolean homeNext;

    /**
     * 6.1, Where I'll stand (owner: "a specific location in mind, and wants to see it through the year"): the day, a day
     * back or on, or any date of the year from the picker; the time of day stays.
     */
    private View dayRow(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // the day stays in the middle, play before it (a tester with it under More choices looked for it 17 commands long);
        // with no subject fast forward too: watching the light move is what those two views are for (owner, 6.2)
        LinearLayout before = new LinearLayout(c);
        playHours = playKey(c, before, Ui.Icon.PLAY, "Play the hours");
        playHours.setOnClickListener(v -> play(playing == 1 ? 0 : 1));
        fastKey(c, before);           // 6.52.1 (owner: "messy"): the play keys together, every viewfinder
        row.addView(before, new LinearLayout.LayoutParams(Ui.dp(c, 84), -1));
        TextView back = Ui.text(c, "\u2039", 22, 600, TEXT);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("The day before");
        back.setOnClickListener(v -> { play(0); shiftDays(-1); });
        row.addView(back, new LinearLayout.LayoutParams(Ui.dp(c, 44), -1));
        // 6.38 (Ali: "Monday, De…" cut between the play keys): the short day, "Dec 28", "Today"; the weekday is read out
        dayText = Ui.text(c, Fmt.dayShort(c, cursorMs, line.tz), 15, 600, TEXT);
        dayText.setGravity(Gravity.CENTER);
        steady(dayText);
        if (android.os.Build.VERSION.SDK_INT >= 26)
            dayText.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        dayText.setContentDescription("Pick a day of the year");
        dayText.setOnClickListener(v -> { play(0); pickDay(); });
        row.addView(dayText, new LinearLayout.LayoutParams(0, -1, 1f));
        TextView on = Ui.text(c, "\u203a", 22, 600, TEXT);
        on.setGravity(Gravity.CENTER);
        on.setContentDescription("The day after");
        on.setOnClickListener(v -> { play(0); shiftDays(1); });
        row.addView(on, new LinearLayout.LayoutParams(Ui.dp(c, 44), -1));
        // 6.44: one key, two sides of one question: elsewhere it goes back to the lined-up moment, at it on to the next one
        // (hidden under More choices, a tester stepped through the days instead); with no subject, back to now
        if (!line.free) {
            TextView now = jumpKey(c, "Now", "Now: show the sky as it is now");
            now.setSingleLine(true);
            now.setPadding(0, 0, 0, 0);
            now.setOnClickListener(v -> { play(0); jump(System.currentTimeMillis()); });
            row.addView(now, new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 36)));
        }
        homeKey = line.free ? jumpKey(c, "Now", "Now: show the sky as it is now") : jumpKey(c, "Lined up", "Back to the lined-up moment");
        homeKey.setSingleLine(true);
        homeKey.setPadding(0, 0, 0, 0);
        homeKey.setOnClickListener(v -> {
            play(0);
            if (homeNext) { seekLined(true); return; }
            long t = line.free ? System.currentTimeMillis() : homeHit();
            if (t > 0) { unlook(); jump(t); }
        });
        if (line.free) row.addView(homeKey, new LinearLayout.LayoutParams(Ui.dp(c, 84), Ui.dp(c, 36)));
        return row;
    }

    // ---- 6.2 (owner: "a method to fast forward time and days, like a play button") ----

    private Ui.IconButton playHours, playDays;
    /** 0 still, 1 the hours run (an hour a second), 2 fast forward (6.4: a day a second, the time running through it). */
    private int playing;
    private boolean ticking;
    static final long HOUR_TICK_MS = 40, DAY_TICK_MS = 40;
    /** how far each tick moves: an hour a second, or a day a second (owner, 6.4: "not skip days but fast forward") */
    static final long HOUR_STEP = 3_600_000L * HOUR_TICK_MS / 1000, DAY_STEP = 86_400_000L * DAY_TICK_MS / 1000;

    private Ui.IconButton playKey(Context c, LinearLayout row, Ui.Icon icon, String what) {
        Ui.IconButton b = new Ui.IconButton(c, p, icon, what).size(44);
        b.bare();
        b.tint(TEXT);
        row.addView(b, new LinearLayout.LayoutParams(Ui.dp(c, 42), -1));
        return b;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (playing == 0 || getParent() == null) return;
            long next = cursorMs + (playing == 1 ? HOUR_STEP : DAY_STEP);
            ticking = true;
            if (Fmt.midnight(next, line.tz) != Fmt.midnight(cursorMs, line.tz)) setDay(next); else jump(next);
            ticking = false;
            postDelayed(this, playing == 1 ? HOUR_TICK_MS : DAY_TICK_MS);
        }
    };

    /** Plays the hours (1), the days (2), or stops (0); the key playing shows Pause. */
    void play(int how) {
        removeCallbacks(tick);
        playing = how;
        if (playHours != null && playDays != null) {
            playHours.setIcon(how == 1 ? Ui.Icon.PAUSE : Ui.Icon.PLAY);
            playHours.setContentDescription(how == 1 ? "Stop the hours" : "Play the hours");
            playHours.tint(how == 1 ? (line.moon ? 0xFFAE9FFF : 0xFFF7A33A) : TEXT);
            playDays.setIcon(how == 2 ? Ui.Icon.PAUSE : Ui.Icon.PLAY_DAYS);
            playDays.setContentDescription(how == 2 ? "Stop fast forward" : "Fast forward");
            playDays.tint(how == 2 ? (line.moon ? 0xFFAE9FFF : 0xFFF7A33A) : TEXT);
        }
        if (how != 0) postDelayed(tick, how == 1 ? HOUR_TICK_MS : DAY_TICK_MS);
    }

    int playing() { return playing; }

    private void shiftDays(int n) {
        java.util.Calendar cal = java.util.Calendar.getInstance(line.tz);
        cal.setTimeInMillis(cursorMs);
        cal.add(java.util.Calendar.DAY_OF_MONTH, n);
        // 6.44 (blind runs: "3:37 on the band, 3:38 on the scale"): from a lined-up moment, that day's own
        boolean was = linedUp;
        setDay(cal.getTimeInMillis());
        long hit = was ? nearestHit() : -1;
        if (hit > 0 && Math.abs(hit - cursorMs) < 20 * 60000L) jump(hit);
    }

    private void pickDay() {
        java.util.Calendar cal = java.util.Calendar.getInstance(line.tz);
        cal.setTimeInMillis(cursorMs);
        new android.app.DatePickerDialog(getContext(), android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK, (d, y, m, dd) -> {
            cal.set(y, m, dd);
            setDay(cal.getTimeInMillis());
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show();
    }

    private void setDay(long ms) {
        pathCenter = marksCenter = Long.MIN_VALUE;   // the day's path and marks are drawn again
        if (!ticking) homeMs = -1;                // a day picked by hand: its own moment is the one to go to (6.45: play is not a pick)
        jump(ms);
        if (dayText != null) dayText.setText(Fmt.dayShort(getContext(), ms, line.tz));
    }

    /**
     * 6.1: the place looked at now, {lat, lon}, a set distance along the view (what a saved view is aimed at). The view
     * is re-centred on it (the turn becomes the aim), so the framing saved with it is not turned twice.
     */
    double[] aimPoint(double metres) {
        double az = subjectAz() + line.panDeg;
        double[] far = Astro.destination(line.youLat, line.youLon, az, 1000);
        line.subLat = far[0];
        line.subLon = far[1];
        line.panDeg = 0;
        return Astro.destination(line.youLat, line.youLon, az, metres);
    }

    /** Asks for the two grounds if they are not known; the scene redraws when they come. */
    private void askGround() {
        Heights.fetch(getContext(), new double[]{line.youLat, line.subLat}, new double[]{line.youLon, line.subLon},
                () -> { if (getParent() != null) update(); });
    }

    /** You stands here now: the scene, the paths and the answers follow. */
    void moveTo(double lat, double lon) {
        if (!host.moveYou(lat, lon)) {          // refused: the viewfinder and the map keep the same You
            return;
        }
        if (line.roam && line.free) {           // 6.1: walking keeps the way you look (a subject of your own stays put)
            double[] far = Astro.destination(lat, lon, subjectAz() + line.panDeg, 1000);
            line.subLat = far[0];
            line.subLon = far[1];
            line.panDeg = 0;
            if (dayText != null) dayText.setText(Fmt.day(getContext(), cursorMs, line.tz));
        }
        line.youLat = lat;
        line.youLon = lon;
        askGround();
        pathCenter = marksCenter = Long.MIN_VALUE;
        ruler.setPlace(lat, lon, line.tz);
        retilt();
        update();
    }

    // ---- Move (3.4): a joystick to walk where you stand while you look; the scene follows as you go ----

    private FrameLayout walkPanel;
    private TextView walkWords;
    private List<TimeRuler.Mark> shownMarks = new ArrayList<>();
    private TimeRuler walkRuler;                    // 6.45: the time, in one line, while you walk
    private org.osmdroid.views.MapView walkMap;   // where you are as you walk: you, the subject and the line (3.4.2)

    private double shownAz;                         // where the picture looks now (the phone's way in AR)

    /**
     * The small map turns so the way you look is straight up, as the stick's up walks that way (3.10 turned it to the
     * subject; 6.19, owner: "when in move mode it rotates in the map, and shows my field of view").
     */
    private void headUp() {
        if (walkMap == null) return;
        walkMap.setMapOrientation((float) -shownAz);
        // 6.19.1 (owner: "it doesn't rotate around where I stand as an axis"): you stay put on the map, low in it so the
        // view has room ahead, and the map turns round you. The map's middle is set ahead of you along the way you look.
        double ahead = 0;
        int h = walkMap.getHeight();
        if (h > 0) {
            float px = walkMap.getProjection().metersToPixels(1f);
            if (px > 0) ahead = h * YOU_LOW / px;
        }
        double[] m = ahead > 0 ? Astro.destination(line.youLat, line.youLon, shownAz, ahead)
                : new double[]{line.youLat, line.youLon};
        walkMap.getController().setCenter(new org.osmdroid.util.GeoPoint(m[0], m[1]));
    }

    /** How far under the small map's middle you sit, as a share of its height (6.19.1). */
    private static final double YOU_LOW = 0.22;

    /** Where the small map shows you (for tests). */

    double[] walkMapYou() { return new double[]{line.youLat, line.youLon}; }

    private void openWalk() {
        Context c = getContext();
        walkPanel = new FrameLayout(c);
        walkPanel.setElevation(Ui.dp(c, 16));      // over the sheet's shadow, or it is drawn and touched beneath it
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 8));
        col.setBackground(Ui.shape(c, 0x660B1220, 0x26FFFFFF, 20, false));   // light: the scene shows through
        Joystick stick = new Joystick(c);
        col.addView(stick, new LinearLayout.LayoutParams(Ui.dp(c, 128), Ui.dp(c, 128)));
        walkWords = Ui.text(c, "", 12, 600, 0xFFFFFFFF);
        walkWords.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(Ui.dp(c, 140), -2);
        wl.topMargin = Ui.dp(c, 6);
        col.addView(walkWords, wl);
        // 3.23 (sweep S7): the key row hides while walking, so the panel carries its own way out
        TextView done = Ui.text(c, "Done", 13, 700, 0xFFFFFFFF);
        done.setGravity(Gravity.CENTER);
        done.setMinHeight(Ui.dp(c, 40));
        done.setPadding(Ui.dp(c, 18), 0, Ui.dp(c, 18), 0);
        done.setBackground(Ui.shape(c, 0x33FFFFFF, 0x4DFFFFFF, 20, false));
        done.setContentDescription("Done: stop walking");
        done.setOnClickListener(v -> closeWalk());
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.dp(c, 6);
        col.addView(done, dl);
        // A small map beside the stick: where you are now, the subject and the line, following you (owner, 3.4.2)
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.BOTTOM);
        walkMap = new org.osmdroid.views.MapView(c);
        walkMap.setTilesScaledToDpi(true);
        // 5.20 (owner: "I want to be able to zoom in the side map"): two fingers zoom it; walking keeps you in its middle
        walkMap.setMultiTouchControls(true);
        walkMap.getZoomController().setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER);
        walkMap.setMinZoomLevel(4.0);
        walkMap.setMaxZoomLevel(20.0);
        host.styleMap(walkMap);
        walkMap.setContentDescription("Map: where you stand now");
        walkMap.getOverlays().add(new WalkOverlay());
        walkMap.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        walkMap.setBackground(Ui.shape(c, p.panel, 0x33FFFFFF, 16, false));
        walkMap.setClipToOutline(true);
        double span = Math.max(150, distance() * 1.3) / 111320.0;   // you in the middle, the subject in sight
        walkMap.getController().setZoom(16.0);
        headUp();
        walkMap.addOnFirstLayoutListener((v, l, t, r, b) -> {
            if (walkMap == null) return;
            double lonSpan = span / Math.cos(Math.toRadians(line.youLat));
            walkMap.zoomToBoundingBox(new org.osmdroid.util.BoundingBox(line.youLat + span, line.youLon + lonSpan,
                    line.youLat - span, line.youLon - lonSpan), false, 0);
            headUp();
            walkMap.post(() -> { if (walkMap != null) headUp(); });
        });
        // Two fingers zoom it (5.23); whatever a finger did, you come back to your place on it and it turns round you
        walkMap.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL)
                v.post(() -> { if (walkMap != null) { headUp(); walkMap.invalidate(); } });
            return false;
        });
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, -1, 1f);
        ml.rightMargin = Ui.dp(c, 8);
        row.addView(walkMap, ml);
        row.addView(col, new LinearLayout.LayoutParams(-2, -1));
        col.setGravity(Gravity.CENTER);
        // 6.45 (owner: "make scrolling through time possible during moving through the map, minimal scrolling bar")
        walkRuler = new TimeRuler(c, p);
        walkRuler.setStyle(TimeRuler.MINI);
        walkRuler.setPlace(line.youLat, line.youLon, line.tz);
        walkRuler.setMarks(shownMarks);
        walkRuler.setTime(cursorMs);
        walkRuler.setListener(this::scrubbed);
        FrameLayout walkTime = new FrameLayout(c);
        walkTime.setBackground(Ui.shape(c, layout == Ui.VF_BAND ? CARD : 0xB31C1C1A, 0, 12, false));
        walkTime.setPadding(Ui.dp(c, 4), Ui.dp(c, 2), Ui.dp(c, 4), 0);
        walkTime.addView(walkRuler, new LayoutParams(-1, -2));
        LinearLayout all = new LinearLayout(c);
        all.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.bottomMargin = Ui.dp(c, 6);
        all.addView(walkTime, tl);
        all.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
        walkPanel.addView(all, new LayoutParams(-1, -1));
        // The lower part of the screen is the map and the stick while you walk (owner, 3.4.3): the sheet and the lens
        // bar step aside, and the picture sits above, whole
        int walkH = Ui.dp(c, 280);
        LayoutParams lp = new LayoutParams(-1, walkH, Gravity.BOTTOM);
        lp.leftMargin = lp.rightMargin = Ui.dp(c, 12);
        lp.bottomMargin = insetBottom + Ui.dp(c, 12);
        lensBar.setVisibility(GONE);
        panel.setVisibility(GONE);
        keysRow.setVisibility(GONE);
        if (wide) {
            // 5.1: the map over the stick, in the controls' column; the picture keeps the rest of the screen
            row.setOrientation(LinearLayout.VERTICAL);
            row.removeAllViews();
            LinearLayout.LayoutParams wm = new LinearLayout.LayoutParams(-1, 0, 1f);
            wm.bottomMargin = Ui.dp(c, 8);
            row.addView(walkMap, wm);
            row.addView(col, new LinearLayout.LayoutParams(-1, -2));
            // 6.45 (Done was squeezed to a sliver beside the words): the stick, and the words over Done beside it; the time's
            // own scale stays under the picture here, so the slim one is not said twice
            if (footed) walkTime.setVisibility(GONE);
            col.setOrientation(LinearLayout.HORIZONTAL);
            col.setGravity(Gravity.CENTER);
            LinearLayout by = new LinearLayout(c);
            by.setOrientation(LinearLayout.VERTICAL);
            by.setGravity(Gravity.CENTER);
            col.removeView(walkWords);
            col.removeView(done);
            by.addView(walkWords, new LinearLayout.LayoutParams(-1, -2));
            by.addView(done, dl);
            col.addView(by, new LinearLayout.LayoutParams(0, -2, 1f));
            lp = new LayoutParams(sideW() - Ui.dp(c, 24), -1, Gravity.END);
            lp.rightMargin = Ui.dp(c, 12);
            lp.topMargin = insetTop + Ui.dp(c, 12);
            lp.bottomMargin = insetBottom + Ui.dp(c, 12);
            walkPanel.setBackground(Ui.shape(c, 0xF20B1220, 0x26FFFFFF, 20, false));
            walkPanel.setPadding(Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8));
        } else if (layout == Ui.VF_BAND) {
            column.setPadding(0, 0, 0, walkH + insetBottom + Ui.dp(c, 24));   // the picture sits above, whole
            view.setInsets(0, -Ui.dp(c, 12));
        } else {
            view.setInsets(topBlock.getHeight() - Ui.dp(c, 20), walkH + insetBottom + Ui.dp(c, 24));
        }
        addView(walkPanel, lp);
        sayWhere();
    }

    private void closeWalk() {
        if (walkPanel == null) return;
        if (walkMap != null) walkMap.onDetach();
        walkMap = null;
        walkRuler = null;
        lensBar.setVisibility(VISIBLE);
        panel.setVisibility(VISIBLE);
        keysRow.setVisibility(VISIBLE);
        if (column != null) column.setPadding(0, 0, 0, 0);
        removeView(walkPanel);
        walkPanel = null;
        place();
        walkWords = null;
    }

    private void sayWhere() {
        if (walkWords == null) return;
        if (line.free) {                        // 6.19: no subject to measure from
            walkWords.setText("Looking " + Astro.compass(shownAz) + " · " + Math.round(shownAz) % 360 + "°");
            return;
        }
        double back = Astro.bearing(line.subLat, line.subLon, line.youLat, line.youLon);
        walkWords.setText(Fmt.distance(distance()) + " " + Astro.compass(back) + " of the subject");
    }

    /**
     * 6.49 (owner, the bar over the subject while walking: "the popup locations is annoying"): what is said here takes the
     * title's place, between Back and the three dots, never the picture. {left, top, right, bottom}, this screen's.
     */
    int[] titleSlot() {
        int[] r = rectIn(title), bar = rectIn(topBar);
        int g = Ui.dp(getContext(), 2);
        return new int[]{r[0] + g, bar[1] + insetTop + g, r[2] - g, bar[3] - g};
    }

    View titleView() { return title; }

    private int[] rectIn(View v) {
        int x = 0, y = 0;
        View at = v;
        while (at != null && at != this) {
            x += at.getLeft() - (at.getParent() instanceof View ? ((View) at.getParent()).getScrollX() : 0);
            y += at.getTop() - (at.getParent() instanceof View ? ((View) at.getParent()).getScrollY() : 0);
            at = at.getParent() instanceof View ? (View) at.getParent() : null;
        }
        return new int[]{x, y, x + v.getWidth(), y + v.getHeight()};
    }

    /** One step of walking: forward (towards the subject) and to the right, in metres. The scene follows at once. */
    private void walk(double forward, double right) {
        double az = shownAz;                    // 6.19: up on the stick is up on the small map: the way you look
        double[] a = Astro.destination(line.youLat, line.youLon, az, forward);
        double[] b = Astro.destination(a[0], a[1], az + 90, right);
        // 6.32 (owner: "I wanted to get closer to my subject but I couldn't"): a metre from it, not 15
        if (!line.free && Astro.distance(b[0], b[1], line.subLat, line.subLon) < 1) return;   // never onto the subject
        line.youLat = b[0];
        line.youLon = b[1];
        if (line.free) {                        // no subject: the point it looks at walks with you
            double[] far = Astro.destination(b[0], b[1], az, 1000);
            line.subLat = far[0];
            line.subLon = far[1];
            line.panDeg = 0;
        }
        pathCenter = marksCenter = Long.MIN_VALUE;
        ruler.setPlace(line.youLat, line.youLon, line.tz);
        if (walkRuler != null) walkRuler.setPlace(line.youLat, line.youLon, line.tz);
        update();
        sayWhere();
        if (walkMap != null) {                      // the small map follows you
            headUp();
            walkMap.invalidate();
        }
    }

    /** On the small map: the line from you to the subject, the subject, and you (the pin's colour). */
    private final class WalkOverlay extends org.osmdroid.views.overlay.Overlay {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas c, org.osmdroid.views.MapView m, boolean shadow) {
            if (shadow) return;
            float k = getResources().getDisplayMetrics().density;
            android.graphics.Point a = m.getProjection().toPixels(new org.osmdroid.util.GeoPoint(line.youLat, line.youLon), null);
            android.graphics.Point b = m.getProjection().toPixels(new org.osmdroid.util.GeoPoint(line.subLat, line.subLon), null);
            // 6.19 (owner: "show my field of view"): the lens's width as a wedge from you, out past the map's edge
            double half = FrameMath.fovH(focal, portrait) / 2;
            float reach = (float) Math.hypot(m.getWidth(), m.getHeight());
            android.graphics.Path wedge = new android.graphics.Path();
            wedge.moveTo(a.x, a.y);
            float[] ends = new float[4];
            for (int i = 0; i < 2; i++) {
                double[] g = Astro.destination(line.youLat, line.youLon, shownAz + (i == 0 ? -half : half), 200);
                android.graphics.Point q = m.getProjection().toPixels(new org.osmdroid.util.GeoPoint(g[0], g[1]), null);
                double dx = q.x - a.x, dy = q.y - a.y, len = Math.max(1, Math.hypot(dx, dy));
                ends[i * 2] = (float) (a.x + dx / len * reach);
                ends[i * 2 + 1] = (float) (a.y + dy / len * reach);
                wedge.lineTo(ends[i * 2], ends[i * 2 + 1]);
            }
            wedge.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((p.accent & 0x00FFFFFF) | 0x38000000);
            c.drawPath(wedge, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * k);
            paint.setColor((p.accent & 0x00FFFFFF) | 0xCC000000);
            c.drawLine(a.x, a.y, ends[0], ends[1], paint);
            c.drawLine(a.x, a.y, ends[2], ends[3], paint);
            if (!line.free) {                       // the subject and the line to it; a view with none has only the wedge
                paint.setStrokeWidth(3 * k);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(Ui.design(getContext()) == Ui.POCKET ? (line.moon ? 0xFFAE9FFF : 0xFFF5A524) : Ui.routeGreen());   // 6.27: the body's line
                c.drawLine(a.x, a.y, b.x, b.y, paint);
                // 6.28 (critique P1-5): the main map's marks, the subject an ink dot in a white ring
                FrameView.subjectDot(c, paint, b.x, b.y, k);
            }
            // and you: 6.32 (owner: "the location pin doesn't look good"; the pin turned with the map and read as a
            // tipped teardrop) a round "you are here" mark that no turn changes, the wedge saying where you look
            youDot(c, paint, a.x, a.y, k);
        }
    }

    /**
     * The finger let go: You stands there everywhere in the app. The time stays as it is (5.20, owner: "when I move I
     * don't want the app to update the time to align, I want to move around at the same time"); the band names the
     * lined-up moment from the new spot.
     */
    private void walked() {
        moveTo(line.youLat, line.youLon);
    }

    /**
     * A joystick: push it to walk, up is the way you look (6.19; the subject's way until then), sideways is sideways. The further it is pushed, the
     * faster you go (up to a fifth of the distance a second, at least 10 m/s), so near and far both move well.
     */
    private final class Joystick extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float dx, dy;             // where the knob is, -1..1
        private boolean down;
        private final Runnable step = new Runnable() {
            @Override public void run() {
                if (!down) return;
                // metres a second at full push; 6.32: slower near the subject (1.5 m/s at a few metres), so the last
                // steps can be placed
                double d = distance();
                double speed = Math.max(Math.min(10, Math.max(1.5, d * 0.3)), Math.min(400, d * 0.2));
                walk(-dy * speed * 0.05, dx * speed * 0.05);
                postDelayed(this, 50);
            }
        };

        Joystick(Context c) {
            super(c);
            setContentDescription("Joystick: push to walk");
            setClickable(true);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f, k = getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x26FFFFFF);
            c.drawCircle(w / 2, h / 2, r - k, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * k);
            paint.setColor(0x66FFFFFF);
            c.drawCircle(w / 2, h / 2, r - k, paint);
            // the four ways, faint
            paint.setStrokeWidth(2 * k);
            float a = r * 0.72f, t = 6 * k;
            c.drawLine(w / 2 - t, h / 2 - a + t, w / 2, h / 2 - a, paint);
            c.drawLine(w / 2 + t, h / 2 - a + t, w / 2, h / 2 - a, paint);
            c.drawLine(w / 2 - t, h / 2 + a - t, w / 2, h / 2 + a, paint);
            c.drawLine(w / 2 + t, h / 2 + a - t, w / 2, h / 2 + a, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(down ? p.accent : 0xE6FFFFFF);
            c.drawCircle(w / 2 + dx * r * 0.55f, h / 2 + dy * r * 0.55f, r * 0.34f, paint);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            float r = Math.min(getWidth(), getHeight()) / 2f;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    down = true;
                    removeCallbacks(step);
                    postDelayed(step, 50);
                    // fall through: the knob goes where the finger is
                case android.view.MotionEvent.ACTION_MOVE: {
                    float x = (e.getX() - getWidth() / 2f) / (r * 0.55f), y = (e.getY() - getHeight() / 2f) / (r * 0.55f);
                    float len = (float) Math.hypot(x, y);
                    if (len > 1) { x /= len; y /= len; }
                    dx = x;
                    dy = y;
                    invalidate();
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    down = false;
                    removeCallbacks(step);
                    dx = dy = 0;
                    invalidate();
                    walked();
                    return true;
            }
            return true;
        }
    }
}
