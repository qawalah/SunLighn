package dev.qawalah.sunlighn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * The guides (3.20; 3.24.2, owner: "break the tutorial into multiple ones and avoid repetition; the viewfinder, if
 * viewed once, is not repeated in other tutorials, and the actions as well; make the first a very brief overview, no
 * jargon, no long sentences; then a help to choose a mode: what is chosen and what is given"). Swipeable cards, each
 * a small animated picture, a title, a short line and a few points with icons (`Ui.note`). Each guide says one thing:
 * <ul>
 * <li>{@link Kind#INTRO} the overview (three cards), at the first start; then {@link Kind#CHOOSE}, which mode for what.</li>
 * <li>{@link Kind#LINE}, {@link Kind#FIND}, {@link Kind#BUILD}, {@link Kind#NOW}: only what that mode does, the first
 *     time it starts (with {@link Kind#MAP}'s card the first time a mode starts at all).</li>
 * <li>{@link Kind#MAP} using the map, {@link Kind#SHOT} Your shot, {@link Kind#FRAME} the viewfinder: each once, the
 *     first time it matters, and never inside another guide.</li>
 * </ul>
 * Skip is always there; Back closes a guide like Skip. Each guide is remembered as seen once closed.
 */
final class Tutorial extends FrameLayout {
    interface Listener { void onClosed(); }

    enum Kind { INTRO, CHOOSE, MAP, LINE, FIND, BUILD, NOW, SHOT, FRAME, TRIP, ONE, DESCRIBE, STAND }

    /** The preference that remembers a guide as seen. */
    static String seenKey(Kind k) {
        switch (k) {
            case LINE: return "guide_line";
            case BUILD: return "guide_build";
            case FIND: return "guide_find";
            case FRAME: return "guide_frame";
            case CHOOSE: return "guide_choose";
            case MAP: return "guide_map";
            case NOW: return "guide_now";
            case SHOT: return "guide_shot";
            case TRIP: return "guide_trip";        // 6.8: the ways in that 6.1 to 6.7 added
            case ONE: return "guide_one";
            case DESCRIBE: return "guide_describe";
            case STAND: return "guide_stand";
            default: return "tutorial_done";
        }
    }

    /** Its name, for Settings' list and the screen reader. */
    static String title(Kind k) {
        switch (k) {
            case CHOOSE: return "Which mode?";
            case MAP: return "Using the map";
            case LINE: return Flow.toolName(Flow.LINE);
            case FIND: return Flow.toolName(Flow.FIND);
            case BUILD: return Flow.toolName(Flow.BUILD);
            case NOW: return Flow.toolName(Flow.NOW);
            case SHOT: return "Your shot";
            case FRAME: return "The viewfinder";
            case TRIP: return Flow.toolName(Flow.PLAN);
            case ONE: return Flow.toolName(Flow.ONE);
            case DESCRIBE: return Flow.toolName(Flow.AI);
            case STAND: return Flow.toolName(Flow.STAND);
            default: return "How it works";
        }
    }

    // The pictures
    static final int A_LINE = 0, A_BUILD = 2, A_TAP = 4, A_SUN_DRAG = 5, A_SHOT = 6, A_KEYS = 7,
            A_SCENE = 8, A_SWIPE = 9, A_PINCH = 10, A_TIME = 11, A_SITS = 12, A_SPOTS = 13, A_TAP_END = 14,
            A_TRIP = 15, A_ASK = 16, A_DESCRIBE = 17, A_STAND = 18, A_HERO = 19;

    /** One card. */
    static final class Page {
        final String title, body;
        final Ui.Icon tool;            // the tool's icon in a disc under the picture, as on Home (or null)
        final int art;
        final Ui.Icon[] noteIcons;
        final String[] notes;
        Ui.Icon[] keys;                // the keys a picture shows (A_SHOT, A_KEYS)
        String[] keyNames;
        String kicker;                 // a small line over the title: where to find it (Which mode?'s cards)
        String[] trade;                // 5.31: what you give and what you get, each a lead in bold and the rest (wraps)
        String[] more;                 // 6.11: what a point says when it is pressed (null: a plain point)

        /** 6.11 (owner: "interactive buttons: as the user presses, it tells more context"): each point's longer word. */
        Page more(String... m) {
            this.more = m;
            return this;
        }

        /** 5.31 (owner): a mode's card says what you give and what you get, whole, the leads in bold. */
        Page trade(String kicker, String giveLead, String give, String getLead, String get) {
            this.kicker = kicker;
            this.trade = new String[]{giveLead, give, getLead, get};
            return this;
        }

        Page(String title, Ui.Icon tool, int art, String body, Object... notes) {
            this.title = title;
            this.tool = tool;
            this.art = art;
            this.body = body;
            this.noteIcons = new Ui.Icon[notes.length / 2];
            this.notes = new String[notes.length / 2];
            for (int i = 0; i < this.notes.length; i++) {
                noteIcons[i] = (Ui.Icon) notes[2 * i];
                this.notes[i] = (String) notes[2 * i + 1];
            }
        }

        Page keys(Ui.Icon[] icons, String[] names) {
            keys = icons;
            keyNames = names;
            return this;
        }
    }

    /** The same card with the moon for the sun in its words. */
    static Page moonPage(Page g) {
        Object[] notes = new Object[g.notes.length * 2];
        for (int i = 0; i < g.notes.length; i++) {
            notes[2 * i] = g.noteIcons[i] == Ui.Icon.SUN ? Ui.Icon.MOON : g.noteIcons[i];
            notes[2 * i + 1] = moonWords(g.notes[i]);
        }
        Page m = new Page(moonWords(g.title), g.tool, g.art, moonWords(g.body), notes);
        if (g.keys != null) m.keys(g.keys, g.keyNames);
        if (g.trade != null) m.trade(moonWords(g.kicker), g.trade[0], moonWords(g.trade[1]), g.trade[2], moonWords(g.trade[3]));
        else m.kicker = moonWords(g.kicker);
        if (g.more != null) {
            String[] mm = new String[g.more.length];
            for (int i = 0; i < mm.length; i++) mm[i] = moonWords(g.more[i]);
            m.more(mm);
        }
        return m;
    }

    static String moonWords(String s) {
        if (s == null) return null;
        return s.replace("sunsets and sunrises", "moonsets and moonrises").replace("Sunset", "Moonset").replace("Sunrise", "Moonrise")
                .replace("sun's", "moon's").replace("Sun's", "Moon's").replace("the sun", "the moon").replace("The sun", "The moon")
                .replace("Sun height", "Moon height").replace("Place the sun", "Place the moon").replace("Sun on top", "Moon on top")
                .replace("Sunset behind", "Moonset behind").replace("drag the sun", "drag the moon").replace("Drag the sun", "Drag the moon");
    }

    /** The cards of a guide. */
    static Page[] pages(Context c, Kind kind) {
        switch (kind) {
            case CHOOSE: return choose();
            case MAP: return new Page[]{mapPage()};
            case LINE: return line();
            case FIND: return find();
            case BUILD: return build();
            case NOW: return now();
            case SHOT: return new Page[]{shotPage()};
            case FRAME: return frame(Ui.viewfinder(c));
            case TRIP: return trip();
            case ONE: return one();
            case DESCRIBE: return describe();
            case STAND: return stand();
            default: return intro();
        }
    }

    /** A mode's guide, with the map's card after it when the map has not been explained yet (it is not repeated after). */
    static Page[] pages(Context c, Kind kind, boolean withMap) {
        Page[] own = pages(c, kind);
        if (!withMap) return own;
        Page[] out = java.util.Arrays.copyOf(own, own.length + 1);
        out[own.length] = mapPage();
        return out;
    }

    /** The overview: what the app is for, in three short cards (owner: "very brief, no jargon"). */
    private static Page[] intro() {
        return new Page[]{
                // 6.10 (owner: "the buttons confuse the user as if they have to be pressed now"): the overview's pictures
                // are the world (a city, a map, the view), never the app's keys
                new Page("Sun or moon", null, A_HERO,
                        "Get the sun or the moon exactly where you want it in your photo."),
                new Page("Where and when", null, A_SPOTS,
                        "Plan a trip, or a single shot. SunWhere says where to stand, and when."),
                new Page("See it first", null, A_SCENE,
                        "See the photo before you go. Save it, and get a reminder."),
        };
    }

    /** Which mode? One card a mode (owner, 5.31: "each mode needs a full page"): its picture, what it is for, and what you
     *  give and what you get back, said whole. 6.8 (owner: "revise the tutorial reflecting the new app modes"): the cards
     *  follow Home as it is: the Trip planner, then the Shot planner's four answers (Compose it yourself under A subject),
     *  then Now; the small line over each name says where to find it. */
    private static Page[] choose() {
        String sp = "In the " + Flow.toolName(Flow.ONE);
        return new Page[]{
                new Page(Flow.toolName(Flow.PLAN), Ui.Icon.TOOL_PLAN, A_TRIP,
                        "For a trip: shots across your days.")
                        .trade("On Home", "You give", " the city, your days and your cameras.",
                                "You get", " a plan of shots in time order, each with its time, its spot and its lens."),
                new Page("Describe it", Ui.Icon.TOOL_PLAN, A_DESCRIBE,
                        "For a shot you can put into words.")
                        .trade(sp, "You give", " the shot as you would say it: even the sun between two towers.",
                                "You get", " the days it works, and where to stand for each."),
                new Page("A subject", Ui.Icon.TOOL_FIND, A_SPOTS,
                        "For a building, a peak, a tree.")
                        .trade(sp, "You give", " your subject, and how the sun should sit on it.",
                                "You get", " every place you could stand (the shaded area), and the day for each."),
                new Page("Compose it yourself", Ui.Icon.TOOL_BUILD, A_BUILD,
                        "For a picture you already see.")
                        .trade(sp + ", after A subject", "You give", " the composition: drag the sun or moon anywhere in the frame.",
                                "You get", " where to stand, and when it looks like that."),
                new Page("A street", Ui.Icon.TOOL_LINE, A_LINE,
                        "For the sun or moon at the end of a street.")
                        .trade(sp, "You give", " the street: its far end, then where you stand.",
                                "You get", " the days and times it sits right down the street."),
                new Page("Where I'll stand", Ui.Icon.LOCATE, A_STAND,
                        "For a spot you already know.")
                        .trade(sp, "You give", " the place you will stand.",
                                "You get", " the view from there on any day: turn, run through the days, save it."),
                new Page("Now", Ui.Icon.NOW, A_SUN_DRAG,
                        "For the light around you today.")
                        .trade("In the Now tab", "It takes", " your location and the time now. Change either to look ahead.",
                                "You get", " the sun and moon on their paths, and the shadows around you."),
        };
    }

    /**
     * 6.11 (owner: "the Which mode tutorial is the best one, better than each one; make each one start the same way, then
     * elaborate further with interactive buttons"): a mode's guide opens on its own Which mode? card (the picture, what it
     * is for, what you give and what you get), then its steps; each point there is a key that says more when pressed.
     */
    private static Page which(int i) { return choose()[i]; }

    /** 6.8: the Trip planner, the first time it opens. */
    private static Page[] trip() {
        return new Page[]{
                which(0),
                new Page("Fill in the form", Ui.Icon.TOOL_PLAN, A_DESCRIBE,
                        "Where, which days, and what you bring.",
                        Ui.Icon.CAMERA, "Tick the cameras you bring.",
                        Ui.Icon.CLOCK, "Times you planned stay free.",
                        Ui.Icon.MIC, "Speak instead of typing.")
                        .more("The plan uses only the lenses they reach. Each shot names its camera and its setting, like 38 mm on your GH4.",
                                "Write what you already planned under Already planned. Those hours get no shot, and a place you planned joins on its day.",
                                "The microphone beside each field is your phone's voice typing. The speaker key reads the plan aloud."),
                new Page("Your plan", null, A_SPOTS,
                        "The shots in time order, day by day.",
                        Ui.Icon.PHOTO, "Each card: photo, time, spot, lens.",
                        Ui.Icon.EDIT, "Move or edit a shot.",
                        Ui.Icon.SAVED, "Save the trip.")
                        .more("The landmark's photo is a free one from Wikipedia: hold it for another. The cloud line is the forecast at that hour.",
                                "Sunset or Sunrise, Another day, or the pencil for one shot: closer, farther. Change it by asking changes the plan in your words.",
                                "The shots go to Saved under the city, each with a reminder 30 minutes before."),
        };
    }

    /** 6.8: the Shot planner's question. */
    private static Page[] one() {
        return new Page[]{
                new Page("Shot planner", Ui.Icon.TOOL_FIND, A_HERO,
                        "For one shot.")
                        .trade("On Home", "You give", " what you have in mind: your words, a subject, a street or a spot.",
                                "You get", " where to stand and when, and the photo it makes."),
                new Page("Four ways in", Ui.Icon.TOOL_FIND, A_ASK,
                        "Pick the one that fits. The book on each row opens its guide.",
                        Ui.Icon.TOOL_PLAN, "Describe it: in your words.",
                        Ui.Icon.TOOL_FIND, "A subject: where and when.",
                        Ui.Icon.TOOL_LINE, "A street: the sun down it.",
                        Ui.Icon.LOCATE, "Where I'll stand: any day.")
                        .more("Type or say the shot: even the sun between two towers, or the sun and moon together. The app finds the days.",
                                "Pick a building, a peak or a tree, say how the sun sits on it, and get every place you could stand.",
                                "Give the street's far end and where you stand. You get the days the sun sits right down it.",
                                "Put your spot on the map and look from it: turn, play the hours, run through the year."),
        };
    }

    /** 6.8: Describe it. */
    private static Page[] describe() {
        return new Page[]{
                which(1),
                new Page("Say it", Ui.Icon.TOOL_PLAN, A_HERO,
                        "As you would tell a friend, then Find it.",
                        Ui.Icon.SUN, "Even the sun between two towers.",
                        Ui.Icon.MOON, "Or sun and moon with your subject.",
                        Ui.Icon.MIC, "Type it, or speak.")
                        .more("Name both. The app finds the days the sun sits in the gap, and where to stand so the gap fills your picture.",
                                "It keeps the days both are up and fit in one frame with your lenses. The viewfinder opens on Both.",
                                "Claude may ask one question back when it must: pick an answer, or say your own. The times are worked out by the app, never guessed."),
                new Page("The days", null, A_SPOTS,
                        "When it works, and where to stand for each.",
                        Ui.Icon.LIST, "Days in a row are one row.",
                        Ui.Icon.LAYERS, "Both subjects on the map.",
                        Ui.Icon.EDIT, "Change it by asking.")
                        .more("The rows come by month. Each is days in a row from nearly the same spot: tap one for Your shot on its first day.",
                                "The soonest is drawn on the map: you, the line and both subjects.",
                                "Your words come back, kept. Change them and tap Find it again."),
        };
    }

    /** 6.8: Where I'll stand. */
    private static Page[] stand() {
        return new Page[]{
                which(5),
                new Page("Look from your spot", Ui.Icon.LOCATE, A_SWIPE,
                        "Put your spot on the map. Next opens the view from there.",
                        Ui.Icon.ROTATE, "Drag sideways to turn.",
                        Ui.Icon.CLOCK, "Play the hours, or fast forward.",
                        Ui.Icon.MOVE, "Move walks you elsewhere.",
                        Ui.Icon.SAVED, "Save keeps the view.")
                        .more("Up or down tilts the camera. A double tap aims at the sun again.",
                                "▶ runs an hour a second, ▶▶ a day a second. ‹ › and the date jump to any day of the year.",
                                "A joystick: up walks the way you look. A small map beside it follows you.",
                                "The view becomes a shot in Saved, with its day and time."),
        };
    }

    /** Using the map: taps, pins, search. Once, with the first mode started. */
    private static Page mapPage() {
        return new Page("Using the map", null, A_TAP,
                "Tap to put a point down. Drag a pin to move it.",
                Ui.Icon.SEARCH, "Or search for a place above.",
                Ui.Icon.HEIGHT, "What is it? sets its height.",
                Ui.Icon.CUBE, "Two fingers tilt the map.")
                .more("Search by name: the places come grouped by city, the one you named first.",
                        "Pick a kind for its usual height, or Set the height… The map's own height is used when it has one.",
                        "The cube key tilts it too and stands the buildings up. Again lays it flat, north up.");
    }

    /** Your shot: once, the first time a mode gets there. */
    private static Page shotPage() {
        return new Page("Your shot", null, A_SHOT,
                "Every mode ends here: the moment, and the photo it makes.",
                Ui.Icon.VIEWFINDER, "Tap the picture to look closer.",
                Ui.Icon.BELL, "Save it, or get a reminder.",
                Ui.Icon.CLOSE, "Close when you are done.")
                .more("The viewfinder shows the photo as your camera will see it, at any time of that day.",
                        "Save puts it in Saved. Remind me rings 30 minutes before the moment, and saves it too.",
                        "Close goes Home. The shot stays as it is, and Continue on Home brings it back.")
                .keys(new Ui.Icon[]{Ui.Icon.VIEWFINDER, Ui.Icon.SAVED, Ui.Icon.BELL, Ui.Icon.DIRECTIONS},
                        new String[]{"Look", "Save", "Remind me", "Directions"});
    }

    private static Page[] line() {
        return new Page[]{
                which(4),
                new Page("Pick a street", Ui.Icon.TOOL_LINE, A_TAP_END,
                        "Tap the far end of a street. Then tap where you stand.",
                        Ui.Icon.SEARCH, "Or search for the far end.",
                        Ui.Icon.LOCATE, "Use my location for you.")
                        .more("Any place works as the far end: the end of an avenue, a bridge, a gap between buildings.",
                                "Stand where you will shoot. Drag your pin along the street to try another spot."),
                new Page("When", null, A_SUN_DRAG,
                        "See when the sun lines up with your street.",
                        Ui.Icon.CHART, "Sun height: how high you want it.",
                        Ui.Icon.CUBE, "Buildings that hide it are counted.",
                        Ui.Icon.LIST, "All times: the year. Day chart: a day.")
                        .more("A range from the horizon up, with two thumbs. Any height keeps every time it lines up.",
                                "When says where along the street it clears them. Move along the street takes you there.",
                                "All times lists the year by month. The Day chart shows one day: drag it, or the sun on the map, for the time."),
        };
    }

    private static Page[] find() {
        return new Page[]{
                which(2),
                new Page("Your subject", Ui.Icon.TOOL_FIND, A_TAP,
                        "Search for it by name, or tap it on the map.",
                        Ui.Icon.SEARCH, "Search a place above.",
                        Ui.Icon.HEIGHT, "What is it? sets its height.")
                        .more("Landmarks come grouped by city, the city you named first.",
                                "The height decides how far away you stand. The map's own height is used when it has one."),
                new Page("How you want it", Ui.Icon.TOOL_FIND, A_SITS,
                        "Say where the sun sits on your subject, and how high.",
                        Ui.Icon.CHECK, "Pick a ready-made picture.",
                        Ui.Icon.LOCATE, "The distance follows, or fix it.",
                        Ui.Icon.CLOCK, "Days: the year, or your trip.",
                        Ui.Icon.TOOL_BUILD, "Or Compose it yourself.")
                        .more("Sun on top, Silhouette, Sunset behind, Lit by low sun. More choices opens every setting.",
                                "Auto: where your lens makes the subject about a third of the picture. Fixed: a range of your own.",
                                "Next 2 or 6 weeks, the coming year, one of your trips, or Pick the days…",
                                "Drag the sun anywhere in the frame instead. The app works out where to stand for it."),
                new Page("Where to stand", null, A_SPOTS,
                        "A dot for every day you can get it. Pick one, then Stand here.",
                        Ui.Icon.LIST, "The days come by month.",
                        Ui.Icon.LAYERS, "Tap anywhere in the shaded area.",
                        Ui.Icon.WARNING, "Water and buildings are checked.")
                        .more("Days in a row from nearly the same spot are one row. Tap a row or a dot to pick it.",
                                "That very spot's own days are worked out for you.",
                                "On foot, a spot on water, in a building or behind one moves along the line to a clear one, or is said in red."),
        };
    }

    private static Page[] build() {
        return new Page[]{
                which(3),
                new Page("Place the sun", Ui.Icon.TOOL_BUILD, A_BUILD,
                        "Drag the sun where you want it in the picture.",
                        Ui.Icon.MOVE, "Drag elsewhere to frame it.",
                        Ui.Icon.PLUS, "Pinch to size the subject.")
                        .more("Swing and tilt the picture as your camera would. Centre puts it straight again.",
                                "A bigger subject means standing closer. Distance, in Settings, says how far."),
                new Page("Stand here", null, A_SITS,
                        "Horizon, Middle and On top put the sun there for you.",
                        Ui.Icon.WARNING, "Red: the sun is never there.",
                        Ui.Icon.LOCATE, "Stand here goes to the spot.")
                        .more("In the days you look in, the sun never gets that high or that low there. The reason is written on the red.",
                                "When, beside it, lists the days that give this picture. Pick one first if you like."),
        };
    }

    private static Page[] now() {
        return new Page[]{
                which(6),
                new Page("Now", Ui.Icon.NOW, A_SCENE,
                        "Sun and moon where you are, all day.",
                        Ui.Icon.CHART, "Drag the chart to change the time.",
                        Ui.Icon.CUBE, "Tilt the map for the shadows.",
                        Ui.Icon.LIVE, "Look through the camera.")
                        .more("Or drag the sun along its path on the map. Now, beside the day, brings back the time now. Tap the map to look from elsewhere.",
                                "Two fingers or the cube key stand the buildings up. Their shadows follow the time.",
                                "The viewfinder with no subject. AR follows your phone, with the camera behind."),
        };
    }

    private static Page[] frame(int layout) {
        boolean camera = layout == Ui.VF_CAMERA;
        return new Page[]{
                new Page("The viewfinder", null, A_SCENE,
                        "Your photo as the camera will see it.",
                        Ui.Icon.SUN, "Dots: the sun's path and hours.",
                        Ui.Icon.VIEWFINDER, "The corners frame the photo."),
                new Page("Swipe", null, A_SWIPE,
                        "Drag on the sky.",
                        Ui.Icon.ROTATE, "Sideways turns the camera.",
                        Ui.Icon.CLOCK, "The scale below sets the time.",
                        Ui.Icon.HEIGHT, "Up or down tilts the camera.",
                        Ui.Icon.LOCATE, "Double tap to aim again.")
                        .more("It frames your photo, as you would turn your camera. In AR the phone is the camera, so a drag there moves the time.",
                                "The day row over it goes to any day: ‹ › a day, the date for any, ▶ and ▶▶ play.",
                                "The sun or moon may leave the picture: words at the edge say where it went.",
                                "Your framing goes, and the camera points at the sun or moon again."),
                new Page("Pinch", null, A_PINCH,
                        "Two fingers zoom in and out.",
                        Ui.Icon.CHECK, camera ? "Or tap a lens on the scale." : "Or use − and +."),
                new Page("The time", null, A_TIME,
                        camera ? "The time is over the sky, and how far it is from lined up." : "The band shows the time on screen.",
                        Ui.Icon.SUN, camera ? "A tap goes to the lined-up moment." : "A tap goes to the lined-up moment.",
                        Ui.Icon.CLOCK, camera ? "Drag the slider through the day." : "Drag the scale through the day.",
                        Ui.Icon.CHEV_RIGHT, "Play the hours, or fast forward."),
                new Page("The keys", null, A_SHOT,
                        "Each key says its name. Both shows sun and moon.",
                        Ui.Icon.LIVE, "AR follows your phone.",
                        Ui.Icon.MOVE, "Move walks you elsewhere.",
                        Ui.Icon.SAVED, camera ? "The shutter saves the shot."
                                : "Save keeps the shot.")
                        .keys(new Ui.Icon[]{Ui.Icon.LIVE, Ui.Icon.ROTATE, Ui.Icon.SAVED, Ui.Icon.SUN, Ui.Icon.MOVE},
                                new String[]{"AR", "Turn", camera ? "Shutter" : "Save", "Both", "Move"}),
        };
    }

    private final Ui.Palette p;
    private final Listener listener;
    private final Kind kind;

    /** Did it carry the map's card? Then the map's guide is seen too. */
    boolean hadMap() { return withMap; }
    private final Page[] pages;
    private final Pager pager;
    private final Art[] arts;
    private final View[] dots;
    private final TextView next, skip;
    private int page = -1;

    /** How it works (the first-start guide). */
    Tutorial(Context c, Ui.Palette p, Listener listener) {
        this(c, p, Kind.INTRO, listener);
    }

    Tutorial(Context c, Ui.Palette p, Kind kind, Listener listener) {
        this(c, p, kind, false, listener);
    }

    private boolean withMap;

    /** A mode's guide; {@code withMap}: the map's card comes after it (the first mode started), then never again. */
    Tutorial(Context c, Ui.Palette p, Kind kind, boolean withMap, Listener listener) {
        super(c);
        this.p = p;
        this.listener = listener;
        this.kind = kind;
        this.withMap = withMap;
        Page[] made = pages(c, kind, withMap);
        // 3.25 (phase 3 B-23): with the moon chosen, a mode's guide speaks of the moon (the overview keeps both)
        moonGuide = p.moon() && kind != Kind.INTRO && kind != Kind.CHOOSE;
        if (moonGuide) {
            for (int i = 0; i < made.length; i++) made[i] = moonPage(made[i]);
        }
        this.pages = made;
        int n = pages.length;
        arts = new Art[n];
        dots = new View[n];
        setBackgroundColor(p.bg);
        setClickable(true); // swallow taps so the map underneath is not touched
        setContentDescription(kind == Kind.INTRO ? "How it works" : "Guide: " + title(kind));

        pager = new Pager(c);
        pager.setHorizontalScrollBarEnabled(false);
        pager.setOverScrollMode(OVER_SCROLL_NEVER);
        PageRow row = new PageRow(c);
        pager.addView(row, new HorizontalScrollView.LayoutParams(-2, -1));
        pageRow = row;
        fillCards(c);
        addView(pager, new LayoutParams(-1, -1));

        LinearLayout bottom = new LinearLayout(c);
        bottomBar = bottom;
        bottom.setBackgroundColor(p.bg);    // the card's words scroll under it, not through it
        dotRow = new LinearLayout(c);
        dotRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < n; i++) {
            View d = new View(c);
            dots[i] = d;
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(c, 8), Ui.dp(c, 8));
            dl.setMargins(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
            dotRow.addView(d, dl);
        }
        LinearLayout buttons = new LinearLayout(c);
        buttonRow = buttons;
        skip = Ui.button(c, p, "Skip", false);
        next = Ui.button(c, p, "Next", true);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
        sl.rightMargin = Ui.dp(c, 8);
        buttons.addView(skip, sl);
        buttons.addView(next, new LinearLayout.LayoutParams(0, -2, 2f));
        arrangeBottom();
        LayoutParams bp = new LayoutParams(-1, -2);
        bp.gravity = Gravity.BOTTOM;
        addView(bottom, bp);
        // 5.32: the cards end where the foot begins, so nothing of them is ever under it
        bottom.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int want = Ui.sideways(getContext()) ? 0 : b - t;
            if (pager.getPaddingBottom() != want) pager.post(() -> pager.setPadding(0, 0, 0, want));
        });

        skip.setOnClickListener(v -> listener.onClosed());
        next.setOnClickListener(v -> {
            if (page >= pages.length - 1 && onTour != null) { Runnable t = onTour; listener.onClosed(); t.run(); }
            else if (page >= pages.length - 1) listener.onClosed();
            else pager.goTo(page + 1);
        });
        pager.onPage = this::showPage;
        showPage(0);
    }

    private PageRow pageRow;
    private LinearLayout bottomBar, dotRow, buttonRow;

    /** The cards, for the screen's shape (5.1: side by side on a wide screen). */
    private void fillCards(Context c) {
        int n = pages.length;
        pageRow.removeAllViews();
        boolean wide = Ui.sideways(c);   // 5.1.2: a tablet upright keeps the picture over the words
        int artH = Math.max(Ui.dp(c, 140), Math.min(Ui.dp(c, 290),
                Math.round(c.getResources().getDisplayMetrics().heightPixels * 0.34f)));
        // 5.1.3 (critique: on an upright tablet the guide was a phone's card lost in the middle of the page): a tablet
        // upright gets a bigger picture and words, in a column of a readable width
        boolean big = !wide && Ui.wide(c);
        int side = 0;
        if (big) {
            int[] win = Ui.windowDp(c);
            artH = Ui.dp(c, Math.min(520, Math.round(win[1] * 0.42f)));
            side = Math.max(0, Ui.dp(c, (win[0] - 560) / 2f));
        }
        for (int i = 0; i < n; i++) {
            Page pg = pages[i];
            ScrollView scroll = new ScrollView(c);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            int pad = Ui.dp(c, 28);
            // 5.32 (owner: "some of the screen is hidden and you have to scroll"): the card stops above the foot (the
            // pager is padded by the foot's height) and, on a phone, the picture takes only what the words leave
            card.setPadding(pad + side, Ui.dp(c, big ? 72 : 24), pad + side, Ui.dp(c, pg.more != null ? 10 : 16));
            if (big) card.setGravity(Gravity.CENTER);   // the picture and words in the middle of the page
            arts[i] = new Art(c, pg);
            final Art art = arts[i];
            art.setOnClickListener(v -> art.play());   // a tap plays the picture again
            // 6.10: the overview opens on the Welcome page's own picture (the sun onto a tower, then the moon), a scene,
            // not a drawn key
            View shown = pg.art == A_HERO ? hero(c) : art;
            LinearLayout split = null;
            if (wide) {
                // 5.1 (landscape): the picture on the left, the words beside it, scrolling on their own
                split = new LinearLayout(c);
                split.setGravity(Gravity.CENTER_VERTICAL);
                split.setPadding(Ui.dp(c, 24), Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 76));
                split.addView(shown, new LinearLayout.LayoutParams(0, -1, 1f));
                card.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 24), Ui.dp(c, 12));
                card.setGravity(Gravity.CENTER_VERTICAL);
            } else if (big) card.addView(shown, new LinearLayout.LayoutParams(-1, artH));
            else {
                shown.setMinimumHeight(Ui.dp(c, 116));   // a short window scrolls rather than lose the picture
                arts[i].maxH = artH + Ui.dp(c, 40);
                if (shown != art) ((Capped) shown).maxH = Math.min(artH + Ui.dp(c, 40), Ui.dp(c, 300));
                card.setGravity(Gravity.CENTER);
                card.addView(shown, new LinearLayout.LayoutParams(-1, 0, 1f));
            }
            // 6.10 (owner: drawn things "confuse the user as if they have to be pressed now"): the mode's icon stands
            // bare beside its name, never in a tinted disc (it read as a key), and nothing stands over the title
            TextView title = Ui.text(c, pg.title, (kind == Kind.INTRO ? 28 : 26) + (big ? 6 : 0), true, p.text);
            title.setGravity(Gravity.CENTER);
            title.setLineSpacing(0, 1.05f);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.dp(c, pg.more != null ? 12 : 16);
            if (pg.tool != null) {
                LinearLayout named = new LinearLayout(c);
                named.setGravity(Gravity.CENTER);
                android.widget.ImageView glyph = new android.widget.ImageView(c);
                glyph.setImageDrawable(Ui.icon(c, pg.tool, p.accent));
                glyph.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28));
                gl.rightMargin = Ui.dp(c, 10);
                named.addView(glyph, gl);
                title.setGravity(Gravity.CENTER_VERTICAL);
                named.addView(title, new LinearLayout.LayoutParams(-2, -2, 0f));
                card.addView(named, tl);
            } else card.addView(title, tl);
            TextView body = Ui.text(c, pg.body, big ? 18 : 15, false, p.muted);
            body.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = Ui.dp(c, 8);
            card.addView(body, bl);
            if (pg.trade != null) card.addView(tradePanel(c, pg.trade, big), tradeParams(c));
            if (pg.kicker != null) {   // where to find it, said after what it does (it stood over the name: a kicker)
                LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
                kl.topMargin = Ui.dp(c, 12);
                kl.gravity = Gravity.CENTER_HORIZONTAL;
                card.addView(Ui.note(c, p, Ui.Icon.LOCATE, pg.kicker).size(big ? 15 : 13, 500).color(p.muted)
                        .icon(Ui.Icon.LOCATE, p.muted), kl);
            }
            if (pg.more != null && pg.notes.length > 0) {
                LinearLayout.LayoutParams pl = tradeParams(c);
                pl.topMargin = Ui.dp(c, 12);
                card.addView(pointsPanel(c, pg, big), pl);
            }
            else for (int k = 0; k < pg.notes.length; k++) {   // the points, each with its icon in the accent
                LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
                nl.topMargin = Ui.dp(c, k == 0 ? 16 : 9);
                card.addView(Ui.note(c, p, pg.noteIcons[k], pg.notes[k]).size(big ? 16 : 14, 400).color(p.text)
                        .icon(pg.noteIcons[k], p.accent), nl);
            }
            scroll.addView(card, new ScrollView.LayoutParams(-1, -2));
            if (split != null) {
                split.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1.15f));
                pageRow.addView(split, new LinearLayout.LayoutParams(0, -1));
            } else pageRow.addView(scroll, new LinearLayout.LayoutParams(0, -1)); // as wide as the pager: see PageRow
        }
    }

    /** The overview's first picture: the Welcome page's scene, its corners rounded as the other pictures. */
    private View hero(Context c) {
        Welcome.Scene sc = new Welcome.Scene(c, p);
        final float r = Ui.dp(c, 16);
        Capped box = new Capped(c);
        box.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        });
        box.setClipToOutline(true);
        box.addView(sc, new LayoutParams(-1, -1));
        return box;
    }

    /** 6.11: a picture that takes what the words leave, as the drawn ones do, never taller than {@code maxH}. */
    private static final class Capped extends FrameLayout {
        int maxH = Integer.MAX_VALUE;
        Capped(Context c) { super(c); }
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int h = MeasureSpec.getSize(hSpec), mode = MeasureSpec.getMode(hSpec);
            int want = mode == MeasureSpec.UNSPECIFIED ? getSuggestedMinimumHeight() : Math.max(getSuggestedMinimumHeight(), Math.min(maxH, h));
            super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(want, MeasureSpec.EXACTLY));
        }
    }

    /** The phone turned (5.1): the cards and the foot are laid out again, on the same card. */
    void relayout() {
        int at = Math.max(page, 0);
        fillCards(getContext());
        arrangeBottom();
        page = -1;
        showPage(at);
        pager.post(() -> pager.scrollTo(at * pager.getWidth(), 0));
    }

    /** Upright: the dots over Skip and Next. Wide (5.1): one row, the dots on the left, the keys on the right. */
    private void arrangeBottom() {
        Context c = getContext();
        boolean wide = Ui.sideways(c);   // 5.1.2: a tablet upright keeps the picture over the words
        bottomBar.removeAllViews();
        bottomBar.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        bottomBar.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
        bottomBar.setPadding(Ui.dp(c, 20), Ui.dp(c, wide ? 8 : 12), Ui.dp(c, 20), Ui.dp(c, wide ? 10 : 24));
        if (wide) {
            bottomBar.addView(dotRow, new LinearLayout.LayoutParams(0, -2, 1f));
            bottomBar.addView(buttonRow, new LinearLayout.LayoutParams(Ui.dp(c, 340), -2));
        } else {
            bottomBar.addView(dotRow, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = Ui.dp(c, 16);
            bottomBar.addView(buttonRow, bl);
        }
    }

    Kind kind() { return kind; }

    private Runnable onTour;

    /** 6.11: the last card's main key starts the first-shot tour (the overview at the first start). */
    void offerTour(Runnable start) {
        onTour = start;
        int at = page;
        page = -1;
        showPage(Math.max(at, 0));
    }

    /** Tests: every picture stands still at {@code f} of its play (0..1). */
    void artAt(float f) {
        for (Art a : arts) {
            if (a.anim != null) a.anim.cancel();
            a.t = f;
            a.invalidate();
        }
    }

    /** Keep the buttons clear of the system bars. */
    void setInsets(int top, int bottomInset) {
        setPadding(getPaddingLeft(), top, getPaddingRight(), bottomInset);   // 5.1: the sides centre the guide
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        pager.post(() -> pager.scrollTo(Math.max(page, 0) * pager.getWidth(), 0));   // stay on the card after a turn
    }

    /**
     * The row of cards. Each card is as wide as the pager, set while measuring: sizing them from onSizeChanged
     * changed the layout inside a layout pass and the phone showed empty pages (3.1.0).
     */
    private static final class PageRow extends LinearLayout {
        PageRow(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
        }

        int pageWidth;   // given by the pager before it measures this row

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int page = pageWidth > 0 ? pageWidth : getResources().getDisplayMetrics().widthPixels;
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).getLayoutParams().width = page;
            super.onMeasure(MeasureSpec.makeMeasureSpec(page * getChildCount(), MeasureSpec.EXACTLY), hSpec);
        }
    }

    /** What you give and what you get: two sentences on a bordered panel, each led in bold, never cut. */
    private View tradePanel(Context c, String[] t, boolean big) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        int pad = Ui.dp(c, 16);
        box.setPadding(pad, Ui.dp(c, 4), pad, Ui.dp(c, 4));
        for (int i = 0; i < 2; i++) {
            if (i == 1) {
                View rule = new View(c);
                rule.setBackgroundColor(p.line);
                box.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
            }
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(t[2 * i]);
            if (android.os.Build.VERSION.SDK_INT >= 28) sb.setSpan(new android.text.style.TypefaceSpan(Ui.font(c, 700)), 0, sb.length(), 0);
            else sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, sb.length(), 0);
            sb.setSpan(new android.text.style.ForegroundColorSpan(p.accent), 0, sb.length(), 0);
            sb.append(t[2 * i + 1]);
            TextView line = Ui.text(c, "", big ? 18 : 16, false, p.text);
            line.setText(sb);
            line.setLineSpacing(Ui.dp(c, 2), 1f);
            line.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10));
            box.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
        return box;
    }

    /**
     * 6.11 (owner: "interactive buttons: as the user presses it, it tells more"): the points on one panel, as the trade
     * panel is drawn, each a row with its icon, its line and a chevron; a press opens what it says more under it (and
     * closes it again). A point with nothing more stays a plain row.
     */
    private View pointsPanel(Context c, Page pg, boolean big) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(c, p.panel, p.line, 14, false));
        box.setClipToOutline(true);   // a press's ripple keeps to the panel's corners
        if (Reveal.motion(c)) {
            android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
            lt.enableTransitionType(android.animation.LayoutTransition.CHANGING);
            lt.setDuration(220);
            box.setLayoutTransition(lt);
        }
        int pad = Ui.dp(c, 14), icon = Ui.dp(c, 20), gap = Ui.dp(c, 12);
        for (int k = 0; k < pg.notes.length; k++) {
            if (k > 0) {
                View rule = new View(c);
                rule.setBackgroundColor(p.line);
                box.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
            }
            String more = k < pg.more.length ? pg.more[k] : null;
            LinearLayout head = new LinearLayout(c);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setMinimumHeight(Ui.dp(c, 48));
            head.setPadding(pad, Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
            android.widget.ImageView ic = new android.widget.ImageView(c);
            ic.setImageDrawable(Ui.icon(c, pg.noteIcons[k], p.accent));
            ic.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            head.addView(ic, new LinearLayout.LayoutParams(icon, icon));
            TextView line = Ui.text(c, pg.notes[k], big ? 16 : 15, more != null ? 500 : 400, p.text);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, -2, 1f);
            ll.setMarginStart(gap);
            head.addView(line, ll);
            box.addView(head, new LinearLayout.LayoutParams(-1, -2));
            if (more == null) continue;
            android.widget.ImageView chev = new android.widget.ImageView(c);
            chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_DOWN, p.muted));
            chev.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20));
            cl.setMarginStart(Ui.dp(c, 8));
            head.addView(chev, cl);
            TextView detail = Ui.text(c, more, big ? 16 : 14, 400, p.muted);
            detail.setLineSpacing(Ui.dp(c, 2), 1f);
            detail.setPadding(pad + icon + gap, 0, Ui.dp(c, 16), Ui.dp(c, 14));
            detail.setVisibility(GONE);
            box.addView(detail, new LinearLayout.LayoutParams(-1, -2));
            head.setClickable(true);
            head.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(p.line), null, new android.graphics.drawable.ColorDrawable(0xFFFFFFFF)));
            final String said = pg.notes[k].endsWith(".") ? pg.notes[k] : pg.notes[k] + ".";
            head.setContentDescription(said + " Tap for more.");
            head.setOnClickListener(v -> {
                boolean open = detail.getVisibility() != VISIBLE;
                detail.setVisibility(open ? VISIBLE : GONE);
                if (Reveal.motion(c)) chev.animate().rotation(open ? 180 : 0).setDuration(200).start();
                else chev.setRotation(open ? 180 : 0);
                head.setContentDescription(said + (open ? " " + more : " Tap for more."));
            });
        }
        return box;
    }

    private static LinearLayout.LayoutParams tradeParams(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(c, 16);
        return lp;
    }

    private void showPage(int i) {
        if (i == page) return;
        page = i;
        for (int k = 0; k < pages.length; k++) {
            dots[k].setBackground(Ui.shape(getContext(), k == i ? p.accent : p.line, 0, 99, false));
        }
        boolean last = i >= pages.length - 1;
        // 6.11 (owner: "a step by step tour for the user to make his first shots"): the overview ends offering it
        next.setText(last ? (onTour != null ? "Take the tour" : "Got it") : "Next");
        skip.setText(last && onTour != null ? "Not now" : "Skip");
        skip.setVisibility(last && onTour == null ? GONE : VISIBLE);   // 6.10: Got it across the foot, no empty half
        arts[i].play(); // the picture restarts each time its card becomes current
    }

    /** Horizontal pager: snaps to a card, a fling moves one card. */
    private final class Pager extends HorizontalScrollView {
        Runnable1 onPage;
        private int fling = 0;
        private final GestureDetector detector;

        Pager(Context c) {
            super(c);
            detector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener());
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            if (getChildCount() > 0 && getChildAt(0) instanceof PageRow) {
                ((PageRow) getChildAt(0)).pageWidth = MeasureSpec.getSize(wSpec);
            }
            super.onMeasure(wSpec, hSpec);
        }

        int pageNow() {
            int w = Math.max(getWidth(), 1);
            return Math.max(0, Math.min(pages.length - 1, Math.round(getScrollX() / (float) w)));
        }

        void goTo(int i) {
            i = Math.max(0, Math.min(pages.length - 1, i));
            smoothScrollTo(i * getWidth(), 0);
            if (onPage != null) onPage.run(i);
        }

        @Override public void fling(int velocityX) {
            fling = velocityX > 0 ? 1 : -1; // handled when the finger lifts
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            detector.onTouchEvent(ev);
            if (ev.getAction() == MotionEvent.ACTION_DOWN) fling = 0;
            boolean r = super.onTouchEvent(ev);
            if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL) {
                int target = fling != 0 ? Math.round(getScrollX() / (float) Math.max(getWidth(), 1) + fling * 0.5f)
                        : pageNow();
                goTo(target);
            }
            return r;
        }
    }

    private interface Runnable1 { void run(int page); }

    /** The small animated picture on each card. t runs 0..1 over a few seconds. */
    /** 4.16 (Ali: a moon guide's pictures showed an orange sun): the body the pictures draw, in its own colour. */
    private boolean moonGuide;
    private int bodyColor() { return moonGuide ? p.violet : p.amber; }

    private final class Art extends View {
        private final Page pg;
        private final int kind;
        private float t = 1f;
        int maxH = Integer.MAX_VALUE;   // 5.32: the picture's box is never taller than this; the rest is air round it
        private ValueAnimator anim;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Art(Context c, Page pg) {
            super(c);
            this.pg = pg;
            this.kind = pg.art;
            setContentDescription("Picture: " + pg.title + ". Tap to play it again.");
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            super.onMeasure(wSpec, hSpec);
            if (maxH == Integer.MAX_VALUE) return;
            // 5.32: never taller than the box it draws, so the card's words and picture sit together in the middle
            int w = getMeasuredWidth(), h = getMeasuredHeight();
            int want = Math.max(getSuggestedMinimumHeight(), Math.min(maxH, Math.round(w / 1.1f)));
            if (h > want) setMeasuredDimension(w, want);
        }

        void play() {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setInterpolator(null);    // linear: the parts below ease themselves
            anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
            // 3.11: a slow whole lets each part be seen; the gestures take longer, they have two halves
            anim.setDuration(kind == A_STAND ? 4400 : kind == A_SWIPE || kind == A_TIME || kind == A_SITS
                    || kind == A_TRIP || kind == A_DESCRIBE ? 3600 : 2800);
            anim.start();
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (anim != null) anim.cancel();
        }

        private float lerp(float a, float b, float f) { return a + (b - a) * f; }
        private float part(float from, float to) { return Math.max(0f, Math.min(1f, (t - from) / (to - from))); }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float k = Ui.dp(getContext(), 1);
            float cx = w / 2f, cy = h / 2f;
            float s = Math.min(w, Math.min(h, maxH) * 1.1f);
            float half = Math.min(w / 2f, s / 2f);
            paint.setShader(null);
            paint.setPathEffect(null);
            paint.setStrokeCap(Paint.Cap.ROUND);
            switch (kind) {
                case A_BUILD: drawViewfinder(cv, cx, cy, half, k); return;
                case A_TAP: drawTap(cv, box(cx, cy, half), k, true); return;
                case A_TAP_END: drawTap(cv, box(cx, cy, half), k, false); return;
                case A_SUN_DRAG: drawSunDrag(cv, box(cx, cy, half), k); return;
                case A_SHOT: drawShot(cv, box(cx, cy, half), k); return;
                case A_KEYS: drawKeys(cv, box(cx, cy, half), k, true); return;
                case A_SCENE: drawSceneCard(cv, box(cx, cy, half), k); return;
                case A_SWIPE: drawSwipe(cv, box(cx, cy, half), k); return;
                case A_PINCH: drawPinch(cv, box(cx, cy, half), k); return;
                case A_TIME: drawTime(cv, box(cx, cy, half), k); return;
                case A_SITS: drawSits(cv, box(cx, cy, half), k); return;
                case A_SPOTS: drawSpotsArt(cv, box(cx, cy, half), k); return;
                case A_TRIP: drawTrip(cv, box(cx, cy, half), k); return;
                case A_ASK: drawAsk(cv, box(cx, cy, half), k); return;
                case A_DESCRIBE: drawDescribe(cv, box(cx, cy, half), k); return;
                case A_STAND: drawStand(cv, box(cx, cy, half), k); return;
                default: break;
            }
            // Line up a street (3.11, owner: the picture was "empty"): a street map; the subject is tapped, you drop at
            // the other end, the line draws, and the sun comes to stand where the line leaves the map.
            float ax = cx + half * 0.55f, ay = cy + half * 0.45f;   // you, at one end of the street
            float bx = cx - half * 0.05f, by = cy - half * 0.05f;   // the subject, at the other
            // 5.32 (owner: "no map details, a blank square"): a city map, the street running through it
            mapBox(cv, box(cx, cy, half), k, ax, ay, bx, by);
            paint.setStrokeCap(Paint.Cap.ROUND);
            float u = 2.2f * k;
            // the line, then its dotted way on to the sun at the map's edge
            float draw = part(0.42f, 0.62f);
            if (draw > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4 * k);
                paint.setColor(p.accent);
                cv.drawLine(ax, ay, lerp(ax, bx, draw), lerp(ay, by, draw), paint);
            }
            float dx = bx - ax, dy = by - ay, len = (float) Math.hypot(dx, dy), ux = dx / len, uy = dy / len;
            float reach = Math.min((bx - (cx - half + 22 * k)) / -ux, (by - (cy - half * 0.8f + 22 * k)) / -uy);
            float on = part(0.62f, 0.92f);
            if (on > 0) {
                float ex = bx + ux * reach * on, ey = by + uy * reach * on;
                paint.setStrokeWidth(3 * k);
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{0.1f, 8 * k}, 0));
                paint.setColor(bodyColor());
                cv.drawLine(bx, by, ex, ey, paint);
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.withAlpha(bodyColor(), 70));
                cv.drawCircle(ex, ey, 18 * k, paint);
                paint.setColor(bodyColor());
                cv.drawCircle(ex, ey, 11 * k, paint);
            }
            // the subject: tapped first, an ink mark with a white ring
            float pop = ease(part(0f, 0.2f));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            cv.drawCircle(bx, by, 11 * k * pop, paint);
            paint.setColor(p.text);
            cv.drawCircle(bx, by, 8 * k * pop, paint);
            // you: the pin drops onto its spot
            float drop = part(0.18f, 0.45f);
            if (drop > 0) {
                float back = drop - 1f;
                float eased = 1f + 2.7f * back * back * back + 1.7f * back * back;   // overshoots, settles
                Ui.drawPinHalo(cv, ax, ay, u, p.you, drop);
                Ui.drawPin(cv, ax, ay, u, (eased - 1f) * 26f * u, Math.min(1f, drop * 3f));
            }
        }

        private RectF box(float cx, float cy, float half) {
            return new RectF(cx - half, cy - half * 0.8f, cx + half, cy + half * 0.8f);
        }

        // ---- shared pieces ----

        /** A finger on the glass: a soft disc with a ring; {@code a} fades it. */
        private void finger(Canvas cv, float x, float y, float a, float k) {
            if (a <= 0) return;
            paint.setShader(null);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(0xFFFFFFFF, Math.round(110 * a)));
            cv.drawCircle(x, y, 17 * k, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * k);
            paint.setColor(Ui.withAlpha(0xFF1A1F2B, Math.round(150 * a)));
            cv.drawCircle(x, y, 17 * k, paint);
        }

        /** A paper map with streets, in the card's colours. */
        private void mapBox(Canvas cv, RectF b, float k) { mapBox(cv, b, k, Float.NaN, 0, 0, 0); }

        /**
         * A city map (5.32, owner: the pictures were "a blank square"): blocks between the streets, a main road each way,
         * a river across a corner and a park, all in the card's own colours so it reads by day and by night. With a
         * street given (from a to b) a wide avenue runs along it across the whole map.
         */
        private void mapBox(Canvas cv, RectF b, float k, float ax, float ay, float bx, float by) {
            paint.setShader(null);
            paint.setPathEffect(null);
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(b, 16 * k, 16 * k, android.graphics.Path.Direction.CW);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.panel);
            cv.drawPath(clip, paint);
            cv.save();
            cv.clipPath(clip);
            float w = b.width(), h = b.height();
            float[] xs = {-0.05f, 0.17f, 0.39f, 0.58f, 0.8f, 1.05f};
            float[] ys = {-0.05f, 0.24f, 0.47f, 0.73f, 1.05f};
            float gap = 3.5f * k;
            int block = Ui.withAlpha(p.text, 20), park = Ui.withAlpha(0xFF79AD68, 78), tree = Ui.withAlpha(0xFF4F8A43, 90);
            for (int i = 0; i + 1 < xs.length; i++) {
                for (int j = 0; j + 1 < ys.length; j++) {
                    float l = b.left + w * xs[i] + gap, r = b.left + w * xs[i + 1] - gap;
                    float t0 = b.top + h * ys[j] + gap, bt = b.top + h * ys[j + 1] - gap;
                    boolean isPark = i == 3 && j == 0;
                    paint.setColor(isPark ? park : block);
                    if (!isPark && (i + j) % 3 == 0) {        // an alley splits some blocks in two
                        float m = (t0 + bt) / 2;
                        cv.drawRoundRect(l, t0, r, m - 1.5f * k, 2.5f * k, 2.5f * k, paint);
                        cv.drawRoundRect(l, m + 1.5f * k, r, bt, 2.5f * k, 2.5f * k, paint);
                    } else if (!isPark && (i + j) % 3 == 1) {
                        float m = (l + r) / 2;
                        cv.drawRoundRect(l, t0, m - 1.5f * k, bt, 2.5f * k, 2.5f * k, paint);
                        cv.drawRoundRect(m + 1.5f * k, t0, r, bt, 2.5f * k, 2.5f * k, paint);
                    } else cv.drawRoundRect(l, t0, r, bt, 4 * k, 4 * k, paint);
                    if (isPark) {                              // a few trees in the park
                        paint.setColor(tree);
                        for (int q = 0; q < 5; q++) {
                            float tx = l + (r - l) * (0.2f + 0.15f * q), ty = t0 + (bt - t0) * (q % 2 == 0 ? 0.62f : 0.38f);
                            cv.drawCircle(tx, ty, 2.6f * k, paint);
                        }
                    }
                }
            }
            // the river, across the lower left corner
            android.graphics.Path river = new android.graphics.Path();
            river.moveTo(b.left - 10 * k, b.top + h * 0.6f);
            river.cubicTo(b.left + w * 0.12f, b.top + h * 0.66f, b.left + w * 0.2f, b.top + h * 0.9f, b.left + w * 0.36f, b.bottom + 10 * k);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeWidth(h * 0.12f + 3 * k);
            paint.setColor(p.panel);
            cv.drawPath(river, paint);
            paint.setStrokeWidth(h * 0.12f);
            paint.setColor(Ui.withAlpha(0xFF5B92C6, 84));
            cv.drawPath(river, paint);
            // the main roads: wider, edged in the map's line
            float mx = b.left + w * 0.58f, my = b.top + h * 0.47f;
            road(cv, mx, b.top - 10 * k, mx, b.bottom + 10 * k, 7 * k, k);
            road(cv, b.left - 10 * k, my, b.right + 10 * k, my, 7 * k, k);
            if (!Float.isNaN(ax)) {                            // the street the shot looks down
                float dx = bx - ax, dy = by - ay, len = (float) Math.hypot(dx, dy);
                float ex = dx / len * (w + h), ey = dy / len * (w + h);
                road(cv, ax - ex, ay - ey, bx + ex, by + ey, 12 * k, k);
            }
            paint.setStrokeCap(Paint.Cap.ROUND);
            cv.restore();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1 * k);
            paint.setColor(p.line);
            cv.drawRoundRect(b, 16 * k, 16 * k, paint);
        }

        /** A road on the map: the paper's colour between two fine edges. */
        private void road(Canvas cv, float x0, float y0, float x1, float y1, float width, float k) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeWidth(width + 2 * k);
            paint.setColor(Ui.withAlpha(p.text, 46));
            cv.drawLine(x0, y0, x1, y1, paint);
            paint.setStrokeWidth(width);
            paint.setColor(p.panel);
            cv.drawLine(x0, y0, x1, y1, paint);
        }

        /** The subject on the map: an ink dot with a white ring. */
        private void subjectDot(Canvas cv, float x, float y, float pop, float k) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            cv.drawCircle(x, y, 11 * k * pop, paint);
            paint.setColor(p.text);
            cv.drawCircle(x, y, 8 * k * pop, paint);
        }

        /** A word over a picture, centred, with a soft pale backing. */
        private void tag(Canvas cv, String s, float x, float y, float k, boolean onDark) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Ui.font(getContext(), 700));
            paint.setTextSize(12.5f * getResources().getDisplayMetrics().scaledDensity);
            float tw = paint.measureText(s), th = paint.getTextSize();
            // 5.32: kept inside the picture (Stand here's tag was cut at the map's edge)
            x = Math.max(tw / 2 + 14 * k, Math.min(getWidth() - tw / 2 - 14 * k, x));
            RectF r = new RectF(x - tw / 2 - 8 * k, y - th / 2 - 6 * k, x + tw / 2 + 8 * k, y + th / 2 + 6 * k);
            paint.setColor(onDark ? 0xCC0B1220 : Ui.withAlpha(p.bg, 235));
            cv.drawRoundRect(r, 9 * k, 9 * k, paint);
            paint.setColor(onDark ? 0xFFFFFFFF : p.text);
            cv.drawText(s, x - tw / 2, y + th * 0.35f, paint);
        }

        /** A time of day for a fraction between two times, "1:05 PM". */
        private String clock(int fromMin, int toMin, float f) {
            int m = Math.round(lerp(fromMin, toMin, f));
            int hh = (m / 60) % 24, mm = m % 60;
            return String.format(Locale.US, "%d:%02d %s", hh % 12 == 0 ? 12 : hh % 12, mm, hh < 12 ? "AM" : "PM");
        }

        /**
         * The viewfinder's scene in a box: the sky by the sun's height, the land, a tower on the horizon, the sun's
         * dotted path with hours, the sun at {@code f} along it, and the frame's corners. {@code tilt} moves the
         * horizon (pixels, up positive), {@code zoom} scales the scene round the tower's top.
         */
        private void scene(Canvas cv, RectF b, float f, float tilt, float zoom, boolean hours, float k) {
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(b, 16 * k, 16 * k, android.graphics.Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            cv.translate(scenePan, 0);
            float horizon = b.top + b.height() * 0.70f + tilt;
            float cx = b.centerX();
            float tw = b.width() * 0.07f, th = b.height() * 0.30f, ttop = horizon - th;
            cv.save();
            cv.scale(zoom, zoom, cx, ttop);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, b.top - b.height(), 0, horizon, 0xFF26304A, 0xFFD39364, Shader.TileMode.CLAMP));
            cv.drawRect(b.left - b.width(), b.top - b.height(), b.right + b.width(), horizon, paint);
            paint.setShader(null);
            paint.setColor(0xFF141820);
            cv.drawRect(b.left - b.width(), horizon, b.right + b.width(), b.bottom + b.height(), paint);
            paint.setColor(0x66FFE2BF);
            paint.setStrokeWidth(1 * k);
            cv.drawLine(b.left - b.width(), horizon, b.right + b.width(), horizon, paint);
            // the sun's path: an arc from upper left down through the tower's top to the horizon at right
            android.graphics.Path path = new android.graphics.Path();
            float x0 = b.left + b.width() * 0.05f, y0 = b.top + b.height() * 0.22f + tilt;
            float x1 = b.right - b.width() * 0.08f, y1 = horizon + b.height() * 0.06f;
            float qx = cx + b.width() * 0.18f, qy = b.top + b.height() * 0.18f + tilt;
            path.moveTo(x0, y0);
            path.quadTo(qx, qy, x1, y1);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * k);
            paint.setColor(Ui.withAlpha(bodyColor(), 200));
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{2 * k, 6 * k}, 0));
            cv.drawPath(path, paint);
            paint.setPathEffect(null);
            android.graphics.PathMeasure pm = new android.graphics.PathMeasure(path, false);
            float[] pos = new float[2];
            if (hours) {
                String[] hs = {"2", "3", "4", "5"};
                paint.setTypeface(Ui.font(getContext(), 600));
                paint.setTextSize(10.5f * getResources().getDisplayMetrics().scaledDensity);
                for (int i = 0; i < hs.length; i++) {
                    pm.getPosTan(pm.getLength() * (0.15f + 0.24f * i), pos, null);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xCCFFFFFF);
                    cv.drawCircle(pos[0], pos[1], 2.2f * k, paint);
                    cv.drawText(hs[i], pos[0] - 3 * k, pos[1] - 7 * k, paint);
                }
            }
            // the tower, a silhouette with a lit edge
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF0C0F15);
            cv.drawRect(cx - tw / 2, ttop, cx + tw / 2, horizon + 2 * k, paint);
            cv.drawRect(cx - tw * 0.18f, ttop - th * 0.25f, cx + tw * 0.18f, ttop, paint);
            paint.setColor(0x55FFD9A6);
            cv.drawRect(cx + tw / 2 - 1.5f * k, ttop, cx + tw / 2, horizon, paint);
            // the sun
            pm.getPosTan(pm.getLength() * Math.max(0f, Math.min(1f, f)), pos, null);
            float sr = 10 * k;
            paint.setColor(0x55FFC067);
            cv.drawCircle(pos[0], pos[1], sr * 2.2f, paint);
            paint.setColor(bodyColor());
            cv.drawCircle(pos[0], pos[1], sr, paint);
            sunX = (pos[0] - cx) * zoom + cx;
            sunY = (pos[1] - ttop) * zoom + ttop;
            cv.restore();
            cv.restore();
            corners(cv, b, k);
        }

        private float sunX, sunY;   // where scene() drew the sun, for the finger
        private float scenePan;     // the camera turned: the scene moves sideways under the corners

        private void corners(Canvas cv, RectF b, float k) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * k);
            paint.setStrokeCap(Paint.Cap.SQUARE);
            paint.setColor(0xFFFFFFFF);
            float in = 14 * k, c = 22 * k;
            float fl = b.left + in, fr = b.right - in, ft = b.top + in, fb = b.bottom - in;
            cv.drawLine(fl, ft, fl + c, ft, paint); cv.drawLine(fl, ft, fl, ft + c, paint);
            cv.drawLine(fr, ft, fr - c, ft, paint); cv.drawLine(fr, ft, fr, ft + c, paint);
            cv.drawLine(fl, fb, fl + c, fb, paint); cv.drawLine(fl, fb, fl, fb - c, paint);
            cv.drawLine(fr, fb, fr - c, fb, paint); cv.drawLine(fr, fb, fr, fb - c, paint);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        /** A round key with its icon, its name under it; lit keys take the accent. */
        private float slot = Float.MAX_VALUE;   // the width each key of a row has, for its name

        private void key(Canvas cv, float x, float y, float r, Ui.Icon icon, String name, float lit, float k) {
            // 6.10 (owner: "the buttons confuse the user as if they have to be pressed now"): a legend, the icon and its
            // name, lit in turn; no disc, ring or finger that would make it read as a key on the screen
            paint.setShader(null);
            boolean on = lit > 0.5f;
            android.graphics.drawable.Drawable d = Ui.icon(getContext(), icon, on ? p.accent : p.muted);
            int ih = Math.round(r * 1.05f);
            d.setBounds(Math.round(x - ih / 2f), Math.round(y - ih / 2f), Math.round(x + ih / 2f), Math.round(y + ih / 2f));
            d.draw(cv);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Ui.font(getContext(), on ? 600 : 500));
            paint.setTextSize(12.5f * getResources().getDisplayMetrics().scaledDensity);
            float room = slot - 12 * k;   // the name fits its share of the row, with a gap to the next
            if (paint.measureText(name) > room) paint.setTextSize(paint.getTextSize() * room / paint.measureText(name));
            paint.setColor(on ? p.text : p.muted);
            float tw = paint.measureText(name);
            cv.drawText(name, x - tw / 2, y + ih / 2f + 18 * k, paint);
        }

        // ---- the pictures ----

        /** Your subject: a finger taps the map, the subject's dot pops up, What is it? offers kinds. */
        private void drawTap(Canvas cv, RectF b, float k, boolean askKind) {
            mapBox(cv, b, k);
            float sx = b.centerX() - b.width() * 0.12f, sy = b.centerY() - b.height() * 0.05f;
            float come = (float) ease(part(0f, 0.28f));
            float fx = lerp(b.right - 30 * k, sx, come), fy = lerp(b.bottom - 20 * k, sy, come);
            float pop = ease(part(0.32f, 0.45f));
            if (pop > 0) subjectDot(cv, sx, sy, pop, k);
            float ripple = part(0.28f, 0.5f);
            if (ripple > 0 && ripple < 1) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * k);
                paint.setColor(Ui.withAlpha(p.accent, Math.round(200 * (1 - ripple))));
                cv.drawCircle(sx, sy, (12 + 26 * ripple) * k, paint);
            }
            finger(cv, fx + 4 * k, fy + 14 * k, 1f - part(0.45f, 0.55f), k);
            if (!askKind) {                // 3.24: a street's far end is a point: no kind to pick
                if (pop > 0.9f) tag(cv, "Far end", sx, sy - 32 * k, k, false);
                return;
            }
            // What is it? said by the subject's label, then its kind and height (6.10: the kinds as chips read as keys)
            if (t > 0.55f) tag(cv, t > 0.85f ? "Building \u00b7 30 m" : "What is it?", sx, sy - 32 * k, k, false);
        }

        /**
         * Find the spot (3.24; 5.32, owner: "show the pie region"): the subject on a city map, the sun behind it; the
         * pie of every place you could stand opens out from the subject, each day's spot comes up inside it, one is
         * tapped, a dashed line runs to it from the subject and it says Stand here.
         */
        private void drawSpotsArt(Canvas cv, RectF b, float k) {
            mapBox(cv, b, k);
            float sx = b.left + b.width() * 0.62f, sy = b.top + b.height() * 0.4f;
            float sc = b.height();
            float r0 = sc * 0.15f, r1 = sc * 0.56f;
            float a0 = 116, a1 = 196;                                   // towards the lower left (screen degrees)
            // the sun, behind the subject: on the far side, at the map's edge, its line through the subject
            double back = Math.toRadians((a0 + a1) / 2f + 180);
            float ux = (float) Math.cos(back), uy = (float) Math.sin(back);
            float reach = Math.min((b.right - 20 * k - sx) / Math.max(0.01f, ux), (sy - b.top - 20 * k) / Math.max(0.01f, -uy));
            float sunX = sx + ux * reach, sunY = sy + uy * reach;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * k);
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{0.1f, 7 * k}, 0));
            paint.setColor(Ui.withAlpha(bodyColor(), 200));
            cv.drawLine(sunX, sunY, sx, sy, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(bodyColor(), 70));
            cv.drawCircle(sunX, sunY, 16 * k, paint);
            paint.setColor(bodyColor());
            cv.drawCircle(sunX, sunY, 10 * k, paint);
            // the pie: everywhere you could stand, opening out from the subject
            float open = ease(part(0.04f, 0.34f));
            if (open > 0) {
                float out = r0 + (r1 - r0) * open;
                android.graphics.Path pie = new android.graphics.Path();
                RectF outer = new RectF(sx - out, sy - out, sx + out, sy + out);
                RectF inner = new RectF(sx - r0, sy - r0, sx + r0, sy + r0);
                pie.arcTo(outer, a0, a1 - a0, true);
                pie.arcTo(inner, a1, -(a1 - a0), false);
                pie.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.withAlpha(bodyColor(), 60));
                cv.drawPath(pie, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.6f * k);
                paint.setColor(Ui.withAlpha(bodyColor(), 190));
                cv.drawPath(pie, paint);
            }
            // a spot for each day, inside the pie
            int n = 9;
            float shown = part(0.34f, 0.58f) * n;
            int pick = 6;
            float picked = ease(part(0.68f, 0.8f));
            float px = 0, py = 0;
            for (int i = 0; i < n; i++) {
                float f = i / (float) (n - 1);
                double a = Math.toRadians(a0 + 9 + (a1 - a0 - 18) * f);
                float rr = r0 + (r1 - r0) * (0.38f + 0.3f * (float) Math.sin(f * Math.PI));
                float x = sx + (float) Math.cos(a) * rr, y = sy + (float) Math.sin(a) * rr;
                if (i == pick) { px = x; py = y; }
                float on = Math.max(0, Math.min(1, shown - i));
                if (on <= 0) continue;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
                paint.setAlpha(Math.round(230 * on));
                float big = i == pick ? 1 + picked * 0.7f : 1;
                cv.drawCircle(x, y, 5.5f * k * big, paint);
                paint.setColor(i == pick && picked > 0 ? p.accent : bodyColor());
                paint.setAlpha(Math.round(255 * on));
                cv.drawCircle(x, y, 4f * k * big, paint);
                paint.setAlpha(255);
            }
            if (picked > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(p.accent);
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * k, 6 * k}, 0));
                cv.drawLine(sx, sy, lerp(sx, px, picked), lerp(sy, py, picked), paint);
                paint.setPathEffect(null);
            }
            subjectDot(cv, sx, sy, 1f, k);
            float come = (float) ease(part(0.58f, 0.68f));
            if (come > 0 && t < 0.8f) finger(cv, lerp(b.right - 20 * k, px, come) + 4 * k, lerp(b.bottom - 10 * k, py, come) + 14 * k,
                    1f - part(0.72f, 0.8f), k);
            double mid = Math.toRadians((a0 + a1) / 2f);
            float tx = sx + (float) Math.cos(mid) * (r0 + r1) / 2, ty = sy + (float) Math.sin(mid) * (r0 + r1) / 2;
            if (picked >= 1) tag(cv, "Stand here · Tomorrow", tx, b.bottom - 18 * k, k, false);
            else if (open >= 1 && shown < 1) tag(cv, "Anywhere in here", tx, ty, k, false);
            else if (shown >= n) tag(cv, "A spot for each day", tx, b.bottom - 18 * k, k, false);
        }

        /** On the map: You, the subject and the line; a finger takes the sun round you and the time follows. */
        private void drawSunDrag(Canvas cv, RectF b, float k) {
            mapBox(cv, b, k);
            float ax = b.centerX() - b.width() * 0.05f, ay = b.top + b.height() * 0.38f;    // you
            float bx = b.right - b.width() * 0.16f, by = b.top + b.height() * 0.30f;        // the subject
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 * k);
            paint.setColor(p.accent);
            cv.drawLine(ax, ay, bx, by, paint);
            subjectDot(cv, bx, by, 1f, k);
            float r = Math.min(b.width() * 0.34f, b.height() * 0.48f);
            RectF arc = new RectF(ax - r, ay - r, ax + r, ay + r);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * k);
            paint.setColor(Ui.withAlpha(bodyColor(), 200));
            cv.drawArc(arc, 10, 160, false, paint);   // the day's path, the south half round you
            float f = ease(part(0.2f, 0.85f));
            double ang = Math.toRadians(lerp(150, 40, f));
            float sx = ax + (float) Math.cos(ang) * r, sy = ay + (float) Math.sin(ang) * r;
            paint.setStrokeWidth(1.5f * k);
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{3 * k, 5 * k}, 0));
            cv.drawLine(ax, ay, sx, sy, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(bodyColor(), 70));
            cv.drawCircle(sx, sy, 19 * k, paint);
            paint.setColor(0xFFFFFFFF);
            cv.drawCircle(sx, sy, 13 * k, paint);
            paint.setColor(bodyColor());
            cv.drawCircle(sx, sy, 10.5f * k, paint);
            Ui.drawPinHalo(cv, ax, ay, 2.2f * k, p.you, 1f);
            Ui.drawPin(cv, ax, ay, 2.2f * k, 0f, 1f);
            float press = part(0.1f, 0.2f) * (1 - part(0.88f, 0.98f));
            finger(cv, sx + 6 * k, sy + 12 * k, press, k);
            if (t > 0.12f) tag(cv, clock(10 * 60, 16 * 60 + 40, f), sx, sy - 30 * k, k, false);
        }

        // ---- 6.8: the ways in that 6.1 to 6.7 added ----

        /** A text field over a picture, its words typed in as {@code typed} goes from 0 to 1, a caret after them. */
        private void field(Canvas cv, RectF r, String words, float typed, float k) {
            // 6.10: the words come as said, in quotes; a drawn box with a caret read as a field to type in now
            paint.setShader(null);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Ui.font(getContext(), 500));
            paint.setTextSize(15f * getResources().getDisplayMetrics().scaledDensity);
            String all = "\u201C" + words + "\u201D";
            float room = r.width() - 8 * k;
            if (paint.measureText(all) > room) paint.setTextSize(paint.getTextSize() * room / paint.measureText(all));
            float x = r.centerX() - paint.measureText(all) / 2;
            String shown = all.substring(0, Math.round(all.length() * Math.max(0, Math.min(1, typed))));
            paint.setColor(p.text);
            cv.drawText(shown, x, r.centerY() + paint.getTextSize() * 0.35f, paint);
        }

        /** A numbered disc on the map, in the body's colour, dropping in as {@code drop} goes from 0 to 1. */
        private void numberPin(Canvas cv, float x, float y, String n, float drop, float k) {
            if (drop <= 0) return;
            float back = drop - 1f;
            float lift = (1f - Math.min(1f, 1f + 2.7f * back * back * back + 1.7f * back * back)) * 18 * k;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(Math.round(255 * Math.min(1, drop * 3)));
            cv.drawCircle(x, y + lift, 12.5f * k, paint);
            paint.setColor(bodyColor());
            paint.setAlpha(Math.round(255 * Math.min(1, drop * 3)));
            cv.drawCircle(x, y + lift, 10.5f * k, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTypeface(Ui.font(getContext(), 700));
            paint.setTextSize(11.5f * getResources().getDisplayMetrics().scaledDensity);
            cv.drawText(n, x - paint.measureText(n) / 2, y + lift + paint.getTextSize() * 0.36f, paint);
            paint.setAlpha(255);
        }

        /**
         * The Trip planner: the city and the days typed in, then the plan comes up on the map as numbered places
         * joined in time order, and the trip is said.
         */
        private void drawTrip(Canvas cv, RectF b, float k) {
            RectF top = new RectF(b.left, b.top, b.right, b.top + 40 * k);
            RectF map = new RectF(b.left, top.bottom + 10 * k, b.right, b.bottom);
            mapBox(cv, map, k);
            field(cv, top, "Seville · 3 days from Dec 20", part(0.02f, 0.3f), k);
            float w = map.width(), h = map.height();
            float[][] at = {{0.22f, 0.36f}, {0.5f, 0.66f}, {0.8f, 0.3f}};
            float join = part(0.62f, 0.82f);
            if (join > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f * k);
                paint.setColor(Ui.withAlpha(p.text, 150));
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * k, 5 * k}, 0));
                android.graphics.Path way = new android.graphics.Path();
                way.moveTo(map.left + w * at[0][0], map.top + h * at[0][1]);
                for (int i = 1; i < at.length; i++) way.lineTo(map.left + w * at[i][0], map.top + h * at[i][1]);
                android.graphics.PathMeasure pm = new android.graphics.PathMeasure(way, false);
                android.graphics.Path part = new android.graphics.Path();
                pm.getSegment(0, pm.getLength() * join, part, true);
                cv.drawPath(part, paint);
                paint.setPathEffect(null);
            }
            for (int i = 0; i < at.length; i++)
                numberPin(cv, map.left + w * at[i][0], map.top + h * at[i][1], String.valueOf(i + 1), part(0.34f + 0.1f * i, 0.5f + 0.1f * i), k);
            if (t > 0.84f) tag(cv, "3 shots · Dec 20 to 22", map.centerX(), map.bottom - 20 * k, k, false);
            else if (t > 0.32f) tag(cv, "Making the plan…", map.centerX(), map.bottom - 20 * k, k, false);
        }

        /**
         * The Shot planner's question: its four answers come in one by one, each its icon and words, and the first
         * lights. 6.10 (owner: drawn keys "confuse the user as if they have to be pressed now"): a list said, not the
         * sheet's rows drawn with a finger on one.
         */
        private void drawAsk(Canvas cv, RectF b, float k) {
            paint.setShader(null);
            paint.setPathEffect(null);
            float sp = getResources().getDisplayMetrics().scaledDensity;
            Ui.Icon[] icons = {Ui.Icon.TOOL_PLAN, Ui.Icon.TOOL_FIND, Ui.Icon.TOOL_LINE, Ui.Icon.LOCATE};
            String[] names = {"Describe it", "A subject", "A street", "Where I'll stand"};
            float rowH = Math.min(44 * k, b.height() / 4f);
            float y0 = b.centerY() - rowH * 2;
            paint.setTextSize(Math.min(16 * sp, rowH * 0.46f));
            paint.setTypeface(Ui.font(getContext(), 600));
            float widest = 0;
            for (String n : names) widest = Math.max(widest, paint.measureText(n));
            int ih = Math.round(Math.min(24 * k, rowH * 0.55f));
            float left = b.centerX() - (ih + 14 * k + widest) / 2;
            boolean lit0 = t > 0.62f;
            for (int i = 0; i < 4; i++) {
                float in = ease(part(0.06f + 0.11f * i, 0.26f + 0.11f * i));
                if (in <= 0) continue;
                boolean lit = i == 0 && lit0;
                float cy = y0 + rowH * (i + 0.5f) + (1 - in) * 10 * k;
                int a = Math.round(255 * in * (lit0 && !lit ? 0.55f : 1f));
                android.graphics.drawable.Drawable d = Ui.icon(getContext(), icons[i], lit ? p.accent : p.text);
                d.setAlpha(a);
                d.setBounds(Math.round(left), Math.round(cy - ih / 2f), Math.round(left + ih), Math.round(cy + ih / 2f));
                d.draw(cv);
                paint.setStyle(Paint.Style.FILL);
                paint.setTypeface(Ui.font(getContext(), lit ? 700 : 500));
                paint.setColor(lit ? p.accent : p.text);
                paint.setAlpha(a);
                cv.drawText(names[i], left + ih + 14 * k, cy + paint.getTextSize() * 0.35f, paint);
                paint.setAlpha(255);
            }
        }

        /**
         * Describe it: the shot said in words, then the two towers come up on the map, the sun beyond the gap between
         * them, the line through the gap, and where you stand drops onto it with its day and time.
         */
        private void drawDescribe(Canvas cv, RectF b, float k) {
            RectF top = new RectF(b.left, b.top, b.right, b.top + 40 * k);
            RectF map = new RectF(b.left, top.bottom + 10 * k, b.right, b.bottom);
            mapBox(cv, map, k);
            field(cv, top, "The sun between the two towers", part(0.02f, 0.34f), k);
            float w = map.width(), h = map.height();
            float ax = map.left + w * 0.46f, ay = map.top + h * 0.34f;   // the two towers
            float bx = map.left + w * 0.62f, by = map.top + h * 0.42f;
            float gx = (ax + bx) / 2, gy = (ay + by) / 2;                 // the gap
            float yx = map.left + w * 0.3f, yy = map.top + h * 0.8f;     // you
            float ux = gx - yx, uy = gy - yy, len = (float) Math.hypot(ux, uy);
            ux /= len; uy /= len;
            float reach = Math.min((map.right - 22 * k - gx) / Math.max(0.01f, ux), (gy - map.top - 22 * k) / Math.max(0.01f, -uy));
            float sunX = gx + ux * reach, sunY = gy + uy * reach;
            float sun = ease(part(0.42f, 0.54f));
            if (sun > 0) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.withAlpha(bodyColor(), Math.round(70 * sun)));
                cv.drawCircle(sunX, sunY, 17 * k, paint);
                paint.setColor(bodyColor());
                paint.setAlpha(Math.round(255 * sun));
                cv.drawCircle(sunX, sunY, 10.5f * k, paint);
                paint.setAlpha(255);
            }
            float line = part(0.54f, 0.7f);
            if (line > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.5f * k);
                paint.setColor(Ui.withAlpha(bodyColor(), 200));
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{0.1f, 7 * k}, 0));
                cv.drawLine(sunX, sunY, lerp(sunX, yx, line), lerp(sunY, yy, line), paint);
                paint.setPathEffect(null);
            }
            subjectDot(cv, ax, ay, ease(part(0.34f, 0.44f)), k);
            subjectDot(cv, bx, by, ease(part(0.38f, 0.48f)), k);
            float drop = part(0.66f, 0.84f);
            if (drop > 0) {
                float back = drop - 1f;
                float eased = 1f + 2.7f * back * back * back + 1.7f * back * back;
                Ui.drawPinHalo(cv, yx, yy, 2.2f * k, p.you, drop);
                Ui.drawPin(cv, yx, yy, 2.2f * k, (eased - 1f) * 26f * 2.2f * k, Math.min(1f, drop * 3f));
            }
            if (t > 0.86f) tag(cv, "Stand here · Dec 3, 5:41 PM", map.centerX(), map.bottom - 20 * k, k, false);
            else if (t > 0.36f && t < 0.64f) tag(cv, "Finding it…", map.centerX(), map.bottom - 20 * k, k, false);
        }

        /**
         * Where I'll stand: your spot drops onto the map; then the view from it, which a finger turns, and fast forward
         * runs the days at the same hour, the sun moving along the horizon as the seasons go.
         */
        private void drawStand(Canvas cv, RectF b, float k) {
            if (t < 0.3f) {
                mapBox(cv, b, k);
                float yx = b.centerX() - b.width() * 0.08f, yy = b.centerY() + b.height() * 0.1f;
                float drop = part(0.03f, 0.18f);
                if (drop > 0) {
                    float back = drop - 1f;
                    float eased = 1f + 2.7f * back * back * back + 1.7f * back * back;
                    Ui.drawPinHalo(cv, yx, yy, 2.2f * k, p.you, drop);
                    Ui.drawPin(cv, yx, yy, 2.2f * k, (eased - 1f) * 26f * 2.2f * k, Math.min(1f, drop * 3f));
                }
                if (t > 0.18f) tag(cv, "Your spot", yx, yy - 52 * k, k, false);
                return;
            }
            RectF pic = new RectF(b.left, b.top, b.right, b.bottom - 40 * k);
            float turn = ease(part(0.34f, 0.58f));
            float days = part(0.64f, 0.96f);
            scenePan = lerp(-b.width() * 0.18f, b.width() * 0.08f, turn);
            // the same hour on other days: the sun higher in summer, lower in winter (a swing along its path)
            scene(cv, pic, 0.55f + 0.18f * (float) Math.sin(days * Math.PI * 2), 0, 1, false, k);
            scenePan = 0;
            if (t < 0.6f) {
                float fx = lerp(pic.left + pic.width() * 0.3f, pic.right - pic.width() * 0.3f, turn);
                finger(cv, fx, pic.centerY(), part(0.32f, 0.36f) * (1 - part(0.58f, 0.62f)), k);
                tag(cv, "Turn", pic.centerX(), pic.top + 30 * k, k, true);
            }
            // the day under the picture, running through the year at the same time of day (6.10: a caption, not the
            // day row's keys)
            String[] months = {"Dec 3", "Jan 14", "Feb 25", "Apr 8", "May 20", "Jul 1", "Aug 12", "Sep 23", "Nov 4", "Dec 3"};
            String day = months[Math.min(months.length - 1, Math.round(days * (months.length - 1)))] + " \u00b7 5:30 PM";
            caption(cv, day, b.centerX(), pic.bottom + 26 * k, days > 0 && days < 1 ? bodyColor() : p.text, k);
        }

        /** Words under a picture: one line, centred, no box (6.10: a box read as a key). */
        private void caption(Canvas cv, String s, float x, float y, int color, float k) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Ui.font(getContext(), 600));
            paint.setTextSize(13.5f * getResources().getDisplayMetrics().scaledDensity);
            float room = getWidth() - 16 * k;
            if (paint.measureText(s) > room) paint.setTextSize(paint.getTextSize() * room / paint.measureText(s));
            paint.setColor(color);
            cv.drawText(s, x - paint.measureText(s) / 2, y, paint);
        }

        /** Your shot: the still picture, and its keys lighting one after the other. */
        private void drawShot(Canvas cv, RectF b, float k) {
            RectF pic = new RectF(b.left, b.top, b.right, b.top + b.height() * 0.56f);
            scene(cv, pic, 0.62f, 0, 1, false, k);
            drawKeys(cv, new RectF(b.left, pic.bottom + 10 * k, b.right, b.bottom), k, false);
        }

        /** A row of keys, each lit in turn. */
        private void drawKeys(Canvas cv, RectF b, float k, boolean panel) {
            if (pg.keys == null) return;
            int n = pg.keys.length;
            float r = Math.min(24 * k, b.width() / n / 2.6f);
            float y = b.centerY() - 8 * k;
            slot = b.width() / n;
            for (int i = 0; i < n; i++) {
                float x = b.left + b.width() * (i + 0.5f) / n;
                float from = 0.1f + 0.8f * i / n, to = from + 0.8f / n;
                float lit = t >= from && t < to ? (float) Math.sin(Math.PI * (t - from) / (to - from)) : 0;
                if (i == n - 1 && t >= 1f) lit = 0;
                key(cv, x, y, r, pg.keys[i], pg.keyNames[i], lit, k);
            }
        }

        /** The viewfinder's scene: the sun's path draws itself with its hours, then the compass and the heights. */
        private void drawSceneCard(Canvas cv, RectF b, float k) {
            scene(cv, b, 0.48f * ease(part(0f, 0.5f)) + 0.1f, 0, 1, part(0.3f, 0.5f) > 0, k);
            float a = part(0.5f, 0.7f);
            if (a > 0) {   // the compass along the top
                paint.setTypeface(Ui.font(getContext(), 600));
                paint.setTextSize(10.5f * getResources().getDisplayMetrics().scaledDensity);
                paint.setStyle(Paint.Style.FILL);
                String[] dirs = {"S", "210", "SW", "240", "W"};
                for (int i = 0; i < dirs.length; i++) {
                    float x = b.left + b.width() * (0.2f + 0.6f * i / (dirs.length - 1));   // clear of the corners
                    paint.setColor(Ui.withAlpha(0xFFFFFFFF, Math.round(230 * a)));
                    cv.drawText(dirs[i], x - paint.measureText(dirs[i]) / 2, b.top + 20 * k, paint);
                }
            }
            float h = part(0.7f, 0.9f);
            if (h > 0) {   // the heights down the side
                paint.setTypeface(Ui.font(getContext(), 600));
                paint.setTextSize(10.5f * getResources().getDisplayMetrics().scaledDensity);
                paint.setStyle(Paint.Style.FILL);
                float horizon = b.top + b.height() * 0.70f;
                for (int i = 1; i <= 2; i++) {
                    float y = horizon - (horizon - b.top) * 0.36f * i;
                    paint.setColor(Ui.withAlpha(0xFFFFFFFF, Math.round(230 * h)));
                    cv.drawText(i * 10 + "°", b.left + 22 * k, y + 14 * k, paint);
                }
            }
        }

        /** Swipe: sideways turns the camera (6.5); then up and down tilts. */
        private void drawSwipe(Canvas cv, RectF b, float k) {
            float side = ease(part(0.08f, 0.5f));
            float tiltF = part(0.58f, 0.95f);
            float tilt = (float) Math.sin(Math.PI * tiltF) * b.height() * 0.16f;
            // 6.5 (owner): sideways turns the camera, the time stays: the scene slides with the finger
            scenePan = lerp(-b.width() * 0.2f, b.width() * 0.2f, side);
            scene(cv, b, 0.55f, tilt, 1, true, k);
            scenePan = 0;
            if (t < 0.55f) {
                float fx = lerp(b.left + b.width() * 0.3f, b.right - b.width() * 0.3f, side), fy = b.top + b.height() * 0.45f;
                finger(cv, fx, fy, part(0.02f, 0.08f) * (1 - part(0.5f, 0.55f)), k);
                arrow(cv, b.centerX(), b.bottom - 26 * k, true, k);
                tag(cv, "Turn", b.centerX(), b.top + 30 * k, k, true);
            } else {
                float fy = b.top + b.height() * 0.45f - (float) Math.sin(Math.PI * tiltF) * b.height() * 0.16f;
                finger(cv, b.centerX() - b.width() * 0.25f, fy, part(0.55f, 0.6f) * (1 - part(0.95f, 1f)), k);
                arrow(cv, b.right - 28 * k, b.centerY(), false, k);
                tag(cv, "Tilt", b.centerX(), b.top + 30 * k, k, true);
            }
        }

        /** A double-headed arrow, sideways or up and down. */
        private void arrow(Canvas cv, float x, float y, boolean sideways, float k) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f * k);
            paint.setColor(0xE6FFFFFF);
            float l = 22 * k, a = 6 * k;
            if (sideways) {
                cv.drawLine(x - l, y, x + l, y, paint);
                cv.drawLine(x - l, y, x - l + a, y - a, paint); cv.drawLine(x - l, y, x - l + a, y + a, paint);
                cv.drawLine(x + l, y, x + l - a, y - a, paint); cv.drawLine(x + l, y, x + l - a, y + a, paint);
            } else {
                cv.drawLine(x, y - l, x, y + l, paint);
                cv.drawLine(x, y - l, x - a, y - l + a, paint); cv.drawLine(x, y - l, x + a, y - l + a, paint);
                cv.drawLine(x, y + l, x - a, y + l - a, paint); cv.drawLine(x, y + l, x + a, y + l - a, paint);
            }
        }

        /** Pinch: two fingers spread, the lens gets longer, the subject and the sun grow in the same corners. */
        private void drawPinch(Canvas cv, RectF b, float k) {
            float f = ease(part(0.12f, 0.75f));
            float zoom = lerp(1f, 2.3f, f);
            scene(cv, b, 0.5f, 0, zoom, false, k);
            float spread = lerp(18 * k, b.width() * 0.26f, f);
            float a = part(0.04f, 0.12f) * (1 - part(0.8f, 0.9f));
            float cx = b.centerX(), cy = b.centerY();
            finger(cv, cx - spread * 0.8f, cy + spread * 0.5f, a, k);
            finger(cv, cx + spread * 0.8f, cy - spread * 0.5f, a, k);
            int mm = Math.round(lerp(24, 85, f) / 5f) * 5;
            if (f >= 0.99f) mm = 85;
            tag(cv, mm + " mm", cx, b.bottom - 30 * k, k, true);
        }

        /**
         * The time: the band (or the Camera layout's Lined up key) over a small scene, and the tuning scale under it;
         * a finger drags the scale until the playhead meets the Lined up pin and the band lights.
         */
        private void drawTime(Canvas cv, RectF b, float k) {
            boolean camera = Ui.viewfinder(getContext()) == Ui.VF_CAMERA;
            float f = ease(part(0.1f, 0.7f));
            RectF pic = new RectF(b.left, b.top + 40 * k, b.right, b.bottom - 56 * k);
            scene(cv, pic, lerp(0.3f, 0.6f, f), 0, 1, false, k);
            boolean at = f > 0.97f;
            // what the time on screen is, said over the picture (6.10: words, not a filled band that looked like a key)
            int before = Math.round(lerp(52, 0, f));
            String words = camera ? (at ? "\u25cf Lined up" : before + " min before lined up")
                    : (at ? "Lined up \u00b7 " : "") + clock(15 * 60 + 20, 16 * 60 + 12, f) + " \u00b7 Golden hour";
            caption(cv, words, b.centerX(), b.top + 26 * k, at ? bodyColor() : p.text, k);
            // the scale: ticks, a Lined up pin, the playhead
            float sy = b.bottom - 26 * k;
            float x0 = b.left + 16 * k, x1 = b.right - 16 * k;
            float pinX = lerp(x0, x1, 0.72f);
            float shift = lerp(0, pinX - b.centerX(), f);   // the scale moves under a fixed playhead
            paint.setStrokeWidth(1.2f * k);
            paint.setColor(p.muted);
            for (int i = -10; i <= 30; i++) {
                float x = x0 + (x1 - x0) * i / 20f - shift;
                if (x < b.left + 6 * k || x > b.right - 6 * k) continue;
                float hh = i % 5 == 0 ? 12 * k : 6 * k;
                cv.drawLine(x, sy - hh / 2, x, sy + hh / 2, paint);
            }
            float px = pinX - shift;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(bodyColor());
            cv.drawCircle(px, sy - 14 * k, 5 * k, paint);
            paint.setStrokeWidth(2 * k);
            cv.drawLine(px, sy - 10 * k, px, sy + 8 * k, paint);
            paint.setColor(p.text);
            paint.setStrokeWidth(2.5f * k);
            cv.drawLine(b.centerX(), sy - 16 * k, b.centerX(), sy + 14 * k, paint);   // the playhead
            finger(cv, b.centerX() + 30 * k - shift * 0.1f, sy + 4 * k, part(0.05f, 0.1f) * (1 - part(0.7f, 0.78f)), k);
        }

        /** Where it sits: the sun goes to the horizon, behind the middle, just on top, the key lit for each. */
        private void drawSits(Canvas cv, RectF b, float k) {
            RectF pic = new RectF(b.left, b.top, b.right, b.bottom - 50 * k);
            float horizon = pic.top + pic.height() * 0.70f;
            float th = pic.height() * 0.30f, ttop = horizon - th;
            float[] ys = {horizon - 4 * k, horizon - th / 2, ttop - th * 0.25f - 12 * k};
            int stage = t < 0.36f ? 0 : t < 0.7f ? 1 : 2;
            float from = stage == 0 ? pic.top + 20 * k : ys[stage - 1];
            float local = ease(part(stage == 0 ? 0.04f : stage == 1 ? 0.36f : 0.7f, stage == 0 ? 0.28f : stage == 1 ? 0.6f : 0.94f));
            float sy = lerp(from, ys[stage], local);
            // the planning sky and the tower, as Build the shot draws them
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(pic, 16 * k, 16 * k, android.graphics.Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, pic.top, 0, horizon, 0xFF4A5A78, 0xFF8DA0BC, Shader.TileMode.CLAMP));
            cv.drawRect(pic.left, pic.top, pic.right, horizon, paint);
            paint.setShader(null);
            paint.setColor(0xFF1A2130);
            cv.drawRect(pic.left, horizon, pic.right, pic.bottom, paint);
            float cx = pic.centerX(), tw = pic.width() * 0.07f;
            float sr = 10 * k;
            boolean behind = stage == 1;
            if (behind) {
                paint.setColor(bodyColor());
                cv.drawCircle(cx, sy, sr, paint);
            }
            paint.setColor(0xFF0C0F15);
            cv.drawRect(cx - tw / 2, ttop, cx + tw / 2, horizon + 2 * k, paint);
            cv.drawRect(cx - tw * 0.18f, ttop - th * 0.25f, cx + tw * 0.18f, ttop, paint);
            if (!behind) {
                paint.setColor(0x55FFC067);
                cv.drawCircle(cx, sy, sr * 2.2f, paint);
                paint.setColor(bodyColor());
                cv.drawCircle(cx, sy, sr, paint);
            } else {   // behind the subject: the ring shows where it is
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * k);
                paint.setColor(bodyColor());
                cv.drawCircle(cx, sy, sr * 1.8f, paint);
            }
            cv.restore();
            corners(cv, pic, k);
            // 6.10: where it sits, said under the picture (a drawn three-part switch read as one to press)
            String[] names = {"On the horizon", "Behind the middle", "Just on top"};
            caption(cv, names[stage], b.centerX(), b.bottom - 16 * k, p.text, k);
        }

        /**
         * Build the shot (3.11, owner: "viewfinder"): the picture as the camera sees it; the sun comes down and sits just
         * on top of the subject, and its ring shows it is placed.
         */
        private void drawViewfinder(Canvas cv, float cx, float cy, float half, float k) {
            float l = cx - half, r = cx + half, t0 = cy - half * 0.8f, b = cy + half * 0.8f;
            android.graphics.RectF box = new android.graphics.RectF(l, t0, r, b);
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(box, 16 * k, 16 * k, android.graphics.Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            float horizon = t0 + (b - t0) * 0.72f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, t0, 0, horizon, 0xFF2B3550, 0xFFC98A5A, Shader.TileMode.CLAMP));
            cv.drawRect(l, t0, r, horizon, paint);
            paint.setShader(null);
            paint.setColor(0xFF141820);
            cv.drawRect(l, horizon, r, b, paint);
            // the subject: a tower standing on the horizon, a lit edge
            float tw = (r - l) * 0.11f, th = (b - t0) * 0.40f, tx = cx - tw / 2, ttop = horizon - th;
            paint.setColor(0xFF0C0F15);
            cv.drawRect(tx, ttop, tx + tw, horizon + 2 * k, paint);
            paint.setColor(0x55FFD9A6);
            cv.drawRect(tx + tw - 1.5f * k, ttop, tx + tw, horizon, paint);
            // 5.32 (owner: "make it clear you can place the sun or moon anywhere"): a finger takes the body round the
            // picture (high left, high right, low on the horizon), each place left as a faint ring, then sets it just on
            // top of the subject, and the answer comes: where to stand and when
            float sr = 11 * k;
            float[][] at = {
                    {l + (r - l) * 0.2f, t0 + (b - t0) * 0.2f},
                    {l + (r - l) * 0.8f, t0 + (b - t0) * 0.2f},
                    {l + (r - l) * 0.78f, horizon - sr * 1.2f},
                    {cx, ttop - sr}};
            float[][] legs = {{0.1f, 0.28f}, {0.34f, 0.5f}, {0.56f, 0.76f}};
            float sx = at[0][0], sy = at[0][1];
            for (int i = 0; i < legs.length; i++) {
                float f = ease(part(legs[i][0], legs[i][1]));
                if (f <= 0) break;
                sx = lerp(at[i][0], at[i + 1][0], f);
                sy = lerp(at[i][1], at[i + 1][1], f);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * k);
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{3 * k, 4 * k}, 0));
            for (int i = 0; i < legs.length; i++) {   // the places it has been: it can go anywhere
                if (t < legs[i][0]) continue;
                paint.setColor(0x66FFFFFF);
                cv.drawCircle(at[i][0], at[i][1], sr * 1.3f, paint);
            }
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(bodyColor(), 85));
            cv.drawCircle(sx, sy, sr * 2.2f, paint);
            paint.setColor(bodyColor());
            cv.drawCircle(sx, sy, sr, paint);
            finger(cv, sx + 7 * k, sy + 12 * k, part(0.03f, 0.1f) * (1f - part(0.76f, 0.84f)), k);
            float ring = part(0.78f, 0.92f);
            if (ring > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * k);
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{4 * k, 4 * k}, 0));
                paint.setColor(Ui.withAlpha(bodyColor(), Math.round(255 * ring)));
                cv.drawCircle(sx, sy, sr * 1.8f, paint);
                paint.setPathEffect(null);
            }
            String body = moonGuide ? "moon" : "sun";
            float gy = (horizon + b) / 2;
            if (t < 0.8f) tag(cv, "Drag the " + body + " anywhere", cx, gy, k, true);
            else tag(cv, "Distance 420 m · Nov 22, 5:42 PM", cx, gy, k, true);
            cv.restore();
            // the frame's corners: what the lens takes in
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * k);
            paint.setStrokeCap(Paint.Cap.SQUARE);
            paint.setColor(0xFFFFFFFF);
            float in = 14 * k, c = 22 * k;
            float fl = l + in, fr = r - in, ft = t0 + in, fb = b - in;
            cv.drawLine(fl, ft, fl + c, ft, paint); cv.drawLine(fl, ft, fl, ft + c, paint);
            cv.drawLine(fr, ft, fr - c, ft, paint); cv.drawLine(fr, ft, fr, ft + c, paint);
            cv.drawLine(fl, fb, fl + c, fb, paint); cv.drawLine(fl, fb, fl, fb - c, paint);
            cv.drawLine(fr, fb, fr - c, fb, paint); cv.drawLine(fr, fb, fr, fb - c, paint);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        private float ease(float f) {   // CrossPaths arrival: fast start, long soft landing
            float u = 1f - f;
            return 1f - u * u * u;
        }


    }
}
