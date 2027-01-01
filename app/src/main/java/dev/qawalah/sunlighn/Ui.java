package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours, shapes and small views in the DevStore design language (see CrossPaths DESIGN.md). */
final class Ui {

    /**
     * 6.8: the phone's share menu without SunWhere in it (since it takes shared text for Google Maps links, it would
     * otherwise offer itself for its own shots).
     */
    static android.content.Intent chooser(Context c, android.content.Intent send, CharSequence title) {
        android.content.Intent ch = android.content.Intent.createChooser(send, title);
        ch.putExtra(android.content.Intent.EXTRA_EXCLUDE_COMPONENTS,
                new android.os.Parcelable[]{new android.content.ComponentName(c, MainActivity.class)});
        return ch;
    }
    /**
     * A slider moved only by its thumb (3.25, Ali and phase 3 B-13): a press elsewhere on the track does nothing (the
     * stock bar jumped there, so a small touch went from 4° to 16°), and the thumb follows the finger from where it is.
     */
    static android.widget.SeekBar slider(Context c) { return new ThumbSeek(c); }

    static class ThumbSeek extends android.widget.SeekBar {
        private final float reach;
        private float shift;
        private boolean held;

        ThumbSeek(Context c) {
            super(c);
            reach = dp(c, 28);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (!isEnabled()) return false;
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                int w = getWidth() - getPaddingLeft() - getPaddingRight();
                float cx = getPaddingLeft() + w * (float) getProgress() / Math.max(1, getMax());
                held = Math.abs(e.getX() - cx) <= reach;
                shift = cx - e.getX();
            }
            if (!held) return false;
            e.offsetLocation(shift, 0);
            boolean r = super.onTouchEvent(e);
            e.offsetLocation(-shift, 0);
            return r;
        }
    }

    private Ui() {}

    /** The five accents (CrossPaths): night value, day value, and the ink that goes on top of each. */
    static final String[] ACCENT_NAMES = {"Teal", "Sky blue", "Violet", "Amber", "Rose"};
    private static final int[] ACCENT_NIGHT = {0xFF2DD4BF, 0xFF60A5FA, 0xFFA78BFA, 0xFFFBBF24, 0xFFFB7185};
    private static final int[] ACCENT_DAY = {0xFF0D9488, 0xFF2563EB, 0xFF7C3AED, 0xFFB45309, 0xFFE11D48};
    private static final int[] INK_NIGHT = {0xFF04222A, 0xFF0B1B33, 0xFF1E1147, 0xFF2A1B02, 0xFF3A0A18};

    /** The accent setting that follows the body: amber for the sun, violet for the moon (the default). */
    static final int ACCENT_FOLLOW = -1;
    static final int ACCENT_SUN = 3, ACCENT_MOON = 2;

    /**
     * Settings the user can change: theme 0 = follow the phone, 1 = light, 2 = dark; accent
     * {@link #ACCENT_FOLLOW} or 0..4. 3.1 moved the accent to a new key so everyone starts on Sun and moon.
     */
    static int theme(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getInt("theme", 1); }   // 6.17 (owner): light unless chosen
    static int accentIndex(Context c) {
        return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getInt("accent2", ACCENT_FOLLOW);
    }
    static int accentColor(int index, boolean night) { return night ? ACCENT_NIGHT[index] : ACCENT_DAY[index]; }

    /**
     * The design (3.7, owner asked to try both redesigns on the phone): 0 Classic (the 3.6 look), 1 Pocket map (a
     * printed city map: paper, map greys, the line in the body's colour, a map key under the answer), 2 Readout (a
     * handheld navigator: grey case, a graphite readout with large figures, round keys). Pocket map is the default.
     * 3 Appliance (3.19, owner: "a new theme inspired by" a family of Braun-style objects): off-white rounded device
     * faces that stand off the case, an LCD readout (pale by day, black by night), orange round keys, dot grilles.
     * It shares Readout's blocks ({@link Palette#readoutLike()}) and draws them as its own.
     */
    static final int POCKET = 1, READOUT = 2;
    /**
     * 4.31 (owner: "make an alternative improved theme" with the unslop skill): Almanac, a printed sun-and-moon almanac
     * and a photographer waiting at dusk. Quiet graphite surfaces, the colour kept for the moment (the body, the line, the
     * viewfinder, the photos), figures in IBM Plex Mono, sizes on one scale, spacing on a 4 dp grid, and one signature:
     * a horizon mark with the body at its height beside each moment. Stored as 4 (3 was Appliance). Pocket map's layouts.
     */
    static final int ALMANAC = 4;
    /**
     * 4.13 (owner: "delete the standard theme and appliance theme"): two designs are left. The stored numbers stay
     * (1 and 2), so a phone left on Classic (0) or Appliance (3) opens in Pocket map.
     */
    static final String[] DESIGN_CHOICES = {"Pocket map", "Readout", "Almanac"};
    static final int[] DESIGN_VALUES = {POCKET, READOUT, ALMANAC};
    static int design(Context c) {
        int d = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getInt("design", POCKET);
        return d == READOUT ? READOUT : d == ALMANAC ? ALMANAC : POCKET;
    }
    /** The place of a design in {@link #DESIGN_CHOICES}. */
    static int designIndex(int design) {
        for (int i = 0; i < DESIGN_VALUES.length; i++) if (DESIGN_VALUES[i] == design) return i;
        return 0;
    }
    /**
     * Almanac in use: read by {@link #dp}, {@link #text} and {@link #font}, which have no palette. Set by every Palette
     * (each screen makes one before it draws), so it is never stale for the screen being drawn.
     */
    static volatile boolean almanac;
    /**
     * The viewfinder's layout (3.16, owner: "both, in the settings switchable"): 0 Answer band (the moment in a band of
     * the body's colour, the picture under it, a tuning scale for time), 1 Camera (the picture fills the screen, the time
     * over the sky, one orange Lined up key where a shutter would be).
     */
    static final String[] VIEWFINDER_NAMES = {"Answer band", "Camera"};
    static final int VF_BAND = 0, VF_CAMERA = 1;
    static int viewfinder(Context c) {
        return Math.max(0, Math.min(1, c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getInt("viewfinder", VF_BAND)));
    }
    // The body's two colours in the Braun designs: an orange sun and a violet moon, day and night.
    private static final int BRAUN_SUN_DAY = 0xFFD9640A, BRAUN_SUN_NIGHT = 0xFFF5A524;
    private static final int BRAUN_MOON_DAY = 0xFF5747CC, BRAUN_MOON_NIGHT = 0xFFAE9FFF;
    /** The accent for this setting, body, theme and design (the Braun designs have their own sun and moon). */
    static int accentColor(int setting, boolean moon, boolean night, int design) {
        if (setting == ACCENT_FOLLOW) {
            return moon ? (night ? BRAUN_MOON_NIGHT : BRAUN_MOON_DAY) : (night ? BRAUN_SUN_NIGHT : BRAUN_SUN_DAY);
        }
        return accentColor(resolveAccent(setting, moon), night);
    }
    /** The accent in use for this setting and body. */
    static int resolveAccent(int setting, boolean moon) {
        return setting == ACCENT_FOLLOW ? (moon ? ACCENT_MOON : ACCENT_SUN) : Math.max(0, Math.min(4, setting));
    }

    // Palette, night and day twins. Always read through Palette so the theme is never frozen. The accent is
    // rewritten in place when the body changes (CrossPaths "Read-The-Theme": one shared object, never captured).
    static final class Palette {
        final boolean night;
        final int design;
        final int bg, panel, raised, line, text, muted, amber, violet, bad;
        /** You on the map (blue) in the Braun designs; the readout panel of Readout and its words. */
        final int you, readout, readoutText, readoutMuted, readoutLine;
        int accent, ink;
        private final int accentSetting;
        private int accentNow;
        Palette(Context c) { this(c, false); }

        /** {@code forceNight}: the night twin whatever the theme (the viewfinder is a dark instrument). */
        Palette(Context c, boolean forceNight) {
            int theme = theme(c);
            boolean system = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            night = forceNight || theme == 2 || (theme == 0 && system);
            accentSetting = accentIndex(c);
            boolean moon = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).getBoolean("moon", false);
            design = design(c);
            almanac = design == ALMANAC;
            if (design == ALMANAC) {            // one graphite ramp; the colour belongs to the moments
                bg = night ? 0xFF141415 : 0xFFF4F4F2;
                panel = night ? 0xFF1C1C1E : 0xFFFBFBFA;
                raised = night ? 0xFF252527 : 0xFFEAEAE7;
                line = night ? 0xFF2C2C2E : 0xFFDEDEDB;     // the text at about 10% over the page
                text = night ? 0xFFEDEDEB : 0xFF18181A;
                muted = night ? 0xFF9A9A9E : 0xFF6B6B6F;
            } else if (design == POCKET) {      // paper by day, the navy night edition by night
                bg = night ? 0xFF121722 : 0xFFECEBE7;
                panel = night ? 0xFF1A2030 : 0xFFF8F7F4;
                raised = night ? 0xFF222A3C : 0xFFE3E1DC;
                line = night ? 0xFF2D3549 : 0xFFD3D0C9;
                text = night ? 0xFFECEAE4 : 0xFF1C1B19;
                muted = night ? 0xFF9AA1AF : 0xFF5E5B55;
            } else {                            // Readout: grey casework; black by night
                bg = night ? 0xFF0E0E0E : 0xFFE2E1DD;
                panel = night ? 0xFF191918 : 0xFFF7F7F5;
                raised = night ? 0xFF242423 : 0xFFECEBE8;
                line = night ? 0xFF2F2E2C : 0xFFD3D1CC;
                text = night ? 0xFFEDEBE6 : 0xFF161616;
                muted = night ? 0xFF8F8D88 : 0xFF67655F;
            }
            readout = night ? 0xFF222221 : 0xFF1C1C1B;
            readoutText = 0xFFF2F0EA;
            readoutMuted = 0xFFA3A09A;
            readoutLine = 0xFF3A3936;
            you = design == ALMANAC ? (night ? 0xFF86A8D6 : 0xFF3B6EA8) : night ? 0xFF5B95FF : 0xFF1F5FD1;
            setMoon(moon);
            amber = night ? BRAUN_SUN_NIGHT : BRAUN_SUN_DAY;
            violet = night ? BRAUN_MOON_NIGHT : BRAUN_MOON_DAY;
            bad = design == ALMANAC ? (night ? 0xFFE8806E : 0xFFC2412D) : night ? 0xFFF87171 : 0xFFB91C1C;   // 6.27: 5.6:1 on paper
        }

        /** The body chosen. With the accent on Sun and moon, the accent turns amber or violet. */
        void setMoon(boolean moon) {
            this.moonNow = moon;
            accentNow = resolveAccent(accentSetting, moon);
            accent = accentColor(accentSetting, moon, night, design);
            if (accentSetting == ACCENT_FOLLOW) {
                ink = moon && !night ? 0xFFFFFFFF : night && moon ? 0xFF14121F : 0xFF1B1A18;   // dark on the orange sun
            } else {
                ink = night ? INK_NIGHT[accentNow] : 0xFFFFFFFF;
            }
        }
        private boolean moonNow;

        /** Is the moon the body chosen? */
        boolean moon() { return moonNow; }

        /** The accent of the other theme, for the inverted bar that says what happened. */
        int accentOnInverse() { return accentColor(accentSetting, moonNow, !night, design); }

        /** The corner of buttons and fields: round keys in Readout. */
        float keyRadius() { return readoutLike() ? 99 : design == ALMANAC ? 10 : 12; }

        /** Pocket map's layouts: Pocket map itself and Almanac, which is built on them. */
        boolean pocketLike() { return design == POCKET || design == ALMANAC; }

        /**
         * The colour of a selection mark (the open tab, the lit part of a switch). The accent, except in Almanac,
         * where the accent is kept for the main key, the line and the moment, and a selection is ink.
         */
        int mark() { return design == ALMANAC ? text : accent; }

        /** Readout: the answer on a readout panel, round keys with their names under them. */
        boolean readoutLike() { return design == READOUT; }
    }

    // ---- type: IBM Plex Sans Arabic, one family, weight carries the hierarchy (400, 500, 600, 700) ----

    private static final Typeface[] FONTS = new Typeface[4];
    private static final Typeface[] MONO = new Typeface[2];

    static Typeface font(Context c, int weight) {
        // Almanac: hierarchy from size and colour, so 700 reads as 600 and 600 as 500 (no heavy headings)
        if (almanac) weight = weight >= 700 ? 600 : weight >= 600 ? 500 : weight;
        int i = weight >= 700 ? 3 : weight >= 600 ? 2 : weight >= 500 ? 1 : 0;
        if (FONTS[i] == null) {
            String[] names = {"Regular", "Medium", "SemiBold", "Bold"};
            try {
                FONTS[i] = Typeface.createFromAsset(c.getAssets(), "fonts/IBMPlexSansArabic-" + names[i] + ".ttf");
            } catch (RuntimeException e) {
                FONTS[i] = Typeface.create("sans-serif", i == 3 ? Typeface.BOLD : Typeface.NORMAL);
            }
        }
        return FONTS[i];
    }

    /** IBM Plex Mono (4.31, Almanac's figures): 400 or 500. */
    static Typeface mono(Context c, int weight) {
        int i = weight >= 500 ? 1 : 0;
        if (MONO[i] == null) {
            try {
                MONO[i] = Typeface.createFromAsset(c.getAssets(), "fonts/IBMPlexMono-" + (i == 1 ? "Medium" : "Regular") + ".ttf");
            } catch (RuntimeException e) {
                MONO[i] = Typeface.MONOSPACE;
            }
        }
        return MONO[i];
    }

    /** Almanac: a time, a height or a distance set in the mono, figures of one width, no tracking. Else nothing. */
    static TextView figures(Context c, TextView t, int weight) {
        if (!almanac) return t;
        t.setTypeface(mono(c, weight));
        t.setLetterSpacing(0);
        return t;
    }

    /**
     * Almanac's sizes: 12, 14, 16, 20, 28, 40 sp. Anything else goes to the nearest, the smaller on a tie, so text
     * never grows out of the room it was given.
     */
    private static final float[] SCALE = {12, 14, 16, 20, 28, 40};
    static float scaled(float sp) {
        if (!almanac || sp < 10) return sp;
        float best = SCALE[0];
        for (float s : SCALE) if (Math.abs(s - sp) < Math.abs(best - sp)) best = s;
        return best;
    }

    /**
     * The signature of Almanac (4.31): a short horizon with the sun or moon at its height above it (0° on the line,
     * 30° and up at the top; below the horizon half under it), drawn beside a moment. Null in the other designs.
     */
    static View horizonMark(Context c, Palette p, double alt, boolean moon) {
        if (p.design != ALMANAC) return null;
        final int body = moon ? p.violet : p.amber;
        View v = new View(c) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight(), r = dp(c, 3);
                float base = h - dp(c, 4);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(p.muted);
                cv.drawRect(0, base, w, base + Math.max(1, dp(c, 1)), paint);
                float k = (float) Math.max(-0.5, Math.min(1, alt / 30.0));
                float y = base - r - k * (base - 2 * r) + (alt < 0 ? r : 0);
                paint.setColor(body);
                cv.save();
                if (alt < 0) cv.clipRect(0, 0, w, base);
                cv.drawCircle(w / 2f, Math.min(y, base), r, paint);
                cv.restore();
            }
        };
        v.setContentDescription(Math.round(alt) + "°\u00A0up");
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
        return v;
    }

    /** A moment's time with the horizon mark after it (Almanac), or the time alone. */
    static View withMark(Context c, Palette p, TextView time, double alt, boolean moon) {
        View mark = horizonMark(c, p, alt, moon);
        if (mark == null) return time;
        LinearLayout row = new LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.view.ViewGroup.LayoutParams tl = time.getLayoutParams();
        row.addView(time, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20));
        ml.setMarginStart(dp(c, 8));
        row.addView(mark, ml);
        if (tl != null) row.setLayoutParams(tl);
        return row;
    }

    /** Presses scale a control to 0.97 (CrossPaths); it never blocks the click. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    /**
     * 6.28 (audit P2-3): a key made of a layout or a word says "Button" to TalkBack, as a real button does. A view
     * that already has its own accessibility delegate keeps it.
     */
    static void asButton(View v) {
        if (android.os.Build.VERSION.SDK_INT >= 29 && v.getAccessibilityDelegate() != null) return;
        v.setAccessibilityDelegate(BUTTON_ROLE);
    }
    private static final View.AccessibilityDelegate BUTTON_ROLE = new View.AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(android.widget.Button.class.getName());
        }
    };

    static void pressable(View v) {
        asButton(v);
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(100).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
            }
            return false;
        });
    }

    static final int ROUTE_BLUE = 0xFF0A84FF;
    static final int ROUTE_GREEN = 0xFF34C759;
    /** The subject's blue and the line's green on the small maps: toned into the palette in Almanac (4.31). */
    static int routeBlue() { return almanac ? 0xFF4F7FBF : ROUTE_BLUE; }
    static int routeGreen() { return almanac ? 0xFF5E9470 : ROUTE_GREEN; }

    /**
     * 5.1 (owner: "a landscape mode, a proper one"): the screen is wider than it is tall, so the screens lay out side by
     * side (a panel beside the map, the tabs as a rail, the viewfinder's controls beside the picture).
     */
    /**
     * 5.1.2 (owner: "compatible with tablets as well and multiscreen situations"): the window has room for things side by
     * side: the tabs as a rail, a map step's panel beside the map, pages in a column, Home's two columns, a trip as a
     * booklet. A phone on its side; a tablet or an unfolded phone either way up; never a window too narrow for it (a phone
     * on its side split in two is laid out upright). It reads the window, not the screen, so split screen, freeform windows
     * and a second display follow it.
     */
    static boolean wide(Context c) {
        int[] s = windowDp(c);
        return s[0] >= WIDE_MIN_DP && (s[0] > s[1] || s[0] >= WIDE_UPRIGHT_DP);
    }

    /** 5.1.2: the narrowest window laid out wide (rail 80 + a panel + a map), and the narrowest wide one stood upright. */
    static final int WIDE_MIN_DP = 560, WIDE_UPRIGHT_DP = 640;

    /**
     * 5.1.2: wide and on its side (wider than tall): the screens that put a picture beside its controls (the viewfinder,
     * Build the shot, a guide). A tablet upright keeps their upright layout: a tall narrow picture would waste it.
     */
    static boolean sideways(Context c) {
        int[] s = windowDp(c);
        return wide(c) && s[0] > s[1];
    }

    /** 5.1.2: the window wider than tall (the picture is a landscape frame), whatever its size. */
    static boolean landscape(Context c) {
        int[] s = windowDp(c);
        return s[0] > s[1];
    }

    /** The window's width and height in dp. */
    static int[] windowDp(Context c) {
        android.content.res.Configuration cf = c.getResources().getConfiguration();
        if (cf.screenWidthDp > 0 && cf.screenHeightDp > 0) return new int[]{cf.screenWidthDp, cf.screenHeightDp};
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        return new int[]{Math.round(m.widthPixels / m.density), Math.round(m.heightPixels / m.density)};
    }

    /** 5.1.2: a tablet or an unfolded phone (its shortest side 600 dp or more), whatever the window. */
    static boolean tablet(Context c) {
        return c.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    /** The widest a page's column of text and cards grows to on a wide screen: wider is harder to read. */
    static final int PAGE_MAX_DP = 640;

    static int dp(Context c, float v) {
        // Almanac: whole steps of 4 dp from 4 up (the smaller step on a tie: nothing grows out of its room);
        // hairlines, fractions and small nudges inside controls stay as they are
        if (almanac && v > 4 && v == Math.rint(v) && v % 4 != 0) v = 4 * (float) Math.floor((v + 1) / 4);
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Flat rounded surface with a 1dp border. Radii in dp, one per corner is not needed: top-only sheets use topOnly. */
    /**
     * 6.30 (review P1-1: grey filled keys read as disabled on paper, and seven shapes did the same jobs): the second key of
     * a step on Pocket map and Almanac is an outline in the ink (1.5 dp, 40%) on whatever it stands on, the main key's
     * corners and height; Readout keeps its raised keys. Three looks only: main (filled), second (outlined), quiet (words).
     */
    static GradientDrawable secondary(Context c, Palette p) {
        if (!p.pocketLike()) return shape(c, p.raised, p.line, p.keyRadius(), false);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x00000000);
        g.setStroke(Math.max(1, Math.round(dp(c, 1) * 1.5f)), withAlpha(p.text, 0x66));
        g.setCornerRadius(dp(c, p.keyRadius()));
        return g;
    }

    static GradientDrawable shape(Context c, int fill, int stroke, float radiusDp, boolean topOnly) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        if (stroke != 0) g.setStroke(Math.max(1, dp(c, 1)), stroke);
        float r = dp(c, radiusDp);
        if (topOnly) g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        else g.setCornerRadius(r);
        return g;
    }

    static TextView text(Context c, String s, float sp, boolean bold, int color) {
        return text(c, s, sp, bold ? 700 : 400, color);
    }

    static TextView text(Context c, String s, float sp, int weight, int color) {
        TextView t = new TextView(c);
        t.setText(glue(s));
        t.setTextSize(scaled(sp));
        t.setTextColor(sp >= 18 ? color : readable(color));   // large words pass at 3:1 in the orange itself
        t.setTypeface(font(c, weight));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.25f);
        return t;
    }

    /**
     * 6.28 (critique P2-7: "· Night" alone at a line's start): the space before a "·" never breaks, so a line ends on
     * the dot and the next starts with a word.
     */
    static String glue(String s) { return s == null ? null : s.replace(" · ", "\u00a0· "); }

    /** The day sun's text colour: the orange darkened to 5:1 on paper (the orange itself is 3:1; 6.26). */
    static final int SUN_TEXT_DAY = 0xFFA84A05;
    /**
     * 6.27 (audit: the sun's orange as words on paper read at 3.05:1): words in the day sun's orange are drawn in
     * its darker twin; the orange stays for fills, lines and the main key.
     */
    /** 6.27: the words on a disc of the body's colour: dark on the orange, white on the day violet, dark on the night one. */
    static int onBody(Palette p, boolean moon) { return moon && !p.night ? 0xFFFFFFFF : 0xFF14121F; }

    static int readable(int color) { return color == BRAUN_SUN_DAY ? SUN_TEXT_DAY : color; }

    /**
     * One point of the notes under an answer or a setting (3.20, owner: "make these bullet points with icons, app
     * wide"): a small line icon that says what kind of note it is, then the words. Never a paragraph of several ideas:
     * one idea per point. An empty text hides the point.
     */
    /**
     * 5.21/5.22: a key of an icon and its word in one rounded outline (filled in the accent when it is the main one);
     * an icon alone with no word. People's keys, Saved's file keys.
     */
    static LinearLayout iconKey(Context c, Palette p, Icon icon, String label, String description, boolean main, Runnable go) {
        LinearLayout k = new LinearLayout(c);
        k.setGravity(android.view.Gravity.CENTER);
        k.setMinimumHeight(dp(c, 48));              // 6.28 (audit P2-4): was 44
        k.setPadding(dp(c, label.isEmpty() ? 11 : 14), 0, dp(c, label.isEmpty() ? 11 : 16), 0);
        k.setBackground(main ? shape(c, p.accent, 0, p.keyRadius(), false) : secondary(c, p));   // 6.30: no pills
        int ink = main ? p.ink : p.text;
        android.widget.ImageView ic = new android.widget.ImageView(c);
        ic.setImageDrawable(icon(c, icon, ink));
        k.addView(ic, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
        if (!label.isEmpty()) {
            TextView t = text(c, label, 14, 700, ink);
            t.setSingleLine(true);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.setMarginStart(dp(c, 6));
            k.addView(t, tl);
        }
        k.setClickable(true);
        pressable(k);
        k.setContentDescription(description);
        k.setOnClickListener(v -> go.run());
        return k;
    }

    static Note note(Context c, Palette p, Icon icon, CharSequence s) {
        return new Note(c, p, icon, s);
    }

    /**
     * 4.14 (owner: "the most reduction of text on the screen, clean screens, info bubbles, small"): a note is one line;
     * a warning (red) two. What does not fit ends in "…" and a tap on the note opens all of it in a small bubble.
     */
    static final class Note extends LinearLayout {
        final TextView text;
        private final android.widget.ImageView glyph;
        private final Context c;
        private final Palette p;
        private Icon icon;

        Note(Context c, Palette p, Icon icon, CharSequence s) {
            super(c);
            this.c = c;
            this.p = p;
            this.icon = icon;
            setOrientation(HORIZONTAL);
            setGravity(android.view.Gravity.TOP);
            glyph = new android.widget.ImageView(c);
            text = Ui.text(c, "", 12.5f, 400, p.muted);
            addView(glyph);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(c, 9));
            addView(text, tl);
            size(12.5f, 400);
            color(p.muted);
            setText(s);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            setOnClickListener(v -> {
                android.text.Layout l = text.getLayout();
                boolean cut = l != null && l.getLineCount() > 0 && l.getEllipsisCount(l.getLineCount() - 1) > 0;
                if (cut) bubble(this, this.p, text.getText().toString());
            });
        }

        /** The words' size and weight; the icon follows the size, centred on the first line. */
        Note size(float sp, int weight) {
            sp = scaled(sp);
            text.setTextSize(sp);
            text.setTypeface(font(c, weight));
            int side = dp(c, sp + 3.5f);
            float line = sp * 1.25f * c.getResources().getDisplayMetrics().scaledDensity;
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(side, side);
            il.topMargin = Math.max(0, Math.round((line - side) / 2f));
            glyph.setLayoutParams(il);
            return this;
        }

        /** The words' colour, and the icon's with them. */
        Note color(int color) {
            text.setTextColor(readable(color));
            text.setMaxLines(color == p.bad ? 2 : 1);   // 4.14: a warning keeps two lines
            glyph.setImageDrawable(Ui.icon(c, icon, color));
            return this;
        }

        Note icon(Icon i, int color) {
            icon = i;
            glyph.setImageDrawable(Ui.icon(c, i, color));
            return this;
        }

        Note setText(CharSequence s) {
            text.setText(s == null ? "" : s instanceof String ? glue((String) s) : s);
            setVisibility(s == null || s.length() == 0 ? GONE : VISIBLE);
            return this;
        }
    }

    /**
     * 6.30: the app's motion curves (impeccable animate: exponential ease-out for what arrives, a quicker ease-in for what
     * leaves; no bounce).
     */
    static final android.view.animation.Interpolator EASE_OUT = new android.view.animation.PathInterpolator(0.16f, 1f, 0.3f, 1f);
    static final android.view.animation.Interpolator EASE_IN = new android.view.animation.PathInterpolator(0.7f, 0f, 0.84f, 0f);

    /**
     * 6.30 (owner, Saved's tabs under the clock): a page's content scrolled under the status bar. The page's foreground
     * keeps that band in the page's own colour, so the clock and icons stand on paper, never on what scrolls by.
     */
    static void statusScrim(View page, Palette p, int top) {
        if (top <= 0) {
            page.setForeground(null);
            return;
        }
        final int fill = p.bg;
        page.setForeground(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint();
            @Override public void draw(android.graphics.Canvas c) {
                paint.setColor(fill);
                c.drawRect(0, 0, getBounds().width(), top, paint);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(android.graphics.ColorFilter f) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
    }

    /**
     * 6.30 (review P1-7): an empty page's picture, in the product's own words: a ruled horizon, a pin where you stand,
     * a dashed line to a tower, and the sun (the moon) sitting on its top. Drawn, not a stock illustration.
     */
    static final class EmptyArt extends View {
        private final Palette p;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();

        EmptyArt(Context c, Palette p) {
            super(c);
            this.p = p;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float k = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
            float cx = w / 2, ground = h * 0.78f;
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeWidth(1.5f * k);
            paint.setColor(p.line);
            c.drawLine(cx - 110 * k, ground, cx + 110 * k, ground, paint);
            // the tower on the right
            float tx = cx + 52 * k, tw = 14 * k, th = 56 * k;
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(withAlpha(p.text, 0xB0));
            c.drawRect(tx - tw / 2, ground - th, tx + tw / 2, ground, paint);
            // the body on its top
            int body = p.moon() ? p.violet : p.amber;
            paint.setColor(body);
            c.drawCircle(tx, ground - th - 11 * k, 11 * k, paint);
            // the pin where you stand, on the left, and the dashed line from it over the tower's top
            float px = cx - 62 * k;
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * k);
            paint.setColor(p.accent);
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{4 * k, 5 * k}, 0));
            c.drawLine(px, ground - 8 * k, tx, ground - th - 11 * k, paint);
            paint.setPathEffect(null);
            path.reset();
            float r = 9 * k, py = ground - 22 * k;
            path.addCircle(px, py, r, android.graphics.Path.Direction.CW);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(p.bg);
            c.drawPath(path, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setColor(p.text);
            c.drawPath(path, paint);
            c.drawLine(px, py + r, px, ground, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            c.drawCircle(px, py, 3 * k, paint);
        }
    }

    /** Marks a title a heading for TalkBack. */
    /** Puts the keyboard away from a field. */
    /** 6.31: the keyboard up, on this field (once it is in a window). */
    static void showKeyboard(View v) {
        v.requestFocus();
        v.post(() -> {
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(v, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }

    static void hideKeyboard(View v) {
        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    static void asHeading(View v) {
        if (android.os.Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
    }

    /**
     * 4.13: the title of a tab's page (Saved, People, Settings), the same on all three: its name alone, no Back or
     * close key (the phone's Back and the tabs go Home; Material's top-level destinations have no Up).
     */
    static TextView pageTitle(Context c, Palette p, String name) {
        TextView t = text(c, name, 26, 700, p.text);
        t.setMinHeight(dp(c, 48));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    /** 4.16 (Ali: words with no help): a small ? that opens what a term means in a bubble, as Settings' ? keys do. */
    static View infoKey(Context c, Palette p, String name, String words) {
        IconButton q = new IconButton(c, p, Icon.HELP, "What " + name + " means").small();
        q.setOnClickListener(v -> bubble(v, p, words));
        return q;
    }

    /** A label with its ? just after it, on one row (5.1.1: never a ? at the far end, away from its words). */
    static android.widget.LinearLayout withInfo(Context c, Palette p, TextView label, String words) {
        android.widget.LinearLayout r = new android.widget.LinearLayout(c);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.addView(label);
        r.addView(infoKey(c, p, label.getText().toString(), words));
        return r;
    }

    /** 5.1.1: a value that takes the rest of its row and sits at its end (a slider's value after its name and ?). */
    static android.widget.LinearLayout.LayoutParams fillEnd(TextView v) {
        v.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        return new android.widget.LinearLayout.LayoutParams(0, -2, 1f);
    }

    static final String SITS_INFO = "Horizon: on the skyline beside the subject's foot. Middle: behind its middle. On top: "
            + "just touching its top. The app works out where to stand for each.";

    /** A button: primary (accent fill, accent ink) or ghost (raised fill with border). */
    static TextView button(Context c, Palette p, String label, boolean primary) {
        TextView b = text(c, label, 15, 700, primary ? p.ink : p.text);
        b.setGravity(android.view.Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        b.setBackground(primary ? shape(c, p.accent, 0, p.keyRadius(), false) : secondary(c, p));
        if (p.readoutLike()) b.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        b.setMinHeight(dp(c, 48));
        b.setClickable(true);
        pressable(b);
        return b;
    }

    /** A smaller ghost button for a quick action inside a row. */
    /**
     * 4.8 (owner: "the text is white on white, in multiple places"): a text field takes the app's own ink. The screen runs
     * on Android's dark theme, so a field left alone writes white, which a light dialog or a day screen cannot show.
     */
    /**
     * 6.28 (audit P2-6: a dozen dialogs were forced dark over the paper day screens): a dialog's theme follows the
     * palette, and its views are made in a context of the same theme (a Spinner or a CheckBox made in the activity's dark
     * theme writes white).
     */
    static int dialogTheme(Palette p) {
        return p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT;
    }
    static Context dialogContext(Context c, Palette p) {
        return p.night ? c : new android.view.ContextThemeWrapper(c, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    static void ink(android.widget.EditText e, Palette p) {
        e.setTextColor(p.text);
        e.setHintTextColor(p.muted);
        e.setTypeface(font(e.getContext(), 400));
    }

    /** The bubble open now (one at a time; the tests read it). */
    static android.widget.PopupWindow openBubble;

    /**
     * 4.9 (owner: "move most of the descriptions to a ? info bubble"): what a setting does, in a small card beside its ?
     * key; a tap anywhere closes it.
     */
    static android.widget.PopupWindow bubble(View anchor, Palette p, String words) {
        Context c = anchor.getContext();
        if (openBubble != null) openBubble.dismiss();
        TextView t = text(c, words, 13, 400, p.text);   // 4.14: a small bubble
        t.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
        t.setBackground(shape(c, p.raised, p.line, 12, false));
        t.setElevation(dp(c, 6));
        t.setLineSpacing(0, 1.15f);
        int w = Math.min(dp(c, 260), c.getResources().getDisplayMetrics().widthPixels - dp(c, 32));
        android.widget.PopupWindow pw = new android.widget.PopupWindow(t, w, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pw.setOutsideTouchable(true);
        pw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        pw.setElevation(dp(c, 6));
        pw.setOnDismissListener(() -> { if (openBubble == pw) openBubble = null; });
        t.setOnClickListener(v -> pw.dismiss());
        t.setContentDescription(words);
        openBubble = pw;
        // 4.25 (audit: the Lens bubble opened under the phone's Back / Home bar, unreadable): above its key when there is
        // no room below it over that bar
        t.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int h = t.getMeasuredHeight();
        int[] at = new int[2];
        anchor.getLocationOnScreen(at);
        int screen = c.getResources().getDisplayMetrics().heightPixels;
        int nav = android.os.Build.VERSION.SDK_INT >= 23 && anchor.getRootWindowInsets() != null
                ? anchor.getRootWindowInsets().getSystemWindowInsetBottom() : dp(c, 48);
        View root = anchor.getRootView();
        if (root != null && root.getHeight() > 0) screen = Math.max(screen, root.getHeight());
        boolean below = at[1] + anchor.getHeight() + h + dp(c, 8) <= screen - nav;
        pw.showAsDropDown(anchor, anchor.getWidth() - w, below ? 0 : -(anchor.getHeight() + h + dp(c, 4)));
        return pw;
    }

    /** A row that opens or folds what it names (6.33, shared in 6.39): a gear, its name, what it holds, a chevron. */
    static LinearLayout moreRow(Context c, Palette p, String title, String under, boolean open) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 56));
        row.setPadding(dp(c, 14), dp(c, 10), dp(c, 12), dp(c, 10));
        row.setBackground(shape(c, open ? p.raised : p.bg, p.text, 16, false));
        android.widget.ImageView ic = new android.widget.ImageView(c);
        ic.setImageDrawable(icon(c, Ui.Icon.SETTINGS, p.text));
        row.addView(ic, new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(c, title, 15, 700, p.text));
        TextView sub = text(c, under, 12.5f, 400, p.muted);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (open || under.isEmpty()) sub.setVisibility(View.GONE);   // 6.41: open, the choices themselves say it
        words.addView(sub);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(dp(c, 12));
        row.addView(words, wl);
        android.widget.ImageView chev = new android.widget.ImageView(c);
        chev.setImageDrawable(icon(c, Ui.Icon.CHEV_DOWN, p.text));
        chev.setRotation(open ? 180 : 0);
        row.addView(chev, new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        row.setClickable(true);
        pressable(row);
        row.setContentDescription(title + ": " + under);
        return row;
    }

    static TextView smallButton(Context c, Palette p, String label) {
        TextView b = text(c, label, 13, 600, p.text);
        b.setGravity(android.view.Gravity.CENTER);
        b.setMinHeight(dp(c, 48));                  // 6.28 (audit P2-4): was 40
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        b.setBackground(secondary(c, p));      // 6.30: the second key's one look
        b.setClickable(true);
        pressable(b);
        return b;
    }

    /**
     * 6.30 (owner, Now's day row: "some of the buttons don't look great"): the day picker as one control, a track 48 dp
     * tall with ‹ at one end, the day in the middle (one line, made smaller to fit, never wrapped) and › at the other;
     * the Now key beside it has the same height and corners (see {@link #nowKey}).
     */
    static LinearLayout dayStepper(Context c, Palette p, String day, Runnable prev, Runnable pick, Runnable next) {
        LinearLayout t = new LinearLayout(c);
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setMinimumHeight(dp(c, 48));
        t.setBackground(shape(c, p.pocketLike() ? p.panel : p.raised, p.line, p.keyRadius(), false));
        t.addView(stepperEnd(c, p, Icon.CHEV_LEFT, "Previous day", prev), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 48)));
        TextView d = text(c, day, 14, 600, p.text);
        d.setGravity(android.view.Gravity.CENTER);
        d.setSingleLine(true);
        d.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT >= 26)
            d.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        d.setMinHeight(dp(c, 48));
        d.setClickable(true);
        pressable(d);
        d.setContentDescription("Pick a day: " + day);
        d.setOnClickListener(v -> pick.run());
        d.setTag("day_label");
        t.addView(d, new LinearLayout.LayoutParams(0, dp(c, 48), 1f));
        t.addView(stepperEnd(c, p, Icon.CHEV_RIGHT, "Next day", next), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 48)));
        return t;
    }

    private static View stepperEnd(Context c, Palette p, Icon icon, String description, Runnable go) {
        android.widget.ImageView v = new android.widget.ImageView(c);
        v.setImageDrawable(icon(c, icon, p.text));
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        int pad = dp(c, 13);
        v.setPadding(pad, pad, pad, pad);
        v.setClickable(true);
        pressable(v);
        asButton(v);
        v.setContentDescription(description);
        v.setOnClickListener(x -> go.run());
        return v;
    }

    /** 6.30: the Now key beside a day stepper: the clock and "Now", the same height and corners; quiet when it is now. */
    static LinearLayout nowKey(Context c, Palette p, boolean isNow, Runnable go) {
        LinearLayout k = new LinearLayout(c);
        k.setGravity(android.view.Gravity.CENTER);
        k.setMinimumHeight(dp(c, 48));
        k.setPadding(dp(c, 12), 0, dp(c, 14), 0);
        k.setBackground(shape(c, p.pocketLike() ? p.panel : p.raised, p.line, p.keyRadius(), false));
        int ink = isNow ? p.muted : p.text;
        android.widget.ImageView ic = new android.widget.ImageView(c);
        ic.setImageDrawable(icon(c, Icon.CLOCK, isNow ? p.muted : p.accent));
        k.addView(ic, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
        TextView t = text(c, "Now", 14, 600, ink);
        t.setSingleLine(true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(dp(c, 6));
        k.addView(t, tl);
        k.setClickable(true);
        pressable(k);
        k.setContentDescription("Back to the time now");
        if (isNow && android.os.Build.VERSION.SDK_INT >= 30) k.setStateDescription("The time now is shown");
        k.setOnClickListener(v -> go.run());
        return k;
    }

    /** 6.27 (critique: When's one action read as a side key): the small key filled in the accent, the step's main action. */
    static TextView smallMain(Context c, Palette p, String label) {
        TextView b = smallButton(c, p, label);
        b.setTextColor(p.ink);
        b.setBackground(shape(c, p.accent, 0, p.keyRadius(), false));
        return b;
    }

    /**
     * An either/or switch: two or three parts in one track, the chosen one raised. For a setting with a few fixed
     * values (which end of the line, which point a tap places). Not a tab and not a filter.
     */
    static android.widget.LinearLayout segmented(Context c, Palette p, String[] labels, int selected,
                                                 java.util.function.IntConsumer pick) {
        return segmented(c, p, labels, null, selected, pick);
    }

    /** The same switch with a line icon before each label (Sun / Moon); the chosen part's icon takes the accent. */
    static android.widget.LinearLayout segmented(Context c, Palette p, String[] labels, Icon[] icons, int selected,
                                                 java.util.function.IntConsumer pick) {
        android.widget.LinearLayout track = new android.widget.LinearLayout(c);
        boolean ro = p.readoutLike(), lcd = p.design == READOUT;    // Appliance: a raised face in a sunk track
        boolean book = p.pocketLike();   // 6.28 (owner: "make the tools look like Home"): Home's Sun | Moon, words over a rule
        if (book) track.setBackground(underRule(c, p.line, 1));
        else track.setBackground(shape(c, p.raised, ro ? 0 : p.line, ro ? 99 : p.design == ALMANAC ? 10 : 12, false));
        int pad = book ? 0 : dp(c, 3);
        track.setPadding(pad, pad, pad, pad);
        final int[] cur = {selected};
        final int onText = lcd ? p.readoutText : p.text;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView t = text(c, labels[i], book ? 14.5f : 13.5f, on ? 700 : 500, on ? onText : p.muted);
            t.setGravity(android.view.Gravity.CENTER);
            t.setMinHeight(dp(c, book ? 48 : 42));
            t.setPadding(dp(c, 8), 0, dp(c, 8), 0);
            t.setMaxLines(1);                       // 5.1.1: "Pocket map" wrapped and was cut; one line, smaller if need be
            if (android.os.Build.VERSION.SDK_INT >= 26)
                t.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            t.setBackground(segBg(c, p, on, i == 0));
            // 4.8 (owner: "it is not clear it switched", in a dialog nobody rebuilds): the parts restyle themselves at once
            View.OnClickListener click = v -> {
                if (idx == cur[0]) return;
                cur[0] = idx;
                for (int j = 0; j < track.getChildCount(); j++) {
                    View part = track.getChildAt(j);
                    boolean lit = j == idx;
                    TextView tv = part instanceof TextView ? (TextView) part
                            : (TextView) ((android.view.ViewGroup) part).getChildAt(0);
                    tv.setTypeface(font(c, lit ? 700 : 500));
                    tv.setTextColor(lit ? onText : p.muted);
                    part.setSelected(lit);
                    if (part instanceof TextView) part.setBackground(segBg(c, p, lit, j == 0));
                    else {
                        part.setBackground(segBg(c, p, lit, j == 0));
                        android.graphics.drawable.Drawable d = icon(c, icons[j], lit ? p.mark() : p.muted);
                        int sz = dp(c, 20);
                        d.setBounds(0, 0, sz, sz);
                        tv.setCompoundDrawables(d, null, null, null);
                    }
                }
                pick.accept(idx);
            };
            t.setOnClickListener(click);
            t.setSelected(on);
            if (icons == null) {
                track.addView(t, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
                continue;
            }
            // With an icon: icon and word sit together in the middle of their part.
            android.graphics.drawable.Drawable d = icon(c, icons[i], on ? p.mark() : p.muted);
            int s = dp(c, 20);
            d.setBounds(0, 0, s, s);
            t.setCompoundDrawables(d, null, null, null);
            t.setCompoundDrawablePadding(dp(c, 8));
            t.setBackground(null);
            t.setPadding(0, 0, 0, 0);
            t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            android.widget.FrameLayout part = new android.widget.FrameLayout(c);
            part.setMinimumHeight(dp(c, book ? 48 : 42));
            part.setBackground(segBg(c, p, on, i == 0));
            part.setClickable(true);
            part.setSelected(on);
            part.setContentDescription(labels[i]);
            part.setOnClickListener(click);
            part.addView(t, new android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER));
            track.addView(part, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        }
        return track;
    }

    /**
     * A part's background. Pocket map (6.28): Home's Sun | Moon, the chosen word over a bar in the accent, the parts
     * parted by a short hairline. Else the raised part (or nothing).
     */
    static android.graphics.drawable.Drawable segBg(Context c, Palette p, boolean lit, boolean first) {
        if (!p.pocketLike()) return lit ? segOn(c, p) : null;
        java.util.List<android.graphics.drawable.Drawable> layers = new java.util.ArrayList<>();
        java.util.List<int[]> spec = new java.util.ArrayList<>();   // gravity, height (-1: fill), width (-1: fill), inset
        if (lit) { layers.add(shape(c, p.mark(), 0, 2, false)); spec.add(new int[]{android.view.Gravity.BOTTOM | android.view.Gravity.FILL_HORIZONTAL, dp(c, 3), -1, 0}); }
        if (!first) { layers.add(new android.graphics.drawable.ColorDrawable(p.line)); spec.add(new int[]{android.view.Gravity.START | android.view.Gravity.FILL_VERTICAL, -1, Math.max(1, dp(c, 1)), dp(c, 12)}); }
        if (layers.isEmpty()) return null;
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(layers.toArray(new android.graphics.drawable.Drawable[0]));
        for (int i = 0; i < spec.size(); i++) {
            int[] q = spec.get(i);
            d.setLayerGravity(i, q[0]);
            if (q[1] > 0) d.setLayerHeight(i, q[1]);
            if (q[2] > 0) d.setLayerWidth(i, q[2]);
            if (q[3] > 0) { d.setLayerInsetTop(i, q[3]); d.setLayerInsetBottom(i, q[3]); }
        }
        return d;
    }

    /**
     * 6.28 (owner: "make the tools look like Home"): Pocket map's step bar is a masthead, the paper across the top with a
     * rule under it and Home's quarter disc in the corner, the sun (or the moon with its craters) in the accent.
     */
    static final class Masthead extends android.graphics.drawable.Drawable {
        private final Palette p;
        private final float k;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path clip = new android.graphics.Path();
        int top;       // the status bar's height: the disc rises behind it, as on Home
        Masthead(Context c, Palette p) { this.p = p; k = c.getResources().getDisplayMetrics().density; }
        /** The disc's radius: the status bar and the step row's upper half. */
        float radius() { return top + 46 * k; }
        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.bg);
            cv.drawRect(b, paint);
            float r = radius(), cx = b.right, cy = b.top;
            cv.save();
            cv.clipRect(b);
            paint.setColor(p.accent);
            cv.drawCircle(cx, cy, r, paint);
            if (p.moon()) {
                clip.reset();
                clip.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
                cv.clipPath(clip);
                paint.setColor(withAlpha(0xFF000000, p.night ? 46 : 34));
                float[][] craters = {{-0.45f, 0.58f, 0.13f}, {-0.18f, 0.28f, 0.09f}, {-0.64f, 0.30f, 0.07f}, {-0.22f, 0.76f, 0.06f}};
                for (float[] q : craters) cv.drawCircle(cx + q[0] * r, cy + q[1] * r, q[2] * r, paint);
            }
            cv.restore();
            paint.setColor(p.line);
            cv.drawRect(b.left, b.bottom - Math.max(1, k), b.right, b.bottom, paint);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /** A typeface for part of the words (TypefaceSpan(Typeface) needs Android 9; this works from 7). */
    static final class FontSpan extends android.text.style.MetricAffectingSpan {
        private final Typeface tf;
        FontSpan(Typeface tf) { this.tf = tf; }
        @Override public void updateDrawState(android.text.TextPaint tp) { tp.setTypeface(tf); }
        @Override public void updateMeasureState(android.text.TextPaint tp) { tp.setTypeface(tf); }
    }

    /**
     * 6.28 (owner: "make the tools look like Home"): Home's headline in the tools. In Pocket map the key words (the
     * body, "where", a time) are set bold in the body's colour, as Home's "sun" and "where"; elsewhere plain.
     */
    static CharSequence keyed(Palette p, String words, String... keys) {
        words = glue(words);
        if (!p.pocketLike() || p.design == ALMANAC) return words;
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(words);
        int body = p.moon() ? p.violet : p.amber;
        for (String k : keys) {
            if (k == null || k.isEmpty()) continue;
            int at = words.indexOf(k);
            if (at < 0) continue;
            b.setSpan(new android.text.style.ForegroundColorSpan(body), at, at + k.length(), 0);
        }
        return b;
    }

    /** A step's title in Home's voice: 24 sp, its key words in the body's colour (Pocket map). */
    static TextView bookTitle(Context c, Palette p, String words, String... keys) {
        TextView t = text(c, "", p.pocketLike() ? 24 : 22, 700, p.text);
        t.setText(keyed(p, words, keys));
        t.setLetterSpacing(p.pocketLike() ? -0.02f : 0);
        return t;
    }

    /** The time in a moment's words ("Tomorrow · 9:25 AM": "9:25 AM"), or null. */
    static String timeIn(String words) {
        int i = words.lastIndexOf(" · ");
        String last = i >= 0 ? words.substring(i + 3) : words;
        return last.matches(".*\\d{1,2}:\\d{2}.*") ? last : null;
    }

    /**
     * 6.28 (audit P3-1): text drawn on a canvas, in px for {@code v} sp, by Android's own curve (Android 14 grows large
     * text less than small; a plain scaledDensity multiple doubled the ruler's and the chart's words at 200%).
     */
    static float spPx(Context c, float v) {
        return android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics());
    }

    /** A hairline along the foot of a view (Pocket map's rules). */
    static android.graphics.drawable.Drawable underRule(Context c, int colour, int dpH) {
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{new android.graphics.drawable.ColorDrawable(colour)});
        d.setLayerGravity(0, android.view.Gravity.BOTTOM | android.view.Gravity.FILL_HORIZONTAL);
        d.setLayerHeight(0, Math.max(1, dp(c, dpH)));
        return d;
    }

    /** The raised part of a segmented switch: paper, or the graphite of the readout in Readout. */
    private static android.graphics.drawable.Drawable segOn(Context c, Palette p) {
        if (p.design == READOUT) return shape(c, p.night ? p.readoutLine : p.readout, 0, 99, false);
        return shape(c, p.panel, p.line, p.design == ALMANAC ? 6 : 9, false);
    }

    /** Tabs: plain words with a line under the one that is open. They switch what is shown below, nothing else. */
    static android.widget.LinearLayout tabs(Context c, Palette p, String[] labels, int selected,
                                            java.util.function.IntConsumer pick) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView tab = text(c, labels[i], 15, on ? 700 : 500, on ? p.text : p.muted);
            tab.setGravity(android.view.Gravity.CENTER);
            tab.setMinHeight(dp(c, 46));
            tab.setPadding(dp(c, 2), 0, dp(c, 2), 0);
            if (on) {   // the line under the open tab, as wide as its word
                android.graphics.drawable.LayerDrawable under = new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{shape(c, p.mark(), 0, 2, false)});
                under.setLayerGravity(0, android.view.Gravity.BOTTOM | android.view.Gravity.FILL_HORIZONTAL);
                under.setLayerHeight(0, dp(c, 3));
                tab.setBackground(under);
            }
            tab.setClickable(true);
            tab.setContentDescription(labels[i] + (on ? ", shown" : ""));
            tab.setOnClickListener(v -> { if (idx != selected) pick.accept(idx); });
            android.widget.LinearLayout.LayoutParams l = new android.widget.LinearLayout.LayoutParams(-2, -2);
            if (i > 0) l.setMarginStart(dp(c, 20));
            row.addView(tab, l);
        }
        return row;
    }

    /**
     * Big tabs (3.8, owner: "Times, Day are extremely not clear; they need to be separate tabs"): equal parts across
     * the width, an icon over each name, the open one in the accent with a bar under it and a hairline under all.
     */
    static android.widget.LinearLayout bigTabs(Context c, Palette p, String[] labels, Icon[] icons, int selected,
                                               java.util.function.IntConsumer pick) {
        android.widget.LinearLayout wrap = new android.widget.LinearLayout(c);
        wrap.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            android.widget.LinearLayout tab = new android.widget.LinearLayout(c);
            tab.setOrientation(android.widget.LinearLayout.VERTICAL);
            tab.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            tab.setPadding(0, dp(c, 8), 0, 0);
            android.widget.ImageView ic = new android.widget.ImageView(c);
            ic.setImageDrawable(icon(c, icons[i], on ? p.mark() : p.muted));
            tab.addView(ic, new android.widget.LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
            TextView t = text(c, labels[i], 14.5f, on ? 700 : 500, on ? p.text : p.muted);
            android.widget.LinearLayout.LayoutParams tl = new android.widget.LinearLayout.LayoutParams(-2, -2);
            tl.topMargin = dp(c, 4);
            tab.addView(t, tl);
            View bar = new View(c);
            bar.setBackground(on ? shape(c, p.mark(), 0, 2, false) : null);
            android.widget.LinearLayout.LayoutParams bl = new android.widget.LinearLayout.LayoutParams(-1, dp(c, 3));
            bl.topMargin = dp(c, 8);
            tab.addView(bar, bl);
            tab.setClickable(true);
            tab.setMinimumHeight(dp(c, 48));
            tab.setContentDescription(labels[i] + (on ? ", shown" : ""));
            tab.setOnClickListener(v -> { if (idx != selected) pick.accept(idx); });
            row.addView(tab, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        }
        wrap.addView(row, new android.widget.LinearLayout.LayoutParams(-1, -2));
        View hair = new View(c);
        hair.setBackgroundColor(p.line);
        wrap.addView(hair, new android.widget.LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        return wrap;
    }

    /**
     * Where the sun sits, as pictures (3.12.2, owner: "this is not clear"): a tile per choice with the subject, the
     * horizon and the body drawn where the choice puts it, its name under it; the chosen tile outlined in the accent.
     * {@code which[i]}: 0 any (the body faint at all three), 1 horizon, 2 middle, 3 on top.
     */
    static android.widget.LinearLayout sitsChoice(Context c, Palette p, String[] labels, int[] which, int selected,
                                                  java.util.function.IntConsumer pick) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            android.widget.LinearLayout tile = new android.widget.LinearLayout(c);
            tile.setOrientation(android.widget.LinearLayout.VERTICAL);
            tile.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(c, 4), dp(c, 8), dp(c, 4), dp(c, 8));
            GradientDrawable bg = shape(c, on ? withAlpha(p.accent, 24) : p.raised, on ? p.accent : p.line, 14, false);
            if (on) bg.setStroke(Math.max(1, dp(c, 2)), p.accent);
            tile.setBackground(bg);
            tile.addView(new SitsPicture(c, p, which[i], on), new android.widget.LinearLayout.LayoutParams(dp(c, 64), dp(c, 48)));
            TextView t = text(c, labels[i], 13, on ? 700 : 500, on ? p.text : p.muted);
            android.widget.LinearLayout.LayoutParams tl = new android.widget.LinearLayout.LayoutParams(-2, -2);
            tl.topMargin = dp(c, 6);
            tile.addView(t, tl);
            tile.setClickable(true);
            tile.setContentDescription(labels[i] + (on ? ", chosen" : ""));
            View.OnClickListener go = v -> { if (idx != selected) pick.accept(idx); };
            tile.setOnClickListener(go);
            t.setOnClickListener(go);
            android.widget.LinearLayout.LayoutParams l = new android.widget.LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) l.setMarginStart(dp(c, 6));
            row.addView(tile, l);
        }
        return row;
    }

    /** The little picture of a sits tile: the horizon, the subject as a block, the body where the choice puts it. */
    static final class SitsPicture extends View {
        private final Palette p;
        private final int which;
        private final boolean on;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        SitsPicture(Context c, Palette p, int which, boolean on) {
            super(c);
            this.p = p;
            this.which = which;
            this.on = on;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), k = dp(getContext(), 1);
            float horizon = h * 0.8f, bw = w * 0.12f, bh = h * 0.46f, bx = w / 2 - bw / 2, top = horizon - bh;
            float r = w * 0.17f;                                  // wider than the subject, so it shows round it
            int sun = on ? p.accent : withAlpha(p.accent, 170);
            float[] ys = {horizon, top + bh / 2, top - r};      // horizon, middle, on top
            paint.setStyle(Paint.Style.FILL);
            if (which == 0) {
                paint.setColor(withAlpha(sun, 90));
                for (float y : ys) cv.drawCircle(w / 2, y, r * 0.8f, paint);
            } else {
                paint.setColor(sun);
                cv.drawCircle(w / 2, ys[which - 1], r, paint);
            }
            paint.setColor(p.text);                              // the subject, in front of the body
            cv.drawRect(bx, top, bx + bw, horizon, paint);
            paint.setColor(p.muted);
            paint.setStrokeWidth(Math.max(1, 1.5f * k));
            cv.drawLine(0, horizon, w, horizon, paint);
            paint.setColor(p.night ? 0x33000000 : 0x14000000);
            cv.drawRect(0, horizon, w, h, paint);
        }
    }

    /**
     * A small label that names a quality (Soonest, Low sun, Golden hour): 5.22 (review: tinted fills read as pills, which
     * the app has none of) the word in its colour after a small dot of it, no fill.
     */
    static TextView tag(Context c, String label, int color) {
        TextView t = text(c, label, 12.5f, 700, color);
        t.setPadding(0, dp(c, 2), dp(c, 6), dp(c, 2));
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(color);
        int d = dp(c, 6);
        dot.setSize(d, d);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
        t.setCompoundDrawablePadding(dp(c, 6));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return t;
    }

    /**
     * A dropdown: a bordered field with its label small above, the value, and a chevron. A tap opens the list
     * from the bottom ({@link PickSheet}). For picking one of a few named things; never a pill.
     */
    static android.widget.LinearLayout dropdown(Context c, Palette p, String label, String[] options, int selected,
                                                java.util.function.IntConsumer pick) {
        return dropdown(c, p, label, options, null, selected, pick);
    }

    /** 5.1.1: a dropdown whose name is said above it (Settings): its own small label hidden, kept for TalkBack and the list. */
    static android.widget.LinearLayout unlabelled(android.widget.LinearLayout field) {
        View col = field.getChildCount() > 0 ? field.getChildAt(0) : null;
        if (col instanceof android.widget.LinearLayout && ((android.widget.LinearLayout) col).getChildCount() > 1)
            ((android.widget.LinearLayout) col).getChildAt(0).setVisibility(View.GONE);
        return field;
    }

    /** A dropdown whose rows show a colour (the accent). */
    static android.widget.LinearLayout dropdown(Context c, Palette p, String label, String[] options, int[] swatches,
                                                int selected, java.util.function.IntConsumer pick) {
        android.widget.LinearLayout field = new android.widget.LinearLayout(c);
        field.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        field.setGravity(android.view.Gravity.CENTER_VERTICAL);
        field.setBackground(shape(c, p.pocketLike() ? p.panel : p.raised, p.line, p.design == READOUT ? 18 : 12, false));
        field.setPadding(dp(c, p.readoutLike() ? 18 : 14), dp(c, 8), dp(c, 12), dp(c, 8));
        field.setMinimumHeight(dp(c, 52));
        android.widget.LinearLayout col = new android.widget.LinearLayout(c);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        // 6.14 (Ali: TalkBack read "null: 3 days"): with no label, no empty label line and no "null"
        if (label != null) col.addView(text(c, label, 12, 500, p.muted));
        int sel = Math.max(0, Math.min(selected, options.length - 1));
        android.widget.LinearLayout valueRow = new android.widget.LinearLayout(c);
        valueRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if (swatches != null) {
            View dot = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(swatches[sel]);
            dot.setBackground(g);
            android.widget.LinearLayout.LayoutParams dl = new android.widget.LinearLayout.LayoutParams(dp(c, 14), dp(c, 14));
            dl.setMarginEnd(dp(c, 8));
            valueRow.addView(dot, dl);
        }
        valueRow.addView(text(c, options[sel], 15, 600, p.text));
        col.addView(valueRow);
        field.addView(col, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.ImageView chev = new android.widget.ImageView(c);
        chev.setImageDrawable(icon(c, Icon.CHEV_DOWN, p.muted));
        field.addView(chev, new android.widget.LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        field.setContentDescription(label == null ? options[sel] : label + ": " + options[sel]);
        field.setClickable(true);
        pressable(field);
        field.setOnClickListener(v -> {
            android.app.Activity a = activity(c);
            if (a != null) PickSheet.open(a, p, label, options, swatches, sel, pick);
        });
        return field;
    }

    /**
     * A dropdown whose value always stays on one line: the words get smaller (to 11.5 sp), and only then end in an
     * ellipsis. "Today to / Tomorrow" on two lines read as two choices (roadmap, 3.6).
     */
    static android.widget.LinearLayout oneLine(android.widget.LinearLayout dropdown) {
        android.widget.LinearLayout col = (android.widget.LinearLayout) dropdown.getChildAt(0);
        android.widget.LinearLayout valueRow = (android.widget.LinearLayout) col.getChildAt(col.getChildCount() - 1);
        TextView t = (TextView) valueRow.getChildAt(valueRow.getChildCount() - 1);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        final float min = 11.5f * t.getResources().getDisplayMetrics().scaledDensity;
        t.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> {
            android.text.Layout lay = t.getLayout();
            if (lay != null && lay.getLineCount() > 0 && lay.getEllipsisCount(0) > 0 && t.getTextSize() > min) {
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Math.max(min, t.getTextSize() - dp(t.getContext(), 1)));
            }
        });
        return dropdown;
    }

    static android.app.Activity activity(Context c) {
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof android.app.Activity) return (android.app.Activity) c;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    enum Icon {
        LOCATE(R.drawable.ic_locate), HELP(R.drawable.ic_help), CLEAR(R.drawable.ic_close), LAYERS(R.drawable.ic_map),
        CHEV_LEFT(R.drawable.ic_prev), CHEV_RIGHT(R.drawable.ic_next), SETTINGS(R.drawable.ic_settings),
        CLOSE(R.drawable.ic_close), TRIP(R.drawable.ic_trip), BACK(R.drawable.ic_back), BELL(R.drawable.ic_bell),
        BELL_ON(R.drawable.ic_bell_on), SEARCH(R.drawable.ic_search), SAVED(R.drawable.ic_saved),
        SHARE(R.drawable.ic_share), HOME(R.drawable.ic_home), MORE(R.drawable.ic_more), ROTATE(R.drawable.ic_rotate), HEIGHT(R.drawable.ic_height), PLUS(R.drawable.ic_plus), MINUS(R.drawable.ic_minus), LIVE(R.drawable.ic_live), STACK(R.drawable.ic_layers), YEAR(R.drawable.ic_year),
        TRASH(R.drawable.ic_trash), EDIT(R.drawable.ic_edit), CLOUD(R.drawable.ic_cloud), CHEV_DOWN(R.drawable.ic_chevron_down), MOVE(R.drawable.ic_move),
        SUN(R.drawable.ic_sun), MOON(R.drawable.ic_moon), TOOL_LINE(R.drawable.ic_tool_line),
        TOOL_BUILD(R.drawable.ic_tool_build), TOOL_FIND(R.drawable.ic_tool_find), NOW(R.drawable.ic_now), DIRECTIONS(R.drawable.ic_directions), VIEWFINDER(R.drawable.ic_viewfinder),
        LIST(R.drawable.ic_list), CHART(R.drawable.ic_chart), CUBE(R.drawable.ic_cube),
        WARNING(R.drawable.ic_warning), INFO(R.drawable.ic_info), CLOCK(R.drawable.ic_clock), HILL(R.drawable.ic_hill), CHECK(R.drawable.ic_check), NORTH(R.drawable.ic_north), PEOPLE(R.drawable.ic_people), HEART(R.drawable.ic_heart),
        PHOTO(R.drawable.ic_photo), GLOBE(R.drawable.ic_globe), PLAN(R.drawable.ic_plan), TOOL_PLAN(R.drawable.ic_tool_plan),
        CAMERA(R.drawable.ic_camera), PHONE(R.drawable.ic_phone), PERSON_ADD(R.drawable.ic_person_add), PERSON_CHECK(R.drawable.ic_person_check), GRID(R.drawable.ic_grid), FILE(R.drawable.ic_file),
        MIC(R.drawable.ic_mic), SPEAKER(R.drawable.ic_speaker), SPEAKER_OFF(R.drawable.ic_speaker_off), BOTH(R.drawable.ic_both),
        PLAY(R.drawable.ic_play), PAUSE(R.drawable.ic_pause), PLAY_DAYS(R.drawable.ic_play_days), GUIDE(R.drawable.ic_guide),
        COMMENT(R.drawable.ic_comment), SEND(R.drawable.ic_send), HEART_ON(R.drawable.ic_heart_on),
        SAVED_ON(R.drawable.ic_saved_on);
        final int res;
        Icon(int res) { this.res = res; }
    }

    /** A line icon from the CrossPaths set (24 unit grid, 1.8 stroke, round caps), tinted to the theme. */
    static android.graphics.drawable.Drawable icon(Context c, Icon icon, int color) {
        android.graphics.drawable.Drawable d = c.getDrawable(icon.res).mutate();
        d.setTint(color);
        return d;
    }

    /**
     * 4.28.1 (owner: "put accent colour in these for the sun or moon"): a tool's icon with its sun in the accent (amber, or
     * violet for the moon, which leaves the rays out) and the rest in ink. Other icons come back in ink alone.
     */
    static android.graphics.drawable.Drawable toolIcon(Context c, Icon icon, int ink, int accent, boolean moon) {
        int base, body, rays;
        switch (icon) {
            case TOOL_LINE: base = R.drawable.ic_tool_line_base; body = R.drawable.ic_tool_line_body; rays = R.drawable.ic_tool_line_rays; break;
            case TOOL_BUILD: base = R.drawable.ic_tool_build_base; body = R.drawable.ic_tool_build_body; rays = R.drawable.ic_tool_build_rays; break;
            case TOOL_FIND: base = R.drawable.ic_tool_find_base; body = R.drawable.ic_tool_find_body; rays = 0; break;
            default: return icon(c, icon, ink);
        }
        java.util.List<android.graphics.drawable.Drawable> layers = new java.util.ArrayList<>();
        android.graphics.drawable.Drawable b = c.getDrawable(base).mutate();
        b.setTint(ink);
        layers.add(b);
        android.graphics.drawable.Drawable d = c.getDrawable(body).mutate();
        d.setTint(accent);
        layers.add(d);
        if (rays != 0 && !moon) {
            android.graphics.drawable.Drawable r = c.getDrawable(rays).mutate();
            r.setTint(accent);
            layers.add(r);
        }
        return new android.graphics.drawable.LayerDrawable(layers.toArray(new android.graphics.drawable.Drawable[0]));
    }

    /** Round button with a CrossPaths line icon. */
    /**
     * 6.12 (owner: "make it glowing ... it stops glowing when used"): a soft halo in the accent behind a key the app
     * wants found (Home's Take the tour, the Shot planner's guide books), breathing slowly; still with animations off.
     * {@link #unglow} takes it away for good once the key is used.
     */
    static final class Glow extends android.graphics.drawable.Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final boolean round;
        private final float corner, inset;
        private float phase = 0.7f;
        private android.animation.ValueAnimator anim;

        Glow(Context c, int color, boolean round) {
            this.color = color;
            this.round = round;
            corner = dp(c, 14);
            inset = dp(c, 2);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Math.max(1, dp(c, 1.5f)));
        }

        private final RectF box = new RectF(), inner = new RectF();
        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            RectF r = box;                    // 6.28 (audit P3-3): it breathes for ever on Home; no rectangles a frame
            r.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            fill.setColor(withAlpha(color, Math.round(22 + 48 * phase)));
            ring.setColor(withAlpha(color, Math.round(70 + 150 * phase)));
            if (round) {
                float rad = Math.min(r.width(), r.height()) / 2f;
                cv.drawCircle(r.centerX(), r.centerY(), rad, fill);
                cv.drawCircle(r.centerX(), r.centerY(), rad - ring.getStrokeWidth() / 2f, ring);
            } else {
                cv.drawRoundRect(r, corner, corner, fill);
                float h = ring.getStrokeWidth() / 2f;
                inner.set(r.left + h, r.top + h, r.right - h, r.bottom - h);
                cv.drawRoundRect(inner, corner, corner, ring);
            }
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }

        float phase() { return phase; }

        void start() {
            if (anim != null) return;
            anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(1300);
            anim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            anim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            anim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            anim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidateSelf(); });
            anim.start();
        }

        void stop() {
            if (anim != null) anim.cancel();
            anim = null;
        }
    }

    /** 6.12: puts the breathing halo behind a key (round for an icon key, a rounded box for words). */
    static Glow glow(View v, int color, boolean round) {
        Glow g = new Glow(v.getContext(), color, round);
        v.setBackground(g);
        boolean moves = Reveal.motion(v.getContext());
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) { if (moves && x.getBackground() == g) g.start(); }
            @Override public void onViewDetachedFromWindow(View x) { g.stop(); }
        });
        if (moves && v.isAttachedToWindow()) g.start();
        return g;
    }

    /** 6.12: the key was used: no halo again. */
    static void unglow(View v) {
        if (v.getBackground() instanceof Glow) {
            ((Glow) v.getBackground()).stop();
            v.setBackground(null);
        }
    }

    static final class IconButton extends View {
        private Icon icon;
        private int sizeDp = 48;
        private final Palette p;
        private android.graphics.drawable.Drawable drawable;

        /** 4.16 (Ali: Saved's bell, clock and bin had no names): press and hold an icon key to read its name. */
        @Override public void setContentDescription(CharSequence d) {
            super.setContentDescription(d);
            if (android.os.Build.VERSION.SDK_INT >= 26) setTooltipText(d);
        }

        IconButton(Context c, Palette p, Icon icon, String description) {
            super(c);
            this.p = p;
            this.icon = icon;
            this.drawable = tinted();
            setContentDescription(description);
            setClickable(true);
            setBackground(shape(c, p.panel, p.line, p.pocketLike() ? 14 : 24, false));
            pressable(this);
        }

        /**
         * 6.23.4 (owner: map keys the colour of the map were lost on it): a key over the map has a firm outline in
         * the ink and a small shadow, so it stands off a map of its own colour (the 3D map's grey buildings).
         */
        IconButton onMap() {
            GradientDrawable g = shape(getContext(), p.panel, 0, p.pocketLike() ? 14 : 24, false);
            g.setStroke(Math.max(2, dp(getContext(), 1.5f)), withAlpha(p.text, 150));
            setBackground(g);
            setElevation(dp(getContext(), 3));
            return this;
        }

        /** A smaller, borderless button for rows in a list (the icon stays 24dp). */
        IconButton small() {
            sizeDp = 48;                      // 5.1.6 (critique: 40 dp is under a finger's 48); no disc, so it looks the same
            setBackground(null);
            return this;
        }

        private boolean lit;
        private int tint;

        /** Over the viewfinder: a dark glass disc with a white icon. */
        IconButton onScene() {
            tint = 0xFFFFFFFF;
            if (p.readoutLike()) {               // round keys: a ring, no glass
                GradientDrawable g = shape(getContext(), 0x40000000, 0x66FFFFFF, 99, false);
                g.setStroke(Math.max(1, dp(getContext(), 1.5f)), 0x66FFFFFF);
                setBackground(g);
            } else if (p.pocketLike()) {
                setBackground(shape(getContext(), 0x99121722, 0x33FFFFFF, 12, false));
            } else {
                setBackground(shape(getContext(), 0xA60B1220, 0x33FFFFFF, 24, false));
            }
            drawable = tinted();
            return this;
        }

        /** A different size of disc (the icon stays 24dp). */
        IconButton size(int dp) {
            sizeDp = dp;
            return this;
        }

        /** The icon in this colour (a key on the cover's disc). */
        IconButton tint(int color) {
            tint = color;
            drawable = tinted();
            invalidate();
            return this;
        }

        /** No disc, for a key that sits inside a bar. */
        IconButton bare() {
            setBackground(null);
            return this;
        }

        /** A key that is switched on takes the accent. */
        void setLit(boolean on) {
            lit = on;
            drawable = tinted();
            invalidate();
            if (android.os.Build.VERSION.SDK_INT >= 30) setStateDescription(on ? "On" : null);   // 6.27: TalkBack says it is on
        }

        @Override public CharSequence getAccessibilityClassName() { return android.widget.Button.class.getName(); }

        private android.graphics.drawable.Drawable tinted() {
            // The lit bell, and any key that is on, take the accent.
            return Ui.icon(getContext(), icon, icon == Icon.BELL_ON || lit ? p.accent : tint != 0 ? tint : p.text);
        }

        void setIcon(Icon i) {
            icon = i;
            drawable = tinted();
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            int s = dp(getContext(), sizeDp);
            setMeasuredDimension(s, s);
        }

        private float turn;

        /** The icon turned (degrees clockwise), the disc not: the North key points to north (3.20). */
        void setIconRotation(float degrees) {
            if (Math.abs(degrees - turn) < 0.5f) return;
            turn = degrees;
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            int half = dp(getContext(), 12);
            drawable.setBounds(getWidth() / 2 - half, getHeight() / 2 - half, getWidth() / 2 + half, getHeight() / 2 + half);
            drawable.setAlpha(isEnabled() ? 255 : 128);   // disabled is 50%
            int saved = cv.save();
            cv.rotate(turn, getWidth() / 2f, getHeight() / 2f);
            drawable.draw(cv);
            cv.restoreToCount(saved);
        }
    }


    // ---- Pocket map (3.7): the map key, a ruled block naming each mark on the map with its swatch ----

    enum Swatch { YOU, SUBJECT, LINE, BODY }

    /** The map key: a ruled block (a firm rule on top, like a printed map's legend). Rows come from {@link #keyRow}. */
    static android.widget.LinearLayout mapKey(Context c, Palette p) {
        android.widget.LinearLayout key = new android.widget.LinearLayout(c);
        key.setOrientation(android.widget.LinearLayout.VERTICAL);
        View rule = new View(c);
        rule.setBackgroundColor(p.text);
        key.addView(rule, new android.widget.LinearLayout.LayoutParams(-1, Math.max(2, dp(c, 1.5f))));
        return key;
    }

    /** A row of the map key: the swatch, the name, and its value on the right. */
    static void keyRow(Context c, Palette p, android.widget.LinearLayout key, Swatch swatch, String name, String value) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 9), 0, 0);
        row.addView(new SwatchView(c, p, swatch), new android.widget.LinearLayout.LayoutParams(dp(c, 24), dp(c, 16)));
        TextView n = text(c, name, 14, 600, p.text);
        android.widget.LinearLayout.LayoutParams nl = new android.widget.LinearLayout.LayoutParams(-2, -2);
        nl.setMarginStart(dp(c, 10));
        nl.setMarginEnd(dp(c, 12));
        row.addView(n, nl);
        TextView v = text(c, value, 13.5f, 400, p.muted);
        v.setGravity(android.view.Gravity.END);
        row.addView(v, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        row.setContentDescription(name + ": " + value);
        key.addView(row, new android.widget.LinearLayout.LayoutParams(-1, -2));
    }

    /** The marks of the map, small: You (the pin on a blue halo), the subject (an ink dot), the line, the sun or moon. */
    static final class SwatchView extends View {
        private final Palette p;
        private final Swatch kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        SwatchView(Context c, Palette p, Swatch kind) {
            super(c);
            this.p = p;
            this.kind = kind;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas cv) {
            float k = dp(getContext(), 1), cx = getWidth() / 2f, cy = getHeight() / 2f;
            paint.setStyle(Paint.Style.FILL);
            switch (kind) {
                case YOU:                      // 6.19.2: as the map draws it: the pin on a blue halo
                    float u = 0.78f * k, tip = cy + 7 * k;
                    drawPinHalo(cv, cx, tip, u, p.you, 0.8f);
                    drawPin(cv, cx, tip, u, 0, 1f);
                    break;
                case SUBJECT:                  // 6.19.2: as the map draws it: an ink dot in a white ring
                    paint.setColor(withAlpha(p.text, 55));
                    cv.drawCircle(cx, cy, 7.5f * k, paint);
                    paint.setColor(0xFFFFFFFF);
                    cv.drawCircle(cx, cy, 5 * k, paint);
                    paint.setColor(p.text);
                    cv.drawCircle(cx, cy, 3.6f * k, paint);
                    break;
                case LINE:
                    paint.setColor(p.accent);
                    cv.drawRoundRect(new RectF(0, cy - 1.75f * k, getWidth(), cy + 1.75f * k), 2 * k, 2 * k, paint);
                    break;
                case BODY:
                    paint.setColor(p.accent);
                    cv.drawCircle(cx, cy, 6.5f * k, paint);
                    break;
            }
        }
    }

    // ---- Readout (3.7): a graphite panel, the answer in large figures, three numbers under it ----

    /** The readout panel; it stays graphite by day and by night so the figures read the same. */
    static android.widget.LinearLayout readout(Context c, Palette p) {
        android.widget.LinearLayout r = new android.widget.LinearLayout(c);
        r.setOrientation(android.widget.LinearLayout.VERTICAL);
        r.setBackground(shape(c, p.readout, p.night ? p.readoutLine : 0, 22, false));
        r.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return r;
    }

    /** The small line on top of a readout, with a dot in the body's colour. */
    static android.widget.LinearLayout readoutLabel(Context c, Palette p, String words) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        View dot = new View(c);
        dot.setBackground(shape(c, p.accent, 0, 99, false));
        row.addView(dot, new android.widget.LinearLayout.LayoutParams(dp(c, 7), dp(c, 7)));
        TextView t = text(c, words, 12.5f, 500, p.readoutMuted);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        android.widget.LinearLayout.LayoutParams tl = new android.widget.LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(c, 7));
        row.addView(t, tl);
        return row;
    }

    /** Three numbers in a strip, split by hairlines: {value, what it is} each. */
    static android.widget.LinearLayout cells(Context c, Palette p, String[][] cells) {
        android.widget.LinearLayout strip = new android.widget.LinearLayout(c);
        strip.setOrientation(android.widget.LinearLayout.VERTICAL);
        View rule = new View(c);
        rule.setBackgroundColor(p.readoutLine);
        strip.addView(rule, new android.widget.LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        row.setPadding(0, dp(c, 10), 0, 0);
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                View hair = new View(c);
                hair.setBackgroundColor(p.readoutLine);
                android.widget.LinearLayout.LayoutParams hl = new android.widget.LinearLayout.LayoutParams(Math.max(1, dp(c, 1)), -1);
                hl.setMarginStart(dp(c, 10));
                hl.setMarginEnd(dp(c, 10));
                row.addView(hair, hl);
            }
            android.widget.LinearLayout col = new android.widget.LinearLayout(c);
            col.setOrientation(android.widget.LinearLayout.VERTICAL);
            TextView v = text(c, cells[i][0], 16, 600, p.readoutText);
            v.setSingleLine(true);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.setFontFeatureSettings("tnum");
            col.addView(v);
            TextView n = text(c, cells[i][1], 11.5f, 400, p.readoutMuted);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            android.widget.LinearLayout.LayoutParams nl = new android.widget.LinearLayout.LayoutParams(-2, -2);
            nl.topMargin = dp(c, 2);
            col.addView(n, nl);
            col.setContentDescription(cells[i][0] + " " + cells[i][1]);
            row.addView(col, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        }
        strip.addView(row, new android.widget.LinearLayout.LayoutParams(-1, -2));
        return strip;
    }

    /** The large figures of a readout ("4:54 PM"); the part after a space is set smaller. */
    static TextView readoutBig(Context c, Palette p, String figures, float sp) {
        TextView t = text(c, figures, sp, 600, p.readoutText);
        t.setLetterSpacing(-0.02f);
        t.setFontFeatureSettings("tnum");
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** A round key in the body's colour with an icon: the one thing to do next. */
    static android.widget.FrameLayout roundKey(Context c, Palette p, Icon icon, String description, int sizeDp) {
        android.widget.FrameLayout k = new android.widget.FrameLayout(c);
        k.setBackground(shape(c, p.accent, 0, 99, false));
        k.setElevation(dp(c, 3));
        android.widget.ImageView i = new android.widget.ImageView(c);
        i.setImageDrawable(icon(c, icon, p.ink));
        k.addView(i, new android.widget.FrameLayout.LayoutParams(dp(c, 24), dp(c, 24), android.view.Gravity.CENTER));
        k.setContentDescription(description);
        k.setClickable(true);
        pressable(k);
        k.setMinimumWidth(dp(c, sizeDp));
        k.setMinimumHeight(dp(c, sizeDp));
        return k;
    }

    /** A round outlined key with its name under it (Save, Remind me, Directions in Readout). */
    static android.widget.LinearLayout namedKey(Context c, Palette p, Icon icon, String name, boolean lit) {
        android.widget.LinearLayout col = new android.widget.LinearLayout(c);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        android.widget.FrameLayout disc = new android.widget.FrameLayout(c);
        GradientDrawable g = shape(c, p.panel, lit ? p.accent : p.line, 99, false);
        g.setStroke(Math.max(1, dp(c, 1.5f)), lit ? p.accent : p.line);
        disc.setBackground(g);
        android.widget.ImageView i = new android.widget.ImageView(c);
        i.setImageDrawable(icon(c, icon, lit ? p.accent : p.text));
        disc.addView(i, new android.widget.FrameLayout.LayoutParams(dp(c, 22), dp(c, 22), android.view.Gravity.CENTER));
        col.addView(disc, new android.widget.LinearLayout.LayoutParams(dp(c, 50), dp(c, 50)));
        TextView t = text(c, name, 12, 500, p.muted);
        t.setSingleLine(true);
        android.widget.LinearLayout.LayoutParams tl = new android.widget.LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(c, 6);
        col.addView(t, tl);
        col.setContentDescription(name);
        col.setClickable(true);
        pressable(col);
        col.setMinimumHeight(dp(c, 48));
        return col;
    }

    // ---- the pin (CrossPaths): a white pin with a dark outline, tip on the point, soft halo and ground shadow ----

    private static final Path PIN = new Path();
    static {
        // The app icon's pin on a 24 unit grid (CrossPaths icons.js), tip at (12, 21.2).
        PIN.moveTo(12, 2.8f);
        PIN.cubicTo(8.4f, 2.8f, 5.6f, 5.6f, 5.6f, 9.2f);
        PIN.cubicTo(5.6f, 14f, 12, 21.2f, 12, 21.2f);
        PIN.cubicTo(12, 21.2f, 18.4f, 14f, 18.4f, 9.2f);
        PIN.cubicTo(18.4f, 5.6f, 15.6f, 2.8f, 12, 2.8f);
        PIN.close();
    }
    /** Height of the pin above its tip, in grid units. */
    static final float PIN_HEIGHT = 18.4f;

    /** The pale halo round the point the pin marks. {@code grow} runs 0..1. */
    static void drawPinHalo(Canvas cv, float tipX, float tipY, float u, int color, float grow) {
        if (grow <= 0) return;
        Paint ph = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = 8.8f * u * grow;
        ph.setStyle(Paint.Style.FILL);
        ph.setColor(withAlpha(color, 41));
        cv.drawCircle(tipX, tipY, r, ph);
        ph.setStyle(Paint.Style.STROKE);
        ph.setStrokeWidth(Math.max(1f, 0.45f * u));
        ph.setColor(withAlpha(color, 115));
        cv.drawCircle(tipX, tipY, r, ph);
    }

    /**
     * The pin with its tip on (tipX, tipY). {@code u} is pixels per grid unit, {@code rise} moves it up (negative)
     * or down, {@code fade} 0..1 fades it and its shadow in. The shadow stays on the ground.
     */
    static void drawPin(Canvas cv, float tipX, float tipY, float u, float rise, float fade) {
        Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
        float shadowW = 7.6f * u * (0.3f + 0.7f * Math.max(0, Math.min(1, fade)));
        pp.setStyle(Paint.Style.FILL);
        pp.setColor(Color.argb((int) (89 * fade), 3, 10, 25));
        cv.drawOval(new RectF(tipX - shadowW / 2, tipY - 0.9f * u, tipX + shadowW / 2, tipY + 1.5f * u), pp);

        cv.save();
        cv.translate(tipX - 12 * u, tipY - 21.2f * u + rise);
        cv.scale(u, u);
        pp.setStrokeJoin(Paint.Join.ROUND);
        pp.setStyle(Paint.Style.FILL);
        pp.setColor(Color.argb((int) (255 * fade), 255, 255, 255));
        cv.drawPath(PIN, pp);
        cv.drawCircle(12, 9.2f, 2.4f, pp);
        pp.setStyle(Paint.Style.STROKE);
        pp.setStrokeWidth(1.75f);
        pp.setColor(Color.argb((int) (255 * fade), 0x1b, 0x25, 0x37));
        cv.drawPath(PIN, pp);
        cv.drawCircle(12, 9.2f, 2.4f, pp);
        cv.restore();
    }

    static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    /** A scroll area that never grows past a share of the screen height, so a tall card cannot cover the map. */
    static final class CappedScrollView extends android.widget.ScrollView {
        private final float share;
        CappedScrollView(Context c, float share) {
            super(c);
            this.share = share;
            setVerticalScrollBarEnabled(false);
        }
        @Override protected void onMeasure(int w, int h) {
            int cap = (int) (getResources().getDisplayMetrics().heightPixels * share);
            int given = MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED ? cap : Math.min(cap, MeasureSpec.getSize(h));
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(given, MeasureSpec.AT_MOST));
        }
    }

    /** Sun and moon pictures for the results, in the same line style as the other icons (24 unit grid, 1.8 stroke). */
    static final class GlyphView extends View {
        enum Kind { SUN, MOON, SUN_HORIZON, MOON_HORIZON }

        private final Kind kind;
        private final int color;
        private final int px;
        private float lit = 1f;
        private boolean waxing = true;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlyphView(Context c, Kind kind, int color, int sizeDp) {
            super(c);
            this.kind = kind;
            this.color = color;
            this.px = dp(c, sizeDp);
        }

        /** How much of the moon is lit (0..1) and which side. */
        void setMoon(float lit, boolean waxing) {
            this.lit = lit;
            this.waxing = waxing;
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(px, px);
        }

        @Override protected void onDraw(Canvas cv) {
            float s = getWidth() / 24f;
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(1.8f * s);
            paint.setColor(color);
            switch (kind) {
                case SUN: sun(cv, 12 * s, 12 * s, 4.2f * s, 7.4f * s, 9.9f * s, 0, 360, 8); break;
                case SUN_HORIZON:
                    // Half a sun rising over a horizon line.
                    paint.setStyle(Paint.Style.STROKE);
                    RectF half = new RectF(7 * s, 13 * s, 17 * s, 23 * s);
                    cv.drawArc(half, 180, 180, false, paint);
                    for (int i = 0; i < 5; i++) {
                        double a = Math.toRadians(180 + i * 45);
                        cv.drawLine(12 * s + (float) Math.cos(a) * 8.2f * s, 18 * s + (float) Math.sin(a) * 8.2f * s,
                                12 * s + (float) Math.cos(a) * 10.8f * s, 18 * s + (float) Math.sin(a) * 10.8f * s, paint);
                    }
                    cv.drawLine(2.5f * s, 18 * s, 21.5f * s, 18 * s, paint);
                    cv.drawLine(7 * s, 21.5f * s, 17 * s, 21.5f * s, paint);
                    break;
                case MOON: moon(cv, 12 * s, 12 * s, 8 * s, s); break;
                case MOON_HORIZON:
                    moon(cv, 12 * s, 10.5f * s, 5.6f * s, s);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(color);
                    cv.drawLine(2.5f * s, 18.5f * s, 21.5f * s, 18.5f * s, paint);
                    cv.drawLine(7 * s, 21.5f * s, 17 * s, 21.5f * s, paint);
                    break;
            }
        }

        private void sun(Canvas cv, float cx, float cy, float r, float r1, float r2, float from, float to, int rays) {
            paint.setStyle(Paint.Style.STROKE);
            cv.drawCircle(cx, cy, r, paint);
            for (int i = 0; i < rays; i++) {
                double a = Math.toRadians(from + (to - from) * i / rays);
                cv.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                        cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, paint);
            }
        }

        /** The moon with its real lit share: a faint disc, an outline and the lit part filled. */
        private void moon(Canvas cv, float cx, float cy, float r, float s) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(color, 40));
            cv.drawCircle(cx, cy, r, paint);
            paint.setColor(color);
            if (lit > 0.98f) {
                cv.drawCircle(cx, cy, r, paint);
            } else if (lit > 0.02f) {
                Path path = new Path();
                RectF circle = new RectF(cx - r, cy - r, cx + r, cy + r);
                float rx = r * Math.abs(1 - 2 * lit);
                RectF term = new RectF(cx - rx, cy - r, cx + rx, cy + r);
                path.arcTo(circle, -90, 180);                    // the right half, top to bottom
                path.arcTo(term, 90, lit > 0.5f ? 180 : -180);   // back up along the shadow edge
                path.close();
                cv.save();
                if (!waxing) cv.scale(-1, 1, cx, cy);
                cv.drawPath(path, paint);
                cv.restore();
            }
            paint.setStyle(Paint.Style.STROKE);
            cv.drawCircle(cx, cy, r, paint);
        }
    }
}
