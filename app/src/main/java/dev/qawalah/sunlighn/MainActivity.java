package dev.qawalah.sunlighn;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.Shader;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.osmdroid.tileprovider.tilesource.ITileSource;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.TilesOverlay;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * SunLighn: pick your subject, and read where to stand and when the sun and the moon sit right on that line.
 * The map is home. A sheet rises from the bottom with the answer; the Frame shows it as the camera will see it.
 * Everything is saved as you go.
 */
public class MainActivity extends Activity implements Trip.Host, PlannerScreen.Host, FrameScreen.Host, SearchScreen.Host, ComposeScreen.Host,
        HomeScreen.Host, PeopleScreen.Host, Welcome.Host {
    private static final int REQ_LOCATION = 1;
    private static final int REQ_NOTIFY = 2;
    static final int REQ_PHOTO_PLACE = 9;       // 6.53: a photo's own place, before the picker
    static final int REQ_CAMERA = 3;            // AR (3.5): the camera behind the viewfinder
    private java.util.function.Consumer<Boolean> pendingCamera;
    private java.util.function.Consumer<double[]> pendingMyLocation;   // the viewfinder's calibration asked where you are
    static final String MAP_LINE = "map"; // reminder id of a line that is not saved

    private SharedPreferences prefs;
    private Ui.Palette p;
    private FrameLayout root;
    private GeoMap map;                         // MapLibre (3D) or osmdroid (flat): GeoMap (3.15)
    private LineLayer lineOverlay;
    private android.animation.ValueAnimator dropAnim;
    private float dropT = 1f;                   // 0 = pin high above the point, 1 = on it
    private TextView credit;
    private int style;                          // index into styles
    private LinearLayout topBar;
    private MapKeys sideKeys;             // 6.23.4: wraps into a second column when the map is short
    private Ui.IconButton tiltKey;               // the 3D map's key (3.15)
    private Ui.IconButton northKey;              // north up (3.20): its needle points to north as the map turns
    private Ui.IconButton layersKey;
    private Ui.IconButton editKey;             // 6.23: Edit buildings
    private Ui.IconButton locateKey;
    private Ui.IconButton stepBack;            // 6.30: the step bar's Back, hidden on Now (a tab)
    private Sheet sheet;
    private Tutorial tutorial;
    private Tour tour;                  // 6.11: the first-shot tour over the app
    private int savesMade;              // 6.11: shots saved since the app started (the tour reads it)
    /** 6.9: the first start (Welcome, the account, Your gear), over everything until Done. */
    private Welcome welcome;
    private SettingsSheet settings;
    private Trip trip;
    private PeopleScreen people;
    private PlannerScreen planner;     // 4.2: the AI planner
    private FrameScreen frame;
    private SearchScreen search;
    private ComposeScreen compose;
    private int insetTop, insetBottom;
    private int insetLeft, insetRight;           // 5.1: the navigation bar beside the screen when the phone lies on its side
    private boolean wide;                        // 5.1: landscape: the panel beside the map, the tabs a rail
    private HomeScreen home;
    private TabBar tabs;                         // 4.1: Plan, Now, Saved, People, Settings at the foot
    private boolean tabsShown;
    private int sheetBottom = -1;
    private Flow flow = new Flow();              // where the user is: Home, or a tool and its step
    private LinearLayout stepRow, searchRow;
    private Ui.IconButton homeKey;               // 6.39: on the masthead's disc
    private TextView stepText, bodyText;
    private android.widget.ImageView bodyIcon;
    /** 4.10 (owner: "for Now default to show both"): Now shows the sun and the moon together until one is picked. */
    private boolean nowBoth = true;
    private float touchX, touchY;               // where the last touch began: a change of colours opens from there

    private GeoPoint you, subject;
    private String subjectName;                 // from the search, until the subject is moved
    private double subjectHeight;               // metres; 0 = not known
    // 5.11 (owner: "tell me the guessed height based on the info available"): where the subject's height came from
    static final String H_KIND = "kind", H_TERRAIN = "terrain", H_MAP = "map", H_OUTLINE = "outline", H_YOU = "you", H_LOOKING = "looking", H_NONE = "none";
    private String heightFrom = H_KIND;
    private int subjectKind = 3;                // into FrameMath.KINDS
    private GeoPoint backupYou, backupSubject;  // for Undo
    private PinsBefore dragBefore;
    private GeoPoint hereBefore;                 // 6.19.3: Now's place before its pin was dragged               // 6.19.3: the points before a pin was dragged, for its Undo
    private int mode;                           // 0 = sun/moon behind the subject, 1 = behind you
    private int lineSits;                       // 3.12: where the body sits on the line: 0 Any, 1 Horizon, 2 Middle, 3 On top, 4 an angle
    private float lineLo, lineHi;               // 3.18: the heights picked on the range slider (lineSits 4), degrees up
    private String mapLineId = MAP_LINE;        // the saved line's id while the map shows one, so reminders match
    private int armed;                          // which point a tap places next: 0 = Subject, 1 = You
    private GeoPoint held;                      // where the map was pressed and held, waiting for "Subject" or "You"

    private Reminders.Item pendingReminder;     // waits for the notification permission
    private Runnable pendingChanged;
    private Trip.Line pendingLine;

    private int generation;
    private Astro.Found foundSun, foundMoon;
    // 3.22 (Ali, 2026-11-20): when the chosen side never lines up, the soonest on the other side (0: none), so the
    // answer can offer it instead of a dead end
    private long otherSideMs;
    // 3.24: when every time on this line is hidden from You, the times with nothing left out, to find where along the
    // street the body clears what hides it
    private Astro.Found rawLine;
    private boolean working;
    private TimeZone tz = TimeZone.getDefault(); // the place's time zone

    private int tab;                            // 0 = Times, 1 = Day
    private long searchFrom;                    // look for moments from this day on; 0 = from now
    private int dayOffset;                      // days from today shown on the Day tab
    private long cursorMs = System.currentTimeMillis();
    private boolean dayPicked;                   // 6.40: the Day chart's time was moved by hand
    private DayChart dayChart;      // the Day chart shown (3.20: dragging the sun on the map moves its cursor)
    private long pathMs;            // 3.19.4: on All times, the moment whose day's path is drawn on the map (0: none)
    private long shotMs;                         // the moment of Your shot
    private String savedShotId;                  // Your shot as saved (its id in Saved), or null
    /** 4.23 (owner: "editing in the viewfinder saves as a new shot; it should ask if new shot or overwrite"): the saved
     *  shot this one was opened from, kept while it is changed (moved, another moment), so Save can replace it */
    private String originShotId;
    /** 4.23: what to do once Replace or New shot is chosen (Remind me, a photo) */
    private Runnable afterSaveChoice;
    private GeoPoint asideYou;                   // where You was before Where to stand / Build the shot took it off
    private boolean retimeShot;                  // You moved on Your shot: Your shot takes the new soonest moment
    private boolean walkedNote;                  // You walked in the viewfinder (5.20): the time stays; the bar says when it lines up
    private ComposeScreen keptCompose;           // Build it, kept as it was left while Your shot shows
    private String keptComposeKey;
    private boolean pendingSetYou;
    private boolean drone;                      // a drone can be anywhere: nothing is ruled out
    private Astro.Near nearSun, nearMoon;       // the closest each comes to a line it never crosses

    // One day of sun and moon, for the Day tab and for drawing it on the map.
    private static final int DAY_N = 145;       // every 10 minutes
    private long dayStart, dayEnd;
    private final double[] sunAlt = new double[DAY_N], sunAz = new double[DAY_N];
    private final double[] moonAlt = new double[DAY_N], moonAz = new double[DAY_N];
    private List<Astro.Hit> sunHits, moonHits;
    private LinearLayout body;                  // what the sheet shows under the tabs
    private double focal = 35;
    private boolean portrait;
    private TextView sunRead, moonRead;
    private Ui.GlyphView moonReadGlyph;

    // The bar that says what just happened, with a way back.
    private LinearLayout snack;
    private final Runnable hideSnack = () -> { if (snack != null) snack.setVisibility(View.GONE); uncoverTitle(); held = null; if (map != null) map.redraw(); };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLog.install(this);                   // 3.19.1: the next crash is written down and shown at the next start
        prefs = getSharedPreferences("sunlighn", MODE_PRIVATE);
        UserBuildings.load(this);
        p = new Ui.Palette(this);
        nowBoth = prefs.getBoolean("now_both", true);

        // Tiles are cached in the app's own cache folder, so no storage permission is needed.
        org.osmdroid.config.IConfigurationProvider cfg = org.osmdroid.config.Configuration.getInstance();
        cfg.load(getApplicationContext(), getSharedPreferences("osmdroid", MODE_PRIVATE));
        cfg.setUserAgentValue(Places.USER_AGENT);   // 3.27: names SunWhere, which the MapTiler key requires
        File base = new File(getCacheDir(), "osmdroid");
        cfg.setOsmdroidBasePath(base);
        cfg.setOsmdroidTileCache(new File(base, "tiles"));

        applyTurning();                           // 5.1: turns with the phone, unless Settings keeps it upright
        setupWindow();
        root = new FrameLayout(this);
        root.setBackgroundColor(p.bg);
        setContentView(root);

        Trip.migrate(this);                       // 2.1 lines and planned shoots become shots, once
        buildMap();
        buildChrome();
        loadState();
        refresh();
        // The app opens on Home; Continue takes the user back. A restart of the screen itself (dark mode switching
        // at sunset, a theme change) goes straight back to the step the user was on.
        if (savedInstanceState != null && savedInstanceState.getBoolean("in_tool")) {
            // 6.40: the question and a path with no point yet write no route: the step itself is in the saved state
            String route = savedInstanceState.getString("route");
            if (savedInstanceState.getBoolean("in_hand")) holdShot();
            if (route != null && (inHand != null || Flow.decode(route).tool == Flow.ONE)) {
                flow = Flow.decode(route);
                enterStep();
            } else continueTool();
            // 3.23 (sweep S8, S9): a restart keeps where Back goes from a shot opened in Saved, and the viewfinder open
            fromSaved = savedInstanceState.getBoolean("from_saved") && flow.current() == Flow.SHOT;
            if (flow.current() != Flow.SHOT && savedInstanceState.getSerializable("edit_held") instanceof java.util.HashMap) {
                @SuppressWarnings("unchecked") java.util.HashMap<String, Object> held =
                        (java.util.HashMap<String, Object>) savedInstanceState.getSerializable("edit_held");
                editHeld = held;                   // 6.47
                flow.edit = true;
                updateStepBar();
            }
            fromTodo = prefs.getString("from_todo", null);
            fromPeople = prefs.getBoolean("from_people", false) && flow.tool != Flow.HOME;   // 5.12         // 4.27.1: Back still goes to the trip of To plan
            if (savedInstanceState.getBoolean("frame")) {
                final long at = savedInstanceState.getLong("frame_ms", 0);
                root.post(() -> { if (flow.current() == Flow.SHOT) showFrame(at > 0 ? at : shotMs); });
            } else if (System.currentTimeMillis() - savedInstanceState.getLong("saved_at", 0) > 60_000L) {
                // 4.16 (Ali: the app reopened inside a tool with no hint): Android brought the screen back after a while
                root.post(() -> say("Back where you left off: " + Flow.toolName(flow.tool) + ", " + flow.stepTitle() + ".",
                        "Home", this::closeTool));
            }
        } else if (savedInstanceState != null && savedInstanceState.getBoolean("now")) {
            here = load("here");
            if (here == null) here = you;
            flow.start(Flow.NOW);
            enterStep();
            fetchHere();
            // 3.25 (phase 3 B-16): the camera view open on Now comes back too, at its time
            if (savedInstanceState.getBoolean("frame")) {
                final long at = savedInstanceState.getLong("frame_ms", 0);
                root.post(() -> {
                    if (flow.current() != Flow.HERE) return;
                    if (at > 0) cursorMs = at;
                    showNowFrame();
                });
            }
        } else showHome();

        // 6.28 (audit P1-4): Android 13 and later call Back through this callback (the manifest opts in, so a later
        // targetSdk cannot make Back leave the app from every screen); older phones still call onBackPressed. Both run
        // the same Back, which on Home lets the system do its own (the task goes back).
        // 6.29: on Home with nothing over it Back leaves the app, so the callback steps aside there and Android plays
        // its own predictive back (the peek at the launcher); it comes back as soon as anything opens over Home.
        if (Build.VERSION.SDK_INT >= 33) {
            updateBackCallback();
            getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(this::updateBackCallback);
        }
        if (savedInstanceState != null) {
            photoShot = savedInstanceState.getString("photo_shot");
            publishAfterPhoto = savedInstanceState.getBoolean("photo_publish");
            pictureFor = savedInstanceState.getString("picture_for");
        }
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            insetTop = insets.getSystemWindowInsetTop();
            insetBottom = insets.getSystemWindowInsetBottom();
            insetLeft = insets.getSystemWindowInsetLeft();
            insetRight = insets.getSystemWindowInsetRight();
            // 6.28 (audit P2-7): the camera cut-out too, so the rail or the panel never sits under a punch-hole on a
            // phone held sideways (the system bars' insets leave it out there); the keyboard stays in the bottom
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                insetTop = b.top;
                insetLeft = b.left;
                insetRight = b.right;
                insetBottom = Math.max(b.bottom, ime.bottom);
            } else if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                android.view.DisplayCutout cut = insets.getDisplayCutout();
                insetTop = Math.max(insetTop, cut.getSafeInsetTop());
                insetLeft = Math.max(insetLeft, cut.getSafeInsetLeft());
                insetRight = Math.max(insetRight, cut.getSafeInsetRight());
            }
            applyInsets();
            return insets;
        });
        // 5.1.2: the panel, the pages and Home are sized from the root's width, which is the old one while a resized
        // window (split screen dragged, a fold opened) is still being laid out: size them again once it has changed
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol && or - ol > 0) v.post(() -> {
                applyInsets();
                squeezeMap();
                refitMap();
            });
        });

        if (GeoMap.fellBack(this)) {
            say("The 3D map could not start on this phone: the flat map is back. Settings, 3D map, to try again.");
        }
        if (savedInstanceState != null && savedInstanceState.getBoolean("settings")) showSettings();
        else if (Welcome.due(this)) showWelcome();          // 6.9: a fresh install is set up first, then the overview
        else if (!prefs.getBoolean("tutorial_done", false)) showTutorial();
        Reveal.resume(root);                      // a theme or accent change: the new colours open from the finger
        if (savedInstanceState == null || savedInstanceState.getBoolean("link_held")) root.post(() -> handleLink(getIntent()));   // opened by a shared shot's link
        root.post(() -> CrashLog.show(this));     // what stopped the app last time, if anything
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLink(intent);
    }

    // ---- sharing a shot by a link (3.18) ----

    /** 6.40: a link or a tap that came while the first start (or a guide) covers the app waits until that is done. */
    private android.content.Intent heldLink;

    private boolean firstStart() { return welcome != null || tutorial != null || !prefs.getBoolean("tutorial_done", false); }

    private void followHeldLink() {
        if (heldLink == null || firstStart()) return;
        android.content.Intent i = heldLink;
        heldLink = null;
        handleLink(i);
    }

    /** What lies over the tabs' pages goes, so that what a link opens is seen; a planner goes without its own way back. */
    private void clearForLink() {
        while (PickSheet.closeTop(this) || OverPage.closeTop(this)) { /* whatever lay over the app */ }
        if (editing) stopEditing();
        if (mapLook != null) closeMapLook();
        closeSearch();
        if (frame != null) closeFrame();
        if (planner != null) {
            prefs.edit().remove("plan_from_shot").remove("plan_replace").apply();
            closePlanner();
        }
    }

    /** 6.40: where a notification leads: a saved shot, a trip's book, a guide, the bell's page in People. */
    void openFrom(String go, String id) {
        clearForLink();
        if ("shot".equals(go)) {
            for (Trip.Line l : Trip.loadLines(this)) if (l.id.equals(id)) {
                closePeople();
                closeSettings();
                openShot(l);
                return;
            }
        } else if ("trip".equals(go)) {
            if (id != null && !id.isEmpty()) {
                onTab(TabBar.PLAN);
                prefs.edit().putInt("saved_tab3", 1).putBoolean("trip_reading", true).putString("trip_pick", id).apply();
                showTrip();
                updateTabs();
            } else onTab(TabBar.SAVED);
        } else if ("guide".equals(go)) showGuide(id);
        else if ("activity".equals(go)) {
            onTab(TabBar.PEOPLE);
            if (people != null) people.openActivity();
        }
    }

    /** A link to a shot, or a .sunwhere file (3.28), opened the app: say what it holds and offer to save it. */
    private void handleLink(android.content.Intent intent) {
        if (intent == null) return;
        if (firstStart()) {
            if (intent.hasExtra("go") || intent.getData() != null || android.content.Intent.ACTION_SEND.equals(intent.getAction())) heldLink = intent;
            return;
        }
        if (intent.hasExtra("go")) {                            // 6.40: a notification's tap
            String go = intent.getStringExtra("go"), id = intent.getStringExtra("id");
            intent.removeExtra("go");
            openFrom(go, id);
            return;
        }
        if (android.content.Intent.ACTION_SEND.equals(intent.getAction())) {     // 6.8: Google Maps' Share
            String text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT);
            intent.removeExtra(android.content.Intent.EXTRA_TEXT);
            intent.setAction(null);
            if (text != null) openMapsLink(text);
            return;
        }
        if (!android.content.Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData() == null) return;
        android.net.Uri u = intent.getData();
        intent.setData(null);                                   // once: a restart does not ask again
        String scheme = u.getScheme();
        if ("geo".equals(scheme) || Places.mapsLink(u.toString()) != null) {
            openMapsLink(u.toString());
            return;
        }
        if ("content".equals(scheme) || "file".equals(scheme)) {
            openShotFile(u);
            return;
        }
        // 6.40: a guide's or a person's page on the server, or its key "Open in SunWhere": in the app
        java.util.List<String> path = u.getPathSegments();
        boolean web = "https".equals(scheme) && path.size() > 1;
        String guide = "sunwhere".equals(scheme) && "guide".equals(u.getHost()) ? u.getQueryParameter("id") : web && path.get(0).equals("g") ? path.get(1) : null;
        String who = "sunwhere".equals(scheme) && "person".equals(u.getHost()) ? u.getQueryParameter("h") : web && path.get(0).equals("u") ? path.get(1) : null;
        if (guide != null || who != null) {
            clearForLink();
            if (guide != null) showGuide(guide);
            else {
                onTab(TabBar.PEOPLE);
                if (people != null) people.openPersonBy(who.replace("@", ""));
            }
            return;
        }
        String id = ShotLink.idOf(u);
        if (id != null) {
            openShortLink(id);
            return;
        }
        Trip.Line l = ShotLink.decode(ShotLink.codeOf(u));
        if (l == null) {
            say("That link does not hold a shot SunWhere can open.");
            return;
        }
        offerShots(java.util.Collections.singletonList(l));
    }

    /**
     * 6.8 (owner: "open Google Maps links"): a place from Google Maps (shared, tapped, or a geo: address). The link is
     * read (a short one followed), then asked what it is: here on a step that asks for a point, your subject, or where
     * you will stand.
     */
    private void openMapsLink(String text) {
        if (Places.mapsLink(text) == null) {
            say("That is not a Google Maps link. Share a place from Google Maps to open it here.");
            return;
        }
        say("Reading the Google Maps link…");
        double[] near = searchNear();
        new Thread(() -> {
            Places.Place got = Places.fromLink(text, near);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (got == null) {
                    say("That link could not be read. Check the connection, or copy the address into the search.");
                    return;
                }
                offerPlace(got);
            });
        }).start();
    }

    private void offerPlace(Places.Place place) {
        int at = flow.current();
        boolean asks = frame == null && (at == Flow.SUBJECT || at == Flow.YOU) && flow.tool != Flow.HOME;
        java.util.List<String> keys = new java.util.ArrayList<>();
        java.util.List<Runnable> runs = new java.util.ArrayList<>();
        if (asks) {
            boolean asYou = at == Flow.YOU;
            keys.add(asYou ? "Stand here (this step)" : flow.tool == Flow.LINE ? "The far end (this step)" : "Your subject (this step)");
            runs.add(() -> placePicked(place, asYou));
        }
        keys.add("Photograph it: your subject");
        runs.add(() -> startWith(place, false));
        keys.add("Stand there and look around");
        runs.add(() -> startWith(place, true));
        new android.app.AlertDialog.Builder(this, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle(place.name)
                .setItems(keys.toArray(new String[0]), (d, w) -> runs.get(w).run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** The Shot planner from a link's place: A subject (Your subject set), or Where I'll stand (the spot set). */
    private void startWith(Places.Place place, boolean stand) {
        if (frame != null) closeFrame();
        closeSearch();
        if (planner != null) {                     // straight to the path: not back to a trip or a shot
            prefs.edit().remove("plan_from_shot").remove("plan_replace").apply();
            closePlanner();
        }
        closeSettings();
        closePeople();
        closeTrip();
        setFromPeople(false);
        hideHome();
        startTool(Flow.ONE);
        branchTo(stand ? Flow.STAND : Flow.FIND, stand ? Flow.YOU : Flow.SUBJECT);
        placePicked(place, stand);
        updateTabs();
    }

    private static final int PICK_FILE = 41;

    /** A .sunwhere file: every shot in it, offered to save (3.28). */
    private void openShotFile(android.net.Uri u) {
        String text = ShotFile.read(this, u);
        java.util.List<Trip.Line> shots = ShotFile.parse(text);
        if (shots.isEmpty()) {
            say(text == null ? "That file could not be read." : "That file does not hold a shot SunWhere can open.");
            return;
        }
        offerShots(shots);
    }

    /** Saved, Open a file: the phone's file picker; the file chosen is read like one opened from a chat. */
    @Override public void openFile() {
        android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            startActivityForResult(pick, PICK_FILE);
        } catch (android.content.ActivityNotFoundException e) {
            say("No app on this phone can pick a file.");
        }
    }

    static final int PICK_PICTURE = 48;
    private java.util.function.Consumer<android.net.Uri> pictureChosen;

    /** 5.23: People, your avatar: the phone's picker for one picture (no permission: the system's screen picks). */
    private String pictureFor;       // what it is for, when the page that asked is gone: "shot:ID", "guide:ID", "avatar"

    @Override public void pickPicture(String what, java.util.function.Consumer<android.net.Uri> got) {
        pictureFor = what;
        android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("image/*");
        pictureChosen = got;
        try {
            startActivityForResult(pick, PICK_PICTURE);
        } catch (android.content.ActivityNotFoundException e) {
            pictureChosen = null;
            say("No app on this phone can pick a picture.");
        }
    }

    // ---- 6.53, From a photo (owner: "recalculate the shot based on the photo I have taken") ----

    /** The page as it was when its shot was opened: Back from the shot comes back to it. */
    private PhotoPage.State photoRead;
    private boolean fromPhoto;

    /** The Shot planner's A photo: Android is asked for the photos' own places first (it takes them out otherwise). */
    private void readPhoto() {
        java.util.List<String> want = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29 && checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("photo_place_asked", false)) {
            want.add(Manifest.permission.ACCESS_MEDIA_LOCATION);
            want.add(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE);
            if (Build.VERSION.SDK_INT >= 34) want.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        }
        if (want.isEmpty()) {
            pickPhotoToRead();
            return;
        }
        prefs.edit().putBoolean("photo_place_asked", true).apply();
        why("Android hides a photo's place unless you allow photos. SunWhere reads only the one you choose.");
        requestPermissions(want.toArray(new String[0]), REQ_PHOTO_PLACE);
    }

    private void pickPhotoToRead() { pickPicture("read:", this::photoToRead); }

    private void photoToRead(android.net.Uri uri) {
        say("Reading your photo…");
        new Thread(() -> {
            PhotoPage.State st = PhotoPage.read(this, uri);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                hideSnack.run();
                if (st == null) say("This photo could not be opened. Choose another.");
                else showPhotoPage(st);
            });
        }, "photo-read").start();
    }

    void showPhotoPage(PhotoPage.State st) {
        PhotoPage.show(this, p, st, new PhotoPage.Host() {
            @Override public void styleMap(MapView m) { MainActivity.this.styleMap(m); }
            @Override public double[] mapNow() {
                GeoPoint c = map.center();
                return new double[]{c.getLatitude(), c.getLongitude(), map.zoom()};
            }
            @Override public boolean online() { return MainActivity.this.online(); }
            @Override public void openPhotoShot(PhotoPage.State s) {
                photoRead = s;
                portrait = s.shot.portrait();
                openShot(s.shot.line());
                fromSaved = false;
                fromPhoto = true;
                updateStepBar();
            }
        });
    }

    /** Back from a photo's shot: the page it was read on, over the question it was asked from. */
    private void backToPhoto() {
        fromPhoto = false;
        PhotoPage.State st = photoRead;
        startTool(Flow.ONE);
        if (st != null) showPhotoPage(st);
    }

    // ---- voice typing for the AI planner (4.5) ----

    static final int REQ_SPEECH = 47;
    private java.util.function.Consumer<String> heard;

    /** The phone's own voice typing (no microphone permission of ours: the system's screen listens). */
    @Override public void listen(String prompt, java.util.function.Consumer<String> got) {
        android.content.Intent i = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, prompt)
                .putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        heard = got;
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            heard = null;
            say("Voice typing is not on this phone. Turn on a voice keyboard (speech services) in Android's settings.");
        }
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQ_SPEECH) {
            java.util.function.Consumer<String> got = heard;
            heard = null;
            java.util.ArrayList<String> words = data == null ? null
                    : data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (result == RESULT_OK && got != null && words != null && !words.isEmpty()) got.accept(words.get(0));
            else if (result == RESULT_OK) say("Nothing was heard. Try again, closer to the phone.");
            return;
        }
        if (request == PICK_PICTURE) {
            java.util.function.Consumer<android.net.Uri> got = pictureChosen;
            String what = pictureFor;
            pictureChosen = null;
            pictureFor = null;
            if (result != RESULT_OK || data == null || data.getData() == null) return;
            if (got != null) got.accept(data.getData());
            else if (what != null) root.post(() -> pictureCame(what, data.getData()));
            return;
        }
        if (request == PICK_FILE && result == RESULT_OK && data != null && data.getData() != null) openShotFile(data.getData());
        if (request == PICK_PHOTO && result == RESULT_OK && data != null && data.getData() != null && photoShot != null) {
            addPhoto(photoShot, data.getData());
        }
    }


    /** 6.40: the screen was made anew while the picture was picked: it goes where it was for. */
    private void pictureCame(String what, android.net.Uri uri) {
        String id = what.substring(what.indexOf(':') + 1);
        if (what.startsWith("shot:")) {
            publishAfterPhoto = true;
            addPhoto(id, uri);
        } else if (what.startsWith("read:")) photoToRead(uri);
        else if (what.startsWith("guide:")) publishHost.addToGuide(id, uri);
        else {
            onTab(TabBar.PEOPLE);
            if (people != null) people.putAvatar(uri);
        }
    }
    /** Saved, Send as file: these shots in one .sunwhere file. */
    @Override public void sendShots(java.util.List<Trip.Line> shots) {
        if (shots.isEmpty()) {
            say("Nothing saved to send yet.");
            return;
        }
        if (!ShotFile.send(this, shots)) say("The file could not be made or sent from this phone.");
    }

    /** 6.41: a short address: what it holds is asked of the server; one shot opens, several are offered as a trip. */
    private void openShortLink(String id) {
        say("Opening the link…");
        new Thread(() -> {
            org.json.JSONObject got = null;
            boolean offline = false;
            try {
                got = ShotLink.open(this, id);
            } catch (java.io.IOException e) {
                offline = true;
            }
            final org.json.JSONObject g = got;
            final boolean none = offline;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                hideSnack.run();
                for (int i = 0; g != null && g.optJSONArray("shots") != null && i < g.optJSONArray("shots").length(); i++) {
                    org.json.JSONObject s = g.optJSONArray("shots").optJSONObject(i);        // the place's time, as the chat and the page say it
                    Trip.Line l = s == null || s.optString("zone").isEmpty() ? null : ShotLink.decode(s.optString("code"));
                    java.util.TimeZone z = l == null ? null : java.util.TimeZone.getTimeZone(s.optString("zone"));
                    if (z != null && (!"GMT".equals(z.getID()) || "GMT".equals(s.optString("zone")))) Zones.remember(this, l.subLat, l.subLon, z);
                }
                java.util.List<Trip.Line> shots = g == null ? java.util.Collections.emptyList() : FeedMedia.shots(g);
                if (shots.isEmpty()) say(none ? "This link needs a network. Tap it again when you have one." : "That link does not hold a shot SunWhere can open.");
                else if (shots.size() == 1) offerShots(shots);
                else offerTrip(g, shots);
            });
        }).start();
    }

    @Override public void learnZones(java.util.List<Trip.Line> shots, Runnable found) {
        java.util.List<Trip.Line> ask = new java.util.ArrayList<>();
        for (Trip.Line l : shots) if (!Zones.known(this, l.subLat, l.subLon)) ask.add(l);
        if (ask.isEmpty() || !online()) return;
        new Thread(() -> {
            boolean any = false;
            for (Trip.Line l : ask) {
                if (Zones.known(this, l.subLat, l.subLon)) continue;       // one nearby has just been learnt
                if (Zones.fetchNow(this, l.subLat, l.subLon) == null) break;   // no answer: another time
                any = true;
            }
            if (any) runOnUiThread(() -> { if (!isFinishing()) found.run(); });
        }, "zones").start();
    }

    private void offerTrip(org.json.JSONObject g, java.util.List<Trip.Line> shots) {
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < shots.size() && i < 8; i++) {
            Trip.Line l = shots.get(i);
            names.append(Fmt.whenShort(this, l.timeMs, Zones.of(this, l.subLat, l.subLon))).append(" · ")
                    .append(l.name == null || l.name.isEmpty() ? "Shot" : l.name).append('\n');
        }
        if (shots.size() > 8) names.append("and ").append(shots.size() - 8).append(" more\n");
        String title = g.optString("title");
        new android.app.AlertDialog.Builder(this, dlg())
                .setTitle("A trip sent to you")          // 6.43 (a blind run: a name over a list did not say what it was)
                .setMessage((title.isEmpty() ? "" : title + " · ") + shots.size() + " shots\n\n" + names.toString().trim())
                .setPositiveButton("Save the trip", (d, w) -> saveGuide(g))
                .setNegativeButton("Not now", null)
                .show();
    }

    /** 6.43 (a blind run: a friend's shot opened as "Your shot"): this one came by a link or a file. */
    private boolean sentShot;

    /** One shot opens as Your shot; several: offer to save them all. */
    private void offerShots(java.util.List<Trip.Line> shots) {
        if (shots.size() == 1) {
            Trip.Line l = shots.get(0);
            // 6.41 (as a guide's shot since 5.4.2, owner: "u are asking to save a shot before I see"): seen first, Save is there
            clearForLink();
            Trip.Line twin = sameSaved(l);
            openShot(twin != null ? twin : l);
            sentShot = twin == null;
            updateStepBar();
            return;
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < shots.size() && i < 8; i++) {
            Trip.Line l = shots.get(i);
            names.append(l.moon ? "Moon · " : "Sun · ").append(l.name == null || l.name.isEmpty() ? "Shot" : l.name).append('\n');
        }
        if (shots.size() > 8) names.append("and ").append(shots.size() - 8).append(" more\n");
        new android.app.AlertDialog.Builder(this, dlg())
                .setTitle(shots.size() + " shared shots")
                .setMessage(names + "\nSave them to your shots?")
                .setPositiveButton("Save all", (d, w) -> {
                    for (Trip.Line l : shots) if (sameSaved(l) == null) Trip.addShot(this, l);
                    if (trip != null) trip.reload();
                    say(shots.size() + " shots saved. They are in Saved.");
                })
                .setNegativeButton("Not now", null)
                .show();
    }

    /** Share on Your shot: the moment in words, and the link that opens it on the other phone. */
    private void shareShot() {
        Trip.Line onMap = mapLine();
        if (onMap == null) return;
        Trip.Line have = savedShot();
        Trip.Line d = new Trip.Line("share", have != null ? have.name : subjectName == null ? "" : subjectName,
                onMap.youLat, onMap.youLon, onMap.subLat, onMap.subLon, mode);
        d.height = heightToSave();
        d.kind = subjectKind;
        d.timeMs = shotMs;
        d.moon = flow.moon;
        d.subjectName = subjectName;
        d.panDeg = shotPan;
        d.pitch = shotPitch;
        // 3.28: a link (text) or a .sunwhere file, which the other phone opens with no network.
        // 6.39 (Ali: "five options with long names and no hint which one leaves the phone"): the app's own list, as every other
        // choice: an icon, a name and one line each, the usual one first
        String[] pub = publishItem();
        PickSheet.open(this, p, "Share this shot", new String[]{"Send to someone", "Share as a picture", pub[0], "Send as a file"},
                new String[]{"A link that opens this shot", "For Instagram, X and the rest", pub[1], "Works without a network"}, null,
                new Ui.Icon[]{Ui.Icon.SEND, Ui.Icon.PHOTO, Ui.Icon.GLOBE, Ui.Icon.FILE}, null, -1, which -> {
                    if (which == 2) publishDialog();     // 4.0: Publish lives in Share (it was its own row on Your shot)
                    else if (which == 1) shareCardNow(d, headline(d, tz) + "\nPlanned with SunWhere");
                    else if (which == 3) {
                        if (!ShotFile.send(this, java.util.Collections.singletonList(d)))
                            say("The file could not be made or sent from this phone.");
                    } else sendLink("", headline(d, tz) + standWords(d), java.util.Collections.singletonList(d), this::shareText);
                });
    }

    /** "Sunset behind Big Ben", then "Saturday, Nov 28 at 5:12 PM" (with its zone's name when it is not the phone's). */
    private String headline(Trip.Line d, java.util.TimeZone zone) {
        String at = d.subjectName != null && !d.subjectName.isEmpty() ? d.subjectName : d.name == null || d.name.isEmpty() ? "the subject" : d.name;
        if (d.timeMs <= 0) return (d.moon ? "The moon" : "The sun") + " behind " + at;
        double[] a = d.moon ? Astro.moon(d.timeMs, d.youLat, d.youLon) : Astro.sun(d.timeMs, d.youLat, d.youLon);
        double[] b = d.moon ? Astro.moon(d.timeMs + 300_000, d.youLat, d.youLon) : Astro.sun(d.timeMs + 300_000, d.youLat, d.youLon);
        boolean here = zone.getOffset(d.timeMs) == java.util.TimeZone.getDefault().getOffset(d.timeMs);
        return Fmt.side(d.moon, b[1] > a[1], a[1]) + (d.mode == 0 ? " behind " : " on ") + at + "\n" + Fmt.date(this, d.timeMs, zone) + " at "
                + Fmt.time(this, d.timeMs, zone) + (here ? "" : " (" + Fmt.zoneName(zone) + ")");
    }

    /** 6.43 (a blind run: "the text does not say where"): "\nStand 710 m NE of Big Ben", the server's own words. */
    private static String standWords(Trip.Line d) {
        String at = d.subjectName != null && !d.subjectName.isEmpty() ? d.subjectName : d.name == null || d.name.isEmpty() ? "the subject" : d.name;
        return "\nStand " + Fmt.distance(Astro.distance(d.youLat, d.youLon, d.subLat, d.subLon)) + " "
                + Astro.compass(Astro.bearing(d.subLat, d.subLon, d.youLat, d.youLon)) + " of " + at;
    }

    /** The words with a short address under them (6.41); the long one, which needs no server, when there is no network. */
    private void sendLink(String trip, String words, java.util.List<Trip.Line> shots, java.util.function.Consumer<String> go) {
        Trip.Line one = shots.get(0);
        String title = shots.size() > 1 ? trip : one.subjectName != null && !one.subjectName.isEmpty() ? one.subjectName : one.name == null ? "" : one.name;
        say("Making the link…");
        new Thread(() -> {
            String url = ShotLink.make(this, title, shots);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                hideSnack.run();
                if (url == null && shots.size() > 1) say("A trip's link needs a network. Send it as a file instead.");
                else go.accept(words + "\n" + (url != null ? url : ShotLink.url(one)));
            });
        }).start();
    }

    /** Trip, Send to someone (6.41): the whole trip in one short link. */
    @Override public void sendTrip(java.util.List<Trip.Line> shots, String name, String dates) {
        java.util.List<Trip.Line> timed = new java.util.ArrayList<>();
        for (Trip.Line l : shots) if (l.timeMs > 0 && !l.todo && timed.size() < 20) timed.add(l);
        if (timed.isEmpty()) {
            say("None of this trip's shots has a time yet: save some first.");
            return;
        }
        String title = ShareCard.withoutDates(name, dates);
        if (timed.size() == 1) sendLink("", headline(timed.get(0), Zones.of(this, timed.get(0).subLat, timed.get(0).subLon)) + standWords(timed.get(0)), timed, this::shareText);
        else sendLink(title, title + ": " + timed.size() + " shots, " + dates, timed, this::shareText);
    }

    /** 6.41 (audit: the viewfinder's Send to someone sent a map address and numbers): the same words and link as Your shot's. */
    @Override public void shareWords(long ms, boolean moon, double panDeg, double pitch, java.util.function.Consumer<String> go) {
        Trip.Line onMap = mapLine();
        if (onMap == null) return;
        Trip.Line d = new Trip.Line("share", subjectName == null ? "" : subjectName, onMap.youLat, onMap.youLon, onMap.subLat, onMap.subLon, mode);
        d.height = heightToSave();
        d.kind = subjectKind;
        d.timeMs = ms;
        d.moon = moon;
        d.subjectName = subjectName;
        d.panDeg = panDeg;
        d.pitch = pitch;
        sendLink("", headline(d, tz) + standWords(d), java.util.Collections.singletonList(d), go);
    }

    /** Share's fourth choice: publish online, or (once up or waiting) change it or take it down. */
    private String[] publishItem() {
        Trip.Line have = savedShot();
        if (have != null && Social.waiting(this, have.id)) return new String[]{"Publish online", "Waiting for a network"};
        if (have != null && Social.published(this, have.id)) return new String[]{"Published online", "Edit or take down"};
        return new String[]{"Publish online", "Your photo, your words, who sees it"};
    }

    private void shareText(String words) {
        try {
            startActivity(Ui.chooser(this, new android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, words), "Share this shot"));
        } catch (android.content.ActivityNotFoundException e) {
            say("No app on this phone can share text.");
        }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            touchX = ev.getX();
            touchY = ev.getY();
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("settings", settings != null);   // a theme change restarts the screen; keep the sheet open
        out.putBoolean("in_tool", home == null && flow.tool != Flow.HOME && flow.tool != Flow.NOW);
        out.putString("route", flow.encode());
        out.putBoolean("in_hand", inHand != null);
        if (editHeld != null) out.putSerializable("edit_held", editHeld);   // 6.47: Back still undoes the edit
        out.putBoolean("now", home == null && flow.tool == Flow.NOW);   // 3.24: a restart keeps Now open
        out.putBoolean("from_saved", fromSaved);
        out.putLong("saved_at", System.currentTimeMillis());   // 4.16: a restart after a while says where it is
        out.putBoolean("frame", frame != null);
        out.putLong("frame_ms", frame != null ? frame.time() : 0);
        out.putBoolean("link_held", heldLink != null);
        out.putString("photo_shot", photoShot);          // 6.40: the phone may let go of the app while a photo is picked
        out.putBoolean("photo_publish", publishAfterPhoto);
        out.putString("picture_for", pictureFor);
    }

    // ---- window ----

    @SuppressWarnings("deprecation")
    private void setupWindow() {
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!p.night && frame == null) {   // the viewfinder is always dark: light icons there (3.23, B-19)
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void applyInsets() {
        int s = Ui.dp(this, 12);
        wide = Ui.wide(this);
        // 5.1: the navigation bar (and a camera cut-out) beside the screen in landscape: nothing goes under it
        if (root.getPaddingLeft() != insetLeft || root.getPaddingRight() != insetRight)
            root.setPadding(insetLeft, 0, insetRight, 0);
        applyShape();
        int below = (masthead() ? 0 : insetTop + s) + (topBar.getHeight() > 0 ? topBar.getHeight() : Ui.dp(this, 105));
        if (sheet != null) sheet.setTopLimit(masthead() && topBar.getHeight() > 0 ? topBar.getHeight() - Ui.dp(this, 1) : 0);
        FrameLayout.LayoutParams sk = (FrameLayout.LayoutParams) sideKeys.getLayoutParams();
        int keysTop = wide ? insetTop + s : below + s;    // landscape: the step bar is over the panel, not the map
        if (editing && editCard != null) keysTop = editHeadH() + s;   // 6.30: under the edit screen's head
        if (sk.topMargin != keysTop) {
            sk.topMargin = keysTop;
            sideKeys.setLayoutParams(sk);
            fitKeys(keysWant);
        }
        map.redraw();
        sheetBottom = -1;
        if (tabs != null) tabs.setInsetBottom(insetBottom);
        applyBottoms();                            // Home, Settings, Saved, People and the sheet: above the tabs too
        if (tutorial != null) tutorial.setInsets(insetTop, insetBottom);
        if (welcome != null) welcome.setInsets(insetTop, insetBottom);
        if (planner != null) planner.setInsets(insetTop, insetBottom);   // 4.2: the tabs step aside over it
        if (frame != null) frame.setInsets(insetTop, insetBottom);
        if (search != null) search.setInsets(insetTop, insetBottom);
        if (compose != null) compose.setInsets(insetTop, insetBottom);
        fitPages();
    }

    // ---- landscape (5.1) ----

    /**
     * 5.1 (owner: "I want a landscape mode, a proper one"): the phone turned on its side. Nothing is restarted (the map,
     * a plan being made and what is typed stay); the same views are laid out again for the new shape.
     */
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (root == null) return;
        boolean was = wide;
        wide = Ui.wide(this);
        // 5.1.2: a window resized (split screen, a freeform window, a fold opened) can change its size without its shape
        boolean resized = c.screenWidthDp != lastWidthDp;
        lastWidthDp = c.screenWidthDp;
        applyInsets();
        if (home != null && (was != wide || resized)) home.relayout();
        if (frame != null) frame.relayout();
        if (compose != null) compose.relayout();
        if (keptCompose != null && keptCompose != compose) keptCompose.relayout();
        if (tutorial != null) tutorial.relayout();
        if (welcome != null) welcome.relayout();
        // 5.30 (phone audit of 5.26: the trip's book took about 4 s to turn): its covers fit the width, laid out again from what
        // it holds; reloading worked every moment out again first and showed the book only when that was done
        if (trip != null && (was != wide || resized)) root.post(() -> { if (trip != null) trip.relayout(); });
        root.post(() -> {
            squeezeMap();
            refitMap();
            placeSnack();
        });
    }

    private int lastWidthDp;

    /**
     * The screen as the user chose in Settings: turning with the phone (its rotation lock), or upright. 5.1.2: upright
     * only on a phone; a tablet, a fold opened or a window shared with another app always follows its own shape.
     */
    void applyTurning() {
        boolean upright = prefs.getBoolean("portrait_only", false) && !Ui.tablet(this);
        setRequestedOrientation(upright ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
    }

    /** The rail's width: the tabs down the left edge, in landscape while they show. */
    private int railW() { return wide && tabsShown ? Ui.dp(this, TabBar.RAIL_DP) : 0; }

    /** The room across the screen, inside the navigation bar. */
    private int roomW() {
        int w = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
        return w - root.getPaddingLeft() - root.getPaddingRight();
    }

    /** Landscape: the width of the column on the left (the step bar over the panel); the map takes the rest. */
    private int panelW() {
        int w = roomW() - railW();
        int lo = Ui.dp(this, 340), hi = Ui.dp(this, 460);
        return Math.max(Math.min(lo, w / 2), Math.min(hi, Math.round(w * 0.46f)));
    }

    /** 6.28 (owner: "make the tools look like Home"): Pocket map's step bar is a masthead across the top, upright. */
    private boolean masthead() { return p.pocketLike() && !wide; }
    private Ui.Masthead mastBg;
    private int mastEnd;                         // the room the disc takes at the row's end
    private boolean mastOn;

    /** The step bar as a masthead (paper, a rule under it, Home's disc in the corner) or as a card over the map. */
    private void styleBar(boolean mast) {
        if (mastBg == null) mastBg = new Ui.Masthead(this, p);
        mastBg.top = insetTop;
        if (mast != mastOn || topBar.getBackground() == null) {
            mastOn = mast;
            topBar.setBackground(mast ? mastBg : Ui.shape(this, p.panel, p.line, 16, false));
            // the Sun / Moon key: words on the paper with a hairline round them, as Home has no grey keys
            ((View) bodyText.getParent()).setBackground(Ui.shape(this, mast ? 0x00000000 : p.raised, p.line, 12, false));
        }
        int padTop = mast ? insetTop : 0;
        if (topBar.getPaddingTop() != padTop) topBar.setPadding(0, padTop, 0, 0);
        int end = mast ? Math.round((float) Math.sqrt(Math.max(0, mastBg.radius() * mastBg.radius()
                - Math.pow(insetTop + Ui.dp(this, 26), 2)))) + Ui.dp(this, 4) : 0;
        mastEnd = end;
        homeKey.tint(p.ink);
        android.view.ViewGroup.LayoutParams hk = homeKey.getLayoutParams();
        if (mast && hk.width != Math.max(end, Ui.dp(this, 44))) {
            hk.width = Math.max(end, Ui.dp(this, 44));
            homeKey.setLayoutParams(hk);
        }
        topBar.invalidate();
        updateStepBar();
    }

    /** Where the bar, the sheet, the tabs and the map sit, for the screen's shape. */
    private void applyShape() {
        if (topBar == null || sheet == null) return;
        int s = Ui.dp(this, 12), rail = railW();
        if (tabs != null) {
            FrameLayout.LayoutParams tl = (FrameLayout.LayoutParams) tabs.getLayoutParams();
            int w = wide ? Ui.dp(this, TabBar.RAIL_DP) : -1, h = wide ? -1 : -2, g = wide ? Gravity.START | Gravity.TOP : Gravity.BOTTOM;
            if (tl.width != w || tl.height != h || tl.gravity != g) {
                tl.width = w;
                tl.height = h;
                tl.gravity = g;
                tabs.setLayoutParams(tl);
            }
            tabs.setRail(wide, insetTop);
        }
        FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams) topBar.getLayoutParams();
        boolean mast = masthead();
        int tw = wide ? panelW() - 2 * s : -1, tg = wide ? Gravity.TOP | Gravity.START : Gravity.TOP;
        int tStart = wide ? rail + s : mast ? 0 : s, tTop = mast ? 0 : insetTop + s, tEnd = mast ? 0 : s;
        if (tp.width != tw || tp.gravity != tg || tp.leftMargin != tStart || tp.topMargin != tTop || tp.rightMargin != tEnd) {
            tp.width = tw;
            tp.gravity = tg;
            tp.setMargins(tStart, tTop, tEnd, 0);
            tp.setMarginStart(tStart);
            topBar.setLayoutParams(tp);
        }
        styleBar(mast);
        FrameLayout.LayoutParams sl = (FrameLayout.LayoutParams) sheet.getLayoutParams();
        if (wide) {
            int top = insetTop + s + (topBar.getHeight() > 0 ? topBar.getHeight() : Ui.dp(this, 105)) + Ui.dp(this, 8);
            sheet.setSide(true);
            if (sl.width != panelW() - 2 * s || sl.height != -2 || sl.topMargin != top || sl.leftMargin != rail + s
                    || sl.bottomMargin != insetBottom + s) {
                sl.width = panelW() - 2 * s;
                sl.height = -2;                      // 6.34: as tall as it holds (Sheet.setSide)
                sl.gravity = Gravity.TOP | Gravity.START;
                sl.setMargins(rail + s, top, 0, insetBottom + s);
                sl.setMarginStart(rail + s);
                sheet.setLayoutParams(sl);
            }
        } else if (sheet.isSide() || sl.width != -1) {
            sl.width = -1;
            sl.height = -2;
            sl.gravity = Gravity.BOTTOM;
            sl.setMargins(0, 0, 0, 0);
            sl.setMarginStart(0);
            sheet.setLayoutParams(sl);
            sheet.setSide(false);
        }
        squeezeMap();
    }

    /**
     * Landscape: each page (Saved, People, Settings, the AI planner, search, a guide) stands beside the rail and keeps
     * its words and cards in a column of a readable width, in the middle of the screen.
     */
    private void fitPages() {
        if (root == null) return;
        int rail = railW();
        for (View page : new View[]{trip, people, settings}) {
            if (page == null) continue;
            FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) page.getLayoutParams();
            if (l != null && l.leftMargin != rail) {
                l.leftMargin = rail;
                page.setLayoutParams(l);
            }
            if (page == trip) trip.fit(wide ? roomW() - rail : 0);   // 5.1.1: an open trip spreads as a booklet
            else if (page == settings) {                            // 5.1.4: two columns of cards on a tablet on its side
                boolean two = wide && roomW() - rail >= Ui.dp(this, SettingsSheet.TWO_COLUMNS_DP);
                settings.setTwoColumns(two);
                centre(page, roomW() - rail, two ? SettingsSheet.TWO_MAX_DP : Ui.PAGE_MAX_DP);
            }
            else centre(page, roomW() - rail);
        }
        if (home != null) {
            FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) home.getLayoutParams();
            if (l != null && l.leftMargin != rail) {
                l.leftMargin = rail;
                home.setLayoutParams(l);
            }
        }
        for (View page : new View[]{planner, search, tutorial}) if (page != null) centre(page, roomW());
    }

    /** Padding either side, so the page's column is at most {@link Ui#PAGE_MAX_DP} wide (none upright). */
    private void centre(View page, int w) {
        centre(page, w, Ui.PAGE_MAX_DP);
    }

    private void centre(View page, int w, int maxDp) {
        int side = wide ? Math.max(0, (w - Ui.dp(this, maxDp)) / 2) : 0;
        if (page.getPaddingLeft() != side || page.getPaddingRight() != side)
            page.setPadding(side, page.getPaddingTop(), side, page.getPaddingBottom());
    }

    // ---- map ----

    /** The map looks. The first is chosen by the phone's theme; the others are one tap away on the layers button. */
    private static final class MapStyle {
        final String name, credit;
        final ITileSource source;          // the flat map's (osmdroid)
        final String[] urls;               // the 3D map's (MapLibre), the same tiles
        final int maxZoom;
        MapStyle(String name, String credit, ITileSource source, int maxZoom, String... urls) {
            this.name = name;
            this.credit = credit;
            this.source = source;
            this.maxZoom = maxZoom;
            this.urls = urls;
        }
    }

    private MapStyle[] styles;
    static final int SATELLITE = 3;
    private static final String MAPTILER_KEY = "luDySHr36CwyJ7cExhzn";

    private void buildStyles() {
        styles = new MapStyle[]{
                new MapStyle("Map", "© OpenStreetMap contributors", TileSourceFactory.MAPNIK, 19,
                        "https://tile.openstreetmap.org/{z}/{x}/{y}.png"),
                new MapStyle("Terrain", "© OpenStreetMap, SRTM, OpenTopoMap (CC-BY-SA)",
                        new XYTileSource("opentopomap", 0, 17, 256, ".png",
                                new String[]{"https://a.tile.opentopomap.org/", "https://b.tile.opentopomap.org/",
                                        "https://c.tile.opentopomap.org/"}), 17,
                        "https://a.tile.opentopomap.org/{z}/{x}/{y}.png", "https://b.tile.opentopomap.org/{z}/{x}/{y}.png",
                        "https://c.tile.opentopomap.org/{z}/{x}/{y}.png"),
                // 3.8: a third look, clear streets in soft colours; keyless, with the credit its host asks for.
                new MapStyle("Clear streets", "© OpenStreetMap contributors · Tiles HOT, OSM France",
                        new XYTileSource("osmhot", 0, 19, 256, ".png",
                                new String[]{"https://a.tile.openstreetmap.fr/hot/", "https://b.tile.openstreetmap.fr/hot/",
                                        "https://c.tile.openstreetmap.fr/hot/"}), 19,
                        "https://a.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png", "https://b.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png",
                        "https://c.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png"),
                // 3.27 (owner): satellite from MapTiler, the owner's free key (personal use; limited to SunWhere's
                // User-Agent in their dashboard). 256 px tiles: one request each.
                new MapStyle("Satellite", "© MapTiler © OpenStreetMap contributors",
                        new XYTileSource("maptiler-sat", 0, 20, 256, ".jpg",
                                new String[]{"https://api.maptiler.com/maps/satellite/256/"}) {
                            @Override public String getTileURLString(long index) {
                                return getBaseUrl() + org.osmdroid.util.MapTileIndex.getZoom(index) + "/"
                                        + org.osmdroid.util.MapTileIndex.getX(index) + "/"
                                        + org.osmdroid.util.MapTileIndex.getY(index) + ".jpg?key=" + MAPTILER_KEY;
                            }
                        }, 20,
                        "https://api.maptiler.com/maps/satellite/256/{z}/{x}/{y}.jpg?key=" + MAPTILER_KEY),
        };
    }

    /**
     * The map is graded so it stays quiet and the line and pin lead. Day: softened, almost grey, a little cool.
     * Night: no dark tile server needs a key, so invert, turn the hues back (water stays blue, roads stay warm),
     * soften and tint towards the app's navy.
     */
    /** The map's colours (3.8, owner: "I also want to change map style and colors"); Soft is the design's own. */
    static final String[] MAP_COLOURS = {"Soft", "Natural", "Paper", "Grey", "Dark"};

    int mapColours() { return Math.max(0, Math.min(MAP_COLOURS.length - 1, prefs.getInt("map_colours", 0))); }

    private ColorMatrixColorFilter mapFilter(int style) { return mapFilter(style, mapColours()); }

    /** 4.11: the grading of any look and colours (the map look's thumbnails show each before it is chosen). */
    ColorMatrixColorFilter mapFilter(int style, int colours) {
        boolean terrain = style == 1;
        ColorMatrix cm = new ColorMatrix();
        if (style == SATELLITE) {                     // a photo: never inverted; dimmed at night, greyed for Grey
            if (colours == 3) cm.setSaturation(0f);
            if (p.night || colours == 4) cm.postConcat(new ColorMatrix(new float[]{
                    0.7f, 0, 0, 0, 0, 0, 0.7f, 0, 0, 0, 0, 0, 0.75f, 0, 4, 0, 0, 0, 1, 0}));
            return new ColorMatrixColorFilter(cm);
        }
        switch (colours) {
            case 1:                                       // Natural: the tiles as drawn (inverted at night)
                return p.night ? softFilter(terrain, true) : null;
            case 2:                                       // Paper: sepia, like an old printed map
                if (p.night) cm.set(invertKeepHues());
                cm.postConcat(saturation(0.2f));
                cm.postConcat(new ColorMatrix(p.night ? new float[]{
                        0.80f, 0, 0, 0, 16, 0, 0.74f, 0, 0, 10, 0, 0, 0.62f, 0, 4, 0, 0, 0, 1, 0} : new float[]{
                        1.0f, 0, 0, 0, 14, 0, 0.96f, 0, 0, 8, 0, 0, 0.84f, 0, 0, 0, 0, 0, 1, 0}));
                return new ColorMatrixColorFilter(cm);
            case 3:                                       // Grey: no colour, so only the line has one
                if (p.night) cm.set(invertKeepHues());
                cm.postConcat(saturation(0f));
                cm.postConcat(new ColorMatrix(p.night ? new float[]{
                        0.78f, 0, 0, 0, 8, 0, 0.78f, 0, 0, 8, 0, 0, 0.80f, 0, 10, 0, 0, 0, 1, 0} : new float[]{
                        0.96f, 0, 0, 0, 8, 0, 0.96f, 0, 0, 8, 0, 0, 0.96f, 0, 8, 0, 0, 0, 1, 0}));
                return new ColorMatrixColorFilter(cm);
            case 4:                                       // Dark: the night map, by day too
                return softFilter(false, true);
            default:
                return softFilter(terrain, p.night);
        }
    }

    private static ColorMatrix saturation(float f) {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(f);
        return m;
    }

    /** Inverted, with the hues turned back (water stays blue, roads stay warm). */
    private static ColorMatrix invertKeepHues() {
        ColorMatrix cm = new ColorMatrix(new float[]{-1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0});
        cm.postConcat(new ColorMatrix(new float[]{
                -0.574f, 1.430f, 0.144f, 0, 0, 0.426f, 0.430f, 0.144f, 0, 0, 0.426f, 1.430f, -0.856f, 0, 0, 0, 0, 0, 1, 0}));
        return cm;
    }

    private ColorMatrixColorFilter softFilter(boolean terrain, boolean night) {
        ColorMatrix cm = new ColorMatrix();
        if (night) {
            if (terrain) {
                // Not inverted (that would turn the hill shading inside out), only dimmed. At 55% the dark lines and
                // names drowned in the grey (roadmap): a lighter dim keeps them readable, a little navy keeps it calm.
                ColorMatrix soft = new ColorMatrix();
                soft.setSaturation(0.8f);
                cm.postConcat(soft);
                cm.postConcat(new ColorMatrix(new float[]{0.72f, 0, 0, 0, 0, 0, 0.74f, 0, 0, 2, 0, 0, 0.80f, 0, 10, 0, 0, 0, 1, 0}));
                return new ColorMatrixColorFilter(cm);
            }
            cm.postConcat(new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0}));
            cm.postConcat(new ColorMatrix(new float[]{      // hue rotate by 180 degrees
                    -0.574f, 1.430f, 0.144f, 0, 0,
                    0.426f, 0.430f, 0.144f, 0, 0,
                    0.426f, 1.430f, -0.856f, 0, 0,
                    0, 0, 0, 1, 0}));
            ColorMatrix soft = new ColorMatrix();
            soft.setSaturation(0.7f);
            cm.postConcat(soft);
            if (p.readoutLike()) {
                cm.postConcat(new ColorMatrix(new float[]{  // dim, neutral: the black case
                        0.80f, 0, 0, 0, 2,
                        0, 0.80f, 0, 0, 2,
                        0, 0, 0.82f, 0, 4,
                        0, 0, 0, 1, 0}));
            } else {
                cm.postConcat(new ColorMatrix(new float[]{  // dim and tint
                        0.80f, 0, 0, 0, 6,
                        0, 0.86f, 0, 0, 10,
                        0, 0, 1.0f, 0, 22,
                        0, 0, 0, 1, 0}));
            }
        } else if (p.design == Ui.POCKET) {
            // A printed city map: some colour kept (parks green, water blue), warmed towards the paper.
            cm.setSaturation(terrain ? 0.7f : 0.6f);
            cm.postConcat(new ColorMatrix(new float[]{
                    0.95f, 0, 0, 0, 10,
                    0, 0.94f, 0, 0, 9,
                    0, 0, 0.91f, 0, 6,
                    0, 0, 0, 1, 0}));
        } else if (p.readoutLike() || p.design == Ui.ALMANAC) {
            cm.setSaturation(terrain ? 0.45f : 0.3f);       // grey, so the line and the keys lead
            cm.postConcat(new ColorMatrix(new float[]{
                    0.95f, 0, 0, 0, 9,
                    0, 0.95f, 0, 0, 9,
                    0, 0, 0.95f, 0, 8,
                    0, 0, 0, 1, 0}));
        } else {
            cm.setSaturation(terrain ? 0.6f : 0.42f);
            cm.postConcat(new ColorMatrix(new float[]{      // lighten and cool a little
                    0.94f, 0, 0, 0, 12,
                    0, 0.96f, 0, 0, 13,
                    0, 0, 1.0f, 0, 12,
                    0, 0, 0, 1, 0}));
        }
        return new ColorMatrixColorFilter(cm);
    }

    /** Does the look chosen turn light to dark? (Never a photo; the Terrain look only for the colours that invert it.) */
    private boolean invertedMap() {
        int colours = mapColours();
        if (style == SATELLITE) return false;
        if (colours == 4) return true;
        return p.night && (style != 1 || colours == 2 || colours == 3);
    }

    private void applyStyle() {
        MapStyle st = styles[style];
        map.setLook(new GeoMap.Look(st.source, st.urls, st.maxZoom, mapFilter(style), p.bg, invertedMap()));
        terrainKey = "";                         // 6.56: drawn again in the colour this look asks
        updateTerrain(false);
        showCredit();
        map.redraw();
    }

    /** The credit the tiles' licences ask for; with the buildings standing up (3D), theirs too. */
    private void showCredit() {
        if (credit == null) return;
        // 6.51: a line of its own; behind the map's credit it ran off the screen. 6.56: the terrain's too, while it shades
        String more = (map.tilted() ? "\nBuildings © OpenMapTiles, OpenFreeMap" : "") + (terrainShown ? "\nTerrain: Mapzen" : "");
        String all = styles[style].credit + more;
        if (all.contentEquals(credit.getText())) return;
        credit.setSingleLine(more.isEmpty());
        credit.setText(all);
    }

    private MapLookSheet mapLook;

    private void showMapLook() {
        if (mapLook != null) return;
        String[] names = new String[styles.length];
        for (int i = 0; i < styles.length; i++) names[i] = styles[i].name;
        mapLook = new MapLookSheet(this, p, names, style, mapColours(), new MapLookSheet.Listener() {
            @Override public void onStyle(int s) { setStyle(s); }
            @Override public void onColours(int k) { setMapColours(k); }
            @Override public void onClose() { closeMapLook(); }
            @Override public android.graphics.Bitmap tile(int s) { return thumbTile(s); }
            @Override public android.graphics.ColorFilter filter(int s, int k) { return mapFilter(s, k); }
        });
        mapLook.setInsets(insetBottom);
        root.addView(mapLook, new FrameLayout.LayoutParams(-1, -1));
    }

    /** 4.11: the map look's thumbnails: one tile of each look where the map is, kept while the app runs. */
    private final java.util.Map<String, android.graphics.Bitmap> thumbs = new java.util.HashMap<>();
    private final java.util.Set<String> thumbsAsked = new java.util.HashSet<>();
    static boolean thumbsOnline = true;          // off in the tests on a computer

    private android.graphics.Bitmap thumbTile(int s) {
        if (styles == null || s < 0 || s >= styles.length) return null;
        GeoPoint c = map.center();
        if (c == null) return null;
        int z = s == 1 ? 13 : 15;                     // Terrain a little wider, to show the hills' shading
        int n = 1 << z;
        double lat = Math.max(-85, Math.min(85, c.getLatitude()));
        int x = (int) Math.floor((c.getLongitude() + 180) / 360 * n);
        double r = Math.toRadians(lat);
        int y = (int) Math.floor((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * n);
        x = Math.max(0, Math.min(n - 1, x));
        y = Math.max(0, Math.min(n - 1, y));
        final String key = s + "/" + z + "/" + x + "/" + y;
        if (thumbs.containsKey(key)) return thumbs.get(key);
        if (!thumbsOnline || !thumbsAsked.add(key)) return null;
        final String url = styles[s].urls[0].replace("{z}", "" + z).replace("{x}", "" + x).replace("{y}", "" + y);
        final java.io.File file = new java.io.File(new java.io.File(getCacheDir(), "thumbs"), key.replace('/', '_') + ".img");
        new Thread(() -> {
            android.graphics.Bitmap b = null;
            try {
                if (file.exists()) b = android.graphics.BitmapFactory.decodeFile(file.getPath());
                if (b == null) {
                    java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    h.setRequestProperty("User-Agent", Places.USER_AGENT);
                    h.setConnectTimeout(8000);
                    h.setReadTimeout(12000);
                    byte[] data;
                    try (java.io.InputStream in = h.getInputStream()) {
                        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int k;
                        while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
                        data = out.toByteArray();
                    }
                    b = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (b != null) {
                        //noinspection ResultOfMethodCallIgnored
                        file.getParentFile().mkdirs();
                        try (java.io.OutputStream o = new java.io.FileOutputStream(file)) {
                            o.write(data);
                        }
                    }
                }
            } catch (Exception ignored) {
                // no network: the swatches stay
            }
            final android.graphics.Bitmap got = b;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (got != null) thumbs.put(key, got);
                else thumbsAsked.remove(key);        // asked again the next time the sheet opens
                if (got != null && mapLook != null) mapLook.refresh();
            });
        }, "map thumb").start();
        return null;
    }

    private void closeMapLook() {
        if (mapLook == null) return;
        root.removeView(mapLook);
        mapLook = null;
    }

    private void setMapColours(int k) {
        prefs.edit().putInt("map_colours", k).apply();
        applyStyle();
        if (settings != null) settings.setMapColours(k);
    }

    private void setStyle(int i) {
        style = i;
        prefs.edit().putInt("style", style).apply();
        applyStyle();
        if (settings != null) settings.setMapStyle(style);
    }

    private void buildMap() {
        buildStyles();
        style = Math.max(0, Math.min(prefs.getInt("style", 0), styles.length - 1));
        lineOverlay = new LineLayer();
        map = GeoMap.create(this, p, lineOverlay, new GeoMap.Listener() {
            @Override public void onTap(GeoPoint g) {
                if (editing && !covered()) editTap(g);           // 6.23: editing takes the map's taps
                else if (!zoomFirst(g)) tapMap(g);
            }
            @Override public void onHold(GeoPoint g) {
                if (editing && !covered()) editTap(g);
                else if (!zoomFirst(g)) onMapHold(g);
            }
            @Override public void onTilted(boolean tilted) {
                showCredit();
                if (tiltKey != null) tiltKey.setContentDescription(tilted ? "Flat map" : "3D map");
            }
            @Override public void onTurned(double bearing) {
                if (northKey != null) northKey.setIconRotation((float) -bearing);
            }
            @Override public void onRested() { updateTerrain(false); }
        });
        map.view().setBackgroundColor(p.bg);
        applyStyle();
        root.addView(map.view(), new FrameLayout.LayoutParams(-1, -1));
    }

    /** The pin drops onto the point with a small bounce (it settles at once if the phone has animations off). */
    private void dropPin() {
        if (dropAnim != null) dropAnim.cancel();
        dropAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        dropAnim.setDuration(520);
        dropAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        dropAnim.addUpdateListener(a -> {
            dropT = (float) a.getAnimatedValue();
            map.redraw();
        });
        dropAnim.start();
    }

    private boolean covered() {
        return tutorial != null || settings != null || trip != null || people != null || planner != null || frame != null || search != null || compose != null;
    }

    private boolean tooClose(GeoPoint a, GeoPoint b) {
        return a != null && b != null
                && Astro.distance(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude()) < 10;
    }

    /**
     * A tap places the point the step asks for (Where you stand, Your subject), and on that step only. On the
     * other steps a tap moves nothing: points are moved on purpose, by dragging them or pressing and holding.
     */
    void tapMap(GeoPoint pt) {
        if (covered()) return;
        Point t = map.toPixels(pt);
        int st = flow.current();
        if (st == Flow.LOOK) {
            place(0, pt);                          // 6.32: Where I'll stand's second step: the tap is what you look at
        } else if (st == Flow.YOU) {
            place(1, pt);
        } else if (st == Flow.SUBJECT) {
            place(0, pt);
        } else if (st == Flow.SPOTS) {
            // 3.24: a dot on the map picks its days; 4.28 (owner: "why can't I choose locations in this arc?"): anywhere
            // else, the days the sun lines up from that very spot as asked
            if (!tapSpot(t)) pickSpotAt(pt);
        } else if (st == Flow.SUN) {
            say("Drag the subject to move it.");
        } else if (st == Flow.HERE) {
            placeHere(pt);                         // 3.24: Now asks where you are: a tap puts you there
        } else if (you != null && subject != null) {
            if (t != null && lineOverlay.onSunBadge(t)) {             // the sun at the end of the line: tap to send it to the other end
                if (streetPlaced() && mode == 0) turnStreet();
                else setMode(1 - mode);
                return;
            }
            say("Press and hold the map to move a point, or drag one.");
        }
    }

    /**
     * 6.10 (fresh install, a tap at the whole world's zoom put the far end in another country): on a step that asks for a
     * point, a finger on a map shown wider than a region zooms in on where it landed, and the point is put down by the
     * next tap, when one can see the street. Search stays the quick way.
     */
    private boolean zoomFirst(GeoPoint g) {
        int st = flow.current();
        if (st != Flow.YOU && st != Flow.SUBJECT && st != Flow.HERE && st != Flow.LOOK) return false;
        if (map.zoom() >= 11 || covered()) return false;
        map.animateTo(g, Math.max(map.zoom() + 5, 14));
        say("Zoomed in. Now tap the exact spot.");
        return true;
    }

    /** Press and hold: place the missing point, or, with a line drawn, ask which point moves here. */
    private void onMapHold(GeoPoint pt) {
        if (covered()) return;
        map.view().performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (flow.current() == Flow.LOOK) {          // 6.32: on What to look at, a hold puts the subject there
            place(0, pt);
            return;
        }
        if (you != null && subject != null && flow.current() != Flow.YOU && flow.current() != Flow.SUBJECT) {
            held = pt;
            map.redraw();
            holdMenu(pt);
            return;
        }
        tapMap(pt);
    }

    /**
     * Press and hold: which point moves here, or (3.18) a building the map lacks is added here, or the one added here
     * is removed. A list, because the bar holds two keys.
     */
    private void holdMenu(GeoPoint pt) {
        UserBuildings.Mine mine = UserBuildings.at(pt.getLatitude(), pt.getLongitude(), 3);
        // 6.41: three choices in the app's own list; drawing a building is on the Edit buildings screen
        PickSheet.open(this, p, "This place", new String[]{flow.tool == Flow.LINE ? "Move the far end here" : "Move the subject here",
                        "Move your spot here", mine != null ? "Edit your building here" : "Edit buildings here"}, null,
                new Ui.Icon[]{Ui.Icon.TOOL_FIND, Ui.Icon.LOCATE, Ui.Icon.EDIT}, null, -1, which -> {
                    if (which == 0) place(0, pt);
                    else if (which == 1) place(1, pt);
                    else {
                        startEditing(null);
                        editTap(pt);
                    }
                }).onClosed(() -> {
                    held = null;
                    map.redraw();
                });
    }

    private double lastBuildingHeight = 12;

    // ---- 6.23: map editing (owner: "adding 3d buildings by drawing them, and adjusting existing map buildings' heights") ----

    private boolean editing;                         // the Edit buildings mode is on
    private List<GeoPoint> drawing;                  // the corners of the building being drawn, or null
    private Buildings.Raw editPick;                  // the mapped building just tapped, outlined while its dialog is up
    private LinearLayout editCard;

    /** The Edit buildings key on the map's side: the mode on, or off. */
    private void toggleEditing() {
        if (editing) stopEditing();
        else startEditing(null);
    }

    /** The mode on; with a point, drawing starts there (the hold menu's Draw a building here). */
    private void startEditing(GeoPoint first) {
        editing = true;
        drawing = first == null ? null : new ArrayList<>();
        if (first != null) drawing.add(first);
        if (map.zoom() < 15 && first == null) map.animateTo(map.center(), 16);
        paintEditCard();
        enterEditScreen();
        map.redraw();
    }

    private void stopEditing() {
        editing = false;
        drawing = null;
        editPick = null;
        leaveEditScreen();
        if (editKey != null) editKey.setLit(false);
        map.redraw();
    }

    /**
     * 6.30 (owner: "when in map editing mode, make it a full screen mode, hide the rest to avoid confusion"): the step
     * bar, the sheet, the tabs, the map look and the location keys and the line's pins step aside; the map takes the
     * screen between a paper head (what to do) and a foot (its keys), as Home's masthead. 3D and North stay: they serve
     * the buildings. Done or Back puts everything back as it was.
     */
    private final List<View> editHid = new ArrayList<>();

    private void enterEditScreen() {
        if (!editHid.isEmpty()) return;
        View[] away = {topBar, sheet, layersKey, locateKey, editKey, tour};
        for (View v : away) {
            if (v != null && v.getVisibility() == View.VISIBLE) {
                v.setVisibility(View.GONE);
                editHid.add(v);
            }
        }
        if (snack != null) snack.setVisibility(View.GONE);
        updateTabs();
        boolean moves = Reveal.motion(this);
        if (moves) {
            editCard.setTranslationY(-Ui.dp(this, 24));
            editCard.setAlpha(0f);
            editCard.animate().translationY(0).alpha(1f).setDuration(320).setInterpolator(Ui.EASE_OUT).start();
            editFoot.setTranslationY(Ui.dp(this, 24));
            editFoot.setAlpha(0f);
            editFoot.animate().translationY(0).alpha(1f).setDuration(320).setInterpolator(Ui.EASE_OUT).start();
        }
        root.post(() -> {
            squeezeMap();
            applyInsets();
        });
    }

    private void leaveEditScreen() {
        View card = editCard, foot = editFoot;
        editCard = null;
        editFoot = null;
        // they leave on the root's overlay (out of the screen's views at once), faster than they came
        boolean moves = Reveal.motion(this) && card != null && foot != null && card.isAttachedToWindow();
        if (card != null) root.removeView(card);
        if (foot != null) root.removeView(foot);
        if (moves) {
            root.getOverlay().add(card);
            root.getOverlay().add(foot);
            card.animate().translationY(-Ui.dp(this, 16)).alpha(0f).setDuration(180).setInterpolator(Ui.EASE_IN)
                    .withEndAction(() -> root.getOverlay().remove(card)).start();
            foot.animate().translationY(Ui.dp(this, 16)).alpha(0f).setDuration(180).setInterpolator(Ui.EASE_IN)
                    .withEndAction(() -> root.getOverlay().remove(foot)).start();
        }
        for (View v : editHid) if (v.getVisibility() == View.GONE) v.setVisibility(View.VISIBLE);
        editHid.clear();
        updateTabs();
        root.post(() -> {
            squeezeMap();
            applyInsets();
            refitMap();
        });
    }

    /** The edit screen's head's height, for the keys under it (0 when not editing). */
    private int editHeadH() {
        return editCard == null ? 0 : editCard.getHeight() > 0 ? editCard.getHeight() : insetTop + Ui.dp(this, 96);
    }

    private int editFootH() {
        if (editFoot != null && editFoot.getVisibility() == View.GONE) return insetBottom;   // 6.34: its keys are in the head
        return editFoot == null ? 0 : editFoot.getHeight() > 0 ? editFoot.getHeight() : insetBottom + Ui.dp(this, 76);
    }

    private LinearLayout editFoot;

    /** The edit screen: the head (its name, what to do, a cross) and the foot (its keys). */
    private void paintEditCard() {
        if (editCard == null) {
            editCard = new LinearLayout(this);
            editCard.setOrientation(LinearLayout.VERTICAL);
            editCard.setClickable(true);                 // a touch on the card is not the map's
            editCard.setBackground(editBand(true));
            root.addView(editCard, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
            editFoot = new LinearLayout(this);
            editFoot.setClickable(true);
            editFoot.setBackground(editBand(false));
            root.addView(editFoot, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            editCard.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (b - t != ob - ot) root.post(this::applyInsets);
            });
            editFoot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (b - t != ob - ot) root.post(this::squeezeMap);
            });
        }
        int pad = Ui.dp(this, 16);
        // 6.34 (landscape audit: on a phone on its side the head and the foot took half the height and left the map a
        // strip): in a short window the keys join the head, one row over the map, and the foot goes
        boolean compact = Ui.windowDp(this)[1] < 480;
        editFoot.setVisibility(compact ? View.GONE : View.VISIBLE);
        editCard.setPadding(pad + insetLeft, insetTop + Ui.dp(this, compact ? 6 : 10), pad + insetRight, Ui.dp(this, compact ? 8 : 14));
        editFoot.setPadding(pad, Ui.dp(this, 12), pad, insetBottom + Ui.dp(this, 12));
        editCard.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, drawing != null ? "Draw a building" : "Edit buildings", compact ? 18 : 20, 700, p.text);
        title.setSingleLine(true);
        Ui.asHeading(title);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(title);
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout keysInHead = new LinearLayout(this);
        keysInHead.setGravity(Gravity.CENTER_VERTICAL);
        if (compact) head.addView(keysInHead);
        Ui.IconButton close = new Ui.IconButton(this, p, Ui.Icon.CLOSE, drawing != null ? "Cancel drawing" : "Done editing").small();
        close.setOnClickListener(v -> {
            if (drawing != null) {
                drawing = null;
                paintEditCard();
                map.redraw();
            } else stopEditing();
        });
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-2, -2);
        xl.setMarginStart(Ui.dp(this, compact ? 6 : 0));
        head.addView(close, xl);
        editCard.addView(head);
        String said;
        if (drawing == null) said = "Tap a building to set its true height, or hide it. Yours are amber.";
        else if (drawing.isEmpty()) said = "Tap the building's corners on the map, one after another.";
        else said = drawing.size() + (drawing.size() == 1 ? " corner" : " corners")
                + (drawing.size() < 3 ? ": tap the next corner." : ". Tap more, or Finish.");
        TextView line = Ui.text(this, said, compact ? 13 : 14, 400, p.muted);
        if (compact) {
            line.setSingleLine(true);
            line.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(line, top(1));
        } else editCard.addView(line, top(2));
        editFoot.removeAllViews();
        LinearLayout keys = compact ? keysInHead : editFoot;
        if (drawing == null) {
            TextView done = Ui.button(this, p, "Done", false);
            done.setOnClickListener(v -> stopEditing());
            keys.addView(done, compact ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(0, -2, 1f));
            TextView draw = Ui.button(this, p, "Draw a building", true);
            draw.setOnClickListener(v -> {
                drawing = new ArrayList<>();
                paintEditCard();
            });
            LinearLayout.LayoutParams dl = compact ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(0, -2, 1.4f);
            dl.setMarginStart(Ui.dp(this, 10));
            keys.addView(draw, dl);
        } else {
            TextView undo = Ui.button(this, p, "Undo corner", false);
            undo.setEnabled(!drawing.isEmpty());
            undo.setAlpha(drawing.isEmpty() ? 0.45f : 1f);
            undo.setOnClickListener(v -> {
                if (drawing == null || drawing.isEmpty()) return;
                drawing.remove(drawing.size() - 1);
                paintEditCard();
                map.redraw();
            });
            keys.addView(undo, compact ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(0, -2, 1f));
            TextView finish = Ui.button(this, p, "Finish", true);
            boolean ready = drawing.size() >= 3;
            finish.setAlpha(ready ? 1f : 0.45f);
            finish.setOnClickListener(v -> {
                if (drawing == null || drawing.size() < 3) {
                    say("A building needs three corners or more.");
                    return;
                }
                finishDrawing();
            });
            LinearLayout.LayoutParams fl = compact ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(0, -2, 1.4f);
            fl.setMarginStart(Ui.dp(this, 10));
            keys.addView(finish, fl);
        }
    }

    /** The head and the foot of the edit screen: the paper, with a rule on the side that meets the map. */
    private android.graphics.drawable.Drawable editBand(boolean head) {
        int rule = Math.max(1, Ui.dp(this, 1));
        android.graphics.drawable.ColorDrawable paper = new android.graphics.drawable.ColorDrawable(p.bg);
        android.graphics.drawable.ColorDrawable line = new android.graphics.drawable.ColorDrawable(p.line);
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{line, paper});
        if (head) d.setLayerInset(1, 0, 0, 0, rule);
        else d.setLayerInset(1, 0, rule, 0, 0);
        return d;
    }

    /** A tap on the map while editing: a corner when drawing; else the building there. */
    private void editTap(GeoPoint pt) {
        if (drawing != null) {
            drawing.add(pt);
            paintEditCard();
            map.redraw();
            return;
        }
        double lat = pt.getLatitude(), lon = pt.getLongitude();
        UserBuildings.Mine mine = UserBuildings.at(lat, lon, 2);
        if (mine != null) {
            mineMenu(mine);
            return;
        }
        UserBuildings.Edit e = UserBuildings.editAt(lat, lon, 1);
        if (e != null) {
            Buildings.Raw r = new Buildings.Raw(e.la, e.lo, e.was, e.wasGuessed, e.id);
            editPick = r;
            map.redraw();
            mappedDialog(r, e, pt);
            return;
        }
        if (map.zoom() < 15) {
            map.animateTo(pt, 16);
            say("Zoomed in. Now tap the building.");
            return;
        }
        say("Looking for the building there…");
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Buildings.Raw r = Buildings.mappedAt(app, lat, lon, 3);
            runOnUiThread(() -> {
                if (!editing || drawing != null || isFinishing()) return;
                if (r == null) {
                    say("No building is mapped there (or no network). Draw it instead?", "Draw it", () -> {
                        drawing = new ArrayList<>();
                        drawing.add(pt);
                        paintEditCard();
                        map.redraw();
                    });
                    return;
                }
                hideSnack.run();
                editPick = r;
                map.redraw();
                mappedDialog(r, UserBuildings.editOf(r.id, lat, lon), pt);
            });
        }, "edit-building").start();
    }

    /** A mapped building: its height as you know it (Set), hidden, or back to the map's. */
    private void mappedDialog(Buildings.Raw r, UserBuildings.Edit was, GeoPoint pt) {
        boolean hidden = was != null && was.hidden;
        double now = was != null && !was.hidden ? was.height : r.height;
        android.widget.EditText h = heightField(now);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int s = Ui.dp(this, 20);
        box.setPadding(s, Ui.dp(this, 8), s, 0);
        box.addView(h);
        String mapSays = r.guessed ? "The map has no height for it: about " + Fmt.height(Buildings.GUESS) + " is guessed."
                : "The map says " + Fmt.height(r.height) + ".";
        String msg = hidden ? "You hid this building, so it is not counted or drawn. Show it again, or type its height."
                : was != null ? mapSays + " You set " + Fmt.height(was.height) + "." : mapSays + " Type its true height: the times, spots and shadows then use it.";
        android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        if (!hidden) {
            TextView hide = Ui.text(this, "Hide this building", 15, 600, frame != null || p.night ? 0xFFFF8A80 : p.bad);
            hide.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));
            hide.setOnClickListener(v -> {
                if (dlg[0] != null) dlg[0].dismiss();
                applyEdit(was, edit(r, pt, 0, true), "Building hidden. It is not counted or drawn.");
            });
            box.addView(hide);
        }
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this, dlg())
                .setTitle(hidden ? "A hidden building" : "This building's height")
                .setMessage(msg)
                .setView(box)
                .setPositiveButton("Set", (d, w) -> {
                    double v = number(h, -1);
                    if (v < 1 || v > 1000) {
                        say("Type a height from 1 to 1000 metres.");
                        return;
                    }
                    applyEdit(was, edit(r, pt, v, false), "Height set: " + Fmt.height(v) + ".");
                })
                .setNegativeButton("Cancel", null);
        if (was != null) {
            b.setNeutralButton(hidden ? "Show it" : "Map's height", (d, w) -> applyEdit(was, null,
                    hidden ? "The building is back." : "Back to the map's height."));
        }
        dlg[0] = b.show();
        dlg[0].setOnDismissListener(d -> {
            editPick = null;
            map.redraw();
        });
    }

    /** An edit of this mapped building: a point inside it (the tap, or its middle), its outline, the new height or hidden. */
    private UserBuildings.Edit edit(Buildings.Raw r, GeoPoint pt, double height, boolean hidden) {
        double lat = pt.getLatitude(), lon = pt.getLongitude();
        if (!UserBuildings.contains(r.lat, r.lon, lat, lon, 0)) {
            lat = 0;
            lon = 0;
            for (int i = 0; i < r.lat.length; i++) {
                lat += r.lat[i] / r.lat.length;
                lon += r.lon[i] / r.lon.length;
            }
        }
        return new UserBuildings.Edit(r.id, lat, lon, r.lat, r.lon, height, hidden, r.height, r.guessed);
    }

    private void applyEdit(UserBuildings.Edit was, UserBuildings.Edit now, String words) {
        UserBuildings.setEdit(this, was, now);
        buildingsChanged();
        say(words, "Undo", () -> {
            UserBuildings.setEdit(this, now, was);
            buildingsChanged();
        });
    }

    /** A building of your own: another height, or removed. */
    private void mineMenu(UserBuildings.Mine m) {
        PickSheet.open(this, p, "Your building · " + Fmt.height(m.height), new String[]{"Change its height", "Remove it"}, null, -1, which -> {
            if (which == 0) {
                android.widget.EditText h = heightField(m.height);
                LinearLayout box = new LinearLayout(this);
                int s = Ui.dp(this, 20);
                box.setPadding(s, Ui.dp(this, 8), s, 0);
                box.addView(h, new LinearLayout.LayoutParams(-1, -2));
                new android.app.AlertDialog.Builder(this, dlg())
                        .setTitle("Its height").setView(box)
                        .setPositiveButton("Set", (d, w) -> {
                            double v = number(h, -1);
                            if (v < 1 || v > 1000) {
                                say("Type a height from 1 to 1000 metres.");
                                return;
                            }
                            UserBuildings.Mine now = m.withHeight(v);
                            UserBuildings.replace(this, m, now);
                            buildingsChanged();
                            say("Height set: " + Fmt.height(v) + ".", "Undo", () -> {
                                UserBuildings.replace(this, now, m);
                                buildingsChanged();
                            });
                        })
                        .setNegativeButton("Cancel", null).show();
            } else {
                UserBuildings.remove(this, m);
                buildingsChanged();
                say("Building removed.", "Undo", () -> {
                    UserBuildings.add(this, m);
                    buildingsChanged();
                });
            }
        });
    }

    /** The corners drawn become a building: its height asked, then kept. */
    private void finishDrawing() {
        List<GeoPoint> pts = new ArrayList<>(drawing);
        android.widget.EditText h = heightField(lastBuildingHeight);
        LinearLayout box = new LinearLayout(this);
        int s = Ui.dp(this, 20);
        box.setPadding(s, Ui.dp(this, 8), s, 0);
        box.addView(h, new LinearLayout.LayoutParams(-1, -2));
        new android.app.AlertDialog.Builder(this, dlg())
                .setTitle("How tall is it?")
                .setMessage("In metres, to the roof or tip. A floor is about 3 m.")
                .setView(box)
                .setPositiveButton("Add it", (d, w) -> {
                    double v = number(h, -1);
                    if (v < 1 || v > 1000) {
                        say("Type a height from 1 to 1000 metres.");
                        return;
                    }
                    lastBuildingHeight = v;
                    double[] la = new double[pts.size()], lo = new double[pts.size()];
                    for (int i = 0; i < pts.size(); i++) {
                        la[i] = pts.get(i).getLatitude();
                        lo[i] = pts.get(i).getLongitude();
                    }
                    UserBuildings.Mine m = new UserBuildings.Mine(la, lo, v);
                    UserBuildings.add(this, m);
                    drawing = null;
                    paintEditCard();
                    buildingsChanged();
                    say("Building added: " + Fmt.height(v) + " tall." + (map.tilts() && !map.tilted() ? " Tilt the map to see it stand." : ""),
                            "Undo", () -> {
                                UserBuildings.remove(this, m);
                                buildingsChanged();
                            });
                })
                .setNegativeButton("Keep drawing", null)
                .show();
    }

    /**
     * 6.28 (audit P2-6: a dozen dialogs were forced dark over the paper day screens): a dialog's theme follows the
     * screen's, and is dark over the viewfinder, which is always dark.
     */
    private int dlg() {
        return p.night || frame != null ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT;
    }

    private android.widget.EditText heightField(double value) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setSingleLine(true);
        e.setHint("Height in metres");
        double r = Math.round(value * 10) / 10.0;
        e.setText(r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r));
        e.setSelectAllOnFocus(true);
        if (dlg() == android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT) Ui.ink(e, p);   // 6.28: on the paper dialog
        return e;
    }

    private static double number(android.widget.EditText e, double fallback) {
        try {
            return Double.parseDouble(e.getText().toString().trim().replace(',', '.'));
        } catch (NumberFormatException x) {
            return fallback;
        }
    }

    private int mineAsk;

    /**
     * The edits to the 3D map: your buildings and the changed ones stand up. 6.23.1: a tile's feature holds many buildings
     * under one id, so the map's own layer leaves out each feature holding an edit, and its buildings are stood up here,
     * each at its own height, the edited one at yours (or left out when hidden).
     */
    private void pushMine() {
        final int ask = ++mineAsk;
        map.setMine(UserBuildings.geoJson(null), new long[0]);    // yours at once; the map's round the edits next
        final List<UserBuildings.Edit> edits = UserBuildings.edits();
        if (edits.isEmpty()) return;
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            List<double[]> places = new ArrayList<>();
            for (UserBuildings.Edit e : edits) places.add(new double[]{e.lat, e.lon});
            List<Buildings.Raw> raws = Buildings.tilesRound(app, places);
            java.util.Set<Long> ids = new java.util.HashSet<>();
            for (Buildings.Raw r : raws) {
                if (r.id == 0) continue;
                for (UserBuildings.Edit e : edits) {
                    if (UserBuildings.contains(r.lat, r.lon, e.lat, e.lon, 0)) {
                        ids.add(r.id);
                        break;
                    }
                }
            }
            List<Buildings.Raw> mapped = new ArrayList<>();
            for (Buildings.Raw r : raws) if (ids.contains(r.id)) mapped.add(r);
            String json = UserBuildings.geoJson(mapped);
            long[] a = new long[ids.size()];
            int k = 0;
            for (long id : ids) a[k++] = id;
            runOnUiThread(() -> {
                if (ask == mineAsk && !isFinishing()) map.setMine(json, a);
            });
        }, "mine-3d").start();
    }

    /** The buildings changed (one added or removed): the times and the words are worked out again. */
    private void buildingsChanged() {
        pushMine();
        map.redraw();
        // 6.23: a subject whose height came from the map follows an edit of its building
        if (subject != null && (H_MAP.equals(heightFrom) || H_OUTLINE.equals(heightFrom))) lookUpHeight(subject);
        if (you != null && subject != null) {
            generation++;
            compute();
        }
        buildSheet();
    }

    /** 5.13: the height in the What is it? menu's chosen line: "205 m, on the map", "about 9 m, a guess", "42 m, yours". */
    String kindHeightWords() {
        double h = heightNow();
        switch (heightFrom) {
            case H_LOOKING: return "looking it up\u2026";
            case H_MAP: return Fmt.height(h) + ", on the map";
            case H_TERRAIN: return Fmt.height(h) + " over the land round it";
            case H_OUTLINE: return "about " + Fmt.height(h) + ", a guess (no height mapped)";
            case H_YOU: return Fmt.height(h) + ", as you set it";
            case H_NONE: return "none: a line of sight only";
            default: return "about " + Fmt.height(h);
        }
    }

    private int heightAsk;                      // a newer subject drops an older answer

    /**
     * 5.11 (owner: "when I select a subject it should tell me what is the guessed height based on info available"): the
     * building under the subject's pin, from the OpenStreetMap buildings the app reads anyway (OpenFreeMap tiles): its
     * mapped height (or floors) when it has one, else a guess from it being a building; nothing there, the kind's usual.
     */
    private void lookUpHeight(GeoPoint pt) {
        if (pt == null || flow.tool == Flow.LINE) return;
        final int ask = ++heightAsk;
        heightFrom = H_LOOKING;
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Buildings.Raw b = Buildings.buildingAt(app, pt.getLatitude(), pt.getLongitude(), 6);
            runOnUiThread(() -> {
                if (ask != heightAsk || subject == null || Math.abs(subject.getLatitude() - pt.getLatitude()) > 1e-6 || Math.abs(subject.getLongitude() - pt.getLongitude()) > 1e-6) return;
                if (b != null && !b.guessed) {
                    subjectHeight = Math.round(b.height * 10) / 10.0;
                    subjectKind = b.height >= 80 ? 4 : b.height >= 15 ? 3 : 2;   // a tall block reads as a tower
                    heightFrom = H_MAP;
                } else if (b != null) {
                    subjectHeight = 9;                  // three floors: what the app guesses for any unmapped building
                    subjectKind = 2;
                    heightFrom = H_OUTLINE;
                } else {
                    heightFrom = H_KIND;
                    lookUpPeak(pt, Double.NaN, false);   // 6.58: no building there: a hill or a mountain says so itself
                    return;
                }
                saveState();
                if (flow.current() == Flow.SUBJECT || flow.current() == Flow.SUN) buildSheet();
                if (subjectHeight > 0 && you != null) map.redraw();
            });
        }, "subject-height").start();
    }

    /** A rise this tall over the land round it is a hill or a mountain, not a thing standing there. */
    static final double PEAK_RISE = 60;

    /**
     * 6.58 (owner: "when selecting a mountain it assumed it was a tower, and when I changed it to peak it assumed a
     * different height"): a peak's height is how far it stands over the land round it, read from the terrain model (its
     * mapped top, {@code ele}, when the map gives one). {@code sure}: the place is known to be a peak (the search said so,
     * or it was picked as one); else it becomes one only when it rises PEAK_RISE or more.
     */
    private void lookUpPeak(GeoPoint pt, double ele, boolean sure) {
        if (pt == null || flow.tool == Flow.LINE) return;
        final int ask = ++heightAsk;
        if (sure) {
            subjectKind = 5;
            heightFrom = H_LOOKING;
        }
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            if (!Double.isNaN(ele)) Heights.remember(app, pt.getLatitude(), pt.getLongitude(), ele);
            double h = Heights.enabled ? Heights.prominence(app, pt.getLatitude(), pt.getLongitude()) : Double.NaN;
            runOnUiThread(() -> {
                if (ask != heightAsk || subject == null || Math.abs(subject.getLatitude() - pt.getLatitude()) > 1e-6 || Math.abs(subject.getLongitude() - pt.getLongitude()) > 1e-6) return;
                if (!Double.isNaN(h) && (h >= PEAK_RISE || sure && h >= 10)) {
                    subjectKind = 5;
                    subjectHeight = Math.round(h);
                    heightFrom = H_TERRAIN;
                } else if (sure) {
                    subjectKind = 5;
                    subjectHeight = FrameMath.KIND_HEIGHTS[5];
                    heightFrom = H_KIND;
                } else if (H_LOOKING.equals(heightFrom)) heightFrom = H_KIND;
                saveState();
                keepHeightOnSaved();
                if (flow.current() == Flow.SUBJECT || flow.current() == Flow.SUN) {
                    if (flow.current() == Flow.SUN && (findChosen || findMore)) findChanged();
                    else buildSheet();
                }
                if (you != null) map.redraw();
            });
        }, "peak-height").start();
    }

    /** 6.19.3 (owner: "if I moved my pin, I need to be able to undo"): the two points as they were before a move. */
    private final class PinsBefore {
        final GeoPoint you0 = you, subject0 = subject;
        final String name0 = subjectName, from0 = heightFrom, line0 = mapLineId, shot0 = savedShotId;
        final double height0 = subjectHeight;
        final int kind0 = subjectKind, armed0 = armed;
        final boolean retime0 = retimeShot;
        final int tool0 = flow.tool;

        /** Says the point moved, with Undo; only when it was on the map before (a first placing is no move). */
        void offer(boolean movedYou) {
            if (movedYou ? you0 == null : subject0 == null) return;
            String what = movedYou ? (flow.tool == Flow.NOW ? "Your place" : "You") : flow.tool == Flow.LINE ? "The far end" : "Your subject";
            say(what + " moved.", "Undo", () -> {
                if (flow.tool != tool0) return;
                you = you0;
                subject = subject0;
                subjectName = name0;
                heightFrom = from0;
                subjectHeight = height0;
                subjectKind = kind0;
                mapLineId = line0;
                armed = armed0;
                retimeShot = retime0;
                setSavedShot(shot0);
                if (movedYou && you != null) dropPin();
                saveState();
                refresh();
            });
        }
    }

    /** Puts the Subject (0) or You (1) at a point. */
    private void place(int which, GeoPoint pt) {
        held = null;
        PinsBefore before = new PinsBefore();
        if (tooClose(which == 0 ? you : subject, pt)) {
            say("That is on top of the other point. Pick a spot at least 10 m away.");
            return;
        }
        backupYou = backupSubject = null;
        endTapAsk();
        if (which == 0) {
            subject = pt;
            subjectName = null;
            newSubject();
            armed = 1;
            if (flow.tool == Flow.STAND) setStandTarget(true);   // 6.21: Where I'll stand looks at it
            lookUpHeight(pt);
        } else {
            you = pt;
            armed = 0;
            dropPin();
        }
        mapLineId = MAP_LINE; // a changed line is a new line, not the saved one any more
        setSavedShot(null);
        retimeShot = flow.current() == Flow.SHOT;   // the old moment is not lined up any more (Ali, 2026-11-15)
        saveState();
        refresh();
        before.offer(which == 1);                    // 6.41: the sheet says what Next does; not the bar too
    }

    /** 6.40: How you want it asks again for a new subject: no picture ringed, no Next. */
    private void newSubject() {
        if (!findChosen) return;
        findChosen = false;
        saveFind();
    }

    // ---- what sits over the map: the search bar, the map keys, the credit, the sheet ----

    private void buildChrome() {
        // The search bar, with the two ways out of the map at its end: Saved and Settings.
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.VERTICAL);
        topBar.setBackground(Ui.shape(this, p.panel, p.line, 16, false));
        // The step bar: Back, where you are in the tool, and the sun or the moon.
        stepRow = new LinearLayout(this);
        stepRow.setGravity(Gravity.CENTER_VERTICAL);
        stepRow.setMinimumHeight(Ui.dp(this, 52));
        Ui.IconButton back = new Ui.IconButton(this, p, Ui.Icon.BACK, "Back").bare();
        back.setOnClickListener(v -> onBackPressed());
        stepRow.addView(back);
        stepBack = back;
        stepText = Ui.text(this, "", 15, 700, p.text);
        stepText.setMaxLines(1);
        stepText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        stepRow.addView(stepText, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout bodyKey = new LinearLayout(this);
        bodyKey.setGravity(Gravity.CENTER_VERTICAL);
        bodyKey.setMinimumHeight(Ui.dp(this, 40));
        bodyKey.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        bodyKey.setBackground(Ui.shape(this, p.raised, p.line, 12, false));
        bodyIcon = new android.widget.ImageView(this);
        LinearLayout.LayoutParams bil = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
        bil.setMarginEnd(Ui.dp(this, 6));
        bodyKey.addView(bodyIcon, bil);
        bodyText = Ui.text(this, "Sun", 14, 600, p.text);
        bodyKey.addView(bodyText);
        android.widget.ImageView chev = new android.widget.ImageView(this);
        chev.setImageDrawable(Ui.icon(this, Ui.Icon.CHEV_DOWN, p.muted));
        LinearLayout.LayoutParams cvl = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
        cvl.setMarginStart(Ui.dp(this, 4));
        bodyKey.addView(chev, cvl);
        bodyKey.setClickable(true);
        Ui.pressable(bodyKey);
        bodyKey.setOnClickListener(v -> {
            if (flow.tool == Flow.NOW) {               // 4.10: Now also offers both, its default
                PickSheet.open(this, p, "Sun, moon or both", new String[]{"Sun", "Moon", "Both"}, null,
                        new Ui.Icon[]{Ui.Icon.SUN, Ui.Icon.MOON, Ui.Icon.BOTH}, new int[]{p.amber, p.violet, p.accent},
                        nowBoth ? 2 : flow.moon ? 1 : 0, i -> {
                            nowBoth = i == 2;
                            prefs.edit().putBoolean("now_both", nowBoth).apply();
                            if (i < 2 && (i == 1) != flow.moon) setMoon(i == 1);
                            else {
                                updateStepBar();
                                buildSheet();
                                map.redraw();
                            }
                        });
                return;
            }
            PickSheet.open(this, p, "Sun or moon", new String[]{"Sun", "Moon"}, null, new Ui.Icon[]{Ui.Icon.SUN, Ui.Icon.MOON},
                    new int[]{p.amber, p.violet}, flow.moon ? 1 : 0, i -> setMoon(i == 1));
        });
        LinearLayout.LayoutParams bkl = new LinearLayout.LayoutParams(-2, -2);
        bkl.setMarginEnd(Ui.dp(this, 8));
        stepRow.addView(bodyKey, bkl);
        // 6.39 (Ali, every run: three to five Backs to get Home): the masthead's disc is Home's, so it goes there
        homeKey = new Ui.IconButton(this, p, Ui.Icon.HOME, "Home");
        homeKey.setBackground(null);
        homeKey.tint(p.ink);
        homeKey.setVisibility(View.GONE);
        homeKey.setOnClickListener(v -> goHome());
        stepRow.addView(homeKey, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        topBar.addView(stepRow, new LinearLayout.LayoutParams(-1, -2));
        searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout find = new LinearLayout(this);
        find.setGravity(Gravity.CENTER_VERTICAL);
        find.setMinimumHeight(Ui.dp(this, 52));
        find.setPadding(Ui.dp(this, 14), 0, 0, 0);
        android.widget.ImageView glass = new android.widget.ImageView(this);
        glass.setImageDrawable(Ui.icon(this, Ui.Icon.SEARCH, p.muted));
        find.addView(glass, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView findText = Ui.text(this, "Search a place", 16, 500, p.muted);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, -2, 1f);
        fl.setMarginStart(Ui.dp(this, 10));
        find.addView(findText, fl);
        find.setClickable(true);
        find.setContentDescription("Search a place");
        find.setOnClickListener(v -> showSearch());
        searchRow.addView(find, new LinearLayout.LayoutParams(0, -2, 1f));
        View rule = new View(this);
        rule.setBackgroundColor(p.line);
        topBar.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1))));
        topBar.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));
        // Never change the layout from inside a layout pass: wait for it to end.
        topBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (b - t != ob - ot) topBar.post(this::applyInsets); });
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        tp.setMargins(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), 0);
        root.addView(topBar, tp);

        // Map keys down the right edge: the map look, and where I am.
        sideKeys = new MapKeys(this);
        layersKey = new Ui.IconButton(this, p, Ui.Icon.STACK, "Map look").onMap();
        layersKey.setOnClickListener(v -> showMapLook());   // 3.8: style and colours, seen on the map as they change
        sideKeys.addView(layersKey);
        Ui.IconButton locate = new Ui.IconButton(this, p, Ui.Icon.LOCATE, "Go to my location").onMap();
        locate.setOnClickListener(v -> askLocation());   // 3.23 (phase 3): the reason first, then Android asks
        sideKeys.addView(locate);
        locateKey = locate;
        if (map.tilts()) {
            // 3.15 (owner: "tilt to see the map in 3D, as an option"): the key tilts the map and stands the buildings
            // up; again, it lies flat with north up. Two fingers do the same.
            tiltKey = new Ui.IconButton(this, p, Ui.Icon.CUBE, "3D map").onMap();
            tiltKey.setOnClickListener(v -> {
                map.setTilted(!map.tilted());
                // 6.51: the day's paths stand up (or lie down): their room is another one
                map.view().postDelayed(() -> { if (!isFinishing()) centreDayShown(); }, 700);
            });
            sideKeys.addView(tiltKey);
            // 3.20 (owner: "add north button"): the needle shows where north is; a tap turns the map north up,
            // the tilt kept. Only where the map turns (the flat map is always north up).
            northKey = new Ui.IconButton(this, p, Ui.Icon.NORTH, "North up").onMap();
            northKey.setOnClickListener(v -> map.northUp());
            sideKeys.addView(northKey);
        }
        // 6.23 (owner: "a map editing feature"): set a mapped building's height, hide it, or draw one of your own
        editKey = new Ui.IconButton(this, p, Ui.Icon.EDIT, "Edit buildings").onMap();
        editKey.setOnClickListener(v -> toggleEditing());
        sideKeys.addView(editKey);
        pushMine();
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        sp.setMarginEnd(Ui.dp(this, 12));
        root.addView(sideKeys, sp);

        // Map credit, required by the map data licences. Plain small text: it is not a key.
        credit = Ui.text(this, styles[style].credit, 10, 500, p.muted);
        credit.setSingleLine(true);
        credit.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2));
        credit.setBackground(Ui.shape(this, Ui.withAlpha(p.bg, 190), 0, 6, false));
        FrameLayout.LayoutParams crp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        crp.setMarginStart(Ui.dp(this, 12));
        root.addView(credit, crp);

        sheet = new Sheet(this, p);
        sheet.setListener(new Sheet.Listener() {
            @Override public void onSheetMoved() { placeSnack(); }
            @Override public void onSheetSettled() {
                refitMap();
                // 6.57: Now's slim time scale only while the sheet is down (the chart shows the time once it is up)
                View box = nowSeek == null ? null : (View) nowSeek.getParent();
                if (box != null && box.getParent() == sheet.head && flow.current() == Flow.HERE && !wide) {
                    boolean down = sheet.stop() == Sheet.PEEK;
                    if ((box.getVisibility() == View.VISIBLE) != down) {
                        nowSeek.setTime(cursorMs);
                        box.setVisibility(down ? View.VISIBLE : View.GONE);
                        if (down) sheet.post(() -> { if (sheet.stop() == Sheet.PEEK) sheet.setStop(Sheet.PEEK, false); });
                    }
                }
            }
        });
        // The map is squeezed into the room above the sheet (owner, 3.8): what the sheet changes stays in sight.
        // 6.14 (Ali on Now: the sheet grew to hold the day after the bar was placed, and the bar lay over its answer)
        sheet.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) {
                squeezeMap();
                if (snack != null && snack.getVisibility() == View.VISIBLE) snack.post(this::placeSnack);
            }
        });
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        snack = new LinearLayout(this);
        snack.setGravity(Gravity.CENTER_VERTICAL);
        // 6.30 (review P1-3: the navy slab was the one colour not in the palette): the ink of the page (paper at night)
        snack.setBackground(Ui.shape(this, snackFill(), 0, p.pocketLike() ? p.keyRadius() : 14, false));
        snack.setVisibility(View.GONE);
        snack.setOnClickListener(v -> {              // 6.49: a tap on it puts it away
            snack.removeCallbacks(hideSnack);
            hideSnack.run();
        });
        FrameLayout.LayoutParams sn = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        sn.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        root.addView(snack, sn);

        // 4.1 (owner: "5 tabs in the main screen"): the tab bar stands on top of the top-level screens. Whatever is
        // added to or taken from the screen, it works out again whether it shows and which tab is lit.
        tabs = new TabBar(this, p, t -> {
            // 6.43 (blind runs: Saved opened on Trips, the shot was "not there"): pressed, Saved always starts with all of them
            if (t == TabBar.SAVED && trip == null) prefs.edit().putInt("saved_tab3", 0).apply();
            onTab(t);
        });
        tabs.setVisibility(View.GONE);
        root.addView(tabs, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.setOnHierarchyChangeListener(new android.view.ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) { if (child != tabs) root.post(MainActivity.this::updateTabs); }
            @Override public void onChildViewRemoved(View parent, View child) { if (child != tabs) root.post(MainActivity.this::updateTabs); }
        });
    }

    // ---- the tabs (4.1) ----

    /** Shown on Home, Now, Saved, People and Settings; hidden inside a tool, the viewfinder, search and the guides. */
    private void updateTabs() {
        if (tabs == null) return;
        boolean top = home != null || trip != null || people != null || settings != null
                || (flow.tool == Flow.NOW && home == null);
        boolean show = top && tutorial == null && welcome == null && frame == null && compose == null && search == null && mapLook == null
                && planner == null            // 4.2: the AI planner is a screen of its own, with Back
                && !editing;                  // 6.30: the edit screen is full screen
        int sel = settings != null ? TabBar.SETTINGS : people != null ? (people.showsSaves() ? TabBar.SAVED : TabBar.PEOPLE) : trip != null ? TabBar.SAVED
                : home != null ? TabBar.PLAN : TabBar.NOW;
        tabs.setVisibility(show ? View.VISIBLE : View.GONE);
        tabs.setInsetBottom(insetBottom);
        if (show) {
            if (sel != tabs.selected()) tabs.select(sel);
            if (root.getChildAt(root.getChildCount() - 1) != tabs) tabs.bringToFront();
        }
        tabsShown = show;
        applyShape();
        fitPages();
        applyBottoms();
        hideUnderPages();
    }

    /** What {@link #hideUnderPages} made invisible, to show again when the page above it goes. */
    private final java.util.Set<View> underPage = new java.util.HashSet<>();

    /**
     * 4.10.1 (owner: "after the update before last, when settings was full screen, the app animations became very laggy"):
     * a full page (Home, Saved, People, Settings, the AI planner, a guide, the viewfinder) is opaque, but Android still
     * draws everything under it on every frame: the map with its graded tiles, the sheet, the keys, and Home under the
     * pages that open over it. Settings as a page (4.9) made that three full screens a frame. What lies under the top page
     * is now invisible (its layout kept, so nothing moves), and shown again when the page goes.
     */
    private Object backCallback;        // android.window.OnBackInvokedCallback, when registered (6.29)

    /** True when Back would leave the app: Home showing, nothing over it (6.29). */
    boolean backLeavesApp() {
        return home != null && home.getVisibility() == View.VISIBLE && welcome == null && mapLook == null
                && tutorial == null && settings == null && frame == null && search == null && people == null
                && planner == null && trip == null && !editing && !PickSheet.isOpen(this);
    }

    private void updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean want = !backLeavesApp();
        android.window.OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (want && backCallback == null) {
            android.window.OnBackInvokedCallback cb = this::onBackPressed;
            d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            backCallback = cb;
        } else if (!want && backCallback != null) {
            d.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
    }

    /** For tests: whether the app holds Back now (6.29). */
    boolean holdsBackForTest() { return backCallback != null; }

    private void hideUnderPages() {
        if (root == null) return;
        int top = -1;
        for (int i = root.getChildCount() - 1; i >= 0 && top < 0; i--) {
            View v = root.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && isPage(v)) top = i;
        }
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            if (i < top) {
                if (v.getVisibility() == View.VISIBLE && v != sideKeys && v != tabs && v != tour) {   // the keys show or hide by the map's room; 5.10: never the tabs
                    v.setVisibility(View.INVISIBLE);
                    underPage.add(v);
                }
            } else if (underPage.remove(v) && v.getVisibility() == View.INVISIBLE) {
                v.setVisibility(View.VISIBLE);       // left alone if something else hid it meanwhile
            }
        }
        underPage.retainAll(childrenOfRoot());
        updateBackCallback();
        if (snack != null && snack.getVisibility() == View.VISIBLE) root.post(this::placeSnack);   // 6.49: its place is the screen's shown now
    }

    private java.util.Set<View> childrenOfRoot() {
        java.util.Set<View> out = new java.util.HashSet<>();
        for (int i = 0; i < root.getChildCount(); i++) out.add(root.getChildAt(i));
        return out;
    }

    private boolean isPage(View v) {
        return v != null && (v == home || v == trip || v == people || v == settings || v == planner || v == frame
                || v == tutorial || v == welcome);
    }

    /** The room at the foot of a screen: the navigation bar, and the tabs when they show. */
    int navBottomForTest() { return navBottom(); }

    private int navBottom() {
        return insetBottom + (tabsShown && !wide ? Ui.dp(this, TabBar.HEIGHT_DP) : 0);   // 5.1: a rail takes no height
    }

    private void applyBottoms() {
        int b = navBottom();
        if (home != null) home.setInsets(insetTop, b);
        if (settings != null) settings.setInsets(insetTop, b);
        if (trip != null) trip.setInsets(insetTop, b);
        if (people != null) people.setInsets(insetTop, b);
        if (wide) b = 0;                           // 5.1: the panel's own margin keeps it above the navigation bar
        if (b != sheetBottom) {
            sheetBottom = b;
            sheet.setInsets(insetTop, b);
        }
    }

    /** A tab pressed: the screens over Home close, then the one asked for opens (Saved, People, Settings over Home). */
    private void onTab(int t) {
        if (t == tabs.selected() && tabsShown && !(t == TabBar.SAVED && people != null)) {   // 6.41: not from Guides you saved
            // 6.38 (Ali, the Paris book open after Save the trip: a press on Saved did nothing): the shown tab goes to its
            // top, as other apps' tabs do: an open trip closes onto the trips
            // 6.43 (three blind runs looked for the shot they had just saved): onto All shots, where the tab always starts
            if (t == TabBar.SAVED && trip != null) trip.allShots();
            return;
        }
        setFromPeople(false);
        closeSettings();
        closePeople();
        closeTrip();
        if (t == TabBar.NOW) {
            if (flow.tool != Flow.NOW || home != null) startTool(Flow.NOW);
            return;
        }
        if (home == null) {                        // from Now: Home first, so Back from Saved comes back to it
            flow.tool = Flow.HOME;
            enterStep();
        }
        if (t == TabBar.SAVED) {                  // 4.19: the Saved tab opens on the shelf, not inside a trip
            prefs.edit().putBoolean("trip_reading", false).apply();
            showTrip();
        }
        else if (t == TabBar.PEOPLE) showPeople();
        else if (t == TabBar.SETTINGS) showSettings();
        updateTabs();
    }

    // ---- saying what happened, with a way back ----

    @Override public void say(String message) {
        say(message, null, null, null, null);
    }

    /** 5.0: the bar with Undo, for Saved (and Keep the shots when a trip was deleted). */
    @Override public void sayUndo(String message, Runnable undo, Runnable keep) {
        say(message, "Undo", undo, keep == null ? null : "Keep the shots", keep);
    }

    /**
     * 6.44 (6.42's testers: asked twice; 6.43's: Android's question with "no word from the app first"): the reason is said in
     * the bar as Android asks, beside its question; still one question.
     */
    private void why(String reason) { say(reason); }

    @Override public void say(String message, String action, Runnable run) {
        say(message, action, run, null, null);
    }

    /** A bar above the sheet: what happened, and up to two keys. It goes by itself after a few seconds. */
    private void say(String message, String a1, Runnable r1, String a2, Runnable r2) {
        // the bar is in the other theme; on the viewfinder, which is always dark, a shade lighter than its case
        boolean dark = frame != null;
        int ink = dark ? 0xFFF4F3EF : p.pocketLike() ? (p.night ? p.bg : 0xFFF4F3EF) : p.night ? 0xFF0F172A : 0xFFF3F5FA,
                key = dark && p.night ? p.accent : p.accentOnInverse();
        snack.setBackground(Ui.shape(this, dark ? 0xFF33312D : snackFill(), 0, p.pocketLike() ? p.keyRadius() : 14, false));
        tapAsked = false;
        boolean arriving = snack.getVisibility() != View.VISIBLE;
        snack.removeAllViews();
        // 6.10 (owner, a squeezed tip: "what is this"): a long message, or two actions, takes the bar's whole width and
        // its actions stand on a row under it, at its end (Android's own snackbar); a short one keeps its action beside it
        boolean stack = a2 != null || (a1 != null && message.length() > 44 && !dark && compose == null);
        snackStack = stack;
        snack.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        snack.setPadding(Ui.dp(this, 16), Ui.dp(this, stack ? 8 : 6), Ui.dp(this, stack ? 8 : 6), Ui.dp(this, stack ? 4 : 6));
        TextView t = Ui.text(this, message, 14, 500, ink);
        snackText = t;
        snackSmall = false;
        t.setLineSpacing(0, 1.12f);
        t.setPadding(0, Ui.dp(this, 8), stack ? Ui.dp(this, 8) : 0, stack ? Ui.dp(this, 2) : Ui.dp(this, 8));
        snack.addView(t, stack ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout keys = snack;
        if (stack) {
            keys = new LinearLayout(this);
            keys.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            snack.addView(keys, new LinearLayout.LayoutParams(-1, -2));
        }
        String[] names = {a1, a2};
        Runnable[] runs = {r1, r2};
        for (int i = 0; i < 2; i++) {
            if (names[i] == null) continue;
            final Runnable run = runs[i];
            TextView b = Ui.text(this, names[i], 14, 700, key);
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(Ui.dp(this, 44));
            b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
            b.setClickable(true);
            b.setOnClickListener(v -> {
                hideSnack.run();
                run.run();
            });
            keys.addView(b);
        }
        snack.setVisibility(View.VISIBLE);
        if (arriving && Reveal.motion(this)) {    // 6.30: it rises into place, 220 ms
            snack.setAlpha(0f);
            placeSnack();
            snack.setTranslationY(Ui.dp(this, snackAtTop ? -12 : 12));   // 6.32: from the top it comes down
            snack.animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(Ui.EASE_OUT).start();
        } else {
            snack.setAlpha(1f);
            snack.setTranslationY(0);
        }
        snack.bringToFront();
        for (View over : new View[]{trip, people, planner, settings, search, compose, frame, tutorial}) if (over != null) over.bringToFront();
        if (tabsShown) tabs.bringToFront();       // 5.10 (Ali): the pages came over the tabs, which were then hidden under them
        if (frame != null || trip != null || people != null || planner != null || search != null || compose != null) snack.bringToFront();   // said from those screens
        placeSnack();
        hideUnderPages();                          // the order changed: what is under the top page now
        snack.removeCallbacks(hideSnack);
        // 5.30 (phone audit of 5.26): Undo had gone when Ali reached for it; a bar with Undo stays 10 s
        // 6.17.1 (first-use run): "Look from here? Place it / No" went before it was answered; a question (two keys) stays 20 s
        int ms = names[0] == null ? 4000 : "Undo".equals(a1) ? 10000 : a2 != null ? 20000 : 7000;
        // 6.27 (audit): TalkBack reads the bar as it comes, and a bar with a key waits for its user: the phone's own
        // timeout, never gone while TalkBack is on (a deleted trip's Undo went before it could be reached)
        android.view.accessibility.AccessibilityManager am =
                (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        boolean talk = am != null && am.isTouchExplorationEnabled();
        if (am != null && Build.VERSION.SDK_INT >= 29) {
            ms = am.getRecommendedTimeoutMillis(ms, android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT
                    | (names[0] != null ? android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS : 0));
        }
        if (!(talk && names[0] != null)) snack.postDelayed(hideSnack, ms);
        if (talk) snack.announceForAccessibility(message);
    }

    /**
     * 6.30 (owner: "enhance animations for each transition going back and forth"): a page comes in and goes out the way
     * it is reached. A tab's page (Saved, People, Settings) rises 12 dp as it fades in (260 ms); the Trip planner comes in
     * from the side (300 ms); search and the viewfinder rise from below (300 ms). Every page leaves faster than it came
     * (180 ms), drawn on the root's overlay so it is out of the screen's views at once (touches and the tests see what is
     * under it). Exponential ease-out in, ease-in out; nothing moves with animations off.
     */
    static final int PAGE_TAB = 0, PAGE_PUSH = 1, PAGE_UP = 2;

    private void pageIn(View v, int how) {
        if (v == null || !Reveal.motion(this)) return;
        v.animate().cancel();
        v.setAlpha(0f);
        if (how == PAGE_PUSH) v.setTranslationX(Ui.dp(this, 40));
        else v.setTranslationY(Ui.dp(this, how == PAGE_UP ? 36 : 12));
        v.animate().alpha(1f).translationX(0).translationY(0).setDuration(how == PAGE_TAB ? 260 : 300)
                .setInterpolator(Ui.EASE_OUT).start();
    }

    private void pageOut(View v, int how) {
        if (v == null) return;
        // Saved (its trip maps are released when it leaves the window) and the viewfinder (its sensors and camera) are
        // not moved to the overlay, which would attach them again: they go at once, as before
        if (!Reveal.motion(this) || v.getParent() != root || v.getWidth() == 0 || v instanceof Trip || v instanceof FrameScreen) {
            root.removeView(v);
            return;
        }
        v.animate().cancel();
        root.removeView(v);
        root.getOverlay().add(v);
        android.view.ViewPropertyAnimator a = v.animate().alpha(0f).setDuration(180).setInterpolator(Ui.EASE_IN);
        if (how == PAGE_PUSH) a.translationX(Ui.dp(this, 40));
        else a.translationY(Ui.dp(this, how == PAGE_UP ? 24 : 8));
        a.withEndAction(() -> root.getOverlay().remove(v)).start();
    }

    /**
     * 6.30: a step changes with its sheet's words sliding the way the step goes, forward from the right, back from the
     * left (220 ms); the map stays put, so only what changed moves.
     */
    private int lastStepPos = -1;
    private int lastStepTool = -1;

    private void slideSheet() {
        int pos = flow.position(), tool = flow.tool;
        boolean fromHome = lastStepTool == Flow.HOME || lastStepTool < 0;
        // 6.32 (owner: "when choosing a mode it doesn't animate at all, revise all to and from"): a path taken from the
        // Shot planner's question, or back to it, slides as a step does (the count runs on through the branches, 6.25);
        // a mode entered from Home rises in under its step bar
        int dir = fromHome ? 0 : lastStepPos < 0 ? 1 : Integer.compare(pos, lastStepPos);
        if (!fromHome && dir == 0 && tool != lastStepTool) dir = 1;
        lastStepPos = pos;
        lastStepTool = tool;
        if (sheet == null || !Reveal.motion(this) || frame != null) return;
        if (fromHome) {
            float dy = Ui.dp(this, 64);
            for (View v : new View[]{sheet}) {
                v.animate().cancel();
                v.setTranslationY(dy);
                v.setAlpha(0f);
                v.animate().translationY(0).alpha(1f).setDuration(320).setInterpolator(Ui.EASE_OUT).start();
            }
            if (topBar != null) {
                topBar.animate().cancel();
                topBar.setTranslationY(-Ui.dp(this, 16));
                topBar.setAlpha(0f);
                topBar.animate().translationY(0).alpha(1f).setDuration(280).setStartDelay(40).setInterpolator(Ui.EASE_OUT).start();
            }
            return;
        }
        if (dir == 0) return;
        float dx = Ui.dp(this, 40) * dir;
        for (View v : new View[]{sheet.head, sheet.body}) {
            v.animate().cancel();
            v.setTranslationX(dx);
            v.setAlpha(0f);
            v.animate().translationX(0).alpha(1f).setDuration(260).setInterpolator(Ui.EASE_OUT).start();
        }
    }

    /** 6.30: the bar's fill: the page's ink on Pocket map and Almanac (paper at night), the other theme elsewhere. */
    private int snackFill() {
        if (p.pocketLike()) return p.night ? p.text : 0xFF1C1B19;
        return p.night ? 0xFFE8EEFC : 0xFF0F172A;
    }

    private boolean snackAtTop;                  // 6.32: the bar lies at the top of a picture (the viewfinder, Compose)

    private View sayOver;                        // 6.49: the title the words stand in for, hidden meanwhile
    private boolean snackSmall;                  // drawn for a title's place
    private TextView snackText;
    private boolean snackStack;

    private void uncoverTitle() {
        if (sayOver != null) sayOver.setAlpha(1f);
        sayOver = null;
    }

    /** The bar's own measures (0), or smaller words and no air, to stand in a title's place. */
    private void dressSnack(float sp) {
        snackSmall = sp > 0;
        boolean stack = snackStack;
        if (snackSmall) {
            boolean keyed = snack.getChildCount() > 1;       // the key's own 44 dp is the bar's height then
            snack.setPadding(Ui.dp(this, 10), Ui.dp(this, keyed ? 0 : 3), Ui.dp(this, keyed ? 2 : 10), Ui.dp(this, keyed ? 0 : 3));
        }
        else snack.setPadding(Ui.dp(this, 16), Ui.dp(this, stack ? 8 : 6), Ui.dp(this, stack ? 8 : 6), Ui.dp(this, stack ? 4 : 6));
        snackText.setTextSize(snackSmall ? sp : 14);
        snackText.setLineSpacing(0, snackSmall ? 1f : 1.12f);
        if (snackSmall) snackText.setPadding(0, 0, 0, 0);
        else snackText.setPadding(0, Ui.dp(this, 8), stack ? Ui.dp(this, 8) : 0, stack ? Ui.dp(this, 2) : Ui.dp(this, 8));
    }

    /** Puts the bar in a title's place when it fits; with must, there even when it stands a little over it. */
    private boolean inTitle(int[] s, boolean must) {
        int w = s[2] - s[0], room = s[3] - s[1];
        if (snackText == null || w < Ui.dp(this, 80) || (snackStack && !must)) return false;
        int h = 0;
        for (float sp : new float[]{14, 13, 12}) {
            dressSnack(sp);
            snack.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            h = snack.getMeasuredHeight();
            if (h <= room) break;
        }
        if (h > room && !must) return false;
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) snack.getLayoutParams();
        int top = h > room ? s[1] : s[1] + (room - h) / 2;
        if (l.width != w || l.gravity != (Gravity.TOP | Gravity.START) || l.leftMargin != s[0] || l.topMargin != top) {
            l.width = w;
            l.gravity = Gravity.TOP | Gravity.START;
            l.setMargins(s[0], top, 0, 0);
            l.setMarginStart(s[0]);
            l.setMarginEnd(0);
        }
        snack.setLayoutParams(l);
        return true;
    }

    private void placeSnack() {
        if (snack == null || snack.getVisibility() != View.VISIBLE) return;
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) snack.getLayoutParams();
        boolean overMap = frame == null && trip == null && search == null && compose == null;
        // 6.49 (owner: "the popup locations is annoying", the bar on the subject while walking): what is said takes the place
        // of the title at the top, between its keys: always on the viewfinder and Compose it yourself, whose picture it never
        // covers now, and over the map when it fits there. Else, over the map, above the sheet; on a page, above the tabs
        int[] top = null;
        if (tutorial == null) {
            int[] s = null;
            View title = null;
            View host = frame != null ? frame : compose;
            if (host != null && host.getWidth() > 0) {
                s = frame != null ? frame.titleSlot() : compose.titleSlot();
                for (int i = 0; i < 4; i++) s[i] += i % 2 == 0 ? host.getLeft() : host.getTop();
                title = frame != null ? frame.titleView() : null;
            } else if (host == null && overMap && !wide && !editing && home == null && people == null && settings == null && planner == null
                    && welcome == null && topBar.getVisibility() == View.VISIBLE && stepRow.getHeight() > 0) {
                int g = Ui.dp(this, 4), x = topBar.getLeft() + stepRow.getLeft(), y = topBar.getTop() + stepRow.getTop();
                s = new int[]{x + stepText.getLeft() + g, y + g / 2, x + stepText.getRight() - g, y + stepRow.getHeight() - g / 2};
                title = stepText;
            }
            if (s != null && inTitle(s, host != null)) {
                if (title != sayOver) uncoverTitle();
                sayOver = title;
                if (title != null) title.setAlpha(0f);
                snackAtTop = true;
                return;
            }
        }
        uncoverTitle();
        if (snackSmall) dressSnack(0);
        if (top == null && wide && !editing && overMap && home == null && people == null && settings == null
                && planner == null && tutorial == null && sideKeys != null) {
            // 6.35 (audit P2: beside the side panel the bar lay over the map's foot, its credit, scale and the line's
            // end): at the top of the map, between the panel and the map's keys, where nothing is drawn
            int start = railW() + panelW();
            int end = roomW() - (sideKeys.getVisibility() == View.VISIBLE && sideKeys.getWidth() > 0
                    ? sideKeys.getWidth() + Ui.dp(this, 12) : 0);
            top = new int[]{start, insetTop + Ui.dp(this, 12), end};
        }
        snackAtTop = top != null;
        if (top != null) {
            int m = Ui.dp(this, 12);
            int w = Math.min(top[2] - top[0] - 2 * m, Ui.dp(this, 560));
            l.width = w;
            l.gravity = Gravity.TOP | Gravity.START;
            l.setMargins(top[0] + (top[2] - top[0] - w) / 2, top[1], 0, 0);
            l.setMarginStart(l.leftMargin);
            l.setMarginEnd(0);
            snack.setLayoutParams(l);
            return;
        }
        if ((l.gravity & Gravity.TOP) == Gravity.TOP) { l.topMargin = 0; l.gravity = Gravity.BOTTOM; l.width = -2; }
        if (editing && editFoot != null) {
            // 6.30: the edit screen: just over its foot, across the screen
            int bottom = editFootH() + Ui.dp(this, 12);
            l.width = -1;
            l.gravity = Gravity.BOTTOM;
            l.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), bottom);
            snack.setLayoutParams(l);
            return;
        }
        if (wide) {
            // 5.1: landscape: at the foot of the map, beside the panel (or of the page, beside the rail), never too wide
            boolean besidePanel = overMap && home == null && people == null && settings == null && planner == null
                    && tutorial == null;
            int start = (besidePanel ? railW() + panelW() : railW()) + Ui.dp(this, 12);
            int w = Math.min(roomW() - start - Ui.dp(this, 12), Ui.dp(this, 560));
            int bottom = insetBottom + Ui.dp(this, 12);
            if (l.width != w || l.leftMargin != start || l.bottomMargin != bottom || l.gravity != (Gravity.BOTTOM | Gravity.START)) {
                l.width = w;
                l.gravity = Gravity.BOTTOM | Gravity.START;
                l.setMargins(start, 0, 0, bottom);
                l.setMarginStart(start);
                snack.setLayoutParams(l);
            }
            return;
        }
        if (l.width != -1 || l.gravity != Gravity.BOTTOM) {
            l.width = -1;
            l.gravity = Gravity.BOTTOM;
            l.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), l.bottomMargin);
            l.setMarginStart(Ui.dp(this, 12));
            l.setMarginEnd(Ui.dp(this, 12));
            snack.setLayoutParams(l);
        }
        int want = (overMap ? Math.max(sheet.getHeight(), navBottom()) : navBottom()) + Ui.dp(this, 12);
        // 4.13 (audit: on Now the tall sheet pushed the bar over the step bar and its Back): never above the step bar
        if (overMap && topBar != null && topBar.getVisibility() == View.VISIBLE && root.getHeight() > 0) {
            if (snack.getHeight() == 0) snack.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth(), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int h = snack.getHeight() > 0 ? snack.getHeight() : snack.getMeasuredHeight();
            int room = root.getHeight() - topBar.getBottom() - Ui.dp(this, 8) - h;
            if (room > 0) want = Math.min(want, room);
        }
        if (l.bottomMargin != want) {
            l.bottomMargin = want;
            snack.setLayoutParams(l);
        }
    }

    // ---- the sheet: the first steps, where to stand, or the answer ----

    private String lastHeadKey, lastHeadline, lastHeadSub;   // 5.29: the head kept while the same line is worked out again

    private void refresh() {
        generation++; // anything still being worked out is now out of date
        foundSun = foundMoon = null;
        nearSun = nearMoon = null;
        otherSideMs = 0;
        rawLine = null;
        streetTurn = null;
        flow.placed = streetPlaced();
        if (!flow.placed) streetPick = false;
        working = false;
        GeoPoint anchor = flow.current() == Flow.HERE && here != null ? here : subject != null ? subject : you;
        if (anchor != null) {
            tz = Zones.of(this, anchor.getLatitude(), anchor.getLongitude());
            Zones.fetch(this, anchor.getLatitude(), anchor.getLongitude(), () -> { if (!isFinishing()) refresh(); });
        }
        if (you != null && subject != null) {
            compute();
            // The two grounds, for Your shot and the viewfinder; the words appear when they come.
            Heights.fetch(this, new double[]{you.getLatitude(), subject.getLatitude()},
                    new double[]{you.getLongitude(), subject.getLongitude()},
                    () -> {
                        if (isFinishing() || home != null || you == null || subject == null) return;
                        if (mode == 0 && hiddenBelow() > 0) {   // the subject's ground hides some times: find them again
                            generation++;
                            compute();
                        }
                        buildSheet();
                    });
            // 3.14 (owner: a sunset went behind a block): the buildings this way, when Settings counts them
            Buildings.fetch(this, you.getLatitude(), you.getLongitude(), lineBearing(), () -> {
                if (isFinishing() || home != null || you == null || subject == null) return;
                if (buildingsUp() > -1) {
                    generation++;
                    compute();
                }
                buildSheet();
            });
            if (streetPlaced()) {                  // 6.40: and what hides the sun looking the other way
                final GeoPoint u = you;
                Runnable again = () -> {
                    if (isFinishing() || home != null || you != u || !streetPlaced()) return;
                    generation++;
                    compute();
                };
                Buildings.fetch(this, subject.getLatitude(), subject.getLongitude(), Astro.norm360(lineBearing() + 180), again);
                double[][] there = turned(this::landPoints);
                Heights.fetch(this, there[0], there[1], again);
            }
            // 3.12 (owner): the land this way, out to 25 km, so a sun "on the horizon" is not one behind a hill
            double[][] land = landPoints();
            Heights.fetch(this, land[0], land[1], () -> {
                if (isFinishing() || home != null || you == null || subject == null) return;
                if (landHorizon() > -1) {          // the land stands up this way: find the times again
                    generation++;
                    compute();
                }
                buildSheet();
            });
        }
        buildSheet();
    }

    private String sheetFor = "";   // the tool and step the sheet was last built for

    private void buildSheet() {
        String at = flow.tool + ":" + flow.current();
        if (!at.equals(sheetFor)) sheet.scrollToTop();   // 3.25 (phase 3 B-09): a new step opens at its top
        sheetFor = at;
        sheet.head.removeAllViews();
        sheet.body.removeAllViews();
        body = null;
        sunRead = moonRead = null;
        sheet.setHint(true);                  // 6.33: a step that has nothing more under its half height turns it off
        renderStep();
        sheet.headChanged();
        map.redraw();
        updateShadows();
    }

    private String shadowKey = "";

    /**
     * 3.17: the shadows on the 3D map. 3.17.1: they follow the time: on the Day chart the body is where the cursor is
     * (every drag moves them); otherwise it is the moment the map shows (the soonest of the body chosen, on the line).
     * From the buildings read here and the subject; only while tilted.
     */
    private void updateShadows() {
        updateTerrain(true);
        try {
            updateShadowsNow();
        } catch (Throwable t) {             // shadows are a nicety: they must never end the app
            CrashLog.caught(this, "updateShadows", t);
            shadowKey = "";
        }
    }

    private void updateShadowsNow() {
        if (map != null && map.tilts() && home == null && flow.current() == Flow.HERE) {
            hereShadows();
            return;
        }
        if (map == null || !map.tilts() || home != null || you == null || subject == null) return;
        double az = Double.NaN, alt = Double.NaN;
        long when = 0;
        if (tab == 1 && sunHits != null) {
            double[] pos = flow.moon ? Astro.moon(cursorMs, you.getLatitude(), you.getLongitude())
                    : Astro.sun(cursorMs, you.getLatitude(), you.getLongitude());
            az = pos[0];
            alt = pos[1];
            when = cursorMs / 30000;        // half a minute: the sun moves about 0.1 degree
        } else {
            Astro.Hit h = flow.moon ? (foundMoon == null ? null : foundMoon.next) : (foundSun == null ? null : foundSun.next);
            if (h != null) {
                az = lineBearing();
                alt = h.alt;
                when = h.timeMs;
            }
        }
        Buildings.Area a = Double.isNaN(alt) || !Buildings.on(this) ? null : Buildings.get(this, you.getLatitude(), you.getLongitude(), lineBearing());
        double alpha = Double.isNaN(alt) || !Shadows.on(this) ? 0 : 0.45 * Shadows.strength(alt, flow.moon);
        String key = alpha <= 0 ? "" : when + "|" + Math.round(az * 10) + "|" + System.identityHashCode(a) + "|" + subject.getLatitude()
                + "|" + subject.getLongitude() + "|" + you.getLatitude() + "|" + you.getLongitude() + "|" + shotHeight()
                + "|" + subjectKind + "|" + mode + "|" + Math.round(alpha * 100);
        if (key.equals(shadowKey)) return;
        shadowKey = key;
        if (key.isEmpty()) {
            map.setShadows(null, 0);
            return;
        }
        StringBuilder sb = new StringBuilder("{\"type\":\"FeatureCollection\",\"features\":[");
        int n = 0;
        if (a != null) {
            double pe = a.east(subject.getLongitude()), pn = a.north(subject.getLatitude());
            for (Buildings.B b : a.list) {
                if (Buildings.inside(b, pe, pn) || Buildings.distanceTo(b, pe, pn) < Buildings.SUBJECT_WITHIN) continue;   // the subject's own
                double[][] hull = Shadows.part(b.e, b.n, b.base, b.height, az, alt);
                if (hull == null) continue;
                n = shadowPolygon(sb, n, a.lat, a.lon, hull);
            }
        }
        double[] v = Shadows.vector(az, alt, shotHeight());
        if (v != null) {
            double w = shotHeight() * FrameMath.KIND_WIDTHS[subjectKind];
            double viewAz = Astro.bearing(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
            double[][] q = Shadows.flat(0, 0, viewAz, w, v[0], v[1]);
            n = shadowPolygon(sb, n, subject.getLatitude(), subject.getLongitude(), q);
        }
        sb.append("]}");
        map.setShadows(sb.toString(), alpha);
    }

    // ---- terrain shadows (6.56, owner: "I want terrain shadows") ----

    private double terrainPart;                  // how much of the box is shaded (the tests)
    double terrainForTest() { return terrainShown ? terrainPart : 0; }
    void nowAtForTest(long ms) {
        cursorMs = ms;
        updateNowRead();
        if (dayChart != null) dayChart.setCursor(ms);
        updateShadows();
        map.redraw();
    }

    private String terrainKey = "";
    private boolean terrainShown;
    private Terrain.Box terrainBox;              // what the shade was last worked out over
    private long terrainAsked;

    /** Whose shadows Now draws with both bodies on the map: the sun's while it is up, else the moon's. */
    private boolean shadowMoon(long ms, GeoPoint at) {
        if (!nowBoth || flow.current() != Flow.HERE) return flow.moon;
        return Astro.sun(ms, at.getLatitude(), at.getLongitude())[1] < -0.3;
    }

    /** The time the map shows on this step; 0 when it shows none. */
    private long shadedTime() {
        int step = flow.current();
        if (step == Flow.HERE) return here == null ? 0 : cursorMs;
        if (step == Flow.SHOT && shotMs > 0) return shotMs;
        if (flow.tool == Flow.STAND) return you == null ? 0 : cursorMs > 0 ? cursorMs : System.currentTimeMillis();
        if (step == Flow.SPOTS) {
            Spots.Run r = findRuns == null || findRuns.isEmpty() ? null : pickedRun();
            return r == null || r.days.isEmpty() ? 0 : r.days.get(0).timeMs;
        }
        if (you == null || subject == null) return 0;
        if (tab == 1 && sunHits != null) return cursorMs;
        Astro.Found f = flow.moon ? foundMoon : foundSun;
        return f == null || f.next == null ? 0 : f.next.timeMs;
    }

    /**
     * What the hills leave in the shade at the time the map shows, over the part of the map in sight and a little round
     * it, flat or tilted. {@code quick}: the time may be on the move (a drag), so a coarse picture first and the full one
     * once it rests.
     */
    private void updateTerrain(boolean quick) {
        try {
            root.removeCallbacks(terrainFine);
            updateTerrainNow(quick);
        } catch (Throwable t) {
            CrashLog.caught(this, "updateTerrain", t);
        }
    }

    private final Runnable terrainFine = () -> updateTerrain(false);

    private void updateTerrainNow(boolean quick) {
        if (map == null || !map.ready() || !Terrain.enabled) return;
        long ms = home != null || !Shadows.on(this) || map.zoom() < Terrain.LEAST_ZOOM ? 0 : shadedTime();
        GeoPoint c = map.center();
        boolean moonBody = ms != 0 && shadowMoon(ms, c);
        double[] pos = ms == 0 ? null : moonBody ? Astro.moon(ms, c.getLatitude(), c.getLongitude())
                : Astro.sun(ms, c.getLatitude(), c.getLongitude());
        double alpha = pos == null ? 0 : 0.42 * Terrain.strength(pos[1], moonBody);
        Terrain.Box sight = alpha <= 0.01 ? null : inSight();
        if (sight == null) {
            Terrain.drop();
            if (!terrainKey.isEmpty() || terrainShown) {
                terrainKey = "";
                map.setTerrain(null, 0, 0, null, 0);
                terrainShown = false;
                showCredit();
            }
            return;
        }
        // The land is worked out a little wider than the map, so a small move keeps it
        double most = Math.max(sight.wide(), sight.tall());
        if (terrainBox == null || !terrainBox.holds(sight) || Math.max(terrainBox.wide(), terrainBox.tall()) > most * 2.2) {
            terrainBox = sight.grown(most * 0.2);
        }
        String key = terrainBox.key() + "|" + Math.round(pos[0] * 5) + "|" + Math.round(pos[1] * 10) + "|" + moonBody;
        long now = android.os.SystemClock.uptimeMillis();
        boolean coarse = quick && now - terrainAsked < 500;
        if (key.equals(terrainKey)) return;
        terrainAsked = now;
        if (coarse) root.postDelayed(terrainFine, 260);
        else terrainKey = key;
        int side = coarse ? Terrain.QUICK : Terrain.GRID;
        double big = Math.max(terrainBox.wide(), terrainBox.tall());
        int w = Math.max(8, (int) Math.round(side * terrainBox.wide() / big)), h = Math.max(8, (int) Math.round(side * terrainBox.tall() / big));
        Terrain.ask(this, new Terrain.Ask(terrainBox, w, h, pos[0], pos[1], (shade, a) -> {
            if (isFinishing() || map == null || a.box != terrainBox) return;
            int dark = 0;
            if (shade != null) for (byte b : shade) if ((b & 255) > 30) dark++;
            boolean any = dark > 0;
            terrainPart = shade == null ? 0 : dark / (double) shade.length;
            map.setTerrain(any ? shade : null, a.w, a.h, a.box, alpha);
            if (shade == null) terrainKey = "";          // no heights (no network): asked again with the next change
            if (any != terrainShown) {
                terrainShown = any;
                showCredit();
            }
        }));
    }

    /** The part of the world on the map view, no more than two and a half screens of it when it is tilted; null if unknown. */
    private Terrain.Box inSight() {
        int w = map.view().getWidth(), h = map.view().getHeight();
        if (w < 40 || h < 40) return null;
        GeoPoint c = map.center(), l = map.fromPixels(w / 2f - 50, h / 2f), r = map.fromPixels(w / 2f + 50, h / 2f);
        if (c == null || l == null || r == null) return null;
        double cx = Terrain.wx(c.getLongitude()), cy = Terrain.wy(c.getLatitude());
        double px = Math.hypot(Terrain.wx(r.getLongitude()) - Terrain.wx(l.getLongitude()),
                Terrain.wy(r.getLatitude()) - Terrain.wy(l.getLatitude())) / 100;
        if (!(px > 0) || px > 1e-2) return null;
        double most = 1.25 * px * Math.max(w, h), x0 = cx, x1 = cx, y0 = cy, y1 = cy;
        for (int i = 0; i < 4; i++) {
            GeoPoint g = map.fromPixels(i % 2 == 0 ? 0 : w, i < 2 ? 0 : h);
            if (g == null) return null;
            double x = Terrain.wx(g.getLongitude()), y = Terrain.wy(g.getLatitude());
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
        }
        return new Terrain.Box(Math.max(x0, cx - most), Math.max(0, Math.max(y0, cy - most)), Math.min(x1, cx + most),
                Math.min(1, Math.min(y1, cy + most)));
    }

    /** Now (3.24): the shadows of the buildings round where you are, at the time on the chart. */
    private void hereShadows() {
        if (here == null) return;
        // 6.56: with both on the map, the sun's shadows while it is up, else the moon's
        boolean moonBody = shadowMoon(cursorMs, here);
        double[] pos = moonBody ? Astro.moon(cursorMs, here.getLatitude(), here.getLongitude())
                : Astro.sun(cursorMs, here.getLatitude(), here.getLongitude());
        Buildings.Area a = Buildings.on(this) ? Buildings.around(here.getLatitude(), here.getLongitude(), 60) : null;
        double alpha = !Shadows.on(this) ? 0 : 0.45 * Shadows.strength(pos[1], moonBody);
        String key = alpha <= 0 || a == null ? "" : "here|" + cursorMs / 30000 + "|" + Math.round(pos[0] * 10) + "|"
                + System.identityHashCode(a) + "|" + Math.round(alpha * 100);
        if (key.equals(shadowKey)) return;
        shadowKey = key;
        if (key.isEmpty()) {
            map.setShadows(null, 0);
            return;
        }
        StringBuilder sb = new StringBuilder("{\"type\":\"FeatureCollection\",\"features\":[");
        int n = 0;
        for (Buildings.B b : a.list) {
            double[][] hull = Shadows.part(b.e, b.n, b.base, b.height, pos[0], pos[1]);
            if (hull == null) continue;
            n = shadowPolygon(sb, n, a.lat, a.lon, hull);
        }
        sb.append("]}");
        map.setShadows(sb.toString(), alpha);
    }

    /** One polygon feature, its corners in metres east and north of (lat0, lon0); returns the count so far. */
    private static int shadowPolygon(StringBuilder sb, int n, double lat0, double lon0, double[][] ring) {
        double mLat = Math.toRadians(1) * FrameMath.EARTH_R, mLon = mLat * Math.cos(Math.toRadians(lat0));
        if (n > 0) sb.append(',');
        sb.append("{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[");
        int m = ring[0].length;
        for (int i = 0; i <= m; i++) {
            int j = i % m;
            if (i > 0) sb.append(',');
            sb.append('[').append(String.format(java.util.Locale.US, "%.7f,%.7f", lon0 + ring[0][j] / mLon, lat0 + ring[1][j] / mLat)).append(']');
        }
        sb.append("]]}}");
        return n + 1;
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(this, dp);
        return l;
    }

    private LinearLayout.LayoutParams wrapTop(int dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
        l.topMargin = Ui.dp(this, dp);
        return l;
    }

    private FrameLayout badge(boolean moon, boolean horizon, double lit, long ms) {
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.shape(this, p.raised, p.line, 24, false));
        Ui.GlyphView.Kind kind = moon ? (horizon ? Ui.GlyphView.Kind.MOON_HORIZON : Ui.GlyphView.Kind.MOON)
                : (horizon ? Ui.GlyphView.Kind.SUN_HORIZON : Ui.GlyphView.Kind.SUN);
        Ui.GlyphView glyph = new Ui.GlyphView(this, kind, moon ? p.violet : p.amber, 26);
        if (moon) glyph.setMoon((float) lit, Astro.moonWaxing(ms));
        badge.addView(glyph, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        badge.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        return badge;
    }

    /** The head of the sheet: a badge, the answer in large words, one line under it, and the keys at the end. */
    private LinearLayout headRow(View badge, String headline, String sub, View... keys) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (badge != null) row.addView(badge);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView h = Ui.text(this, headline, 20, 700, p.text);
        h.setText(Ui.keyed(p, headline, Ui.timeIn(headline)));   // 6.28: the time in the body's colour, as Home's key words
        h.setMaxLines(1);
        h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(h);
        TextView s = Ui.text(this, sub, 13.5f, 400, p.muted);
        s.setMaxLines(2);
        col.addView(s, top(2));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        if (badge != null) cl.setMarginStart(Ui.dp(this, 12));
        row.addView(col, cl);
        for (View key : keys) {
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
            kl.setMarginStart(Ui.dp(this, 8));
            row.addView(key, kl);
        }
        return row;
    }

    /** The key with three dots: what is done to the line as a whole. The quiet place for Clear. */
    private Ui.IconButton moreKey() {
        Ui.IconButton more = new Ui.IconButton(this, p, Ui.Icon.MORE, "More").small();
        more.setOnClickListener(v -> {
            // 6.41: the app's own list, as every other one; only what has no key of its own (6.40)
            List<String> names = new ArrayList<>();
            List<Ui.Icon> icons = new ArrayList<>();
            List<Runnable> runs = new ArrayList<>();
            GeoPoint pin = flow.current() == Flow.YOU ? you : flow.current() == Flow.SUBJECT ? subject : null;
            if (pin != null) {
                MySpots.Spot mine = MySpots.at(this, pin.getLatitude(), pin.getLongitude());
                names.add(mine == null ? "Save this spot" : "Saved as " + mine.name);
                icons.add(Ui.Icon.SAVED);
                runs.add(() -> mySpot(pin, mine));
            }
            if (you != null && subject != null && flow.current() == Flow.WHEN && !streetPlaced()) {
                names.add("Swap the two ends");
                icons.add(Ui.Icon.MOVE);
                runs.add(this::swapPoints);
            }
            if (flow.bodyInMore()) {
                names.add(flow.moon ? "The sun instead" : "The moon instead");
                icons.add(flow.moon ? Ui.Icon.SUN : Ui.Icon.MOON);
                runs.add(() -> setMoon(!flow.moon));
            }
            names.add("Guide: " + Flow.toolName(flow.tool));   // 3.20: its guide again
            icons.add(Ui.Icon.GUIDE);
            runs.add(this::showToolGuide);
            if (flow.current() != Flow.SHOT) {                 // 6.41: a finished shot has nothing to clear
                names.add("Clear");
                icons.add(Ui.Icon.CLOSE);
                runs.add(this::clearLine);
            }
            if (!mastOn) {                                     // 6.25 (review W3: three or four Backs to get Home)
                names.add("Home");
                icons.add(Ui.Icon.HOME);
                runs.add(this::goHome);
            }
            PickSheet.open(this, p, "More", names.toArray(new String[0]), null, icons.toArray(new Ui.Icon[0]), null, -1,
                    i -> runs.get(i).run());
        });
        return more;
    }

    /** "18 m lower than the subject's ground", or "" when the grounds are not known or nearly level. */
    private String groundWords(double youLat, double youLon) {
        double d = Heights.difference(this, youLat, youLon, subject.getLatitude(), subject.getLongitude());
        if (Double.isNaN(d) || Math.abs(d) < 3) return "";
        return Fmt.height(Math.abs(d)) + (d > 0 ? " lower" : " higher") + (street() ? " than the ground at the far end" : " than the subject's ground");
    }

    /** The subject's height: typed, or the usual height of its kind. */
    private double heightNow() {
        // 3.24: Line up a street's far end is a point: no kind, no usual height (one typed in the viewfinder counts)
        if (flow.tool == Flow.LINE) return subjectHeight;
        return subjectHeight > 0 ? subjectHeight : FrameMath.KIND_HEIGHTS[subjectKind];
    }

    /** 6.26.1: the subject's height as drawn and saved: none for a line of sight (heightNow keeps a kind's for the sums). */
    private double shotHeight() {
        if (flow.tool != Flow.LINE && H_NONE.equals(heightFrom)) return 0;
        return heightNow();
    }

    /** 6.26 (owner): the height a saved shot keeps: none when the subject is only a line of sight. */
    private double heightToSave() {
        return shotHeight();
    }

    /** What the point the line ends at is called: the far end (Line up a street, 3.24) or the subject. */
    private String endWord() { return street() ? "the far end" : "the subject"; }

    /**
     * Is the line's end a street's far end (Line up a street, 3.24), not a subject? A saved shot of another tool opens in
     * Line up a street too; its subject has a height, so it keeps its words.
     */
    private boolean street() { return flow.tool == Flow.LINE && subjectHeight <= 0; }

    /** The map ends where the sheet begins (a little under its rounded top), so nothing it shows is hidden. */
    private void squeezeMap() {
        if (map == null || sheet == null) return;
        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) map.view().getLayoutParams();
        if (l == null) return;
        if (editing && editFoot != null) {
            // 6.30: the edit screen: the map across the whole screen, down to its foot
            int foot = editFootH();
            if (l.leftMargin != 0 || l.bottomMargin != foot) {
                l.leftMargin = 0;
                l.bottomMargin = foot;
                map.view().setLayoutParams(l);
            }
            if (credit != null) {
                FrameLayout.LayoutParams cr = (FrameLayout.LayoutParams) credit.getLayoutParams();
                cr.setMarginStart(Ui.dp(this, 12));
                cr.leftMargin = Ui.dp(this, 12);
                cr.bottomMargin = foot + Ui.dp(this, 8);
                credit.setLayoutParams(cr);
            }
            fitKeys(foot);
            return;
        }
        if (wide) {
            // 5.1: landscape: the map takes the screen right of the panel, its whole height
            int start = railW() + panelW();
            if (l.leftMargin != start || l.bottomMargin != 0) {
                l.leftMargin = start;
                l.bottomMargin = 0;
                map.view().setLayoutParams(l);
            }
            if (credit != null) {
                FrameLayout.LayoutParams cr = (FrameLayout.LayoutParams) credit.getLayoutParams();
                if (cr.leftMargin != start + Ui.dp(this, 12) || cr.bottomMargin != insetBottom + Ui.dp(this, 12)) {
                    cr.setMarginStart(start + Ui.dp(this, 12));
                    cr.leftMargin = start + Ui.dp(this, 12);
                    cr.bottomMargin = insetBottom + Ui.dp(this, 12);
                    credit.setLayoutParams(cr);
                }
            }
            fitKeys(0);
            return;
        }
        int h = sheet.getLayoutParams() != null && sheet.getLayoutParams().height > 0 ? sheet.getLayoutParams().height : sheet.getHeight();
        int want = sheet.getVisibility() == View.VISIBLE ? Math.max(0, h - Ui.dp(this, 22)) : 0;
        if (l.leftMargin != 0) {
            l.leftMargin = 0;
            map.view().setLayoutParams(l);
            if (credit != null) {
                FrameLayout.LayoutParams cr = (FrameLayout.LayoutParams) credit.getLayoutParams();
                cr.setMarginStart(Ui.dp(this, 12));
                cr.leftMargin = Ui.dp(this, 12);
                credit.setLayoutParams(cr);
            }
        }
        fitKeys(want);
        // 6.30: the credit goes with the map: hidden while the sheet leaves it no room to be seen
        if (credit != null && topBar != null) {
            int seen = root.getHeight() - want - (topBar.getVisibility() == View.VISIBLE ? topBar.getBottom() : 0);
            int show = root.getHeight() == 0 || seen >= Ui.dp(this, 62) ? View.VISIBLE : View.INVISIBLE;
            if (credit.getVisibility() != show && !underPage.contains(credit)) credit.setVisibility(show);
        }
        if (l.bottomMargin == want) return;
        l.bottomMargin = want;
        map.view().setLayoutParams(l);
        // The credit follows the foot of the map; the map keys step aside when the map is too short for them (3.9).
        if (credit != null) {
            FrameLayout.LayoutParams cr = (FrameLayout.LayoutParams) credit.getLayoutParams();
            cr.bottomMargin = want + Ui.dp(this, 28);
            credit.setLayoutParams(cr);
        }
    }

    /**
     * 6.23.4 (owner: keys under the sheet): the map's side keys take the map's room above the sheet (want: the
     * sheet's share at the foot); what does not fit goes into a column on their left. Hidden only when not one fits.
     */
    private int keysWant;

    private void fitKeys(int want) {
        if (sideKeys == null) return;
        keysWant = want;
        int foot = want > 0 ? want : insetBottom;
        int room = root.getHeight() - foot - Ui.dp(this, 12) - ((FrameLayout.LayoutParams) sideKeys.getLayoutParams()).topMargin;
        if (root.getHeight() == 0) room = Integer.MAX_VALUE;
        sideKeys.setRoom(room);
        // 6.28 (critique P3-11): the Shot planner's question asks nothing of the map, so its keys step aside
        boolean ask = flow != null && flow.tool == Flow.ONE && flow.current() == Flow.ASK;
        // 6.40: on a strip of map under 120 dp tall there are none (three crammed over it hid what was left)
        boolean strip = room < Ui.dp(this, 120);
        sideKeys.setVisibility(!strip && !ask ? View.VISIBLE : View.INVISIBLE);
    }

    /** With the sheet at rest, the line is fitted again into the map's room (the steps after the points). */
    private void refitMap() {
        if (home != null) return;
        if (flow.current() == Flow.SUN) {
            fitSpots();
            return;
        }
        if (flow.current() == Flow.SPOTS) {
            Spots.Run r = pickedRun();
            if (r != null && subject != null) {
                GeoPoint at = new GeoPoint(r.first().lat, r.first().lon);
                map.view().post(() -> fit(at, subject));
            } else fitSpots();
            return;
        }
        if (flow.current() == Flow.HERE) {
            // 5.26 (owner: "when starting the Now tab the map is too far zoomed out"): this refit, when the sheet settles,
            // cut short the zoom in that opening Now (or a location) had started, and kept the map where it had got to;
            // a map further out than a city's (the day's paths are drawn at the screen's size) is brought in
            if (here != null) map.view().post(() -> centreDay(here, map.zoom() < NOW_LEAST_ZOOM ? NOW_ZOOM : Double.NaN));
            return;
        }
        if (you == null || subject == null) return;
        int st = flow.current();
        if (st == Flow.WHEN && tab == 1) map.view().post(() -> centreDay(you, Double.NaN));   // the day's path is round you
        else if (st == Flow.WHEN || st == Flow.SHOT || st == Flow.FOUND) map.view().post(() -> { if (you != null && subject != null) fit(you, subject); });
    }

    /**
     * 6.46 (owner, Now: "I can't see the curve on the map"): the day's paths were drawn 104 dp round a point in the middle of the
     * map view, whose top lies under the masthead: on a phone the sun's was wholly under the sheet. They take the room there is to
     * see: under the masthead, above the credit and the sheet, left of the round keys. {middle x, middle y, radius}, in the
     * map view's pixels.
     */
    float[] dayRoomForTest() {
        Point at = flow.current() == Flow.HERE ? map.toPixels(here) : map.toPixels(you);
        float[] r = dayRoom();
        return new float[]{r[0], r[1], r[2], at.x, at.y, topBar.getBottom() - map.view().getTop(), sheet.getY() - map.view().getY()};
    }

    private float[] dayRoom() {
        float k = Ui.dp(this, 1), pad = 23 * k;           // the body's halo, and a little
        View mv = map.view();
        float w = mv.getWidth(), top = 0, foot = mv.getHeight(), right = w;
        if (w == 0 || foot == 0) return new float[]{0, 0, 104 * k};
        if (wide) top = insetTop;
        else {
            if (topBar != null && topBar.getVisibility() == View.VISIBLE) top = topBar.getBottom() - mv.getTop();
            if (sheet != null && sheet.getVisibility() == View.VISIBLE) foot = Math.min(foot, foot - Ui.dp(this, 22));
        }
        if (credit != null && credit.getVisibility() == View.VISIBLE && credit.getHeight() > 0) {
            FrameLayout.LayoutParams cr = (FrameLayout.LayoutParams) credit.getLayoutParams();
            foot = Math.min(foot, root.getHeight() - cr.bottomMargin - credit.getHeight() - mv.getTop());
        }
        // 6.51: tilted, the paths stand up over your point: more room above it, less below, where the ground lies flatter
        double tilt = map.tilt();
        float lie = (float) Math.cos(Math.toRadians(tilt)), room = foot - top - 2 * pad;
        float r = Math.max(46 * k, Math.min((104 + 24 * (1 - lie)) * k, w / 2 - pad));
        // 6.57 (owner: "even higher, specially when minimised"): the paths stand as high as the room over the pin allows,
        // so with the sheet down they reach up the tall map; with little room the circle shrinks before they go below 1.7
        if (tilt > 1) FrameMath.lift = FrameMath.liftFor(room / r - lie, tilt);
        float above = (float) FrameMath.domeTop(tilt);
        r = Math.max(46 * k, Math.min(r, room / (above + lie)));
        float cy = (top + foot) / 2 + r * (above - lie) / 2;
        if (sideKeys != null && sideKeys.getVisibility() == View.VISIBLE && sideKeys.getWidth() > 0
                && sideKeys.getBottom() - mv.getTop() > cy - r - pad) right = sideKeys.getLeft() - mv.getLeft();
        float cx = Math.max(r + pad, Math.min(w / 2, right - r - pad));
        return new float[]{cx, cy, r};
    }

    /** The map moved so that the day's paths round this point are in the room there is to see. */
    private void centreDay(GeoPoint g, double zoom) { centreDay(g, zoom, 0); }

    private void centreDay(GeoPoint g, double zoom, int tries) {
        View mv = map.view();
        float w = mv.getWidth(), h = mv.getHeight();
        GeoPoint mid = map.ready() && w > 0 && h > 0 ? map.fromPixels(w / 2, h / 2) : null;
        float[] at = dayRoom();
        GeoPoint to = mid == null ? null : map.fromPixels(at[0], at[1]);
        if (to == null) {
            map.animateTo(g, zoom);
            // the 3D map starts a moment after the screen: the room is taken once it can place things
            int st = flow.current();
            if (tries < 12) mv.postDelayed(() -> {
                if (!isFinishing() && flow.current() == st && g == (st == Flow.HERE ? here : you)) centreDay(g, zoom, tries + 1);
            }, 400);
            return;
        }
        // how far the middle of the map lies from that spot, at the zoom it goes to
        double by = Double.isNaN(zoom) ? 1 : Math.pow(2, map.zoom() - zoom);
        double lon = g.getLongitude() + (((mid.getLongitude() - to.getLongitude()) + 540) % 360 - 180) * by;
        double y = mercator(g.getLatitude()) + (mercator(mid.getLatitude()) - mercator(to.getLatitude())) * by;
        double lat = Math.toDegrees(Math.atan(Math.sinh(y)));
        map.animateTo(new GeoPoint(Math.max(-85, Math.min(85, lat)), (lon + 540) % 360 - 180), zoom);
    }

    /** The day's paths, where they show, put in the middle of the room there is. */
    private void centreDayShown() {
        int st = flow.current();
        if (st == Flow.HERE && here != null) centreDay(here, Double.NaN);
        else if (st == Flow.WHEN && tab == 1 && you != null) centreDay(you, Double.NaN);
    }

    private static double mercator(double lat) {
        double s = Math.sin(Math.toRadians(Math.max(-85, Math.min(85, lat))));
        return 0.5 * Math.log((1 + s) / (1 - s));
    }

    private void fit(GeoPoint a, GeoPoint b) {
        if (Math.abs(a.getLongitude() - b.getLongitude()) > 180) {
            // 3.23 (sweep S3): across the date line the box went round the world the other way; centre and zoom instead
            double bLon = b.getLongitude() + (b.getLongitude() < a.getLongitude() ? 360 : -360);
            double mid = (a.getLongitude() + bLon) / 2, midLat = (a.getLatitude() + b.getLatitude()) / 2;
            if (mid > 180) mid -= 360;
            if (mid < -180) mid += 360;
            double spanDeg = Math.max(Math.max(Math.abs(a.getLatitude() - b.getLatitude()),
                    Math.abs(a.getLongitude() - bLon) * Math.cos(Math.toRadians(midLat))), 0.0008) * 1.8;
            View v = map.view();
            double wdp = v != null && v.getWidth() > 0 ? v.getWidth() / getResources().getDisplayMetrics().density : 360;
            double z = Math.max(2, Math.min(18, Math.log(360 * wdp / (256 * spanDeg)) / Math.log(2)));
            map.setCenter(new GeoPoint(midLat, mid), z);
            return;
        }
        double minLat = Math.min(a.getLatitude(), b.getLatitude()), maxLat = Math.max(a.getLatitude(), b.getLatitude());
        double minLon = Math.min(a.getLongitude(), b.getLongitude()), maxLon = Math.max(a.getLongitude(), b.getLongitude());
        if (extrasShown()) {                      // 6.4 (owner): both subjects in sight, not only the line
            java.util.List<double[]> pts = new java.util.ArrayList<>();
            readExtras(shotExtras, pts, new java.util.ArrayList<>());
            for (double[] q : pts) {
                if (Math.abs(q[1] - a.getLongitude()) > 180) continue;
                minLat = Math.min(minLat, q[0]); maxLat = Math.max(maxLat, q[0]);
                minLon = Math.min(minLon, q[1]); maxLon = Math.max(maxLon, q[1]);
            }
        }
        double span = Math.max(Math.max(maxLat - minLat, (maxLon - minLon) * Math.cos(Math.toRadians(minLat))), 0.0008);
        // The map ends above the sheet (3.8), so only a little room to the south; more to the north clears the bar.
        // 6.34 (tablet and landscape audit: beside the side panel the subject sat at the map's foot and the sun's badge on
        // the scale): with the panel beside the map nothing covers its top or foot, so the room is even all round
        if (Ui.wide(this)) {
            double m = span * 0.5;
            map.fit(maxLat + m, maxLon + m, minLat - m, minLon - m, Ui.dp(this, 56));
            return;
        }
        map.fit(maxLat + span * 0.55, maxLon + span * 0.4,   // 6.41: more on the right, clear of the round keys
                minLat - span * 0.3, minLon - span * 0.25, Ui.dp(this, 40));
    }

    /**
     * 6.0 (owner: "four modes and search are confusing; make it a linear process"): Plan one shot is one path, and Line
     * up a street, Build the shot and Where I'll stand (6.1: the answers to Plan one shot's question) are taken
     * on the way, with the subject kept. Back from the branch's first step returns to the step it left.
     */
    /** 6.16: the answer of the Shot planner's question taken last (-1: none since the path started). */
    private int askBranch = -1;

    private void branchTo(int tool, int stepId) {
        // 6.16 (first-use review: A street opened with the last task's far end, Big Ben): an answer of the Shot planner's
        // question starts clean, unless it is the one taken last (Back to the question and in again keeps its point)
        if (flow.current() == Flow.ASK) {
            if (askBranch != tool) {
                holdShot();                        // 6.40: the last shot goes when this path has its first point, not now
                freshChoices();
                setOrigin(null);                   // 4.23: a path started here makes a new shot
                setFromPeople(false);
                setFromTodo(null);
                setSavedShot(null);
                tab = 0;
                if (tool == Flow.AI) {             // and Describe it's words (Ali typed into the last task's sentence)
                    aiWords = "";
                    prefs.edit().remove("ai_words").apply();
                }
            }
            askBranch = tool;
        }
        if (tool == Flow.LINE) {                   // a street's far end is a point, not a building (as startTool)
            branchHeight = subjectHeight;
            subjectHeight = 0;
        }
        if (tool == Flow.STAND) cursorMs = System.currentTimeMillis();   // 6.2: the arcs on the map are today's
        clearExtras();                             // 6.3: only Describe it's shots have a second subject
        if (tool == Flow.AI) {                     // 6.3: Describe it finds both points itself
            aiFound = null;
            aiQuestion = "";
            aiOptions = new java.util.ArrayList<>();
            if (you != null && asideYou == null) asideYou = you;
            you = null;
            subject = null;
            subjectName = null;
        }
        if (tool == Flow.STAND) {                  // 6.19: no subject until one is searched for
            subject = null;
            subjectName = null;
            setStandTarget(false);
        }
        if ((tool == Flow.LINE || tool == Flow.STAND) && you != null) {   // they ask where you stand: start clean
            if (asideYou == null) asideYou = you;
            you = null;
        }
        flow.branch(tool, stepId);
        mapLineId = MAP_LINE;
        saveState();
        enterStep();
        guideOnce(guideOf(tool));   // 6.8: Where I'll stand and Describe it too
    }

    /**
     * 3.18 (owner's sketch: an arrow between the two pins, "Swap"): You stands where the subject was and the subject
     * where You stood. The subject's kind and height stay (they belong to the thing, not the spot); its name goes (it
     * named the old spot). Undo swaps back.
     */
    private void swapPoints() {
        if (you == null || subject == null) return;
        GeoPoint t = you;
        you = subject;
        subject = t;
        final String name = subjectName;
        subjectName = null;
        mapLineId = MAP_LINE;
        saveState();
        dropPin();
        enterStep();
        say("Swapped: you stand where the far end was.", "Undo", () -> {
            GeoPoint u = you;
            you = subject;
            subject = u;
            subjectName = name;
            mapLineId = MAP_LINE;
            saveState();
            dropPin();
            enterStep();
        });
    }

    private void clearLine() {
        backupYou = you;
        backupSubject = subject;
        final String name = subjectName, id = mapLineId;
        final int step = flow.step;
        you = subject = null;
        subjectName = null;
        armed = 0;
        mapLineId = MAP_LINE;
        saveState();
        flow.step = 0;
        enterStep();
        say("Cleared.", "Undo", () -> {
            you = backupYou;
            subject = backupSubject;
            subjectName = name;
            mapLineId = id;
            backupYou = backupSubject = null;
            if (you != null) dropPin();
            saveState();
            flow.step = step;
            enterStep();
        });
    }

    private void setMode(int m) {
        if (m == mode) return;
        mode = m;
        mapLineId = MAP_LINE; // the other end is a different line for the saved list
        prefs.edit().putInt("mode", mode).putString("map_line_id", mapLineId).apply();
        refresh();
    }

    /** The direction the sun or moon must be in, as a compass bearing. */
    private double lineBearing() {
        double b = Astro.bearing(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        return mode == 0 ? b : Astro.norm360(b + 180);
    }

    // ---- working out the answer, off the main thread ----

    private void compute() {
        final int g = generation;
        final double lat = you.getLatitude(), lon = you.getLongitude(), b = lineBearing();
        final long from = searchFrom > 0 ? searchFrom : System.currentTimeMillis();
        // Behind the subject, a subject on higher ground hides a low sun: those times are left out (3.6)
        final double hidden = hiddenAll();          // 3.12: the land as well as the subject's ground
        final boolean wantMoon = flow.moon;
        working = true;
        // 6.40: a street the app placed is looked down both ways
        final boolean both = streetPlaced() && mode == 0;
        final double hiddenThere = both ? turned(this::hiddenAll) : -90;
        final GeoPoint far = subject;
        new Thread(() -> {
            Astro.Found s = Astro.search(false, lat, lon, b, from, hidden);
            Astro.Near ns = s.next == null ? Astro.nearest(false, lat, lon, b, from, 366, hidden) : null;
            runOnUiThread(() -> {
                if (g != generation || isFinishing() || streetPick) return;
                foundSun = s;
                nearSun = ns;
                if (you != null && subject != null) buildSheet();
            });
            Astro.Found m = Astro.search(true, lat, lon, b, from, hidden);
            Astro.Near nm = m.next == null ? Astro.nearest(true, lat, lon, b, from, 60, hidden) : null;
            // The other side, only when the chosen body never lines up on this one (the land that way is not known yet)
            Astro.Found mine = wantMoon ? m : s;
            Astro.Found other = mine.next == null ? Astro.search(wantMoon, lat, lon, Astro.norm360(b + 180), from) : null;
            final long otherAt = other != null && other.next != null ? other.next.timeMs : 0;
            final Astro.Found raw = mine.next == null && mine.hidden ? Astro.search(wantMoon, lat, lon, b, from) : null;
            final Astro.Found turn = both ? Astro.search(wantMoon, far.getLatitude(), far.getLongitude(), Astro.norm360(b + 180), from, hiddenThere) : null;
            runOnUiThread(() -> {
                if (g != generation || isFinishing()) return;
                if (streetPick && !(both && !settleStreet(mine, turn, g))) streetPick = false;
                else if (streetPick || g != generation) return;      // it waits for the buildings, or has turned round
                streetTurn = turn;
                foundSun = s;
                nearSun = ns;
                foundMoon = m;
                nearMoon = nm;
                otherSideMs = otherAt;
                rawLine = raw;
                working = false;
                if (walkedNote) {          // 5.20: walked in the viewfinder; the time stays as it was
                    walkedNote = false;
                    long n = next(flow.moon ? foundMoon : foundSun);
                    String body = flow.moon ? "moon" : "sun";
                    String kept = shotMs > 0 ? "You moved. The shot stays at " + Fmt.time(this, shotMs, tz) : "You moved. Same time";
                    // 6.49 (owner, this bar on the subject): the viewfinder's band says how far from lined up the time is
                    if (frame == null) say(n > 0 ? kept + "; from here the " + body + " lines up " + Fmt.when(this, n, tz) + "."
                              : kept + "; from here the " + body + " never lines up.");
                }
                if (retimeShot) {          // a point moved on Your shot: the new soonest moment
                    retimeShot = false;
                    long n = next(flow.moon ? foundMoon : foundSun);
                    String body = flow.moon ? "moon" : "sun";
                    if (n > 0) {
                        shotMs = n;
                        prefs.edit().putLong("shot_ms", n).apply();
                        say("You moved: the " + body + " lines up here " + Fmt.when(this, n, tz) + ".");
                        if (frame != null) frame.jumpTo(n);   // the scene shows the new moment, not a stale one
                    } else {
                        say("You moved: the " + body + " never lines up from here. Back to pick again.");
                    }
                }
                if (you != null && subject != null) buildSheet();
                if (frame != null) frame.setNext(next(foundSun), next(foundMoon));
            });
        }).start();
    }

    /** The subject's foot from your eye at a spot: a peak's lies its height below its top (6.58). */
    private double subjectRise(double yLat, double yLon) {
        boolean peak = subjectKind == 5 && flow.tool != Flow.LINE && !H_NONE.equals(heightFrom);
        return Heights.rise(this, yLat, yLon, subject.getLatitude(), subject.getLongitude(), peak ? heightNow() : 0);
    }

    /** How high the ground under the subject stands from your eye, degrees (below the horizon: nothing hidden). */
    private double hiddenBelow() {
        double yLat = you.getLatitude(), yLon = you.getLongitude(), sLat = subject.getLatitude(), sLon = subject.getLongitude();
        if (!Heights.known(this, yLat, yLon) || !Heights.known(this, sLat, sLon)) return -90;
        return FrameMath.baseAngle(subjectRise(yLat, yLon), Astro.distance(yLat, yLon, sLat, sLon));
    }

    /** The points the land's horizon is read at: along the way the body must be, from you, out to 25 km (3.12). */
    private double[][] landPoints() {
        double b = lineBearing();
        double[] d = FrameMath.horizonDistances();
        double[] la = new double[d.length], lo = new double[d.length];
        for (int i = 0; i < d.length; i++) {
            double[] q = Astro.destination(you.getLatitude(), you.getLongitude(), b, d[i]);
            la[i] = q[0];
            lo[i] = q[1];
        }
        return new double[][]{la, lo};
    }

    /**
     * How high the land stands this way, degrees from your eye (hills, rising ground, the earth's curve): -90 until
     * most of it is known, or without a network. Ground only: buildings are not in the terrain model.
     */
    private double landHorizon() {
        if (you == null || subject == null || !Heights.known(this, you.getLatitude(), you.getLongitude())) return -90;
        double[][] pts = landPoints();
        double[] d = FrameMath.horizonDistances(), h = new double[d.length];
        int known = 0;
        for (int i = 0; i < d.length; i++) {
            h[i] = Heights.of(this, pts[0][i], pts[1][i]);
            if (!Double.isNaN(h[i])) known++;
        }
        if (known < d.length / 2) return -90;
        return FrameMath.landHorizon(Heights.of(this, you.getLatitude(), you.getLongitude()), d, h);
    }

    /**
     * 3.18 (owner: the subject stood behind a building and the app said nothing): a building between You and the
     * subject, in words, or "". It only says so: the times are about the sun, which may clear the roof.
     */
    private String coverWords() {
        if (you == null || subject == null || !Buildings.on(this) || street()) return "";   // 3.24: no subject to hide
        if (drone && (flow.tool == Flow.BUILD || flow.tool == Flow.FIND)) return "";   // 3.25 (B-04): a drone flies over them
        if (coverIgnored(subject.getLatitude(), subject.getLongitude())) return "";   // 5.13: the owner said it does not
        if (shotHeight() <= 0 && flow.tool != Flow.LINE) return "";   // 6.26.1: a line of sight has no subject to hide
        Buildings.Area a = Buildings.get(this, you.getLatitude(), you.getLongitude(), lineBearing());
        return Buildings.coverTold(Buildings.cover(a, you.getLatitude(), you.getLongitude(),
                subject.getLatitude(), subject.getLongitude(), heightNow()));
    }

    /** What hides a low body: the subject's ground (behind the subject), the land or a building, whichever stands higher. */
    private double hiddenAll() {
        return Math.max(Math.max(mode == 0 ? hiddenBelow() : -90, landHorizon()), buildingsUp());
    }

    /** The highest building this way (3.14), or null: none in the way, not fetched, or left out in Settings. */
    private Buildings.Hit building() {
        if (you == null || subject == null) return null;
        return Buildings.hides(this, you.getLatitude(), you.getLongitude(), lineBearing(),
                subject.getLatitude(), subject.getLongitude());
    }

    private boolean headSaidHides;
    private String seasonNote = "";    // 6.43: why a street's soonest is weeks away, said over its times
    /** 6.39: When's Sun height is open (it folds under its row while any height will do). */
    private boolean heightOpen;

    /** A building so close and so high that the line runs into it, rather than past it (6.36). */
    private static boolean nextToBuilding(Buildings.Hit b) {
        return b != null && b.dist < 30 && b.alt > 20;
    }

    /** How high the buildings this way stand from your eye, degrees; -90 when none hides anything. */
    private double buildingsUp() {
        Buildings.Hit b = building();
        return b == null ? -90 : b.alt;
    }

    /**
     * What the buildings are doing this way, when they are counted and do not hide the most (3.14.1: the owner saw no
     * buildings and no reason). "" with buildings left out in Settings.
     */
    private String buildingsWords(String bn) {
        if (you == null || subject == null) return "";
        int state = Buildings.state(this, you.getLatitude(), you.getLongitude(), lineBearing());
        if (state == Buildings.OFF) return "";
        if (state == Buildings.FAILED_) return "Buildings could not be fetched (no network?): the times are not checked against them.";
        if (state != Buildings.READY) return "Getting the buildings this way…";
        Buildings.Area a = Buildings.get(this, you.getLatitude(), you.getLongitude(), lineBearing());
        Buildings.Hit b = building();
        String guess = a.guessed() > a.list.size() / 2 ? " Most heights here are not mapped: about "
                + Fmt.height(Buildings.GUESS) + " is guessed." : "";
        if (b == null || b.alt <= 0) return "No building this way stands above the horizon." + guess;
        return "The highest building this way stands " + String.format(Locale.US, "%.1f°", b.alt) + " up, "
                + Fmt.distance(b.dist) + " off." + guess;
    }

    /** What hides the body below how many degrees, in words, or "" when nothing does (3.14: buildings too). */
    private String hidesWords(String bn) {
        double landUp = landHorizon(), groundUp = mode == 0 ? hiddenBelow() : -90, houses = buildingsUp();
        double hides = Math.max(Math.max(landUp, groundUp), houses);
        if (hides <= 0.05) return "";
        String deg = String.format(Locale.US, "%.1f°", hides);
        if (houses >= landUp && houses >= groundUp) {
            Buildings.Hit b = building();
            // 6.36 (Ali, 6.35: You 86 m off the street, "a building 4 m this way … hides the sun below 73.0°"): a wall right
            // beside you is not a height to read; it says the line runs through a building, and what to do
            if (nextToBuilding(b)) return "You stand right by a building (" + Fmt.distance(b.dist) + " away, "
                    + (b.guessed ? "about " : "") + Fmt.height(b.height) + " tall) that hides the " + bn + ". Stand out "
                    + (mode == 0 ? "on the street, with a clear view down it to the far end." : "where nothing tall is close behind you.");
            return "A building " + Fmt.distance(b.dist) + " this way, " + (b.guessed ? "about " : "") + Fmt.height(b.height)
                    + " tall, hides the " + bn + " below " + deg + (b.guessed ? " (its height is a guess)" : "")
                    + ": those times are left out.";
        }
        return (landUp >= groundUp ? "Hills this way hide the " + bn + " below " : (street()
                ? "The ground at the far end hides the " : "The subject's ground hides the ") + bn + " below ") + deg + ": those times are left out.";
    }

    /** Does this moment have the body where the photographer wants it on the line (3.12, Where the sun sits)? */
    private boolean sitsRight(Astro.Hit h) {
        if (lineSits == 0) return true;                 // 3.24: the height counts behind you too
        if (lineSits != 4 && mode != 0) return true;
        double[] w = sitsWindow(lineSits);
        return h.alt >= w[0] && h.alt <= w[1];
    }

    /** How far either side of the picked angle a time still counts (3.13): the sun moves about that much a day. */
    static final double ANGLE_SLACK = 0.75;

    /** The heights, low and high (degrees up), a choice of Where the sun sits stands for, from here. */
    private double[] sitsWindow(int which) {
        double d = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        double rise = subjectRise(you.getLatitude(), you.getLongitude());
        double foot = FrameMath.baseAngle(rise, d), top = FrameMath.topAngle(heightNow(), d, rise);
        switch (which) {
            case 1: {                                   // on the horizon: just clear of what hides it
                double floor = Math.max(0, hiddenAll());
                return new double[]{-90, floor + 2.0};
            }
            case 2: {                                   // behind the middle of the subject
                double mid = (foot + top) / 2, half = Math.max(0.3, (top - foot) * 0.25);
                return new double[]{mid - half, mid + half};
            }
            case 3:                                     // just on top: its lower edge on the subject's top
                return new double[]{top, top + 1.0};
            case 4:                                     // the angle picked on the slider (3.13, owner)
                double mid = (lineLo + lineHi) / 2, half = Math.max((lineHi - lineLo) / 2, ANGLE_SLACK);
                return new double[]{mid - half, mid + half};
            default:
                return new double[]{-90, 90};
        }
    }

    /** The middle of a choice's heights, where the slider stands for it. */
    private double sitsCentre(int which) {
        double[] w = sitsWindow(which);
        if (which == 1) return Math.max(0, hiddenAll()) + 1.0;
        if (which == 0) return sitsWindow(3)[0];        // Any: the slider waits at the subject's top
        return (w[0] + w[1]) / 2;
    }

    private java.util.List<Astro.Hit> shown(Astro.Found f) {
        java.util.List<Astro.Hit> out = new java.util.ArrayList<>();
        if (f == null) return out;
        for (Astro.Hit h : f.all) if (sitsRight(h)) out.add(h);
        return out;
    }

    static final String[] LINE_SITS = {"Any", "Horizon", "Middle", "On top"};
    private static final String[] LINE_SITS_WORDS = {"anywhere", "on the horizon", "behind the middle", "just on top",
            "at that height"};

    private static long next(Astro.Found f) {
        return f == null || f.next == null ? -1 : f.next.timeMs;
    }

    private String where() {
        if (streetPlaced() && mode == 0) return "at the " + looks() + " end of " + (subjectName == null ? "the street" : subjectName);
        if (street()) return mode == 0 ? "at " + (subjectName == null ? "the far end" : subjectName) : "behind you";
        return mode == 0 ? "behind " + (subjectName == null ? "subject" : subjectName) : "behind you";
    }

    /** Is the body on the line at this moment (as the readout counts it: within 0.6°, not below the horizon)? */
    private boolean onLineAt(long ms, boolean moon) {
        if (you == null || subject == null) return false;
        double[] pos = moon ? Astro.moon(ms, you.getLatitude(), you.getLongitude()) : Astro.sun(ms, you.getLatitude(), you.getLongitude());
        return pos[1] >= -1 && Math.abs(FrameMath.diff(pos[0], lineBearing())) < 0.6;
    }

    /** Your shot's words for where the body is: on the line, or (a time saved off it, 3.23 B-03) how far off. */
    private String shotWhere(long ms, boolean moon) {
        if (flow.tool == Flow.BUILD || flow.tool == Flow.FIND || onLineAt(ms, moon)) {
            String far = flow.current() != Flow.SHOT || mode != 0 ? "" : Trip.aside(moon, ms, you.getLatitude(), you.getLongitude(),
                    subject.getLatitude(), subject.getLongitude(), subjectName == null ? "the subject" : subjectName);
            return far.isEmpty() ? where() : far;
        }
        double[] pos = moon ? Astro.moon(ms, you.getLatitude(), you.getLongitude()) : Astro.sun(ms, you.getLatitude(), you.getLongitude());
        String aside = Fmt.beside(FrameMath.diff(pos[0], lineBearing()), subjectName == null ? street() ? "the far end" : "the subject" : subjectName);
        return aside.isEmpty() ? where() : aside;
    }

    private static String up(Astro.Hit h) {
        return Fmt.up(h.alt);
    }

    private String zoneNote() {
        boolean same = tz.getOffset(System.currentTimeMillis()) == TimeZone.getDefault().getOffset(System.currentTimeMillis());
        return same ? "Times are your phone's time." : "Times are " + Fmt.zoneName(tz) + ", not your phone's.";
    }

    /** The line is drawn: the soonest moment in large words, then Times or Day. */
    private void renderLine() {
        sheet.setPullable(true);
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        double b = lineBearing();
        double m = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        String lineWords = String.format(Locale.US, "%d° %s · %s", Math.round(b) % 360, Astro.compass(b), Fmt.distance(m));

        // The soonest moment of the chosen body leads: sun and moon are never mixed in one list.
        boolean firstMoon = flow.moon;
        Astro.Found found = firstMoon ? foundMoon : foundSun;
        final boolean looks = streetPlaced();       // 6.40: a street whose two ends the app placed
        java.util.List<Astro.Hit> fits = shown(found);
        // 3.12: the soonest where the body sits as chosen (Any: the soonest of all)
        Astro.Hit first = found == null || found.next == null ? null : fits.isEmpty() ? null : fits.get(0);
        boolean noneThatWay = found != null && found.next != null && fits.isEmpty();
        long now = System.currentTimeMillis();
        String headline, sub;
        View badge;
        String bodyName = firstMoon ? "moon" : "sun";
        if (first != null) {
            headline = Fmt.whenShort(this, first.timeMs, tz);
            String until = Fmt.until(first.timeMs, now), wd = Fmt.weekday(this, first.timeMs, tz);
            sub = (wd.isEmpty() ? "" : wd + " · ") + (firstMoon ? "Moon " : "Sun ") + where() + " · " + up(first)
                    + (until.isEmpty() ? "" : " · " + until);
            badge = badge(firstMoon, Fmt.low(first.alt), first.lit, first.timeMs);
        } else if (found == null) {
            // 5.29 (phone audit of 5.26, 3): the grounds, the land or the buildings coming in work the answer out again;
            // the head keeps what it said for this same line meanwhile, instead of flipping to "Working it out…"
            boolean same = headKey().equals(lastHeadKey) && lastHeadline != null;
            headline = same ? lastHeadline : "Working it out…";
            sub = same ? lastHeadSub : streetPick ? "Looking both ways down " + (subjectName == null ? "the street" : subjectName) + "." : lineWords;
            badge = badge(firstMoon, false, 1, 0);
        } else if (noneThatWay) {
            headline = "Not " + LINE_SITS_WORDS[lineSits] + " this year";
            sub = "From here the " + bodyName + " never lines up " + LINE_SITS_WORDS[lineSits] + " in the coming year. Choose "
                    + "Any height, or move.";
            badge = badge(firstMoon, false, 1, 0);
        } else if (found.hidden) {
            // 3.23 (phase 3, B-05): it does line up here, but only behind a building, the land or the subject's ground.
            // Name that, and do not send the photographer to the other side, which may be just as blocked.
            headline = "Hidden from here";
            String why = hidesWords(bodyName).replace(": those times are left out.", ".");
            sub = why.isEmpty() ? "The " + bodyName + " lines up here only while something hides it."
                    : nextToBuilding(building()) ? why : why + " Move along the street, or away from what hides it.";
            badge = badge(firstMoon, false, 1, 0);
        } else {
            // 6.16 (first-use review: "Never lines up here … It is behind you" read as a dead end to two testers): when the
            // other end has times, that is the answer, said first, and its key is the main one
            boolean turn = looks && mode == 0 && streetTurn != null && streetTurn.next != null;
            // 6.40: "It lines up the other way" was cut in the head; the title is the way that works
            headline = turn ? "Look " + turned(this::looks) + " instead" : otherSideMs <= 0 ? "Never lines up here"
                    : mode == 0 ? "Lines up behind you" : "Lines up in front";
            sub = turn ? "The " + bodyName + " is never at the " + looks() + " end."
                    : otherSideMs > 0
                    // 6.17.1 (first-use run: "behind you Tomorrow 9:27 AM", then Behind you said Mar 3): the other end
                    // is searched before its hills and buildings are known, so it names no time it cannot keep
                    // 6.38 (Ali: "Never at Oxford Street" read as never on Oxford Street at all)
                    ? "The " + bodyName + " is never " + (mode == 0 ? (street() ? "at the far end" : "behind the subject") : "behind you") + " from here."
                    : "The " + bodyName + " never crosses this line. The closest it comes is in the list below.";
            badge = badge(firstMoon, false, 1, 0);
        }
        if (found != null && first == null) {
            lastHeadKey = headKey();
            lastHeadline = headline;
            lastHeadSub = sub;
        } else if (first != null) {
            lastHeadKey = null;
        }
        boolean chart = tab == 1 && first != null;
        // 3.19.4 (owner: the Day chart leaves the map too small, the card is too tall): the map keeps more of the screen
        sheet.setHalfShare(tab == 1 ? 0.55f : 0.4f);
        // 3.19.4 (owner): the day's path of the body round You shows on the map as soon as there is a soonest moment,
        // on All times too (it showed only on the Day chart), for the day of that moment.
        pathMs = 0;
        if (tab == 0 && first != null && you != null) {
            pathMs = first.timeMs;
            buildDay(pathMs);
        }
        if (map != null) map.redraw();
        if (chart) {
            // 3.9 (owner: "still no map view of the timeline"): with the Day chart the head is one line, so the chart
            // fits under a map that stays in sight; the soonest is still one tap away.
            sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 2));   // 3.19.5: the chart gets the room
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(new Ui.GlyphView(this, firstMoon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN, firstMoon ? p.violet : p.amber, 20));
            TextView t = Ui.text(this, Fmt.whenShort(this, first.timeMs, tz), 16, 700, p.text);   // 6.40: "3:46…" was cut by "Soonest"
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(Ui.dp(this, 8));
            line.addView(t, tl);
            TextView see = Ui.smallButton(this, p, "Viewfinder");
            see.setContentDescription("See the soonest in the viewfinder");
            final long at = first.timeMs;
            see.setOnClickListener(v -> openMoment(at));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.setMarginStart(Ui.dp(this, 8));     // round 1 (Ali: the key lay against "Soonest · Saturday, Apr 10")
            line.addView(see, sl);
            sheet.head.addView(line);
        } else if (first == null) {
            sheet.head.addView(headRow(badge, headline, sub, moreKey()));
        } else {
            if (p.readoutLike() || Ui.almanac) sheet.head.addView(answerCard(first, firstMoon));
            else {
                // 6.43 (blind runs: the day that answers was in small grey words over a large clock time, and "lines up" was
                // never said): the head of Where to stand, word for word: the day and the time, what it is, then the soonest
                sheet.head.addView(headRow(badge, headline, (looks && mode == 0      // 6.43 (a blind run: "I could not tell which end I stand at"): what to do, first
                        ? "Look " + looks() + " down " + (subjectName == null ? "the street" : subjectName) + "\n" + Fmt.side(firstMoon, Astro.norm360(lineBearing()) < 180, first.alt) + " at its end · "
                        : (firstMoon ? "Moon " : "Sun ") + where() + " · ") + up(first)
                        + (firstMoon ? " · " + Math.round(first.lit * 100) + "% lit" : ""), moreKey()));   // the light is on each row
                String until = Fmt.until(first.timeMs, now);
                TextView soon = Ui.text(this, "Soonest it lines up" + (until.isEmpty() ? "" : " · " + until), 13, 600, p.accent);
                soon.setSingleLine(true);
                soon.setEllipsize(android.text.TextUtils.TruncateAt.END);
                sheet.head.addView(soon, top(4));
            }
        }
        Astro.Near near = firstMoon ? nearMoon : nearSun;
        String offWords = chart ? null : offStreet();     // 6.37: where you stand is on another street
        if (offWords != null) sheet.head.addView(note(Ui.Icon.WARNING, offWords).color(p.bad), top(6));
        // 6.38 (Ali: "Soonest · Tuesday, Apr 20 … in 119 days", the reason under the fold): when the soonest is weeks away
        // because lower, sooner times are hidden, the head says why, once (the list below no longer repeats it)
        headSaidHides = false;
        seasonNote = "";
        // 6.42 (blind runs: "in 69 days. Nothing explained why"): first the season: a street far south of where the sun sets
        // today has no sooner time to hide
        String season = chart || first == null || firstMoon || lineSits != 0 || first.timeMs - now <= 14 * 86_400_000L ? ""
                : Street.outOfReach(you.getLatitude(), you.getLongitude(), lineBearing(), now);
        if (!season.isEmpty()) {
            // 6.43: said over the times, not under the answer: beside "Sunset at its end" four blind runs read a contradiction,
            // in three wordings of it
            seasonNote = "Not sooner: today the sun " + season + (streetPlaced() ? " of the street's end." : " of your line.");
        } else if (!chart && first != null && found.hidden && first.timeMs - now > 14 * 86_400_000L) {
            String why = hidesWords(bodyName);
            if (!why.isEmpty() && !nextToBuilding(building())) {
                // 6.39: one short line; which building, and how high, is under Sun height
                sheet.head.addView(note(hidesIcon(why), "Before then, " + (hidesIcon(why) == Ui.Icon.CUBE ? "a building" : "higher ground")
                        + " hides the " + bodyName + "."), top(6));
                headSaidHides = true;
            }
        }
        if (chart) {
            // the head is the one line above
        } else if (noneThatWay) {
            TextView all = Ui.button(this, p, "Any height", true);   // 6.40: the way on, the slider being folded
            all.setContentDescription("Any height: every time it lines up");
            all.setOnClickListener(v -> anyHeight());
            sheet.head.addView(all, top(12));
        } else if (first == null && found != null && found.hidden && alongFix(bodyName) != null) {
            // 5.29 (phone audit of 5.26, 3): hidden by the buildings, and a place along the street sees it: that is the one
            // answer (its key is under the slider). Line it up would move you off the street for the same buildings.
        } else if (first == null && found != null && near != null) {
            // "Never" comes with the way on as the main key, not a greyed "Use the soonest" (audit 3.2.2)
            boolean other = otherSideMs > 0 && !found.hidden;
            if (looks && mode == 0 && streetTurn != null && streetTurn.next != null) {
                other = true;
                TextView swap = Ui.button(this, p, "Look " + turned(this::looks), true);
                swap.setContentDescription("Look the other way");
                swap.setOnClickListener(v -> turnStreet());
                sheet.head.addView(swap, top(12));
            } else if (other) {   // 3.22 (Ali): the other side has times; 6.16: it is the main key
                final int otherMode = 1 - mode;
                String otherName = otherMode == 1 ? "Behind you" : street() ? "At the far end" : "Behind subject";
                TextView swap = Ui.button(this, p, "Show " + otherName, true);
                swap.setContentDescription("Look the other way");
                swap.setOnClickListener(v -> setMode(otherMode));
                sheet.head.addView(swap, top(12));
            }
            TextView fix = Ui.button(this, p, "Line it up", !other);
            fix.setContentDescription("Line it up: move You so the " + bodyName + " is on the line at its closest");
            fix.setOnClickListener(v -> lineUp(near, bodyName));
            sheet.head.addView(fix, top(other ? 10 : 12));
            sheet.head.addView(note(Ui.Icon.MOVE, "Moves you, same distance away."), top(6));
        } else if (first != null) {   // no moment: no greyed key with no reason (3.23, B-05)
            // 3.8: the moment is seen, not only read: the main key opens it in the viewfinder (owner). 6.40 (audit): it is
            // the step's one filled key in every design, across the sheet, with a Save that keeps this very moment beside it
            final long at = first.timeMs;
            LinearLayout keys = new LinearLayout(this);
            TextView use = Ui.button(this, p, "Open the viewfinder", true);
            use.setContentDescription("See the soonest in the viewfinder");
            use.setOnClickListener(v -> openMoment(at));
            keys.addView(use, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView keep = Ui.button(this, p, "Save", false);
            keep.setContentDescription("Save the soonest");
            keep.setOnClickListener(v -> {
                goShot(at);
                saveShot(true);
            });
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
            kl.setMarginStart(Ui.dp(this, 8));
            keys.addView(keep, kl);
            sheet.head.addView(keys, top(12));
        }

        // which way down the street: part of the answer, in sight before the sheet is pulled
        if (looks && tab == 0 && !streetPick) addStreetLooks(sheet.head, first, bodyName);
        LinearLayout sb = sheet.body;
        // Two clear tabs, each with its icon (owner, 3.8): the other times as a list, or the day as a chart.
        sb.addView(Ui.bigTabs(this, p, new String[]{"All times", "Day chart"}, new Ui.Icon[]{Ui.Icon.LIST, Ui.Icon.CHART},
                tab, t -> {
                    tab = t;
                    // 6.40 (audit: the chart opened on tonight, the sun down): on the moment you came for, until moved by hand
                    if (t == 1 && !dayPicked && first != null) cursorMs = first.timeMs;
                    buildSheet();
                    if (t == 1) {                       // the map shows the path round you, above the sheet
                        if (sheet.stop() != Sheet.HALF) sheet.setStop(Sheet.HALF, true);
                        else refitMap();
                    }
                }), tab == 1 ? top(4) : top(16));
        sheet.setMoreWords(tab == 0 ? "Pull up for every time" : "Pull up for the whole day");
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sb.addView(body, top(0));
        sheet.setHalfMark(tab == 0 ? body : null);   // 6.40: half shows the answer, its keys and the two tabs, whole
        if (tab == 0) renderTimes(lineWords);
        else renderDay();
    }

    /**
     * The soonest moment as a card, as in the owner's rendering (3.8): the time large, where the body stands under it
     * (6.40: its bearing went, the line on the map is the bearing). Readout sets it on its graphite panel.
     */
    private View answerCard(Astro.Hit first, boolean moon) {
        long now = System.currentTimeMillis();
        String wd = Fmt.weekday(this, first.timeMs, tz), until = Fmt.until(first.timeMs, now);
        String light = moon ? Math.round(first.lit * 100) + "% lit"
                : Light.name(Light.of(Astro.sun(first.timeMs, you.getLatitude(), you.getLongitude())[1]));
        if (p.readoutLike()) {
            LinearLayout r = Ui.readout(this, p);
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(Ui.readoutLabel(this, p, "Soonest" + (wd.isEmpty() ? "" : " · " + wd) + " · " + (moon ? "Moon " : "Sun ")
                    + where()), new LinearLayout.LayoutParams(0, -2, 1f));
            Ui.IconButton more = moreKey();
            more.tint(p.readoutText);
            top.addView(more, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));   // 5.1.6: a finger's 48 dp
            r.addView(top);
            r.addView(Ui.readoutBig(this, p, Fmt.whenShort(this, first.timeMs, tz), 30));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.topMargin = Ui.dp(this, 12);
            r.addView(Ui.cells(this, p, new String[][]{{up(first), light},
                    {until.isEmpty() ? "now" : until.replace("in ", ""), "from now"}}), cl);
            r.setContentDescription("Soonest " + Fmt.when(this, first.timeMs, tz));
            return r;
        }
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // The label and the three dots on top, so the time has the row to itself ("PM" was cut, 3.8).
        LinearLayout label = new LinearLayout(this);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.addView(new Ui.GlyphView(this, moon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN, moon ? p.violet : p.amber, 18));
        // 6.38 (Ali, round 3: "Soonest · Saturday, Apr 10" ran into the Viewfinder key): the weekday short here
        String sw = Fmt.weekday(this, first.timeMs, tz);
        TextView lt = Ui.text(this, "Soonest · " + (sw.isEmpty() ? "" : sw.substring(0, Math.min(3, sw.length())) + ", ")
                + Fmt.dayShort(this, first.timeMs, tz), 13, 600, p.muted);
        lt.setSingleLine(true);
        lt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ltl = new LinearLayout.LayoutParams(0, -2, 1f);
        ltl.setMarginStart(Ui.dp(this, 8));
        ltl.setMarginEnd(Ui.dp(this, 8));
        label.addView(lt, ltl);
        label.addView(moreKey());
        card.addView(label);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // The day is in the label; the time alone is large, so it never breaks (3.9: "PM" fell to a second line).
        TextView big = Ui.text(this, Fmt.time(this, first.timeMs, tz), p.pocketLike() ? 34 : 30, 700, p.text);
        big.setText(Ui.keyed(p, big.getText().toString(), big.getText().toString()));   // 6.28: Home's key word
        big.setLetterSpacing(-0.02f);
        big.setFontFeatureSettings("tnum");
        big.setSingleLine(true);
        Ui.figures(this, big, 500);
        row.addView(Ui.withMark(this, p, big, first.alt, moon), new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row);
        card.addView(Ui.text(this, (moon ? "Moon " : "Sun ") + where() + " · " + up(first) + " · " + light
                + (until.isEmpty() ? "" : " · " + until), 13.5f, 400, p.muted), top(6));
        card.setContentDescription("Soonest " + Fmt.when(this, first.timeMs, tz));
        return card;
    }

    private void anyHeight() {
        lineSits = 0;
        prefs.edit().putInt("line_sits", 0).apply();
        buildSheet();
    }

    /** 6.40: what More choices on When holds, or what is set there: "Behind you \u00b7 Low \u00b7 3° to 6° \u00b7 from Jun 1". */
    private String lineSetWords() {
        StringBuilder s = new StringBuilder();
        if (mode == 1) s.append(" · Behind you");
        if (lineSits == 4) s.append(" · ").append(Fmt.heights(lineLo, lineHi));
        if (searchFrom > 0) s.append(" · ").append(s.length() == 0 ? "From " : "from ").append(Fmt.dayShort(this, searchFrom, tz));
        if (s.length() > 0) return s.substring(3);
        return "Which end, how high, which day";
    }

    private void renderTimes(String lineWords) {
        String bn = flow.moon ? "moon" : "sun";
        double hides = hiddenAll();
        // 3.24 (owner, 2026-11-22: "align a street line, not a subject; the sun height as a slider, the app judges the
        // sun's position by the elevation"): the pictures of where it sits on a subject went; the height itself is the
        // choice, from the horizon, and what hides it (the land, the buildings, the ground at the far end) is judged.
        // 3.19.4: one tick for each height the body really is on this line in the coming year, red below what hides it.
        Astro.Found fnd = flow.moon ? foundMoon : foundSun;
        double hideTo = Math.max(0, hides);
        java.util.List<Double> real = new java.util.ArrayList<>();
        double lowest = Double.MAX_VALUE, highest = -Double.MAX_VALUE;
        if (fnd != null) {
            for (Astro.Hit h : fnd.all) {
                if (h.alt < 0) continue;
                real.add(h.alt);
                lowest = Math.min(lowest, h.alt);
                highest = Math.max(highest, h.alt);
            }
        }
        // 3.23 (phase 3, B-12): the slider reaches the heights the body really has here
        double sliderTop = highest > 19 ? Math.min(90, Math.ceil(highest + 1)) : 20;
        // 6.39 (Ali's two sums of When: a slider and up to six notes stood between the answer and the other times). 6.40
        // (audit: two switches that looked alike, a gear row and a date row did too): what narrows the answer folds under
        // one More choices row, as on How you want it, which says what is set
        boolean heightShown = heightOpen;
        View more = Ui.moreRow(this, p, heightOpen ? "Fewer choices" : "More choices", lineSetWords(), heightOpen);
        more.setOnClickListener(v -> {
            heightOpen = !heightOpen;
            buildSheet();
        });
        body.addView(more, top(16));
        if (heightOpen) {
            body.addView(Ui.text(this, "Where the " + bn + " is", 15, 700, p.text), top(16));
            body.addView(Ui.segmented(this, p, street() ? new String[]{"At the far end", "Behind you"}   // 6.41: a street by name too (it was in the three dots)
                    : new String[]{"Behind subject", "Behind you"}, mode, this::setMode), top(6));
        }
        LinearLayout aHead = new LinearLayout(this);
        aHead.setGravity(Gravity.CENTER_VERTICAL);
        aHead.addView(Ui.text(this, (flow.moon ? "Moon" : "Sun") + " height", 15, 700, p.text));   // 5.1.1: the ? right after the name
        aHead.addView(Ui.infoKey(this, p, "height", "How high the " + (flow.moon ? "moon" : "sun") + " stands above the horizon, in degrees: 0° is on the horizon. Up to about 6° is golden hour, the warm low light; higher is daylight."));
        boolean any = lineSits != 4;
        double showLo = any ? 0 : Math.max(0, sitsWindow(4)[0]), showHi = any ? sliderTop : Math.min(sliderTop, sitsWindow(4)[1]);
        TextView aValue = Ui.text(this, any ? "Any height" : Fmt.heights(lineLo, lineHi), 14, 700, p.text);
        aHead.addView(aValue, Ui.fillEnd(aValue));
        if (!any) {
            TextView all = Ui.smallButton(this, p, "Any height");
            all.setContentDescription("Any height: every time it lines up");
            all.setOnClickListener(v -> anyHeight());
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
            al.setMarginStart(Ui.dp(this, 10));
            aHead.addView(all, al);
        }
        if (heightShown) body.addView(aHead, top(16));
        RangeBar bar = new RangeBar(this, p, 0, sliderTop);       // from the horizon, a tenth of a degree at a time
        bar.set(showLo, showHi);
        bar.setContentDescription((flow.moon ? "Moon" : "Sun") + " height range");
        bar.setSpoken(v -> Math.round(v * 10) / 10.0 + " degrees");
        bar.setListener((lo, hi, done) -> {
            aValue.setText(Fmt.heights(lo, hi));
            if (!done) return;
            lineLo = (float) lo;
            lineHi = (float) hi;
            lineSits = 4;
            prefs.edit().putInt("line_sits", 4).putFloat("line_lo", lineLo).putFloat("line_hi", lineHi).apply();
            // 3.19.3: not inside the touch: the slider's own lift would meet a rebuilt sheet (posted, as a button's click)
            getWindow().getDecorView().post(() -> {
                try {
                    buildSheet();
                } catch (RuntimeException ex) {   // 3.19.1: written down (shown at the next start), not a crash
                    CrashLog.caught(this, "sun height range", ex);
                    say("That range could not be shown. Pick another.");
                }
            });
        });
        double[] ticks = new double[real.size()];
        for (int i = 0; i < ticks.length; i++) ticks[i] = real.get(i);
        bar.setAvailability(ticks, hideTo > 0.05 ? hideTo : -90);
        if (heightShown) body.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        if (fnd == null) {
            // 5.1.5 (critique: "Working it out…" over "No time in the coming year…"): nothing is said before the answer
        } else if (real.isEmpty() && fnd.hidden) {
            // 5.29 (phone audit of 5.26, 3): it does line up, behind what hides it; "no time" said the opposite of the note below
        } else if (real.isEmpty()) {
            // 6.40: the head says it never lines up
        } else if (heightShown) {
            body.addView(note(Ui.Icon.CHART, "Shaded: heights it reaches here.").color(p.text).size(12.5f, 500), top(4));
        }
        if (heightShown && hideTo > 0.05) body.addView(note(Ui.Icon.WARNING, "Red: hidden up to " + String.format(Locale.US, "%.1f°", hideTo) + ".")
                .color(p.bad), top(6));
        addAlongStreet(bn, heightShown);
        String hidden = hidesWords(bn);
        // 6.36 (Ali, 6.35: the same building said three times): while every time is hidden the head says what hides it
        boolean headSaysIt = (fnd != null && fnd.hidden && real.isEmpty()) || headSaidHides && !heightShown;
        if (!hidden.isEmpty() && !headSaysIt) body.addView(note(hidesIcon(hidden), hidden), top(6));
        String houses = buildingsWords(bn);
        if (!houses.isEmpty() && hidesIcon(hidden) != Ui.Icon.CUBE) body.addView(note(Ui.Icon.CUBE, houses), top(6));
        String cover = coverWords();
        if (!cover.isEmpty()) body.addView(note(Ui.Icon.WARNING, cover).color(p.bad).size(13, 600), top(6));
        if (heightOpen) body.addView(fromRow(), top(10));
        if (!seasonNote.isEmpty()) body.addView(note(Ui.Icon.INFO, seasonNote), top(14));
        if (flow.moon) addSection("Moon", foundMoon, true);
        else addSection("Sun", foundSun, false);
        if (!zoneSame()) body.addView(note(Ui.Icon.CLOCK, zoneNote()), top(16));
    }

    /**
     * 3.24 (owner, 2026-11-22: "tells the user where to stand along that line and when"): along the street, where the
     * body at its soonest time clears the buildings at the far end; when every time is hidden from You, the nearest
     * point along the street where one is not, with a key that moves You there.
     */
    private void addAlongStreet(String bn, boolean detail) {
        if (you == null || subject == null || !Buildings.on(this)) return;
        Buildings.Area a = Buildings.get(this, you.getLatitude(), you.getLongitude(), lineBearing());
        if (a == null) return;                     // being fetched: buildingsWords says so
        Astro.Found f = flow.moon ? foundMoon : foundSun;
        if (f == null) return;
        double length = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        // The buildings are read along the way the body is: ahead of you to 1.5 km, and round you
        double[] off = mode == 0 ? Street.offsets(Street.BEHIND, Math.max(0, Math.min(length, Buildings.NEAR) - Street.STEP))
                : Street.offsets(Math.min(Buildings.NEAR, 600), Math.min(length - Street.STEP, Street.BEHIND));
        double toFar = Astro.bearing(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        double land = Math.max(landHorizon(), mode == 0 ? hiddenBelow() : -90);
        double[] hide = new double[off.length];
        double[][] at = new double[off.length][];
        for (int i = 0; i < off.length; i++) {
            at[i] = Astro.destination(you.getLatitude(), you.getLongitude(), toFar, off[i]);
            Buildings.Hit h = Buildings.horizon(a, at[i][0], at[i][1], lineBearing(), subject.getLatitude(), subject.getLongitude());
            hide[i] = Math.max(land, h == null ? -90 : h.alt);
        }
        java.util.List<Astro.Hit> fits = shown(f);
        if (!fits.isEmpty()) {
            if (!detail) return;               // 6.39: with the height's own details; a time you can see needs no more words
            Astro.Hit first = fits.get(0);
            java.util.List<double[]> clear = Street.clear(off, hide, first.alt);
            double[] mine = Street.around(clear);
            if (mine == null) return;
            String up = Fmt.up(first.alt);
            boolean all = mine[0] <= off[0] && mine[1] >= off[off.length - 1];
            // where along the street, as the distance from the far end: you are at the line's own length
            String near = Fmt.distance(Math.max(0, length - mine[1])), farther = Fmt.distance(length - mine[0]);
            String words = all ? "Along the street the " + bn + " at the soonest time (" + up + ") clears the buildings anywhere "
                    + Fmt.distance(Math.max(0, length - off[off.length - 1])) + " to " + Fmt.distance(length - off[0]) + " from the far end."
                    : "At the soonest time (" + up + ") the " + bn + " clears the buildings when you stand "
                    + (near.equals(farther) ? near : near + " to " + farther)   // Ali 6.35: "306 m to 306 m"
                    + " from the far end (you are " + Fmt.distance(length) + " from it).";
            body.addView(note(Ui.Icon.CUBE, words), top(6));
            return;
        }
        AlongFix fix = alongFix(off, hide, at);
        if (fix != null) {
            final double[] go = fix.go;
            final Astro.Hit h = fix.hit;
            final double s0 = fix.s0;
            // 6.36 (Ali, 6.35: "Standing 306 m from the far end (you are 86 m from it)" left the sum to the reader): the move
            double there = Math.max(0, length - s0), step = Math.abs(there - length);
            String move0 = there > length ? "Step back " + Fmt.distance(step) + " along the street, away from the far end,"
                    : "Walk " + Fmt.distance(step) + " along the street towards the far end,";
            body.addView(note(Ui.Icon.CUBE, move0 + " and the " + bn + " clears the buildings: "
                    + Fmt.when(this, h.timeMs, tz) + ", " + Fmt.up(h.alt) + ".").color(p.text), top(8));
            TextView move = Ui.button(this, p, "Move along the street", true);
            move.setContentDescription("Move along the street to where the " + bn + " clears the buildings");
            move.setOnClickListener(v -> moveAlong(go[0], go[1]));
            body.addView(move, top(8));
            return;
        }
        if (rawLine == null) return;
        body.addView(note(Ui.Icon.WARNING, "Nowhere along this street does the " + bn + " clear the buildings in the coming year.")
                .color(p.bad), top(6));
    }

    /** Where along the street a time hidden from You is seen: the place, the time, and its offset along the street. */
    private static final class AlongFix {
        final double[] go;
        final Astro.Hit hit;
        final double s0;

        AlongFix(double[] go, Astro.Hit hit, double s0) {
            this.go = go;
            this.hit = hit;
            this.s0 = s0;
        }
    }

    private AlongFix alongFix(double[] off, double[] hide, double[][] at) {
        if (rawLine == null) return null;
        // Every time is hidden from here: the first that some point along the street sees, and the nearest such point
        for (Astro.Hit h : rawLine.all) {
            if (!sitsRight(h)) continue;
            java.util.List<double[]> clear = Street.clear(off, hide, h.alt);
            double s0 = Street.nearest(clear);
            if (Double.isNaN(s0) || Math.abs(s0) < 5) continue;
            int idx = 0;
            for (int i = 0; i < off.length; i++) if (Math.abs(off[i] - s0) < Math.abs(off[idx] - s0)) idx = i;
            return new AlongFix(at[idx], h, s0);
        }
        return null;
    }

    /** The same as addAlongStreet's search, for the head: is there a place along the street that sees a hidden time? */
    private AlongFix alongFix(String bn) {
        if (you == null || subject == null || !Buildings.on(this) || rawLine == null) return null;
        Buildings.Area a = Buildings.get(this, you.getLatitude(), you.getLongitude(), lineBearing());
        if (a == null) return null;
        double length = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        double[] off = mode == 0 ? Street.offsets(Street.BEHIND, Math.max(0, Math.min(length, Buildings.NEAR) - Street.STEP))
                : Street.offsets(Math.min(Buildings.NEAR, 600), Math.min(length - Street.STEP, Street.BEHIND));
        double toFar = Astro.bearing(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        double land = Math.max(landHorizon(), mode == 0 ? hiddenBelow() : -90);
        double[] hide = new double[off.length];
        double[][] at = new double[off.length][];
        for (int i = 0; i < off.length; i++) {
            at[i] = Astro.destination(you.getLatitude(), you.getLongitude(), toFar, off[i]);
            Buildings.Hit h = Buildings.horizon(a, at[i][0], at[i][1], lineBearing(), subject.getLatitude(), subject.getLongitude());
            hide[i] = Math.max(land, h == null ? -90 : h.alt);
        }
        return alongFix(off, hide, at);
    }

    private String headKey() {
        return you == null || subject == null ? "" : you.getLatitude() + "," + you.getLongitude() + "," + subject.getLatitude()
                + "," + subject.getLongitude() + "," + mode + "," + flow.moon + "," + lineSits + "," + lineLo + "," + lineHi;
    }

    /** You moves along the street (the same line), with Undo; the times are worked out again. */
    private void moveAlong(double lat, double lon) {
        final GeoPoint was = you;
        final String id = mapLineId;
        you = new GeoPoint(lat, lon);
        mapLineId = MAP_LINE;
        dropPin();
        saveState();
        refresh();
        fit(you, subject);
        say("You moved along the street.", "Undo", () -> {
            you = was;
            mapLineId = id;
            dropPin();
            saveState();
            refresh();
        });
    }

    /** One point of notes (3.20): an icon, then the words, muted by default. */
    private Ui.Note note(Ui.Icon icon, CharSequence s) {
        return Ui.note(this, p, icon, s);
    }

    /** The icon for what hides a low body: a building, or the land (the subject's ground or the hills). */
    private static Ui.Icon hidesIcon(String words) {
        return words.startsWith("A building") || words.startsWith("You stand right by") ? Ui.Icon.CUBE : Ui.Icon.HILL;
    }

    /** Which day the search starts from: now, or a day you pick ("when does it line up in June?"). */
    private View fromRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, searchFrom > 0 ? "From " + Fmt.day(this, searchFrom, tz) : "From now", 14, 500, p.text),
                new LinearLayout.LayoutParams(0, -2, 1f));
        if (searchFrom > 0) {
            TextView now = Ui.smallButton(this, p, "From now");
            now.setOnClickListener(v -> setSearchFrom(0));
            row.addView(now);
        }
        TextView pick = Ui.smallButton(this, p, "Pick a date");
        pick.setOnClickListener(v -> pickDate(searchFrom > 0 ? searchFrom : System.currentTimeMillis(), this::setSearchFrom));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
        pl.setMarginStart(Ui.dp(this, 8));
        row.addView(pick, pl);
        return row;
    }

    private void setSearchFrom(long ms) {
        searchFrom = ms > 0 && ms <= System.currentTimeMillis() ? 0 : ms;
        refresh();
    }

    private android.app.Dialog dialog;

    private void pickDate(long shown, java.util.function.LongConsumer picked) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(shown);
        DatePickerDialog d = new DatePickerDialog(this, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT, (v, y, mo, dd) -> {
            Calendar n = Calendar.getInstance(tz);
            n.clear();
            n.set(y, mo, dd, 0, 0, 0);
            picked.accept(n.getTimeInMillis());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dialog = d;
        d.show();
    }

    private void addSection(String name, Astro.Found f, boolean moon) {
        body.addView(Ui.text(this, name, 16, 700, p.text), top(20));
        if (f == null) {
            addLine(working ? "Working it out…" : "");
            return;
        }
        String bn = moon ? "moon" : "sun";
        if (f.next == null) {
            if (f.hidden) addLine("Every time it lines up here is hidden from where you stand (said above)."
                    + (buildingsUp() > -90 ? " To stop counting buildings: Settings, Map." : ""));
            else addNever(name, moon ? nearMoon : nearSun, moon);
            return;
        }
        // 3.9 (owner): the times of the year, by month; days in a row are one run ("2 to 8 Apr · 05:33 to 05:50") that
        // opens to its days when tapped. The soonest is the card above; its run is marked.
        body.getChildAt(body.getChildCount() - 1).setVisibility(View.GONE);   // the "Sun" heading: the months say it
        java.util.List<java.util.List<Astro.Hit>> runs = new java.util.ArrayList<>();
        Calendar cal = Calendar.getInstance(tz);
        int lastMonth = -1;
        java.util.List<Astro.Hit> fits = shown(f);
        Astro.Hit soon = fits.isEmpty() ? null : fits.get(0);
        for (Astro.Hit h : fits) {
            cal.setTimeInMillis(h.timeMs);
            int month = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH);
            java.util.List<Astro.Hit> run = runs.isEmpty() ? null : runs.get(runs.size() - 1);
            boolean next = run != null && month == lastMonth && h.timeMs - run.get(run.size() - 1).timeMs < 30 * 3600000L;
            if (!next) {
                run = new java.util.ArrayList<>();
                runs.add(run);
            }
            run.add(h);
            lastMonth = month;
        }
        if (runs.isEmpty()) body.addView(note(lineSits == 0 ? Ui.Icon.INFO : Ui.Icon.WARNING, lineSits == 0 ? "No other time in the coming year."
                : "Never " + LINE_SITS_WORDS[lineSits] + " in the coming year: choose Any height above.")
                .color(p.text).size(15, 600), top(18));
        int shownMonth = -1;
        java.text.SimpleDateFormat monthName = new java.text.SimpleDateFormat("LLLL yyyy", Locale.getDefault());
        monthName.setTimeZone(tz);
        for (java.util.List<Astro.Hit> run : runs) {
            cal.setTimeInMillis(run.get(0).timeMs);
            int month = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH);
            if (month != shownMonth) {
                shownMonth = month;
                body.addView(Ui.text(this, monthName.format(new java.util.Date(run.get(0).timeMs)), 15, 700, p.text), top(18));
                View rule = new View(this);
                rule.setBackgroundColor(p.design == Ui.POCKET ? p.text : p.line);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, p.design == Ui.POCKET ? 1.5f : 1)));
                rl.topMargin = Ui.dp(this, 6);
                body.addView(rule, rl);
            }
            if (run.size() == 1) {
                Astro.Hit h = run.get(0);
                addHit(body, h, soon != null && h.timeMs == soon.timeMs ? "Soonest" : "", moon);
            } else {
                addRun(run, f, moon);
            }
        }
        // (what hides the low times is said once, above the list: hidesWords)
    }

    /**
     * One answer. The time leads; under it what kind of answer it is (Next, Low) and the light it comes in, as
     * small labels, then the details. Tap the row to see it in the Frame; the bell sets a reminder.
     */
    /**
     * Days in a row as one run (3.9): the days, the times and the heights from first to last; a tap opens its days
     * under it (each opens the viewfinder), another tap folds them away.
     */
    private void addRun(java.util.List<Astro.Hit> run, Astro.Found f, boolean moon) {
        Astro.Hit first = run.get(0), last = run.get(run.size() - 1);
        double lo = 90, hi = -90;
        boolean soonest = false;
        Light.Kind light = null;                      // 6.41: the light its days share, as a single day's row names it
        boolean oneLight = true;
        java.util.List<Astro.Hit> fits = shown(f);
        final Astro.Hit soon = fits.isEmpty() ? null : fits.get(0);     // the soonest where it sits as chosen (3.12)
        for (Astro.Hit h : run) {
            lo = Math.min(lo, h.alt);
            hi = Math.max(hi, h.alt);
            Light.Kind l = Light.of(Astro.sun(h.timeMs, you.getLatitude(), you.getLongitude())[1]);
            oneLight &= light == null || light == l;
            light = l;
            soonest |= soon != null && h.timeMs == soon.timeMs;
        }
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(this, Fmt.days(this, first.timeMs, last.timeMs, tz), 17, 700, p.text));
        long loR = Math.round(Math.max(0, lo)), hiR = Math.round(hi);
        String heights = hi < 0.5 ? "on the horizon" : loR == hiR ? hiR + "°\u00A0up" : loR + "° to " + hiR + "°\u00A0up";
        col.addView(Ui.text(this, Fmt.times(this, first.timeMs, last.timeMs, tz) + " · " + heights + " · " + run.size()
                + " days", 13, 400, p.muted), top(2));
        LinearLayout tags = new LinearLayout(this);
        if (soonest) tags.addView(Ui.tag(this, "Soonest", p.accent));
        if (oneLight) addLightTag(tags, light, moon);
        if (tags.getChildCount() > 0) col.addView(tags, wrapTop(5));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.ImageView chev = new android.widget.ImageView(this);
        chev.setImageDrawable(Ui.icon(this, Ui.Icon.CHEV_DOWN, p.accent));
        row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
        LinearLayout days = new LinearLayout(this);
        days.setOrientation(LinearLayout.VERTICAL);
        days.setPadding(Ui.dp(this, 14), 0, 0, 0);
        days.setVisibility(View.GONE);
        row.setClickable(true);
        Ui.pressable(row);
        String what = Fmt.days(this, first.timeMs, last.timeMs, tz) + ", " + run.size() + " days";
        row.setContentDescription(what + ". Show the days");
        row.setOnClickListener(v -> {
            boolean open = days.getVisibility() != View.VISIBLE;
            if (open && days.getChildCount() == 0) {
                for (Astro.Hit h : run) {
                    addHit(days, h, soon != null && h.timeMs == soon.timeMs ? "Soonest" : "", moon);
                }
            }
            days.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.setRotation(open ? 180 : 0);
            row.setContentDescription(what + (open ? ". Hide the days" : ". Show the days"));
        });
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        body.addView(days, new LinearLayout.LayoutParams(-1, -2));
        View hair = new View(this);
        hair.setBackgroundColor(p.line);
        body.addView(hair, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1))));
    }

    /** "Golden hour", "Blue hour"…: a small label, left out in plain daylight (and at night for the sun). */
    private void addLightTag(LinearLayout tags, Light.Kind light, boolean moon) {
        if (light == null || light == Light.Kind.DAY || light == Light.Kind.NIGHT && !moon) return;
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        if (tags.getChildCount() > 0) tl.setMarginStart(Ui.dp(this, 6));
        tags.addView(Ui.tag(this, Light.name(light), light == Light.Kind.GOLDEN ? p.amber : p.violet), tl);
    }

    private void addHit(LinearLayout into, Astro.Hit h, String label, boolean moon) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // 3.8: ruled rows, no cards and no badge each (owner: "a lot of wasted space"); a tap opens the viewfinder.
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        addWhen(col, h.timeMs);
        LinearLayout tags = new LinearLayout(this);
        tags.setGravity(Gravity.CENTER_VERTICAL);
        if (!label.isEmpty()) tags.addView(Ui.tag(this, label, p.accent));
        addLightTag(tags, Light.of(Astro.sun(h.timeMs, you.getLatitude(), you.getLongitude())[1]), moon);
        String until = Fmt.until(h.timeMs, System.currentTimeMillis());
        String detail = up(h) + (moon ? " · " + Math.round(h.lit * 100) + "% lit" : "") + (until.isEmpty() ? "" : " · " + until);
        col.addView(Ui.text(this, detail, 13, 400, p.muted), top(3));
        if (tags.getChildCount() > 0) col.addView(tags, wrapTop(5));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.ImageView see = new android.widget.ImageView(this);
        see.setImageDrawable(Ui.icon(this, Ui.Icon.VIEWFINDER, p.accent));
        row.addView(see, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));

        row.setClickable(true);
        Ui.pressable(row);
        row.setContentDescription((moon ? "Moon, " : "Sun, ") + (label.isEmpty() ? "" : label + ", ") + Fmt.when(this, h.timeMs, tz)
                + ". Open the viewfinder");
        row.setOnClickListener(v -> openMoment(h.timeMs));
        into.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View hair = new View(this);
        hair.setBackgroundColor(p.line);
        into.addView(hair, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1))));
    }

    /** A row's moment: "Nov 26 · 3:28 PM" on one line, the weekday under it when it has one (never cut, 3.3). */
    private void addWhen(LinearLayout col, long ms) {
        col.addView(Ui.text(this, Fmt.whenShort(this, ms, tz), 17, 700, p.text));
        String wd = Fmt.weekday(this, ms, tz);
        if (!wd.isEmpty()) col.addView(Ui.text(this, wd, 13, 500, p.muted), top(1));
    }

    /**
     * The body never crosses the line: say so plainly, show the closest it comes and by how much it misses, and
     * offer to turn the line that much (You moves, the subject and the distance stay).
     */
    private void addNever(String name, Astro.Near near, boolean moon) {
        if (near == null) return;
        long deg = Math.max(1, Math.round(Math.abs(near.off)));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        row.setBackground(Ui.shape(this, p.panel, p.line, 14, false));
        row.addView(badge(moon, near.alt < Astro.LOW_ALT, Astro.moonLit(near.timeMs), near.timeMs));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        addWhen(col, near.timeMs);
        col.addView(Ui.tag(this, "Closest", p.muted), wrapTop(5));
        col.addView(Ui.text(this, "Misses by " + deg + "° to the " + (near.off > 0 ? "right" : "left") + " · "
                + (near.alt < 0.5 ? "on the horizon" : Math.round(near.alt) + "°\u00A0up"), 13, 400, p.muted), top(5));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        cl.setMarginStart(Ui.dp(this, 12));
        row.addView(col, cl);
        body.addView(row, top(8));   // Line it up is the main key above (one key, not two)
    }

    /** Moves You round the subject, at the same distance, so the line points where the body will be at its closest. */
    private void lineUp(Astro.Near near, String body) {
        final GeoPoint was = you;
        final String id = mapLineId;
        double d = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        double aim = Astro.lineUpBearing(near);   // a little inside the body's reach, so the line crosses it
        double[] at = Astro.destination(subject.getLatitude(), subject.getLongitude(),
                mode == 0 ? Astro.norm360(aim + 180) : aim, d);
        you = new GeoPoint(at[0], at[1]);
        mapLineId = MAP_LINE;
        dropPin();
        saveState();
        refresh();
        fit(you, subject);
        // Says what was done, not the answer (Ali, 2026-11-20: "lines up" over a "Never" card): the land and buildings
        // this new way come later and can still hide it, and the card always shows the answer as it stands.
        // 4.16 (Ali: the move was easy to miss): how far You went and where it stands now
        double moved = Astro.distance(was.getLatitude(), was.getLongitude(), you.getLatitude(), you.getLongitude());
        double from = Astro.bearing(subject.getLatitude(), subject.getLongitude(), you.getLatitude(), you.getLongitude());
        say("Moved your spot " + Fmt.distance(moved) + ", now " + Astro.compass(from) + " of " + endWord()
                + ", so it lines up.", "Undo", () -> {
            you = was;
            mapLineId = id;
            dropPin();
            saveState();
            refresh();
        });
    }

    /** The saved name of the line on the map, or null if it is not saved. */
    private String lineName() {
        if (MAP_LINE.equals(mapLineId)) return null;
        try {
            org.json.JSONArray a = new org.json.JSONArray(prefs.getString("trip_lines", "[]"));
            for (int i = 0; i < a.length(); i++) {
                if (mapLineId.equals(a.getJSONObject(i).getString("id"))) return a.getJSONObject(i).getString("name");
            }
        } catch (org.json.JSONException ignored) {
        }
        return null;
    }

    private void addLine(String s) {
        body.addView(note(Ui.Icon.INFO, s).size(13.5f, 400), top(6));
    }

    // ---- the Day tab: where the sun and the moon go ----

    private void buildDay(long ref) {
        double lat = you.getLatitude(), lon = you.getLongitude(), bearing = lineBearing();
        dayStart = Fmt.midnight(ref, tz);
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(dayStart);
        c.add(Calendar.DAY_OF_YEAR, 1);
        dayEnd = c.getTimeInMillis();
        for (int i = 0; i < DAY_N; i++) {
            long t = dayStart + (dayEnd - dayStart) * i / (DAY_N - 1);
            double[] s = Astro.sun(t, lat, lon), m = Astro.moon(t, lat, lon);
            sunAz[i] = s[0];
            sunAlt[i] = s[1];
            moonAz[i] = m[0];
            moonAlt[i] = m[1];
        }
        sunHits = Astro.hitsBetween(false, lat, lon, bearing, dayStart, dayEnd);
        moonHits = Astro.hitsBetween(true, lat, lon, bearing, dayStart, dayEnd);
    }

    private void renderDay() {
        buildDay(cursorMs);
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        // 6.30: the day as one stepper, as Now's
        nav.addView(Ui.dayStepper(this, p, Fmt.day(this, dayStart + 3600000L, tz), () -> moveDay(-1),
                () -> pickDate(cursorMs, ms -> {
                    dayPicked = true;
                    cursorMs = ms + 12 * 3600000L;      // midday of the picked day
                    buildSheet();
                }), () -> moveDay(1)), new LinearLayout.LayoutParams(0, -2, 1f));
        body.addView(nav, top(4));

        sunRead = Ui.text(this, "", 14, 400, p.text);
        moonRead = Ui.text(this, "", 14, 400, p.text);
        moonReadGlyph = new Ui.GlyphView(this, Ui.GlyphView.Kind.MOON, p.violet, 24);
        // 3.9: the time picked is read right above the chart, in sight with the map
        if (flow.moon) body.addView(readRow(moonReadGlyph, moonRead), top(2));
        else body.addView(readRow(new Ui.GlyphView(this, Ui.GlyphView.Kind.SUN, p.amber, 24), sunRead), top(2));

        DayChart chart = new DayChart(this, p);
        dayChart = chart;
        chart.setData(dayStart, dayEnd, sunAlt, moonAlt, sunHits, moonHits, Fmt.timeFormat(this, tz));
        chart.setBody(flow.moon);
        chart.setCursor(cursorMs);
        chart.setListener(ms -> {
            dayPicked = true;
            cursorMs = ms;
            updateReadouts();
            updateShadows();
            map.redraw();
        });
        body.addView(chart, top(4));
        body.addView(note(Ui.Icon.MOVE, "Drag the chart to change the time."), top(10));
        updateReadouts();
    }

    private LinearLayout readRow(View glyph, TextView text) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(glyph);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(this, 10));
        row.addView(text, tl);
        row.setLayoutParams(top(8));
        return row;
    }

    private void moveDay(int delta) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(cursorMs);
        dayPicked = true;
        c.add(Calendar.DAY_OF_YEAR, delta);   // keep the same time of day
        cursorMs = c.getTimeInMillis();
        buildSheet();
    }

    /** Where the sun and moon are at the cursor, in words, with the light. */
    private void updateReadouts() {
        if (sunRead == null || moonRead == null || you == null) return;
        double lat = you.getLatitude(), lon = you.getLongitude(), bearing = lineBearing();
        double[] s = Astro.sun(cursorMs, lat, lon), m = Astro.moon(cursorMs, lat, lon);
        sunRead.setText(readout(s, bearing, Light.name(Light.of(s[1]))));
        float lit = (float) Astro.moonLit(cursorMs);
        moonReadGlyph.setMoon(lit, Astro.moonWaxing(cursorMs));
        moonRead.setText(readout(m, bearing, Math.round(lit * 100) + "% lit"));
    }

    private String readout(double[] pos, double bearing, String extra) {
        // Just under 0 is still sunset or moonrise to the eye (the air lifts it): "on the horizon", never
        // "below the horizon · lined up" together (Ali's test, 2026-11-15).
        String out = pos[1] >= 0.5 ? Math.round(pos[1]) + "°\u00A0up in the " + Astro.compass(pos[0])
                : pos[1] >= -1 ? "on the horizon in the " + Astro.compass(pos[0])
                : "below the horizon";
        if (extra != null) out += " · " + extra;
        if (Math.abs(FrameMath.diff(pos[0], bearing)) < 0.6 && pos[1] >= -1) out += " · lined up";
        return Character.toUpperCase(out.charAt(0)) + out.substring(1);   // 6.41: the chart itself says the time
    }

    // ---- location ----

    @SuppressLint("MissingPermission")
    private void locate(boolean ask) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (ask) {
                why("Your location is used here on the phone only, to put you on the map.");
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            }
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        for (String prov : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(prov);
            if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
        }
        if (best != null) {
            goTo(best);
            return;
        }
        String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (prov == null) {
            pendingSetYou = false;
            say("Turn on location in your phone's settings, then try again.");
            return;
        }
        say("Finding you…");
        lm.requestSingleUpdate(prov, new LocationListener() {
            @Override public void onLocationChanged(Location l) { goTo(l); }
            @Override public void onStatusChanged(String s, int i, Bundle b) {}
            @Override public void onProviderEnabled(String s) {}
            @Override public void onProviderDisabled(String s) {}
        }, Looper.getMainLooper());
    }

    @Override public boolean mayLocate() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Where the phone is (3.26: the viewfinder's calibration), without moving the map or any point. */
    @Override public void myLocation(boolean ask, java.util.function.Consumer<double[]> got) {
        if (!mayLocate()) {
            if (!ask) {
                got.accept(null);
                return;
            }
            pendingMyLocation = got;
            why("Only to measure from where you are. It stays on this phone.");
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        try {
            for (String prov : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(prov);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException e) {
            got.accept(null);
            return;
        }
        // A fix older than ten minutes may be somewhere else: ask for a new one, the old one meanwhile
        if (best != null) got.accept(new double[]{best.getLatitude(), best.getLongitude()});
        if (best != null && System.currentTimeMillis() - best.getTime() < 600000L) return;
        String prov = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
        if (prov == null) {
            if (best == null) {
                say("Turn on location in your phone's settings, then try again.");
                got.accept(null);
            }
            return;
        }
        try {
            lm.requestSingleUpdate(prov, new LocationListener() {
                @Override public void onLocationChanged(Location l) {
                    if (!isFinishing()) got.accept(new double[]{l.getLatitude(), l.getLongitude()});
                }
                @Override public void onStatusChanged(String s, int i, Bundle b) {}
                @Override public void onProviderEnabled(String s) {}
                @Override public void onProviderDisabled(String s) {}
            }, Looper.getMainLooper());
        } catch (SecurityException e) {
            if (best == null) got.accept(null);
        }
    }

    private void goTo(Location l) {
        if (isFinishing()) return;
        GeoPoint g = new GeoPoint(l.getLatitude(), l.getLongitude());
        map.animateTo(g, 15.0);
        if (pendingSetHere) {         // Now (3.24): that is where it looks from
            pendingSetHere = false;
            if (flow.current() == Flow.HERE) placeHere(g);
            return;
        }
        if (pendingSetYou) {          // "Use my location": that is where you stand
            pendingSetYou = false;
            askPin = false;
            you = g;
            dropPin();
            saveState();
            refresh();
            return;
        }
        if (askPin) {                 // 6.17: Go to my location on a step with a pin asks before moving it
            askPin = false;
            int st = flow.current();
            if (st != Flow.YOU && st != Flow.SUBJECT && st != Flow.HERE) return;
            // 6.25 (review W5): you almost never stand at the far end of the street you photograph; there the map only
            // goes to you
            if (st == Flow.SUBJECT && flow.tool == Flow.LINE) return;
            String what = st == Flow.HERE ? "Look from here?" : st == Flow.YOU ? "Put your spot here?"
                    : "Put your subject here?";
            say(what, "Place it", () -> {
                if (flow.current() != st) return;
                if (st == Flow.HERE) placeHere(g);
                else place(st == Flow.YOU ? 1 : 0, g);
            }, "No", () -> {});
        }
    }

    private boolean askPin;                       // 6.17: Go to my location was pressed: ask about the pin

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_PHOTO_PLACE) {               // allowed or not: what cannot be read is asked for on the page
            root.post(this::pickPhotoToRead);
            return;
        }
        if (code == REQ_CAMERA) {
            java.util.function.Consumer<Boolean> answer = pendingCamera;
            pendingCamera = null;
            boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            if (!ok) say("No camera: AR follows the phone over the drawn sky.");
            if (answer != null) answer.accept(ok);
            return;
        }
        if (code == REQ_NOTIFY) {
            Reminders.Item item = pendingReminder;
            Runnable changed = pendingChanged;
            pendingReminder = null;
            pendingChanged = null;
            Runnable allowed = pendingNotify;
            pendingNotify = null;
            if (item == null && allowed == null) return;
            if (allowed != null && Notes.may(this)) {
                allowed.run();
                return;
            }
            if (item != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                setReminder(item, pendingLine, changed); // the bell does its job once allowed, no second press
            } else {
                say("Without notifications SunWhere cannot remind you. "
                        + "You can allow them in the phone's settings.");
            }
            return;
        }
        if (code != REQ_LOCATION) return;
        java.util.function.Consumer<double[]> mine = pendingMyLocation;
        pendingMyLocation = null;
        for (int r : results) {
            if (r == PackageManager.PERMISSION_GRANTED) {
                if (mine != null) myLocation(false, mine);
                else locate(false);
                return;
            }
        }
        if (mine != null) {
            mine.accept(null);
            return;
        }
        pendingSetYou = false;
        askPin = false;
        pendingSetHere = false;
        say(flow.current() == Flow.HERE ? "Without location, tap the map where you are." : "Without location, move the map by hand to where you are.");
    }

    // ---- the screens over the map ----

    private void showSearch() { showSearch(false); }

    /** @param forSubject 6.19: Where I'll stand's subject to look at, on its spot's step */
    private void showSearch(boolean forSubject) {
        if (search != null) return;
        // The search sets the point that is still missing; with a line drawn, the subject.
        boolean asYou = flow.current() == Flow.YOU && !forSubject;
        search = new SearchScreen(this, p, this, asYou, !asYou && flow.tool == Flow.LINE);
        search.setInsets(insetTop, insetBottom);
        root.addView(search, new FrameLayout.LayoutParams(-1, -1));
        pageIn(search, PAGE_UP);
        // 5.29 (phone audit of 5.26, 1): the mode's tip lay over the results, Amman Citadel under it; it goes
        if (snack != null) {
            snack.removeCallbacks(hideSnack);
            hideSnack.run();
        }
    }

    /** AR (3.5): the camera, asked for once at the first AR press; refused, the drawn sky stays. */
    @Override public void askCamera(java.util.function.Consumer<Boolean> answer) {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            answer.accept(true);
            return;
        }
        if (prefs.getBoolean("camera_refused", false)) {
            answer.accept(false);
            return;
        }
        // 3.25 (phase 3 B-18): the app says why before Android asks, as it does for the location
        new android.app.AlertDialog.Builder(this, dlg())   // over the dark viewfinder
                .setTitle("Use the camera?")
                .setMessage("With the camera, the " + (flow.moon ? "moon" : "sun") + "'s path is drawn over what you see. "
                        + "Nothing is recorded or sent. Android asks next.")
                .setPositiveButton("Use the camera", (d, w) -> {
                    pendingCamera = ok -> {
                        if (!ok) prefs.edit().putBoolean("camera_refused", true).apply();
                        answer.accept(ok);
                    };
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                })
                .setNegativeButton("Not now", (d, w) -> answer.accept(false))
                .setOnCancelListener(d -> answer.accept(false))
                .show();
    }

    /** 6.38: the phone's country: its network's, else its SIM's, else its language's region; "" when none. */
    private String homeCountry() {
        String iso = null;
        try {
            android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            if (tm != null) {
                iso = tm.getNetworkCountryIso();
                if (iso == null || iso.isEmpty()) iso = tm.getSimCountryIso();
            }
        } catch (Exception ignored) {
            // no phone service: the language's region
        }
        if (iso == null || iso.isEmpty()) iso = Locale.getDefault().getCountry();
        String n = Places.countryName(iso);
        if (n != null) Places.homeIso = iso.toLowerCase(Locale.ROOT);
        return n == null ? "" : n;
    }

    @Override public double[] searchNear() {
        if (Places.home == null) Places.home = homeCountry();
        // Near what the map shows, once it shows a town: zoomed out over the world its middle means nothing (Ali, 3.3)
        GeoPoint c = map.center();
        if (c == null || map.zoom() < 8) return null;
        return new double[]{c.getLatitude(), c.getLongitude()};
    }

    /** 6.19.1: a search for the subject looks round where you stand; one for where you stand, round the subject. */
    @Override public double[] searchFrom(boolean asYou) {
        GeoPoint at = asYou ? subject : you;
        if (at == null || flow.tool == Flow.NOW) return null;
        return new double[]{at.getLatitude(), at.getLongitude()};
    }

    /** 6.40: the search's Tap the map instead. */
    @Override public void tapInstead() {
        closeSearch();
        askTap();
    }

    /** The map in sight for the tap the step asks for; the first time on a map with no point, your location is offered. */
    private void askTap() {
        askTapNow();
        tapAsked = true;
    }

    /** 6.41 (audit): the bar asking for a tap goes once the tap is made or the step is left, not seconds later. */
    private boolean tapAsked;

    private void endTapAsk() { if (tapAsked) { tapAsked = false; hideSnack.run(); } }

    private void askTapNow() {
        sheet.setStop(Sheet.PEEK, true);
        int st = flow.current();
        String what = st == Flow.YOU ? "Tap the map where you will stand." : st == Flow.LOOK || flow.tool != Flow.LINE
                ? "Tap your subject on the map." : "Tap the far end of the street on the map.";
        // 6.40 (audit): the location is asked for here, where a far-out map would need it, not when a path opens
        if (you != null || subject != null || prefs.getBoolean("asked_location", false)) {
            say(what);
            return;
        }
        prefs.edit().putBoolean("asked_location", true).apply();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            say(what);
            locate(false);
            return;
        }
        say(what + " Or start where you are?", "Use my location", () -> locate(true), null, null);
        snack.removeCallbacks(hideSnack);
        snack.postDelayed(hideSnack, 15000);   // long enough to read it (Ali, 2026-11-22: it went in 7 s)
    }

    @Override public void closeSearch() {
        if (search == null) return;
        search.hideKeyboard();
        View gone = search;
        search = null;
        pageOut(gone, PAGE_UP);
    }

    @Override public void placePicked(Places.Place place, boolean asYou) {
        closeSearch();
        GeoPoint g = new GeoPoint(place.lat, place.lon);
        if (tooClose(asYou ? subject : you, g)) {
            say("That is on top of the other point. Pick a place at least 10 m away.");
            return;
        }
        backupYou = backupSubject = null;
        if (asYou) {
            you = g;
            armed = 0;
            dropPin();
        } else {
            subject = g;
            subjectName = place.name;
            newSubject();
            armed = 1;
            if (flow.tool == Flow.STAND) setStandTarget(true);   // 6.19: the view from your spot turns to it
            // 3.25 (Ali, phase 3 B-05): what the map says it is, and how tall, instead of the last subject's kind
            if (flow.tool != Flow.LINE && (place.kind >= 0 || place.height > 0)) {
                subjectKind = place.kind >= 0 ? place.kind : subjectKind;
                subjectHeight = place.height > 0 ? place.height : FrameMath.KIND_HEIGHTS[subjectKind];
                heightFrom = place.height > 0 ? H_MAP : H_KIND;
                // the building there may say more than its kind; never a bridge's: what is mapped under its middle is not it
                if (place.kind == 5 && place.height <= 0) lookUpPeak(g, place.ele, true);
                else if (place.height <= 0 && !Places.bridge(place.type)) lookUpHeight(g);
            } else if (flow.tool == Flow.LINE && place.height > 0) subjectHeight = place.height;
            // 6.38 (Ali, 6.37 round 2: "Oxford Street" picked, then "you are on Great Marlborough Street, not Regent
            // Street"): a street picked from the search is that street, whatever the map names at its point (a junction)
            if (flow.tool == Flow.LINE && Places.isStreet(place) && place.name != null) setRoad(g, place.name);
            else if (flow.tool != Flow.LINE && place.kind < 0 && place.height <= 0) lookUpHeight(g);   // 6.40: a known height was
            // looked up again and lost to a small building under the pin
            // 6.39 (Ali, every run: A street was the hardest task, guessing where it points and where to stand on it): the
            // map knows the street's line, so both ends are set and the step after shows them
            double[] e = flow.tool == Flow.LINE && Places.isStreet(place) ? Street.ends(place.stretches, place.lat, place.lon) : null;
            if (e != null) {
                streetPicked(e, place.name);
                return;
            }
            if (flow.tool == Flow.LINE && Places.isStreet(place)) askStreetLine(place, g);
            // 6.40 (audit: back to "Your subject: Big Ben", then Next): the map says what it is and how tall, so there is
            // nothing left to ask; the height is said on How you want it, and Back shows it on the map
            if (flow.tool == Flow.FIND && flow.current() == Flow.SUBJECT && (place.kind >= 0 || place.height > 0)) {
                mapLineId = MAP_LINE;
                saveState();
                map.setCenter(g, 16.0);
                flow.next();
                enterStep();
                refresh();
                return;
            }
        }
        mapLineId = MAP_LINE;
        saveState();
        if (you != null && subject != null) fit(you, subject);
        else {
            map.setCenter(g, 16.0);
        }
        refresh();
    }

    /** 6.39: the street picked by name whose ends the app placed: {far lat, lon, your lat, lon}; null when a point moved. */
    private double[] streetSet;

    /**
     * 6.39 (Ali, round 2: the row picked was the street's article, which has no line, so he placed both ends by hand and
     * stood on another street): the map is asked for the street's line; its ends are set while nothing was placed since.
     */
    private void askStreetLine(Places.Place place, GeoPoint g) {
        final GeoPoint youBefore = you;
        say("Finding both ends of " + (place.name == null ? "the street" : place.name) + "\u2026");
        Places.streetLine(place, found -> {
            if (!isFinishing()) hideSnack.run();
            if (found == null || isFinishing() || flow.tool != Flow.LINE || subject != g || you != youBefore) return;
            if (flow.current() != Flow.SUBJECT && flow.current() != Flow.YOU) return;
            java.util.List<double[]> all = new java.util.ArrayList<>();
            for (Places.Place o : found) all.addAll(o.stretches);
            double[] e = Street.ends(all, found.get(0).lat, found.get(0).lon);
            if (e == null) return;
            streetPicked(e, place.name);
        });
    }

    /**
     * 6.40 (audit: with both ends known the app still stopped on "You look down Oxford Street \u00b7 Turn round \u00b7 Next", asking
     * for a direction before anyone knew which one the sun ever comes down): straight to the times, looking whichever way
     * is sooner; the other way is one press on When.
     */
    private void streetPicked(double[] e, String name) {
        streetEnds(e, name);
        streetPick = true;
        streetSince = System.currentTimeMillis();
        flow.go(Flow.WHEN);
        enterStep();
        fit(you, subject);
    }

    /** 6.40: the street's direction is not chosen yet: both are worked out first, and nothing is shown before. */
    private boolean streetPick;
    private long streetSince;
    /** The times looking the other way down the placed street, for the body chosen; null while not known. */
    private Astro.Found streetTurn;

    /** The street seen the other way: what {@code f} says with the two ends changed over. */
    private <T> T turned(java.util.function.Supplier<T> f) {
        GeoPoint u = you, s = subject;
        you = s;
        subject = u;
        try {
            return f.get();
        } finally {
            you = u;
            subject = s;
        }
    }

    /** Are the buildings of both looks in (or not to be had)? */
    private boolean streetReady() {
        java.util.function.Supplier<Boolean> in = () -> Buildings.state(this, you.getLatitude(), you.getLongitude(), lineBearing()) != Buildings.ASKED;
        return in.get() && turned(in);
    }

    /** Both looks are worked out: open on the sooner one. False while it waits, or when it turned the street round. */
    private boolean settleStreet(Astro.Found mine, Astro.Found other, int g) {
        if (!streetReady() && System.currentTimeMillis() - streetSince < 2500) {
            root.postDelayed(() -> {
                if (streetPick && g == generation && !isFinishing() && you != null && subject != null) {
                    generation++;
                    compute();
                }
            }, 300);
            return false;
        }
        streetPick = false;
        if (other == null || other.next == null || mine.next != null && mine.next.timeMs <= other.next.timeMs) return true;
        streetTurn = other;
        turnStreet();
        return false;
    }

    /** Look down the street the other way: you at its other end, with the times already worked out. */
    private void turnStreet() {
        Astro.Found there = streetTurn, was = flow.moon ? foundMoon : foundSun;
        double[] e = streetSet;
        streetEnds(new double[]{e[2], e[3], e[0], e[1]}, subjectName);
        dayPicked = false;
        dropPin();
        refresh();
        if (there != null) {
            if (flow.moon) foundMoon = there;
            else foundSun = there;
            streetTurn = was;
            buildSheet();
        }
        fit(you, subject);
    }

    /** "west": the way you look down the street. */
    private String looks() { return Fmt.compassWord(lineBearing()); }

    /** "Looking west · sunset": which way, and what the sun or moon does there; a street running north has neither. */
    private String lookName(String way, double bearing) {
        double off = Math.abs(((bearing % 180) + 180) % 180 - 90);          // from due east or west
        if (off > 60) return "Looking " + way;
        return "Looking " + way + " · " + (flow.moon ? bearing < 180 ? "moonrise" : "moonset" : bearing < 180 ? "sunrise" : "sunset");
    }

    /** 6.40: which way to look down a placed street, right under the answer; the way that never works says so. */
    private void addStreetLooks(LinearLayout into, Astro.Hit first, String bn) {
        String here = looks(), there = turned(this::looks);
        boolean second = lineBearing() < 180;       // the westward look stands first, whichever is on
        // 6.42 (three blind runs: "Looking west, with no word on what it means"): the side of the day comes with it
        String now = lookName(here, lineBearing()), turn = lookName(there, Astro.norm360(lineBearing() + 180));
        String[] names = second ? new String[]{turn, now} : new String[]{now, turn};
        int on = second ? 1 : 0;
        into.addView(Ui.segmented(this, p, names, on, i -> { if (i != on) turnStreet(); }), top(12));
        if (streetTurn == null || mode == 1) return;
        String said = streetTurn.next == null ? (streetTurn.hidden ? "Looking " + there + ": hidden all year." : "Looking " + there + ": never this year.")
                : first == null || streetTurn.next.timeMs < first.timeMs - 12 * 3600000L ? "Looking " + there + " may be sooner." : null;
        if (said != null) into.addView(note(flow.moon ? Ui.Icon.MOON : Ui.Icon.SUN, said), top(8));
    }

    /** Both ends of a street: you at its east end looking west (sunsets), the far end at the other. */
    private void streetEnds(double[] e, String name) {
        subject = new GeoPoint(e[0], e[1]);
        you = new GeoPoint(e[2], e[3]);
        subjectName = name;
        streetSet = new double[]{e[0], e[1], e[2], e[3]};
        if (name != null) {
            setRoad(subject, name);
            setRoad(you, name);
        }
        mode = 0;
        prefs.edit().putInt("mode", 0).putString("street_set", e[0] + "," + e[1] + "," + e[2] + "," + e[3]).apply();
        mapLineId = MAP_LINE;
        armed = 1;
        saveState();
    }

    private static double[] readStreet(String s) {
        String[] a = s == null ? new String[0] : s.split(",");
        if (a.length != 4) return null;
        try {
            return new double[]{Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The app's own two ends of the street are still where it put them. */
    private boolean streetPlaced() {
        return flow.tool == Flow.LINE && streetSet != null && you != null && subject != null
                && at(subject, streetSet[0], streetSet[1]) && at(you, streetSet[2], streetSet[3]);
    }

    private static boolean at(GeoPoint g, double lat, double lon) {
        return Math.abs(g.getLatitude() - lat) < 1e-6 && Math.abs(g.getLongitude() - lon) < 1e-6;
    }

    private void showFrame(long ms) {
        if (frame != null || you == null || subject == null) return;
        if (editing) stopEditing();
        FrameScreen.Line l = new FrameScreen.Line();
        l.youLat = you.getLatitude();
        l.youLon = you.getLongitude();
        l.subLat = subject.getLatitude();
        l.subLon = subject.getLongitude();
        l.mode = mode;
        l.height = flow.tool == Flow.LINE ? subjectHeight : shotHeight();   // 6.26.1: the height drawn is the one saved
        l.kind = subjectKind;
        l.name = subjectName != null ? subjectName : lineName();
        l.tz = tz;
        l.sunNext = next(foundSun);
        l.moonNext = next(foundMoon);
        l.panDeg = shotPan;
        l.pitch = shotPitch;
        l.moon = flow.moon;
        if (shotExtras != null) {                 // 6.3: Describe it's other subjects; the gap's point is not drawn
            java.util.List<double[]> ex = new java.util.ArrayList<>();
            java.util.List<String> names = new java.util.ArrayList<>();
            readExtras(shotExtras, ex, names);
            l.extras = ex.toArray(new double[0][]);
            l.extraNames = names.toArray(new String[0]);
            l.hideSubject = shotHide;
        }
        if (shotBoth) l.both = true;
        // Opened on Your shot: "Sun lined up" goes back to that moment, not to the soonest one (Ali, 2026-11-15)
        // 3.23 (phase 3, B-03): only a moment that is lined up is called so. A time saved from the viewfinder after
        // the scale was dragged is not; Build the shot's planned moment is (the body sits where the picture put it).
        if (flow.current() == Flow.SHOT && ms > 0 && (flow.tool == Flow.BUILD || flow.tool == Flow.FIND || flow.tool == Flow.AI
                || onLineAt(ms, flow.moon))) {
            if (flow.moon) l.moonNext = ms; else l.sunNext = ms;
            // 6.12: a shot with the body beside the subject (Find the spot's Beside it) is lined up where the body is
            // then, a little to the side, not right behind it: the ruler's Lined up pin and the band follow it
            // 6.53: so is a composed shot's (or a photo's), however far to the side the picture has it
            if (flow.tool != Flow.LINE && mode == 0) {
                double[] b = flow.moon ? Astro.moon(ms, l.youLat, l.youLon) : Astro.sun(ms, l.youLat, l.youLon);
                double off = FrameMath.diff(b[0], lineBearing());
                if (Math.abs(off) > 0.3 && Math.abs(off) < (flow.tool == Flow.BUILD ? 120 : 5)) l.offsetDeg = off;
            }
        }
        cursorMs = ms;
        frame = new FrameScreen(this, this, l, ms, focal, portrait);
        frame.setInsets(insetTop, insetBottom);
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1));
        pageIn(frame, PAGE_UP);
        setupWindow();
        hideSnack.run();
        guideOnce(Tutorial.Kind.FRAME);   // 3.20: how the viewfinder works, the first time it opens
    }

    @Override public void closeFrame() {
        if (frame == null) return;
        cursorMs = frame.time();
        setShotFraming(frame.panDeg(), frame.framePitch());
        boolean onShot = flow.current() == Flow.SHOT;
        View gone = frame;
        frame = null;
        pageOut(gone, PAGE_UP);
        setupWindow();
        if ((you != null && subject != null && (tab == 1 || onShot)) || flow.current() == Flow.HERE) buildSheet();
        if (onShot) guideOnce(Tutorial.Kind.SHOT);   // the viewfinder came first (a time picked on When): Your shot's now   // Your shot's picture as left there; Now's time
    }

    @Override public void frameTime(long ms) { cursorMs = ms; }

    @Override public void frameLens(double focalMm, boolean portrait) {
        this.focal = focalMm;
        this.portrait = portrait;
        prefs.edit().putFloat("focal_mm", (float) focalMm).putBoolean("portrait", portrait).apply();
    }

    @Override public void subjectHeight(double metres, int kind) {
        subjectHeight = metres;
        subjectKind = kind;
        heightFrom = metres > 0 ? H_YOU : H_NONE;     // 6.26: no height = a line of sight, kept with the shot
        saveState();
        keepHeightOnSaved();
        if (trip == null && you != null && subject != null) buildSheet();
    }

    /** 6.26.1 (owner: "I saved only line of sight and it didn't save"): a shot already saved takes the new height (or none)
     *  at once, whatever key is pressed after (Your shot's Saved key did nothing on a saved shot). */
    private void keepHeightOnSaved() {
        Trip.Line have = savedShot();
        if (have != null) {
            double h = heightToSave();
            if (Math.abs(have.height - h) > 1e-6 || have.kind != subjectKind) {
                Trip.setHeight(this, have.id, h, subjectKind);
                say(h > 0 ? "Saved: the subject is " + Fmt.height(h) + " tall." : "Saved as a line of sight (no subject height).");
            }
        }
    }

    // ---- Plan a frame: make the picture first, be told where to stand ----

    private void showCompose() {
        if (compose != null || subject == null) return;
        String key = subject.getLatitude() + "," + subject.getLongitude() + "," + flow.moon;
        if (keptCompose != null && key.equals(keptComposeKey)) {     // the picture as it was left
            compose = keptCompose;
            keptCompose = null;
            compose.setInsets(insetTop, insetBottom);
            root.addView(compose, new FrameLayout.LayoutParams(-1, -1));
            hideSnack.run();
            return;
        }
        keptCompose = null;
        keptComposeKey = key;
        compose = new ComposeScreen(this, this, subject.getLatitude(), subject.getLongitude(), subjectName,
                subjectHeight, subjectKind, focal, portrait, tz, drone, searchFrom > 0 ? searchFrom : System.currentTimeMillis(),
                flow.moon);
        compose.setInsets(insetTop, insetBottom);
        root.addView(compose, new FrameLayout.LayoutParams(-1, -1));
        hideSnack.run();
    }

    /** The compose view's own Back key: the same as the phone's Back, one step back. */
    @Override public void droneChanged(boolean d) {
        drone = d;
        prefs.edit().putBoolean("drone", drone).remove("drone_hand").apply();
    }

    @Override public void closeCompose() {
        if (backFromEdit()) return;
        if (flow.current() == Flow.COMPOSE) {
            flow.back();
            enterStep();
        } else {
            removeCompose();
        }
    }

    /** Takes Build it off the screen, and keeps it: going back to it shows the same picture. */
    private void removeCompose() {
        if (compose == null) return;
        root.removeView(compose);
        keptCompose = compose;
        compose = null;
    }

    @Override public void composed(double lat, double lon, long timeMs, double focalMm, boolean port, double height, int kind,
                                   double panDeg, double pitch) {
        removeCompose();
        backupYou = backupSubject = null;
        you = new GeoPoint(lat, lon);
        // 3.23 (phase 3, B-04): Build the shot always puts the body behind the subject; Line up's Behind you never leaks in
        mode = 0;
        prefs.edit().putInt("mode", 0).apply();
        subjectHeight = height;
        subjectKind = kind;
        mapLineId = MAP_LINE;
        armed = 0;
        tab = 0;
        frameLens(focalMm, port);
        setShotFraming(panDeg, pitch);             // the picture as it is framed on screen (after a lens change too)
        saveState();
        goShot(timeMs);
        dropPin();
        fit(you, subject);
    }

    @Override public int ground(double lat, double lon) {
        return Ground.at(lat, lon, getPackageName());
    }

    // ---- planned shoots, from the viewfinder ----

    /** The key a moment at this time has as a shoot: the moon's if the moon is the one on the line then. */
    private String shootKey(long ms) {
        double b = lineBearing();
        double[] s = Astro.sun(ms, you.getLatitude(), you.getLongitude()), m = Astro.moon(ms, you.getLatitude(), you.getLongitude());
        boolean moon = m[1] > -1 && Math.abs(FrameMath.diff(m[0], b)) < Math.abs(FrameMath.diff(s[0], b));
        return Reminders.key(mapLineId, moon, ms);
    }

    @Override public boolean planned(long ms) {
        if (looksAside(ms)) return lookReminded(ms, frame.focusMoon()) != null;   // 6.46: the bell is the moon's own while it is looked at
        Trip.Line l = savedShot();
        return l != null && Reminders.has(this, Reminders.key(l.id, flow.moon, ms));
    }

    @Override public boolean kept(long ms) { return ms == shotMs && savedShot() != null; }

    /** The bell in the viewfinder: the same as Remind me on Your shot. */
    @Override public void planShoot(long ms, Runnable changed) {
        if (you == null || subject == null) return;
        if (looksAside(ms)) { remindLook(ms, frame.focusMoon(), changed); return; }
        checkedMoment(ms, true, at -> {
            if (at != shotMs) {
                shotMs = at;
                prefs.edit().putLong("shot_ms", at).apply();
                setSavedShot(null);
            }
            remind(at, changed);
        });
    }

    /**
     * 6.46 (owner, asked what Remind me should be for after a look at the moon: "Remind me for the moon"): the viewfinder shows
     * the body the shot is not about, away from the line. When it is lined up then, it is a shot of that body, as Save's.
     */
    private boolean looksAside(long ms) {
        if (frame == null || you == null || subject == null || frame.focusMoon() == flow.moon) return false;
        return Math.abs(FrameMath.diff(bodyAt(ms, frame.focusMoon())[0], lineBearing())) >= 1.5 || bodyAt(ms, frame.focusMoon())[1] < -0.5;
    }

    private double[] bodyAt(long ms, boolean moon) {
        return moon ? Astro.moon(ms, you.getLatitude(), you.getLongitude()) : Astro.sun(ms, you.getLatitude(), you.getLongitude());
    }

    /** The shot kept by a look at that body at that minute, while its reminder is set; else null. */
    private Trip.Line lookReminded(long ms, boolean moon) {
        for (Trip.Line l : Trip.loadLines(this))
            if (l.moon == moon && l.timeMs / 60000 == ms / 60000 && Math.abs(l.youLat - you.getLatitude()) < 1e-6
                    && Math.abs(l.youLon - you.getLongitude()) < 1e-6 && Math.abs(l.subLat - subject.getLatitude()) < 1e-6
                    && Math.abs(l.subLon - subject.getLongitude()) < 1e-6 && Reminders.has(this, Reminders.key(l.id, moon, l.timeMs))) return l;
        return null;
    }

    /**
     * Remind me for the body looked at, at the time on screen: a shot of its own, framed as it is seen, with its reminder. The
     * shot being planned stays as it is. Below the horizon there is nothing to be reminded of: the bar says when it rises.
     */
    private void remindLook(long ms, boolean moon, Runnable changed) {
        double[] pos = bodyAt(ms, moon);
        if (pos[1] < -0.5) { frame.sayDown(moon); return; }
        if (ms <= System.currentTimeMillis()) { say("That moment has passed."); return; }
        Trip.Line l = lookReminded(ms, moon);
        if (l == null) {
            Trip.Line d = new Trip.Line(MAP_LINE, subjectName, you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude(), 0);
            d.height = heightToSave();
            d.kind = subjectKind;
            d.timeMs = ms;
            d.moon = moon;
            d.named = false;
            d.subjectName = subjectName;
            d.panDeg = frame.lookPan();
            d.pitch = frame.lookPitch();
            d.lens = focal;
            d.extras = shotExtras;
            d.hide = shotHide;
            d.tool = Flow.LINE;                 // its words say how far off the line it is
            l = sameSaved(d);
            if (l == null) {
                l = Trip.addShot(this, d);
                savesMade++;
                nameShot(l);
                if (trip != null) trip.reload();
            }
            lookSaid = "The " + (moon ? "moon" : "sun") + " at " + Fmt.time(this, ms, tz);
        }
        String aside = Fmt.beside(FrameMath.diff(pos[0], lineBearing()), subjectName == null ? street() ? "the far end" : "the subject" : subjectName);
        toggleReminder(new Reminders.Item(Reminders.key(l.id, moon, l.timeMs), l.timeMs,
                (moon ? "Moon " : "Sun ") + aside + (aside.isEmpty() ? "at " : " at ") + Fmt.time(this, l.timeMs, tz), l.name), l, changed);
    }

    private String lookSaid;                   // the bar after it: which body, and when

    /** You moved in the viewfinder: the same You everywhere; the answers are worked out again. */
    @Override public boolean moveYou(double lat, double lon) {
        if (subject != null && tooClose(subject, new GeoPoint(lat, lon))) {
            say("That is on top of " + endWord() + ". Stand at least 10 m away.");
            return false;
        }
        retimeShot = false;                   // 5.20 (owner): walking in the viewfinder keeps its time
        walkedNote = true;                    // the bar says when it lines up from the new spot
        you = new GeoPoint(lat, lon);
        mapLineId = MAP_LINE;
        setSavedShot(null);
        saveState();
        refresh();
        return true;
    }

    @Override public void saveShot(long ms) {
        if (flow.tool == Flow.STAND && frame != null && you != null && !(standTarget() && subject != null)) {
            // 6.1: Where I'll stand has no subject: the view is kept as a line to a point 500 m along it
            double[] at = frame.aimPoint(500);
            subject = new GeoPoint(at[0], at[1]);
            subjectName = null;
            subjectHeight = 0;
            mapLineId = MAP_LINE;
            saveState();
        }
        if (you == null || subject == null) return;
        checkedMoment(ms, false, this::saveShotAt);
    }

    /**
     * Save and Remind me in the viewfinder go through here: {@code go} with a moment that is right for the shot, or with the
     * one picked when it is not. 6.44 (a blind run looked at the moon at 11:35 PM, pressed Remind me, and got "Sunset behind
     * Big Ben" at 11:35 PM): Remind me asked nothing.
     */
    private void checkedMoment(long ms, boolean remind, java.util.function.LongConsumer go) {
        // 6.22 (owner, the moon shown lined up and Save saying "the sun is below the horizon"): the viewfinder showing the
        // other body alone saves a shot of that body; 6.44: when it is lined up then. A look at the moon leaves a sun shot one
        if (frame != null && frame.focusMoon() != flow.moon) {
            boolean m = frame.focusMoon(), was = flow.moon;
            flow.moon = m;
            if (momentProblem(ms) != null) flow.moon = was;
            else {
                prefs.edit().putBoolean("moon", m).apply();
                p.setMoon(m);
                keepRoute();
            }
        }
        // 4.28.4 (audit: at 18:12 the viewfinder said "Sun is below the horizon" and Replace saved it all the same): a moment
        // with the body down, or off the line (not Build the shot, which frames off it on purpose), is asked about first
        String wrong = ms != shotMs ? momentProblem(ms) : null;
        if (wrong == null) {
            go.accept(ms);
            return;
        }
        long near = frame != null && frame.focusMoon() == flow.moon ? frame.nearestLinedUp() : -1;   // 6.22: the body shown's own lined-up moment
        long lined = near > 0 && momentProblem(near) == null ? near
                : shotMs > 0 && momentProblem(shotMs) == null ? shotMs : 0;
        // 6.39: a sheet rebuilt under this question (an answer coming in) drops Where I'll stand's view, and saving
        // then stopped the app: the points asked about are the points saved
        final GeoPoint youThen = you, subjectThen = subject;
        java.util.function.LongConsumer back = at -> {
            if (frame != null) {                           // the picture goes to what is kept
                if (frame.focusMoon() != flow.moon) frame.showBody(flow.moon);
                frame.jumpTo(at);
            }
            askedAbout(youThen, subjectThen, at, go);
        };
        boolean save = !remind;
        if (remind && lined > 0) {
            // asked which of two times, both testers had meant neither: Remind me is about the shot, so it goes there and says so
            remindedBack = true;
            back.accept(lined);
            return;
        }
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this, p.night
                ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle((save ? "Save " : "Remind you of ") + Fmt.time(this, ms, tz) + "?")
                .setMessage(wrong)
                .setNegativeButton("Cancel", null)
                .setNeutralButton(save ? "Save it anyway" : "Yes, " + Fmt.time(this, ms, tz), (d, i) -> askedAbout(youThen, subjectThen, ms, go));
        if (lined > 0) b.setPositiveButton("Save " + Fmt.time(this, lined, tz) + " instead",
                (d, i) -> back.accept(lined));
        b.show();
    }

    /** 4.28.4: what is wrong with a moment for this shot, in words, or null: the body below the horizon, or off the line. */
    private String momentProblem(long ms) {
        double[] pos = flow.moon ? Astro.moon(ms, you.getLatitude(), you.getLongitude()) : Astro.sun(ms, you.getLatitude(), you.getLongitude());
        String body = flow.moon ? "moon" : "sun";
        if (pos[1] < -0.5) return "The " + body + " is below the horizon then.";
        // 5.12 (owner: "the date was outside my trip days"): a trip's shot moved off the trip's days says so first
        Trip.Line from = originShot();
        if (from != null && from.trip != null) for (Trip.TripDef t : Trip.loadTrips(this)) {
            if (!t.id.equals(from.trip)) continue;
            if (ms < t.start || ms >= t.start + t.days * Spots.DAY)
                return "That day is not on " + t.name + " (" + Fmt.days(this, t.start, t.start + (t.days - 1) * Spots.DAY, tz)
                        + "): the shot would leave the trip.";
        }
        if (flow.tool == Flow.BUILD || flow.tool == Flow.STAND) return null;
        double off = Math.abs(FrameMath.diff(pos[0], lineBearing()));
        if (off >= 1.5) return "The " + body + " is " + (mode == 0 ? Fmt.beside(FrameMath.diff(pos[0], lineBearing()),
                subjectName == null ? street() ? "the far end" : "the subject" : subjectName) + " then." : Math.round(off) + "° from right behind you then.");
        return null;
    }

    void buildSheetForTest() { buildSheet(); }

    private void askedAbout(GeoPoint youThen, GeoPoint subjectThen, long ms, java.util.function.LongConsumer go) {
        if (you == null) you = youThen;
        if (subject == null) subject = subjectThen;
        go.accept(ms);
    }

    private void saveShotAt(long ms) {
        if (ms != shotMs) {
            shotMs = ms;
            prefs.edit().putLong("shot_ms", ms).apply();
            setSavedShot(null);
        }
        Trip.Line before = savedShot();
        Trip.Line l = saveShot(before == null);   // already saved: its framing is brought up to date (review)
        // 3.23 (phase 3, B-10): a second tap keeps the first bar (its Undo and Rename); later it says it is saved already
        if (before != null && l != null && snack.getVisibility() != View.VISIBLE) say("Already saved as " + l.name);
    }

    @Override public void styleMap(MapView m) {
        m.setTileSource(styles[style].source);
        m.setBackgroundColor(p.bg);
        TilesOverlay tiles = m.getOverlayManager().getTilesOverlay();
        tiles.setLoadingBackgroundColor(p.bg);
        tiles.setLoadingLineColor(p.line);
        tiles.setColorFilter(mapFilter(style));
    }

    @Override public void showSettings() {
        if (settings != null) return;
        String[] names = new String[styles.length];
        for (int i = 0; i < styles.length; i++) names[i] = styles[i].name;
        settings = new SettingsSheet(this, p, names, style, new SettingsSheet.Listener() {
            @Override public void onTheme(int theme) {
                if (theme == Ui.theme(MainActivity.this)) return;
                prefs.edit().putInt("theme", theme).apply();
                Reveal.keep(root, touchX, touchY);
                recreate();                       // the whole screen reads the new theme; everything is saved already
            }
            @Override public void onDesign(int design) {
                if (design == Ui.design(MainActivity.this)) return;
                prefs.edit().putInt("design", design).apply();
                Reveal.keep(root, touchX, touchY);
                recreate();                       // like the theme: everything reads the new design
            }
            @Override public void onAccent(int accent) {
                if (accent == Ui.accentIndex(MainActivity.this)) return;
                prefs.edit().putInt("accent2", accent).apply();
                Reveal.keep(root, touchX, touchY);
                recreate();
            }
            @Override public void onMapLook() { showMapLook(); }      // 6.41: the same thumbnails as the map's layers key
            // 3.23 (sweep S10): a guide opens over Settings, so closing it comes back to Settings
            @Override public void onHelp() { showTutorial(); }
            @Override public void onGuide(Tutorial.Kind kind) { showTutorial(kind); }
            @Override public void onTour(int which) { startTour(which); }
            @Override public void onClose() { closeSettings(); }
        });
        settings.setInsets(insetTop, navBottom());
        root.addView(settings, new FrameLayout.LayoutParams(-1, -1));
        pageIn(settings, PAGE_TAB);
    }

    private void closeSettings() {
        if (settings == null) return;
        View gone = settings;
        settings = null;
        pageOut(gone, PAGE_TAB);
    }

    private void showTutorial() {
        showTutorial(Tutorial.Kind.INTRO);
    }

    /** 6.9: the first start, over Home (which is built under it, so Done lands there at once). */
    private void showWelcome() {
        if (welcome != null) return;
        welcome = new Welcome(this, p, this);
        welcome.setInsets(insetTop, insetBottom);
        root.addView(welcome, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void welcomeDone() {
        if (welcome == null) return;
        root.removeView(welcome);
        welcome = null;
        if (home == null) showHome();
        else home.refresh(flow.moon, continueText());
        // owner: "playing the tutorial of course once at home"
        if (!prefs.getBoolean("tutorial_done", false)) root.post(() -> { if (tutorial == null && welcome == null) showTutorial(); });
        else root.post(this::followHeldLink);
    }

    @Override public void accountReady() { syncSaved(); }

    /** The first start's page, for the tests. */
    Welcome welcomeForTest() { return welcome; }

    /** A guide (3.20): How it works, a tool's, or the viewfinder's. One at a time, over everything. */
    private void showTutorial(Tutorial.Kind kind) {
        if (tutorial != null) return;
        tutorial = new Tutorial(this, p, kind, this::closeTutorial);
        tutorial.setInsets(insetTop, insetBottom);
        // 6.12 (owner: "after the first tutorial is done don't force the user to take a tour"): the overview ends on
        // Got it; the tour waits on Home, beside How it works, glowing until it is used
        root.addView(tutorial, new FrameLayout.LayoutParams(-1, -1));
    }

    private boolean seen(Tutorial.Kind kind) { return prefs.getBoolean(Tutorial.seenKey(kind), false); }

    private static boolean isMode(Tutorial.Kind k) {
        return k == Tutorial.Kind.LINE || k == Tutorial.Kind.FIND || k == Tutorial.Kind.BUILD || k == Tutorial.Kind.NOW
                || k == Tutorial.Kind.ONE || k == Tutorial.Kind.DESCRIBE || k == Tutorial.Kind.STAND;   // 6.8
    }

    /** The viewfinder's guide the first time only (3.20). Posted: the screen under it is built first. */
    private void guideOnce(Tutorial.Kind kind) {
        if (isMode(kind) || kind == Tutorial.Kind.SHOT) tipOnce(kind);
        else if (!seen(kind)) root.post(() -> { if (tutorial == null) showTutorial(kind); });
    }

    /**
     * 5.0 (owner: "implement all": the guides as tips in place, not decks): the first time a mode starts, or Your shot
     * shows, one line in the bar says what to do here, with **How it works** for the whole guide. The decks stay in
     * Help, Settings and Home.
     */
    private void tipOnce(Tutorial.Kind kind) {
        if (seen(kind)) return;
        // 6.10 (owner, a tip bar over the map: "what is this, make it a professional app"): no tip bar. Each step's
        // sheet already says what to do there; the guide stays behind the three dots and Help. 6.40: your location is
        // offered when the map waits for a tap (askTap).
        prefs.edit().putBoolean(Tutorial.seenKey(kind), true).putBoolean(Tutorial.seenKey(Tutorial.Kind.MAP), true).apply();
    }

    private void closeTutorial() {
        if (tutorial == null) return;
        Tutorial.Kind kind = tutorial.kind();
        root.removeView(tutorial);
        tutorial = null;
        prefs.edit().putBoolean(Tutorial.seenKey(kind), true).apply();
        root.post(this::followHeldLink);
        // 4.15 (Ali on the phone: the modes were explained twice at the first start, by the overview's "Pick a mode" and
        // then Which mode?): the overview alone; Which mode? stays one tap away on Home
    }

    /** The map's location key: straight there when allowed; otherwise say what it is for before Android asks. */
    private void askLocation() {
        // 6.17 (owner): the key goes to where you are and asks whether the pin goes there too (5.31.1 moved Now's at once)
        askPin = true;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            locate(true);
            return;
        }
        say("Your location centres the map where you are. Android asks next.", "Allow", () -> locate(true), null, null);
    }

    /**
     * Back closes the top thing first, then goes one step back in the tool, then to Home; only Home leaves the
     * app (all is saved as you go). A plain Activity has no AndroidX dispatcher. 6.28: on Android 13 and later the
     * OnBackInvokedCallback registered in onCreate calls this; earlier, the system does.
     */
    @Override
    public void onBackPressed() {
        if (PickSheet.closeTop(this) || OverPage.closeTop(this)) return;
        if (editing && !covered()) {                 // 6.23: Back drops the drawing first, then the editing mode
            if (drawing != null) {
                drawing = null;
                paintEditCard();
                map.redraw();
            } else stopEditing();
            return;
        }
        if (welcome != null) {                       // 6.9: the form or the gear back to Welcome; from Welcome, out
            if (!welcome.back()) super.onBackPressed();
            return;
        }
        if (mapLook != null) closeMapLook();
        else if (tutorial != null) closeTutorial();
        else if (settings != null) closeSettings();
        else if (frame != null) { if (!frame.closeDialog()) closeFrame(); }
        else if (compose != null && compose.closeDialog()) { /* the dialog closed */ }
        else if (search != null) closeSearch();
        else if (people != null) { if (!people.back()) closePeople(); }
        else if (planner != null) { if (!planner.back()) closePlanner(); }
        else if (trip != null) { if (!trip.back()) closeTrip(); }   // 4.19: an open trip closes onto the shelf first
        else if (home != null) super.onBackPressed();
        // 6.33: How you want it opens full, so its Back is the step before, not the half height
        else if (sheet.stop() == Sheet.FULL && sheet.isPullable() && flow.current() != Flow.SUN) sheet.setStop(Sheet.HALF, true);
        else if (backFromEdit()) { /* 6.47: the shot as it was */ }
        else if (fromPeople && flow.tool != Flow.HOME) backToPeople();
        else if (fromPhoto && flow.current() == Flow.SHOT && photoRead != null) backToPhoto();
        else if (fromTodo != null && (flow.current() == Flow.SUN || flow.current() == Flow.SUBJECT
                || fromSaved && flow.current() == Flow.SHOT)) backToTodoTrip();
        else if (fromSaved && flow.current() == Flow.SHOT) {
            // 5.27 (owner: "updated the shot when I pressed back, which should be an option"): a shot opened from Saved or
            // a trip and changed since (walked, moved, another moment) asks before leaving; nothing is written unasked
            Trip.Line from = originShot();
            if (from != null && !from.todo && savedShot() == null && you != null && subject != null) {
                new android.app.AlertDialog.Builder(this, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                        : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                        .setTitle("Keep the changes?")
                        .setMessage("\"" + from.name + "\" has changed here. Replace it, save this as a new shot, or leave it as it was?")
                        .setPositiveButton("Replace it", (d, w) -> {
                            Trip.Line l = replaceShot(from);
                            if (l != null) say("Replaced " + l.name);
                            leaveShotForSaved();
                        })
                        .setNeutralButton("New shot", (d, w) -> {
                            newShotTrip = from.trip;
                            newShotCity = from.city;
                            setOrigin(null);
                            saveShot(true);
                            newShotTrip = null;
                            newShotCity = null;
                            leaveShotForSaved();
                        })
                        .setNegativeButton("Leave it", (d, w) -> leaveShotForSaved())
                        .show();
                return;
            }
            leaveShotForSaved();
        }
        else {
            if (flow.current() == Flow.DESCRIBE && aiBusy) stopDescribe();   // 6.25: Back stops what it was working out
            flow.back();
            enterStep();
            // 6.38 (Ali, 6.35 and 6.37: three and six Backs from When to Home, the three dots' Home unseen): the third Back
            // in a row within a few seconds, while still inside a path, says where Home is, once
            long now = android.os.SystemClock.uptimeMillis();
            backRun = now - lastBackAt < 4000 ? backRun + 1 : 1;
            lastBackAt = now;
            if (backRun >= 3 && flow.tool != Flow.HOME && flow.step > 0 && !prefs.getBoolean("tip_home_dots", false)) {
                prefs.edit().putBoolean("tip_home_dots", true).apply();
                say(mastOn ? "Going Home? The house at the top goes there at once." : "Going Home? It is also under ⋯ on every step.", "Home", this::goHome);
            }
        }
    }

    private long lastBackAt;
    private int backRun;

    /** Back from Your shot opened in Saved or a trip: back there. */
    private void leaveShotForSaved() {
        fromSaved = false;
        flow.tool = Flow.HOME;
        enterStep();
        showTrip();
    }

    // ---- Home and the steps of each tool ----

    private void showHome() {
        if (editing) stopEditing();                 // 6.23: Home ends the editing mode
        editHeld = null;                           // 6.47: Continue goes on with the change; Save still asks Replace or New
        flow.tool = Flow.HOME;
        putBackShot();                             // 6.40: left before its first point: the shot in hand is back
        removeCompose();
        keptCompose = null;
        if (you == null && asideYou != null) {     // the spot set aside by Where to stand or Build the shot
            you = asideYou;
            asideYou = null;
            saveState();
            refresh();
        }
        if (home == null) {
            home = new HomeScreen(this, p, this);
            home.setInsets(insetTop, insetBottom);
            root.addView(home, new FrameLayout.LayoutParams(-1, -1));
            if (lastStepTool >= 0) pageIn(home, PAGE_TAB);   // 6.30: back from a tool (the first showing has its own entrance)
        }
        home.refresh(flow.moon, continueText());
        hideSnack.run();
        lastStepPos = -1;                          // the next tool started slides nothing in: Home fades off it
        lastStepTool = Flow.HOME;
    }

    private void hideHome() {
        if (home == null) return;
        View gone = home;
        home = null;
        pageOut(gone, PAGE_TAB);                   // 6.30: Home fades off the tool's first step
    }

    /** What the Continue card says, or null when there is nothing to go back to. */
    private String continueText() {
        Flow last = Flow.decode(prefs.getString("flow", null));
        if (last.tool == Flow.HOME || last.tool == Flow.ONE) return null;
        // 6.40 (audit): nothing for a path with no point of its own, nor for a shot that is saved (it is in Saved)
        if (last.tool == Flow.STAND ? you == null : subject == null) return null;
        if (last.current() == Flow.SHOT && savedShot(last.moon) != null) return null;
        String what = subjectName != null && !subjectName.isEmpty() ? subjectName
                : last.tool == Flow.LINE ? "A street" : last.tool == Flow.STAND ? "Where I'll stand" : "A subject";
        return what + " \u00b7 " + last.goOn();
    }


    @Override public void startTool(int tool) {
        editHeld = null;
        if (tool == Flow.ONE) {
            // 6.40: the question clears nothing and writes no route: looking at it and going Back loses nothing
            askBranch = -1;                        // 6.16: its answers start clean
            stopDescribe();                        // 6.25: nothing asked before comes back into Describe it
            aiQuestion = "";
            holdShot();
            flow.start(Flow.ONE);
            enterStep();
            guideOnce(guideOf(tool));
            return;
        }
        // A tool started from Home starts clean: no old pin where a point is to be picked (owner, 3.4). The bar
        // offering the last points went in 3.8 (owner: "so annoying"); Continue keeps everything as it was.
        if (tool == Flow.NOW) {                    // 3.24: Now touches no tool's points
            startNow();
            return;
        }
        clearExtras();                             // 6.3: a tool's own shot has one subject
        setOrigin(null);                           // 4.23: a tool started from Home makes a new shot
        setFromPeople(false);
        setFromTodo(null);
        if (tool == Flow.PLAN) {                   // 4.2: the AI planner, a screen of its own over Home
            prefs.edit().remove("plan_replace").remove("plan_from_shot").apply();   // 4.17: from Home it makes a new trip
            showPlanner();
            return;
        }
        if (tool == Flow.LINE) {
            you = null;
            subjectHeight = 0;                     // 3.24: a street's far end is a point, not a building
        }
        if (tool == Flow.FIND) {
            findChosen = false;
            findFixed = false;                     // the distances follow the lens again for a new subject
            findPick = -1;
            findFit = true;
            saveFind();
        }
        subject = null;
        subjectName = null;
        mapLineId = MAP_LINE;
        setSavedShot(null);
        saveState();
        flow.start(tool);
        tab = 0;
        enterStep();
        guideOnce(guideOf(tool));   // 3.20: its guide, the first time; 5.0: a tip, which also offers the location once
    }

    @Override public void continueTool() {
        Flow last = Flow.decode(prefs.getString("flow", null));
        if (bodyPicked) {                          // Sun / Moon pressed on Home since: the tool goes on with that body
            if (last.current() == Flow.SHOT && last.moon != flow.moon) last.back();
            last.moon = flow.moon;
        } else if (last.moon != flow.moon) {       // 6.39: a moon shot continues as one, whatever Home shows
            prefs.edit().putBoolean("moon", last.moon).apply();
            p.setMoon(last.moon);
        }
        flow = last;
        enterStep();
        if (you != null && subject != null) fit(you, subject);
        else if (subject != null) map.setCenter(subject, Double.NaN);
    }

    /**
     * Sun or moon. The accent follows the body (amber, violet) unless one is fixed in Settings, and the new
     * colours open in a circle from the finger.
     */
    @Override public void setMoon(boolean moon) {
        if (flow.moon == moon) return;
        Runnable change = () -> {
            flow.moon = moon;
            prefs.edit().putBoolean("moon", moon).putBoolean("home_moon", moon).apply();
            bodyPicked = true;
            p.setMoon(moon);
            if (tabs != null) tabs.select(tabs.selected());   // the lit tab takes the new accent
            if (home != null) {
                home.refresh(moon, continueText());
                // 6.17 (owner): no bar with Undo here; the switch itself says which is on
            } else {
                keepRoute();
                updateStepBar();
                refresh();
            }
        };
        // 6.32: Home's switch has played its own change, so the new colours fade in; elsewhere they open from the finger
        if (home != null && home.getVisibility() == View.VISIBLE) Reveal.fade(root, change);
        else Reveal.play(root, touchX, touchY, change);
    }

    /** 6.39: Sun / Moon was pressed by hand since Home was last shown. */
    private boolean bodyPicked;

    /**
     * 6.39 (Ali, 6.38 round 3: "the app can change Sun to Moon on its own"): the body of a shot opened from Saved, a guide
     * or Describe it is that shot's; Home shows the one picked by hand.
     */
    private void homeBody() {
        bodyPicked = false;
        boolean m = prefs.getBoolean("home_moon", flow.moon);
        if (m == flow.moon) return;
        flow.moon = m;
        prefs.edit().putBoolean("moon", m).apply();
        p.setMoon(m);
        if (tabs != null) tabs.select(tabs.selected());
    }

    /** The colours in use (the tests read the accent). */
    Ui.Palette palette() { return p; }

    @Override public void showSaved() { showTrip(); }

    // ---- People (3.37): me, friends, find ----

    @Override public void showPeople() {
        if (people != null) return;
        people = new PeopleScreen(this, p, this);
        people.setInsets(insetTop, insetBottom);
        root.addView(people, new FrameLayout.LayoutParams(-1, -1));
        pageIn(people, PAGE_TAB);
    }

    // ---- the AI planner (4.2) ----

    /** 4.17 (owner: "the ability to re-plan"): the AI planner on a trip's city and days; saving replaces its shots. */
    /**
     * 4.27: a landmark the planner kept in a trip with no spot: Find the spot on it (How you want it first), the trip's
     * entry remembered as where the shot comes from, so Save puts the shot in its place, on its day in the plan.
     */
    @Override public void planShot() {
        closeTrip();
        startTool(Flow.ONE);
        updateTabs();
    }

    @Override public void planTodo(Trip.Line l) {
        if (trip != null) closeTrip();
        subject = new GeoPoint(l.subLat, l.subLon);
        subjectName = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name;
        subjectHeight = l.height;
        subjectKind = l.kind;
        flow.moon = l.moon;
        prefs.edit().putBoolean("moon", l.moon).apply();
        p.setMoon(l.moon);
        findBehind = l.mode == 1 ? 1 : 0;
        // 4.27.1: How you want it opens as the planner asked for it (the side of the day, where it sits, the heights)
        Planner.Idea idea = Planner.kept(prefs.getString("plan_idea_" + l.id, null));
        if (idea != null) {
            findBehind = idea.behindYou ? 1 : 0;
            if (idea.sits >= Spots.HORIZON && idea.sits <= Spots.ON_TOP) findSits = idea.sits;
            findLight = idea.light;
            findLo = (float) Math.max(0, Math.min(idea.lo, idea.hi));
            findHi = (float) Math.min(40, Math.max(idea.lo, idea.hi));
            findFixed = false;
        }
        findChosen = idea != null;                 // set as the planner asked: its picture ringed, Next at hand
        findLightHand = idea != null && idea.light != Spots.ANY;
        saveFind();
        setSavedShot(null);
        setOrigin(l.id);
        setFromTodo(l.trip);
        flow.start(Flow.FIND);
        flow.go(Flow.SUN);
        findFit = true;
        saveState();
        enterStep();
        say("Planning " + subjectName + " by hand: the shot you save goes into its trip.");
    }

    @Override public void replan(Trip.TripDef t, String city) {
        prefs.edit().remove("plan_from_shot").apply();
        prefs.edit().putString("plan_replace", t.id).putString("trip_pick", t.id).putLong("plan_first", t.start).putInt("plan_days", t.days)
                .putString("plan_city", city == null || city.isEmpty() ? prefs.getString("plan_city", "") : city)
                .putBoolean("plan_from_shots", trip != null && prefs.getInt("saved_tab3", 0) == 0).apply();
        if (trip != null) closeTrip();
        showPlanner();
    }

    private void showPlanner() {
        if (planner != null) return;
        planner = new PlannerScreen(this, p, this);
        planner.setInsets(insetTop, insetBottom);
        root.addView(planner, new FrameLayout.LayoutParams(-1, -1));
        pageIn(planner, PAGE_PUSH);
        guideOnce(Tutorial.Kind.TRIP);   // 6.8: its guide, the first time (a card over it: the bar is under the page)
    }

    @Override public void closePlanner() {
        if (planner == null) return;
        View gone = planner;
        planner = null;
        pageOut(gone, PAGE_PUSH);
        String shotId = prefs.getString("plan_from_shot", null);
        if (shotId != null) {
            prefs.edit().remove("plan_from_shot").remove("plan_replace").apply();
            for (Trip.Line l : Trip.loadLines(this)) if (l.id.equals(shotId)) {
                if (trip != null) closeTrip();
                openShot(l);
                return;
            }
        }
        // 4.20 (owner: "when I press back it takes me to home"): opened from a trip's Change the plan, it goes back there
        if (prefs.getString("plan_replace", null) != null) {
            boolean shots = prefs.getBoolean("plan_from_shots", false);   // 6.41: a shot edited from Shots goes back to Shots
            prefs.edit().remove("plan_replace").remove("plan_from_shots").putInt("saved_tab3", shots ? 0 : 1).putBoolean("trip_reading", !shots).apply();
            if (trip != null) closeTrip();
            showTrip();
        }
    }

    private Runnable pendingNotify;

    @Override public void askNotify(Runnable allowed) {
        if (Notes.may(this)) {
            allowed.run();
            return;
        }
        pendingNotify = allowed;
        why("Reminders are notifications: allow them to be told 30 minutes before.");
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
    }

    @Override public void plannerSaved(int shots, int reminded) {
        closePlanner();
        if (trip != null) closeTrip();
        showTrip();
        // 5.22 (review: three lines cut over the book): the trip is on screen already; the bar says only what is new
        String saved = shots == 1 ? "Trip saved." : "Trip saved: " + shots + " shots.";
        if (reminded == 0) {
            say(saved);
            return;
        }
        // 6.42: only a trip whose box was ticked has reminders, so there is nothing left to ask here
        say(saved + " Reminders set.");
    }

    @Override public void openShot(String code, String guide) {
        Trip.Line l = ShotLink.decode(code);
        if (l == null) {
            say("That guide's shot could not be opened.");
            return;
        }
        // 5.4.2 (owner: "u are asking to save a shot before I see"): a guide's shot opens at once, as a shot of Saved does;
        // Save on Your shot keeps it. It is nobody's saved shot yet, so a Save makes a new one and asks nothing.
        // 5.12 (owner: "Back from a shot opened from friends gets me home, or to the steps … take me back to where I came
        // from; the same lesson again"): People is set aside as it is (its guide or person page open), not closed.
        PeopleScreen keep = people;
        if (people != null) {
            root.removeView(people);
            people = null;
        }
        // 6.40 (a blind run: your own guide's shot opened as a stranger's, and Save made a second one): a shot you have in
        // Saved is that one: saved, published, its photos with it
        String of = guide == null ? null : Social.entryOf(this, guide);
        Trip.Line mine = sameSaved(l);
        if (mine == null && of != null) for (Trip.Line x : Trip.loadLines(this)) if (x.id.equals(of)) mine = x;
        openShot(mine != null ? mine : l);
        if (mine == null) {
            setSavedShot(null);
            setOrigin(null);
        }
        fromSaved = false;
        setFromPeople(true);
        peopleAside = keep;
        updateStepBar();
        if (mine != null) buildSheet();
        else say("Save puts it in your shots.");
    }

    private boolean fromPeople;        // 5.12: the shot open came from People; Back and Close go back there
    private PeopleScreen peopleAside;  // the page it came from, as it was

    private void setFromPeople(boolean on) {
        fromPeople = on;
        if (!on) peopleAside = null;
        prefs.edit().putBoolean("from_people", on).apply();
    }

    /** Back (or Close) from a shot opened in People: the page it was opened from, as it was. */
    private void backToPeople() {
        PeopleScreen keep = peopleAside;
        setFromPeople(false);
        flow.tool = Flow.HOME;
        enterStep();
        if (keep != null) {
            people = keep;
            people.setInsets(insetTop, insetBottom);
            root.addView(people, new FrameLayout.LayoutParams(-1, -1));
        } else showPeople();                 // after a restart: the People tab as it opens
        updateTabs();
    }

    /**
     * 6.31 (critique S-4): someone's guide as your own trip. Each shot still to come keeps its day; one already past moves
     * to its next day in the coming year that gives the same picture (Reschedule: a street keeps where you stand, a subject
     * moves you round it at the same distance and height). A new trip is made over their days (at most 14 from the first),
     * named after the guide, and opened. Shots that never come back within a year are left out, said.
     */
    @Override public void saveGuide(org.json.JSONObject g) {
        java.util.List<Trip.Line> shots = FeedMedia.shots(g);
        if (shots.isEmpty()) {
            say("This guide holds no shot to save.");
            return;
        }
        say("Finding each shot's next day…");
        String title = Trip.shownName(g.optString("title")).trim();
        String city = g.optString("city");
        new Thread(() -> {
            long now = System.currentTimeMillis(), soon = now + 10 * 60000L;
            java.util.List<Trip.Line> kept = new java.util.ArrayList<>();
            int lost = 0;
            for (Trip.Line l : shots) {
                if (l.timeMs > soon) {
                    kept.add(l);
                    continue;
                }
                Trip.Line moved = null;
                if (l.timeMs > 0) {
                    try {
                        for (Reschedule.Option o : Reschedule.options(l, now, 365, 0, 0)) {
                            if (o.timeMs > soon) {
                                moved = Reschedule.moved(l, o);
                                break;
                            }
                        }
                    } catch (RuntimeException e) {
                        CrashLog.caught(this, "saveGuide", e);
                    }
                }
                if (moved == null) lost++;
                else kept.add(moved);
            }
            kept.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
            final int left = lost;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (kept.isEmpty()) {
                    say("No shot of this guide comes back within a year.");
                    return;
                }
                long first = kept.get(0).timeMs, last = kept.get(kept.size() - 1).timeMs;
                java.util.TimeZone tz = Zones.of(this, kept.get(0).subLat, kept.get(0).subLon);
                int span = (int) Math.max(1, Math.min(Trip.MAX_DAYS, (Trip.midnight(last).getTimeInMillis()
                        - Trip.midnight(first).getTimeInMillis()) / 86_400_000L + 1));
                String name = (title.isEmpty() ? (city.isEmpty() ? "Saved guide" : city) : title);
                Trip.TripDef t = Trip.addTrip(this, name, first, span);
                for (Trip.Line l : kept) {
                    l.trip = t.id;
                    if (l.city == null || l.city.isEmpty()) l.city = city;
                    if (l.tool == Flow.HOME) l.tool = Flow.FIND;
                    GuideSaves.made(this, Trip.addShot(this, l).id, g.optString("id"));   // 6.40: its photo may go under the guide
                }
                String words = (kept.size() == 1 ? "Saved to a new trip, " : "Saved " + kept.size() + " shots to a new trip, ")
                        + Fmt.days(this, first, last, tz) + "."
                        + (left == 0 ? "" : left == 1 ? " One shot never comes back within a year." : " " + left + " shots never come back within a year.");
                say(words, "Open", () -> {
                    onTab(TabBar.PLAN);          // 6.43: its book, as a notification's trip (the Saved tab closed it onto the shelf)
                    prefs.edit().putInt("saved_tab3", 1).putBoolean("trip_reading", true).putString("trip_pick", t.id).apply();
                    showTrip();
                    updateTabs();
                });
                if (trip != null) trip.reload();
            });
        }).start();
    }

    /**
     * 6.40: People's "Be the first near you": Where to stand for a landmark, the sunset just over its top; People waits as it
     * is, and Back comes to it.
     */
    @Override public void planPlace(Places.Place pl) {
        PeopleScreen keep = people;
        if (people != null) {
            root.removeView(people);
            people = null;
        }
        subject = new GeoPoint(pl.lat, pl.lon);
        subjectName = pl.name;
        subjectKind = pl.kind;
        subjectHeight = pl.height > 0 ? pl.height : FrameMath.KIND_HEIGHTS[pl.kind];
        heightFrom = pl.height > 0 ? H_MAP : H_KIND;
        flow.moon = false;
        prefs.edit().putBoolean("moon", false).apply();
        p.setMoon(false);
        freshChoices();                                   // 6.40: nothing of the last shot's (its lens, its days)
        findLight = 1;                                    // the sunset
        findLo = 2;
        findHi = 10;
        findChosen = true;
        saveFind();
        setSavedShot(null);
        setOrigin(null);
        setFromTodo(null);
        flow.start(Flow.FIND);
        flow.go(Flow.SPOTS);
        findFit = true;
        setFromPeople(true);
        peopleAside = keep;
        saveState();
        enterStep();
    }

    /** 6.30: the dot on the People tab (something new in its activity). */
    @Override public void peopleDot(boolean on) {
        if (tabs != null) tabs.setDot(TabBar.PEOPLE, on);
    }

    /** 6.30: asks the server whether something new happened to you (likes, follows, asks, comments): the People tab's dot. */
    private void checkActivity() {
        if (!Social.signedIn(this)) {
            peopleDot(false);
            return;
        }
        Social.activity(this, (error, json, cached) -> {
            if (error == null && !cached && json instanceof org.json.JSONObject)
                peopleDot(((org.json.JSONObject) json).optInt("unread") > 0);
        });
    }

    @Override public void closePeople() {
        if (people == null) return;
        View gone = people;
        people = null;
        pageOut(gone, PAGE_TAB);
    }

    @Override public void showHelp() { showTutorial(); }

    /** The guide of the tool open (3.20): from the three dots, or Build the shot's Help. */
    @Override public void showToolGuide() {
        showTutorial(guideOf(flow.tool));
    }

    private static Tutorial.Kind guideOf(int tool) {
        // 6.8: the Shot planner's question, Describe it and Where I'll stand have guides of their own (they opened Line
        // up a street's from the three dots)
        switch (tool) {
            case Flow.BUILD: return Tutorial.Kind.BUILD;
            case Flow.FIND: return Tutorial.Kind.FIND;
            case Flow.NOW: return Tutorial.Kind.NOW;
            case Flow.ONE: return Tutorial.Kind.ONE;
            case Flow.AI: return Tutorial.Kind.DESCRIBE;
            case Flow.STAND: return Tutorial.Kind.STAND;
            case Flow.PLAN: return Tutorial.Kind.TRIP;
            default: return Tutorial.Kind.LINE;
        }
    }

    /** Which mode? (3.24.2): from Home's link and Settings. */
    @Override public void showChooser() { showTutorial(Tutorial.Kind.CHOOSE); }

    /** 6.12: Home's Take the tour, beside How it works; it glows until it is first pressed. */
    @Override public void showTours() {
        if (!prefs.getBoolean("tour_seen", false)) prefs.edit().putBoolean("tour_seen", true).apply();
        chooseTour();
    }

    @Override public boolean toursNew() { return !prefs.getBoolean("tour_seen", false) && !prefs.getBoolean("tour_done", false); }

    /** The viewfinder's guide (3.20): its Help key. */
    @Override public void showFrameGuide() { showTutorial(Tutorial.Kind.FRAME); }

    /** Does this step have what it needs? (The points it works on.) */
    private boolean ready(int step) {
        switch (step) {
            case Flow.YOU: return flow.tool != Flow.LINE || subject != null;   // 3.8: the subject comes first
            case Flow.WHEN: case Flow.SHOT: return you != null && subject != null;
            case Flow.COMPOSE: case Flow.SUN: return subject != null;
            case Flow.SPOTS: return subject != null && !findTooHigh();   // B-02: no spots for a picture that cannot be
            case Flow.FOUND: return aiFound != null;                       // 6.3: the days, once worked out
            case Flow.LOOK: return you != null;                            // 6.32
            default: return true;
        }
    }

    /** Shows the step the flow is on: the step bar, the sheet, and the full-screen view a step needs. */
    /** 6.0: the subject's height set aside while It's a street's branch is open (-1: none). */
    private double branchHeight = -1;

    private boolean sunFull;   // 6.33: How you want it opened the sheet full; the next step starts at half

    private void enterStep() {
        endTapAsk();
        if (branchHeight >= 0 && flow.tool != Flow.LINE) {   // back from the street: the subject's height again
            if (flow.tool == Flow.FIND) subjectHeight = branchHeight;
            branchHeight = -1;
        }
        if (flow.tool == Flow.HOME) {
            homeBody();
            showHome();
            return;
        }
        while (flow.step > 0 && !ready(flow.current())) flow.step--;
        if (flow.current() != Flow.SHOT) fromSaved = false;
        // Build the shot and Find the spot exist to find where you stand: You is placed by their last step.
        if ((flow.tool == Flow.BUILD || flow.tool == Flow.FIND) && flow.current() != Flow.SHOT && you != null) {
            if (asideYou == null) asideYou = you;   // back on Home it comes back: starting a tool clears nothing
            you = null;
            mapLineId = MAP_LINE;
            saveState();
        }
        keepRoute();
        dayPicked = false;                         // 6.40: the Day chart opens on the line-up again
        hideHome();
        if (flow.current() == Flow.COMPOSE) showCompose();
        else removeCompose();
        updateStepBar();
        // 6.33 (owner, How you want it at its small height: "this screen should start with the card pulled up"): it is
        // a page of choices; the pie on the map is the next step's
        if (flow.current() == Flow.SPOTS && spotNote != null) {
            String note = spotNote;
            spotNote = null;
            root.post(() -> { if (flow.current() == Flow.SPOTS) say(note); });
        } else if (flow.current() != Flow.SUN) spotNote = null;
        if (flow.current() == Flow.SUN) {
            sheet.setStop(Sheet.FULL, false);
            sunFull = true;
        } else if (sunFull) {                 // the step after (Where to stand, its map of dots) at its usual height
            sunFull = false;
            if (sheet.stop() == Sheet.FULL) sheet.setStop(Sheet.HALF, false);
        }
        refresh();
        slideSheet();
        if (flow.current() == Flow.SHOT) root.post(() -> { if (frame == null && flow.current() == Flow.SHOT) guideOnce(Tutorial.Kind.SHOT); });
    }

    private void updateStepBar() {
        if (flow.tool == Flow.HOME) return;
        flow.placed = streetPlaced();
        // 4.25 (audit: a shot opened from Saved or a trip said "4 of 4 · Your shot"): the count belongs to a tool's run
        if (flow.current() != Flow.SHOT) sentShot = fromPhoto = false;
        String bar = sentShot ? "A shot sent to you" : fromPhoto ? "From your photo" : flow.bar();                     // 6.40: Your shot has no count, however it was opened
        int dot = bar.indexOf(" · ");
        if (mastOn) {      // 6.28: the masthead names the step as Home names the app, the count small before it
            // 6.30 (owner: "2 of 2 Where you…" was cut): the count on its own small line over the name, and the name
            // made smaller until it fits on one line (never under 16 sp); the Sun / Moon key keeps its icon only
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            if (dot > 0) {
                sb.append(bar.substring(0, dot)).append("\n");
                sb.setSpan(new android.text.style.AbsoluteSizeSpan(12, true), 0, dot + 1, 0);
                sb.setSpan(new android.text.style.ForegroundColorSpan(p.muted), 0, dot + 1, 0);
                sb.setSpan(new Ui.FontSpan(Ui.font(this, 500)), 0, dot + 1, 0);
            }
            String name = dot > 0 ? bar.substring(dot + 3) : bar;
            sb.append(name);
            stepText.setMaxLines(dot > 0 ? 2 : 1);
            stepText.setLineSpacing(0, 0.92f);
            stepText.setText(sb);
            stepText.setTextSize(20);
            fitStepName(name);
        } else {
            stepText.setMaxLines(1);
            stepText.setLineSpacing(0, 1f);
            stepText.setText(bar);
            stepText.setTextSize(15);
        }
        bodyText.setVisibility(mastOn ? View.GONE : View.VISIBLE);
        // 6.40 (audit: "the key turned Moon by itself", and on Your shot it threw you back a step): the key shows only
        // where the body changes the answer; Home's switch chooses it before that
        ((View) bodyText.getParent()).setVisibility(flow.asksBody() ? View.VISIBLE : View.GONE);
        // 6.30 (review P1-2: Now is a tab, and the other tabs have no Back): Now's bar names it alone; the phone's Back
        // and the tabs go Home as before
        boolean tab = flow.tool == Flow.NOW;
        stepBack.setVisibility(tab ? View.GONE : View.VISIBLE);
        boolean house = mastOn && !tab;              // 6.39: on the disc; Now has the tabs
        homeKey.setVisibility(house ? View.VISIBLE : View.GONE);
        int end = house || !mastOn ? 0 : mastEnd;
        if (stepRow.getPaddingEnd() != end) stepRow.setPaddingRelative(0, 0, end, 0);
        stepText.setPaddingRelative(tab ? Ui.dp(this, 16) : 0, 0, 0, 0);
        if (topBar != null) topBar.invalidate();
        stepText.setContentDescription("Step " + bar);
        boolean both = flow.tool == Flow.NOW && nowBoth;
        bodyText.setText(both ? "Both" : flow.moon ? "Moon" : "Sun");
        bodyIcon.setImageDrawable(Ui.icon(this, both ? Ui.Icon.BOTH : flow.moon ? Ui.Icon.MOON : Ui.Icon.SUN, p.accent));
        ((View) bodyText.getParent()).setContentDescription((flow.tool == Flow.NOW ? "Sun, moon or both: " : "Sun or moon: ")
                + (both ? "Both" : flow.moon ? "Moon" : "Sun"));
        showSearchRow();
    }

    /** 6.39: the bar's Search a place, on the steps that ask for a point; not while the sheet's own key says it. */
    private void showSearchRow() {
        int st = flow.current(), v = st == Flow.YOU || st == Flow.SUBJECT && subject != null ? View.VISIBLE : View.GONE;
        if (searchRow.getVisibility() == v) return;
        searchRow.setVisibility(v);
        ((View) searchRow.getParent()).requestLayout();
    }

    /** 6.30: the masthead's step name made smaller (to 16 sp) until it fits the room it has. */
    private void fitStepName(String name) {
        stepText.post(() -> {
            if (!mastOn) return;
            int room = stepText.getWidth() - stepText.getPaddingLeft() - stepText.getPaddingRight();
            if (room <= 0) return;
            android.text.TextPaint tp = new android.text.TextPaint(stepText.getPaint());
            float sp = 20;
            float dens = getResources().getDisplayMetrics().scaledDensity;
            while (sp > 16) {
                tp.setTextSize(sp * dens);
                if (tp.measureText(name) <= room) break;
                sp -= 1;
            }
            if (Math.abs(stepText.getTextSize() - sp * dens) > 0.5f) stepText.setTextSize(sp);
        });
    }

    private void nextStep() {
        if (flow.current() == Flow.SUBJECT && streetPlaced()) {   // 6.40: both its ends are known
            flow.go(Flow.WHEN);
            enterStep();
            return;
        }
        if (flow.tool == Flow.STAND) {             // 6.1: the view opens from the spot; 6.32: after what to look at
            if (you == null) say("Put where you will stand on the map first.");
            else if (flow.current() == Flow.YOU) {
                flow.next();
                enterStep();
            } else showStandFrame();
            return;
        }
        if (!ready(flow.steps(flow.tool).length > flow.step + 1 ? Flow.steps(flow.tool)[flow.step + 1] : -1)) {
            // 3.22 (Ali): a Next that cannot go on says why, never nothing
            say(subject == null ? (flow.tool == Flow.LINE ? "Put the far end of the street on the map first." : "Put your subject on the map first.")
                    : "Put your spot on the map first.");
            return;
        }
        flow.next();
        enterStep();
    }

    /** Your shot at this moment: the last step of every tool. */
    // The framing of Your shot (3.3): set in Build the shot, or kept with a saved shot; centred otherwise.
    private double shotPan = 0, shotPitch = Double.NaN;

    private void setShotFraming(double pan, double pitch) {
        shotPan = pan;
        shotPitch = pitch;
        prefs.edit().putString("shot_pan", Double.toString(pan))
                .putString("shot_pitch", Double.isNaN(pitch) ? "" : Double.toString(pitch)).apply();
    }

    private void goShot(long ms) { goShot(ms, flow.tool == Flow.BUILD || flow.tool == Flow.AI); }

    /** A moment picked on When opens straight in the viewfinder (owner, 3.8); Back from it shows Your shot. */
    private void openMoment(long ms) {
        goShot(ms);
        showFrame(ms);
    }

    private void goShot(long ms, boolean keepFraming) {
        if (!keepFraming) setShotFraming(0, Double.NaN);   // the other tools give a centred picture
        asideYou = null;                           // You has a new spot now
        if (ms != shotMs) setSavedShot(null);
        shotMs = ms;
        cursorMs = ms;
        prefs.edit().putLong("shot_ms", ms).apply();
        sheet.setStop(Sheet.HALF, false);          // Your shot opens with the map in sight (3.9)
        if (editHeld != null) {                    // 6.47: the change is taken: Back asks Replace, New shot or Leave it
            fromSaved = Boolean.TRUE.equals(editHeld.get("~saved"));
            editHeld = null;
            flow.edit = false;
            editTaken = shotKey();
        }
        flow.go(Flow.SHOT);
        enterStep();
    }

    /** Your shot: the moment in large words, where you stand, and what you can do next. */
    // ---- the shot as a small picture (3.3): what the settings mean, and what the moment looks like ----

    private FrameView stillPicture(String description) {
        FrameView v = new FrameView(this);
        v.setStill(true);
        v.setContentDescription(description);
        v.setBackground(Ui.shape(this, 0xFF0B1220, 0, 14, false));
        v.setClipToOutline(true);                  // rounded like the sheet's other surfaces
        return v;
    }

    /** Your shot: the real sun and moon at the moment, from where you stand, framed as in Build the shot. */
    private FrameView shotPicture(long ms) {
        FrameView v = stillPicture("Your shot as a picture");
        v.setClickable(true);
        v.setOnClickListener(x -> showFrame(ms));
        double yLat = you.getLatitude(), yLon = you.getLongitude(), sLat = subject.getLatitude(), sLon = subject.getLongitude();
        double[] s = Astro.sun(ms, yLat, yLon), m = Astro.moon(ms, yLat, yLon);
        double az = Astro.bearing(yLat, yLon, sLat, sLon), dist = Astro.distance(yLat, yLon, sLat, sLon);
        double rise = subjectRise(yLat, yLon), height = shotHeight();   // 6.26.1: a line of sight draws none
        v.setLens(focal, portrait);
        v.setSubject(az, dist, height, subjectKind, lineBearing(), mode == 1, rise);
        v.setBodies(s[0], s[1], m[0], m[1], Astro.moonLit(ms), Astro.moonWaxing(ms));
        if (Buildings.on(this)) v.setBuildings(Buildings.get(this, yLat, yLon, lineBearing()), yLat, yLon, sLat, sLon);
        double body = mode == 1 ? -1 : flow.moon ? m[1] : s[1];
        double pitch = !Double.isNaN(shotPitch) ? shotPitch : FrameMath.aimPitch(FrameMath.fovV(focal, portrait),
                Math.max(body, FrameMath.topAngle(height, dist, rise)));
        v.setAim(az + shotPan, pitch, false);
        if (shotExtras != null) {                // 6.4 (the rest of 6.3): the other subject in the picture too
            java.util.List<double[]> pts = new java.util.ArrayList<>();
            java.util.List<String> names = new java.util.ArrayList<>();
            readExtras(shotExtras, pts, names);
            double[][] ex = new double[pts.size()][];
            for (int i = 0; i < ex.length; i++) {
                double[] e = pts.get(i);
                ex[i] = new double[]{Astro.bearing(yLat, yLon, e[0], e[1]), Math.max(1, Astro.distance(yLat, yLon, e[0], e[1])),
                        e[2], e[3], Heights.rise(this, yLat, yLon, e[0], e[1])};
            }
            v.setExtras(ex, names.toArray(new String[0]), shotHide);
        }
        if (shotBoth) v.setShowing(-1);
        return v;
    }

    private void renderShot() {
        // 4.0 (owner, 2026-11-27: the area under the picture was "messy"): split by intent. The head is the answer and
        // its two ways on; the picture is the shot, with the distance and the light written on it; one row of named
        // keys does the rest to the shot (Remind me, Directions, Share, which also publishes); the photos are a
        // strip of their own.
        sheet.setPullable(true);
        sheet.setHalfShare(0.5f);
        sheet.setMoreWords("Pull up for the picture and your photos");
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout under = sheet.body;
        boolean moon = flow.moon;
        long ms = shotMs > 0 ? shotMs : System.currentTimeMillis();
        double[] pos = moon ? Astro.moon(ms, you.getLatitude(), you.getLongitude()) : Astro.sun(ms, you.getLatitude(), you.getLongitude());
        double lit = moon ? Astro.moonLit(ms) : 1;
        Astro.Hit h = new Astro.Hit(ms, pos[1], lit);
        // 4.15 (Ali on the phone wanted a sunset and saved a sunrise without noticing): the side of the day is said first,
        // by the height as everywhere (3.25, B-11): Sunset / Sunrise when low, else going down / up
        double[] later = moon ? Astro.moon(ms + 600_000L, you.getLatitude(), you.getLongitude())
                : Astro.sun(ms + 600_000L, you.getLatitude(), you.getLongitude());
        boolean rising = later[1] > pos[1];
        double m0 = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        String wd = Fmt.weekday(this, ms, tz);    // the time is the answer: never cut for a long weekday (Ali, 3.3)
        // 6.40 (audit: "Distance" at the end of the line lost its number): where to stand on the first line, the side of the
        // day on the second; a subject with no name is not said
        String at = mode == 0 && subjectName == null && shotWhere(ms, moon).equals(where()) ? "" : shotWhere(ms, moon);
        String side = Fmt.sideLine(moon, rising, pos[1], at);
        if (at.isEmpty() && !Fmt.low(pos[1])) side = "";      // 6.43: "Sun" alone says nothing the first line did not
        String line2 = wd.isEmpty() || side.isEmpty() ? wd + side : wd + " · " + side;
        String sub = Fmt.standLine(moon, pos[1], lit, m0) + (line2.isEmpty() ? "" : "\n" + line2);
        double back = Astro.bearing(subject.getLatitude(), subject.getLongitude(), you.getLatitude(), you.getLongitude());
        double m = Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
        String ground = groundWords(you.getLatitude(), you.getLongitude());
        if (p.readoutLike()) {
            // Readout (3.7): the moment in large figures on the graphite panel, three numbers under it.
            LinearLayout r = Ui.readout(this, p);
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            String label = (wd.isEmpty() ? "" : wd + " · ") + (moon ? "Moon " : "Sun ") + shotWhere(ms, moon);
            top.addView(Ui.readoutLabel(this, p, label), new LinearLayout.LayoutParams(0, -2, 1f));
            Ui.IconButton more = moreKey();
            more.tint(p.readoutText);
            top.addView(more, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));   // 5.1.6: a finger's 48 dp
            r.addView(top);
            r.addView(Ui.readoutBig(this, p, Fmt.whenShort(this, ms, tz), 30));
            String until = Fmt.until(ms, System.currentTimeMillis());
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.topMargin = Ui.dp(this, 12);
            r.addView(Ui.cells(this, p, new String[][]{
                    {Fmt.distance(m), "distance, " + Astro.compass(back)},
                    {up(h), moon ? Math.round(lit * 100) + "% lit" : Light.name(Light.of(h.alt))},
                    {until.isEmpty() ? Math.round(focal) + " mm" : until.replace("in ", ""), until.isEmpty() ? "lens" : "from now"}}), cl);
            sheet.head.addView(r);
        } else {
            sheet.head.addView(headRow(badge(moon, Fmt.low(h.alt), lit, ms), Fmt.whenShort(this, ms, tz),
                    sub, moreKey()));
        }
        // 6.40: a shot that is over asks how it came out: its photo is what is wanted now (the picture opens the viewfinder)
        Trip.Line saved = savedShot();
        boolean asks = AfterShoot.asks(this, saved, System.currentTimeMillis());
        // 6.53: a shot that is over (a photo read back, an old one) is wanted again: its next days; the picture opens the viewfinder
        boolean again = !asks && over(ms);
        TextView open = Ui.button(this, p, asks ? "Add your photo" : again ? "Another day" : "Open the viewfinder", true);
        open.setContentDescription(asks ? "Add the photo you took" : again ? "Another day: when this picture can be taken again"
                : "Viewfinder: see the shot as the camera will");
        open.setOnClickListener(v -> {
            if (again) anotherDay();
            else if (asks) {
                publishAfterPhoto = true;
                pickPhoto();
            } else showFrame(ms);
        });
        // 6.40 (audit: Close said nothing of whether the shot is kept, and Save was one of four grey rings): one key that is
        // Save until the shot is kept, then Done, the closure the owner asked for in 3.9; the house and Back leave it unsaved
        TextView end = Ui.button(this, p, saved != null ? "Done" : "Save", false);
        end.setContentDescription(saved != null ? "Done: saved as " + saved.name : "Save this shot");
        end.setOnClickListener(v -> {
            if (savedShot() != null) closeTool();
            else saveShot(true);
        });
        LinearLayout ends = new LinearLayout(this);
        ends.setGravity(Gravity.CENTER_VERTICAL);
        ends.addView(open, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-2, -2);
        xl.setMarginStart(Ui.dp(this, 8));
        ends.addView(end, xl);
        if (asks) {
            LinearLayout q = new LinearLayout(this);
            q.setGravity(Gravity.CENTER_VERTICAL);
            q.addView(Ui.text(this, "How did it come out?", 16, 700, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView no = Ui.text(this, "It didn't work out", 15, 600, p.muted);
            no.setGravity(Gravity.CENTER);
            no.setMinHeight(Ui.dp(this, 48));
            no.setClickable(true);
            Ui.pressable(no);
            Ui.asButton(no);
            no.setContentDescription("It didn't work out: stop asking about this shot");
            no.setOnClickListener(v -> {
                AfterShoot.done(this, saved.id);
                buildSheet();
                say("Not asked again. The shot stays in Saved.");
            });
            q.addView(no);
            sheet.head.addView(q, top(6));
        }
        sheet.head.addView(ends, top(asks ? 4 : 12));

        // Everything done to the shot, one row of named keys (one shape, one meaning: a round key, its name under it).
        boolean reminds = saved != null && Reminders.has(this, Reminders.key(saved.id, moon, ms));
        boolean flying = (flow.tool == Flow.BUILD || flow.tool == Flow.FIND) && drone;
        LinearLayout keys = new LinearLayout(this);
        boolean future = ms > System.currentTimeMillis();
        LinearLayout remind = Ui.namedKey(this, p, reminds ? Ui.Icon.BELL_ON : Ui.Icon.BELL,
                reminds ? "Reminder set" : "Remind me", reminds);
        remind.setContentDescription(reminds ? "Reminder set. Tap to take it off" : "Remind me 30 minutes before");
        remind.setEnabled(future);
        remind.setAlpha(future ? 1f : 0.45f);
        remind.setOnClickListener(v -> remind(ms, this::buildSheet));
        LinearLayout go = Ui.namedKey(this, p, Ui.Icon.DIRECTIONS, "Directions", false);
        go.setContentDescription((flying ? "Directions to where you fly from" : "Directions to your spot"));
        go.setOnClickListener(v -> directions());
        boolean up = saved != null && (Social.published(this, saved.id) || Social.status(this, saved.id) != null);
        LinearLayout share = Ui.namedKey(this, p, Ui.Icon.SHARE, "Share", up);
        share.setContentDescription("Share: a link, a file, a picture, or publish online");
        share.setOnClickListener(v -> shareShot());
        // 6.47 (owner: "go back and edit all options, including building the shot"): every step again, set as this shot is
        LinearLayout edit = Ui.namedKey(this, p, Ui.Icon.EDIT, "Edit", false);
        edit.setContentDescription("Edit: change how you want it, compose it, the time, the spot or the subject");
        edit.setOnClickListener(v -> editThis());
        for (View k : new View[]{edit, remind, go, share}) keys.addView(k, new LinearLayout.LayoutParams(0, -2, 1f));
        // 4.15 (Ali on the phone found Save only through the three dots): the keys come first, right under the head, so
        // they show at half height; the picture follows
        under.addView(keys, top(4));
        // The picture is the shot: taller, the distance and the light written on it (they were two rows under it).
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 176));
        pl.topMargin = Ui.dp(this, 16);
        under.addView(shotPictureBlock(ms, h, moon, lit, m, back), pl);
        if (!ground.isEmpty()) under.addView(note(Ui.Icon.HILL, ground.substring(0, 1).toUpperCase(Locale.ROOT)
                + ground.substring(1) + ".").size(13, 400), top(8));
        String cover = coverWords();
        if (!cover.isEmpty()) under.addView(note(Ui.Icon.WARNING, cover).color(p.bad).size(13, 600), top(8));
        if (!zoneSame()) under.addView(note(Ui.Icon.CLOCK, zoneNote()).size(13, 400), top(6));


        // Publishing is said only while there is something to say (it waits for a network, or it is up).
        String state = saved == null ? null : Social.status(this, saved.id);
        if (state != null) under.addView(note(Ui.Icon.GLOBE, state).size(13, 400), top(10));
        addAskClaude(under, saved);
        addPhotoStrip(under);
    }

    /** The shot's day is over. */
    private static boolean over(long ms) { return ms < System.currentTimeMillis() - 12 * 3_600_000L; }

    /**
     * 6.53: the shot again: the days the very same picture comes back from the same spot, or any day with the picture kept
     * and where you stand turned round the subject ({@link Reschedule}).
     */
    private void anotherDay() {
        Trip.Line l = mapLine();
        if (l == null || shotMs <= 0) return;
        l.timeMs = shotMs;
        l.moon = flow.moon;
        l.tool = flow.tool == Flow.BUILD || flow.tool == Flow.FIND ? flow.tool : Flow.LINE;
        String key = shotKey();
        final long from = Fmt.midnight(System.currentTimeMillis(), tz);
        say("Looking for other days…");
        new Thread(() -> {
            long now = System.currentTimeMillis();
            java.util.List<Reschedule.Option> same = Reschedule.spotMoves(l) ? Reschedule.sameSpot(l, from, 366) : new java.util.ArrayList<>();
            java.util.List<Reschedule.Option> any = Reschedule.options(l, from, 60, 0, 0);
            same.removeIf(o -> o.timeMs < now);
            any.removeIf(o -> o.timeMs < now);
            runOnUiThread(() -> {
                if (isFinishing() || flow.current() != Flow.SHOT || !key.equals(shotKey())) return;
                hideSnack.run();
                if (same.isEmpty() && any.isEmpty()) {
                    say("No other day in the coming weeks gives this picture.");
                    return;
                }
                if (!Reschedule.spotMoves(l) || same.isEmpty()) {
                    pickDay(any, Reschedule.spotMoves(l) ? "Another day, from another spot" : "Another day");
                    return;
                }
                if (any.isEmpty()) {
                    pickDay(same, "From the same spot");
                    return;
                }
                PickSheet.open(this, p, "Another day", new String[]{"From the same spot", "From another spot"},
                        new String[]{Fmt.whenShort(this, same.get(0).timeMs, tz) + (same.size() > 1 ? ", and " + (same.size() - 1) + " more in the year" : ""),
                                Fmt.whenShort(this, any.get(0).timeMs, tz) + ", and most days after. You see another side"},
                        null, new Ui.Icon[]{Ui.Icon.LOCATE, Ui.Icon.TOOL_FIND}, null, -1, i -> pickDay(i == 0 ? same : any,
                                i == 0 ? "From the same spot" : "Another day, from another spot"));
            });
        }, "another-day").start();
    }

    private void pickDay(java.util.List<Reschedule.Option> days, String title) {
        String[] names = new String[days.size()];
        for (int i = 0; i < names.length; i++) names[i] = Fmt.whenShort(this, days.get(i).timeMs, tz)
                + (flow.moon ? " · " + Math.round(days.get(i).lit * 100) + "% lit" : "")
                + (you != null && Astro.distance(you.getLatitude(), you.getLongitude(), days.get(i).lat, days.get(i).lon) > 10
                ? " · from the " + Astro.compass(Astro.bearing(subject.getLatitude(), subject.getLongitude(), days.get(i).lat, days.get(i).lon)) : "");
        PickSheet.open(this, p, title, names, null, -1, i -> {
            Reschedule.Option o = days.get(i);
            you = new GeoPoint(o.lat, o.lon);
            mapLineId = MAP_LINE;
            saveState();
            goShot(o.timeMs, true);
            fit(you, subject);
        });
    }

    /**
     * 5.0 (owner: "implement all"): "Make it later, earlier, closer…" on Your shot, for a shot in a trip: the words go to
     * Claude for this one shot (the AI planner's edit page, {@code askOne}), and the page shows what changes; nothing is
     * saved until Save to the trip.
     */
    private void addAskClaude(LinearLayout into, Trip.Line saved) {
        if (saved == null || saved.trip == null || saved.timeMs <= 0) return;
        Trip.TripDef t = null;
        for (Trip.TripDef d : Trip.loadTrips(this)) if (d.id.equals(saved.trip)) t = d;
        if (t == null) return;
        final Trip.TripDef trip = t;
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.shape(this, p.panel, p.line, 14, false));
        bar.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 2), 0);
        android.widget.EditText field = new android.widget.EditText(this);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setHint("Make it later, earlier, closer…");
        field.setHintTextColor(p.muted);
        field.setTextColor(p.text);
        field.setTextSize(15);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        field.setContentDescription("Change this shot by asking Claude");
        Runnable go = () -> {
            String w = field.getText().toString().trim();
            if (w.isEmpty()) {
                field.setHint("For example: a sunrise, closer");
                return;
            }
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(), 0);
            prefs.edit().putString("plan_edit_shot", saved.id).putString("plan_edit_ask", w).apply();
            replan(trip, saved.city);
            // 5.15 (owner: "pressing back pulled another AI planner result: the back button is broken"): asked here, the
            // page comes back here, to this shot, on Back or Save
            prefs.edit().putString("plan_from_shot", saved.id).apply();
        };
        field.setOnEditorActionListener((v, a, e) -> {
            go.run();
            return true;
        });
        bar.addView(field, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));
        Ui.IconButton key = new Ui.IconButton(this, p, Ui.Icon.CHEV_RIGHT, "Ask Claude").bare();
        key.setOnClickListener(v -> go.run());
        bar.addView(key);
        TextView head = Ui.text(this, "Change it by asking", 15, 700, p.text);
        into.addView(head, top(18));
        into.addView(bar, top(8));
    }

    private boolean zoneSame() {
        long now = System.currentTimeMillis();
        return tz.getOffset(now) == TimeZone.getDefault().getOffset(now);
    }

    /** The still picture with the distance (bottom left) and the light (bottom right) written on it, as the viewfinder does. */
    private View shotPictureBlock(long ms, Astro.Hit h, boolean moon, double lit, double m, double back) {
        FrameLayout box = new FrameLayout(this);
        box.addView(shotPicture(ms), new FrameLayout.LayoutParams(-1, -1));
        int pad = Ui.dp(this, 12);
        TextView dist = sceneLabel("Distance " + Fmt.distance(m) + " " + Astro.compass(back));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        dl.setMargins(pad, 0, pad, Ui.dp(this, 9));
        box.addView(dist, dl);
        TextView light = sceneLabel(moon ? Math.round(lit * 100) + "% lit" : Light.name(Light.of(h.alt)));
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        ll.setMargins(pad, 0, pad, Ui.dp(this, 9));
        box.addView(light, ll);
        android.widget.ImageView vf = new android.widget.ImageView(this);   // says the picture opens: the viewfinder's own icon
        vf.setImageDrawable(Ui.icon(this, Ui.Icon.VIEWFINDER, 0xE6FFFFFF));
        vf.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams vl = new FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.TOP | Gravity.END);
        vl.setMargins(0, Ui.dp(this, 10), Ui.dp(this, 10), 0);
        box.addView(vf, vl);
        return box;
    }

    /** Words on the scene: white with a shadow, never a dark pill (3.1.1). */
    private TextView sceneLabel(String s) {
        TextView t = Ui.text(this, s, 13, 600, 0xFFFFFFFF);
        t.setShadowLayer(Ui.dp(this, 3), 0, Ui.dp(this, 1), 0xCC000000);
        t.setSingleLine(true);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    // ---- publishing a shot (server 0.1): offline first, the outbox sends when a network allows ----

    /** 6.40: publishing is a page of its own ({@link PublishSheet}): the photo, your words, who sees it. */
    private void publishDialog() {
        Trip.Line l = savedShot();
        if (l == null) l = saveShot(true);                  // only a saved shot is published
        if (l == null) {
            afterSaveChoice = this::publishDialog;          // after Replace or New shot
            return;
        }
        PublishSheet.shot(this, p, l, publishHost);
    }

    PublishSheet.Host publishHostForTest() { return publishHost; }

    private final PublishSheet.Host publishHost = new PublishSheet.Host() {
        @Override public void pickPicture(String what, java.util.function.Consumer<android.net.Uri> got) { MainActivity.this.pickPicture(what, got); }
        @Override public void openGuide(String id) { showGuide(id); }
        @Override public void shareText(String words) { MainActivity.this.shareText(words); }
        @Override public void changed() {
            buildSheet();
            if (people != null) people.published();
        }
        @Override public void allowNotes() { peopleNotes(true); }
        @Override public void addToGuide(String guide, android.net.Uri photo) {
            Social.guide(MainActivity.this, guide, (error, json, cached) -> {
                if (json instanceof org.json.JSONObject) ResultSheet.open(MainActivity.this, p, (org.json.JSONObject) json, photo,
                        got -> MainActivity.this.pickPicture("guide:" + guide, got), () -> { });
                else say(Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : "That guide is gone.");
            });
        }
    };

    /** 6.40: Saved's row, and its Back. */
    @Override public void savedGuides() {
        onTab(TabBar.PEOPLE);
        if (people != null) people.openSaves();
        updateTabs();
    }

    /** 6.40 (a blind run: the way to take your own guide down was not found): its publish page, whatever it came from. */
    @Override public void editGuide(org.json.JSONObject g) {
        String key = Social.entryOf(this, g.optString("id"));
        if (key != null) {
            java.util.List<Trip.Line> of = new java.util.ArrayList<>();
            for (Trip.Line l : Trip.loadLines(this))
                if (l.id.equals(key) || l.trip != null && Social.tripKey(l.trip).equals(key) && l.timeMs > 0 && !l.todo) of.add(l);
            if (!of.isEmpty() && of.get(0).id.equals(key)) {
                publishShot(of.get(0));
                return;
            }
            for (Trip.TripDef t : Trip.loadTrips(this)) if (!of.isEmpty() && Social.tripKey(t.id).equals(key)) {
                publishTrip(t, of, Trip.dateRange(t.start, t.days));
                return;
            }
        }
        PublishSheet.guide(this, p, g, publishHost);
    }

    /** 6.40: the shot in Saved that is this one: the same two points, body and moment; null when there is none. */
    private Trip.Line sameSaved(Trip.Line s) {
        for (Trip.Line l : Trip.loadLines(this))
            if (!l.todo && l.moon == s.moon && l.timeMs == s.timeMs && l.mode == s.mode
                    && Math.abs(l.youLat - s.youLat) < 1e-6 && Math.abs(l.youLon - s.youLon) < 1e-6
                    && Math.abs(l.subLat - s.subLat) < 1e-6 && Math.abs(l.subLon - s.subLon) < 1e-6) return l;
        return null;
    }

    @Override public void publishShot(Trip.Line l) { PublishSheet.shot(this, p, l, publishHost); }

    @Override public void backToSaved() { onTab(TabBar.SAVED); }

    /** 6.40: a guide by its id, in People. */
    void showGuide(String id) {
        if (id == null) return;
        onTab(TabBar.PEOPLE);
        if (people != null) people.openGuideById(id);
    }

    /** 6.40: likes and comments may be told of: the phone's own question, once, after ours. */
    void peopleNotes(boolean on) {
        prefs.edit().putBoolean("notes_asked", true).putBoolean("people_notes", on).apply();
        PeopleCheck.plan(this);
        if (on && android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
    }

    // ---- result photos and the share card (3.35) ----

    private static final int PICK_PHOTO = 42;
    private String photoShot;                 // the shot a picked photo is for

    /**
     * Your photos on Your shot (owner, 3.35: "possibility to add result picture"; 4.0: a strip of their own): the
     * photos as tiles, then an Add tile while there is room for one (three a shot). Kept on the phone.
     */
    private void addPhotoStrip(LinearLayout under) {
        Trip.Line saved = savedShot();
        java.util.List<java.io.File> have = saved == null ? new java.util.ArrayList<>() : Photos.list(this, saved.id);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "Your photos", 15, 700, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        if (have.isEmpty()) head.addView(Ui.text(this, "Kept on this phone", 12.5f, 400, p.muted));
        else {                                            // 6.40: with a photo there, publishing is one press away
            boolean up = Social.levelOf(this, saved.id) != null;
            LinearLayout pub = Ui.iconKey(this, p, Ui.Icon.GLOBE, up ? "Published" : "Publish",
                    up ? "Published online: edit or take down" : "Publish this shot with your photo", false, this::publishDialog);
            head.addView(pub);
        }
        under.addView(head, top(22));
        LinearLayout row = new LinearLayout(this);
        int size = Ui.dp(this, 76);
        for (int i = 0; i < have.size(); i++) {
            final java.io.File f = have.get(i);
            android.widget.ImageView img = new android.widget.ImageView(this);
            img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            img.setImageBitmap(Photos.decode(f, 240));
            img.setContentDescription("Result photo " + (i + 1) + ". Tap to remove it");
            img.setClipToOutline(true);
            img.setBackground(Ui.shape(this, p.raised, 0, 12, false));
            Ui.pressable(img);
            img.setOnClickListener(v -> new android.app.AlertDialog.Builder(this, p.night
                    ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                    .setTitle("This photo")
                    .setMessage(Social.published(this, saved.id) ? "It is on this phone and with your guide online. Removing it takes it off both."
                            : "It is only on this phone.")
                    .setPositiveButton("Remove it", (d, w) -> {
                        removePhoto(saved.id, f);
                    })
                    .setNegativeButton("Keep it", null)
                    .show());
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(size, size);
            if (i > 0) il.setMarginStart(Ui.dp(this, 10));
            row.addView(img, il);
        }
        if (have.size() < Photos.MAX) {
            LinearLayout add = new LinearLayout(this);
            add.setOrientation(LinearLayout.VERTICAL);
            add.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable g = Ui.shape(this, 0, 0, 12, false);
            g.setStroke(Math.max(1, Ui.dp(this, 1.5f)), p.line, Ui.dp(this, 5), Ui.dp(this, 4));
            add.setBackground(g);
            android.widget.ImageView ic = new android.widget.ImageView(this);
            ic.setImageDrawable(Ui.icon(this, Ui.Icon.PHOTO, p.text));
            add.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.topMargin = Ui.dp(this, 4);
            add.addView(Ui.text(this, "Add", 12.5f, 600, p.text), tl);
            add.setClickable(true);
            Ui.pressable(add);
            add.setContentDescription("Add a result photo");
            add.setOnClickListener(v -> {
                publishAfterPhoto = false;
                pickPhoto();
            });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(size, size);
            if (!have.isEmpty()) al.setMarginStart(Ui.dp(this, 10));
            row.addView(add, al);
        }
        if (have.isEmpty()) {
            TextView hint = Ui.text(this, "Add the picture you took. It goes on the share card.", 13, 400, p.muted);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, -2, 1f);
            hl.setMarginStart(Ui.dp(this, 14));
            hl.gravity = Gravity.CENTER_VERTICAL;
            row.addView(hint, hl);
        }
        under.addView(row, top(10));
    }

    /** 6.40: the photo asked for after the shoot leads on to publishing it (once; Close leaves it on the phone). */
    private boolean publishAfterPhoto;

    private void pickPhoto() {
        Trip.Line l = savedShot();
        if (l == null) l = saveShot(true);                 // a photo belongs to a saved shot
        if (l == null) {
            afterSaveChoice = this::pickPhoto;             // 4.23: after Replace or New shot
            return;
        }
        photoShot = l.id;
        try {
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_PHOTO);
        } catch (android.content.ActivityNotFoundException e) {
            say("No app on this phone can pick a picture.");
        }
    }

    private void addPhoto(String shotId, android.net.Uri src) {
        say("Adding your photo…");
        final boolean thenPublish = publishAfterPhoto;
        publishAfterPhoto = false;
        new Thread(() -> {
            java.io.File f = Photos.add(this, shotId, src);
            boolean old = f != null && Social.keepOldPhotos(this, shotId);   // published by an older app: none goes unasked
            boolean guide = f != null && Social.inGuide(this, shotId);
            if (guide) Social.keepPrivate(this, f, true);           // until you say so
            java.util.List<java.io.File> all = old ? Photos.list(this, shotId) : java.util.Collections.singletonList(f);
            runOnUiThread(() -> {
                if (f == null) say("This photo could not be added. A shot holds three photos at most.");
                else if (guide) offerPhotos(shotId, all, "Photo kept. Add " + (all.size() == 1 ? "it" : "your " + all.size() + " photos") + " to your guide?");
                else if (thenPublish) publishShotById(shotId);
                else say("Photo kept with this shot.");
                buildSheet();
            });
        }).start();
    }

    /** These photos go with the shot's guide only on your word. */
    private void offerPhotos(String shotId, java.util.List<java.io.File> photos, String ask) {
        say(ask, photos.size() == 1 ? "Add it" : "Add them", () -> {
            for (java.io.File f : photos) Social.keepPrivate(this, f, false);
            Social.photosChanged(this, shotId, this::buildSheet);
            say(online() ? "On the way to your guide." : "It goes up when you have a network.");
        }, "Keep it here", () -> { });
    }

    /** 6.40: the shot the photo was for, whatever is on the screen by now. */
    private void publishShotById(String shotId) {
        for (Trip.Line l : Trip.loadLines(this)) if (l.id.equals(shotId)) {
            publishShot(l);
            return;
        }
    }

    private void removePhoto(String shotId, java.io.File f) {
        boolean old = Social.keepOldPhotos(this, shotId);     // an older app's guide: which photos it holds is not known here
        boolean guide = Social.inGuide(this, shotId) && (old || Social.sharedPhotos(this, shotId).contains(f));
        Photos.remove(f);
        Social.keepPrivate(this, f, false);
        buildSheet();
        if (!guide) return;
        say("Taking it off your guide…");
        Social.photosChanged(this, shotId, () -> {               // 6.40 (privacy): said only once it is so
            if (isFinishing()) return;
            buildSheet();
            String behind = Social.photosBehind(this, shotId);
            java.util.List<java.io.File> left = old ? Photos.list(this, shotId) : java.util.Collections.emptyList();
            if (behind != null) say(behind.isEmpty() ? "It comes off your guide when you have a network." : "It is still in your guide. " + behind);
            else if (left.isEmpty()) say("Taken off your guide too.");
            else offerPhotos(shotId, left, "Taken off your guide. Add the other" + (left.size() == 1 ? "" : "s") + "?");
        });
    }

    /** The share card of the shot on screen, with its first photo when it has one. */
    private ShareCard.Data cardData(Trip.Line shared) {
        Trip.Line have = savedShot();
        ShareCard.Data d = new ShareCard.Data();
        d.title = shared.name != null && !shared.name.isEmpty() ? shared.name : subjectName == null ? "Shot" : subjectName;
        d.city = have == null || have.city == null || have.city.isEmpty() ? null : have.city;
        if (d.city != null) shared.city = d.city;               // its landmark's outline is the city's
        ShareCard.fill(this, d, shared, tz);
        if (have != null) {
            java.util.List<java.io.File> ph = Photos.list(this, have.id);
            if (!ph.isEmpty()) d.photo = Photos.decode(ph.get(0), 1600);
        }
        return d;
    }

    private void shareCardNow(Trip.Line shared, String words) {
        ShareCard.Data d = cardData(shared);
        new CardSheet(this, p, shape -> ShareCard.shot(this, d, shape), words, this::noPicture).show();
    }

    private void noPicture() { say("The picture could not be made or sent from this phone."); }

    /** Trip, Publish online (5.3): the trip as one guide of up to 20 shots (public, friends or link only), or taken down. */
    @Override public void publishTrip(Trip.TripDef trip, java.util.List<Trip.Line> shots, String dates) {
        final String key = Social.tripKey(trip.id);
        final boolean up = Social.published(this, key) || Social.status(this, key) != null;
        final java.util.List<Trip.Line> timed = new java.util.ArrayList<>();
        for (Trip.Line l : shots) if (l.timeMs > 0 && !l.todo) timed.add(l);
        if (timed.isEmpty() && !up) {
            say("None of this trip's shots has a time yet: save some first.");
            return;
        }
        PublishSheet.trip(this, p, trip, timed, dates, publishHost);
    }

    /** Trip tab, Share as a picture: the saved shots as one card (3.35). */
    @Override public void shareTrip(java.util.List<Trip.Line> shots, String name, String dates) {
        if (shots.isEmpty()) {
            say("None of your shots falls on this trip's days yet.");
            return;
        }
        android.graphics.Bitmap photo = null;                                    // the first photo of yours among its shots, else the first shot drawn
        for (Trip.Line l : shots) {
            java.util.List<java.io.File> ph = Photos.list(this, l.id);
            if (!ph.isEmpty()) { photo = Photos.decode(ph.get(0), 1600); break; }
        }
        final android.graphics.Bitmap mine = photo;
        String words = name + ", " + dates + ": " + shots.size() + (shots.size() == 1 ? " shot" : " shots") + ", planned with SunWhere.";
        new CardSheet(this, p, shape -> ShareCard.trip(this, name, dates, shots, mine, shape), words, this::noPicture).show();
    }

    /**
     * The last page offers the other tool (owner, 3.8: "indicate it's the other mode, use the icon, put it on the last
     * page"): from Line up a street, Build the shot keeps the subject and finds where to stand for another light.
     */
    /**
     * 6.25 (review W3): the three dots' Home, from any step of a path: Home, with Continue to come back. Nothing is lost:
     * the points and choices stay, as Close leaves them.
     */
    private void goHome() {
        if (aiBusy) stopDescribe();
        setFromPeople(false);
        setFromTodo(null);
        fromSaved = false;
        flow.tool = Flow.HOME;
        enterStep();
    }

    /** Done on Your shot: back to where the shot came from, else Home (3.9 as Close, 6.40). */
    private void closeTool() {
        if (fromPeople) {                          // 5.12: a guide's shot closes back onto the guide
            backToPeople();
            return;
        }
        if (fromTodo != null) {                    // 4.27.1: a shot planned from a trip's To plan closes back into it
            backToTodoTrip();
            return;
        }
        if (fromSaved) {
            leaveShotForSaved();
            return;
        }
        flow.tool = Flow.HOME;
        enterStep();
    }

    // ---- shots: saved in one press, named by their place ----

    private void setOrigin(String id) {
        originShotId = id;
        if (id == null) prefs.edit().remove("origin_shot").apply();
        else prefs.edit().putString("origin_shot", id).apply();
    }

    /** 4.23: the saved shot Your shot came from, while it is still in Saved, or null. */
    private Trip.Line originShot() {
        if (originShotId == null) return null;
        for (Trip.Line l : Trip.loadLines(this)) if (l.id.equals(originShotId)) return l;
        return null;
    }

    private void setSavedShot(String id) {
        savedShotId = id;
        if (id == null) prefs.edit().remove("saved_shot").apply();
        else prefs.edit().putString("saved_shot", id).apply();
    }

    /** Your shot as it is in Saved, or null if it is not saved (or was removed there). */
    private Trip.Line savedShot() { return savedShot(flow.moon); }

    private Trip.Line savedShot(boolean moon) {
        if (savedShotId == null || you == null || subject == null) return null;
        for (Trip.Line l : Trip.loadLines(this)) {
            if (!l.id.equals(savedShotId)) continue;
            // Only while it is the same shot: the same two points, the same moment, the same body.
            boolean same = Math.abs(l.youLat - you.getLatitude()) < 1e-7 && Math.abs(l.youLon - you.getLongitude()) < 1e-7
                    && Math.abs(l.subLat - subject.getLatitude()) < 1e-7 && Math.abs(l.subLon - subject.getLongitude()) < 1e-7
                    && l.timeMs == shotMs && l.moon == moon;
            return same ? l : null;
        }
        return null;
    }

    /** Saves Your shot at once: "Shot 3" (or the subject's name) until the place name comes. */
    private Trip.Line saveShot(boolean tell) {
        if (frame != null) setShotFraming(frame.panDeg(), frame.framePitch());   // as framed on screen now (a double tap re-centres)
        Trip.Line have = savedShot();
        if (have != null) {
            boolean same = Math.abs(have.lens - focal) < 0.1 && have.panDeg == shotPan && (have.pitch == shotPitch || (Double.isNaN(have.pitch) && Double.isNaN(shotPitch)));
            if (!same) {                          // the same shot, framed again: keep the framing on screen (review)
                Trip.setFraming(this, have.id, shotPan, shotPitch, focal);
                have = savedShot();
            }
            // 6.26.1 (owner: "I saved only line of sight and it didn't save"): a new height or kind (a line of sight
            // included) is written to the shot already saved; before, an unchanged shot kept its old height
            double h = heightToSave();
            if (have != null && (Math.abs(have.height - h) > 1e-6 || have.kind != subjectKind)) {
                Trip.setHeight(this, have.id, h, subjectKind);
                have = savedShot();
                if (tell && have != null) say(h > 0 ? "Saved: the subject is " + Fmt.height(h) + " tall." : "Saved as a line of sight (no subject height).");
                buildSheet();
            }
            return have;
        }
        // 4.23 (owner: "it should ask if new shot or overwrite"): opened from Saved or a trip and changed since (moved, another
        // moment, the other body): Replace it, or keep it and save this as a new shot
        Trip.Line from = originShot();
        if (from != null && from.todo) {               // 4.27: a landmark kept to plan: the shot takes its place, no question
            Trip.Line l = replaceShot(from);
            fromSaved = true;                          // 4.27.1: it is the trip's shot now: Back goes to the trip
            updateStepBar();
            if (tell && l != null) say("Saved in its trip: " + l.name);
            afterChoice();
            return l;
        }
        if (from != null) {
            new android.app.AlertDialog.Builder(this, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                    : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                    .setTitle("Save the changes")
                    .setMessage("This shot came from \"" + from.name + "\" and has changed. Replace it, or keep it and save this as a new shot?")
                    .setPositiveButton("Replace it", (d, w) -> {
                        Trip.Line l = replaceShot(from);
                        if (tell && l != null) say("Replaced " + l.name);
                        afterChoice();
                    })
                    .setNeutralButton("New shot", (d, w) -> {
                        // 4.30 (owner: "keep Replace or New, I might want multiple angles"): the new angle joins the same
                        // trip as the shot it came from, so both sit side by side in its book
                        newShotTrip = from.trip;
                        newShotCity = from.city;
                        setOrigin(null);
                        saveShot(tell);
                        newShotTrip = null;
                        newShotCity = null;
                        afterChoice();
                    })
                    .setNegativeButton("Cancel", (d, w) -> afterSaveChoice = null)
                    .setOnCancelListener(d -> afterSaveChoice = null)
                    .show();
            return null;
        }
        Trip.Line onMap = mapLine();
        Trip.Line draft = new Trip.Line(onMap.id, subjectName, onMap.youLat, onMap.youLon, onMap.subLat, onMap.subLon, mode);
        draft.height = heightToSave();   // 3.24: a Find the spot subject keeps its height; 6.26: and a line of sight keeps none
        draft.kind = subjectKind;
        draft.timeMs = shotMs;
        draft.moon = flow.moon;
        draft.named = false;
        draft.subjectName = subjectName;
        draft.panDeg = onMap.panDeg;             // as framed (3.3)
        draft.pitch = onMap.pitch;
        draft.lens = focal;
        draft.extras = shotExtras;                // 6.3: Describe it's other subject, and both bodies
        draft.hide = shotHide;
        draft.both = shotBoth;
        draft.tool = flow.tool == Flow.STAND || flow.tool == Flow.AI ? Flow.BUILD   // 6.1: a view kept from your spot, framed by hand
                : flow.tool == Flow.BUILD || flow.tool == Flow.FIND ? flow.tool : Flow.LINE;
        if (newShotTrip != null) draft.trip = newShotTrip;   // 4.30: a second angle of a trip's shot stays in that trip
        if (newShotCity != null) draft.city = newShotCity;
        Trip.Line twin = sameSaved(draft);        // 6.40: the same shot is kept once
        if (twin != null) {
            mapLineIs(twin);
            setSavedShot(twin.id);
            if (Math.abs(twin.height - draft.height) > 1e-6 || twin.kind != draft.kind) Trip.setHeight(this, twin.id, draft.height, draft.kind);
            Trip.setFraming(this, twin.id, shotPan, shotPitch, focal);
            if (tell) say("Already in your shots: " + twin.name + ".");
            buildSheet();
            return savedShot();
        }
        Trip.Line l = Trip.addShot(this, draft);
        if (home == null) prefs.edit().putBoolean("path_saved_" + flow.answer(), true).apply();   // 6.40: that way is known now
        savesMade++;
        // 6.40 (three blind runs: "Saved opened on Trips, not Shots"): Saved opens where the shot just kept is
        if (l.trip == null) prefs.edit().putInt("saved_tab3", 0).apply();
        else prefs.edit().putInt("saved_tab3", 1).putBoolean("trip_reading", true).putString("trip_pick", l.trip).apply();
        mapLineIs(l);
        setSavedShot(l.id);
        nameShot(l);
        if (fromPhoto && photoRead != null && l.timeMs == photoRead.shot.timeMs) addPhoto(l.id, photoRead.uri);   // 6.53: its own photo with it
        if (trip != null) trip.reload();
        Runnable undo = () -> {
            Trip.removeShot(this, l.id);
            setSavedShot(null);
            mapLineId = MAP_LINE;
            saveState();
            buildSheet();
        };
        // 6.40 (audit): what is wanted next is the reminder, not a new name (Rename is on the shot's row in Saved)
        final long at = shotMs;
        boolean onShot = flow.current() == Flow.SHOT && frame == null && compose == null;   // 6.41: Remind me is in the sheet there
        if (tell && !onShot && at > System.currentTimeMillis()) say("Saved as " + l.name + ".", "Remind me", () -> {
            if (savedShot() != null && shotMs == at) remind(at, this::buildSheet);
        }, "Undo", undo);
        else if (tell) say("Saved as " + l.name + ".", "Undo", undo);
        buildSheet();
        return l;
    }

    /** 4.30: while New shot saves a second angle: the trip and city of the shot it came from. */
    private String newShotTrip, newShotCity;

    private void afterChoice() {
        Runnable r = afterSaveChoice;
        afterSaveChoice = null;
        if (r != null) r.run();
    }

    /**
     * 4.23: Your shot written over the saved shot it came from: the same id, name, city and photos (and its trip), the new
     * points, moment, body, height and framing; a reminder of it moves to the new moment.
     */
    private Trip.Line replaceShot(Trip.Line o) {
        savesMade++;
        Trip.Line onMap = mapLine();
        Trip.Line m = new Trip.Line(o.id, o.name, onMap.youLat, onMap.youLon, onMap.subLat, onMap.subLon, mode);
        m.height = heightToSave();
        m.kind = subjectKind;
        m.timeMs = shotMs;
        m.moon = flow.moon;
        m.named = o.named;
        m.subjectName = subjectName != null ? subjectName : o.subjectName;
        m.panDeg = onMap.panDeg;
        m.pitch = onMap.pitch;
        m.lens = focal;
        m.tool = flow.tool == Flow.BUILD || flow.tool == Flow.FIND ? flow.tool : flow.tool == Flow.AI ? Flow.BUILD : o.tool;
        m.extras = shotExtras;
        m.hide = shotHide;
        m.both = shotBoth;
        m.city = o.city;
        m.trip = o.trip;                                       // 4.25: it stays in its trip
        java.util.List<Trip.Line> all = Trip.loadLines(this);
        for (int k = 0; k < all.size(); k++) if (all.get(k).id.equals(o.id)) all.set(k, m);
        Trip.saveLines(this, all);
        String was = Reminders.key(o.id, o.moon, o.timeMs);
        if ((o.timeMs != m.timeMs || o.moon != m.moon) && Reminders.has(this, was)) {
            Reminders.remove(this, was);
            if (m.timeMs > System.currentTimeMillis())
                Reminders.add(this, new Reminders.Item(Reminders.key(m.id, m.moon, m.timeMs), m.timeMs,
                        (m.moon ? "Moon " : "Sun ") + where() + " at " + Fmt.time(this, m.timeMs, tz), m.name));
        }
        prefs.edit().remove("plan_idea_" + o.id).apply();     // the planner's idea no longer matches it
        mapLineIs(m);
        setSavedShot(m.id);
        if (trip != null) trip.reload();
        buildSheet();
        return m;
    }

    private boolean online() {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        android.net.NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
    }

    /**
     * One request for the place's name and city; the shot keeps its number name if there is no answer. A shot already
     * named still asks once for its city (3.29: Saved is grouped by city).
     */
    @Override public void nameShot(Trip.Line l) { nameShot(l, 0); }

    /** 6.42 (a blind run: a new shot under "Place not named yet"): no answer is asked again after 5 and 15 seconds. */
    private void nameShot(Trip.Line l, int tries) {
        if ((l.named && l.city != null) || !online()) return;
        final String id = l.id;
        Places.reverse(l.subLat, l.subLon, (place, city) -> {
            if (isFinishing()) return;
            if (place == null && city == null) {
                if (tries < 2) root.postDelayed(() -> nameShot(l, tries + 1), tries == 0 ? 5000 : 15000);
                return;
            }
            Trip.Line now = null;                     // as it is now: renamed by hand while we waited?
            for (Trip.Line x : Trip.loadLines(this)) if (x.id.equals(id)) now = x;
            if (now == null) return;
            if (city != null) Trip.setCity(this, id, city);
            if (!now.named && place != null)
                Trip.rename(this, id, Trip.uniqueName(Trip.loadLines(this), id, Trip.shotName(now.name, place)), true);
            if (trip != null) trip.reload();
            if (id.equals(savedShotId) && flow.current() == Flow.SHOT) buildSheet();
        });
    }

    private boolean remindedBack;              // 6.44: Remind me went back to the shot's moment first
    private boolean savedByBell;               // 6.40: Remind me kept the shot too: the bar says both

    /** The bell: saves the shot too (a reminder belongs to a shot), then sets or takes off its reminder. */
    private void remind(long ms, Runnable changed) {
        boolean kept = savedShot() != null;
        Trip.Line l = saveShot(false);
        if (l == null) {                                   // 4.23: asked Replace or New shot first; the bell follows
            afterSaveChoice = () -> remind(ms, changed);
            return;
        }
        savedByBell = !kept;
        boolean moon = flow.moon;
        String key = Reminders.key(l.id, moon, ms);
        toggleReminder(new Reminders.Item(key, ms, (moon ? "Moon " : "Sun ") + where() + " at " + Fmt.time(this, ms, tz),
                l.name), l, changed);
    }

    /** The phone's maps app, at the spot to stand. No service of ours. */
    private void directions() {
        String at = String.format(Locale.US, "%.6f,%.6f", you.getLatitude(), you.getLongitude());
        android.content.Intent go = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("geo:" + at + "?q=" + at + "(Your spot)"));
        try {
            startActivity(go);
        } catch (android.content.ActivityNotFoundException e) {
            say("No maps app on this phone.");
        }
    }

    @Override public void openShot(Trip.Line l) {
        sentShot = fromPhoto = false;
        closeTrip();
        openLine(l, l.timeMs > 0);
        map.view().post(() -> { if (you != null && subject != null) fit(you, subject); });
        if (l.timeMs > 0) {
            flow.moon = l.moon;
            prefs.edit().putBoolean("moon", l.moon).apply();
            p.setMoon(l.moon);
            shotMs = l.timeMs;
            setSavedShot(l.id);
            setOrigin(l.id);
            // 6.42: with its own lens (a plan's card said "0.6x zoom", the viewfinder opened at the last lens used); a shot
            // saved before with a subject's height gets the lens that makes it a third of the picture, as Find the spot does
            double lens = l.lens > 0 ? l.lens : l.tool == Flow.FIND && l.height > 0 ? Spots.lens(14, 400, l.height,
                    Astro.distance(l.youLat, l.youLon, l.subLat, l.subLon), FIND_PORTRAIT) : 0;
            if (lens > 0) frameLens(lens, portrait);
            setShotFraming(l.panDeg, l.pitch);   // framed as it was saved, before the sheet is drawn
            fromSaved = true;      // Back goes back to Saved, where the shot was opened (audit 3.2.2); set first, so the
            goShot(l.timeMs, true);   // step bar says "Your shot" (4.25)
        } else {
            sheet.setStop(Sheet.HALF, false);      // When opens with the map in sight (3.23, sweep S2: it was 66 px)
        }
    }

    private boolean fromSaved;   // Your shot was opened from Saved
    /** 4.27.1 (owner: "pressed back, it followed the process steps, didn't get back where I came from"): the trip whose To
     *  plan opened Find the spot; Back from its first step (or from the shot once saved) goes back to that trip's book. */
    private String fromTodo;

    private void setFromTodo(String tripId) {
        fromTodo = tripId;
        if (tripId == null) prefs.edit().remove("from_todo").apply();
        else prefs.edit().putString("from_todo", tripId).apply();
    }

    /** 4.27.1: back to the trip's book that Plan it was pressed in. */
    private void backToTodoTrip() {
        String id = fromTodo;
        setFromTodo(null);
        fromSaved = false;
        setOrigin(null);
        flow.tool = Flow.HOME;
        enterStep();
        prefs.edit().putInt("saved_tab3", 1).putBoolean("trip_reading", true).putString("trip_pick", id).apply();
        if (trip != null) closeTrip();
        showTrip();
    }

    /**
     * 6.1 (owner: "it needs more questions"): Plan one shot asks first what you have in mind, and each answer is the
     * path for it: a subject (Find the spot's steps), a street, a picture, or the spot you will stand on.
     */
    // ---- 6.3, Describe it (owner: "an AI single shot mode: my options as described only, no buttons, it finds
    // everything; the sun between two known subjects; the moon and sun together with my subject") ----

    /** The other subjects of the shot shown, as JSON [{n, lat, lon, h, k}]; null: none. */
    private String shotExtras;
    /** 6.4: days left out of Describe it's answer because their spot is on water, in a building or behind one */
    private int aiLeftOut;

    /** 6.4: the other subjects show on the map on Describe it's steps and on Your shot */
    private boolean extrasShown() {
        return shotExtras != null && (flow.tool == Flow.AI || flow.current() == Flow.SHOT);
    }
    /** The shot's own subject is the gap's point (between two): not drawn in the viewfinder. */
    private boolean shotHide;
    /** The sun and the moon both shown (sun and moon together). */
    private boolean shotBoth;

    private String aiWords = "";
    private final java.util.List<String[]> aiAnswers = new java.util.ArrayList<>();
    private String aiQuestion = "";
    private java.util.List<String> aiOptions = new java.util.ArrayList<>();
    private boolean aiBusy;
    private String aiStatus = "";
    private int aiGen;
    private OneShot.Want aiWant;
    private java.util.List<OneShot.Found> aiFound;
    private java.util.List<java.util.List<OneShot.Found>> aiRuns;

    private void setExtras(String json, boolean hide, boolean both) {
        shotExtras = json;
        shotHide = hide && json != null;
        shotBoth = both;
        prefs.edit().putString("shot_extras", json).putBoolean("shot_hide", shotHide).putBoolean("shot_both", both).apply();
    }

    private void clearExtras() {
        if (shotExtras != null || shotHide || shotBoth) setExtras(null, false, false);
    }

    /** The extras' points {lat, lon, height, kind} and names. */
    static void readExtras(String json, java.util.List<double[]> pts, java.util.List<String> names) {
        if (json == null) return;
        try {
            org.json.JSONArray a = new org.json.JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                pts.add(new double[]{o.getDouble("lat"), o.getDouble("lon"), o.optDouble("h", 30), o.optInt("k", 3)});
                names.add(o.optString("n", "Subject"));
            }
        } catch (org.json.JSONException ignored) {
        }
    }

    private static String extrasJson(java.util.List<OneShot.Thing> things) {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            for (OneShot.Thing t : things) a.put(new org.json.JSONObject().put("n", t.name).put("lat", t.lat).put("lon", t.lon)
                    .put("h", t.height).put("k", t.kind));
        } catch (org.json.JSONException ignored) {
        }
        return a.toString();
    }

    /** Describe it: the words (typed or spoken), Find it; a question from Claude when it must ask. */
    private void renderDescribe() {
        sheet.setPullable(false);
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), insetBottom + Ui.dp(this, 8));
        sheet.head.addView(Ui.bookTitle(this, p, "Describe the shot", "shot"));
        boolean asking = !aiQuestion.isEmpty() && !aiBusy;
        if (asking) {
            TextView q = Ui.text(this, aiQuestion, 16, 600, p.text);
            sheet.head.addView(q, top(10));
            for (String o : aiOptions) {
                TextView row = Ui.text(this, o, 15, 500, p.accent);
                row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                row.setContentDescription(o);
                row.setOnClickListener(v -> answerAi(o));
                sheet.head.addView(row);
            }
        }
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.shape(this, p.panel, p.line, 14, false));
        bar.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 2), 0);
        android.widget.EditText field = new android.widget.EditText(this);
        field.setBackground(null);
        field.setMinLines(2);
        field.setMaxLines(5);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setHint(asking ? "Or your own answer" : "Sunset behind Big Ben, any day this year");
        Ui.ink(field, p);
        field.setTextSize(15);
        field.setContentDescription(asking ? "Your answer" : "The shot in your words");
        if (!asking) field.setText(aiWords);
        field.setEnabled(!aiBusy);
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                if (!asking) {
                    aiWords = e.toString();
                    prefs.edit().putString("ai_words", aiWords).apply();
                }
            }
        });
        bar.addView(field, new LinearLayout.LayoutParams(0, -2, 1f));
        if (typeNow && !aiBusy) {
            typeNow = false;
            field.requestFocus();
            field.setSelection(field.getText().length());
            field.postDelayed(() -> {
                android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
                if (im != null && field.isAttachedToWindow()) im.showSoftInput(field, 0);
            }, 250);
        }
        // 6.37 (Ali, 6.36.0: retyped words were added to the old ones): a key that clears the words
        Ui.IconButton wipe = new Ui.IconButton(this, p, Ui.Icon.CLOSE, "Clear the words").small();
        // 6.38 (Ali, 6.37 round 2: the key appeared as he typed and Find it moved from under his finger): its place is kept
        wipe.setVisibility(field.getText().length() > 0 && !aiBusy ? View.VISIBLE : View.INVISIBLE);
        wipe.setOnClickListener(v -> {
            field.setText("");
            field.requestFocus();
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(field, 0);
        });
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                wipe.setVisibility(e.length() > 0 && !aiBusy ? View.VISIBLE : View.INVISIBLE);
            }
        });
        bar.addView(wipe);
        Ui.IconButton mic = new Ui.IconButton(this, p, Ui.Icon.MIC, "Speak the shot").small();
        mic.setOnClickListener(v -> listen(asking ? "Your answer" : "Say the shot you want", heard -> {
            if (heard == null || heard.trim().isEmpty()) return;
            String was = field.getText().toString().trim();
            field.setText(was.isEmpty() || asking ? heard.trim() : was + " " + heard.trim());
            field.setSelection(field.getText().length());
        }));
        bar.addView(mic);
        sheet.head.addView(bar, top(12));
        if (aiBusy) {
            // 6.25 (review W4: minutes of "Working it out…" with no way out): the seconds count, and Cancel stops it
            int secs = (int) ((System.currentTimeMillis() - aiStarted) / 1000);
            String doing = aiStatus.isEmpty() ? "Working it out" : aiStatus;
            sheet.head.addView(note(Ui.Icon.CLOCK, doing + "… " + (secs >= 2 ? secs + " s" : "")), top(10));
            TextView cancel = Ui.button(this, p, "Cancel", false);
            cancel.setContentDescription("Cancel: stop working it out");
            cancel.setOnClickListener(v -> {
                stopDescribe();
                buildSheet();
                say("Stopped. Change the words, or Find it again.");
            });
            sheet.head.addView(cancel, top(14));
            root.removeCallbacks(aiTick);
            root.postDelayed(aiTick, 1000);
            return;
        } else if (!aiFail.isEmpty()) {
            // 6.40 (blind run: the bar with the reason was gone before it was read, and Find it looked dead): it stays
            TextView why = Ui.text(this, aiFail, 13.5f, 500, p.bad);
            why.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            sheet.head.addView(why, top(10));
        } else if (!asking) {
            sheet.head.addView(note(Ui.Icon.INFO, "Name the subject or two, sun or moon, the light, a lens or the days."), top(10));
        }
        TextView go = Ui.button(this, p, aiBusy ? "Working it out…" : asking ? "Go on" : "Find it", true);
        go.setAlpha(aiBusy ? 0.5f : 1f);
        go.setOnClickListener(v -> {
            if (aiBusy) return;
            String w = field.getText().toString().trim();
            if (asking) {
                if (w.isEmpty()) {
                    say("Pick an answer, or write your own.");
                    return;
                }
                answerAi(w);
                return;
            }
            if (w.isEmpty()) {
                say("Say the shot first: what, sun or moon, and how.");
                return;
            }
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(), 0);
            aiWords = w;
            aiAnswers.clear();
            runDescribe();
        });
        sheet.head.addView(go, top(14));
    }

    /** 6.40: why the last Find it gave nothing, kept under the words until the next one. */
    private String aiFail = "";

    /** 6.25: when Describe it started working, for its seconds. */
    private long aiStarted;

    private final Runnable aiTick = () -> {
        if (aiBusy && flow.current() == Flow.DESCRIBE && frame == null && !isFinishing()) buildSheet();
    };

    /** 6.25 (review B2: an answer asked for before Back landed in a new Describe it): a request left behind is dropped. */
    private void stopDescribe() {
        aiGen++;
        aiFail = "";
        aiBusy = false;
        aiStatus = "";
        root.removeCallbacks(aiTick);
    }

    private void answerAi(String answer) {
        aiAnswers.add(new String[]{aiQuestion, answer});
        aiQuestion = "";
        aiOptions = new java.util.ArrayList<>();
        runDescribe();
    }

    private void aiStatus(int gen, String words) {
        runOnUiThread(() -> {
            if (gen != aiGen || isFinishing()) return;
            aiStatus = words;
            if (flow.current() == Flow.DESCRIBE && frame == null) buildSheet();
        });
    }

    /** Claude reads the words, the subjects are found on the map, then the days are worked out; on a worker thread. */
    private void runDescribe() {
        final int gen = ++aiGen;
        aiFail = "";
        aiBusy = true;
        aiStarted = System.currentTimeMillis();
        aiLeftOut = 0;
        aiStatus = "Claude is reading your words";
        buildSheet();
        final String words = aiWords;
        final java.util.List<String[]> answers = new java.util.ArrayList<>(aiAnswers);
        GeoPoint c = map != null ? map.center() : null;
        final double lat = c != null ? c.getLatitude() : 0, lon = c != null ? c.getLongitude() : 0;
        java.util.List<Cameras.Camera> cams = Cameras.load(this);
        final double[] lens = cams.isEmpty() ? new double[]{12, 72} : Cameras.range(cams);
        final boolean droneNow = drone;
        final TimeZone zone = tz;
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            try {
                long today = System.currentTimeMillis();
                String json = OneShotClaude.ask(Covers.key(app, Covers.CLAUDE),
                        OneShotClaude.prompt(words, lat, lon, "", lens, droneNow, today, zone, answers));
                OneShotClaude.Answer a = OneShotClaude.parse(json, lens, today, zone, droneNow);
                if (a.want == null) {
                    runOnUiThread(() -> {
                        if (gen != aiGen) return;
                        aiBusy = false;
                        aiQuestion = a.question;
                        aiOptions = a.options;
                        if (flow.current() == Flow.DESCRIBE) buildSheet();
                    });
                    return;
                }
                OneShot.Want w = a.want;
                if (OneShotClaude.fake == null) for (OneShot.Thing t : w.things) {
                    aiStatus(gen, "Finding " + t.name + " on the map");
                    Places.shapes = w.mode == OneShot.STREET;    // 6.39: a street with its line
                    java.util.List<Places.Place> found = Places.searchNow(t.name, new double[]{t.lat, t.lon});
                    if (found != null) for (Places.Place pl : found) {
                        if (w.mode == OneShot.STREET && !pl.road) continue;
                        if (Astro.distance(pl.lat, pl.lon, t.lat, t.lon) < 3000) {   // the map's point for the same thing
                            t.lat = pl.lat;
                            t.lon = pl.lon;
                            if (w.mode == OneShot.STREET) w.ends = Street.ends(pl.stretches, pl.lat, pl.lon);
                            if (pl.height > 0) {
                                t.height = pl.height;
                                t.heightFrom = "map";
                            }
                            break;
                        }
                    }
                    Thread.sleep(1100);                                        // Nominatim: one search a second
                }
                java.util.List<OneShot.Found> found = null;
                if (w.mode == OneShot.BETWEEN || w.mode == OneShot.TOGETHER) {
                    aiStatus(gen, "Working out every day " + (w.days >= 365 ? "of the coming year" : "you named"));
                    found = OneShot.find(w, w.from);
                    if (!w.drone && OneShotClaude.fake == null) found = onLand(gen, w, found);
                }
                final java.util.List<OneShot.Found> f = found;
                runOnUiThread(() -> {
                    if (gen != aiGen || isFinishing()) return;
                    aiBusy = false;
                    aiStatus = "";
                    if (flow.tool != Flow.AI || flow.current() != Flow.DESCRIBE) return;   // gone Back meanwhile
                    aiWant = w;
                    if (w.mode == OneShot.SUBJECT) describeToFind(w);
                    else if (w.mode == OneShot.STREET) describeToStreet(w);
                    else showFound(f);
                });
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    if (gen != aiGen) return;
                    aiBusy = false;
                    aiStatus = "";
                    aiFail = Planner.reason(e).replace("The plan could not be made", "The shot could not be read")
                            .replace("Claude's plan", "Claude's answer");
                    if (flow.current() == Flow.DESCRIBE) buildSheet();
                    else say(aiFail);
                });
            }
        }, "describe-it").start();
    }

    /**
     * 6.4 (the rest of 6.3): on foot, a day is kept only when its spot is on land, not inside a building, and no building
     * hides most of either subject from it (with the buildings counted). The spots of days in a row are a few metres
     * apart, so each ~11 m is checked once; at most 240 checks, the rest kept as they are. Off the main thread.
     */
    private java.util.List<OneShot.Found> onLand(int gen, OneShot.Want w, java.util.List<OneShot.Found> found) {
        java.util.Map<String, Boolean> seen = new java.util.HashMap<>();
        java.util.List<OneShot.Found> kept = new java.util.ArrayList<>();
        int checks = 0, out = 0;
        for (OneShot.Found f : found) {
            String key = Math.round(f.youLat * 1e4) + ":" + Math.round(f.youLon * 1e4);
            Boolean ok = seen.get(key);
            if (ok == null) {
                if (checks >= 240) { kept.add(f); continue; }
                if (checks++ % 10 == 0) aiStatus(gen, "Checking the spots: on land, and nothing in the way (" + checks + ")");
                ok = spotClear(w, f.youLat, f.youLon);
                seen.put(key, ok);
            }
            if (ok) kept.add(f); else out++;
        }
        aiLeftOut = out;
        return kept;
    }

    private boolean spotClear(OneShot.Want w, double lat, double lon) {
        try {
            int g = Ground.at(lat, lon, getPackageName());
            if (g == Ground.WATER) return false;
            OneShot.Thing t0 = w.things.get(0);
            Buildings.Area area = Buildings.loadNow(this, lat, lon, t0.lat, t0.lon, true);
            if (Ground.inBuilding(g, area != null, Buildings.standsIn(area, lat, lon, 2))) return false;
            if (!Buildings.on(this)) return true;
            for (OneShot.Thing t : w.things) {
                if (Buildings.ignored(this, t.lat, t.lon)) continue;
                Buildings.Area a = t == t0 ? area : Buildings.loadNow(this, lat, lon, t.lat, t.lon, true);
                Buildings.Cover cover = Buildings.cover(a, lat, lon, t.lat, t.lon, t.height);
                if (Buildings.blocks(cover, t.height, Spots.HORIZON)) return false;
            }
            return true;
        } catch (Throwable e) {
            return true;                          // unknown is no problem, as Find the spot
        }
    }

    private String findSaid;                     // 6.36.1: what Describe it changed, said again with the next bar
    private long findSaidAt;

    /** {@code msg}, after what Describe it changed when that was said in the last 20 s (once). */
    /**
     * 6.38 (Ali: "Moved 96 m along the line to a clear spot, at 9:07 AM" lay over How do you want the sun?, before any
     * spot): what the spots worked out behind How you want it have to say is said on Where to stand, when it opens.
     */
    private String spotNote;

    private void sayOnSpots(String msg) {
        if (flow.current() == Flow.SPOTS) say(msg);
        else spotNote = msg;
    }

    private String withFindSaid(String msg) {
        String said = findSaid;
        findSaid = null;
        return said != null && System.currentTimeMillis() - findSaidAt < 20_000 ? said + " " + msg : msg;
    }

    /** 6.39: a street: A street's When, both its ends set from the map (or its far end only, when the map has no line). */
    private void describeToStreet(OneShot.Want w) {
        OneShot.Thing t = w.things.get(0);
        shotBody(w.moon);
        clearExtras();
        subjectHeight = 0;
        double[] e = w.ends;
        if (e != null) {                           // the west end for the evening (or either), the east end for the morning
            if (w.light == Spots.RISES) e = new double[]{e[2], e[3], e[0], e[1]};
            flow.branch(Flow.LINE, Flow.WHEN);
            streetEnds(e, t.name);
            // 6.40: a sunset or a sunrise asked for says which way to look; else whichever way is sooner
            streetPick = w.light == Spots.ANY;
            streetSince = System.currentTimeMillis();
            enterStep();
            map.view().post(() -> { if (you != null && subject != null) fit(you, subject); });
            return;
        }
        subject = new GeoPoint(t.lat, t.lon);
        subjectName = t.name;
        you = null;
        mapLineId = MAP_LINE;
        flow.branch(Flow.LINE, Flow.YOU);
        saveState();
        enterStep();
        map.setCenter(subject, 16.0);
    }

    /** One subject: Find the spot's Where to stand, set as Claude read the words. */
    private void describeToFind(OneShot.Want w) {
        OneShot.Thing t = w.things.get(0);
        subject = new GeoPoint(t.lat, t.lon);
        subjectName = t.name;
        subjectKind = t.kind;
        subjectHeight = t.height;
        heightFrom = "map".equals(t.heightFrom) ? H_MAP : H_KIND;
        shotBody(w.moon);
        findBehind = w.behindYou ? 1 : 0;
        findSits = w.sits == Spots.HEIGHT ? Spots.HORIZON : w.sits;
        findLo = (float) w.lo;
        findHi = (float) Math.max(w.hi, w.lo + 1);
        findLight = w.light;
        findLightHand = w.light != Spots.ANY;
        findChosen = true;
        findFixed = false;
        findLensLo = (float) w.lensLo;
        findLensHi = (float) w.lensHi;
        // 6.12 (owner: a full moon asked for, a 23% moon at 11:35 given): every condition read goes on; this set the
        // moon to Any before
        findFull = w.full;
        findSky = w.sky;
        findBeside = w.beside && !w.behindYou;
        Window.set(this, Window.FIND, w.days >= 365 && w.from - System.currentTimeMillis() < Spots.DAY ? ""
                : "dates:" + w.from + ":" + w.days);
        // 6.40: the drone asked for in words is this shot's; the choice set by hand comes back with the next one
        if (!prefs.contains("drone_hand")) prefs.edit().putBoolean("drone_hand", drone).apply();
        drone = w.drone;
        prefs.edit().putBoolean("drone", drone).apply();
        // 6.16 (first-use review: "full moon over Tower Bridge" came as on top at 0° to 6°, and no distance worked): the
        // heights nearest those read at which the lens can frame it, said in the bar
        String moved = "";
        double[] fit = findAsk().fitHeights();
        // 6.36.1 (Ali on 6.36.0: "sunset behind Big Ben, sun on top of the tower" came back at 12:56 PM, 14° up: the
        // heights were lifted to where the lens frames Big Ben a third of the picture): a low sun asked for (sunset,
        // sunrise) is kept, and you stand farther, the subject smaller, up to what is in reach; the heights move only
        // when even that cannot give it
        if (fit != null && findHi <= Light.GOLDEN_TOP + 0.5 && fit[0] > findLo) {
            double near = Spots.distanceForLens(heightNow(), findLensLo, FIND_PORTRAIT);
            double far = drone ? Spots.FARTHEST : Planner.ON_FOOT_MAX;
            Spots.Ask wider = findAsk();
            wider.dMin = near;
            wider.dMax = far;
            if (wider.fitHeights() == null) {
                findFixed = true;
                findDMin = near;
                findDMax = far;
                double[] w2 = wider.works();
                String it = subjectName == null || subjectName.isEmpty() ? "the subject" : subjectName;
                moved = "For a " + (findLight == 2 ? "sunrise" : findLight == 1 ? "sunset" : "low " + bodyWord())
                        + " you stand " + Fmt.distance(w2[0]) + " to " + Fmt.distance(w2[1]) + " away, so " + it
                        + " is smaller than a third of the picture.";
                fit = null;
            }
        }
        if (fit != null) {
            boolean up = fit[0] > findLo;
            String it = subjectName == null || subjectName.isEmpty() ? "the subject" : subjectName;
            moved = (up ? "Lower than " + Math.round(fit[0]) + "° you would stand too far to frame " + it
                    : "Higher than " + Math.round(fit[1]) + "° you would stand too close to " + it)
                    + ": the " + bodyWord() + " is looked for at " + Math.round(fit[0]) + "° to " + Math.round(fit[1]) + "°.";
            findLo = (float) fit[0];
            findHi = (float) fit[1];
        }
        saveFind();
        findRuns = null;
        findKey = "";
        findPick = -1;
        clearExtras();
        flow.branch(Flow.FIND, Flow.SPOTS);
        mapLineId = MAP_LINE;
        saveState();
        enterStep();
        // 6.39 (Ali, round 2: the bar lay over the note that says the same): the switch is the step's own note
        // 6.43: Claude's own telling of your words went too: the sheet under it says the same ("Sunset behind Big Ben")
        if (!moved.trim().isEmpty()) say(moved.trim());
        // 6.36.1: a clear-spot move said a moment later used to replace these words in the bar before they were read
        String again = moved.trim();
        findSaid = again.isEmpty() ? null : again;
        findSaidAt = System.currentTimeMillis();
    }

    /** 6.39: the shot's own body and its colours (a moon shot from Describe it kept the sun's orange). */
    private void shotBody(boolean moon) {
        flow.moon = moon;
        prefs.edit().putBoolean("moon", moon).apply();
        p.setMoon(moon);
    }

    private void showFound(java.util.List<OneShot.Found> found) {
        aiFound = found;
        aiRuns = OneShot.runs(found, tz);
        shotBody(aiWant.moon);
        if (!aiRuns.isEmpty()) previewRun(aiRuns.get(0));
        flow.go(Flow.FOUND);
        saveState();
        enterStep();
    }

    /** A run's first day on the map: you, the subject (or the gap) and the other subject. */
    private void previewRun(java.util.List<OneShot.Found> run) {
        OneShot.Found f = run.get(0);
        you = new GeoPoint(f.youLat, f.youLon);
        subject = new GeoPoint(f.subLat, f.subLon);
        mode = 0;
        OneShot.Thing first = aiWant.things.get(0);
        if (aiWant.mode == OneShot.BETWEEN) {
            OneShot.Thing b = aiWant.things.get(1);
            subjectName = "Between " + first.name + " and " + b.name;
            subjectKind = 0;
            subjectHeight = 0.1;
            setExtras(extrasJson(aiWant.things), true, false);
        } else {
            subjectName = first.name;
            subjectKind = first.kind;
            subjectHeight = first.height;
            setExtras(null, false, true);
        }
        mapLineId = MAP_LINE;
    }

    /** A run opens Your shot at its first day, framed and with the lens it was worked out for. */
    private void openRun(java.util.List<OneShot.Found> run) {
        previewRun(run);
        OneShot.Found f = run.get(0);
        frameLens(f.focal, false);
        setShotFraming(f.pan, Double.NaN);
        saveState();
        goShot(f.timeMs, true);
    }

    /** The days found: what was understood, then the runs by month; a run opens Your shot. */
    private void renderFound() {
        sheet.setPullable(true);
        sheet.setHalfShare(0.5f);
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 8));
        OneShot.Want w = aiWant;
        if (w == null || aiRuns == null) {
            sheet.head.addView(Ui.bookTitle(this, p, "Find it again"));
            TextView again = Ui.button(this, p, "Back to your words", true);
            again.setOnClickListener(v -> { flow.go(Flow.DESCRIBE); enterStep(); });
            sheet.head.addView(again, top(12));
            return;
        }
        int days = aiFound.size();
        // 6.28 (critique P2-8: "60 days" is a count, not an answer): the soonest first, how many more under it
        OneShot.Found first = null;
        for (OneShot.Found f : aiFound) if (first == null || f.timeMs < first.timeMs) first = f;
        if (first == null) sheet.head.addView(Ui.bookTitle(this, p, "No day found"));
        else {
            String hl = "Soonest · " + Fmt.whenShort(this, first.timeMs, tz);
            TextView h = Ui.bookTitle(this, p, hl, Ui.timeIn(hl));
            h.setContentDescription(hl + (days > 1 ? ", and " + (days - 1) + " more days" : ""));
            sheet.head.addView(h);
            if (days > 1) sheet.head.addView(Ui.text(this, "and " + (days - 1) + (days == 2 ? " more day" : " more days"), 14, 500, p.muted), top(2));
        }
        LinearLayout saidRow = new LinearLayout(this);     // 6.41: what was understood, with the way back to it, as on Where to stand
        saidRow.setGravity(Gravity.CENTER_VERTICAL);
        saidRow.addView(note(Ui.Icon.INFO, w.said), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView change = Ui.smallButton(this, p, "Change");
        change.setContentDescription("Change it by asking");
        change.setOnClickListener(v -> { flow.go(Flow.DESCRIBE); enterStep(); });
        LinearLayout.LayoutParams chl = new LinearLayout.LayoutParams(-2, -2);
        chl.setMarginStart(Ui.dp(this, 8));
        saidRow.addView(change, chl);
        sheet.head.addView(saidRow, top(6));
        if (aiLeftOut > 0) sheet.head.addView(note(Ui.Icon.WARNING, aiLeftOut + (aiLeftOut == 1 ? " day" : " days")
                + " left out: its spot is on water, inside a building or behind one"), top(4));
        if (days == 0) {
            String why = w.mode == OneShot.BETWEEN
                    ? "From where the " + (w.moon ? "moon" : "sun") + " is, the two stand nearly behind each other, or the gap needs you farther than "
                    + Fmt.distance(w.maxDist()) + ". Try a wider lens, another light, or a drone."
                    : "The moon is never up and in the frame with the " + (w.moon ? "moon" : "sun") + " here with these lenses. Try a wider lens, or higher.";
            sheet.head.addView(note(Ui.Icon.WARNING, why).color(p.bad).size(13, 600), top(6));
        }
        // 6.41: the soonest, with the last step's own two keys (it was Next)
        if (first != null) {
            java.util.List<OneShot.Found> soonest = null;
            for (java.util.List<OneShot.Found> run : aiRuns) if (run.get(0).timeMs == first.timeMs) soonest = run;
            final java.util.List<OneShot.Found> run = soonest;
            LinearLayout keys = new LinearLayout(this);
            TextView see = Ui.button(this, p, "Open the viewfinder", true);
            see.setContentDescription("Open the viewfinder: the soonest, " + Fmt.when(this, first.timeMs, tz));
            see.setOnClickListener(v -> { openRun(run); if (flow.current() == Flow.SHOT) showFrame(run.get(0).timeMs); });
            keys.addView(see, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView save = Ui.button(this, p, "Save", false);
            save.setContentDescription("Save the soonest");
            save.setOnClickListener(v -> { openRun(run); if (flow.current() == Flow.SHOT && savedShot() == null) saveShot(true); });
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.setMarginStart(Ui.dp(this, 8));
            keys.addView(save, sl);
            sheet.head.addView(keys, top(12));
        }
        sheet.setMoreWords("Pull up for every day");

        Calendar cal = Calendar.getInstance(tz);
        int lastMonth = -1;
        for (java.util.List<OneShot.Found> run : aiRuns) {
            OneShot.Found a = run.get(0), z = run.get(run.size() - 1);
            cal.setTimeInMillis(a.timeMs);
            int month = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH);
            if (month != lastMonth) {
                lastMonth = month;
                TextView m = Ui.text(this, String.format(Locale.getDefault(), "%1$tB %1$tY", cal), 13, 600, p.muted);
                sheet.body.addView(m, top(14));
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            String when = run.size() == 1 ? Fmt.day(this, a.timeMs, tz)
                    : Fmt.days(this, a.timeMs, z.timeMs, tz) + " · " + run.size() + " days";
            String side = Fmt.side(w.moon, a.rises, a.alt);
            TextView t1 = Ui.text(this, when, 16, 600, p.text);
            TextView t2 = Ui.text(this, side + " · " + Fmt.time(this, a.timeMs, tz) + " · " + Fmt.up(a.alt)
                    + " · Distance " + Fmt.distance(a.dist) + " · " + Math.round(a.focal) + " mm"
                    + (w.mode == OneShot.TOGETHER ? " · moon " + Math.round(a.lit * 100) + "% lit" : ""), 13.5f, 400, p.muted);
            row.addView(t1);
            row.addView(t2);
            row.setClickable(true);
            row.setContentDescription(when + ", " + side);
            row.setOnClickListener(v -> openRun(run));
            View rule = new View(this);
            rule.setBackgroundColor(p.line);
            sheet.body.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1))));
            sheet.body.addView(row);
        }
    }

    /** 6.39: Describe it was opened from the question's box: the keyboard comes up at once. */
    private boolean typeNow;

    private void renderAsk() {
        sheet.setPullable(false);
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), insetBottom + Ui.dp(this, 8));
        sheet.head.addView(Ui.bookTitle(this, p, "What do you have in mind?"));
        String b = flow.moon ? "moon" : "sun";
        Object[][] rows = {
                {Ui.Icon.TOOL_PLAN, "Describe it", "\u201cSunset behind Big Ben\u201d", Flow.AI, Flow.DESCRIBE, Tutorial.Kind.DESCRIBE},
                {Ui.Icon.TOOL_FIND, "A subject", "A building, a peak or a tree.", Flow.FIND, Flow.SUBJECT, Tutorial.Kind.FIND},
                {Ui.Icon.TOOL_LINE, "A street", "When the " + b + " sits right down a street.", Flow.LINE, Flow.SUBJECT, Tutorial.Kind.LINE},
                {Ui.Icon.LOCATE, "Where I'll stand", "Look from a spot you already know.", Flow.STAND, Flow.YOU, Tutorial.Kind.STAND},
        };
        for (Object[] r : rows) {
            boolean say = (Integer) r[3] == Flow.AI;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(say ? Ui.dp(this, 12) : 0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            // 6.39: the first answer is a box to write in (a tap opens it with the keyboard up): the quickest way for
            // everyone (Ali scored it lowest in every run) looks like what it is; the other three are ways in under it
            if (say) row.setBackground(Ui.shape(this, p.panel, p.muted, 14, false));
            row.setClickable(true);
            row.setContentDescription((String) r[1]);
            android.widget.ImageView ic = new android.widget.ImageView(this);
            ic.setImageDrawable(Ui.icon(this, (Ui.Icon) r[0], p.accent));
            row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
            LinearLayout words = new LinearLayout(this);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(Ui.text(this, (String) r[1], 17, 600, p.text));
            TextView line = Ui.text(this, (String) r[2], 13.5f, 400, p.muted);
            line.setMaxLines(2);
            words.addView(line);
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
            wl.setMarginStart(Ui.dp(this, 14));
            row.addView(words, wl);
            int tool = (Integer) r[3], step = (Integer) r[4];
            row.setOnClickListener(v -> {
                typeNow = say;
                branchTo(tool, step);
                // 6.40 (audit: a step with nothing on it but "Search a place / Tap the map" came first): the search is up at
                // once; the map is its first row, and Back from it is that step
                if ((tool == Flow.FIND || tool == Flow.LINE) && subject == null) showSearch();
            });
            // 6.11 (owner, the empty end of each row circled: "make the wiki icon for each"): the row's own guide. 6.40 (audit:
            // nine things to press here): it steps aside once a shot was saved this way (it is in Settings, Guides), and
            // only Home's Take the tour glows
            if (!prefs.getBoolean("path_saved_" + tool, false)) {
                Tutorial.Kind kind = (Tutorial.Kind) r[5];
                Ui.IconButton guide = new Ui.IconButton(this, p, Ui.Icon.GUIDE, "Guide: " + r[1]).small();
                guide.setOnClickListener(v -> showTutorial(kind));
                row.addView(guide, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
            }
            if (say) {
                sheet.head.addView(row, top(12));
                sheet.head.addView(Ui.text(this, "Or step by step", 14, 600, p.muted), top(16));
                continue;
            }
            View rule = new View(this);
            rule.setBackgroundColor(p.line);
            sheet.head.addView(rule, top(8));
            rule.getLayoutParams().height = Math.max(1, Ui.dp(this, 1));
            sheet.head.addView(row);
        }
        // 6.53 (owner: "recalculate the shot based on the photo I have taken"): a way in that starts from a picture
        View line = new View(this);
        line.setBackgroundColor(p.line);
        sheet.head.addView(line, top(8));
        line.getLayoutParams().height = Math.max(1, Ui.dp(this, 1));
        LinearLayout photo = new LinearLayout(this);
        photo.setGravity(Gravity.CENTER_VERTICAL);
        photo.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        photo.setClickable(true);
        Ui.pressable(photo);
        photo.setContentDescription("From a photo");
        android.widget.ImageView pi = new android.widget.ImageView(this);
        pi.setImageDrawable(Ui.icon(this, Ui.Icon.PHOTO, p.accent));
        photo.addView(pi, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        LinearLayout pw = new LinearLayout(this);
        pw.setOrientation(LinearLayout.VERTICAL);
        pw.addView(Ui.text(this, "From a photo", 17, 600, p.text));
        pw.addView(Ui.text(this, "Take a photo you have again, another day.", 13.5f, 400, p.muted));
        LinearLayout.LayoutParams pwl = new LinearLayout.LayoutParams(0, -2, 1f);
        pwl.setMarginStart(Ui.dp(this, 14));
        photo.addView(pw, pwl);
        photo.setOnClickListener(v -> readPhoto());
        sheet.head.addView(photo);
        // 6.11 (owner: "a step by step tour for the user to make his first shots"): one quiet row under the four.
        // 6.28 (critique P3-11): only until Home's Take the tour has been pressed or a tour ended; then it is Home's
        if (prefs.getBoolean("tour_seen", false) || prefs.getBoolean("tour_done", false)) return;
        View rule = new View(this);
        rule.setBackgroundColor(p.line);
        sheet.head.addView(rule, top(8));
        rule.getLayoutParams().height = Math.max(1, Ui.dp(this, 1));
        LinearLayout take = new LinearLayout(this);
        take.setGravity(Gravity.CENTER_VERTICAL);
        take.setMinimumHeight(Ui.dp(this, 48));
        take.setPadding(0, Ui.dp(this, 6), 0, 0);
        take.setClickable(true);
        take.setContentDescription("Take the tour: your first shot, step by step");
        android.widget.ImageView ti = new android.widget.ImageView(this);
        ti.setImageDrawable(Ui.icon(this, Ui.Icon.PLAY, p.accent));
        take.addView(ti, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        TextView tw = Ui.text(this, "New here? Take the tour.", 14, 500, p.accent);
        LinearLayout.LayoutParams twl = new LinearLayout.LayoutParams(0, -2, 1f);
        twl.setMarginStart(Ui.dp(this, 10));
        take.addView(tw, twl);
        take.setOnClickListener(v -> chooseTour());
        sheet.head.addView(take);
    }

    // ---- 6.11: the first-shot tours ----

    /** Which tour: a short list, each a way in, with what it ends on. */
    private void chooseTour() {
        int[] colors = new int[Tour.NAMES.length];
        java.util.Arrays.fill(colors, p.accent);
        PickSheet.open(this, p, "Your first shot: a guided tour", Tour.NAMES, Tour.LINES, null, Tour.ICONS, colors, -1,
                this::startTour);
    }

    /** Starts a tour from Home or the Shot planner's question (anywhere else, Home first). */
    void startTour(int which) {
        if (tour != null) root.removeView(tour);
        tour = null;
        closeTutorial();
        closeSettings();
        closePeople();
        closeTrip();
        if (flow.tool != Flow.HOME && flow.tool != Flow.ONE) {
            flow.tool = Flow.HOME;
            enterStep();
        }
        tour = new Tour(this, p, root, tourHost, which, flow.moon);
        tour.setInsets(insetTop, navBottom());
        root.addView(tour, new FrameLayout.LayoutParams(-1, -1));
        updateTabs();
    }

    Tour tourForTest() { return tour; }

    private final Tour.Host tourHost = new Tour.Host() {
        @Override public int tool() { return flow.tool; }
        @Override public int step() { return flow.current(); }
        @Override public boolean hasYou() { return you != null; }
        @Override public boolean hasSubject() { return subject != null; }
        @Override public boolean frameOpen() { return frame != null; }
        @Override public int saves() { return savesMade; }
        @Override public boolean covered() {
            if (search != null || tutorial != null || settings != null || people != null || trip != null || planner != null
                    || welcome != null) return true;
            android.view.ViewGroup content = findViewById(android.R.id.content);
            for (int i = 0; content != null && i < content.getChildCount(); i++) {
                if (content.getChildAt(i) instanceof PickSheet) return true;
            }
            return false;
        }
        @Override public void tourEnded(boolean finished) {
            tour = null;
            prefs.edit().putBoolean("tour_done", true).apply();
            if (finished) say("Tour done. Plan your next shot from Home: Shot planner, or the Trip planner.");
        }
    };

    /** 6.1, Where I'll stand: the viewfinder from your spot, no subject; drag turns, the day row goes through the year. */
    /** 6.19: Where I'll stand has a subject of its own, searched for (owner: "a possibility to search for subject"). */
    private boolean standTarget() { return prefs.getBoolean("stand_target", false); }

    private void setStandTarget(boolean on) { prefs.edit().putBoolean("stand_target", on).apply(); }

    private void showStandFrame() {
        if (frame != null || you == null) return;
        if (standTarget() && subject != null) {     // 6.19: the view turns to the subject searched for, and can line up
            FrameScreen.Line l = new FrameScreen.Line();
            l.youLat = you.getLatitude();
            l.youLon = you.getLongitude();
            l.subLat = subject.getLatitude();
            l.subLon = subject.getLongitude();
            l.height = shotHeight();
            l.kind = subjectKind;
            l.name = subjectName != null ? subjectName : "Your subject";
            l.roam = true;
            l.tz = tz;
            l.moon = flow.moon;
            long t = cursorMs > 0 ? cursorMs : System.currentTimeMillis();
            frame = new FrameScreen(this, this, l, t, focal, portrait);
            frame.setInsets(insetTop, insetBottom);
            root.addView(frame, new FrameLayout.LayoutParams(-1, -1));
            pageIn(frame, PAGE_UP);
            setupWindow();
            hideSnack.run();
            guideOnce(Tutorial.Kind.FRAME);
            return;
        }
        double[] pos = flow.moon ? Astro.moon(cursorMs > 0 ? cursorMs : System.currentTimeMillis(), you.getLatitude(), you.getLongitude())
                : Astro.sun(cursorMs > 0 ? cursorMs : System.currentTimeMillis(), you.getLatitude(), you.getLongitude());
        double aimAz = pos[1] > -6 ? pos[0] : (flow.moon ? 180 : 270);
        double[] far = Astro.destination(you.getLatitude(), you.getLongitude(), aimAz, 1000);
        FrameScreen.Line l = new FrameScreen.Line();
        l.youLat = you.getLatitude();
        l.youLon = you.getLongitude();
        l.subLat = far[0];
        l.subLon = far[1];
        l.free = true;
        l.roam = true;
        l.name = "Your spot";
        l.tz = tz;
        l.moon = flow.moon;
        long t = cursorMs > 0 ? cursorMs : System.currentTimeMillis();
        frame = new FrameScreen(this, this, l, t, focal, portrait);
        frame.setInsets(insetTop, insetBottom);
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1));
        pageIn(frame, PAGE_UP);
        setupWindow();
        hideSnack.run();
        guideOnce(Tutorial.Kind.FRAME);
    }

    private void renderStep() {
        switch (flow.current()) {
            case Flow.YOU: renderPlace(true); break;
            case Flow.SUBJECT: renderPlace(false); break;
            case Flow.WHEN: if (you != null && subject != null) renderLine(); break;
            case Flow.SHOT: if (you != null && subject != null) renderShot(); break;
            case Flow.COMPOSE: renderPlace(false); break;
            case Flow.SPOTS: if (subject != null) renderSpots(); break;
            case Flow.SUN: if (subject != null) renderFindSun(); break;
            case Flow.HERE: renderNow(); break;
            case Flow.ASK: renderAsk(); break;
            case Flow.DESCRIBE: renderDescribe(); break;
            case Flow.FOUND: renderFound(); break;
            case Flow.LOOK: renderLook(); break;
            default: break;
        }
    }

    /**
     * 6.32 (owner: "for Where I'll stand, split where I stand first, then an option to choose a subject or look freely"):
     * the second step. A subject (tapped on the map, held, or searched for) turns the view to it and gives its lined-up
     * moments; Look freely opens the view from the spot with nothing to line up.
     */
    private void renderLook() {
        sheet.setPullable(false);
        sheet.setHalfShare(0.47f);
        if (!(standTarget() && subject != null)) subject = null;   // a view saved earlier is no subject
        boolean has = subject != null;
        sheet.head.addView(Ui.bookTitle(this, p, "What will you look at?", "look"));
        sheet.head.addView(note(Ui.Icon.INFO, has ? "Drag it to move it. Next turns the view to it."
                : "A subject to line up with, or look round freely."), top(6));
        String b = flow.moon ? "moon" : "sun";
        Object[][] rows = {
                {Ui.Icon.TOOL_FIND, has ? "Look at: " + (subjectName != null ? subjectName : "your subject") : "A subject",
                        has ? "Tap to choose another." : "A building, a peak or a tree. The " + b + " lines up with it.",
                        "subject"},
                {Ui.Icon.VIEWFINDER, "Look freely", "Turn and look round from your spot.", "free"},
        };
        for (Object[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            row.setMinimumHeight(Ui.dp(this, 56));
            row.setClickable(true);
            row.setContentDescription((String) r[1]);
            Ui.asButton(row);
            android.widget.ImageView ic = new android.widget.ImageView(this);
            ic.setImageDrawable(Ui.icon(this, (Ui.Icon) r[0], p.accent));
            row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
            LinearLayout words = new LinearLayout(this);
            words.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.text(this, (String) r[1], 17, 600, p.text);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(name);
            TextView line = Ui.text(this, (String) r[2], 13.5f, 400, p.muted);
            line.setMaxLines(2);
            words.addView(line);
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
            wl.setMarginStart(Ui.dp(this, 14));
            row.addView(words, wl);
            if ("subject".equals(r[3])) {
                row.setOnClickListener(v -> showSearch(true));   // 6.41: the search, with Tap the map instead, as every other step
                if (has) {
                    Ui.IconButton clear = new Ui.IconButton(this, p, Ui.Icon.CLOSE, "Look at nothing").small();
                    clear.setOnClickListener(v -> {
                        subject = null;
                        subjectName = null;
                        setStandTarget(false);
                        mapLineId = MAP_LINE;
                        saveState();
                        refresh();
                    });
                    row.addView(clear, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
                } else {
                    android.widget.ImageView chev = new android.widget.ImageView(this);
                    chev.setImageDrawable(Ui.icon(this, Ui.Icon.CHEV_RIGHT, p.muted));
                    row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
                }
            } else {
                row.setOnClickListener(v -> {
                    subject = null;                    // looking freely: nothing to line up with
                    subjectName = null;
                    setStandTarget(false);
                    mapLineId = MAP_LINE;
                    saveState();
                    showStandFrame();
                });
                android.widget.ImageView chev = new android.widget.ImageView(this);
                chev.setImageDrawable(Ui.icon(this, Ui.Icon.CHEV_RIGHT, p.muted));
                row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
            }
            View rule = new View(this);
            rule.setBackgroundColor(p.line);
            sheet.head.addView(rule, top(8));
            rule.getLayoutParams().height = Math.max(1, Ui.dp(this, 1));
            sheet.head.addView(row);
        }
        if (has) {
            TextView next = Ui.button(this, p, "Next", true);
            next.setOnClickListener(v -> nextStep());
            sheet.head.addView(next, top(12));
        }
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), insetBottom + Ui.dp(this, 8));
    }

    /** The steps that place a point: one question, how to answer it, and Next once it is answered. */
    /** 6.37: the street under a point, kept by ~11 m: "" asked and none named; absent, not known yet. */
    private final java.util.HashMap<String, String> roads = new java.util.HashMap<>();
    private final java.util.HashSet<String> roadsAsked = new java.util.HashSet<>();

    private String roadAt(GeoPoint g) {
        String k = String.format(Locale.US, "%.4f,%.4f", g.getLatitude(), g.getLongitude());
        if (roads.containsKey(k)) return roads.get(k);
        if (Heights.enabled && roadsAsked.add(k))          // a network lookup, off in the screen tests as the ground's
            Places.road(g.getLatitude(), g.getLongitude(), r -> {
                roads.put(k, r == null ? "" : r);
                if (flow.tool == Flow.LINE && frame == null && !isFinishing()
                        && (flow.current() == Flow.YOU || flow.current() == Flow.WHEN)) buildSheet();
            });
        return null;
    }

    /** For the tests: the street a point is on, as the map would say. */
    void setRoad(GeoPoint g, String name) {
        roads.put(String.format(Locale.US, "%.4f,%.4f", g.getLatitude(), g.getLongitude()), name);
    }

    /**
     * 6.37 (Ali, 6.36.0: "Use my location" put You 2.1 km from Oxford Street, on another street, and nothing said so):
     * on A street, when where you stand and the far end are on two streets, the words that say so; else null.
     */
    private String offStreet() {
        if (flow.tool != Flow.LINE || you == null || subject == null) return null;
        if (Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude()) < 120) return null;
        String far = roadAt(subject), here = roadAt(you);
        if (far == null || here == null || far.isEmpty() || here.isEmpty() || Places.sameRoad(far, here)) return null;
        return "You are on " + here + ", not " + far + ". Stand on " + far + ", looking down it.";
    }

    private void renderPlace(boolean youStep) {
        showSearchRow();
        sheet.setPullable(false);
        sheet.setHalfShare(0.47f);
        GeoPoint pt = youStep ? you : subject;
        boolean line = flow.tool == Flow.LINE;
        String b = flow.moon ? "moon" : "sun";
        // 3.24 (owner: "align a street line, not a subject"): Line up a street asks for the far end of a street
        // 6.40 (audit: "it is on the map" was said four times, in the title, the note, the label and the map key)
        boolean both = you != null && subject != null;
        double lineM = both ? Astro.distance(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude()) : 0;
        String lineDir = both ? Math.round(lineBearing()) % 360 + "° " + Astro.compass(lineBearing()) : "";
        String title = pt == null ? (youStep ? "Where will you stand?" : line ? "Which street?" : "What do you want to photograph?")
                : youStep ? (both ? "You stand " + Fmt.distance(lineM) + " from " + (subjectName != null ? subjectName : line ? "the far end" : "your subject") : "Your spot")
                : line ? (subjectName != null ? "Your street: " + subjectName : "The street's far end")
                : subjectName != null ? "Your subject: " + subjectName : "Your subject";
        if (p.readoutLike() && pt != null) {
            // Readout (3.7): the point named large on the graphite panel; the line's numbers under it.
            LinearLayout r = Ui.readout(this, p);
            r.addView(Ui.readoutLabel(this, p, youStep ? "Your spot" : line ? "The far end" : "Your subject"));
            TextView big = Ui.text(this, youStep ? (both ? Fmt.distance(lineM) + " away" : "On the map") : subjectName != null ? subjectName : "On the map",
                    24, 600, p.readoutText);
            big.setLetterSpacing(-0.02f);
            big.setMaxLines(2);
            big.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = Ui.dp(this, 4);
            r.addView(big, bl);
            if (both) {
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
                cl.topMargin = Ui.dp(this, 12);
                double hgt = heightNow();
                r.addView(Ui.cells(this, p, new String[][]{{Fmt.distance(lineM), "the line"}, {lineDir, "bearing"},
                        line ? new String[]{Astro.compass(lineBearing()), "it points"}
                                : new String[]{hgt > 0 ? Fmt.height(hgt) : "Not set", "subject's height"}}), cl);
            }
            r.setContentDescription(title);
            sheet.head.addView(r);
        } else {
            LinearLayout head = new LinearLayout(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(Ui.bookTitle(this, p, title, "subject", "street", "stand", "spot"), new LinearLayout.LayoutParams(0, -2, 1f));
            if (pt != null) head.addView(moreKey(), new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
            sheet.head.addView(head);
        }
        // 3.8: the subject first in both tools, then where you stand (owner: "inconsistent").
        if (flow.tool == Flow.STAND && !(standTarget() && subject != null)) subject = null;   // a view saved earlier is no subject
        // 6.40: with a point, only what cannot be guessed; without one, only where its two keys do not say it
        if (pt != null) sheet.head.addView(note(Ui.Icon.MOVE, "Drag the pin to move it."), top(6));
        else if (line) sheet.head.addView(note(Ui.Icon.INFO, youStep ? "On the street, with a view down it." : "By name, both its ends go on the map."), top(6));
        String off = youStep ? offStreet() : null;
        if (off != null) sheet.head.addView(note(Ui.Icon.WARNING, off).color(p.bad), top(4));
        if (pt == null) {
            // 6.32 (owner: "when choosing a subject, search for it or pin in map"): the two ways. 6.39: both on the sheet at
            // once (the key opened a list with the same two), in place of a Next that could do nothing yet; the bar's own
            // search row steps aside while this one shows
            LinearLayout ways = new LinearLayout(this);
            TextView find = Ui.button(this, p, youStep ? "Use my location" : "Search a place", true);
            find.setContentDescription(youStep ? "Use my location" : "Search a place");
            find.setOnClickListener(v -> {
                if (!youStep) {
                    showSearch();
                    return;
                }
                pendingSetYou = true;
                locate(true);
            });
            ways.addView(find, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView tap = Ui.button(this, p, "Tap the map", false);
            tap.setOnClickListener(v -> askTap());
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(Ui.dp(this, 8));
            ways.addView(tap, tl);
            sheet.head.addView(ways, top(14));
            sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), insetBottom + Ui.dp(this, 8));
            return;
        }
        if (!youStep && subject != null && !line) {
            // 3.10 (owner: "ask what target"): what the subject is gives its height; a person is not a tower.
            // 5.13 (owner: "it should be in the same menu, unless I change the height"): the chosen line says the height
            // the app uses and where it came from (the map's, a guess for a building, as you set it); the others, a
            // kind's usual; the last row sets a height of your own.
            sheet.head.addView(Ui.dropdown(this, p, "What is it?", kindNames(), kindNow(), this::pickKind), top(12));
            sheet.head.addView(tallRow(), top(4));    // 6.58: how tall, on its own
        }
        TextView next = Ui.button(this, p, "Next", true);
        next.setOnClickListener(v -> nextStep());
        sheet.head.addView(next, top(14));
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), insetBottom + Ui.dp(this, 8));
    }

    private String[] kindNames() {
        int n = FrameMath.KINDS.length;
        String[] names = new String[n + 2];
        for (int i = 0; i < n; i++) names[i] = FrameMath.KINDS[i] + " · about " + Fmt.height(FrameMath.KIND_HEIGHTS[i]);
        names[subjectKind] = FrameMath.KINDS[subjectKind] + " · " + kindHeightWords();
        names[n] = "Set the height\u2026 (keeps what it is)";
        names[n + 1] = "Line of sight only (no height)";      // 6.26 (owner): a clear choice
        return names;
    }

    private int kindNow() { return H_NONE.equals(heightFrom) ? FrameMath.KINDS.length + 1 : subjectKind; }

    /** What the subject is, picked on Your subject or on How you want it (6.40). */
    private void pickKind(int i) {
        int n = FrameMath.KINDS.length;
        if (i == n) {
            HeightDialog.show(this, p, H_NONE.equals(heightFrom) ? 0 : heightNow(), subjectKind, false, (h, k) -> {
                subjectHeight(h, k);
                kindPicked();
            });
            return;
        }
        if (i == n + 1) subjectHeight(0, subjectKind);
        else if (i == 5 && flow.tool != Flow.LINE && !H_YOU.equals(heightFrom)) {
            // 6.58: a peak's height is read from the land round it, not a usual 300 m on top of its summit
            lookUpPeak(subject, Double.NaN, true);
        } else {
            boolean keep = H_YOU.equals(heightFrom) || H_MAP.equals(heightFrom) && subjectKind != 5;
            // 6.58 (owner: "make it possible to change type and change height separately"): a height you set, or the map's,
            // stays when only what it is changes; a usual height follows the kind
            subjectKind = i;
            if (!keep) {
                subjectHeight = FrameMath.KIND_HEIGHTS[i];
                heightFrom = H_KIND;
            }
            saveState();
            keepHeightOnSaved();
        }
        kindPicked();
    }

    private void kindPicked() {
        saveFind();
        if (flow.current() == Flow.SUN && (findChosen || findMore)) findChanged();   // the distances follow the height
        else buildSheet();
    }

    /** 6.40: on How you want it, what the subject is and how tall. 6.58 (owner: "change type and change height
     *  separately"): two quiet rows, each with its own Change. */
    private View heightRow() {
        LinearLayout both = new LinearLayout(this);
        both.setOrientation(LinearLayout.VERTICAL);
        boolean none = kindNow() > FrameMath.KINDS.length;
        both.addView(quietRow(Ui.Icon.INFO, none ? "Line of sight only" : "What it is: " + FrameMath.KINDS[subjectKind], "What is it?",
                v -> PickSheet.open(this, p, "What is it?", kindNames(), null, kindNow(), this::pickKind)));
        if (!none) both.addView(tallRow());
        return both;
    }

    /** How tall the subject is and where that came from, with Change: the height alone, what it is kept (6.58). */
    private View tallRow() {
        String said = H_NONE.equals(heightFrom) ? "none: a line of sight only" : kindHeightWords().replace(" (no height mapped)", "");
        return quietRow(Ui.Icon.HEIGHT, "How tall: " + said, "How tall?", v ->
                HeightDialog.show(this, p, H_NONE.equals(heightFrom) ? 0 : heightNow(), subjectKind, false, (h, k) -> {
                    subjectHeight(h, subjectKind);
                    kindPicked();
                }, false));
    }

    private View quietRow(Ui.Icon icon, String said, String what, View.OnClickListener tap) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 48));
        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageDrawable(Ui.icon(this, icon, p.muted));
        row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        TextView t = Ui.text(this, said, 14, 500, p.text);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(this, 8));
        row.addView(t, tl);
        row.addView(Ui.text(this, "Change", 14, 600, p.accent));
        row.setClickable(true);
        Ui.pressable(row);
        row.setContentDescription(what + ": " + said);
        row.setOnClickListener(tap);
        return row;
    }

    /**
     * 6.20 (owner: "allow me to save a spot, with a label, like office or observation deck"), in the three dots since 6.40:
     * a name for the step's point, then it is in the search's Your spots; once saved, its name renames or removes it.
     */
    private void mySpot(GeoPoint pt, MySpots.Spot mine) {
            if (mine == null) {
                MySpots.ask(this, p, null, name -> {
                    MySpots.add(this, name, pt.getLatitude(), pt.getLongitude());
                    say("Saved as " + name + ". It is in the search, under Your spots.");
                    buildSheet();
                });
                return;
            }
            new android.app.AlertDialog.Builder(this, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                    : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                    .setTitle(mine.name)
                    .setItems(new String[]{"Rename", "Remove"}, (d, w) -> {
                        if (w == 0) MySpots.ask(this, p, mine.name, name -> {
                            MySpots.rename(this, mine, name);
                            buildSheet();
                        });
                        else {
                            MySpots.remove(this, mine);
                            say("Removed " + mine.name + ".", "Undo", () -> {
                                MySpots.add(this, mine.name, mine.lat, mine.lon);
                                buildSheet();
                            });
                            buildSheet();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
    }

    // ---- Find the spot (3.24): the subject, where the sun should sit, and every spot and date on the map ----

    private static final String[] FIND_SITS = {"Horizon", "Middle", "On top"};
    private static final String[] FIND_FULL = Spots.FULL;          // 6.12: Full joins them
    private static final double[] FIND_FULL_LIT = Spots.FULL_LIT;
    // 3.24.1 (owner): "step 2 should be setting how you want the sun; distance should be a driven variable unless
    // fixed by the user; some settings are collapsed while others are not, which is confusing; the collapsed ones are
    // critical too". How you want the sun is its own step, every setting open; the sun's height drives the distance
    // (where it sits on the subject from there), unless the distance is fixed, which then drives the height.
    private int findSits = Spots.ON_TOP;         // Horizon, Middle, On top (behind the subject)
    // 3.24.3 (owner: "display possible distances, not only an arc: like a pie"; "the distance doesn't change on Auto";
    // "the lens doesn't change anything"): the sun's height is a range again, and every height in it is a spot nearer or
    // farther; the distances come from the lens range (Auto: the subject about a third of the picture) or are set (Fixed).
    private float findLo = 3, findHi = 8;        // the sun's heights asked, degrees up
    private boolean findFixed;                   // the distance range is set by the user
    private double findDMin = 100, findDMax = 1000;   // that range, metres
    private int findBehind;                      // 0 behind the subject, 1 behind you
    private int findLight;                       // Spots.ANY, SETS, RISES
    private int findFull = 1;                    // the moon: Any, Half or more, Nearly full, Full
    private int findSky;                         // 6.12, the moon: Any, Blue hour or darker, Dark (Spots.SKY)
    private boolean findBeside;                  // 6.12: the body beside the subject, not right behind it
    private float findLensLo = 14, findLensHi = 400;
    /**
     * 6.25 (review B1: a visit to the viewfinder on an upright phone saved "portrait", and How you want it then said "no
     * distance works" for what had worked): Find the spot's distances, lens and picture are worked out for the picture on
     * its side, always; the viewfinder's own way round never changes them.
     */
    private static final boolean FIND_PORTRAIT = false;
    /** 6.25: the soonest run passed over for its spot (on water, inside or behind a building), and why. */
    private Spots.Run findSkipped;
    private String findSkippedWhy = "";
    private boolean findLooking;                 // 6.43: the spot shown is no place to stand, and a later one is looked for
    /** 6.43 (a blind run picked four days one by one, all on water): the runs found to be no place to stand, and why. */
    private final java.util.Map<Spots.Run, String> findBad = new java.util.IdentityHashMap<>();

    private static String badWhy(int ground) {
        return ground == Ground.WATER ? "on water" : ground == Ground.BUILDING ? "inside a building" : "behind a building";
    }
    private boolean findPickAutoLater;           // 6.39: the run shown was picked for you after a sooner one was passed over
    private int findPick = -1;                   // the run picked (-1: the soonest)
    private volatile boolean findPickAuto;                // 5.15: the soonest was picked for you, not by a tap
    private java.util.List<Spots.Run> findRuns;  // null while worked out
    private String findKey = "";                 // what the runs were worked out for
    private int findGen, findGround = Ground.UNKNOWN;
    /** 6.25: the findGen of the search under way, or -1. */
    private int findWorking = -1;
    /** 4.9: a building between the picked spot and the subject that hides the part the shot is about, or null */
    private Buildings.Cover findCover;
    private boolean findFit;                     // the map is to fit the spots when they come

    private void loadFind() {
        findSits = Math.min(Spots.ON_TOP, prefs.getInt("find_sits", Spots.ON_TOP));   // 3.24's "a height" is On top now
        float alt = prefs.getFloat("find_alt", -1);       // 3.24.1's one height becomes a range round it
        findLo = prefs.getFloat("find_lo", alt >= 0 ? Math.max(0, alt - 2) : 3);
        findHi = prefs.getFloat("find_hi", alt >= 0 ? alt + 2 : 8);
        findFixed = prefs.getBoolean("find_fixed", false);
        findDMin = prefs.getFloat("find_dmin", 100);
        findDMax = prefs.getFloat("find_dmax", 1000);
        findBehind = prefs.getInt("find_behind", 0);
        findLight = prefs.getInt("find_light", Spots.ANY);
        findChosen = prefs.getBoolean("find_chosen", false);
        findLightHand = prefs.getBoolean("find_light_hand", false);
        findFull = Math.max(0, Math.min(FIND_FULL.length - 1, prefs.getInt("find_full", 1)));
        findSky = Math.max(0, Math.min(Spots.SKY.length - 1, prefs.getInt("find_sky", 0)));
        findBeside = prefs.getBoolean("find_beside", false);
        findLensLo = prefs.getFloat("find_lens_lo", 14);
        findLensHi = prefs.getFloat("find_lens_hi", 400);
    }

    private void saveFind() {
        prefs.edit().putInt("find_sits", findSits).putFloat("find_lo", findLo).putFloat("find_hi", findHi)
                .putBoolean("find_fixed", findFixed).putFloat("find_dmin", (float) findDMin).putFloat("find_dmax", (float) findDMax).putInt("find_behind", findBehind).putInt("find_light", findLight).putBoolean("find_chosen", findChosen).putBoolean("find_light_hand", findLightHand)
                .putInt("find_full", findFull).putInt("find_sky", findSky).putBoolean("find_beside", findBeside).putFloat("find_lens_lo", findLensLo).putFloat("find_lens_hi", findLensHi).apply();
    }

    /** Where the body sits as worked out: behind you, only a height (there is no subject's top to sit on). */
    private int findSitsNow() { return findBehind == 1 ? Spots.HEIGHT : findSits; }

    /** What is asked, for the sums: where it sits, the heights, and the distances (the lens's, or the user's). */
    private Spots.Ask findAsk() {
        Spots.Ask a = new Spots.Ask();
        a.behindYou = findBehind == 1;
        a.sits = findSits;
        a.height = heightNow();
        a.sunBelow = flow.moon ? Spots.SKY_SUN[findSky] : 90;
        a.beside = findBeside && !a.behindYou;
        a.width = FrameMath.KIND_WIDTHS[Math.max(0, Math.min(FrameMath.KIND_WIDTHS.length - 1, subjectKind))] * heightNow();
        if (!a.behindYou && findSits == Spots.HORIZON) {
            a.lo = FrameMath.LOWEST;
            a.hi = FrameMath.LOWEST + 1.5;
        } else {
            a.lo = findLo;
            a.hi = findHi;
        }
        if (findFixed) {
            a.dMin = findDMin;
            a.dMax = findDMax;
        } else {
            a.dMin = Spots.distanceForLens(heightNow(), findLensLo, FIND_PORTRAIT);
            a.dMax = Spots.distanceForLens(heightNow(), findLensHi, FIND_PORTRAIT);
        }
        return a;
    }

    /** The distances that can work, {near, far} (near > far: none), from the heights and the distance range. */
    private double[] findWorks() { return findAsk().works(); }

    /** "120 m to 480 m", or "no distance" when none works. */
    private String findDistances() {
        double[] w = findWorks();
        if (w[0] > w[1] + 1e-6) return "no distance";
        if (Math.abs(w[1] - w[0]) < 5) return Fmt.distance(w[0]);
        return Fmt.distance(w[0]) + " to " + Fmt.distance(w[1]);
    }

    /** The middle of the heights asked (3.25's side names read it: above 6°, "Afternoon" rather than "Sunset"). */
    private double findAlt() {
        Spots.Ask a = findAsk();
        return (a.lo + a.hi) / 2;
    }

    /**
     * 3.25 (phase 3 B-02), in 3.24.3's terms: no distance works for the heights asked (too high for the subject, or out of
     * the distance range). Next says why instead of going on to an empty map.
     */
    private boolean findTooHigh() {
        if (subject == null) return false;
        double[] w = findWorks();
        return w[0] > w[1] + 1e-6;
    }

    private String tooHighWords() {
        Spots.Ask a = findAsk();
        return "No distance works: the " + bodyWord() + "'s height puts you " + Fmt.distance(Spots.distanceFor(findSits, heightNow(), a.hi))
                + " to " + Fmt.distance(Spots.distanceFor(findSits, heightNow(), a.lo)) + " away. Widen the height, the lens or the distance.";
    }

    /** A distance in the middle of what works, for the picture of the choice. */
    private double findMidDistance() {
        double[] w = findWorks();
        if (w[0] > w[1]) return w[0];
        return Math.sqrt(Math.max(1, w[0]) * Math.max(1, w[1]));
    }

    /** 6.12: the moon's own terms in words, " with the moon full, in a dark sky", or "". */
    private String moonTerms() {
        if (!flow.moon || findFull == 0 && findSky == 0) return "";
        String full = findFull == 0 ? "" : " with the moon " + FIND_FULL[findFull].toLowerCase(Locale.ROOT)
                .replace("half or more", "half lit or more");
        String sky = findSky == 0 ? "" : (full.isEmpty() ? " in " : ", in ") + (findSky == 1 ? "the blue hour or darker" : "a dark sky");
        return full + sky;
    }

    /** 6.39: the choice as a sentence, with no number: "Sunset, on the horizon behind Big Ben." */
    private String findPlain() {
        String it = subjectName == null || subjectName.isEmpty() ? "the subject" : subjectName, b = bodyWord();
        Spots.Ask a = findAsk();
        String how = a.behindYou ? "behind you, lighting " + it
                : a.beside ? "just beside " + it
                : findSits == Spots.HORIZON ? "on the horizon behind " + it
                : findSits == Spots.MIDDLE ? "right behind " + it : "just above the top of " + it;
        return (findLight == Spots.ANY ? "The " + b + " " : findSideName(findLight == Spots.RISES) + ": the " + b + " ") + how + ".";
    }

    /** "Just on top of the subject, 3° to 8°\u00A0up · Distance 120 m to 480 m": the choice in one line. */
    private String findSummary() { return findSummary(true); }

    /** @param dist whether the distances are said too (not where the answer above already says one) */
    private String findSummary(boolean dist) {
        Spots.Ask a = findAsk();
        String where = a.behindYou ? "Behind you" : a.beside ? (findSits == Spots.HORIZON ? "On the horizon beside the subject"
                : findSits == Spots.MIDDLE ? "Beside the subject's middle" : "Beside the subject's top")
                : findSits == Spots.HORIZON ? "On the horizon behind the subject"
                : findSits == Spots.MIDDLE ? "Middle of the subject" : "On top of the subject";
        String up = !a.behindYou && findSits == Spots.HORIZON ? "" : dist ? ", " + heightRange(a.lo, a.hi).toLowerCase(Locale.ROOT)
                : " · " + Math.round(a.lo) + "° to " + Math.round(a.hi) + "°";
        // 6.15.1 (first-use review: "Distance no distance" in red): said as it is
        // 6.38 (Ali: Sunset behind read "On the horizon behind the subject": no sunset in it): the side of the day first
        String side = findLight == Spots.ANY ? "" : findSideName(findLight == Spots.RISES) + " · ";
        if (!side.isEmpty()) where = where.substring(0, 1).toLowerCase(Locale.ROOT) + where.substring(1);
        return side + where + up + (!dist ? "" : findTooHigh() ? " · no distance works" : " · Distance " + findDistances());
    }

    private static String heightRange(double lo, double hi) {
        return Fmt.heights(lo, hi);          // 5.0: in words first ("Low · 3° to 6°")
    }

    /** "14 to 135 mm (0.6x to 5.6x)", "70 mm (2.9x)", or "Any lens". */
    private String lensRangeWords() {
        if (findLensLo <= 14 && findLensHi >= 400) return "Any lens";
        return lensRange(findLensLo, findLensHi) + " (" + Spots.phoneZoom(findLensLo)
                + (Math.round(findLensLo) == Math.round(findLensHi) ? "" : " to " + Spots.phoneZoom(findLensHi)) + ")";
    }

    /**
     * 4.28.2 (owner: "when I come from the planner with the dates defined, I expect the spots to be limited to the dates"):
     * the days Find the spot looks at, {from, days}: the trip's days (from now on) when Plan it opened it from a trip's To
     * plan, else the coming year. Null when the trip's days are all past.
     */
    private long[] findWindow() {
        long now = System.currentTimeMillis();
        Trip.TripDef t = todoTrip();
        if (t == null) {                           // 5.12: the days chosen on How you want it
            long[] w = Window.of(this, Window.get(this, Window.FIND), now);
            return w[1] <= 0 ? null : w;
        }
        long end = t.start + t.days * Spots.DAY;
        if (end <= now) return null;
        long from = Math.max(t.start, now);
        return new long[]{from, Math.max(1, (end - from + Spots.DAY - 1) / Spots.DAY), end};
    }

    /** The spots before a moment (the trip's end). */
    private static java.util.List<Spots.Spot> before(java.util.List<Spots.Spot> in, long until) {
        java.util.List<Spots.Spot> out = new java.util.ArrayList<>();
        for (Spots.Spot s : in) if (s.timeMs < until) out.add(s);
        return out;
    }

    /** The trip whose To plan opened this Find the spot, or null. */
    private Trip.TripDef todoTrip() {
        if (fromTodo == null || flow.tool != Flow.FIND) return null;
        for (Trip.TripDef t : Trip.loadTrips(this)) if (t.id.equals(fromTodo)) return t;
        return null;
    }

    /** "for the coming year", or "on your trip, Mar 7 to 11". */
    private String findWhenWords() {
        Trip.TripDef t = todoTrip();
        if (t == null) {
            String v = Window.get(this, Window.FIND);
            String l = Window.label(this, v, tz);
            return v.startsWith("trip:") || v.startsWith("dates:") ? l : v.isEmpty() ? "the coming year"
                    : "the " + l.toLowerCase(Locale.ROOT);
        }
        return "your trip, " + Fmt.days(this, t.start, t.start + (t.days - 1) * Spots.DAY, tz);
    }

    /** Works out every spot of the coming year in the background, if the choice changed. */
    private long findStarted;
    /** 6.15: while Where to stand works, its seconds are counted on screen. */
    private final Runnable findTick = () -> {
        if (findRuns == null && flow.current() == Flow.SPOTS && sheet != null) buildSheet();
    };

    private void computeSpots() {
        if (subject == null) return;
        final double lat = subject.getLatitude(), lon = subject.getLongitude();
        final Spots.Ask ask = findAsk();
        final boolean moon = flow.moon;
        final int light = findLight;
        final double minLit = moon ? FIND_FULL_LIT[findFull] : 0;
        String key = lat + "|" + lon + "|" + ask.sits + "|" + ask.behindYou + "|" + ask.height + "|" + Math.round(ask.lo * 100) + "|"
                + Math.round(ask.hi * 100) + "|" + Math.round(ask.dMin) + "|" + Math.round(ask.dMax) + "|" + moon + "|" + light + "|" + minLit + "|" + ask.sunBelow + "|" + ask.beside + "|" + Math.round(ask.width * 10)
                + "|" + Fmt.midnight(System.currentTimeMillis(), tz) + "|" + tz.getID() + "|" + fromTodo
                + "|" + Window.get(this, Window.FIND);
        // 6.25: the same days already being worked out are left to finish (the tick that counts the seconds rebuilds the sheet
        // every second, and each rebuild started them again: a search longer than a second never came back)
        if (key.equals(findKey) && (findRuns != null || findWorking == findGen)) return;
        findKey = key;
        final int g = ++findGen;
        findWorking = g;
        findStarted = System.currentTimeMillis();
        findRuns = null;
        findHandRun = null;
        findPick = -1;
        findGround = Ground.UNKNOWN;
        final long[] win = findWindow();
        final long from = win == null ? 0 : win[0];
        final int days = win == null ? 0 : (int) win[1];
        final long until = win == null ? 0 : win[2];
        final TimeZone zone = tz;
        new Thread(() -> {
            java.util.List<Spots.Run> out = new java.util.ArrayList<>();
            try {
                if (light != Spots.RISES && days > 0)
                    out.addAll(Spots.runs(before(Spots.find(moon, lat, lon, ask, false, from, days, minLit), until), 2, 14, zone));
                if (light != Spots.SETS && days > 0)
                    out.addAll(Spots.runs(before(Spots.find(moon, lat, lon, ask, true, from, days, minLit), until), 2, 14, zone));
            } catch (Throwable e) {      // 6.15: an Error too, or the step waited for ever
                CrashLog.caught(this, "computeSpots", e);
            }
            runOnUiThread(() -> {
                if (g != findGen || isFinishing()) return;
                findWorking = -1;
                findRuns = out;
                findSkipped = null;
                findBad.clear();
                findPickAutoLater = false;
                findPick = soonestRun();
                findPickAuto = true;
                // 6.47: Where to stand of a shot being changed opens on that shot's day, not the soonest
                if (findWant > System.currentTimeMillis()) for (int i = 0; i < out.size(); i++)
                    for (Spots.Spot s : out.get(i).days) if (Math.abs(s.timeMs - findWant) < Spots.DAY / 2) { findPick = i; findPickAuto = false; }
                checkFindGround();
                if (flow.current() == Flow.SPOTS) {
                    buildSheet();
                    if (findFit) {
                        findFit = false;
                        fitSpots();
                    }
                }
            });
        }).start();
    }

    private int soonestRun() {
        if (findRuns == null) return -1;
        int best = -1;
        for (int i = 0; i < findRuns.size(); i++)
            if (best < 0 || findRuns.get(i).first().timeMs < findRuns.get(best).first().timeMs) best = i;
        return best;
    }

    private Spots.Run pickedRun() {
        if (findRuns == null || findRuns.isEmpty()) return null;
        return findRuns.get(findPick >= 0 && findPick < findRuns.size() ? findPick : Math.max(0, soonestRun()));
    }

    /** On foot: is the picked spot on land? Read from the map's picture in the background (as Build the shot does). */
    private void checkFindGround() {
        final Spots.Run r = pickedRun();
        findGround = Ground.UNKNOWN;
        findCover = null;
        findLooking = false;
        if (r == null || drone || subject == null) return;
        final int g = findGen;
        final Spots.Spot shown = nextDay(r);
        final double sla = subject.getLatitude(), slo = subject.getLongitude(), h = heightNow();
        final int sits = findSitsNow() == Spots.HEIGHT ? Spots.HORIZON : findSitsNow();
        final Spots.Ask ask = findAsk();
        final boolean moon = flow.moon;
        final TimeZone zone = tz;
        new Thread(() -> {
            Object[] got = spotProblem(shown, sla, slo, h, sits);
            Spots.Spot clear = null;
            // 4.28.3 (owner, a 9 m building 4 m from the spot hid the minaret: "yes", step clear by itself): a spot on
            // water, inside a building or behind one tries others on the same line (nearer and farther; for On top and
            // Middle the day's other heights), as the AI planner does, and takes the first clear one
            if (bad((int) got[0], (Buildings.Cover) got[1])) {
                Planner.Idea idea = new Planner.Idea();
                idea.lat = sla;
                idea.lon = slo;
                idea.moon = moon;
                idea.height = h;
                idea.behindYou = ask.behindYou;
                idea.sits = ask.sits;
                idea.lo = ask.lo;
                idea.hi = ask.hi;
                try {
                    for (Spots.Spot alt : Planner.alternates(idea, ask, shown, zone)) {
                        Object[] o = spotProblem(alt, sla, slo, h, sits);
                        if (!bad((int) o[0], (Buildings.Cover) o[1])) {
                            clear = alt;
                            got = o;
                            break;
                        }
                    }
                } catch (RuntimeException e) {
                    CrashLog.caught(MainActivity.this, "find step clear", e);
                }
            }
            // 5.15 (owner: "a moon shot is still showing places on water"): when the soonest was picked for you and no
            // spot on its line is clear, the soonest run whose spot is on land is picked instead, and the bar says so
            int landRun = -1;
            final boolean auto = findPickAuto;
            final java.util.List<Spots.Run> runs = findRuns;
            if (auto && clear == null && bad((int) got[0], (Buildings.Cover) got[1]) && runs != null) {
                java.util.List<Spots.Run> order = new java.util.ArrayList<>(runs);
                order.sort((a, b) -> Long.compare(a.first().timeMs, b.first().timeMs));
                // 6.43 (a blind run, a full moon over the Thames: the first 24 were on water, and the search ended there with
                // "This spot is on water"): the whole year is looked through, and the page says it is still looking
                final int bk = (int) got[0];
                final Buildings.Cover bc = (Buildings.Cover) got[1];
                runOnUiThread(() -> {
                    if (g != findGen || pickedRun() != r || !findPickAuto || isFinishing()) return;
                    findGround = bk;
                    findCover = bc;
                    findLooking = true;
                    if (flow.current() == Flow.SPOTS) buildSheet();
                });
                long stop = System.currentTimeMillis() + 40_000;
                for (Spots.Run o : order) {
                    if (o == r) continue;
                    if (g != findGen || !findPickAuto || System.currentTimeMillis() > stop) break;
                    Object[] x = spotProblem(nextDay(o), sla, slo, h, sits);
                    if (!bad((int) x[0], (Buildings.Cover) x[1])) {
                        landRun = runs.indexOf(o);
                        break;
                    }
                    final String w = badWhy((int) x[0]);
                    runOnUiThread(() -> { if (g == findGen && findRuns == runs) findBad.put(o, w); });
                }
            }
            final int k = (int) got[0];
            final Buildings.Cover cover = (Buildings.Cover) got[1];
            final Spots.Spot moved = clear;
            final int other = landRun;
            runOnUiThread(() -> {
                if (g != findGen || pickedRun() != r || isFinishing()) return;
                boolean looked = findLooking;
                findLooking = false;
                if (bad(k, cover)) findBad.put(r, badWhy(k));
                if (other >= 0 && findPickAuto && findRuns == runs) {
                    String why = badWhy(k);
                    findPick = other;
                    findPickAuto = false;
                    findSkipped = r;                 // 6.25 (review B3): said on its row and under the head, not only in the bar
                    findSkippedWhy = why;
                    findPickAutoLater = true;
                    Spots.Run o = findRuns.get(other);
                    // round 1 (Ali: the head and the bar said it twice): the head names it (6.25); the bar only repeats
                    // what Describe it read, if anything
                    String said = withFindSaid("");
                    if (!said.trim().isEmpty()) sayOnSpots(said.trim());
                    checkFindGround();
                    if (flow.current() == Flow.SPOTS) {
                        buildSheet();
                        GeoPoint at = new GeoPoint(o.first().lat, o.first().lon);
                        map.view().post(() -> fit(at, subject));
                    }
                    return;
                }
                if (moved != null) {
                    int at = r.days.indexOf(shown);
                    if (at >= 0) r.days.set(at, moved);
                    // 6.39 (Ali, every run: "Moved 22 m along the line to a clear spot" explained nothing; nobody had seen
                    // the spot before): the spot shown is the clear one, and only what Describe it changed is said
                    String said = withFindSaid("").trim();
                    if (!said.isEmpty()) sayOnSpots(said);
                }
                findGround = k;
                findCover = cover;
                if (flow.current() == Flow.SPOTS && (looked || moved != null || (k != Ground.UNKNOWN && k != Ground.LAND) || cover != null)) {
                    buildSheet();
                    map.redraw();
                }
            });
        }).start();
    }

    private boolean coverIgnored(double lat, double lon) { return Buildings.ignored(this, lat, lon); }

    private void setCoverIgnored(boolean ignore) {
        if (subject != null) Buildings.setIgnored(this, subject.getLatitude(), subject.getLongitude(), ignore);
    }

    /** Ignore the building in the way for this subject, with Undo. */
    private void ignoreCover() {
        setCoverIgnored(true);
        findCover = null;
        buildSheet();
        map.redraw();
        say("Buildings in the way are ignored for this subject.", "Undo", () -> {
            setCoverIgnored(false);
            checkFindGround();
            buildSheet();
        });
    }

    private static boolean bad(int ground, Buildings.Cover cover) {
        return ground == Ground.WATER || ground == Ground.BUILDING || cover != null;
    }

    /** What is wrong with standing at a spot on foot: {the ground (Ground.*), the building hiding the subject or null}. */
    private Object[] spotProblem(Spots.Spot sp, double sla, double slo, double h, int sits) {
        // 5.15: the ground is read at any distance (it stopped at 3 km, so a spot 4 km out at sea passed in silence)
        int k0 = Ground.at(sp.lat, sp.lon, getPackageName());
        // 4.9 (owner: "still suggests locations where the subject is covered by a building"): the view, too
        Buildings.Cover cv = null;
        boolean in = false, outlines = false;
        try {
            Buildings.Area area = Buildings.loadNow(MainActivity.this, sp.lat, sp.lon, sla, slo, true);
            // 4.11.1 (owner: "you're making spots inside buildings"): the outlines, not only the map's colours
            in = Buildings.standsIn(area, sp.lat, sp.lon, 2);
            outlines = area != null;
            if (Buildings.on(MainActivity.this) && !coverIgnored(sla, slo)) cv = Buildings.cover(area, sp.lat, sp.lon, sla, slo, h);
        } catch (RuntimeException e) {
            CrashLog.caught(MainActivity.this, "find cover", e);
        }
        int k = k0 == Ground.WATER ? k0 : Ground.inBuilding(k0, outlines, in) ? Ground.BUILDING
                : k0 == Ground.BUILDING ? Ground.LAND : k0;   // 5.0.2: a narrow street is not a building
        return new Object[]{k, Buildings.blocks(cv, h, sits) ? cv : null};
    }

    /** The ring of spots in the map's room: the subject in the middle, the distance round it. */
    private void fitSpots() {
        if (subject == null) return;
        double[] w = findWorks();
        double d = Math.max(60, Math.min(20000, Math.max(w[0], w[1]))) * 1.15;
        double[] ne = Astro.destination(subject.getLatitude(), subject.getLongitude(), 45, d * 1.42);
        double[] sw = Astro.destination(subject.getLatitude(), subject.getLongitude(), 225, d * 1.42);
        map.view().post(() -> fit(new GeoPoint(ne[0], ne[1]), new GeoPoint(sw[0], sw[1])));
    }

    /** A setting changed: work it out again, keep the sheet where it is. */
    private void findChanged() {
        findWant = 0;                              // 6.47: other choices: the soonest again
        saveFind();
        findFit = true;
        computeSpots();
        if (flow.current() == Flow.SUN) fitSpots();          // the ring follows the distance
        getWindow().getDecorView().post(() -> {     // never inside the touch of the control that changed it (3.19.3)
            try {
                buildSheet();
            } catch (RuntimeException ex) {
                CrashLog.caught(this, "findChanged", ex);
            }
        });
    }

    private String bodyWord() { return flow.moon ? "moon" : "sun"; }

    private String findLightName(boolean rises) {
        return flow.moon ? (rises ? "Moonrise" : "Moonset") : (rises ? "Sunrise" : "Sunset");
    }

    /**
     * The two sides of the day by what they are at the height asked (3.25, Ali and phase 3 B-11): Sunset and Sunrise
     * when the body is low, else going down or up ("Sunset" over rows of "Daylight, 16° up" read wrong).
     */
    private String findSideName(boolean rises) {
        if (findSitsNow() == Spots.HORIZON || Fmt.low(findAlt())) return findLightName(rises);
        if (flow.moon) return rises ? "Moon going up" : "Moon going down";
        return rises ? "Morning, going up" : "Afternoon, going down";
    }

    /** The first day of a run still to come (a run can start today, earlier than now). */
    private Spots.Spot nextDay(Spots.Run r) {
        long now = System.currentTimeMillis(), want = findWant;
        if (want > now) for (Spots.Spot s : r.days) if (Math.abs(s.timeMs - want) < Spots.DAY / 2) return s;   // 6.47: the shot's own day
        for (Spots.Spot s : r.days) if (s.timeMs > now) return s;
        return r.last();
    }

    /** 6.41: the same two lines as Your shot: "Distance 410 m · Sun 4°\u00A0up", then "Sunset behind Big Ben". */
    private String spotWords(Spots.Spot s) {
        String at = subjectName == null ? "" : (findBehind == 1 ? "at " : "behind ") + subjectName;
        String line = Fmt.standLine(flow.moon, s.alt, s.lit, s.dist);
        // 6.43: a subject with no name and a high body leave nothing for the second line but "Sun"
        return at.isEmpty() && !Fmt.low(s.alt) ? line : line + "\n" + Fmt.sideLine(flow.moon, s.rises, s.alt, at);
    }

    /** Take the picked spot (Your shot), then do what was pressed there; nothing when the spot was refused. */
    private void spotThen(Runnable then) {
        standAtSpot(false);
        if (flow.current() == Flow.SHOT) then.run();   // current(): flow.step is a place in the path, not a step
    }

    /**
     * 6.38 (Ali: "Pick other days or change the distance" named neither): in front of the building the subject shows, so
     * say how near that is when it is a real distance; else other days.
     */
    private String coverAdvice() {
        Spots.Run r = pickedRun();
        if (findCover == null || r == null || subject == null) return "Pick other days or change the distance.";
        Spots.Spot s = nextDay(r);
        double d = Astro.distance(s.lat, s.lon, subject.getLatitude(), subject.getLongitude());
        double nearer = d - findCover.dist - 25;
        return nearer >= 40 ? "Stand nearer than " + Fmt.distance(nearer) + ", in front of it (Distance in More choices), or pick other days."
                : "Pick other days or stand farther away.";
    }

    /** Stand at the picked spot: Your shot at its next day's moment (and the viewfinder at once, from the picture). */
    private void standAtSpot(boolean openFrame) {
        Spots.Run r = pickedRun();
        if (r == null) return;
        if (!drone && (findGround == Ground.WATER || findGround == Ground.BUILDING)) {
            say("That spot is " + (findGround == Ground.WATER ? "on water" : "inside a building")
                    + ". Tap the map where you can stand, or pick other days.");
            return;
        }
        if (!drone && findCover != null) {                 // 4.9: the subject cannot be seen from there
            say(Buildings.coverWords(findCover) + " " + coverAdvice(), "Ignore it", this::ignoreCover);
            return;
        }
        Spots.Spot s = nextDay(r);
        if (s.timeMs <= System.currentTimeMillis()) {   // the screen stayed open past this run's last moment
            findKey = null;
            computeSpots();
            say("Those days have passed. Working out the next ones.");
            return;
        }
        backupYou = backupSubject = null;
        you = new GeoPoint(s.lat, s.lon);
        mode = findBehind;
        prefs.edit().putInt("mode", mode).apply();
        mapLineId = MAP_LINE;
        armed = 0;
        tab = 0;
        // the lens in the range that makes the subject a third of the picture (3.4.3's lens range, back here)
        frameLens(Spots.lens(findLensLo, findLensHi, heightNow(), s.dist, FIND_PORTRAIT), portrait);
        saveState();
        if (openFrame) openMoment(s.timeMs);
        else goShot(s.timeMs);
        dropPin();
        fit(you, subject);
    }

    /**
     * How you want the sun (3.24.1, Find the spot's step 2): every choice open, none folded (owner: "the collapsed ones
     * are critical too"), the picture they make on top, and Next to every spot and day. The sun's height drives the
     * distance unless the distance is fixed.
     */
    private void renderFindSun() {
        sheet.setPullable(true);
        sheet.setHalfShare(0.55f);
        sheet.setMoreWords("Pull up for every choice");
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        String bn = bodyWord();
        // 6.40 (audit: Next stood over the choices with "Sun on top" already ringed: someone after a sunset pressed it and
        // got a morning): a picture is the answer; Next only once there is something to go on with
        boolean going = findChosen || findMore;
        if (going) computeSpots();              // worked out while choosing, so Next shows them at once
        // 6.40: a place picked in the search comes straight here, so the title says it and the row under it its height
        String at = subjectName == null || subjectName.isEmpty() || subjectName.length() > 28 ? "" : " at " + subjectName;
        sheet.head.addView(Ui.bookTitle(this, p, "How do you want the " + bn + at + "?", bn));
        // 6.39: in words while the choices are folded; the degrees and distances come with More choices
        TextView sum = Ui.text(this, findMore || findTooHigh() ? findSummary() : findChosen ? findPlain() : "Tap the picture you want.",
                14, 500, p.muted);
        sum.setMaxLines(2);
        sheet.head.addView(sum, top(4));
        if (findTooHigh()) {
            sum.setTextColor(p.bad);
            // 6.15.1 (first-use review: Next dimmed with no reason on screen): the reason and what to change, at once
            sheet.head.addView(note(Ui.Icon.WARNING, tooHighWords()), top(4));
        }
        if (going) {
            TextView next = Ui.button(this, p, "Next", true);
            next.setContentDescription("Next: every spot and day, on the map");
            if (findTooHigh()) next.setAlpha(0.5f);
            next.setOnClickListener(v -> {
                if (findTooHigh()) say(tooHighWords());
                else toSpots();
            });
            sheet.head.addView(next, top(12));
        }

        sheet.head.addView(heightRow(), top(4));

        LinearLayout sb = sheet.body;
        // 5.0 (owner: "implement all": ready-made choices): four pictures, one tap each fills every choice; the rest
        // folds under More choices (3.24.1's "every choice open" stays one tap away)
        // 5.12 (owner: "it should be more clear to set dates limits in manual planning"): the days looked in, open, first
        // 6.40 (audit): sunset or sunrise is what people say first, so the Light stands beside the days, over the pictures
        LinearLayout first = new LinearLayout(this);
        first.addView(Ui.dropdown(this, p, "Light", new String[]{"Any light", findLightName(false), findLightName(true)}, findLight, i -> {
            findLight = i;
            findLightHand = i != Spots.ANY;
            findChanged();
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        if (todoTrip() == null) {
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -2, 1f);
            dl.setMarginStart(Ui.dp(this, 8));
            first.addView(Ui.oneLine(Window.dropdown(this, p, Window.FIND, tz, this::buildSheet)), dl);
        }
        sb.addView(first, top(4));
        if (todoTrip() != null) sb.addView(note(Ui.Icon.CLOCK, "Days: " + findWhenWords() + " · only these days"), top(8));
        sb.addView(findPresets(bn), top(12));
        sb.addView(composeTile(bn), top(8));
        // 6.33 (owner, with the choices open: "it's all mixed, it needs more visual cues"): More choices is a row of its
        // own (an icon, what it holds, a chevron), and under it every choice is a card with its icon and name
        sb.addView(moreRow(bn), top(10));
        // 6.28 (critique P2-6): the summary is said once, in the head; not again under More choices
        if (!findMore) return;
        // 5.0.1 (owner: "no need for viewfinder views"): the ready-made pictures say it; no viewfinder here
        // Where the sun is: behind the subject or behind you
        LinearLayout where = choiceCard(flow.moon ? Ui.Icon.MOON : Ui.Icon.SUN, "Where the " + bn + " is",
                findBehind == 0 ? "Behind the subject: you face the " + bn + "." : "Behind you: it lights the subject.");
        where.addView(Ui.segmented(this, p, new String[]{"Behind subject", "Behind you"}, findBehind, i -> {
            findBehind = i;
            findChanged();
        }), top(8));
        sb.addView(where, top(12));
        if (findBehind == 0) {
            // 6.15 (first-use review: Horizon / Middle / On top stopped a first-time user): the choice in plain words
            String said = findSits == Spots.HORIZON ? "The " + bn + " low on the horizon, behind the subject."
                    : findSits == Spots.MIDDLE ? "The " + bn + " behind the middle of the subject."
                    : "The " + bn + " just above the subject's top.";
            LinearLayout sits = choiceCard(Ui.Icon.VIEWFINDER, "Where it sits", said);
            ((LinearLayout) sits.getChildAt(0)).addView(Ui.infoKey(this, p, "where it sits", Ui.SITS_INFO));
            sits.addView(Ui.segmented(this, p, FIND_SITS, findSits, i -> {
                findSits = i;
                findChanged();
            }), top(8));
            // 6.12 (owner: "the moon next to a flag pole, close to its tip"): right behind it, or just beside it
            sits.addView(Ui.segmented(this, p, new String[]{"Right behind it", "Beside it"}, findBeside ? 1 : 0, i -> {
                findBeside = i == 1;
                findChanged();
            }), top(10));
            sb.addView(sits, top(10));
        }
        if (findBehind == 1 || findSits != Spots.HORIZON) {   // 6.41: on the horizon there is no height to choose
            LinearLayout height = choiceCard(null, null, null);
            addFindHeight(height, bn);
            sb.addView(height, top(10));
        }
        LinearLayout lens = choiceCard(null, null, null);
        addFindLens(lens);
        sb.addView(lens, top(10));
        LinearLayout dist = choiceCard(null, null, null);
        addFindDistance(dist);
        sb.addView(dist, top(10));
        if (flow.moon) {
            LinearLayout sky = choiceCard(Ui.Icon.MOON, "Moon and sky", null);
            sky.addView(Ui.dropdown(this, p, "How full", FIND_FULL, findFull, i -> {
                findFull = i;
                findChanged();
            }), top(8));
            sky.addView(Ui.dropdown(this, p, "Sky", Spots.SKY, findSky, i -> {
                findSky = i;
                findChanged();
            }), top(10));
            sb.addView(sky, top(10));
        }
        LinearLayout go = choiceCard(Ui.Icon.DIRECTIONS, "How you get there", drone ? "Any spot, over water too." : "Spots on land, outside buildings.");
        go.addView(Ui.segmented(this, p, new String[]{"On foot", "Drone"}, drone ? 1 : 0, i -> {
            droneChanged(i == 1);
            findChanged();
        }), top(8));
        sb.addView(go, top(10));
    }

    /**
     * 6.33: one choice on How you want it as a card of its own (owner: "more separation between the options"): the
     * panel's colour, a hairline, its icon and name over it, and a line saying what the choice does now. With no
     * name the card is empty: the choice draws its own head ({@link #choiceHead}).
     */
    private LinearLayout choiceCard(Ui.Icon icon, String name, String line) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 16));
        card.setBackground(Ui.shape(this, p.panel, p.line, 16, false));
        if (name == null) return card;
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        choiceHead(head, icon, name);
        card.addView(head);
        if (line != null) {
            TextView t = Ui.text(this, line, 13, 400, p.muted);
            LinearLayout.LayoutParams tl = top(4);
            tl.setMarginStart(Ui.dp(this, 36));
            card.addView(t, tl);
        }
        return card;
    }

    /** A choice card's head: its icon on a disc in the body's colour, then its name. */
    private void choiceHead(LinearLayout head, Ui.Icon icon, String name) {
        android.widget.ImageView ic = new android.widget.ImageView(this);
        int tone = flow.moon ? p.violet : p.amber;
        ic.setImageDrawable(Ui.icon(this, icon, Ui.readable(tone)));
        int pad = Ui.dp(this, 5);
        ic.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable disc = new android.graphics.drawable.GradientDrawable();
        disc.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        disc.setColor((tone & 0x00FFFFFF) | 0x26000000);
        ic.setBackground(disc);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28));
        il.setMarginEnd(Ui.dp(this, 8));
        head.addView(ic, 0, il);
        TextView t = Ui.text(this, name, 15, 700, p.text);
        t.setAccessibilityHeading(true);
        head.addView(t, 1);
    }

    /** 6.33: a choice card's value, on its own line under its name (beside it, a long name squeezed it to a column). */
    private TextView choiceValue(String words) {
        TextView v = Ui.text(this, words, 16, 700, Ui.readable(flow.moon ? p.violet : p.amber));
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }

    private LinearLayout.LayoutParams choiceValueAt() {
        LinearLayout.LayoutParams l = top(4);
        l.setMarginStart(Ui.dp(this, 36));
        return l;
    }

    /** 6.33: More choices as a row with what it holds and a chevron that turns (it was a line of accent words). */
    private View moreRow(String bn) {
        // 6.40 (audit: a lens or a sky set earlier stayed on, folded and unsaid): it says what is not as it starts
        LinearLayout row = Ui.moreRow(this, p, findMore ? "Fewer choices" : "More choices", findSetWords(), findMore);
        row.setContentDescription(findMore ? "Fewer choices: fold the other choices"
                : "More choices: where the " + bn + " is and sits, its height, the lens, the distance. Now: " + findSetWords());
        row.setOnClickListener(v -> {
            findMore = !findMore;
            buildSheet();
        });
        return row;
    }

    /** 6.40: the folded choices that differ from the start, "Lens 24 to 70 mm \u00b7 drone \u00b7 dark sky", or "Usual settings". */
    private String findSetWords() {
        StringBuilder s = new StringBuilder();
        if (findLensLo > 14 || findLensHi < 400) s.append(" \u00b7 ").append("lens ").append(lensRange(findLensLo, findLensHi));
        if (findFixed) s.append(" \u00b7 ").append(Fmt.distance(findDMin)).append(" to ").append(Fmt.distance(findDMax)).append(" away");
        if (findBeside && findBehind == 0) s.append(" \u00b7 beside it");
        if (drone) s.append(" \u00b7 drone");
        if (flow.moon && findFull != 1) s.append(" \u00b7 ").append(findFull == 0 ? "any moon" : FIND_FULL[findFull].toLowerCase(Locale.ROOT) + " moon");
        if (flow.moon && findSky != 0) s.append(" \u00b7 ").append(findSky == 1 ? "blue hour or darker" : "dark sky");
        if (s.length() == 0) return "Usual settings";
        return Character.toUpperCase(s.charAt(3)) + s.substring(4);
    }

    /** 5.0: the choices folded under More choices on How you want it (the presets show first). */
    private boolean findMore;

    /** 6.40: a picture or Next was pressed for this subject: the picture is ringed and Next has a use. */
    private boolean findChosen;
    /** 6.40: the Light was picked by hand: the pictures leave it alone (Sunset behind is always an evening). */
    private boolean findLightHand;

    /** On from How you want it: Where to stand, with these choices. */
    private void toSpots() {
        findChosen = true;
        saveFind();
        flow.go(Flow.SPOTS);
        enterStep();
    }

    /** Which preset the choices match now, or -1. */
    private int presetNow() {
        for (int i = 0; i < Presets.SITS.length; i++) {
            int[] k = Presets.SITS[i];
            // 6.40: a Light picked by hand goes with any picture; Sunset behind is always an evening
            if (findBehind != k[0] || !findLightHand && findLight != k[2] || k[2] != Spots.ANY && findLight != k[2]) continue;
            if (k[0] == 1 || findSits == k[1] && !findBeside) return i;
        }
        return -1;
    }

    /** The four ready-made choices as pictures, two by two (`Presets`); the one the choices match is ringed. */
    private View findPresets(String bn) {
        return Presets.grid(this, p, flow.moon, findChosen ? presetNow() : -1, k -> {
            int[] c = Presets.SITS[k];
            findBehind = c[0];
            if (c[0] == 0) findSits = c[1];
            findBeside = false;                    // the four pictures are all right behind it
            if (c[2] != Spots.ANY || !findLightHand) findLight = c[2];
            if (c[2] != Spots.ANY) findLightHand = false;
            findLo = Presets.HEIGHTS[k][0];
            findHi = Presets.HEIGHTS[k][1];
            findFixed = false;
            findPick = -1;
            findFit = true;
            if (findTooHigh()) {                   // the lens set by hand leaves no distance: the reason, here
                findChosen = true;
                findChanged();
            } else toSpots();
        });
    }

    /**
     * 6.7 (owner, on How you want it: "building the frame composition can be included here, removing the separate
     * mode"): a fifth choice under the four pictures, as wide as two: the compose view (Build the shot's picture) with
     * this subject; Back comes back here. "A picture" left the Shot planner's question.
     */
    private View composeTile(String bn) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        tile.setBackground(Ui.shape(this, p.panel, p.line, 16, false));
        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageDrawable(Ui.toolIcon(this, Ui.Icon.TOOL_BUILD, p.text, p.accent, flow.moon));
        tile.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Ui.text(this, "Compose it yourself", 14.5f, 600, p.text));
        TextView line = Ui.text(this, "Drag the " + bn + " anywhere in the frame: get where and when.", 12.5f, 400, p.muted);
        line.setMaxLines(2);
        words.addView(line);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(this, 12));
        tile.addView(words, wl);
        android.widget.ImageView go = new android.widget.ImageView(this);
        go.setImageDrawable(Ui.icon(this, Ui.Icon.CHEV_DOWN, p.muted));
        go.setRotation(-90);
        tile.addView(go, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        tile.setClickable(true);
        Ui.pressable(tile);
        tile.setContentDescription("Compose it yourself");
        tile.setOnClickListener(v -> branchTo(Flow.BUILD, Flow.COMPOSE));
        return tile;
    }

    private LinearLayout.LayoutParams pictureParams(int topDp) {
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 120));
        pl.topMargin = Ui.dp(this, topDp);
        return pl;
    }

    /** Where to stand: the answer for the picked days in the head, the picture, what was asked, then every run of days. */
    private void renderSpots() {
        sheet.setPullable(true);
        sheet.setHalfShare(0.5f);
        // 6.44 (a blind run: "a violet shape with no key"): what the map's dots are, where the eyes go next
        sheet.setMoreWords(findRuns != null && findRuns.size() > 1 ? "Dots: spots for other days. Pull up to list them." : "Pull up for every spot and day");
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        computeSpots();
        String bn = bodyWord();
        Spots.Run r = pickedRun();
        if (findRuns == null) {
            // 6.15 (first-use review: "Working it out…" read as a freeze): the seconds count, Cancel steps back, and
            // after 20 s Try again starts it over
            int secs = (int) ((System.currentTimeMillis() - findStarted) / 1000);
            sheet.head.addView(headRow(badge(flow.moon, false, 1, 0),
                    secs >= 2 ? "Working it out… " + secs + " s" : "Working it out…",
                    "Every spot round the subject, for " + findWhenWords() + ".", moreKey()));
            LinearLayout keys = new LinearLayout(this);
            TextView cancel = Ui.button(this, p, "Cancel", false);
            cancel.setOnClickListener(v -> { findGen++; findKey = null; onBackPressed(); });
            keys.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1f));
            if (secs >= 20) {
                TextView again = Ui.button(this, p, "Try again", true);
                again.setOnClickListener(v -> { findKey = null; buildSheet(); });
                LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, -2, 1f);
                al.leftMargin = Ui.dp(this, 8);
                keys.addView(again, al);
            }
            sheet.head.addView(keys, top(10));
            root.removeCallbacks(findTick);
            root.postDelayed(findTick, 1000);
        } else if (r == null) {
            sheet.head.addView(headRow(badge(flow.moon, false, 1, 0), todoTrip() != null ? "Not on your trip's days"
                    : "Not in " + findWhenWords(),
                    findSummary() + ": never" + moonTerms() + ".", moreKey()));
            // "Never" comes with the nearest thing that works
            TextView fix = Ui.button(this, p, "Put the " + bn + " on the horizon", true);
            fix.setContentDescription("Put the " + bn + " on the horizon: it gets there every day");
            fix.setOnClickListener(v -> {
                if (findBehind == 1) { findLo = 1; findHi = 4; }
                else findSits = Spots.HORIZON;
                findFixed = false;
                findLensLo = 14;
                findLensHi = 400;
                findLight = Spots.ANY;
                findChanged();
            });
            sheet.head.addView(fix, top(12));
        } else {
            Spots.Spot s = nextDay(r);
            boolean soonest = findPick < 0 || findRuns.indexOf(r) == soonestRun();
            // 6.28 (critique P1-4: "Tomorrow" said twice, in the head and here): the run in words, not its first day again
            // 6.39 round 2 (Ali: "Jan 23" over a list that starts Dec 23): a later day picked for you says what it is, with
            // no second date; the sooner one's row says why it was passed over
            boolean later = !soonest && findPickAutoLater && findSkipped != null && r != findSkipped;
            // 6.45 ("The soonest with a spot outdoors": all three testers asked what it meant): what is wrong with the sooner ones
            java.util.Set<String> wrongs = new java.util.LinkedHashSet<>();
            if (later) {
                wrongs.add(findSkippedWhy);
                for (Spots.Run o : findRuns) if (nextDay(o).timeMs < s.timeMs && findBad.get(o) != null) wrongs.add(findBad.get(o));
            }
            // several reasons were cut off ("inside a building or on water or beh…"); each day's own is on its row
            boolean water = false, walls = false;
            for (String w : wrongs) { if (w.contains("water")) water = true; else walls = true; }
            String first = "Sooner spots are " + (wrongs.size() == 1 ? wrongs.iterator().next()
                    : water && walls ? "on water or blocked" : "blocked by buildings");
            String label = (soonest ? "Soonest · " : "") + (r.days.size() > 1
                    ? (later ? first      // 6.43: one thing said; its other days are on its row
                    // 6.41 (a blind run: "works every day to Tomorrow")
                    : r.days.size() == 2 ? ("Also on " + Fmt.day(this, r.last().timeMs, tz)).replace("on Tomorrow", "tomorrow")
                    // 6.43 ("Works every day" and "Also every day" under one day's time: "which day do I go?")
                    : "or any day to " + Fmt.dayShort(this, r.last().timeMs, tz))
                    : (later ? first
                    : soonest ? "Only this day" : "Only " + Fmt.day(this, s.timeMs, tz))) + (todoTrip() != null ? " · on your trip" : "");
            // the answer (when, and where to stand) in the head row; the days it holds on the line under it
            sheet.head.addView(headRow(badge(flow.moon, Fmt.low(s.alt), s.lit, s.timeMs), Fmt.whenShort(this, s.timeMs, tz),
                    spotWords(s), moreKey()));
            TextView days = Ui.text(this, label, 13, 600, p.accent);
            days.setSingleLine(true);
            days.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sheet.head.addView(days, top(4));
            // 6.39 (Ali, twice: "two dates with no explanation"): the head names the one day; the sooner one that falls on
            // water says so on its own row in the list (6.25)
            boolean bad = !drone && (findGround == Ground.WATER || findGround == Ground.BUILDING || findCover != null);
            LinearLayout keys = new LinearLayout(this);
            // 6.40 (audit: Next on a page that already had Save said "not done yet", and led to the same page again): this is
            // the path's last step. The spot is picked, so the key shows its photo; Back from it is Your shot
            TextView stand = Ui.button(this, p, "Open the viewfinder", true);
            stand.setContentDescription("Open the viewfinder: " + Fmt.when(this, s.timeMs, tz) + ", from this spot");
            stand.setAlpha(bad ? 0.5f : 1f);              // dimmed, never disabled: the tap says why (3.23, B-07)
            stand.setOnClickListener(v -> standAtSpot(true));
            keys.addView(stand, new LinearLayout.LayoutParams(0, -2, 1f));
            // Save keeps this spot's shot and shows it (Your shot), where Remind me, Directions and Share are
            TextView save = Ui.button(this, p, "Save", false);
            save.setContentDescription("Save this spot's shot");
            save.setAlpha(bad ? 0.5f : 1f);
            save.setOnClickListener(v -> spotThen(() -> { if (savedShot() == null) saveShot(true); }));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.setMarginStart(Ui.dp(this, 8));
            keys.addView(save, cl);
            sheet.head.addView(keys, top(12));
            if (bad && findLooking) sheet.head.addView(note(Ui.Icon.CLOCK, "This spot is " + badWhy(findGround) + ". Looking for one "
                    + (findGround == Ground.WATER ? "on land" : "in the open") + "…"), top(8));
            else if (bad && findCover != null && findGround != Ground.WATER && findGround != Ground.BUILDING)
            {
                sheet.head.addView(note(Ui.Icon.WARNING, Buildings.coverWords(findCover) + " " + coverAdvice())
                        .color(p.bad).size(13, 600), top(8));
                // 5.13 (owner): the map's buildings can be wrong; the person can say it is not in the way
                TextView ign = Ui.button(this, p, "Ignore this building", false);
                ign.setContentDescription("Ignore this building: it does not hide the subject");
                ign.setOnClickListener(v -> ignoreCover());
                sheet.head.addView(ign, top(8));
            }
            else if (bad) sheet.head.addView(note(Ui.Icon.WARNING, "This spot is " + (findGround == Ground.WATER ? "on water" : "inside a building")
                    + ". Tap the map where you can stand, or pick other days.").color(p.bad).size(13, 600), top(8));
            else if (!drone && subject != null && coverIgnored(subject.getLatitude(), subject.getLongitude())) {
                TextView again = Ui.button(this, p, "Count buildings in the way again", false);
                again.setContentDescription("Buildings in the way are ignored for this subject. Count them again");
                again.setOnClickListener(v -> {
                    setCoverIgnored(false);
                    checkFindGround();
                    buildSheet();
                });
                sheet.head.addView(note(Ui.Icon.CUBE, "Buildings in the way are ignored for this subject"), top(8));
                sheet.head.addView(again, top(6));
            }
        }

        LinearLayout sb = sheet.body;
        if (r != null) {
            // See it, not only read it: the moment from the spot, as the lens takes it
            Spots.Spot s = nextDay(r);
            FrameView v = stillPicture("The picture from this spot");
            v.setClickable(true);
            v.setOnClickListener(x -> standAtSpot(true));
            double f = Spots.lens(findLensLo, findLensHi, heightNow(), s.dist, FIND_PORTRAIT);
            double[] sun = Astro.sun(s.timeMs, s.lat, s.lon), moon = Astro.moon(s.timeMs, s.lat, s.lon);
            double az = Astro.bearing(s.lat, s.lon, subject.getLatitude(), subject.getLongitude());
            v.setLens(f, FIND_PORTRAIT);
            v.setSubject(az, s.dist, heightNow(), subjectKind, findBehind == 1 ? Astro.norm360(az + 180) : az, findBehind == 1, -FrameMath.EYE);
            v.setBodies(sun[0], sun[1], moon[0], moon[1], Astro.moonLit(s.timeMs), Astro.moonWaxing(s.timeMs));
            double body = findBehind == 1 ? -1 : flow.moon ? moon[1] : sun[1];
            v.setAim(az, FrameMath.aimPitch(FrameMath.fovV(f, FIND_PORTRAIT), Math.max(body, FrameMath.topAngle(heightNow(), s.dist))), false);
            if (Buildings.on(this)) {                  // 6.48: the building itself here too, as the viewfinder shows it
                double sla = subject.getLatitude(), slo = subject.getLongitude();
                Runnable in = () -> v.setBuildings(Buildings.get(this, s.lat, s.lon, az), s.lat, s.lon, sla, slo);
                in.run();
                Buildings.fetch(this, s.lat, s.lon, az, in);
            }
            sb.addView(v, pictureParams(4));
            sb.addView(note(Ui.Icon.VIEWFINDER, lensWords(f, s.dist)), top(8));
        }
        // What was asked, with a way back to change it (the step before)
        View asked = findAskedRow();
        sb.addView(asked, top(14));
        if (r != null) sheet.setHalfMark(asked);       // 6.43: half shows the picture and its lens whole (the line was cut in two)
        addSpotList(sb);
        if (!zoneSame()) sb.addView(note(Ui.Icon.CLOCK, zoneNote()), top(16));
    }

    /** "85 mm makes the subject a third of the picture." (or how much it fills, and what to do). */
    private String lensWords(double f, double dist) {
        double fill = Spots.fill(f, heightNow(), dist, FIND_PORTRAIT);
        // 6.42 (two blind runs: "With 14 to 72 mm: 32 mm (1.3x) makes the subject a third of the picture" meant nothing): what
        // to set on the camera, first; the range asked for is on the row under it
        // 6.44 (blind runs: "32 mm (1.3x on a phone)" is jargon): the phone first, in the words its camera app uses
        String use = "Zoom: " + Spots.phoneZoom(f) + " on a phone, " + Math.round(f) + " mm on a camera.";
        return fill > 0.4 ? use + " The subject fills " + Math.min(100, Math.round(fill * 100)) + "%: a lower sun puts you farther back."
                : fill < 0.28 ? use + " The subject fills " + Math.max(1, Math.round(fill * 100)) + "%: a longer lens fills more." : use;
    }

    /** The choice made on How you want the sun, as one row; a tap goes back there to change it. */
    private View findAskedRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        row.setBackground(Ui.shape(this, p.raised, p.line, p.readoutLike() ? 22 : 12, false));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        // 5.22 (review: four grey lines): the choice in one line, the rest of it in a second, each cut with "…"
        boolean none = findRuns != null && findRuns.isEmpty();    // 6.41: the head has just said all of it
        String light = findLight == Spots.ANY ? "Any light · " : "";   // a light asked for leads the line above
        String lens = lensRangeWords();
        TextView what = Ui.text(this, none ? "How you want the " + bodyWord() : findSummary(false), 14, 600, p.text);
        what.setSingleLine(true);
        what.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(what);
        String moonWords = flow.moon ? (findFull == 0 ? "" : FIND_FULL[findFull] + " · ")
                + (findSky == 0 ? "" : findSky == 1 ? "Blue hour or darker · " : "Dark sky · ") : "";
        TextView t = Ui.text(this, light + moonWords + lens + " · " + (drone ? "Drone" : "On foot"), 12.5f, 400, p.muted);
        if (none) t.setVisibility(View.GONE);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(t, top(1));
        col.setContentDescription("How you want the " + bodyWord() + ": " + findSummary() + " · " + light + moonWords + lens);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView change = Ui.smallButton(this, p, "Change");
        change.setContentDescription("Change how you want the " + bodyWord());
        change.setOnClickListener(v -> {
            if (!flow.reachBack(Flow.SUN)) flow.back();   // 6.37: from Describe it, How you want it (Back: the words)
            hideSnack.run();                              // its sheet opens full: a bar left over would cover its head
            enterStep();
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginStart(Ui.dp(this, 8));
        row.addView(change, cl);
        return row;
    }

    /** The sun's heights, a range (each height a spot nearer or farther); on the horizon, said in words. */
    private void addFindHeight(LinearLayout sb, String bn) {
        Spots.Ask ask = findAsk();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        choiceHead(head, Ui.Icon.HEIGHT, (flow.moon ? "Moon" : "Sun") + " height");
        head.addView(Ui.infoKey(this, p, "height", "How high the " + (flow.moon ? "moon" : "sun") + " stands above the horizon, in degrees: 0° is on the horizon. Up to about 6° is golden hour, the warm low light; higher is daylight. The higher the " + bn + ", the closer you stand."));
        TextView value = choiceValue(heightRange(ask.lo, ask.hi));
        sb.addView(head);
        sb.addView(value, choiceValueAt());
        if (!ask.behindYou && findSits == Spots.HORIZON) {
            return;
        }
        RangeBar bar = new RangeBar(this, p, 0, 40);
        bar.set(findLo, findHi);
        bar.setContentDescription((flow.moon ? "Moon" : "Sun") + " height range");
        bar.setSpoken(v -> Math.round(v * 10) / 10.0 + " degrees");
        bar.setListener((lo, hi, done) -> {
            value.setText(heightRange(lo, hi));
            if (!done) return;
            findLo = (float) lo;
            findHi = (float) hi;
            findChanged();
        });
        sb.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    }

    private static double progressToDist(double v) {
        double m = 20 * Math.pow(1000, v / 100.0);            // 20 m to 20 km, fine near and coarse far
        return m < 1000 ? Math.round(m / 5) * 5 : Math.round(m / 100) * 100;
    }

    private static int distToProgress(double m) {
        return (int) Math.round(Math.log(Math.max(20, m) / 20.0) / Math.log(1000) * 100);
    }

    /**
     * The distance: Auto (the lens range's: the subject about a third of the picture) or Fixed (a range of your own).
     * Either way it says which distances work with the heights, and the map shows them as a pie.
     */
    private void addFindDistance(LinearLayout sb) {
        Spots.Ask ask = findAsk();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        choiceHead(head, Ui.Icon.MOVE, "Distance from the subject");
        head.addView(Ui.infoKey(this, p, "distance", "How far you stand from the subject. Closer makes the subject bigger in "
                + "the picture; farther makes the " + (flow.moon ? "moon" : "sun") + " bigger beside it. The shaded area on the map is where it works."));
        TextView value = choiceValue(findDistances());
        sb.addView(head);
        sb.addView(value, choiceValueAt());
        sb.addView(Ui.segmented(this, p, new String[]{"Auto", "Fixed"}, findFixed ? 1 : 0, i -> {
            if (i == 1 && !findFixed) {            // start from what Auto gives, so the change is seen
                findDMin = Math.max(Spots.NEAREST, ask.dMin);
                findDMax = Math.min(Spots.FARTHEST, ask.dMax);
            }
            findFixed = i == 1;
            findChanged();
        }), top(6));
        if (findFixed) {
            RangeBar bar = new RangeBar(this, p, 0, 100);
            bar.set(distToProgress(findDMin), distToProgress(findDMax));
            bar.setContentDescription("Distance range");
            bar.setSpoken(v -> Fmt.distance(progressToDist(v)));
            bar.setListener((lo, hi, done) -> {
                value.setText(Fmt.distance(progressToDist(lo)) + " to " + Fmt.distance(progressToDist(hi)));
                if (!done) return;
                findDMin = progressToDist(lo);
                findDMax = progressToDist(hi);
                findChanged();
            });
            sb.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        } else {
            sb.addView(note(Ui.Icon.VIEWFINDER, "From your lens: a third of the picture."), top(4));
        }
        double[] w = ask.works();
        if (w[0] > w[1] + 1e-6) {
            sb.addView(note(Ui.Icon.WARNING, tooHighWords()).color(p.bad), top(4));
        }
    }

    /** The lens as a range of stops, in mm and as a phone's zoom; the distances follow from it (Auto). */
    private void addFindLens(LinearLayout sb) {
        LinearLayout lh = new LinearLayout(this);
        lh.setGravity(Gravity.CENTER_VERTICAL);
        choiceHead(lh, Ui.Icon.CAMERA, "Lens");
        lh.addView(Ui.infoKey(this, p, "lens", "The zoom, in millimetres. A phone's main camera (1x) is about 24 mm, 3x about "
                + "72 mm, 5x about 120 mm. Longer makes the subject and the " + (flow.moon ? "moon" : "sun") + " bigger."));
        TextView lv = choiceValue(lensRangeWords());
        sb.addView(lh);
        sb.addView(lv, choiceValueAt());
        RangeBar lens = new RangeBar(this, p, 0, Spots.STOPS.length - 1);
        lens.set(stopIndex(findLensLo), stopIndex(findLensHi));
        lens.setContentDescription("Lens range");
        lens.setSpoken(v -> Math.round(Spots.STOPS[(int) Math.round(v)]) + " millimetres");
        lens.setListener((lo, hi, done) -> {
            double a = Spots.STOPS[(int) Math.round(lo)], b = Spots.STOPS[(int) Math.round(hi)];
            lv.setText(a <= 14 && b >= 400 ? "Any lens" : lensRange(a, b) + " (" + Spots.phoneZoom(a)
                    + (Math.round(a) == Math.round(b) ? "" : " to " + Spots.phoneZoom(b)) + ")");
            if (!done) return;
            findLensLo = (float) a;
            findLensHi = (float) b;
            findChanged();
        });
        sb.addView(lens, new LinearLayout.LayoutParams(-1, -2));
    }

    /** "24 to 70 mm", or "70 mm" when both ends meet (3.25, phase 3 B-22). */
    private static String lensRange(double lo, double hi) {
        return Math.round(lo) == Math.round(hi) ? Math.round(lo) + " mm" : Math.round(lo) + " to " + Math.round(hi) + " mm";
    }

    private static int stopIndex(double mm) {
        int best = 0;
        for (int i = 0; i < Spots.STOPS.length; i++) if (Math.abs(Spots.STOPS[i] - mm) < Math.abs(Spots.STOPS[best] - mm)) best = i;
        return best;
    }

    /** Every run of days, under Sunset and Sunrise (Any: grouped by type, never mixed), by month. */
    private void addSpotList(LinearLayout sb) {
        if (findRuns == null) {
            sb.addView(Ui.text(this, "Working it out…", 14, 500, p.muted), top(16));
            return;
        }
        Spots.Run picked = pickedRun();
        int soon = soonestRun();
        java.text.SimpleDateFormat monthName = new java.text.SimpleDateFormat("LLLL yyyy", Locale.getDefault());
        monthName.setTimeZone(tz);
        Calendar cal = Calendar.getInstance(tz);
        // the side the head's run is on comes first, under the head that names it (B-11; 6.25: the run picked, which is
        // not the soonest when that one was on water)
        Spots.Run lead = picked != null ? picked : soon >= 0 && soon < findRuns.size() ? findRuns.get(soon) : null;
        int first = lead != null && lead.rises ? 1 : 0;
        for (int side = 0; side < 2; side++) {
            boolean rises = (side == 0 ? first : 1 - first) == 1;
            if (rises ? findLight == Spots.SETS : findLight == Spots.RISES) continue;
            sb.addView(Ui.text(this, findSideName(rises), 17, 700, p.text), top(20));
            int shownMonth = -1, count = 0;
            for (int i = 0; i < findRuns.size(); i++) {
                Spots.Run r = findRuns.get(i);
                if (r.rises != rises) continue;
                count++;
                cal.setTimeInMillis(r.first().timeMs);
                int month = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH);
                if (month != shownMonth) {
                    shownMonth = month;
                    sb.addView(Ui.text(this, monthName.format(new java.util.Date(r.first().timeMs)), 14, 700, p.muted), top(12));
                    View rule = new View(this);
                    rule.setBackgroundColor(p.design == Ui.POCKET ? p.text : p.line);
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1)));
                    rl.topMargin = Ui.dp(this, 4);
                    sb.addView(rule, rl);
                }
                addSpotRow(sb, r, i, r == picked, i == soon);
            }
            if (count == 0) sb.addView(note(Ui.Icon.INFO, "None in " + findWhenWords() + ".").color(p.text), top(8));
        }
    }

    private void addSpotRow(LinearLayout sb, Spots.Run r, int index, boolean picked, boolean soonest) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10));
        if (picked) row.setBackground(Ui.shape(this, Ui.withAlpha(p.accent, 28), p.accent, 10, false));
        View dot = new View(this);
        dot.setBackground(Ui.shape(this, picked ? p.accent : Ui.withAlpha(p.accent, 110), 0, 99, false));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10));
        dl.setMarginEnd(Ui.dp(this, 12));
        row.addView(dot, dl);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        Spots.Spot a = r.first(), b = r.last();
        String days = r.days.size() == 1 ? Fmt.dayShort(this, a.timeMs, tz) : Fmt.days(this, a.timeMs, b.timeMs, tz);
        col.addView(Ui.text(this, days, 16, 700, p.text));
        if (r == findSkipped) col.addView(Ui.tag(this, "Soonest, but " + findSkippedWhy, p.bad), wrapTop(3));
        else if (findBad.containsKey(r)) col.addView(Ui.tag(this, Character.toUpperCase(findBad.get(r).charAt(0)) + findBad.get(r).substring(1), p.bad), wrapTop(3));
        String times = r.days.size() == 1 ? Fmt.time(this, a.timeMs, tz) : Fmt.times(this, a.timeMs, b.timeMs, tz);
        String light = flow.moon ? Math.round(a.lit * 100) + "% lit" : Light.name(Light.of(Astro.sun(a.timeMs, a.lat, a.lon)[1]));
        col.addView(Ui.text(this, times + " · " + Fmt.distance(a.dist) + " " + Astro.compass(a.bearing) + " · " + light
                + (r.days.size() > 1 ? " · " + r.days.size() + " days" : ""), 13, 400, p.muted), top(2));
        if (r != findSkipped && soonest) col.addView(Ui.tag(this, "Soonest", p.accent), wrapTop(5));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setClickable(true);
        Ui.pressable(row);
        row.setContentDescription(days + ", " + times + (picked ? ", picked" : ". Pick these days"));
        row.setOnClickListener(v -> pickRun(index));
        sb.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** A run of days picked in the list or on the map: the head, the picture and the map follow. */
    private void pickRun(int index) {
        if (findRuns == null || index < 0 || index >= findRuns.size()) return;
        findPick = index;
        findPickAutoLater = false;
        findPickAuto = false;
        checkFindGround();
        buildSheet();
        Spots.Run r = pickedRun();
        if (r != null) {
            GeoPoint at = new GeoPoint(r.first().lat, r.first().lon);
            map.view().post(() -> fit(at, subject));
        }
    }

    /** 4.28: the run picked by hand on the map (kept at the end of the list until the runs are worked out again). */
    private Spots.Run findHandRun;
    private int findHandGen;

    /** 4.28: a tap on Where to stand that is not on a dot: when, from that very spot, the body lines up as asked. */
    private void pickSpotAt(GeoPoint pt) {
        if (subject == null || findRuns == null) {
            say("Wait for the spots to be worked out, then tap where you want to stand.");
            return;
        }
        final double sLat = subject.getLatitude(), sLon = subject.getLongitude();
        final Spots.Ask ask = findAsk();
        final boolean moon = flow.moon;
        final int light = findLight, g = ++findHandGen, runGen = findGen;
        final double minLit = moon ? FIND_FULL_LIT[findFull] : 0;
        final TimeZone zone = tz;
        final long[] win = findWindow();
        if (win == null) {
            say(todoTrip() != null ? "Your trip's days are past." : "The days chosen are past: choose others on How you want it.");
            return;
        }
        final long from = win[0];
        final int days = (int) win[1];
        final String when = findWhenWords();
        say("Working out this spot…");
        new Thread(() -> {
            Spots.Run r = null;
            try {
                r = Spots.at(moon, sLat, sLon, pt.getLatitude(), pt.getLongitude(), ask, light, from, days, minLit, zone);
            } catch (RuntimeException e) {
                CrashLog.caught(this, "pickSpotAt", e);
            }
            if (r != null && r.first().timeMs >= win[2]) r = null;
            if (r != null) r.days.removeIf(x -> x.timeMs >= win[2]);
            final Spots.Run run = r;
            runOnUiThread(() -> {
                if (g != findHandGen || runGen != findGen || findRuns == null || isFinishing() || flow.current() != Flow.SPOTS) return;
                if (run == null) {
                    say("From there the " + (moon ? "moon" : "sun") + " never lines up as you asked in " + when + ": tap in the shaded area.");
                    return;
                }
                if (findHandRun != null) findRuns.remove(findHandRun);
                findHandRun = run;
                findRuns.add(run);
                pickRun(findRuns.size() - 1);
                say("Your spot: " + Fmt.whenShort(this, run.first().timeMs, tz) + (run.days.size() > 1
                        ? ", and " + (run.days.size() - 1) + " more " + (run.days.size() == 2 ? "day" : "days") : "") + ".");
            });
        }).start();
    }

    /** A tap on the map on Where to stand: the dot under the finger picks its days. */
    private boolean tapSpot(Point t) {
        if (findRuns == null || t == null) return false;
        float reach = Ui.dp(this, 22);
        int best = -1;
        double bestD = reach;
        for (int i = 0; i < findRuns.size(); i++) {
            for (Spots.Spot s : findRuns.get(i).days) {
                Point q = map.toPixels(new GeoPoint(s.lat, s.lon));
                if (q == null) continue;
                double d = Math.hypot(q.x - t.x, q.y - t.y);
                if (d < bestD) {
                    bestD = d;
                    best = i;
                }
            }
        }
        if (best < 0) return false;
        pickRun(best);
        return true;
    }

    // ---- Now (3.24, owner 2026-11-22: "takes your current location and shows you shadows, a daytime slider and AR") ----

    private GeoPoint here;                       // where Now looks from: your location, or a tap on the map
    private boolean pendingSetHere;              // the location asked for is where Now looks from
    /** 5.26: Now opens at a street's zoom, and is never left further out than a city's when its sheet settles. */
    static final double NOW_ZOOM = 15.0, NOW_LEAST_ZOOM = 11.0;
    private TextView nowRead;                    // the time on the chart, in words
    private TimeRuler nowSeek;                   // 6.57: the slim time scale on Now's sheet while it is down
    private Ui.GlyphView nowGlyph;
    private View nowBack;

    /** Now: a screen of its own from Home's key. It never touches a tool's You or subject. */
    private void startNow() {
        flow.start(Flow.NOW);
        cursorMs = System.currentTimeMillis();
        // 3.25 (Ali, phase 3 B-06): where you were, else You; never the map's middle (on a first start, the Sahara)
        // 6.16 (two first-use runs: Now opened on the last shot's place, or the trip's city): only Now's own place, else
        // it asks (your location, or a tap); a tool's You is not where you are
        if (here == null) here = prefs.contains("here_lat") ? load("here") : null;
        if (here != null && !prefs.contains("here_lat")) {
            SharedPreferences.Editor e = prefs.edit();      // kept, so a restart looks from the same place (B-16)
            put(e, "here", here);
            e.apply();
        }
        enterStep();
        fetchHere();
        guideOnce(Tutorial.Kind.NOW);
        if (here != null) map.view().post(() -> centreDay(here, Math.max(map.zoom(), NOW_ZOOM)));
        boolean allowed = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (allowed) {
            pendingSetHere = true;
            locate(false);
        } else if (here != null) {
            // the app says why before Android asks (3.22); 6.25 (review B4): not while the sheet itself asks
            // 6.40 (audit: "Where are you?" over the pin that shows it): it says where it looks from
            say("Looking from your last place.", "Use my location", () -> {
                pendingSetHere = true;
                locate(true);
            }, null, null);
        }
    }

    /** Where Now looks from: a tap, a drag of its pin, or your location. */
    private void placeHere(GeoPoint pt) {
        here = pt;
        SharedPreferences.Editor e = prefs.edit();
        put(e, "here", here);
        e.apply();
        // 6.17.1 (first-use run: London on the map, "Paris time" in the words): the zone is the new place's, not the
        // last place worked out (the trip's city)
        tz = Zones.of(this, pt.getLatitude(), pt.getLongitude());
        Zones.fetch(this, pt.getLatitude(), pt.getLongitude(), () -> {
            if (isFinishing() || here != pt) return;
            tz = Zones.of(this, pt.getLatitude(), pt.getLongitude());
            if (flow.current() == Flow.HERE) buildSheet();
        });
        dropPin();
        fetchHere();
        buildSheet();
        map.view().post(() -> {           // 6.46: your location, or a tap by the map's edge: the day round it in sight again
            if (here == pt && flow.current() == Flow.HERE) centreDay(here, map.zoom() < NOW_LEAST_ZOOM ? NOW_ZOOM : Double.NaN);
        });
    }

    /** The buildings round where Now looks from, for the shadows on the 3D map and in the camera's view. */
    private void fetchHere() {
        if (here == null) return;
        final GeoPoint at = here;
        if (Shadows.on(this) && !hillsHere(at)) {     // 6.56: the hills round it, for the words
            Terrain.skyline(this, at.getLatitude(), at.getLongitude(), s -> {
                if (isFinishing() || here != at) return;
                hills = s;
                if (flow.current() == Flow.HERE) updateNowRead();
            });
        }
        Buildings.fetch(this, here.getLatitude(), here.getLongitude(), nowBody()[0], () -> {
            if (!isFinishing() && flow.current() == Flow.HERE) {
                shadowKey = "";
                updateShadows();
            }
        });
    }

    private Terrain.Skyline hills;               // 6.56: how high the hills stand round where Now looks from

    private boolean hillsHere(GeoPoint at) {
        return hills != null && at != null && Math.abs(hills.lat - at.getLatitude()) < 1e-7 && Math.abs(hills.lon - at.getLongitude()) < 1e-7;
    }

    /**
     * 6.56: what the hills do to a body that is up: "behind the hills until 8:52 AM", or, within an hour and a half
     * of it, "behind the hills from 4:12 PM"; null when they do nothing worth saying (under ten minutes before it sets).
     */
    private String hillWords(boolean moonBody, double[] pos) {
        if (!hillsHere(here) || !Shadows.on(this) || pos[1] < 0.5) return null;
        boolean hidden = hills.hides(pos[0], pos[1]);
        long step = 60000L;
        for (long t = cursorMs + step; t < cursorMs + (hidden ? 14 * 3600000L : 5400000L); t += step) {
            double[] q = moonBody ? Astro.moon(t, here.getLatitude(), here.getLongitude()) : Astro.sun(t, here.getLatitude(), here.getLongitude());
            if (q[1] < 0) return hidden ? "behind the hills until it sets" : null;
            if (hills.hides(q[0], q[1]) == hidden) continue;
            if (hidden) return "behind the hills until " + Fmt.time(this, t, tz);
            // setting anyway within ten minutes: the hills change nothing
            long later = t + 600000L;
            double[] e = moonBody ? Astro.moon(later, here.getLatitude(), here.getLongitude()) : Astro.sun(later, here.getLatitude(), here.getLongitude());
            return e[1] < 0 ? null : "behind the hills from " + Fmt.time(this, t, tz);
        }
        return hidden ? "behind the hills" : null;
    }

    private double[] nowBody() {
        if (here == null) return new double[]{0, -90};
        return flow.moon ? Astro.moon(cursorMs, here.getLatitude(), here.getLongitude())
                : Astro.sun(cursorMs, here.getLatitude(), here.getLongitude());
    }

    /** The day round where you are: the time on a chart (drag it, or the body on the map), the shadows, the camera. */
    private void renderNow() {
        root.removeCallbacks(nowTick);
        if (here == null) {                   // 3.25 (B-06): asked, not answered for a place nobody chose
            sheet.setPullable(false);
            // 6.25 (review B4: its key sat under the tabs): a sheet with nothing to pull leaves the tabs their room
            // (Now's own tabs, whether or not they are up yet: a guide over it hides them for a moment)
            sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16),
                    insetBottom + (wide ? 0 : Ui.dp(this, TabBar.HEIGHT_DP)) + Ui.dp(this, 12));
            sheet.head.addView(Ui.bookTitle(this, p, "Where are you?", "Where"));
            TextView use = Ui.button(this, p, "Use my location", true);
            use.setOnClickListener(v -> {
                pendingSetHere = true;
                locate(true);
            });
            sheet.head.addView(use, top(12));
            sheet.head.addView(note(Ui.Icon.LOCATE, "Or tap the map where you are."), top(8));
            return;
        }
        sheet.setPullable(true);
        sheet.setHalfShare(0.5f);
        // 6.33 (owner, "Pull up for the whole day" circled over a cut chart: "this button is useless, remove it, and the
        // graph is squeezed"): no hint, and the half height is the whole day (Sheet.setHint)
        sheet.setHint(false);
        sheet.head.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 10));
        buildDayAt(here.getLatitude(), here.getLongitude(), cursorMs);
        double[] pos = nowBody();
        long now = System.currentTimeMillis();
        boolean isNow = Math.abs(cursorMs - now) < 60000;
        String bn = bodyWord();
        nowGlyph = new Ui.GlyphView(this, flow.moon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN, flow.moon ? p.violet : p.amber, 26);
        if (flow.moon) nowGlyph.setMoon((float) Astro.moonLit(cursorMs), Astro.moonWaxing(cursorMs));
        nowRead = Ui.text(this, "", 13.5f, 400, p.muted);
        nowRead.setMaxLines(nowBoth ? 4 : 2);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(nowGlyph);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView big = Ui.text(this, isNow ? Fmt.time(this, cursorMs, tz) : Fmt.whenShort(this, cursorMs, tz), 20, 700, p.text);
        big.setSingleLine(true);
        big.setEllipsize(android.text.TextUtils.TruncateAt.END);
        big.setTag("now_time");
        col.addView(big);
        col.addView(nowRead, top(2));
        if (tz.getOffset(cursorMs) != TimeZone.getDefault().getOffset(cursorMs)) {   // 3.25 (Ali, B-07): said where it is read
            TextView zt = Ui.text(this, "", 12.5f, 500, p.muted);
            zt.setTag("now_zone");
            col.addView(zt, top(2));
        }
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        cl.setMarginStart(Ui.dp(this, 12));
        row.addView(col, cl);
        sheet.head.addView(row);
        // 5.26 (owner: "the Now button should not be next to Look through the camera"): the camera alone, across; Now
        // went to the day's row, beside the days it moves between
        TextView cam = Ui.button(this, p, "Look through the camera", true);
        cam.setContentDescription("Look through the camera: the " + bn + "'s path over what you see");
        cam.setOnClickListener(v -> showNowFrame());
        // 6.34 (landscape audit: on a phone on its side the day chart, Now's own control, was under the fold): in a short
        // side panel the day and its chart come first, the camera under them
        boolean camLast = wide && Ui.windowDp(this)[1] < 480;
        // 6.57 (owner: "show minimal timeseeker when map expanded and menu collapsed"): with the sheet down, the day chart
        // is out of sight, so a slim scale of the day's light and hours stands in the head; pulled up, the chart is it
        TimeRuler seek = new TimeRuler(this, p);
        seek.setStyle(TimeRuler.MINI);
        seek.setPlace(here.getLatitude(), here.getLongitude(), tz);
        seek.setMarks(new java.util.ArrayList<>());
        seek.setTime(cursorMs);
        seek.setListener(ms -> {
            cursorMs = ms;
            if (dayChart != null) dayChart.setCursor(ms);
            updateNowRead();
            updateShadows();
            map.redraw();
        });
        nowSeek = seek;
        FrameLayout seekBox = new FrameLayout(this);       // the scale is drawn for the dark viewfinder: its own dark strip
        seekBox.setBackground(Ui.shape(this, 0xFF1C1C1A, 0, 12, false));
        seekBox.setPadding(Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4), 0);
        seekBox.addView(seek, new FrameLayout.LayoutParams(-1, -2));
        seekBox.setVisibility(sheet.stop() == Sheet.PEEK && !wide ? View.VISIBLE : View.GONE);
        sheet.head.addView(seekBox, top(8));
        if (!camLast) sheet.head.addView(cam, top(12));
        updateNowRead();
        nowFollow = isNow ? cursorMs : Long.MIN_VALUE;
        if (isNow) root.postDelayed(nowTick, 30000);

        LinearLayout sb = sheet.body;
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        // 6.30 (owner, the Now key circled): the day is one stepper (‹ day ›), Now a key of the same shape beside it
        LinearLayout stepper = Ui.dayStepper(this, p, Fmt.day(this, dayStart + 3600000L, tz), () -> moveDay(-1),
                () -> pickDate(cursorMs, ms -> {
                    cursorMs = ms + 12 * 3600000L;
                    buildSheet();
                }), () -> moveDay(1));
        nav.addView(stepper, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout back = Ui.nowKey(this, p, isNow, () -> {
            cursorMs = System.currentTimeMillis();
            buildSheet();
        });
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.setMarginStart(Ui.dp(this, 8));
        nav.addView(back, nl);
        nowBack = back;                              // 6.40: nothing to go back to while it is now
        back.setVisibility(isNow ? View.GONE : View.VISIBLE);
        // 5.26 (owner: "it can be hidden in an info bubble"): how to use the chart and the map, behind a ?
        nav.addView(Ui.infoKey(this, p, "the day chart",
                "Drag along the chart, or the " + (nowBoth ? "sun" : bn) + " on the map, for another time.\n"
                        + "The thin circle on the map is the horizon, all round you: a path starts on it at rise and ends on it at set. The nearer to your pin, the higher.\n"
                        + "The hills' shadows at that time are on the map. The 3D key tilts it: the paths stand up over it, with the buildings and their shadows.\n"
                        + "Tap the map to look from somewhere else.\n" + zoneNote()));
        sb.addView(nav, top(4));
        DayChart chart = new DayChart(this, p);
        dayChart = chart;
        chart.setData(dayStart, dayEnd, sunAlt, moonAlt, new java.util.ArrayList<>(), new java.util.ArrayList<>(), Fmt.timeFormat(this, tz));
        chart.setBody(flow.moon);
        // 4.11 (owner: "timeline graph doesn't show moon elevation"): 4.10 set Both on Line up a street's chart, not Now's
        chart.setBoth(nowBoth);
        chart.setCursor(cursorMs);
        chart.setListener(ms -> {
            cursorMs = ms;
            if (nowSeek != null) nowSeek.setTime(ms);
            updateNowRead();
            updateShadows();
            map.redraw();
        });
        sb.addView(chart, top(6));
        if (camLast) sb.addView(cam, top(10));
        // 5.26 (owner: "Pull up for the day is not correct here"): the notes went behind the day row's ?, so the sheet's
        // half height holds the whole day and says nothing about pulling (4.10's half stop under the chart went with them)
        View end = new View(this);
        sb.addView(end, new LinearLayout.LayoutParams(-1, Ui.dp(this, 8)));
        sheet.setHalfMark(end);
    }

    /** The time on the chart, and the body then: how high, which way, the light, how long a shadow is. */
    private void updateNowRead() {
        if (nowRead == null || here == null) return;
        // 4.10: with both, a line for each (the one chosen first)
        CharSequence text = readOf(flow.moon);
        if (nowBoth) {
            // 6.40 (a blind run: which arc is which): each body's name in the colour of its arc and curve
            text = new android.text.SpannableStringBuilder().append(bodyInk(readOf(flow.moon), flow.moon)).append("\n")
                    .append(bodyInk(readOf(!flow.moon), !flow.moon));
        }
        nowRead.setText(text);
        View zt = sheet.head.findViewWithTag("now_zone");
        if (zt instanceof TextView) ((TextView) zt).setText(Fmt.zoneName(tz) + " · "
                + Fmt.time(this, cursorMs, TimeZone.getDefault()) + " on your phone");
        View big = sheet.head.findViewWithTag("now_time");
        if (big instanceof TextView) {
            boolean isNow = Math.abs(cursorMs - System.currentTimeMillis()) < 60000;
            ((TextView) big).setText(isNow ? Fmt.time(this, cursorMs, tz) : Fmt.whenShort(this, cursorMs, tz));
            if (nowBack != null) nowBack.setVisibility(isNow ? View.GONE : View.VISIBLE);
        }
        if (nowGlyph != null && flow.moon) nowGlyph.setMoon((float) Astro.moonLit(cursorMs), Astro.moonWaxing(cursorMs));
    }

    /** "Sun" or "Moon" at the start of a line, in its own colour. */
    private CharSequence bodyInk(String words, boolean moonBody) {
        android.text.SpannableString s = new android.text.SpannableString(words);
        int end = moonBody ? 4 : 3;
        s.setSpan(new android.text.style.ForegroundColorSpan(Ui.readable(moonBody ? p.violet : p.amber)), 0, end, 0);
        s.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, end, 0);
        return s;
    }

    /** One body at the time on the chart: how high, which way, the light, how long a shadow is, when it comes up. */
    private String readOf(boolean moonBody) {
        double[] pos = moonBody ? Astro.moon(cursorMs, here.getLatitude(), here.getLongitude())
                : Astro.sun(cursorMs, here.getLatitude(), here.getLongitude());
        String light = moonBody ? Math.round(Astro.moonLit(cursorMs) * 100) + "% lit" : Light.name(Light.of(pos[1]));
        // 6.39: in words first ("Moon high in the south-east"), the degrees after
        String at = Fmt.compassWord(pos[0]);
        String where = pos[1] >= 0.5 ? Fmt.heightWord(pos[1]).replace("medium", "halfway up") + " in the " + at + ", " + Math.round(pos[1]) + "°\u00A0up"
                : pos[1] >= -1 ? "on the horizon in the " + at : "down";
        String shadow = "";
        if (!moonBody && pos[1] >= 1 && !nowBoth) {
            double len = 10 / Math.tan(Math.toRadians(pos[1]));
            shadow = " · a 10 m tree casts " + (len >= 400 ? "a shadow over 400 m" : Fmt.distance(len));
        }
        if (pos[1] < -1) {                    // 3.25 (B-07): at night, when it comes up
            long rise = nextRise(cursorMs, moonBody);
            // 6.38 (Ali: "Sun below the horizon, up tomorrow at 8:07 AM · Night" wrapped, "· Night" alone): shorter
            // 6.46: without the day: the next rise is what is meant, and the wrapped line took its height from the map
            if (rise > 0) where += " · rises at " + Fmt.time(this, rise, tz);
        }
        // 6.56: said in place of the rest, on one line: a second one would move the chart under the finger that drags it
        String behind = hillWords(moonBody, pos);
        if (behind != null) return (moonBody ? "Moon " : "Sun ") + (behind.contains(" from ")
                ? Math.round(pos[1]) + "°\u00A0up · " + behind : behind + " · " + Math.round(pos[1]) + "°\u00A0up");
        return (moonBody ? "Moon " : "Sun ") + where + " · " + light + shadow;
    }

    /** When the body next comes over the horizon after ms, within two days; 0 if not (polar night). */
    private long nextRise(long ms) { return nextRise(ms, flow.moon); }

    private long nextRise(long ms, boolean moonBody) {
        if (here == null) return 0;
        for (long t = ms; t < ms + 48 * 3600000L; t += 5 * 60000L) {
            if (heightHere(t, moonBody) < -0.5) continue;
            // 6.50: to the minute; one sunrise was "7:05" and "7:09" by when it was asked
            while (t - 60000L > ms && heightHere(t - 60000L, moonBody) >= -0.5) t -= 60000L;
            return t;
        }
        return 0;
    }

    private double heightHere(long t, boolean moonBody) {
        return (moonBody ? Astro.moon(t, here.getLatitude(), here.getLongitude()) : Astro.sun(t, here.getLatitude(), here.getLongitude()))[1];
    }

    private long nowFollow = Long.MIN_VALUE;    // the time Now shows while it follows the clock (3.25, B-07)

    /** Now's "Now" moves on with the clock while nobody has moved the time. */
    private final Runnable nowTick = new Runnable() {
        @Override public void run() {
            if (flow.current() != Flow.HERE || isFinishing() || cursorMs != nowFollow) return;
            long now = System.currentTimeMillis();
            if (frame == null) {
                if (Fmt.midnight(now, tz) != Fmt.midnight(cursorMs, tz)) {
                    cursorMs = now;
                    buildSheet();                     // a new day: the chart too
                    return;
                }
                cursorMs = now;
                nowFollow = now;
                updateNowRead();
                if (dayChart != null) dayChart.setCursor(now);
                if (nowSeek != null) nowSeek.setTime(now);
                updateShadows();
                map.redraw();
            }
            root.postDelayed(this, 30000);
        }
    };

    /** One day of the sun and moon at a place (Now has no line, so no lined-up moments). */
    private void buildDayAt(double lat, double lon, long ref) {
        dayStart = Fmt.midnight(ref, tz);
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(dayStart);
        c.add(Calendar.DAY_OF_YEAR, 1);
        dayEnd = c.getTimeInMillis();
        for (int i = 0; i < DAY_N; i++) {
            long t = dayStart + (dayEnd - dayStart) * i / (DAY_N - 1);
            double[] s = Astro.sun(t, lat, lon), m = Astro.moon(t, lat, lon);
            sunAz[i] = s[0];
            sunAlt[i] = s[1];
            moonAz[i] = m[0];
            moonAlt[i] = m[1];
        }
        sunHits = new java.util.ArrayList<>();
        moonHits = new java.util.ArrayList<>();
    }

    /**
     * The viewfinder from where you are, with no subject (3.24): aimed the way the body stands at the time on the
     * chart, Compass and the camera (AR) as in any shot. There is no line, so nothing is "lined up".
     */
    private void showNowFrame() {
        if (frame != null || here == null) return;
        double[] pos = nowBody();
        double aimAz = pos[1] > -6 ? pos[0] : 180;
        double[] far = Astro.destination(here.getLatitude(), here.getLongitude(), aimAz, 1000);
        FrameScreen.Line l = new FrameScreen.Line();
        l.youLat = here.getLatitude();
        l.youLon = here.getLongitude();
        l.subLat = far[0];
        l.subLon = far[1];
        l.free = true;
        l.height = 0;
        l.kind = 0;
        l.name = "Now";
        l.tz = tz;
        l.moon = flow.moon;
        l.both = nowBoth;                          // 4.10: Now's choice goes into the camera's view
        frame = new FrameScreen(this, this, l, cursorMs, focal, portrait);
        frame.setInsets(insetTop, insetBottom);
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1));
        pageIn(frame, PAGE_UP);
        setupWindow();
        hideSnack.run();
        guideOnce(Tutorial.Kind.FRAME);
    }

    // ---- saved lines and the trip ----

    private void showTrip() {
        if (trip != null) return;
        trip = new Trip(this, p, this);
        trip.setInsets(insetTop, insetBottom);
        root.addView(trip, new FrameLayout.LayoutParams(-1, -1));
        pageIn(trip, PAGE_TAB);
        if (online()) trip.nameUnnamed();
    }

    @Override public void closeTrip() {
        if (trip == null) return;
        View gone = trip;
        trip = null;
        pageOut(gone, PAGE_TAB);
        refresh(); // reminders or the line's name may have changed
    }

    @Override public Trip.Line mapLine() {
        if (you == null || subject == null) return null;
        Trip.Line l = new Trip.Line(mapLineId, subjectName == null ? "" : subjectName, you.getLatitude(), you.getLongitude(),
                subject.getLatitude(), subject.getLongitude(), mode);
        l.height = subjectHeight;
        l.kind = subjectKind;
        l.panDeg = flow.current() == Flow.SHOT ? shotPan : 0;
        l.pitch = flow.current() == Flow.SHOT ? shotPitch : Double.NaN;
        return l;
    }

    @Override public void mapLineIs(Trip.Line l) {
        // Reminders already set for this line's moments move with it to the saved line.
        long now = System.currentTimeMillis();
        java.util.Set<String> mine = new java.util.HashSet<>();
        for (int k = 0; k < 2; k++) {
            Astro.Found f = k == 0 ? foundSun : foundMoon;
            if (f == null) continue;
            for (Astro.Hit h : new Astro.Hit[]{f.next, f.low}) {
                if (h != null) mine.add(Reminders.key(MAP_LINE, k == 1, h.timeMs));
            }
        }
        for (Reminders.Item i : Reminders.all(this)) {
            if (!MAP_LINE.equals(mapLineId) || !mine.contains(i.key)) continue;
            Reminders.remove(this, i.key);
            if (i.timeMs <= now) continue;
            String rest = i.key.substring(i.key.indexOf(':'));
            Reminders.add(this, new Reminders.Item(l.id + rest, i.timeMs, i.title, l.name + " · " + i.text));
            Shoots.rekey(this, i.key, l.id + rest);
        }
        mapLineId = l.id;
        saveState();
    }

    @Override public void showOnMap(Trip.Line l) {
        openLine(l);
        closeTrip();
        map.view().post(() -> { if (you != null && subject != null) fit(you, subject); });
    }

    /** A moment in the Saved list was tapped: its line goes on the map and the Frame opens at that time. */
    @Override public void showMoment(Trip.Line l, long ms, boolean moon) {
        flow.moon = moon;
        prefs.edit().putBoolean("moon", moon).apply();
        p.setMoon(moon);
        openLine(l);
        closeTrip();
        map.view().post(() -> { if (you != null && subject != null) fit(you, subject); });
        fromSaved = true;                          // Back from it returns to Saved (Ali, 3.3); first, for the step bar
        goShot(ms);
        setOrigin(l.id);
        showFrame(ms);
    }

    private void openLine(Trip.Line l) { openLine(l, false); }

    /** The line on the map; a shot (asShot) reopens in the tool it was made in (3.25, phase 3 B-14). */
    private void openLine(Trip.Line l, boolean asShot) {
        editHeld = null;                           // 6.47: a shot opened starts from itself, not from an older edit
        editTaken = "";
        keptCompose = null;
        you = new GeoPoint(l.youLat, l.youLon);
        subject = new GeoPoint(l.subLat, l.subLon);
        mode = l.mode;
        mapLineId = l.id;
        subjectName = l.subjectName;              // as it was when saved (Ali, 3.3)
        subjectHeight = l.height;
        subjectKind = l.kind;
        heightFrom = l.height > 0 ? H_YOU : H_NONE;   // 6.26: a shot saved with no height reopens as a line of sight
        setExtras(l.extras, l.hide, l.both);      // 6.3
        backupYou = backupSubject = null;
        tab = 0;
        prefs.edit().putInt("mode", mode).apply();
        saveState();
        int t = asShot && (l.tool == Flow.BUILD || l.tool == Flow.FIND) ? l.tool : Flow.LINE;
        flow.start(t);
        flow.go(t == Flow.LINE ? Flow.WHEN : Flow.SHOT);
        enterStep();
    }

    // ---- reminders ----

    @Override public void toggleReminder(Reminders.Item item, Trip.Line line, Runnable changed) {
        if (Reminders.has(this, item.key)) {
            Reminders.remove(this, item.key);
            changed.run();
            say("Reminder taken off.", "Undo", () -> {
                if (item.timeMs > System.currentTimeMillis()) Reminders.add(this, item);
                if (trip != null) trip.refresh();
                else if (frame == null) buildSheet();
            });
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pendingReminder = item;
            pendingChanged = changed;
            pendingLine = line;
            // 6.43 (every blind run: "reminders ask two questions"): Remind me was just pressed, so Android's own question
            // needs none of ours before it (6.16 had one)
            why("Reminders are notifications: allow them to be told 30 minutes before.");
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
            return;
        }
        setReminder(item, line, changed);
    }

    /** Plans the shoot: the reminder, and with it where and how it is shot, so it opens by itself from Shoots. */
    private void setReminder(Reminders.Item item, Trip.Line line, Runnable changed) {
        if (item.timeMs <= System.currentTimeMillis()) {
            say("That moment has passed.");
            return;
        }
        Reminders.add(this, item);
        Shoots.put(this, item.key, item.timeMs, line, focal, portrait);
        // 6.43 (blind runs: "8:47 AM there (7:47 AM your time) means holding two times in mind"): no clock time at all
        String when = item.timeMs - Reminders.LEAD_MS < System.currentTimeMillis()
                ? "Under 30 minutes to go, so the reminder comes now."
                : savedByBell ? "Saved, with a reminder 30 minutes before." : "Reminder set, 30 minutes before the shot.";
        if (savedByBell && when.startsWith("Under")) when = "Saved. " + when;
        // which shot, by its body and time: "Saved, with a reminder" left a tester unsure if it was the moon on screen
        if (remindedBack) when = "For your shot, the " + (flow.moon ? "moon" : "sun") + " at " + Fmt.time(this, item.timeMs, tz) + ". " + when;
        // 6.46: the moon looked at, not the shot: said, since a shot of its own is kept with it
        if (lookSaid != null) when = lookSaid + ": saved" + (when.startsWith("Under") ? ". " + when : ", with a reminder 30 minutes before.");
        lookSaid = null;
        remindedBack = false;
        savedByBell = false;
        say(when);
        if (changed != null) changed.run();
    }

    // ---- saving as you go ----

    private void loadState() {
        if (!prefs.contains("home_moon")) prefs.edit().putBoolean("home_moon", prefs.getBoolean("moon", false)).apply();   // 6.39
        loadShot();
        flow.moon = prefs.getBoolean("moon", Flow.decode(prefs.getString("flow", null)).moon);
        p.setMoon(flow.moon);
        focal = prefs.contains("focal_mm") ? prefs.getFloat("focal_mm", 35)
                : FrameMath.FOCALS[Math.max(0, Math.min(FrameMath.FOCALS.length - 1, prefs.getInt("focal", 2)))];
        portrait = prefs.getBoolean("portrait", false);
        if (prefs.contains("cam_lat")) {
            map.setCenter(new GeoPoint(Double.parseDouble(prefs.getString("cam_lat", "0")),
                    Double.parseDouble(prefs.getString("cam_lon", "0"))), Double.parseDouble(prefs.getString("cam_zoom", "3")));
        } else if (you != null) {
            map.setCenter(you, 14.0);
        } else {
            map.setCenter(new GeoPoint(20.0, 10.0), 3.0);
        }
    }

    /** The shot in hand as it is kept: its points, its moment and the choices made for it. */
    private void loadShot() {
        mode = prefs.getInt("mode", 0);
        streetSet = readStreet(prefs.getString("street_set", null));
        loadFind();
        lineSits = prefs.getInt("line_sits", 0);
        if (lineSits >= 1 && lineSits <= 3) lineSits = 0;   // 3.24: the pictures went; Any height until a height is dragged
        float old = prefs.getFloat("line_angle", 4f);       // 3.13's single angle becomes a range of the same width
        lineLo = prefs.getFloat("line_lo", old - (float) ANGLE_SLACK);
        lineHi = prefs.getFloat("line_hi", old + (float) ANGLE_SLACK);
        shotMs = prefs.getLong("shot_ms", 0);
        try {
            shotPan = Double.parseDouble(prefs.getString("shot_pan", "0"));
            String sp = prefs.getString("shot_pitch", "");
            shotPitch = sp.isEmpty() ? Double.NaN : Double.parseDouble(sp);
        } catch (NumberFormatException e) {
            shotPan = 0;
            shotPitch = Double.NaN;
        }
        savedShotId = prefs.getString("saved_shot", null);
        originShotId = prefs.getString("origin_shot", null);
        shotExtras = prefs.getString("shot_extras", null);   // 6.3
        shotHide = prefs.getBoolean("shot_hide", false);
        shotBoth = prefs.getBoolean("shot_both", false);
        aiWords = prefs.getString("ai_words", "");
        drone = prefs.getBoolean("drone", false);
        mapLineId = prefs.getString("map_line_id", MAP_LINE);
        you = load("you");
        subject = load("subject");
        asideYou = load("aside");
        subjectName = prefs.getString("subject_name", null);
        subjectHeight = prefs.getFloat("subject_h", 0);
        heightFrom = prefs.getString("subject_hfrom", H_KIND);
        if (H_LOOKING.equals(heightFrom)) heightFrom = H_KIND;
        subjectKind = Math.max(0, Math.min(FrameMath.KINDS.length - 1, prefs.getInt("subject_kind", 3)));
        armed = subject != null ? 1 : 0;
    }

    // ---- 6.40: the shot in hand while a new path has no point of its own ----

    /** What the shot in hand is made of, in the settings. */
    private static final String[] IN_HAND = {"you_lat", "you_lon", "subject_lat", "subject_lon", "aside_lat", "aside_lon",
            "map_line_id", "subject_name", "subject_h", "subject_kind", "subject_hfrom", "mode", "street_set", "line_sits", "line_lo", "line_hi",
            "shot_ms", "shot_pan", "shot_pitch", "saved_shot", "origin_shot", "shot_extras", "shot_hide", "shot_both", "ai_words",
            "drone", "drone_hand", "stand_target", "from_todo", "find_sits", "find_alt", "find_lo", "find_hi", "find_fixed",
            "find_dmin", "find_dmax", "find_behind", "find_light", "find_chosen", "find_light_hand", "find_full", "find_sky", "find_beside", "find_lens_lo",
            "find_lens_hi", Window.FIND};

    /** The shot in hand as it was when the Shot planner was opened, until the new path has its first point; null: none. */
    private java.util.Map<String, Object> inHand;

    /**
     * 6.40 (audit: going in to look at the Shot planner, then Back, threw the shot in hand away): the points leave the map
     * but stay kept, with every choice; the new path's first point lets go of them, Home before that brings them back.
     */
    private void holdShot() {
        if (inHand == null) {
            inHand = new java.util.HashMap<>();
            java.util.Map<String, ?> all = prefs.getAll();
            for (String k : IN_HAND) if (all.get(k) != null) inHand.put(k, all.get(k));
        }
        if (you != null) asideYou = you;           // back on Home it comes back, as when a tool set You aside
        you = subject = null;
        subjectName = null;
        armed = 0;
        mapLineId = MAP_LINE;
    }

    private void putBackShot() {
        if (inHand == null) return;
        putBack(inHand, IN_HAND);
        inHand = null;
        loadShot();
        fromTodo = prefs.getString("from_todo", null);
        findRuns = null;
        findKey = "";
        findPick = -1;
    }

    private void putBack(java.util.Map<String, Object> from, String[] keys) {
        SharedPreferences.Editor e = prefs.edit();
        for (String k : keys) {
            if (k.equals("ai_words") && !aiWords.trim().isEmpty()) continue;   // typed since: those stay
            Object v = from.get(k);
            if (v == null) e.remove(k);
            else if (v instanceof String) e.putString(k, (String) v);
            else if (v instanceof Float) e.putFloat(k, (Float) v);
            else if (v instanceof Integer) e.putInt(k, (Integer) v);
            else if (v instanceof Long) e.putLong(k, (Long) v);
            else if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
        }
        e.apply();
    }

    // ---- 6.47: a finished shot's steps again (owner: "when I open a saved shot I want the possibility to go back and edit
    // all options, including building the shot") ----

    /** The picture's own choices beside {@link #IN_HAND}: the lens and Compose it yourself's. */
    private static final String[] PICTURE = {"focal_mm", "portrait", Window.BUILD, "compose_top", "compose_top_for", "stand_place",
            "moon_full", "frame_pan", "frame_pitch"};

    /** The shot as it was when Edit was pressed ("~flow", "~saved", "~step": where), until the change is taken; null: none. */
    private java.util.HashMap<String, Object> editHeld;
    /** The shot an edit ended in: pressing Edit again goes on with those choices, and does not read them off the shot. */
    private String editTaken = "";
    /** The day Where to stand opens on: the shot's own (0: the soonest). */
    private volatile long findWant;

    private String shotKey() {
        return you == null || subject == null ? "" : you.getLatitude() + "," + you.getLongitude() + "," + subject.getLatitude() + ","
                + subject.getLongitude() + "," + shotMs + "," + flow.moon;
    }

    ComposeScreen composeForTest() { return compose; }

    /** Your shot's Edit. */
    private void editThis() {
        Trip.Line s = savedShot();
        if (s == null) s = originShot();
        Trip.TripDef in = null;
        if (s != null && s.trip != null && savedShot() != null) for (Trip.TripDef t : Trip.loadTrips(this)) if (t.id.equals(s.trip)) in = t;
        final Trip.TripDef trip = in;
        final Trip.Line l = s;
        editList(subjectName, street(), shotHide, flow.moon, trip == null ? null : () -> {
            prefs.edit().putString("plan_edit_shot", l.id).apply();
            replan(trip, l.city);
            prefs.edit().putString("plan_from_shot", l.id).apply();
        }, null);
    }

    @Override public void editShot(Trip.Line l, Runnable quick) {
        boolean street = l.tool != Flow.BUILD && l.tool != Flow.FIND && l.height <= 0;
        editList(l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : l.name, street, l.hide, l.moon, quick, () -> openShot(l));
    }

    /** Every step the shot can go back to, each set as the shot is; {@code first}: opens the shot (from Saved). */
    private void editList(String name, boolean street, boolean gap, boolean moon, Runnable quick, Runnable first) {
        List<String> names = new ArrayList<>(), lines = new ArrayList<>();
        List<Ui.Icon> icons = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        String b = moon ? "moon" : "sun";
        if (quick != null) {
            names.add("Quick changes"); lines.add("Another day, closer, or ask Claude"); icons.add(Ui.Icon.EDIT); runs.add(quick);
        }
        if (!street && !gap) editRow(names, lines, icons, runs, "How you want it", "Light, height, distance, days",
                moon ? Ui.Icon.MOON : Ui.Icon.SUN, first, Flow.FIND, Flow.SUN);
        if (!gap) editRow(names, lines, icons, runs, "Compose it yourself", "Drag the " + b + " in the picture",
                Ui.Icon.VIEWFINDER, first, Flow.BUILD, Flow.COMPOSE);
        editRow(names, lines, icons, runs, "When", "Other times from the same spot", Ui.Icon.CLOCK, first, Flow.LINE, Flow.WHEN);
        editRow(names, lines, icons, runs, "Your spot", "Move where you stand", Ui.Icon.LOCATE, first, Flow.LINE, Flow.YOU);
        if (!gap) editRow(names, lines, icons, runs, street ? "The street" : "Your subject", street ? "Another street" : "Move it, or change its height",
                street ? Ui.Icon.TOOL_LINE : Ui.Icon.TOOL_FIND, first, street ? Flow.LINE : Flow.FIND, Flow.SUBJECT);
        PickSheet.open(this, p, "Edit " + (name == null || name.isEmpty() ? "this shot" : name), names.toArray(new String[0]),
                lines.toArray(new String[0]), null, icons.toArray(new Ui.Icon[0]), null, -1, i -> runs.get(i).run());
    }

    private void editRow(List<String> names, List<String> lines, List<Ui.Icon> icons, List<Runnable> runs, String name, String line,
                         Ui.Icon icon, Runnable first, int tool, int step) {
        names.add(name);
        lines.add(line);
        icons.add(icon);
        runs.add(() -> {
            if (first != null) first.run();
            startEdit(tool, step);
        });
    }

    /** Back to a step of the shot shown, its choices read off the shot itself; Back from it puts everything back. */
    private void startEdit(int tool, int step) {
        if (you == null || subject == null) return;
        Trip.Line s = savedShot();
        if (s != null) setOrigin(s.id);            // Save asks: Replace it, or New shot
        saveState();
        java.util.HashMap<String, Object> held = new java.util.HashMap<>();
        java.util.Map<String, ?> all = prefs.getAll();
        for (String[] ks : new String[][]{IN_HAND, PICTURE}) for (String k : ks) if (all.get(k) != null) held.put(k, all.get(k));
        held.put("~flow", flow.encode());
        held.put("~saved", fromSaved);
        boolean again = editTaken.equals(shotKey());
        boolean picture = again && keptCompose != null;
        GeoPoint at = you;
        String days = editDays();
        if (tool == Flow.FIND && !(again && flow.tool == Flow.FIND)) seedFind(days);
        if (tool == Flow.LINE) {                   // any height: nothing of an older street's leaves this one's times out
            lineSits = 0;
            tab = 0;
            searchFrom = 0;
            prefs.edit().putInt("line_sits", 0).apply();
        }
        if (step == Flow.COMPOSE && !picture) {
            keptCompose = null;
            Window.set(this, Window.BUILD, days.isEmpty() ? shotMs - System.currentTimeMillis() < 42 * Spots.DAY ? "w6"
                    : "dates:" + Fmt.midnight(shotMs - 14 * Spots.DAY, tz) + ":42" : days);
        }
        flow.start(tool);
        flow.go(step);
        flow.edit = true;
        held.put("~step", flow.step);
        editHeld = held;
        hideSnack.run();
        enterStep();
        if (step == Flow.COMPOSE && !picture && compose != null) compose.seed(at.getLatitude(), at.getLongitude(), shotMs, shotPan, shotPitch);
        if (flow.current() == Flow.SUBJECT) map.setCenter(subject, Double.NaN);
    }

    /** The days an edit looks in: the shot's own trip, while the shot is on it; "" for the tool's usual ones. */
    private String editDays() {
        Trip.Line o = originShot();
        Trip.TripDef t = o == null || o.trip == null ? null : Window.trip(this, o.trip);
        return t != null && shotMs > t.start - Spots.DAY / 2 && shotMs < t.start + t.days * Spots.DAY + Spots.DAY / 2 && t.start + t.days * Spots.DAY > System.currentTimeMillis() ? "trip:" + t.id : "";
    }

    /** How you want it as the shot is: the side, where the body sits, its height and the distance, each with a little room. */
    private void seedFind(String days) {
        double la = subject.getLatitude(), lo = subject.getLongitude();
        double dist = Astro.distance(you.getLatitude(), you.getLongitude(), la, lo), h = heightNow();
        double[] now = flow.moon ? Astro.moon(shotMs, la, lo) : Astro.sun(shotMs, la, lo);
        double[] later = flow.moon ? Astro.moon(shotMs + 600_000L, la, lo) : Astro.sun(shotMs + 600_000L, la, lo);
        if (heightNow() <= 0) h = FrameMath.KIND_HEIGHTS[subjectKind];     // a street's far end taken as a subject
        findBehind = mode == 1 ? 1 : 0;
        findLight = later[1] > now[1] ? Spots.RISES : Spots.SETS;
        findLightHand = findChosen = true;
        findSits = Spots.ON_TOP;
        double best = 1e9;
        for (int i = Spots.HORIZON; i <= Spots.ON_TOP && findBehind == 0; i++) {
            double d = Math.abs(now[1] - FrameMath.targetAlt(i, h, dist, -FrameMath.EYE));
            if (d < best) { best = d; findSits = i; }
        }
        double off = FrameMath.diff(now[0], Astro.bearing(you.getLatitude(), you.getLongitude(), la, lo));
        findBeside = findBehind == 0 && off > 0.3 && off < 5;
        findLo = (float) Math.max(0, Math.min(38, now[1] - 1));
        findHi = (float) Math.min(40, Math.max(findLo + 1, now[1] + 1));
        findLensLo = 14;
        findLensHi = 400;
        findFixed = true;
        findDMin = Math.max(Spots.NEAREST, dist * 0.8);
        findDMax = Math.min(Spots.FARTHEST, dist * 1.25);
        findSky = 0;
        if (flow.moon) while (findFull > 0 && Astro.moonLit(shotMs) < FIND_FULL_LIT[findFull]) findFull--;
        findMore = false;
        Window.set(this, Window.FIND, days);
        double[] w = findAsk().works();
        if (w[0] > w[1] + 1e-6) {                  // framed freely, or on a slope: the heights nearest it that work there
            double[] fit = findAsk().fitHeights();
            if (fit != null) {
                findLo = (float) fit[0];
                findHi = (float) fit[1];
            } else findFixed = false;
        }
        saveFind();
        findRuns = null;
        findKey = "";
        findPick = -1;
        findFit = true;
        findWant = shotMs;
    }

    /** Back from the step an edit began with: the shot, its choices and the picture's as they were. False: not there. */
    private boolean backFromEdit() {
        if (editHeld == null || !flow.edit || flow.branched() || flow.current() == Flow.SHOT || flow.tool == Flow.HOME) return false;
        Object at = editHeld.get("~step");
        if (at instanceof Integer && flow.step > (Integer) at) return false;
        java.util.HashMap<String, Object> held = editHeld;
        editHeld = null;
        putBack(held, IN_HAND);
        putBack(held, PICTURE);
        loadShot();
        focal = prefs.getFloat("focal_mm", (float) focal);
        portrait = prefs.getBoolean("portrait", portrait);
        findRuns = null;
        findKey = "";
        findPick = -1;
        findWant = 0;
        removeCompose();
        keptCompose = null;
        editTaken = "";
        flow = Flow.decode((String) held.get("~flow"));
        if (p.moon() != flow.moon) shotBody(flow.moon);
        fromSaved = Boolean.TRUE.equals(held.get("~saved"));
        sheet.setStop(Sheet.HALF, false);
        enterStep();
        map.view().post(() -> { if (you != null && subject != null) fit(you, subject); });
        return true;
    }

    /** The route Continue goes back to: never Now's, never the bare question's, not before a path has a point (6.40). */
    private void keepRoute() {
        if (flow.tool == Flow.NOW || flow.tool == Flow.ONE || flow.tool == Flow.HOME || inHand != null) return;
        prefs.edit().putString("flow", flow.encode()).apply();
    }

    /**
     * 6.40 (audit: after "full moon in January, by drone" in Describe it, the next subject looked only in those days, by
     * drone, in a dark sky, and nothing said so): an answer of the Shot planner's question starts from known choices. On
     * foot or drone is a habit, so the one set by hand stays; Describe it's own does not.
     */
    private void freshChoices() {
        aiFail = "";
        findSits = Spots.ON_TOP;
        findLo = 3;
        findHi = 8;
        findBehind = 0;
        findBeside = false;
        findFixed = false;
        findLight = Spots.ANY;
        findLightHand = findChosen = false;
        findFull = 1;
        findSky = 0;
        findLensLo = 14;
        findLensHi = 400;
        findMore = false;
        findPick = -1;
        findFit = true;
        saveFind();
        findWant = 0;
        // 6.47: Compose it yourself's too: a shot changed just before leaves nothing in the next one
        prefs.edit().remove(Window.BUILD).remove("compose_top").remove("compose_top_for").remove("stand_place").remove("moon_full")
                .remove("frame_pan").remove("frame_pitch").apply();
        Window.set(this, Window.FIND, "");
        mode = 0;
        lineSits = 0;
        heightOpen = false;
        searchFrom = 0;
        if (prefs.contains("drone_hand")) drone = prefs.getBoolean("drone_hand", false);
        prefs.edit().putInt("mode", 0).putInt("line_sits", 0).putBoolean("drone", drone).remove("drone_hand").apply();
    }

    private GeoPoint load(String key) {
        if (!prefs.contains(key + "_lat")) return null;
        return new GeoPoint(Double.parseDouble(prefs.getString(key + "_lat", "0")),
                Double.parseDouble(prefs.getString(key + "_lon", "0")));
    }

    private void saveState() {
        if (inHand != null) {                      // 6.40: the shot in hand stays until the new path has a point
            if (you == null && subject == null) return;
            inHand = null;
            keepRoute();
        }
        SharedPreferences.Editor e = prefs.edit();
        put(e, "you", you);
        put(e, "subject", subject);
        put(e, "aside", asideYou);
        e.putString("map_line_id", mapLineId);
        if (subjectName == null) e.remove("subject_name"); else e.putString("subject_name", subjectName);
        e.putFloat("subject_h", (float) subjectHeight).putInt("subject_kind", subjectKind).putString("subject_hfrom", heightFrom);
        e.apply();
    }

    private static void put(SharedPreferences.Editor e, String key, GeoPoint g) {
        if (g == null) {
            e.remove(key + "_lat").remove(key + "_lon");
        } else {
            e.putString(key + "_lat", Double.toString(g.getLatitude()));
            e.putString(key + "_lon", Double.toString(g.getLongitude()));
        }
    }

    @Override protected void onStart() {
        super.onStart();
        map.onStart();
    }

    private android.net.ConnectivityManager.NetworkCallback netBack;

    /** When a network comes back, the outbox is sent (publishing works offline: it only waits). */
    private void watchNetwork() {
        if (netBack != null) return;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            netBack = new android.net.ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network n) {
                    Social.sync(MainActivity.this, MainActivity.this::savedCameIn);
                    runOnUiThread(() -> { if (people != null) people.networkBack(); });     // 6.40: People asks again by itself
                }
            };
            cm.registerDefaultNetworkCallback(netBack);
        } catch (RuntimeException e) {
            netBack = null;                       // no permission or no service: the sync on opening still runs
        }
    }

    @Override protected void onResume() {
        super.onResume();
        map.onResume();
        Social.sync(this, this::savedCameIn);     // what waited for a network goes up now (server 0.1)
        watchNetwork();
        checkActivity();
        PeopleCheck.plan(this);
    }

    /** Shots or trips came from the account (5.18): Saved, if it is open, shows them (and saves nothing stale over them). */
    private void savedCameIn() {
        if (trip != null) trip.reload();
    }

    /** 5.29: signed in or the account made: the account's shots and trips come down at once. */
    void syncSaved() {
        Social.sync(this, this::savedCameIn);
    }

    @Override protected void onPause() {
        super.onPause();
        map.onPause();
        GeoPoint c = map.center();
        prefs.edit().putString("cam_lat", Double.toString(c.getLatitude()))
                .putString("cam_lon", Double.toString(c.getLongitude()))
                .putString("cam_zoom", Double.toString(map.zoom())).apply();
        NearLight.keep(this);                     // 6.40: where the phone is, for the light at guides you saved
        Notes.planLater(this);                    // 6.40: what was saved or planned here may be asked about later
    }

    @Override protected void onStop() {
        super.onStop();
        map.onStop();
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        map.onLowMemory();
    }

    @Override protected void onDestroy() {
        if (netBack != null) {
            try {
                ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(netBack);
            } catch (RuntimeException ignored) {
            }
            netBack = null;
        }
        generation++;
        super.onDestroy();
        map.onDestroy();
    }

    // ---- the line on the map ----

    /** The time of the drawn day (3.20) whose place on the body's path is nearest this point of the map (6.50: by height too). */
    private long timeAtFinger(float x, float y, Point a, long near) {
        double r = dayRoom()[2], span = dayEnd - dayStart;
        double f = FrameMath.onDome(flow.moon ? moonAz : sunAz, flow.moon ? moonAlt : sunAlt, map.bearing(), map.tilt(),
                (x - a.x) / r, (y - a.y) / r, Math.max(0, Math.min(1, (near - dayStart) / span)));
        return Math.min(dayEnd - 60_000L, dayStart + Math.round(span * f));
    }

    /** The Day chart, opened at this time (3.20: after dragging the sun on All times). */
    private void openDayAt(long ms) {
        cursorMs = ms;
        dayPicked = true;
        tab = 1;
        buildSheet();
        if (sheet.stop() != Sheet.HALF) sheet.setStop(Sheet.HALF, true);
        else refitMap();
        say("The day at " + Fmt.time(this, ms, tz) + ". Drag the " + (flow.moon ? "moon" : "sun") + " or the chart for another time.");
    }

    private final class LineLayer implements GeoMap.Layer {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path trail = new android.graphics.Path();
        private int drag;   // 0 none, 1 you, 2 subject, 3 the sun or moon on its day path (3.20)
        // 6.38 (Ali, 6.37 round 3: a tap beside the far end, on "Where will you stand?", moved the far end): a pin moves
        // only once the finger has really moved; a plain tap on it is a tap on the map
        private float downX, downY;
        private boolean dragMoved;
        private float badgeX = Float.NaN, badgeY;          // the sun at the end of the line, for taps
        private float dayX = Float.NaN, dayY;              // the body on its day path, for dragging (3.20)
        private long dragMs;                               // the time the dragged body stands at

        LineLayer() {
            labelText.setTextSize(Ui.spPx(MainActivity.this, 12.5f));
            labelText.setTypeface(Ui.font(MainActivity.this, 700));
            labelText.setTextAlign(Paint.Align.CENTER);
            labelEdge.setStyle(Paint.Style.STROKE);
        }

        boolean onSunBadge(Point t) {
            return !Float.isNaN(badgeX) && Math.hypot(t.x - badgeX, t.y - badgeY) < Ui.dp(MainActivity.this, 28);
        }


        // Grab a point and drag it. Dragging does not pan the map; dropping it works out the answer again.
        @Override
        public boolean onTouch(android.view.MotionEvent e, GeoMap mv) {
            if (flow.current() == Flow.HERE) return onTouchHere(e, mv);
            if (covered() || (you == null && subject == null) || !mv.ready()) return false;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    GeoMap pr = mv;
                    float reach = Ui.dp(MainActivity.this, 30);
                    double da = Double.MAX_VALUE;
                    if (you != null) {
                        Point a = pr.toPixels(you);
                        float bodyUp = 9 * 2f * Ui.dp(MainActivity.this, 1);   // the pin's round head sits above its tip
                        da = Math.min(Math.hypot(e.getX() - a.x, e.getY() - a.y),
                                Math.hypot(e.getX() - a.x, e.getY() - (a.y - bodyUp)));
                    }
                    double db = Double.MAX_VALUE;
                    if (subject != null) {
                        Point b = pr.toPixels(subject);
                        db = Math.hypot(e.getX() - b.x, e.getY() - b.y);
                    }
                    // 6.50: high up the body stands near your pin; the nearer of the two is the finger's
                    double dc = Float.isNaN(dayX) ? Double.MAX_VALUE : Math.hypot(e.getX() - dayX, e.getY() - dayY);
                    if (Math.min(da, db) > reach || dc < Math.min(da, db)) {
                        // 3.20 (owner: "allow me to move the day by dragging the sun"): the body on its day path
                        // follows the finger round you; the time is the one its path passes there.
                        if (dc > reach) return false;
                        drag = 3;
                        dragMs = tab == 1 ? cursorMs : pathMs;
                        mv.view().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        mv.redraw();
                        return true;
                    }
                    drag = db <= da ? 2 : 1;
                    downX = e.getX();
                    downY = e.getY();
                    dragMoved = false;
                    backupYou = backupSubject = null;
                    dragBefore = new PinsBefore();
                    mv.view().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    mv.redraw();
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE:
                    if (drag == 0) return false;
                    if (drag == 3) {
                        Point a = mv.toPixels(centre());
                        if (a == null) return true;
                        long t = timeAtFinger(e.getX(), e.getY(), a, dragMs);
                        if (t / 60000 != dragMs / 60000) {
                            dragMs = t;
                            if (tab == 1) {
                                cursorMs = t;
                                if (dayChart != null) dayChart.setCursor(t);
                                updateReadouts();
                                updateShadows();
                            }
                        }
                        mv.redraw();
                        return true;
                    }
                    if (!dragMoved) {
                        float slop = android.view.ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
                        if (Math.hypot(e.getX() - downX, e.getY() - downY) < slop) return true;
                        dragMoved = true;
                    }
                    // the point rides above the finger, in sight
                    GeoPoint moved = mv.fromPixels(e.getX(), e.getY() - Ui.dp(MainActivity.this, 36));
                    if (drag == 1) you = moved; else { subject = moved; subjectName = null; }
                    mv.redraw();
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (drag == 0) return false;
                    if (drag == 3) {
                        drag = 0;
                        mv.view().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        if (tab != 1) openDayAt(dragMs);    // All times: the Day chart opens at the time picked
                        else mv.redraw();
                        return true;
                    }
                    boolean wasYou = drag == 1;
                    drag = 0;
                    if (!dragMoved) {                       // a tap, not a drag: the map's (it places the step's point)
                        dragBefore = null;
                        mv.redraw();
                        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                            GeoPoint g = mv.fromPixels(e.getX(), e.getY());
                            if (g != null && !editing && !zoomFirst(g)) tapMap(g);
                        }
                        return true;
                    }
                    if (wasYou) dropPin();
                    else lookUpHeight(subject);
                    mapLineId = MAP_LINE;
                    retimeShot = flow.current() == Flow.SHOT;   // dragged on Your shot: a new moment
                    mv.view().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    saveState();
                    refresh();
                    if (dragBefore != null) dragBefore.offer(wasYou);
                    dragBefore = null;
                    return true;
                default:
                    return drag != 0;
            }
        }

        /** Now (3.24): drag the pin to look from elsewhere, or the body on its day path for another time. */
        private boolean onTouchHere(android.view.MotionEvent e, GeoMap mv) {
            if (covered() || here == null || !mv.ready()) return false;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    float reach = Ui.dp(MainActivity.this, 30);
                    Point a = mv.toPixels(here);
                    float bodyUp = 9 * 2f * Ui.dp(MainActivity.this, 1);
                    double da = a == null ? Double.MAX_VALUE : Math.min(Math.hypot(e.getX() - a.x, e.getY() - a.y),
                            Math.hypot(e.getX() - a.x, e.getY() - (a.y - bodyUp)));
                    double dc = Float.isNaN(dayX) ? Double.MAX_VALUE : Math.hypot(e.getX() - dayX, e.getY() - dayY);
                    if (da <= reach && da <= dc) { drag = 1; hereBefore = here; }      // 6.50: the nearer of the two
                    else if (dc <= reach) {
                        drag = 3;
                        dragMs = cursorMs;
                    } else return false;
                    mv.view().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    mv.redraw();
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE:
                    if (drag == 0) return false;
                    if (drag == 3) {
                        Point a = mv.toPixels(here);
                        if (a == null) return true;
                        long t = timeAtFinger(e.getX(), e.getY(), a, dragMs);
                        if (t / 60000 != dragMs / 60000) {
                            dragMs = t;
                            cursorMs = t;
                            if (dayChart != null) dayChart.setCursor(t);
                            updateNowRead();
                            updateShadows();
                        }
                    } else {
                        here = mv.fromPixels(e.getX(), e.getY() - Ui.dp(MainActivity.this, 36));
                    }
                    mv.redraw();
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (drag == 0) return false;
                    boolean moved = drag == 1;
                    drag = 0;
                    mv.view().performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (moved) {
                        placeHere(here);
                        final GeoPoint back = hereBefore;   // 6.19.3: the pin's move can be undone
                        if (back != null) say("Your place moved.", "Undo", () -> {
                            if (flow.current() == Flow.HERE) placeHere(back);
                        });
                    } else mv.redraw();
                    return true;
                default:
                    return drag != 0;
            }
        }

        @Override
        public void draw(Canvas c, GeoMap mv) {
            if (!mv.ready()) return;
            float k = Ui.dp(MainActivity.this, 1);
            GeoMap pr = mv;
            placed.clear();
            for (GeoPoint g : new GeoPoint[]{you, subject}) {   // 6.39: the sun's time is written before the dots are drawn
                Point dot = g == null || map == null ? null : map.toPixels(g);
                float r = Ui.dp(MainActivity.this, 12);
                if (dot != null) placed.add(new RectF(dot.x - r, dot.y - r, dot.x + r, dot.y + r));
            }
            badgeX = Float.NaN;
            dayX = Float.NaN;
            nearPin.clear();
            if (flow.current() == Flow.HERE) {          // Now (3.24): where you are and the day round it, nothing else
                if (here == null) return;
                drawMine(c, pr, k);
                if (editing) return;
                Point a = pr.toPixels(here);
                if (a == null) return;
                drawDay(c, a, k, drag == 3 ? dragMs : cursorMs);
                drawYou(c, a, k, false);
                overPin(c, a, k);
                return;
            }

            if (held != null) {                         // where the map is being held, waiting for an answer
                Point h = pr.toPixels(held);
                paint.setShader(null);
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(p.accent);
                c.drawCircle(h.x, h.y, 11 * k, paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(h.x, h.y, 3 * k, paint);
            }

            drawMine(c, pr, k);
            if (editing) return;                        // 6.30: the edit screen shows the buildings, nothing else
            if (flow.tool == Flow.STAND && you != null) {   // 6.2 (owner): your spot with the sun's and moon's arcs round it
                Point a = pr.toPixels(you);
                if (a == null) return;
                Point b = subject != null && standTarget() ? pr.toPixels(subject) : null;
                if (b != null) {                            // 6.19.2: the subject looked at, and the line to it
                    paint.setShader(null);
                    paint.setPathEffect(null);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setStrokeWidth(8 * k);
                    paint.setColor(Ui.withAlpha(p.night ? 0xFF000000 : 0xFFFFFFFF, 140));
                    c.drawLine(a.x, a.y, b.x, b.y, paint);
                    paint.setStrokeWidth(4 * k);
                    paint.setColor(p.accent);
                    c.drawLine(a.x, a.y, b.x, b.y, paint);
                }
                drawStandDay(c, a, k);
                if (b != null) {
                    dot(c, b, subjectColor(), k, drag == 2);
                    label(c, subjectName == null ? "Subject" : subjectName, b.x, b.y - 20 * k, k);
                }
                drawYou(c, a, k, false);
                overPin(c, a, k);
                return;
            }
            if (flow.current() == Flow.SPOTS && subject != null) drawSpots(c, pr, k);
            if (flow.current() == Flow.SUN && subject != null) drawRing(c, pr, k);
            if (you == null) {
                if (subject == null) return;
                Point s = pr.toPixels(subject);
                dot(c, s, subjectColor(), k, drag == 2);
                label(c, subjectName == null ? (flow.tool == Flow.LINE ? "Far end" : "Subject") : subjectName, s.x, s.y - 20 * k, k);
                return;
            }
            Point a = pr.toPixels(you);
            Point b = subject == null ? null : pr.toPixels(subject);
            drawExtras(c, pr, k);                       // 6.40 (audit: "S\u25cf 4:53 PM"): before the sun's time, which keeps off them
            if (b != null) {
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                if (tab == 1 && sunHits != null) drawDay(c, a, k, drag == 3 ? dragMs : cursorMs);
                else {
                    if (tab == 0 && pathMs > 0 && sunHits != null) drawDay(c, a, k, drag == 3 ? dragMs : pathMs);   // 3.19.4: the curve at once
                    drawSunEnd(c, a, b, k, mv);
                }

                // The line itself: a soft outline so it reads on any map, then the green to blue stroke.
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(8 * k);
                paint.setColor(Ui.withAlpha(p.night ? 0xFF000000 : 0xFFFFFFFF, 140));
                c.drawLine(a.x, a.y, b.x, b.y, paint);
                paint.setStrokeWidth(4 * k);
                // Pocket map and Readout (3.7): the line in the body's colour, like the route on a folded map.
                paint.setColor(p.accent);
                c.drawLine(a.x, a.y, b.x, b.y, paint);
                paint.setShader(null);
                if (extrasShown() && shotHide) gapMark(c, b, k);   // 6.4: the gap's point is a small cross, not a subject
                else {
                    dot(c, b, subjectColor(), k, drag == 2);
                    label(c, subjectName == null ? (flow.tool == Flow.LINE ? "Far end" : "Subject") : subjectName, b.x, b.y - 20 * k, k);
                }
            }
            drawYou(c, a, k, false);
            overPin(c, a, k);
        }

        /** 6.3, 6.4 (owner: "make the map show the two subjects"): Describe it's other subjects, as subjects, on top. */
        private void drawExtras(Canvas c, GeoMap pr, float k) {
            if (!extrasShown()) return;
            java.util.List<double[]> pts = new java.util.ArrayList<>();
            java.util.List<String> names = new java.util.ArrayList<>();
            readExtras(shotExtras, pts, names);
            for (int i = 0; i < pts.size(); i++) {
                Point e = pr.toPixels(new GeoPoint(pts.get(i)[0], pts.get(i)[1]));
                if (e == null) continue;
                dot(c, e, subjectColor(), k, false);
                placed.add(new RectF(e.x - 12 * k, e.y - 12 * k, e.x + 12 * k, e.y + 12 * k));
                label(c, names.get(i), e.x, e.y - 20 * k, k);
            }
        }

        private void gapMark(Canvas c, Point b, float k) {
            paint.setShader(null);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(2.5f * k);
            paint.setColor(subjectColor());
            c.drawLine(b.x - 6 * k, b.y - 6 * k, b.x + 6 * k, b.y + 6 * k, paint);
            c.drawLine(b.x - 6 * k, b.y + 6 * k, b.x + 6 * k, b.y - 6 * k, paint);
        }

        /**
         * Where the sun or moon will stand: a dotted continuation of the line ending in a badge, with the time
         * of the next moment beside it. Tapping the badge sends it to the other end of the line.
         */
        private void drawSunEnd(Canvas c, Point a, Point b, float k, GeoMap mv) {
            float dx = b.x - a.x, dy = b.y - a.y;
            float len = (float) Math.max(1, Math.hypot(dx, dy));
            float ux = dx / len, uy = dy / len;
            float sx = mode == 0 ? b.x : a.x, sy = mode == 0 ? b.y : a.y;
            // 3.9 (owner): the sun stands at the edge of the map along the line, far beyond the subject, not at the
            // line's own length: find where the line leaves the map's open part (under the bar, above the sheet).
            float vx = mode == 0 ? ux : -ux, vy = mode == 0 ? uy : -uy;
            float edge = 34 * k;
            float left = edge, right = mv.view().getWidth() - edge, topY = (topBar != null ? topBar.getBottom() : 0) + edge + 20 * k;
            // 5.1.6 (critique: the badge sat on the credit and scale at the map's foot): it stops above them
            // (6.40: the scale is gone; the credit's top is about 54 dp up, the badge's ring 19 dp)
            float bottom = mv.view().getHeight() - 78 * k;
            float reach = Float.MAX_VALUE;
            if (vx > 1e-3f) reach = Math.min(reach, (right - sx) / vx);
            if (vx < -1e-3f) reach = Math.min(reach, (left - sx) / vx);
            if (vy > 1e-3f) reach = Math.min(reach, (bottom - sy) / vy);
            if (vy < -1e-3f) reach = Math.min(reach, (topY - sy) / vy);
            if (reach == Float.MAX_VALUE || reach < 56 * k) reach = 56 * k;   // the end of the line is at the edge already
            float ex = sx + (mode == 0 ? ux : -ux) * reach, ey = sy + (mode == 0 ? uy : -uy) * reach;
            // 4.16 (Ali: the sun's badge sat under the map's keys): walk it back along the line until it is clear of them
            while (reach > 56 * k && overKeys(ex, ey, 22 * k)) {
                reach -= 6 * k;
                ex = sx + vx * reach;
                ey = sy + vy * reach;
            }
            boolean moonFirst = flow.moon;
            int color = moonFirst ? p.violet : p.amber;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5 * k);
            paint.setColor(Ui.withAlpha(p.bg, 150));
            paint.setPathEffect(new DashPathEffect(new float[]{0.1f, 9 * k}, 0));
            c.drawLine(sx, sy, ex, ey, paint);
            paint.setStrokeWidth(3 * k);
            paint.setColor(color);
            c.drawLine(sx, sy, ex, ey, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(color, 70));
            c.drawCircle(ex, ey, 19 * k, paint);
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(ex, ey, 13 * k, paint);
            paint.setColor(color);
            c.drawCircle(ex, ey, 10.5f * k, paint);
            badgeX = ex;
            badgeY = ey;
            // 3.23 (phase 3, B-01/B-02): the moon's answer is null until worked out, as the sun's is; the map draws first
            Astro.Found f = moonFirst ? foundMoon : foundSun;
            Astro.Hit h = f == null ? null : f.next;
            // 5.27 (owner: "the map shows the old time"): on Your shot the badge says the shot's own moment, the one the
            // sheet says, not the soonest from where you stand now (they differ once you walked in the viewfinder)
            long badgeMs = flow.current() == Flow.SHOT && shotMs > 0 ? shotMs : h == null ? 0 : h.timeMs;
            String s = (moonFirst ? "Moon" : "Sun") + (badgeMs <= 0 ? "" : " " + Fmt.time(MainActivity.this, badgeMs, tz));
            // 5.1.6: over the subject's dot or name, the label goes beside the badge (under it sat on the scale)
            float lx = ex, ly = ey - 22 * k;
            float tx = mode == 0 ? b.x : a.x, ty = mode == 0 ? b.y : a.y;
            if (Math.abs(ex - tx) < 70 * k && ly > ty - 44 * k && ly - 24 * k < ty + 12 * k) {
                float half = (labelText.measureText(s) + 18 * k) / 2;
                boolean toRight = ex + 24 * k + 2 * half < mv.view().getWidth() - 4 * k;
                lx = toRight ? ex + 24 * k + half : ex - 24 * k - half;
                ly = ey + 12 * k;
            }
            label(c, s, lx, ly, k);
        }


        /** The buildings the owner added (3.18): their outlines, in the body's colour, with their height. */
        private void drawMine(Canvas c, GeoMap pr, float k) {
            try {
                drawMineNow(c, pr, k);
            } catch (RuntimeException e) {
                CrashLog.caught(MainActivity.this, "drawMine", e);
            }
        }

        private void drawMineNow(Canvas c, GeoMap pr, float k) {
            paint.setShader(null);
            paint.setPathEffect(null);
            boolean flat = !pr.tilted();             // tilted, the 3D map stands them up itself
            if (flat || editing) {
                for (UserBuildings.Mine m : UserBuildings.all()) {
                    Path path = outlinePath(pr, m.la, m.lo);
                    if (path == null) continue;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Ui.withAlpha(p.amber, 70));
                    c.drawPath(path, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * k);
                    paint.setColor(p.amber);
                    c.drawPath(path, paint);
                    if (editing) heightTag(c, pr, m.lat, m.lon, Fmt.height(m.height), k);
                }
            }
            if (editing) {                           // 6.23: the mapped buildings you changed, and the hidden ones
                for (UserBuildings.Edit e : UserBuildings.edits()) {
                    Path path = outlinePath(pr, e.la, e.lo);
                    if (path == null) continue;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * k);
                    paint.setColor(e.hidden ? 0xFFE5484D : p.accent);
                    if (e.hidden) paint.setPathEffect(new DashPathEffect(new float[]{6 * k, 4 * k}, 0));
                    c.drawPath(path, paint);
                    paint.setPathEffect(null);
                    heightTag(c, pr, e.lat, e.lon, e.hidden ? "Hidden" : Fmt.height(e.height), k);
                }
                if (editPick != null) {
                    Path path = outlinePath(pr, editPick.lat, editPick.lon);
                    if (path != null) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Ui.withAlpha(p.accent, 60));
                        c.drawPath(path, paint);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(2.5f * k);
                        paint.setColor(p.accent);
                        c.drawPath(path, paint);
                    }
                }
                if (drawing != null && !drawing.isEmpty()) {
                    Path path = new Path();
                    List<Point> qs = new ArrayList<>();
                    for (GeoPoint g : drawing) {
                        Point q = pr.toPixels(g);
                        if (q == null) return;
                        qs.add(q);
                        if (qs.size() == 1) path.moveTo(q.x, q.y); else path.lineTo(q.x, q.y);
                    }
                    if (qs.size() >= 3) {
                        path.close();
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Ui.withAlpha(p.amber, 60));
                        c.drawPath(path, paint);
                    }
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.5f * k);
                    paint.setColor(p.amber);
                    c.drawPath(path, paint);
                    paint.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < qs.size(); i++) {
                        Point q = qs.get(i);
                        paint.setColor(p.amber);
                        c.drawCircle(q.x, q.y, (i == qs.size() - 1 ? 6 : 4.5f) * k, paint);
                        paint.setColor(p.bg);
                        c.drawCircle(q.x, q.y, 2 * k, paint);
                    }
                }
            }
        }

        private Path outlinePath(GeoMap pr, double[] la, double[] lo) {
            Path path = new Path();
            for (int i = 0; i < la.length; i++) {
                Point q = pr.toPixels(new GeoPoint(la[i], lo[i]));
                if (q == null) return null;
                if (i == 0) path.moveTo(q.x, q.y); else path.lineTo(q.x, q.y);
            }
            path.close();
            return path;
        }

        private void heightTag(Canvas c, GeoMap pr, double lat, double lon, String s, float k) {
            Point q = pr.toPixels(new GeoPoint(lat, lon));
            if (q != null) label(c, s, q.x, q.y, k);
        }

        /**
         * Find the spot (3.24): a dot for every day's spot round the subject, in the body's colour; the picked days
         * larger, with a dashed line from the subject and a "Stand here" pin at the next of them.
         */
        private void drawSpots(Canvas c, GeoMap pr, float k) {
            if (findRuns == null || findRuns.isEmpty()) return;
            drawPie(c, pr, k);
            Spots.Run picked = pickedRun();
            int colour = flow.moon ? p.violet : p.amber;
            paint.setShader(null);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            for (Spots.Run r : findRuns) {
                if (r == picked) continue;
                for (Spots.Spot s : r.days) {
                    Point q = pr.toPixels(new GeoPoint(s.lat, s.lon));
                    if (q == null) continue;
                    paint.setColor(Ui.withAlpha(p.night ? 0xFF000000 : 0xFFFFFFFF, 170));
                    c.drawCircle(q.x, q.y, 4.4f * k, paint);
                    paint.setColor(Ui.withAlpha(colour, r.rises ? 150 : 210));
                    c.drawCircle(q.x, q.y, 3.2f * k, paint);
                }
            }
            if (picked == null) return;
            Point sub = pr.toPixels(subject);
            Spots.Spot next = nextDay(picked);
            Point at = pr.toPixels(new GeoPoint(next.lat, next.lon));
            if (sub != null && at != null) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(p.accent);
                paint.setPathEffect(new DashPathEffect(new float[]{6 * k, 6 * k}, 0));
                c.drawLine(sub.x, sub.y, at.x, at.y, paint);
                paint.setPathEffect(null);
            }
            paint.setStyle(Paint.Style.FILL);
            for (Spots.Spot s : picked.days) {
                Point q = pr.toPixels(new GeoPoint(s.lat, s.lon));
                if (q == null) continue;
                paint.setColor(0xFFFFFFFF);
                c.drawCircle(q.x, q.y, 6 * k, paint);
                paint.setColor(p.accent);
                c.drawCircle(q.x, q.y, 4.5f * k, paint);
            }
            if (at != null) drawYou(c, at, k, true);
        }

        /**
         * How you want it (3.24.1; 3.24.3 owner: "like a pie"): everywhere you could stand, shaded: each day's stretch
         * from its nearest to its farthest spot, the days joined (sunsets and sunrises apart). Before the days are worked
         * out, the ring of distances that can work.
         */
        private void drawRing(Canvas c, GeoMap pr, float k) {
            drawPie(c, pr, k);
            Point s = pr.toPixels(subject);
            double[] w = findWorks();
            if (s == null) return;
            double[] e = Astro.destination(subject.getLatitude(), subject.getLongitude(), 180, Math.max(w[0], w[1]));
            Point q = pr.toPixels(new GeoPoint(e[0], e[1]));
            if (q != null) label(c, "Distance " + findDistances(), s.x, q.y + 30 * k, k);   // under the pie, clear of the bar
        }

        /** The pie of spots: filled where you could stand; the ring of distances while the days are worked out. */
        private void drawPie(Canvas c, GeoMap pr, float k) {
            int colour = flow.moon ? p.violet : p.amber;
            paint.setShader(null);
            paint.setPathEffect(null);
            Path pie = new Path();
            pie.setFillType(Path.FillType.WINDING);
            boolean any = false;
            if (findRuns != null && !findRuns.isEmpty()) {
                for (int side = 0; side < 2; side++) {
                    java.util.List<Spots.Spot> days = new java.util.ArrayList<>();
                    for (Spots.Run r : findRuns) if (r.rises == (side == 1)) days.addAll(r.days);
                    days.sort((x, y) -> Long.compare(x.timeMs, y.timeMs));
                    for (int i = 0; i + 1 < days.size(); i++) {
                        Spots.Spot a = days.get(i), b = days.get(i + 1);
                        if (b.timeMs - a.timeMs > 36 * 3600000L || a.near == null || b.near == null) continue;
                        Point an = pr.toPixels(new GeoPoint(a.near[0], a.near[1])), af = pr.toPixels(new GeoPoint(a.far[0], a.far[1]));
                        Point bn = pr.toPixels(new GeoPoint(b.near[0], b.near[1])), bf = pr.toPixels(new GeoPoint(b.far[0], b.far[1]));
                        if (an == null || af == null || bn == null || bf == null) continue;
                        // each quad wound the same way, so the overlaps fill once (no darker seams)
                        long area = (long) (af.x - an.x) * (af.y + an.y) + (long) (bf.x - af.x) * (bf.y + af.y)
                                + (long) (bn.x - bf.x) * (bn.y + bf.y) + (long) (an.x - bn.x) * (an.y + bn.y);
                        if (area > 0) {
                            pie.moveTo(an.x, an.y);
                            pie.lineTo(af.x, af.y);
                            pie.lineTo(bf.x, bf.y);
                            pie.lineTo(bn.x, bn.y);
                        } else {
                            pie.moveTo(an.x, an.y);
                            pie.lineTo(bn.x, bn.y);
                            pie.lineTo(bf.x, bf.y);
                            pie.lineTo(af.x, af.y);
                        }
                        pie.close();
                        any = true;
                    }
                }
            }
            if (!any) {                                   // not worked out yet: the ring of distances that work
                double[] w = findWorks();
                if (w[0] > w[1]) return;
                Point s = pr.toPixels(subject);
                double[] e0 = Astro.destination(subject.getLatitude(), subject.getLongitude(), 90, w[0]);
                double[] e1 = Astro.destination(subject.getLatitude(), subject.getLongitude(), 90, w[1]);
                Point q0 = pr.toPixels(new GeoPoint(e0[0], e0[1])), q1 = pr.toPixels(new GeoPoint(e1[0], e1[1]));
                if (s == null || q0 == null || q1 == null) return;
                pie.setFillType(Path.FillType.EVEN_ODD);
                pie.addCircle(s.x, s.y, (float) Math.hypot(q1.x - s.x, q1.y - s.y), Path.Direction.CW);
                pie.addCircle(s.x, s.y, (float) Math.hypot(q0.x - s.x, q0.y - s.y), Path.Direction.CW);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(colour, 70));
            c.drawPath(pie, paint);
        }

        /** Where the day's paths are drawn round: You, or (Now) where you are. */
        private GeoPoint centre() { return flow.current() == Flow.HERE ? here : you; }

        /**
         * The day's paths round you, and the sun and moon where the cursor is on the Day tab. 6.50 (owner, of a moon that
         * passed overhead: "is this path normal?"): the sky seen from above. The ring is the horizon and the middle, where
         * you are, is straight overhead; at one distance whatever the height, a body passing near overhead crossed from
         * east to west in minutes and its path was a straight cut.
         */
        private void drawDay(Canvas c, Point a, float k, long ms) {
            if (sunHits == null || centre() == null) return;
            float r = dayRoom()[2];                     // 6.46: as large as the map in sight holds
            if (tab != 0 || flow.current() == Flow.HERE) horizonRing(c, a, r, k);
            double lat = centre().getLatitude(), lon = centre().getLongitude();
            if (nowBoth && flow.current() == Flow.HERE) {   // 4.10: Now with both, the other one first (inside), under
                if (flow.moon) {
                    trailOf(c, a, sunAz, sunAlt, r, p.amber, k);
                    body(c, a, Astro.sun(ms, lat, lon), r, p.amber, 1f, false, k);
                } else {
                    trailOf(c, a, moonAz, moonAlt, r, p.violet, k);
                    body(c, a, Astro.moon(ms, lat, lon), r, p.violet, (float) Astro.moonLit(ms), true, k);
                }
            }
            if (flow.moon) {        // only the body the tool is about
                trailOf(c, a, moonAz, moonAlt, r, p.violet, k);
                body(c, a, Astro.moon(ms, lat, lon), r, p.violet, (float) Astro.moonLit(ms), true, k);
            } else {
                trailOf(c, a, sunAz, sunAlt, r, p.amber, k);
                body(c, a, Astro.sun(ms, lat, lon), r, p.amber, 1f, false, k);
            }
        }

        private double standLat = Double.NaN, standLon;
        private long standDay = Long.MIN_VALUE;

        /**
         * 6.2, Where I'll stand: the day's paths of the sun and the moon over your spot, each body
         * where it is at the time, so the spot is seen against the light before the viewfinder opens.
         */
        private void drawStandDay(Canvas c, Point a, float k) {
            long ms = cursorMs > 0 ? cursorMs : System.currentTimeMillis();
            double lat = you.getLatitude(), lon = you.getLongitude();
            long day = Fmt.midnight(ms, tz);
            if (lat != standLat || lon != standLon || day != standDay) {
                buildDayAt(lat, lon, ms);
                standLat = lat;
                standLon = lon;
                standDay = day;
            }
            float r = dayRoom()[2];
            horizonRing(c, a, r, k);
            trailOf(c, a, moonAz, moonAlt, r, p.violet, k);
            body(c, a, Astro.moon(ms, lat, lon), r, p.violet, (float) Astro.moonLit(ms), true, k);
            trailOf(c, a, sunAz, sunAlt, r, p.amber, k);
            body(c, a, Astro.sun(ms, lat, lon), r, p.amber, 1f, false, k);
        }

        private final RectF oval = new RectF();

        /**
         * 6.50: the horizon, a thin ring the day's paths rise from and set at. 6.51 (owner: "what's the circle?"): it says
         * so, with north, east, south and west on it; on a tilted map it lies on the ground.
         */
        private void horizonRing(Canvas c, Point a, float r, float k) {
            double turn = map.bearing(), tilt = map.tilt();
            float lie = (float) Math.cos(Math.toRadians(tilt));
            oval.set(a.x - r, a.y - r * lie, a.x + r, a.y + r * lie);
            paint.setShader(null);
            paint.setPathEffect(null);
            if (tilt > 1) {                          // the ground the paths stand on
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.withAlpha(p.bg, Math.round(110 * (1 - lie))));
                c.drawOval(oval, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3 * k);
            paint.setColor(Ui.withAlpha(p.bg, 120));
            c.drawOval(oval, paint);
            paint.setStrokeWidth(1.2f * k);
            paint.setColor(Ui.withAlpha(p.text, 110));
            c.drawOval(oval, paint);

            ringText.setTextAlign(Paint.Align.CENTER);
            ringText.setTextSize(Ui.spPx(MainActivity.this, 10));
            float out = 1 + 10 * k / r, half = -(ringText.ascent() + ringText.descent()) / 2;
            for (int i = 0; i < 4; i++) {
                double[] at = FrameMath.dome(i * 90, 0, turn, tilt);
                float x = a.x + (float) at[0] * r * out, y = a.y + (float) at[1] * r + (float) (at[1] / lie) * 10 * k;
                ringText.setTypeface(Ui.font(MainActivity.this, i == 0 ? 700 : 500));
                halo(c, "NESW".substring(i, i + 1), x, y + half, null, k);
            }
            if (r < 60 * k) return;
            // the word, between two of the letters, where no path starts or ends and your line does not run; tilted, on the near side, as the paths stand
            // up before the far one
            boolean both = flow.tool == Flow.STAND || nowBoth && flow.current() == Flow.HERE;
            double best = -1, where = 315;
            for (double at = 315; at > 0; at -= 90) {
                double far = 180, on = ((at - turn) % 360 + 360) % 360;
                if (tilt > 8 && (on < 90 || on > 270)) continue;
                if (flow.current() != Flow.HERE && you != null && subject != null) {
                    double line = Astro.bearing(you.getLatitude(), you.getLongitude(), subject.getLatitude(), subject.getLongitude());
                    if (Math.abs(((line - at) % 360 + 540) % 360 - 180) < 25) far = 0;
                }
                if (both || !flow.moon) far = Math.min(far, fromEnds(at, sunAz, sunAlt));
                if (both || flow.moon) far = Math.min(far, fromEnds(at, moonAz, moonAlt));
                if (far > best + 1) { best = far; where = at; }
            }
            float s = (float) (((where - turn) % 360 + 360) % 360);          // on the screen, clockwise from the top
            boolean over = s < 90 || s > 270;
            float gap = 4 * k;
            if (over) oval.inset(-gap, -gap); else oval.inset(-gap - half * 2, -gap - half * 2);
            ringPath.reset();
            ringPath.addArc(oval, s - 90 + (over ? -40 : 40), over ? 80 : -80);   // read left to right either way
            ringText.setTypeface(Ui.font(MainActivity.this, 500));
            halo(c, "Horizon", 0, 0, ringPath, k);
        }

        private final Path ringPath = new Path();
        private final Paint ringText = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Small words on the map with a soft edge of paper, no box: they name a thing, they are no label to press. */
        private void halo(Canvas c, String s, float x, float y, Path on, float k) {
            ringText.setStyle(Paint.Style.STROKE);
            ringText.setStrokeJoin(Paint.Join.ROUND);
            ringText.setStrokeWidth(3 * k);
            ringText.setColor(Ui.withAlpha(p.bg, 210));
            if (on == null) c.drawText(s, x, y, ringText); else c.drawTextOnPath(s, on, 0, 0, ringText);
            ringText.setStyle(Paint.Style.FILL);
            ringText.setColor(p.text);
            if (on == null) c.drawText(s, x, y, ringText); else c.drawTextOnPath(s, on, 0, 0, ringText);
        }

        /** How far this direction is from where a day's path rises or sets, degrees. */
        private double fromEnds(double at, double[] az, double[] alt) {
            double far = 180;
            for (int i = 1; i < az.length; i++) {
                if (alt[i - 1] < 0 != alt[i] < 0) far = Math.min(far, Math.abs(((az[i] - at) % 360 + 540) % 360 - 180));
            }
            return far;
        }

        private final java.util.List<double[]> nearPin = new java.util.ArrayList<>();   // {x, y, colour}: bodies the pin would hide

        /** 6.50: a body high up stands by your pin; it is drawn again on top, so it is always in sight. */
        private void overPin(Canvas c, Point a, float k) {
            for (double[] b : nearPin) bodyDot(c, (float) b[0], (float) b[1], (int) b[2], k);
            nearPin.clear();
        }

        private void trailOf(Canvas c, Point a, double[] az, double[] alt, float r, int color, float k) {
            trail.reset();
            curtain.reset();
            double turn = map.bearing(), tilt = map.tilt();            // the 3D map can be turned: north is not always up
            boolean pen = false;
            float gx = 0, gy = 0, lx = 0, ly = 0;
            for (int i = 0; i < az.length; i++) {
                boolean up = alt[i] >= 0;
                double z = az[i], h = alt[i];
                if (i > 0 && up != alt[i - 1] >= 0) {     // it starts and ends on the horizon itself
                    double f = alt[i - 1] / (alt[i - 1] - alt[i]);
                    z = az[i - 1] + (((az[i] - az[i - 1]) % 360 + 540) % 360 - 180) * f;
                    h = 0;
                } else if (!up) { pen = false; continue; }
                for (int two = 0; two < 2; two++) {
                    double[] at = FrameMath.dome(z, h, turn, tilt);
                    float x = a.x + (float) at[0] * r, y = a.y + (float) at[1] * r;
                    float g = y + (float) FrameMath.standUp(h, tilt) * r;   // the ground under it
                    if (!pen) trail.moveTo(x, y);
                    else {
                        trail.lineTo(x, y);
                        if (tilt > 1) {
                            curtain.moveTo(lx, ly);
                            curtain.lineTo(x, y);
                            curtain.lineTo(x, g);
                            curtain.lineTo(gx, gy);
                            curtain.close();
                        }
                    }
                    pen = true;
                    lx = x; ly = y; gx = x; gy = g;
                    if (h != 0 || !up || alt[i] == 0) break;
                    z = az[i];                            // just risen: the crossing first, then this place
                    h = alt[i];
                }
                if (!up) pen = false;
            }
            if (tilt > 1) {                               // 6.51: a faint wall from the path to the ground: it stands up
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.withAlpha(color, (int) Math.round(48 * Math.sin(Math.toRadians(tilt)))));
                c.drawPath(curtain, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(7 * k);                 // 6.46: it read as one more road
            paint.setColor(Ui.withAlpha(p.bg, 190));
            c.drawPath(trail, paint);
            paint.setStrokeWidth(3.5f * k);
            paint.setColor(color);
            c.drawPath(trail, paint);
        }

        private final Path curtain = new Path();

        private void body(Canvas c, Point a, double[] pos, float r, int color, float lit, boolean moon, float k) {
            double tilt = map.tilt();
            double[] at = FrameMath.dome(pos[0], pos[1], map.bearing(), tilt);
            float x = a.x + (float) at[0] * r, y = a.y + (float) at[1] * r;
            boolean up = pos[1] >= 0;
            dayX = x;
            dayY = y;
            if (drag == 3) label(c, Fmt.time(MainActivity.this, dragMs, tz), x, y - 24 * k, k);   // the time, while dragging
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * k);
            paint.setColor(Ui.withAlpha(color, up ? 150 : 70));
            paint.setPathEffect(new DashPathEffect(new float[]{3 * k, 5 * k}, 0));
            if (tilt > 1 && up) {            // 6.51: along the ground, the way it stands; and straight down from it
                double[] end = FrameMath.dome(pos[0], 0, map.bearing(), tilt);
                float g = y + (float) FrameMath.standUp(pos[1], tilt) * r;
                c.drawLine(a.x, a.y, a.x + (float) end[0] * r, a.y + (float) end[1] * r, paint);
                paint.setPathEffect(null);
                c.drawLine(x, y, x, g, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                c.drawCircle(x, g, 3 * k, paint);
            } else c.drawLine(a.x, a.y, x, y, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            if (!up) {                       // below the horizon: only a hollow ring, so it is clear it cannot be seen
                paint.setColor(p.panel);
                c.drawCircle(x, y, 9 * k, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * k);
                paint.setColor(Ui.withAlpha(color, 160));
                c.drawCircle(x, y, 9 * k, paint);
                return;
            }
            bodyDot(c, x, y, color, k);
            if (Math.abs(x - a.x) < 38 * k && y > a.y - 74 * k && y < a.y + 22 * k) nearPin.add(new double[]{x, y, color});
        }

        private void bodyDot(Canvas c, float x, float y, int color, float k) {
            paint.setShader(null);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(color, 70));
            c.drawCircle(x, y, 19 * k, paint);
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, 13 * k, paint);
            paint.setColor(color);
            c.drawCircle(x, y, 10.5f * k, paint);
        }

        /** You: the CrossPaths pin, tip on your point, a green halo, lifted a little while you hold it. */
        private void drawYou(Canvas c, Point a, float k, boolean ghost) {
            // 6.57 (owner, on Now: "my pin smaller"): the paths round it are the point there
            float u = (flow.current() == Flow.HERE ? 1.3f : 2f) * k;
            if (ghost) {                               // a spot to stand, not yet chosen
                Ui.drawPinHalo(c, a.x, a.y, u, youColor(), 1f);
                Ui.drawPin(c, a.x, a.y, u, 0f, 0.85f);
                label(c, "Stand here", a.x, a.y - Ui.PIN_HEIGHT * u - 5 * k, k);
                return;
            }
            float back = dropT - 1f;
            float eased = 1f + 2.7f * back * back * back + 1.7f * back * back;   // overshoots a little, then settles
            float rise = (eased - 1f) * 26f * u;
            if (drag == 1) rise = -6 * k;
            float fade = Math.min(1f, dropT * 3f);
            Ui.drawPinHalo(c, a.x, a.y, u, youColor(), drag == 1 ? 1.15f : Math.min(1f, dropT * 2f));
            Ui.drawPin(c, a.x, a.y, u, rise, fade);
            // 6.46: on Now's short map the name lay on the day's path; the pin is the only one there
            if (flow.current() != Flow.HERE) label(c, "You", a.x, a.y + rise - Ui.PIN_HEIGHT * u - 5 * k, k);
        }

        /** The subject's mark: blue in Classic, ink (the printed map's pin) in the Braun designs. */
        private int subjectColor() { return p.text; }
        /** The halo under You: green in Classic, blue (You) in the Braun designs. */
        private int youColor() { return p.you; }

        private void dot(Canvas c, Point pt, int color, float k, boolean grabbed) {
            float s = grabbed ? 1.3f : 1f;
            placed.add(new RectF(pt.x - 12 * k, pt.y - 12 * k, pt.x + 12 * k, pt.y + 12 * k));   // 6.38: no label over it
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(color, grabbed ? 90 : 55));
            c.drawCircle(pt.x, pt.y, 20 * k * s, paint);   // soft halo
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(pt.x, pt.y, 11 * k * s, paint);
            paint.setColor(color);
            c.drawCircle(pt.x, pt.y, 8 * k * s, paint);
        }

        /** Is this point (with a margin) under the round keys on the map's side? */
        private boolean overKeys(float x, float y, float margin) {
            if (sideKeys == null || sideKeys.getVisibility() != View.VISIBLE || sideKeys.getWidth() == 0) return false;
            return x + margin > sideKeys.getLeft() && x - margin < sideKeys.getRight()
                    && y + margin > sideKeys.getTop() && y - margin < sideKeys.getBottom();
        }

        // 6.38 (Ali on 6.37: "Sun 6:45 AM" lay over the far end's name): the labels drawn this frame, so a later one
        // steps under (else over) one already there
        private final java.util.ArrayList<RectF> placed = new java.util.ArrayList<>();

        private void label(Canvas c, String s, float x, float y, float k) {
            float w = labelText.measureText(s) + 18 * k, h = 24 * k;
            // Kept inside the map: the sun's label at the map's edge was cut in half (3.9)
            if (map != null && map.view().getWidth() > 0) x = Math.max(w / 2 + 4 * k, Math.min(map.view().getWidth() - w / 2 - 4 * k, x));
            // 4.16 (Ali: the subject's name was clipped behind the map's keys): a label that would sit under them moves left
            if (overKeys(x + w / 2, y - h / 2, h / 2) && sideKeys != null) x = Math.max(w / 2 + 4 * k, sideKeys.getLeft() - w / 2 - 6 * k);
            // 6.29: a label stays in the map you see: above the sheet (the map runs 22 dp under its rounded top) and
            // under the step bar
            if (map != null && !wide && sheet != null && sheet.getVisibility() == View.VISIBLE) {
                float foot = Math.min(map.view().getHeight() - Ui.dp(MainActivity.this, 22), sheet.getY() - map.view().getY()) - 2 * k;
                float head = topBar != null && topBar.getVisibility() == View.VISIBLE ? topBar.getBottom() - map.view().getTop() + 2 * k : 0;
                if (foot - head < 120 * k) return;   // 6.30, 6.40: a strip of map holds the points alone, no labels
                if (foot > 0 && y > foot) y = Math.max(head + h, foot);
            }
            // 6.29 (the 6.27 review): on a short map a label at its foot lay over the credit; it goes beside it, else above
            if (credit != null && credit.getVisibility() == View.VISIBLE && credit.getWidth() > 0 && map != null) {
                View mv = map.view();
                float ox = credit.getLeft() - mv.getLeft(), oy = credit.getTop() - mv.getTop(), g = 4 * k;
                RectF cr = new RectF(ox - g, oy - g, ox + credit.getWidth() + g, oy + credit.getHeight() + g);
                if (RectF.intersects(cr, new RectF(x - w / 2, y - h, x + w / 2, y))) {
                    float x2 = cr.right + w / 2 + 2 * k;
                    if (x2 + w / 2 <= mv.getWidth() - 4 * k && !overKeys(x2 + w / 2, y - h / 2, h / 2)) x = x2;
                    else y = cr.top - 2 * k;
                }
            }
            RectF r = new RectF(x - w / 2, y - h, x + w / 2, y);
            // 6.39: one way until it is free (down, else up): turning at each one put the sun's time back under the dot
            float start = y;
            for (int way = 0; way < 2; way++) {
                y = start;
                r.set(x - w / 2, y - h, x + w / 2, y);
                RectF hit = null;
                for (int t = 0; t < 5; t++) {
                    hit = null;
                    for (RectF o : placed) if (RectF.intersects(o, r)) { hit = o; break; }
                    if (hit == null) break;
                    y = way == 0 ? hit.bottom + 4 * k + h : hit.top - 4 * k;
                    r.set(x - w / 2, y - h, x + w / 2, y);
                }
                if (hit == null && (way == 1 || map == null || y <= map.view().getHeight() - 4 * k)) break;
            }
            placed.add(new RectF(r));
            labelBg.setColor(p.panel);
            c.drawRoundRect(r, h / 2, h / 2, labelBg);
            labelEdge.setColor(p.line);
            labelEdge.setStrokeWidth(Math.max(1, k));
            c.drawRoundRect(r, h / 2, h / 2, labelEdge);
            labelText.setColor(p.text);
            c.drawText(s, x, y - h / 2 + labelText.getTextSize() * 0.35f, labelText);
        }
    }
}
