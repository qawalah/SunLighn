package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.util.List;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.TimeZone;

/**
 * People (3.37): a place to manage who you are and who you know: Me (handle, name, bio, the numbers), Friends (requests,
 * friends, following, followers, blocked) and Find (search by handle, the guides of people you follow, cities and their
 * guides, with likes). It needs the server and says so; the last answer shows, marked, when there is no network.
 */
final class PeopleScreen extends FrameLayout {
    interface Host {
        void closePeople();
        void say(String words);
        /** Open a guide's shot in the app (its link code), offering to save it. */
        void openShot(String code);
        /** 5.23: the phone's picker for a picture (your avatar); the uri chosen, or nothing. */
        void pickPicture(java.util.function.Consumer<Uri> got);
    }

    private final Ui.Palette p;
    private final Host host;
    private final android.content.SharedPreferences prefs;
    private final ScrollView scroll;
    private final LinearLayout body;
    private int insetTop, insetBottom;
    private int tab;
    private int generation;          // an answer that comes after the tab changed is ignored
    private String query = "";       // Find: the last search
    private String cityOpen;         // Find: the city whose guides show, by slug
    private String cityName;
    private JSONObject guideOpen;    // 5.4: a guide opened here, in the app (it used to open its web page)
    private boolean guideList;       // 5.23: the open guide's shots as a list (folded) rather than picture cards
    private final LinearLayout switcher;   // 5.23 (owner: "tabs should be down"): Feed, Friends, Me at the foot
    private static final java.util.HashMap<String, Bitmap> CARDS = new java.util.HashMap<>();   // guide id -> its picture

    /** Back inside People: an open guide closes first. True when it did. */
    boolean back() {
        if (guideOpen != null) guideOpen = null;          // a guide closes onto the page it was opened from
        else if (personOpen != null) personOpen = null;   // 5.10: a person's page closes onto its list
        else if (!query.isEmpty()) query = "";            // 5.23: a search closes onto its page
        else return false;
        render();
        return true;
    }

    private JSONObject personOpen;   // 5.10: a person's page ({handle, name}), opened by tapping them

    PeopleScreen(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        setBackgroundColor(p.bg);
        setClickable(true);                         // the screen underneath must not get taps
        tab = Math.max(0, Math.min(2, prefs.getInt("people_tab", 2)));      // 5.21: a new phone opens on the feed
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, -1));
        // 5.25 (owner: "not coherent with the rest of the app, make it similar to the 5 tabs"): a bar docked at the foot,
        // over the tab bar, drawn as the tab bar is (TabBar): a hairline, equal parts, an icon over each name
        switcher = new LinearLayout(c);
        switcher.setOrientation(LinearLayout.VERTICAL);
        switcher.setClickable(true);
        switcher.setElevation(Ui.dp(c, 6));
        addView(switcher, new LayoutParams(-1, Ui.dp(c, TabBar.HEIGHT_DP), Gravity.BOTTOM));
        applyPadding();
        render();
    }

    private static final String[] PARTS = {"Feed", "Friends", "Me"};
    private static final Ui.Icon[] PART_ICONS = {Ui.Icon.GRID, Ui.Icon.PEOPLE, Ui.Icon.PERSON_CHECK};

    /**
     * 5.23 (owner: "tabs should be down"): Feed, Friends and Me at the foot, in reach of the thumb. 5.25: drawn as the
     * app's tabs are (owner: "make it similar to the 5 tabs"): a hairline over a row of three equal parts, each an icon
     * over its name; the part shown has the short accent line over its icon and its name in bold. Kept as 2, 1, 0.
     */
    private void paintSwitcher(boolean shown) {
        Context c = getContext();
        switcher.removeAllViews();
        switcher.setVisibility(shown ? VISIBLE : GONE);
        if (!shown) return;
        // 6.28 (critique P2-10: two identical bars read as eight tabs): People's own bar sits on the raised paper and
        // marks its part under the name, so it reads as People's pages, not more of the app's tabs
        switcher.setBackgroundColor(p.raised);
        View rule = new View(c);
        rule.setBackgroundColor(p.line);
        switcher.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
        LinearLayout bar = row();
        bar.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
        switcher.addView(bar, new LinearLayout.LayoutParams(-1, 0, 1f));
        for (int i = 0; i < PARTS.length; i++) {
            final int part = i;
            boolean on = 2 - tab == i;
            LinearLayout k = new LinearLayout(c);
            k.setOrientation(LinearLayout.VERTICAL);
            k.setGravity(Gravity.CENTER_HORIZONTAL);
            k.setPadding(0, Ui.dp(c, 8), 0, 0);
            ImageView ic = new ImageView(c);
            ic.setImageDrawable(Ui.icon(c, PART_ICONS[i], on ? p.mark() : p.muted));
            k.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            TextView t = Ui.text(c, PARTS[i], 12.5f, on ? 700 : 500, on ? p.text : p.muted);
            t.setSingleLine(true);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.topMargin = Ui.dp(c, 3);
            k.addView(t, tl);
            View line = new View(c);
            line.setBackground(Ui.shape(c, on ? p.mark() : 0, 0, 2, false));
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 3));
            ll.topMargin = Ui.dp(c, 6);
            k.addView(line, ll);
            k.setClickable(true);
            k.setSelected(on);
            Ui.pressable(k);
            k.setContentDescription(PARTS[i] + (on ? ", shown" : ""));
            k.setOnClickListener(v -> {
                if (2 - tab == part && guideOpen == null && personOpen == null) {
                    scroll.smoothScrollTo(0, 0);          // the part shown again: back to its top
                    return;
                }
                tab = 2 - part;
                prefs.edit().putInt("people_tab", tab).apply();
                guideOpen = null;
                personOpen = null;
                query = "";
                cityOpen = null;
                body.post(() -> scroll.scrollTo(0, 0));
                render();
            });
            bar.addView(k, new LinearLayout.LayoutParams(0, -1, 1f));
        }
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
    }

    private void applyPadding() {
        int s = Ui.dp(getContext(), 16);
        body.setPadding(s, insetTop + Ui.dp(getContext(), 12), s, insetBottom + Ui.dp(getContext(), TabBar.HEIGHT_DP + 24));
        LayoutParams sl = (LayoutParams) switcher.getLayoutParams();
        sl.bottomMargin = insetBottom;                  // on the app's tab bar
        switcher.setLayoutParams(sl);
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        super.onDetachedFromWindow();
    }

    // ---- the frame: back, title, tabs ----

    private void render() {
        Context c = getContext();
        generation++;
        cardsShown = 0;
        body.removeAllViews();
        body.addView(Ui.pageTitle(c, p, "People"));  // 4.13: a tab's page has its title only
        paintSwitcher(Social.signedIn(c));           // 5.23: Feed, Friends, Me at the foot (owner: "tabs should be down")
        if (!Social.signedIn(c)) {
            emptyState("Share your shots", "Make an account in Settings, Sharing online, to publish guides and add friends.",
                    null, null, null);
            return;
        }
        if (guideOpen != null) {
            renderGuide(guideOpen);
            return;
        }
        if (personOpen != null) {
            renderPerson(personOpen);
            return;
        }
        if (tab == 0) renderMe();
        else if (tab == 1) renderFriends();
        else renderFind();
    }

    private void add(View v, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), topDp);
        body.addView(v, l);
    }

    private void heading(String words) {
        TextView h = Ui.text(getContext(), words, 18, 700, p.text);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        add(h, 28);
    }

    private void loading() { add(Ui.text(getContext(), "Loading…", 14, false, p.muted), 16); }

    /** Says why an answer is old or missing; true when there is something to show. */
    private boolean status(String error, Object json, boolean cached) {
        Context c = getContext();
        if (error != null && json == null) {
            add(Ui.note(c, p, Ui.Icon.WARNING, Social.NEEDS_NETWORK.equals(error) ? "Needs a network." : error), 16);
            return false;
        }
        if (cached) add(Ui.note(c, p, Ui.Icon.CLOCK, "Not updated: needs a network."), 12);
        else if (error != null) add(Ui.note(c, p, Ui.Icon.WARNING, error), 12);
        return json != null;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private TextView key(String label, String description, Runnable go) {
        TextView k = Ui.smallButton(getContext(), p, label);
        k.setSingleLine(true);
        k.setMinHeight(Ui.dp(getContext(), 48));   // 5.7: a finger's target
        k.setContentDescription(description);
        k.setOnClickListener(v -> go.run());
        return k;
    }

    /**
     * 5.21 (owner: "there are no icons"): a key is its icon and its name; the main one (Follow, Accept) filled in the
     * accent, the rest outlined. 44 dp tall, a finger's target with the row's padding.
     */
    private LinearLayout iconKey(Ui.Icon icon, String label, String description, boolean main, Runnable go) {
        return Ui.iconKey(getContext(), p, icon, label, description, main, go);
    }

    /** The icon a key's word goes with. */
    private static Ui.Icon iconFor(String label) {
        switch (label) {
            case "Accept": case "Unblock": return Ui.Icon.CHECK;
            case "Follow": case "Follow back": return Ui.Icon.PERSON_ADD;
            case "Following": case "Friends": return Ui.Icon.PERSON_CHECK;
            case "Ask to be friends": return Ui.Icon.PEOPLE;
            case "Asked": return Ui.Icon.CLOCK;
            case "Block": return Ui.Icon.WARNING;
            default: return Ui.Icon.CLOSE;          // Decline, Unfriend, Unfollow, Cancel
        }
    }

    private static boolean mainKey(String label) {
        return "Accept".equals(label) || "Follow".equals(label) || "Follow back".equals(label);
    }

    /** A heading with its icon before it. */
    private void heading(Ui.Icon icon, String words, View end) {
        Context c = getContext();
        LinearLayout r = row();
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, icon, p.text));
        r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        TextView h = Ui.text(c, words, 18, 700, p.text);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, -2, 1f);
        hl.setMarginStart(Ui.dp(c, 10));
        r.addView(h, hl);
        if (end != null) r.addView(end);
        add(r, 28);
    }

    private LinearLayout.LayoutParams keyParams() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
        l.setMarginStart(Ui.dp(getContext(), 8));
        return l;
    }

    /** What a change answered: the words on the bar, then the tab again from the server. */
    private Social.Answer then(String done) {
        return (error, json, cached) -> {
            if (error != null) host.say(Social.NEEDS_NETWORK.equals(error) ? "Needs a network." : error);
            else if (done != null) host.say(done);
            render();
        };
    }

    // ---- small parts ----

    /**
     * A person's disc (5.7): the first letter, set like a stamp: you in ink on the page (the accent stays for the cover's
     * disc and the main key), everyone else on the raised paper with a hairline.
     */
    /** 5.21: each person's own colour, from their name: muted tones that sit on paper and on the night page alike. */
    private static final int[] TONES = {0xFF5B7290, 0xFF8A6A52, 0xFF4F7F6E, 0xFF84638A, 0xFF9A7440, 0xFF5A6F9E, 0xFF8E5A5A, 0xFF5F7F48};

    /**
     * 5.23 (owner: "I should be able to add an avatar"): the person's own picture in a circle once it comes ({@code
     * version}: when they set it, 0 for none); until then, or with none, their initial on their own tone.
     */
    private View avatar(String name, String handle, long version, int sizeDp) {
        Context c = getContext();
        String n = name == null ? "" : name.trim();
        FrameLayout f = new FrameLayout(c);
        int tone = TONES[Math.floorMod(n.toLowerCase(Locale.ROOT).hashCode(), TONES.length)];
        f.setBackground(Ui.shape(c, tone, 0, sizeDp, false));
        f.setClipToOutline(true);
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        TextView t = Ui.text(c, n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT),
                sizeDp * 0.42f, 700, 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        ImageView pic = new ImageView(c);
        pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(pic, new FrameLayout.LayoutParams(-1, -1));
        Social.avatar(c, handle, version, b -> {
            pic.setImageBitmap(b);
            t.setVisibility(INVISIBLE);
        });
        f.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        f.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return f;
    }

    /** Your avatar: choose a picture (cut to a square from its middle), or take it off. */
    private void avatarMenu(boolean has) {
        Context c = getContext();
        Runnable choose = () -> host.pickPicture(uri -> {
            host.say("Putting up your picture…");
            new Thread(() -> {                                  // read and cut off the main thread
                byte[] jpeg = Social.avatarJpeg(c, uri);
                post(() -> {
                    if (jpeg == null) host.say("That picture could not be used.");
                    else Social.setAvatar(c, jpeg, then("Your picture is on your profile."));
                });
            }).start();
        });
        if (!has) {
            choose.run();
            return;
        }
        PickSheet.open((android.app.Activity) c, p, "Your picture", new String[]{"Choose another picture", "Take it off"}, null, -1,
                i -> {
                    if (i == 0) choose.run();
                    else Social.setAvatar(c, null, then("Your picture is off your profile."));
                });
    }

    /** 5.7: a quarter disc in a box's top corner, the booklet cover's mark (Home, a trip's cover), in the body's colour. */
    static final class CornerDisc extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float share;
        CornerDisc(Context c, int colour, float share) {
            super(c);
            paint.setColor(colour);
            this.share = share;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float r = Math.min(getWidth(), getHeight()) * share;
            cv.drawCircle(getWidth(), 0, r, paint);
        }
    }

    /** 5.7: a picture as wide as its row, 16:9 (the shape a guide's card is drawn in, so it shows whole). */
    static final class Wide extends ImageView {
        Wide(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round(width * 9f / 16f), MeasureSpec.EXACTLY));
        }
    }

    /** A box in the page's own paper: the panel, a hairline, the cover's corner; its content clipped to the corner. */
    private FrameLayout coverBox(float radiusDp) {
        Context c = getContext();
        FrameLayout f = new FrameLayout(c);
        f.setBackground(Ui.shape(c, p.panel, p.line, radiusDp, false));
        f.setClipToOutline(true);
        return f;
    }

    private View rule() {
        View v = new View(getContext());
        v.setBackgroundColor(p.line);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(getContext(), 1))));
        return v;
    }

    /** One figure of Me's numbers: the number large, its name under it. */
    private View figure(int n, String one, String many) {
        Context c = getContext();
        LinearLayout f = new LinearLayout(c);
        f.setOrientation(LinearLayout.VERTICAL);
        f.addView(Ui.figures(c, Ui.text(c, String.valueOf(n), 28, 700, p.text), 500));
        f.addView(Ui.text(c, n == 1 ? one : many, 13, 400, p.muted));
        f.setContentDescription(n + " " + (n == 1 ? one : many));
        return f;
    }

    /**
     * Your gear (5.5, owner: "my camera settings should be in the profile"; 5.21, owner: "my cameras are at the bottom and
     * out of place, there are no icons"): right under the profile, a strip of tiles, each its icon (a phone or a camera),
     * its name and what it reaches in full-frame mm; a tap edits it; the last tile adds one. The same list the AI planner
     * uses, kept in the account.
     */
    private void cameras() {
        Context c = getContext();
        heading(Ui.Icon.CAMERA, "Your gear", null);
        android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(c);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setClipToPadding(false);
        LinearLayout tiles = row();
        tiles.setGravity(Gravity.TOP);
        strip.addView(tiles);
        List<Cameras.Camera> cams = Cameras.load(c);
        for (int i = 0; i < cams.size(); i++) {
            final int idx = i;
            Cameras.Camera cam = cams.get(i);
            double[] rg = cam.range();
            String reach = Math.round(rg[0]) == Math.round(rg[1]) ? Math.round(rg[0]) + " mm"
                    : Math.round(rg[0]) + " to " + Math.round(rg[1]) + " mm";
            LinearLayout t = gearTile(cam.phone ? Ui.Icon.PHONE : Ui.Icon.CAMERA, cam.name, reach, false);
            t.setContentDescription("Edit " + cam.name + ", " + cam.describe());
            t.setOnClickListener(v -> CameraDialog.show(c, p, idx, host::say, this::render));
            tiles.addView(t, gearParams(i));
        }
        LinearLayout add = gearTile(Ui.Icon.PLUS, "Add a camera", cams.isEmpty() ? "The Trip planner plans for it" : "Phone or camera", true);
        add.setContentDescription("Add a camera");
        add.setOnClickListener(v -> CameraDialog.show(c, p, -1, host::say, this::render));
        tiles.addView(add, gearParams(cams.size()));
        add(strip, 12);
    }

    private LinearLayout.LayoutParams gearParams(int i) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(getContext(), 148), Ui.dp(getContext(), 108));
        if (i > 0) l.setMarginStart(Ui.dp(getContext(), 10));
        return l;
    }

    private LinearLayout gearTile(Ui.Icon icon, String name, String words, boolean adding) {
        Context c = getContext();
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 12));
        if (adding) {
            android.graphics.drawable.GradientDrawable g = Ui.shape(c, 0, 0, 16, false);
            g.setStroke(Math.max(1, Ui.dp(c, 1.5f)), p.line, Ui.dp(c, 5), Ui.dp(c, 4));
            t.setBackground(g);
        } else t.setBackground(Ui.shape(c, p.panel, p.line, 16, false));
        FrameLayout disc = new FrameLayout(c);
        disc.setBackground(Ui.shape(c, adding ? 0 : p.raised, adding ? p.line : 0, 18, false));
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, icon, p.text));
        disc.addView(ic, new FrameLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20), Gravity.CENTER));
        t.addView(disc, new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));
        View fill = new View(c);
        t.addView(fill, new LinearLayout.LayoutParams(1, 0, 1f));
        TextView n = Ui.text(c, name, 15, 700, p.text);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n);
        TextView w = Ui.text(c, words, 12, 400, p.muted);
        w.setSingleLine(true);
        w.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(w);
        t.setClickable(true);
        Ui.pressable(t);
        return t;
    }

    private String levelWords(String level) {
        return "friends".equals(level) ? "Friends only" : "link".equals(level) ? "Link only" : "Public";
    }

    private String monthYear(JSONObject g) {
        int m = g.optInt("month"), y = g.optInt("year");
        String[] names = new java.text.DateFormatSymbols().getShortMonths();
        return (m >= 1 && m <= 12 ? names[m - 1] + " " : "") + (y > 0 ? String.valueOf(y) : "");
    }

    private String shotCount(JSONObject g) {
        JSONArray a = g.optJSONArray("shots");
        int n = a == null ? 0 : a.length();
        return plural(n, "shot");
    }

    // ---- Me ----

    /** The parts of a profile filled when their answers come: the banner, the numbers. */
    private static final class Profile {
        LinearLayout card, stats;
        FrameLayout banner;
    }

    /**
     * 5.21 (owner: "revamp the whole social thing"): a profile as a social app has it, the same for you and for anyone:
     * a banner (a drawn sky, the moment of their latest guide once it comes), the person's disc standing over its foot,
     * the keys on the right (yours: Edit profile and Share; theirs: Follow, Ask to be friends, and more), the name,
     * @handle and line, then four numbers in a row (guides, followers, following, likes; a tap on the people opens
     * Friends).
     */
    private Profile profile(String name, String handle, long avatarVersion, String bio, boolean me, View... keys) {
        Context c = getContext();
        Profile pr = new Profile();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(c, p.panel, p.line, 18, false));
        card.setClipToOutline(true);
        FrameLayout banner = new FrameLayout(c);
        banner.setBackground(new FeedMedia.Poster(c, null, ""));
        card.addView(banner, new LinearLayout.LayoutParams(-1, Ui.dp(c, 112)));
        LinearLayout head = row();
        head.setGravity(Gravity.BOTTOM);
        head.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
        head.setClipChildren(false);                           // the disc stands up over the banner's foot
        head.setClipToPadding(false);
        card.setClipChildren(false);
        FrameLayout ring = new FrameLayout(c);                 // the disc stands over the banner's foot, ringed in paper
        ring.setBackground(Ui.shape(c, p.panel, 0, 50, false));
        View av = avatar(name, handle, avatarVersion, 84);
        ring.addView(av, new FrameLayout.LayoutParams(Ui.dp(c, 84), Ui.dp(c, 84), Gravity.CENTER));
        if (me) {                                              // 5.23: your disc takes a picture; a small camera says so
            ring.setClickable(true);
            ring.setContentDescription(avatarVersion > 0 ? "Change your picture" : "Add your picture");
            ring.setOnClickListener(v -> avatarMenu(avatarVersion > 0));
            FrameLayout badge = new FrameLayout(c);
            badge.setBackground(Ui.shape(c, p.text, p.panel, 16, false));
            ImageView cam = new ImageView(c);
            cam.setImageDrawable(Ui.icon(c, Ui.Icon.CAMERA, p.bg));
            badge.addView(cam, new FrameLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16), Gravity.CENTER));
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            ring.addView(badge, new FrameLayout.LayoutParams(Ui.dp(c, 30), Ui.dp(c, 30), Gravity.BOTTOM | Gravity.END));
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(Ui.dp(c, 92), Ui.dp(c, 92));
        rl.topMargin = -Ui.dp(c, 46);
        head.addView(ring, rl);
        View fill = new View(c);
        head.addView(fill, new LinearLayout.LayoutParams(0, 1, 1f));
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == null) continue;
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
            kl.setMarginStart(Ui.dp(c, 8));
            kl.bottomMargin = Ui.dp(c, 2);
            head.addView(keys[i], kl);
        }
        card.addView(head);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(Ui.dp(c, 18), Ui.dp(c, 10), Ui.dp(c, 18), 0);
        TextView nm = Ui.text(c, name, 24, 700, p.text);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT >= 28) nm.setAccessibilityHeading(true);
        words.addView(nm);
        words.addView(Ui.text(c, "@" + handle, 14, 500, p.muted));
        if (bio != null && !bio.isEmpty() || me) {
            boolean none = bio == null || bio.isEmpty();
            TextView line = Ui.text(c, none ? "Add a line about you: what you shoot, where." : bio, 15, 400, none ? p.muted : p.text);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
            ll.topMargin = Ui.dp(c, 10);
            words.addView(line, ll);
        }
        card.addView(words);
        LinearLayout stats = row();
        stats.setPadding(Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 16));
        card.addView(stats);
        pr.card = card;
        pr.stats = stats;
        pr.banner = banner;
        return pr;
    }

    /** The four numbers of a profile; a tap on followers or following opens Friends (your own only). */
    private void stats(Profile pr, JSONObject st, boolean me) {
        Context c = getContext();
        pr.stats.removeAllViews();
        String[][] f = {{"guides", "guide", "guides"}, {"followers", "follower", "followers"},
                {"following", "following", "following"}, {"likes", "like", "likes"}};
        for (String[] k : f) {
            int n = st.optInt(k[0]);
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
            TextView num = Ui.figures(c, Ui.text(c, String.valueOf(n), 20, 700, p.text), 600);
            TextView lab = Ui.text(c, n == 1 ? k[1] : k[2], 12, 400, p.muted);
            num.setGravity(Gravity.CENTER);
            lab.setGravity(Gravity.CENTER);
            cell.addView(num, new LinearLayout.LayoutParams(-1, -2));
            cell.addView(lab, new LinearLayout.LayoutParams(-1, -2));
            cell.setContentDescription(n + " " + (n == 1 ? k[1] : k[2]));
            if (me && (k[0].equals("followers") || k[0].equals("following"))) {
                cell.setClickable(true);
                Ui.pressable(cell);
                cell.setOnClickListener(v -> {
                    tab = 1;
                    prefs.edit().putInt("people_tab", tab).apply();
                    render();
                });
            }
            pr.stats.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    /** Once a person's guides come, the banner shows the moment of the latest, drawn, in its own light. */
    private void bannerFrom(Profile pr, JSONArray guides) {
        if (guides == null || guides.length() == 0) return;
        JSONObject g = guides.optJSONObject(0);
        List<Trip.Line> shots = FeedMedia.shots(g);
        if (shots.isEmpty()) return;
        pr.banner.setBackground(new FeedMedia.Poster(getContext(), shots.get(0), g.optString("city")));
    }

    /**
     * A profile's guides as a grid, two to a row (5.21): each the guide's picture square, its moment on it, its title and
     * its likes under it; a tap opens it.
     */
    private void grid(JSONArray list, boolean mine) {
        Context c = getContext();
        LinearLayout pair = null;
        for (int i = 0; i < list.length(); i++) {
            JSONObject g = list.optJSONObject(i);
            if (i % 2 == 0) {
                pair = row();
                pair.setGravity(Gravity.TOP);
                add(pair, i == 0 ? 12 : 14);
                rise(pair, cardsShown++);
            }
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            FrameLayout clip = new FrameLayout(c);
            clip.setBackground(Ui.shape(c, p.raised, 0, 14, false));
            clip.setClipToOutline(true);
            clip.addView(guideCover(g, true), new FrameLayout.LayoutParams(-1, -2));
            cell.addView(clip, new LinearLayout.LayoutParams(-1, -2));
            TextView t = Ui.text(c, g.optString("title"), 14, 700, p.text);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.dp(c, 8);
            cell.addView(t, tl);
            LinearLayout meta = row();
            ImageView heart = new ImageView(c);
            heart.setImageDrawable(Ui.icon(c, Ui.Icon.HEART, g.optBoolean("liked") ? p.accent : p.muted));
            meta.addView(heart, new LinearLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14)));
            TextView m = Ui.text(c, g.optInt("likes") + (mine ? " · " + levelWords(g.optString("level")) : ""), 12, 400, p.muted);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
            ml.setMarginStart(Ui.dp(c, 4));
            meta.addView(m, ml);
            cell.addView(meta);
            cell.setClickable(true);
            Ui.pressable(cell);
            cell.setContentDescription("Open the guide " + g.optString("title"));
            cell.setOnClickListener(v -> {
                guideOpen = g;
                guideList = false;
                body.post(() -> scroll.scrollTo(0, 0));
                render();
            });
            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % 2 == 1) half.setMarginStart(Ui.dp(c, 12));
            pair.addView(cell, half);
        }
        if (list.length() % 2 == 1 && pair != null) {
            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1f);
            half.setMarginStart(Ui.dp(c, 12));
            pair.addView(new View(c), half);
        }
    }

    private void renderMe() {
        Context c = getContext();
        loading();
        final int gen = generation;
        Social.me(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONObject me = (JSONObject) json;
            String handle = me.optString("handle");
            LinearLayout edit = iconKey(Ui.Icon.EDIT, "Edit profile", "Edit your profile", false, () -> editProfile(me));
            LinearLayout share = iconKey(Ui.Icon.SHARE, "", "Share your profile", false, () -> {
                try {
                    c.startActivity(Ui.chooser(c, new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, me.optString("name") + " on SunWhere: " + Social.base(c) + "/u/" + handle),
                            "Share your profile").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (android.content.ActivityNotFoundException e) {
                    host.say("No app on this phone can share text.");
                }
            });
            Profile pr = profile(me.optString("name"), handle, me.optLong("avatar"), me.optString("bio"), true, edit, share);
            add(pr.card, 16);
            rise(pr.card, cardsShown++);
            final int gen2 = generation;
            Social.profile(c, handle, (e2, j2, c2) -> {
                if (gen2 != generation || j2 == null) return;
                JSONObject st = ((JSONObject) j2).optJSONObject("stats");
                if (st != null) stats(pr, st, true);
            });
            cameras();
            final int gen3 = generation;
            Social.myGuides(c, (e3, j3, c3) -> {
                if (gen3 != generation) return;
                if (j3 instanceof JSONArray) {
                    JSONArray list = (JSONArray) j3;
                    bannerFrom(pr, list);
                    heading(Ui.Icon.GRID, "Your guides" + (list.length() > 0 ? " · " + list.length() : ""), null);
                    if (list.length() == 0) add(Ui.note(c, p, Ui.Icon.GLOBE, "Open a shot or a trip, then Share, Publish online."), 8);
                    else grid(list, true);
                }
            });
        });
    }

    private static String plural(int n, String one) { return n + " " + (n == 1 ? one : one + "s"); }

    private void editProfile(JSONObject me) {
        Context c = getContext();
        LinearLayout w = new LinearLayout(c);
        w.setOrientation(LinearLayout.VERTICAL);
        w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
        EditText handle = field(c, "Handle, like sara_k", me.optString("handle"));
        EditText name = field(c, "Name", me.optString("name"));
        EditText bio = field(c, "A line about you (160 characters)", me.optString("bio"));
        bio.setSingleLine(false);
        w.addView(handle);
        w.addView(name);
        w.addView(bio);
        new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Your profile")
                .setMessage("A handle is 3 to 20 lowercase letters, digits or underscores. It can change once in 30 days.")
                .setView(w)
                .setPositiveButton("Save", (d, i) -> {
                    String h = handle.getText().toString().trim().toLowerCase(Locale.ROOT);
                    Social.saveProfile(c, h.equals(me.optString("handle")) ? null : h, name.getText().toString().trim(),
                            bio.getText().toString().trim(), then("Profile saved."));
                })
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Picture", (d, i) -> avatarMenu(me.optLong("avatar") > 0))
                .show();
    }

    private EditText field(Context c, String hint, String value) {
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setHint(hint);
        f.setText(value);
        return f;
    }

    // ---- Friends ----

    private void renderFriends() {
        Context c = getContext();
        if (searchBox()) return;
        loading();
        final int gen = generation;
        Social.network(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONObject n = (JSONObject) json;
            boolean lonely = size(n, "friends") + size(n, "following") + size(n, "followers") + size(n, "requests_in") + size(n, "requests_out") == 0;
            if (lonely) {
                emptyState("No one here yet", "Search a handle above. Follow people for their public guides; friends see "
                        + "each other's friends-only ones too.", null, null, null);
                return;
            }
            JSONArray asked = n.optJSONArray("requests_in");
            if (asked != null && asked.length() > 0) requests(asked);
            Relations rel = new Relations(n);
            people("Friends", n.optJSONArray("friends"), "No friends yet. Search a handle above.", h -> {
                person(h, "Unfriend", "Unfriend @" + h.optString("handle"), () -> Social.unfriend(c, h.optString("handle"), then(null)), null, null, null);
            });
            people("Asked, waiting", n.optJSONArray("requests_out"), null, h -> {
                person(h, "Cancel", "Cancel the request to @" + h.optString("handle"), () -> Social.unfriend(c, h.optString("handle"), then(null)), null, null, null);
            });
            people("Following", n.optJSONArray("following"), "You follow nobody yet.", h -> {
                person(h, "Unfollow", "Unfollow @" + h.optString("handle"), () -> Social.unfollow(c, h.optString("handle"), then(null)), null, null, null);
            });
            // 5.21: a follower you do not follow yet is offered Follow back; Block is on their page (More)
            people("Followers", n.optJSONArray("followers"), "Nobody follows you yet.", h -> {
                String fh = h.optString("handle");
                if (rel.following.contains(fh)) person(h, "Following", "You follow @" + fh + ". Tap to unfollow",
                        () -> Social.unfollow(c, fh, then("You no longer follow @" + fh + ".")), null, null, null);
                else person(h, "Follow back", "Follow @" + fh + " back", () -> Social.follow(c, fh, then("Following @" + fh + ".")),
                        null, null, null);
            });
            people("Blocked", n.optJSONArray("blocked"), null, h -> {
                person(h, "Unblock", "Unblock @" + h.optString("handle"), () -> Social.unblock(c, h.optString("handle"), then(null)), null, null, null);
            });
        });
    }

    /**
     * 5.7: the requests waiting for you stand apart, in a panel at the top, each with Accept (the accent: the one answer
     * a request waits for) and Decline.
     */
    private void requests(JSONArray list) {
        Context c = getContext();
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.shape(c, p.panel, p.line, 16, false));
        panel.setPadding(Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 6));
        TextView h = Ui.text(c, list.length() == 1 ? "1 person asks to be friends" : list.length() + " people ask to be friends",
                15, 700, p.text);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        panel.addView(h);
        for (int i = 0; i < list.length(); i++) {
            JSONObject who = list.optJSONObject(i);
            String handle = who.optString("handle");
            panel.addView(personRow(who, "Accept", "Accept @" + handle,
                    () -> Social.befriend(c, handle, then("You are friends with @" + handle + ".")),
                    "Decline", "Decline @" + handle, () -> Social.unfriend(c, handle, then(null))));
        }
        add(panel, 18);
    }

    /** 5.7: an empty page says what goes here, with a drawing of the store's three points (you, them, the sun), and one key. */
    private void emptyState(String title, String words, String keyName, String keyDescription, Runnable go) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(c, 24), Ui.dp(c, 32), Ui.dp(c, 24), Ui.dp(c, 8));
        box.addView(new ThreePoints(c, p), new LinearLayout.LayoutParams(Ui.dp(c, 168), Ui.dp(c, 72)));
        TextView t = Ui.text(c, title, 20, 700, p.text);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.dp(c, 20);
        box.addView(t, tl);
        TextView w = Ui.text(c, words, 14, 400, p.muted);
        w.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        wl.topMargin = Ui.dp(c, 8);
        box.addView(w, wl);
        if (keyName != null) {
            TextView k = Ui.button(c, p, keyName, true);
            k.setContentDescription(keyDescription);
            k.setOnClickListener(v -> go.run());
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
            kl.topMargin = Ui.dp(c, 20);
            box.addView(k, kl);
        }
        add(box, 8);
    }

    /** The store icon's idea drawn plain: two people and the sun (or moon) on one line, the last in the body's colour. */
    static final class ThreePoints extends View {
        private final Ui.Palette p;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        ThreePoints(Context c, Ui.Palette p) {
            super(c);
            this.p = p;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight(), r = h * 0.16f;
            float x0 = r * 1.6f, y0 = h - r * 1.6f, x2 = w - h * 0.34f, y2 = h * 0.34f;
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2, Ui.dp(getContext(), 2)));
            paint.setColor(p.line);
            cv.drawLine(x0, y0, x2, y2, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(p.text);
            cv.drawCircle(x0, y0, r, paint);
            paint.setColor(p.muted);
            cv.drawCircle((x0 + x2) / 2f, (y0 + y2) / 2f, r, paint);
            paint.setColor(p.moon() ? p.violet : p.amber);
            cv.drawCircle(x2, y2, h * 0.3f, paint);
        }
    }

    private static int size(JSONObject n, String key) {
        JSONArray a = n.optJSONArray(key);
        return a == null ? 0 : a.length();
    }

    private interface PerRow { void each(JSONObject person); }

    private void people(String title, JSONArray list, String empty, PerRow each) {
        int n = list == null ? 0 : list.length();
        if (n == 0 && empty == null) return;
        Ui.Icon ic = title.startsWith("Friends") ? Ui.Icon.PEOPLE : title.startsWith("Following") ? Ui.Icon.PERSON_CHECK
                : title.startsWith("Followers") ? Ui.Icon.PERSON_ADD : title.startsWith("Blocked") ? Ui.Icon.WARNING : Ui.Icon.CLOCK;
        heading(ic, title + (n > 0 ? " · " + n : ""), null);
        if (n == 0) {
            add(Ui.text(getContext(), empty, 14, false, p.muted), 6);
            return;
        }
        for (int i = 0; i < n; i++) each.each(list.optJSONObject(i));
    }

    /** One person: their disc, name and @handle, and up to two keys (the first one the main one when it asks to accept). */
    private void person(JSONObject who, String k1, String d1, Runnable r1, String k2, String d2, Runnable r2) {
        add(personRow(who, k1, d1, r1, k2, d2, r2), 0);
        add(rule(), 0);
    }

    private LinearLayout personRow(JSONObject who, String k1, String d1, Runnable r1, String k2, String d2, Runnable r2) {
        Context c = getContext();
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 64));
        r.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10));
        r.addView(avatar(who.optString("name"), who.optString("handle"), who.optLong("avatar"), 44));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.text(c, who.optString("name"), 16, 600, p.text);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(nm);
        words.addView(Ui.text(c, "@" + who.optString("handle"), 13, false, p.muted));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        String h = who.optString("handle");
        if (!h.isEmpty()) {                   // 5.10 (Ali): a person opens their page; you open Me
            View opener = r.getChildAt(0);
            for (View v : new View[]{opener, words}) {
                v.setClickable(true);
                v.setOnClickListener(x -> openPerson(who));
            }
            words.setContentDescription("Open @" + h + "'s page");
            Ui.pressable(words);
        }
        // 5.21: icon keys; a second key that is not the main answer shows its icon alone, so a row never runs out of room
        if (k1 != null) r.addView(iconKey(iconFor(k1), k1, d1, mainKey(k1), r1), keyParams());
        if (k2 != null) r.addView(iconKey(iconFor(k2), k1 != null && !mainKey(k2) ? "" : k2, d2, mainKey(k2), r2), keyParams());
        return r;
    }

    /** Where you stand with people (5.10): from your network, the keys a row or a person's page offers. */
    private final class Relations {
        final java.util.Set<String> following = new java.util.HashSet<>(), friends = new java.util.HashSet<>(),
                askedOut = new java.util.HashSet<>(), askedIn = new java.util.HashSet<>();
        Relations(JSONObject n) {
            if (n == null) return;
            fill(n, "following", following);
            fill(n, "friends", friends);
            fill(n, "requests_out", askedOut);
            fill(n, "requests_in", askedIn);
        }
        Relations(JSONObject rel, String handle) {
            if (rel == null) return;
            if (rel.optBoolean("following")) following.add(handle);
            if (rel.optBoolean("friend")) friends.add(handle);
            if (rel.optBoolean("pending_out")) askedOut.add(handle);
            if (rel.optBoolean("pending_in")) askedIn.add(handle);
        }
        private void fill(JSONObject n, String key, java.util.Set<String> into) {
            JSONArray a = n.optJSONArray(key);
            for (int i = 0; a != null && i < a.length(); i++) into.add(a.optJSONObject(i).optString("handle"));
        }
        String[] followKey(String h) {
            return following.contains(h) ? new String[]{"Following", "You follow @" + h + ". Tap to unfollow"}
                    : new String[]{"Follow", "Follow @" + h};
        }
        Runnable followAction(Context c, String h) {
            return following.contains(h) ? () -> Social.unfollow(c, h, then("You no longer follow @" + h + "."))
                    : () -> Social.follow(c, h, then("Following @" + h + "."));
        }
        String[] friendKey(String h) {
            if (friends.contains(h)) return new String[]{"Friends", "You are friends with @" + h + ". Tap to unfriend"};
            if (askedOut.contains(h)) return new String[]{"Asked", "You asked @" + h + " to be friends. Tap to cancel"};
            if (askedIn.contains(h)) return new String[]{"Accept", "Accept @" + h + " as a friend"};
            return new String[]{"Ask to be friends", "Ask @" + h + " to be friends"};
        }
        Runnable friendAction(Context c, String h) {
            if (friends.contains(h)) return () -> confirm("Unfriend @" + h + "?", "Unfriend",
                    () -> Social.unfriend(c, h, then("You are no longer friends with @" + h + ".")));
            if (askedOut.contains(h)) return () -> Social.unfriend(c, h, then("Request to @" + h + " cancelled."));
            if (askedIn.contains(h)) return () -> Social.befriend(c, h, then("You are friends with @" + h + "."));
            return () -> Social.befriend(c, h, then("Asked @" + h + " to be friends: they see it in Friends."));
        }
    }

    private void confirm(String question, String yes, Runnable go) {
        new android.app.AlertDialog.Builder(getContext()).setMessage(question)
                .setPositiveButton(yes, (d, w) -> go.run()).setNegativeButton("Cancel", null).show();
    }

    private void openPerson(JSONObject who) {
        if (who.optString("handle").equals(Social.handle(getContext()))) {     // yourself: Me
            tab = 0;
            prefs.edit().putInt("people_tab", tab).apply();
            personOpen = null;
        } else personOpen = who;
        body.post(() -> scroll.scrollTo(0, 0));
        render();
    }

    /**
     * A person's page (5.10, Ali: "I can't open anyone's profile"): Back, their cover (disc, name, @handle, line, figures),
     * where you stand with them as two keys, then their guides (public, and friends-only once friends), and Block.
     */
    private void renderPerson(JSONObject who) {
        Context c = getContext();
        String handle = who.optString("handle");
        LinearLayout up = row();
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back").small();
        back.setOnClickListener(v -> back());
        up.addView(back);
        TextView t = Ui.text(c, "@" + handle, 17, 600, p.text);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(c, 4));
        up.addView(t, tl);
        add(up, 10);
        loading();
        final int gen = generation;
        Social.profile(c, handle, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONObject pr = (JSONObject) json;
            String name = pr.optString("name", who.optString("name"));
            Relations rel = new Relations(pr.optJSONObject("relation"), handle);
            String[] f = rel.followKey(handle), fr = rel.friendKey(handle);
            boolean following = rel.following.contains(handle);
            // 5.21: Follow is the main key until you follow; then the friend key, when it asks to be accepted
            LinearLayout k1 = iconKey(following ? Ui.Icon.PERSON_CHECK : Ui.Icon.PERSON_ADD, f[0], f[1], !following,
                    rel.followAction(c, handle));
            LinearLayout k2 = iconKey(iconFor(fr[0]), "Ask to be friends".equals(fr[0]) ? "" : fr[0], fr[1],
                    "Accept".equals(fr[0]), rel.friendAction(c, handle));
            LinearLayout more = iconKey(Ui.Icon.MORE, "", "More: block @" + handle, false, () -> confirm("Block @" + handle
                    + "? You stop following each other and are no longer friends.", "Block", () -> Social.block(c, handle, (er, js, ca) -> {
                if (er != null) host.say(Social.NEEDS_NETWORK.equals(er) ? "Needs a network." : er);
                else {
                    host.say("Blocked @" + handle + ".");
                    personOpen = null;
                }
                render();
            })));
            Profile view = profile(name, handle, pr.optLong("avatar"), pr.optString("bio"), false, k1, k2, more);
            add(view.card, 8);
            rise(view.card, cardsShown++);
            JSONObject st = pr.optJSONObject("stats");
            if (st != null) stats(view, st, false);
            final int gen2 = generation;
            Social.personGuides(c, handle, (e2, j2, c2) -> {
                if (gen2 != generation) return;
                if (j2 instanceof JSONArray) {
                    JSONArray list = (JSONArray) j2;
                    bannerFrom(view, list);
                    heading(Ui.Icon.GRID, "Guides" + (list.length() > 0 ? " · " + list.length() : ""), null);
                    if (list.length() == 0) add(Ui.note(c, p, Ui.Icon.GLOBE, rel.friends.contains(handle) ? "No guides yet."
                            : "No public guides yet. Friends also see friends-only ones."), 8);
                    else grid(list, false);
                } else if (e2 != null) status(e2, null, false);
            });
        });
    }

    // ---- Find ----

    /**
     * The search for people by handle (5.23: on Feed and Friends both, owner: "find friends should also be in friends
     * tab"); with words searched, their answer instead of the page. True when the answer shows.
     */
    private boolean searchBox() {
        Context c = getContext();
        LinearLayout search = row();
        search.setBackground(Ui.shape(c, p.panel, p.line, p.keyRadius() > 20 ? 24 : 12, false));
        search.setPadding(Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
        android.widget.ImageView lens = new android.widget.ImageView(c);
        lens.setImageDrawable(Ui.icon(c, Ui.Icon.SEARCH, p.muted));
        search.addView(lens, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setBackground(null);
        f.setHint("Search people by handle");
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(0, 0, 0, 0);
        f.setTextSize(16);
        f.setText(query);
        f.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        Runnable go = () -> {
            query = f.getText().toString().trim();
            render();
        };
        f.setOnEditorActionListener((v, action, ev) -> {
            go.run();
            return true;
        });
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1f);
        fl.setMarginStart(Ui.dp(c, 8));
        search.addView(f, fl);
        if (!query.isEmpty()) {
            Ui.IconButton clear = new Ui.IconButton(c, p, Ui.Icon.CLOSE, "Clear the search").small();
            clear.setOnClickListener(v -> {
                query = "";
                render();
            });
            search.addView(clear);
        } else {
            TextView sk = key("Search", "Search people", go);
            sk.setMinHeight(Ui.dp(c, 40));
            search.addView(sk, keyParams());
        }
        add(search, 14);
        if (query.isEmpty()) return false;
        {
            heading("People matching “" + query + "”");
            loading();
            final int gen = generation;
            Social.search(c, query, (error, json, cached) -> {
                if (gen != generation) return;
                body.removeViewAt(body.getChildCount() - 1);
                if (!status(error, json, cached)) return;
                JSONArray list = (JSONArray) json;
                if (list.length() == 0) {
                    add(Ui.text(c, "Nobody with that handle.", 14, false, p.muted), 6);
                    return;
                }
                // 5.10 (Ali): each row says where you stand with them (Following, Asked, Friends), from your network
                Social.network(c, (e2, j2, c2) -> {
                    if (gen != generation) return;
                    Relations rel = new Relations(j2 instanceof JSONObject ? (JSONObject) j2 : null);
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject h = list.optJSONObject(i);
                        String handle = h.optString("handle");
                        String[] fk = rel.followKey(handle), fr = rel.friendKey(handle);
                        person(h, fk[0], fk[1], rel.followAction(c, handle), fr[0], fr[1], rel.friendAction(c, handle));
                    }
                });
            });
        }
        return true;
    }

    private void renderFind() {
        Context c = getContext();
        if (searchBox()) return;
        if (cityOpen != null) {
            LinearLayout up = row();
            Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back to all cities").small();
            back.setOnClickListener(v -> {
                cityOpen = null;
                render();
            });
            up.addView(back);
            TextView cn = Ui.text(c, cityName, 22, 700, p.text);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            cl.setMarginStart(Ui.dp(c, 4));
            up.addView(cn, cl);
            add(up, 14);
            guides(Social::cityGuides, cityOpen, "No public guides here yet.");
            return;
        }
        heading(Ui.Icon.PEOPLE, "From people you follow", null);
        final int gen = generation;
        loading();
        Social.feed(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONArray feed = (JSONArray) json;
            if (feed.length() == 0) add(Ui.note(c, p, Ui.Icon.PEOPLE, "Follow people to see their guides here. Search by handle above."), 8);
            else showGuides(feed, "");
            cities();
        });
    }

    private interface GuideSource { void get(Context c, String key, Social.Answer cb); }

    private void guides(GuideSource src, String key, String empty) {
        final int gen = generation;
        loading();
        src.get(getContext(), key, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            showGuides((JSONArray) json, empty);
        });
    }

    private void showGuides(JSONArray list, String empty) {
        if (list.length() == 0) add(Ui.text(getContext(), empty, 14, false, p.muted), 6);
        for (int i = 0; i < list.length(); i++) guide(list.optJSONObject(i), false);
    }

    /**
     * The cities (5.21): a strip of posters, each the city drawn at golden hour with its own skyline when its cover was
     * drawn, its name large and how many guides; a tap opens its guides.
     */
    private void cities() {
        Context c = getContext();
        heading(Ui.Icon.GLOBE, "Cities", null);
        final int gen = generation;
        loading();
        Social.cities(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONArray list = (JSONArray) json;
            if (list.length() == 0) {
                add(Ui.note(c, p, Ui.Icon.GLOBE, "No public guides yet. Be the first: publish a shot."), 8);
                return;
            }
            android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(c);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout tiles = row();
            strip.addView(tiles);
            for (int i = 0; i < list.length(); i++) {
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, 172), Ui.dp(c, 124));
                if (i > 0) l.setMarginStart(Ui.dp(c, 10));
                tiles.addView(cityCover(list.optJSONObject(i)), l);
            }
            add(strip, 12);
            rise(strip, cardsShown++);
        });
    }

    private View cityCover(JSONObject ct) {
        Context c = getContext();
        FrameLayout f = new FrameLayout(c);
        String name = ct.optString("name");
        Trip.Line dusk = null;                                   // the city at golden hour: the sun just over its skyline
        f.setBackground(new FeedMedia.Poster(c, dusk, name));
        f.setClipToOutline(true);
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(c, 16));
            }
        });
        View shade = new View(c);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xA6000000, 0x00000000}));
        f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        f.setClickable(true);
        Ui.pressable(f);
        f.setContentDescription("Guides in " + name + ", " + plural(ct.optInt("guides"), "guide"));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 10));
        TextView n = Ui.text(c, name, 18, 700, 0xFFFFFFFF);
        n.setShadowLayer(Ui.dp(c, 4), 0, Ui.dp(c, 1), 0x99000000);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(n);
        TextView g = Ui.text(c, plural(ct.optInt("guides"), "guide"), 12, 600, 0xE6FFFFFF);
        g.setShadowLayer(Ui.dp(c, 3), 0, Ui.dp(c, 1), 0x99000000);
        words.addView(g);
        f.addView(words, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        f.setOnClickListener(v -> {
            cityOpen = ct.optString("slug");
            cityName = name;
            render();
        });
        return f;
    }

    /** The like key: a heart and the count; lit when you liked it. Updates itself on the answer. */
    private LinearLayout likeKey(JSONObject g) {
        Context c = getContext();
        LinearLayout k = row();
        k.setMinimumHeight(Ui.dp(c, 48));
        k.setMinimumWidth(Ui.dp(c, 48));
        k.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 4), 0);
        boolean mine = g.optString("authorHandle").equals(Social.handle(c));
        if (!mine) {                       // 5.10: your own guide's likes are a count, not a key that refuses
            k.setClickable(true);
            Ui.pressable(k);
        }
        ImageView heart = new ImageView(c);
        TextView count = Ui.text(c, "", 13, 600, p.text);
        k.addView(heart, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginStart(Ui.dp(c, 6));
        k.addView(count, cl);
        Runnable paint = () -> {
            boolean on = g.optBoolean("liked");
            heart.setImageDrawable(Ui.icon(c, Ui.Icon.HEART, on ? p.accent : p.muted));
            count.setText(String.valueOf(g.optInt("likes")));
            count.setTextColor(on ? p.text : p.muted);
            k.setContentDescription(mine ? plural(g.optInt("likes"), "like")
                    : (on ? "Unlike" : "Like") + " the guide " + g.optString("title") + ", " + plural(g.optInt("likes"), "like"));
        };
        paint.run();
        if (mine) return k;
        k.setOnClickListener(v -> {
            boolean wasLiked = g.optBoolean("liked");
            Social.Answer done = (error, json, cached) -> {
                if (error != null) host.say(Social.NEEDS_NETWORK.equals(error) ? "Needs a network." : error);
                else if (json instanceof JSONObject) {
                    try {
                        g.put("likes", ((JSONObject) json).optInt("likes"));
                        g.put("liked", ((JSONObject) json).optBoolean("liked"));
                    } catch (org.json.JSONException ignored) {
                    }
                    paint.run();
                }
            };
            if (wasLiked) Social.unlike(c, g.optString("id"), 0, done);
            else Social.like(c, g.optString("id"), 0, done);
        });
        return k;
    }

    /** Is a guide's first shot a moon one? (Its placeholder's disc.) */
    private static boolean guideMoon(JSONObject g) {
        JSONArray a = g.optJSONArray("shots");
        if (a == null || a.length() == 0) return false;
        Trip.Line l = ShotLink.decode(a.optJSONObject(0).optString("code"));
        return l != null && l.moon;
    }

    /** The paper with the body's quarter disc in its corner: a guide whose picture has not come. */
    static final class PlaceholderCover extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int paper, disc, rule, ink;
        private final String city;
        private final android.text.TextPaint words = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        PlaceholderCover(Context c, Ui.Palette p, boolean moon, String city) {
            paper = p.raised;
            disc = moon ? p.violet : p.amber;
            rule = p.line;
            ink = p.text;
            this.city = city == null ? "" : city;
            words.setTypeface(Ui.font(c, 700));
        }
        @Override public void draw(android.graphics.Canvas cv) {
            android.graphics.Rect b = getBounds();
            paint.setColor(paper);
            cv.drawRect(b, paint);
            paint.setColor(disc);
            cv.drawCircle(b.right, b.top, b.height() * 0.38f, paint);
            // the city on a ruled line, as a booklet's cover
            float m = b.width() * 0.06f, y = b.top + b.height() * 0.80f;
            paint.setColor(rule);
            cv.drawRect(b.left + m, y, b.right - m, y + Math.max(2, b.height() / 120f), paint);
            if (!city.isEmpty()) {
                words.setColor(ink);
                words.setTextSize(b.height() * 0.15f);
                String t = android.text.TextUtils.ellipsize(city, words, b.width() - 2 * m, android.text.TextUtils.TruncateAt.END).toString();
                cv.drawText(t, b.left + m, y - b.height() * 0.06f, words);
            }
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /**
     * One guide in a list, as a feed's card (5.16, owner: "revamp the whole page, like a social app, feed like cards"): who
     * made it and where, at the top; the picture the phone draws from its shots ({@link FeedMedia}: the landmarks' photos,
     * the moment written on them); then the like key, the title and its words. Each thing said once; the server's old card
     * is not used. A tap opens it here (5.4); a tap on its author opens their page (5.10).
     */
    private void guide(JSONObject g, boolean mine) {
        Context c = getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(c, p.panel, p.line, 18, false));
        card.setClipToOutline(true);
        card.setClickable(true);
        Ui.pressable(card);
        card.setContentDescription("Open the guide " + g.optString("title"));
        card.setOnClickListener(v -> {
            guideOpen = g;
            guideList = false;
            body.post(() -> scroll.scrollTo(0, 0));
            render();
        });
        card.addView(byline(g, mine, 36));
        card.addView(inset(guideCover(g, false)));
        card.addView(caption(g, mine, false));
        add(card, 16);
        rise(card, cardsShown++);
    }

    private int cardsShown;              // cards risen in since the last render, for the stagger

    /**
     * 5.20 (owner: "there is no animation when I open a guide"): a card or a block of an open guide rises into place,
     * faded up and lifted 20 dp, 380 ms, exponential ease-out, each 50 ms after the one before (the first five; the rest
     * at once, as they are below the screen). Nothing with animations off.
     */
    private void rise(View v, int index) {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled() || index > 5) return;
        v.setAlpha(0f);
        v.setTranslationY(Ui.dp(getContext(), 20));
        v.animate().alpha(1f).translationY(0).setStartDelay(60L + index * 50L).setDuration(380)
                .setInterpolator(new android.view.animation.PathInterpolator(0.16f, 1f, 0.3f, 1f)).start();
    }

    /** Whether a guide's words only say its title, or the side of the subject the body is on, again. */
    private static boolean says(String summary, String title) {
        if (summary.isEmpty()) return true;
        String s = summary.toLowerCase(java.util.Locale.ROOT), t = title.toLowerCase(java.util.Locale.ROOT).trim();
        if (!t.isEmpty() && s.contains(t)) return s.length() < t.length() + 40;
        return s.matches("^(sun|moon) (behind|in front of) (the )?subject\\.?$")
                || s.matches("^\\d+ shots?,? .*") && s.length() < 40;
    }

    /** The card's head: the author's stamp, their name, "@handle · City"; yours says who sees it on the right. */
    private LinearLayout byline(JSONObject g, boolean mine, int stamp) {
        Context c = getContext();
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        String handle = g.optString("authorHandle");
        boolean me = mine || (!handle.isEmpty() && handle.equals(Social.handle(c)));
        head.addView(avatar(g.optString("author"), handle, g.optLong("authorAvatar"), stamp));
        LinearLayout who = new LinearLayout(c);
        who.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(c, me ? "You" : g.optString("author"), 15, 700, p.text);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        who.addView(name);
        String where = (handle.isEmpty() || me ? "" : "@" + handle) ;
        String city = g.optString("city");
        if (!city.isEmpty()) where = where.isEmpty() ? city : where + " · " + city;
        if (!where.isEmpty()) {
            TextView w = Ui.text(c, where, 13, 400, p.muted);
            w.setSingleLine(true);
            w.setEllipsize(android.text.TextUtils.TruncateAt.END);
            who.addView(w);
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 10));
        head.addView(who, wl);
        if (me) head.addView(Ui.text(c, levelWords(g.optString("level")), 13, 600, p.muted));
        else if (!handle.isEmpty()) {
            head.setClickable(true);
            Ui.pressable(head);
            head.setContentDescription("Open " + g.optString("author") + "'s page");
            head.setOnClickListener(v -> {
                try {
                    openPerson(new JSONObject().put("handle", handle).put("name", g.optString("author")));
                } catch (org.json.JSONException ignored) {
                }
            });
        }
        return head;
    }

    /** Under the picture: the like key, then the title and the guide's own words (two lines in a list). */
    private LinearLayout caption(JSONObject g, boolean mine, boolean whole) {
        Context c = getContext();
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 16), Ui.dp(c, 16));
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(likeKey(g));
        View fill = new View(c);
        actions.addView(fill, new LinearLayout.LayoutParams(0, 1, 1f));
        String month = monthYear(g);
        if (!month.isEmpty()) actions.addView(Ui.text(c, month, 13, 400, p.muted));
        col.addView(actions);
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(Ui.dp(c, 8), 0, 0, 0);
        // 5.23: the title is on the drawn cover; said here only to TalkBack
        col.setContentDescription(g.optString("title"));
        String summary = g.optString("summary").trim();
        if (says(summary, g.optString("title"))) summary = "";     // 5.20: "Moon behind subject of <title>." says nothing new
        if (!summary.isEmpty()) {
            TextView sm = Ui.text(c, summary, 14, 400, whole ? p.text : p.muted);
            if (!whole) {
                sm.setMaxLines(2);
                sm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
            sl.topMargin = Ui.dp(c, 2);
            text.addView(sm, sl);
        }
        col.addView(text);
        return col;
    }

    private void renderGuide(JSONObject g) {
        Context c = getContext();
        LinearLayout top = row();
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back to the list").small();
        back.setOnClickListener(v -> back());
        top.addView(back);
        add(top, 10);
        // 5.16: the guide open is its feed card made whole: who and where, the cover, the like key and its words.
        // 5.23 (owner: "the cover is the drawn one"): the booklet cover a trip has, never a mosaic of photos
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(c, p.panel, p.line, 18, false));
        card.setClipToOutline(true);
        boolean mine = g.optString("authorHandle").equals(Social.handle(c));
        card.addView(byline(g, mine, 40));
        card.addView(inset(guideCover(g, false)));
        card.addView(caption(g, mine, true));
        add(card, 8);
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            card.setAlpha(0f);
            card.setScaleX(0.94f);
            card.setScaleY(0.94f);
            card.setTranslationY(Ui.dp(c, 28));
            card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0).setDuration(460)
                    .setInterpolator(new android.view.animation.PathInterpolator(0.16f, 1f, 0.3f, 1f)).start();
        }
        cardsShown = 2;                   // the shots rise after the card
        JSONArray shots = g.optJSONArray("shots");
        int n = shots == null ? 0 : shots.length();
        // 5.23 (owner: "pictures of the shots when expanded, the shots list when collapsed, start expanded"): the heading
        // carries the key that folds the cards into a list and opens them again
        LinearLayout fold = null;
        if (n > 0) {
            fold = iconKey(guideList ? Ui.Icon.GRID : Ui.Icon.LIST, guideList ? "Pictures" : "List",
                    guideList ? "Show the shots as pictures" : "Show the shots as a list", false, () -> {
                        guideList = !guideList;
                        int y = scroll.getScrollY();
                        render();
                        body.post(() -> scroll.scrollTo(0, y));
                    });
        }
        heading(Ui.Icon.CAMERA, n == 1 ? "The shot" : "The shots", fold);
        if (n == 0) add(Ui.text(c, "This guide holds no shot.", 14, false, p.muted), 6);
        if (guideList) {
            add(rule(), 8);
            for (int i = 0; i < n; i++) shotRow(shots.optJSONObject(i), i + 1);
        } else for (int i = 0; i < n; i++) shotCard(g, shots.optJSONObject(i), i + 1);
        if (!"friends".equals(g.optString("level"))) {          // a friends-only guide has no page on the web
            LinearLayout web = row();
            TextView k = key("Open the web page", "Open this guide's page in the browser", () -> {
                try {
                    c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(g.optString("url"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (android.content.ActivityNotFoundException e) {
                    host.say("No app on this phone can open a web page.");
                }
            });
            web.addView(k);
            add(web, 18);
        }
    }

    /** A cover inside a card: a margin round it, so it reads as the booklet lying on the card. */
    private View inset(View cover) {
        FrameLayout f = new FrameLayout(getContext());
        int m = Ui.dp(getContext(), 12);
        f.setPadding(m, 0, m, Ui.dp(getContext(), 4));
        f.addView(cover, new FrameLayout.LayoutParams(-1, -2));
        return f;
    }

    /**
     * A guide's cover (5.23, owner: "the cover is the drawn one, not compilations of pictures"): the booklet cover a trip
     * has in Saved ({@link Trip.CoverArt}): paper, the body's quarter disc in its corner (turning sun and moon when it holds
     * both), the city's skyline on its ruled line when this phone has drawn it (asked once otherwise), and in the paper's
     * left part the title, the days and how many sun and moon shots. {@code compact}: a profile's grid tile.
     */
    private View guideCover(JSONObject g, boolean compact) {
        Context c = getContext();
        final int ink = 0xFF1C1B19, soft = 0xFF5E5B55;
        List<Trip.Line> shots = FeedMedia.shots(g);
        int sun = 0, moon = 0;
        long lo = Long.MAX_VALUE, hi = 0;
        for (Trip.Line l : shots) {
            if (l.moon) moon++;
            else sun++;
            if (l.timeMs > 0) {
                lo = Math.min(lo, l.timeMs);
                hi = Math.max(hi, l.timeMs);
            }
        }
        String city = g.optString("city");
        Covers.Design design = null;
        try {
            design = city.isEmpty() ? null : Covers.design(c, city);
        } catch (RuntimeException ignored) {
        }
        final boolean both = sun > 0 && moon > 0, moonOnly = moon > 0 && sun == 0;
        LinearLayout words = new LinearLayout(c);
        final float share = compact ? 0.62f : Trip.CoverArt.WORDS;
        FrameLayout box = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                int ht = compact ? Math.round(width * 0.8f)
                        : Math.max(Ui.dp(c, 148), Math.min(Ui.dp(c, 200), Math.round(width * 0.5f)));
                words.getLayoutParams().width = Math.round(width * share);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(ht, MeasureSpec.EXACTLY));
            }
        };
        box.setBackground(Ui.shape(c, Covers.PAPER, 0xFFD3D0C9, compact ? 14 : 12, false));
        box.setClipToOutline(true);
        boolean motion = android.animation.ValueAnimator.areAnimatorsEnabled();
        Trip.CoverArt art = new Trip.CoverArt(c, design, both, moonOnly, motion);
        art.words = share;
        art.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(art, new FrameLayout.LayoutParams(-1, -1));
        if (design == null && !city.isEmpty() && !shots.isEmpty() && !Covers.current(c, city)) {
            Trip.Line first = shots.get(0);               // the city's skyline, drawn once, then put in place
            Covers.make(c, city, first.subLat, first.subLon, Covers.online(c), b -> {
                Covers.Design d = Covers.design(c, city);
                if (d == null || !box.isAttachedToWindow()) return;
                Trip.CoverArt drawn = new Trip.CoverArt(c, d, both, moonOnly, motion);
                drawn.words = share;
                drawn.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                box.removeView(art);
                box.addView(drawn, 0, new FrameLayout.LayoutParams(-1, -1));
            });
        }
        words.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, compact ? 10 : 18);
        words.setPadding(pad, Ui.dp(c, compact ? 10 : 16), Ui.dp(c, 6), 0);
        TextView title = Ui.text(c, Trip.shownName(g.optString("title")), compact ? 15 : 22, 700, ink);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setLineSpacing(0, 0.95f);
        words.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TimeZone tz = shots.isEmpty() ? TimeZone.getDefault() : Zones.of(c, shots.get(0).subLat, shots.get(0).subLon);
        String days = hi == 0 ? monthYear(g) : lo / 86_400_000L == hi / 86_400_000L && shots.size() == 1
                ? Fmt.day(c, lo, tz) : Fmt.days(c, lo, hi, tz);
        if (!compact && !days.isEmpty()) {
            TextView d = Ui.text(c, days, 13, 500, soft);
            d.setSingleLine(true);
            d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = Ui.dp(c, 4);
            words.addView(d, dl);
        }
        TextView count = Ui.text(c, "", compact ? 12 : 13, 600, soft);
        count.setSingleLine(true);
        count.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (shots.size() == 1 && shots.get(0).timeMs > 0) {      // one shot: its side of the day and its time
            Trip.Line l = shots.get(0);
            double[] a = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
            double[] b = l.moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
            count.setText(Fmt.side(l.moon, b[1] > a[1], a[1]) + " · " + Fmt.time(c, l.timeMs, tz));
            count.setTextColor(l.moon ? Trip.CoverArt.MOON_INK : Trip.CoverArt.SUN_INK);
        } else count.setText(Trip.shotCount(sun, moon));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(c, compact ? 2 : 4);
        words.addView(count, cl);
        box.addView(words, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.START));
        box.setContentDescription(g.optString("title") + (days.isEmpty() ? "" : ", " + days) + ", " + count.getText());
        return box;
    }

    private static final java.util.Map<String, Bitmap> OWN = new java.util.HashMap<>();   // "guide:n" -> its own photo

    /**
     * One shot of an open guide as a picture card (5.23, owner: "guides should be similar to the trip, having pictures of
     * the shots"): as a trip's book has it, the photo on the left with the shot's number, and on the right its time
     * large, the side of the day in the body's colour, the landmark, where the body is and the sky's forecast. The photo is
     * the author's own when they added one to the shot (owner: "display my picture instead of the online one"), marked
     * "Taken by @handle"; else the landmark's free photo with its source and licence; else the moment drawn.
     */
    private void shotCard(JSONObject g, JSONObject shot, int number) {
        Context c = getContext();
        String code = shot.optString("code");
        Trip.Line l = ShotLink.decode(code);
        if (l == null) {
            shotRow(shot, number);
            return;
        }
        boolean moon = l.moon;
        int bodyColour = moon ? p.violet : p.amber;
        String subject = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : shot.optString("name");
        String city = g.optString("city");
        TimeZone tz = Zones.of(c, l.subLat, l.subLon);
        LinearLayout card = new LinearLayout(c);
        card.setBackground(Ui.shape(c, p.panel, p.line, 18, false));
        card.setClipToOutline(true);
        card.setMinimumHeight(Ui.dp(c, 156));

        FrameLayout left = new FrameLayout(c);
        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setImageDrawable(new FeedMedia.Poster(c, l, city));
        img.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        left.addView(img, new FrameLayout.LayoutParams(-1, -1));
        TextView num = Ui.text(c, String.valueOf(number), 13, 700, 0xFFFFFFFF);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.shape(c, bodyColour, 0, 99, false));
        num.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28), Gravity.TOP | Gravity.START);
        nl.setMargins(Ui.dp(c, 8), Ui.dp(c, 8), 0, 0);
        left.addView(num, nl);
        LinearLayout badge = row();
        badge.setPadding(Ui.dp(c, 7), Ui.dp(c, 3), Ui.dp(c, 8), Ui.dp(c, 3));
        badge.setBackground(Ui.shape(c, 0xA6000000, 0, 10, false));
        badge.setVisibility(GONE);
        ImageView bi = new ImageView(c);
        badge.addView(bi, new LinearLayout.LayoutParams(Ui.dp(c, 12), Ui.dp(c, 12)));
        TextView bt = Ui.text(c, "", 10, 600, 0xF2FFFFFF);
        bt.setMaxLines(2);
        bt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams btl = new LinearLayout.LayoutParams(-2, -2);
        btl.setMarginStart(Ui.dp(c, 4));
        badge.addView(bt, btl);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        bl.setMargins(Ui.dp(c, 6), 0, Ui.dp(c, 6), Ui.dp(c, 6));
        left.addView(badge, bl);
        card.addView(left, new LinearLayout.LayoutParams(0, -1, 0.9f));
        photoInto(g, shot, l, subject, city, img, badge, bi, bt);

        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
        double alt = 0;
        boolean rising = false;
        if (l.timeMs > 0) {
            double[] a = moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
            double[] b = moon ? Astro.moon(l.timeMs + 600_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 600_000, l.youLat, l.youLon);
            alt = a[1];
            rising = b[1] > a[1];
            TextView time = Ui.figures(c, Ui.text(c, Fmt.time(c, l.timeMs, tz), 26, 700, p.text), 500);
            time.setSingleLine(true);
            right.addView(Ui.withMark(c, p, time, alt, moon));
            TextView day = Ui.text(c, Fmt.day(c, l.timeMs, tz), 12.5f, 500, p.muted);
            day.setSingleLine(true);
            day.setEllipsize(android.text.TextUtils.TruncateAt.END);
            right.addView(day);
        }
        double dist = Astro.distance(l.youLat, l.youLon, l.subLat, l.subLon);
        TextView side = Ui.text(c, l.timeMs > 0 ? Fmt.shotLine(moon, rising, alt, moon ? Astro.moonLit(l.timeMs) : 0, dist, "")
                : (moon ? "Moon " : "Sun ") + l.where(), 13.5f, 700, bodyColour);
        side.setMaxLines(2);
        side.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sdl = new LinearLayout.LayoutParams(-1, -2);
        sdl.topMargin = Ui.dp(c, 4);
        right.addView(side, sdl);
        View rl = rule();
        LinearLayout.LayoutParams rll = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1)));
        rll.topMargin = Ui.dp(c, 8);
        rll.bottomMargin = Ui.dp(c, 8);
        right.addView(rl, rll);
        TextView what = Ui.text(c, subject, 14.5f, 700, p.text);
        what.setMaxLines(2);
        what.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(what);
        TextView where = Ui.text(c, (moon ? "Moon " : "Sun ") + l.whereAt(), 12.5f, 400, p.muted);
        where.setSingleLine(true);
        where.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(where);
        if (l.timeMs > System.currentTimeMillis()) {
            Ui.Note sky = Weather.note(c, p, l.subLat, l.subLon, l.timeMs, tz, moon, p.muted);
            LinearLayout.LayoutParams skl = new LinearLayout.LayoutParams(-1, -2);
            skl.topMargin = Ui.dp(c, 3);
            right.addView(sky, skl);
        }
        card.addView(right, new LinearLayout.LayoutParams(0, -2, 1.1f));
        card.setClickable(true);
        Ui.pressable(card);
        card.setContentDescription("Open the shot " + shot.optString("name"));
        card.setOnClickListener(v -> host.openShot(code));
        // 5.26: the planner's words for the shot (the picture it is), in full under it, when the guide carries them
        String about = shot.optString("about", "").trim();
        View shown = card;
        if (!about.isEmpty()) {
            LinearLayout shell = new LinearLayout(c);
            shell.setOrientation(LinearLayout.VERTICAL);
            shell.setBackground(card.getBackground());
            shell.setClipToOutline(true);
            card.setBackground(null);
            card.setClipToOutline(false);
            shell.addView(card, new LinearLayout.LayoutParams(-1, -2));
            View hair = new View(c);
            hair.setBackgroundColor(p.line);
            shell.addView(hair, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))));
            TextView words = Ui.text(c, about, 14, 400, p.text);
            words.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 12));
            words.setLineSpacing(Ui.dp(c, 2), 1f);
            words.setOnClickListener(v -> host.openShot(code));
            shell.addView(words, new LinearLayout.LayoutParams(-1, -2));
            shown = shell;
        }
        add(shown, 12);
        rise(shown, cardsShown++);
    }

    /**
     * 5.25 (owner: "allow me to request new photos for the attractions when I long press their photos"): a press and hold
     * on a landmark's photo offers another; a tap still opens the shot. Never on a photo someone took.
     */
    private void anotherOnHold(ImageView img, String subject, String city, Trip.Line l, TextView credit) {
        View photo = (View) img.getParent();
        View card = (View) photo.getParent();
        photo.setOnClickListener(v -> card.performClick());
        photo.setOnLongClickListener(v -> {
            Landmarks.offerAnother((android.app.Activity) getContext(), p, subject, null, city, l.subLat, l.subLon, true,
                    host::say, ph -> {
                        fadeIn(img, ph.bitmap);
                        credit.setText(ph.credit == null || ph.credit.isEmpty() ? "Photo from Wikipedia" : ph.credit);
                    });
            return true;
        });
    }

    /** The shot's picture: the author's own (said as theirs), else the landmark's (with its source), else the drawing stays. */
    private void photoInto(JSONObject g, JSONObject shot, Trip.Line l, String subject, String city, ImageView img,
                           LinearLayout badge, ImageView bi, TextView bt) {
        Context c = getContext();
        int own = shot.optInt("photo");
        String handle = g.optString("authorHandle");
        boolean mine = handle.equals(Social.handle(c));
        Runnable landmark = () -> {
            if (subject == null || subject.trim().isEmpty()) return;
            Landmarks.strict(c, subject, city, l.subLat, l.subLon, ph -> {
                if (ph == null || ph.bitmap == null) return;
                fadeIn(img, ph.bitmap);
                bi.setImageDrawable(Ui.icon(c, Ui.Icon.GLOBE, 0xF2FFFFFF));
                bt.setText(ph.credit == null || ph.credit.isEmpty() ? "Photo from Wikipedia" : ph.credit);
                badge.setVisibility(VISIBLE);
                img.setContentDescription("Photo of " + subject + ". " + bt.getText());
                anotherOnHold(img, subject, city, l, bt);
            });
        };
        if (own <= 0) {
            landmark.run();
            return;
        }
        String key = g.optString("id") + ":" + own;
        java.util.function.Consumer<Bitmap> shown = bm -> {
            if (bm == null) {
                landmark.run();                  // not come (no network, an older server): the landmark's, as before
                return;
            }
            OWN.put(key, bm);
            fadeIn(img, bm);
            bi.setImageDrawable(Ui.icon(c, Ui.Icon.CAMERA, 0xF2FFFFFF));
            bt.setText(mine ? "Your photo" : "Taken by @" + handle);
            badge.setVisibility(VISIBLE);
            img.setContentDescription("Photo of " + subject + ", " + bt.getText());
        };
        Bitmap have = OWN.get(key);
        if (have != null) shown.accept(have);
        else Social.guidePhoto(c, g.optString("id"), own, shown);
    }

    private static void fadeIn(ImageView iv, Bitmap b) {
        iv.setImageBitmap(b);
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        iv.setAlpha(0f);
        iv.animate().alpha(1f).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    /**
     * One shot of a guide (5.7): its number, the body in its colour, the name and the side of the day, and the time in
     * large figures at the row's end, as a trip's book reads; a tap opens it in the app (Your shot).
     */
    private void shotRow(JSONObject shot, int number) {
        Context c = getContext();
        String code = shot.optString("code");
        Trip.Line l = ShotLink.decode(code);
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 72));
        r.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        r.setClickable(true);
        Ui.pressable(r);
        r.setContentDescription("Open the shot " + shot.optString("name"));
        boolean moon = l != null && l.moon;
        TextView no = Ui.figures(c, Ui.text(c, String.valueOf(number), 13, 600, p.muted), 500);
        no.setGravity(Gravity.CENTER);
        no.setMinWidth(Ui.dp(c, 20));
        r.addView(no);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28));
        gl.setMarginStart(Ui.dp(c, 8));
        r.addView(new Ui.GlyphView(c, moon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN, moon ? p.violet : p.amber, 28), gl);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.text(c, shot.optString("name"), 16, 600, p.text);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(nm);
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        if (l != null) {
            String side = (moon ? "Moon " : "Sun ") + l.where();
            if (l.timeMs > 0) {
                double[] a = moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
                double[] b = moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
                side = Fmt.side(moon, b[1] > a[1], a[1]) + " · " + Fmt.day(c, l.timeMs, tz);
            }
            TextView sd = Ui.text(c, side, 13, 400, p.muted);
            sd.setSingleLine(true);
            sd.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(sd);
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        if (l != null && l.timeMs > 0) {
            TextView t = Ui.figures(c, Ui.text(c, Fmt.time(c, l.timeMs, tz), 17, 700, p.text), 500);
            t.setSingleLine(true);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.setMarginStart(Ui.dp(c, 8));
            r.addView(t, tl);
        }
        ImageView chev = new ImageView(c);
        chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18));
        cl.setMarginStart(Ui.dp(c, 6));
        r.addView(chev, cl);
        r.setOnClickListener(v -> {
            if (l == null) host.say("This shot could not be opened.");
            else host.openShot(code);
        });
        add(r, 0);
        rise(r, cardsShown++);
        add(rule(), 0);
    }
}
