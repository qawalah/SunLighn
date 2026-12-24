package dev.qawalah.sunlighn;

import android.app.Activity;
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
        void openShot(String code, String guide);
        /** 5.23: the phone's picker for a picture (your avatar); the uri chosen, or nothing. */
        void pickPicture(String what, java.util.function.Consumer<Uri> got);
        /** 6.40: where the phone is; {@code ask}: Android may ask for it now. Null when it may not be known. */
        void myLocation(boolean ask, java.util.function.Consumer<double[]> got);
        /** 6.40: a landmark nobody has made a guide of: Where to stand for it. */
        void planPlace(Places.Place place);
        /** 6.40: your own guide's publish page: its words, who sees it, take it down. */
        void editGuide(JSONObject guide);
        /** 6.40: the publish page for a saved shot. */
        void publishShot(Trip.Line shot);
        /** 6.40: from the guides you saved, back to the Saved tab. */
        void backToSaved();
        /** 6.30: the dot on the People tab: something new in the activity. */
        void peopleDot(boolean on);
        /** 6.31 (critique S-4): the guide's shots into a new trip of yours, each on its next day with the same picture. */
        void saveGuide(JSONObject guide);
        /** The map's look and colours (a profile's Map). */
        void styleMap(org.osmdroid.views.MapView m);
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

    private boolean activityOpen;    // 6.30: the bell's page (likes, follows, asks, comments)
    private boolean explore;         // 6.30: Feed shows Explore (everyone's newest public guides), not who you follow
    private boolean toComments;      // 6.30: the guide opened by its comment key scrolls to its comments
    private LinearLayout results;    // 6.30: the search's answer, under the box, filled as you type
    private final android.os.Handler later = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable typing;

    /** What a page covers: Back comes here again, where it was scrolled. */
    private static final class Under {
        JSONObject guide, person;
        boolean activity, list, saved;
        int part, y;
    }

    /**
     * 6.40 (a tap on an open guide's author did nothing until the guide was closed): a guide, a person or the activity
     * opened from another of them lies over it, and Back takes them off one by one.
     */
    private final java.util.ArrayDeque<Under> under = new java.util.ArrayDeque<>();

    private boolean savedOpen;       // 6.40: the guides you saved, from Saved's row

    /** 6.41: Guides you saved shows, or a page opened from it (it is Saved's: that tab stays lit). */
    boolean showsSaves() {
        for (Under u : under) if (u.saved) return true;
        return savedOpen;
    }

    private boolean pageOpen() { return guideOpen != null || personOpen != null || activityOpen || savedOpen; }

    /** 6.40: the guides you saved; Back goes to Saved, where its row is. */
    void openSaves() {
        toTab();
        savedOpen = true;
        atTop();
        render();
    }

    /** 6.40: the bell's page, from its notification. */
    void openActivity() {
        toTab();
        cover();
        activityOpen = true;
        atTop();
        render();
    }

    /** Keeps the page shown under the one about to open; the caller then opens exactly one. */
    private void cover() {
        Under u = new Under();
        u.guide = guideOpen;
        u.person = personOpen;
        u.activity = activityOpen;
        u.saved = savedOpen;
        u.list = guideList;
        u.part = profileTab;
        u.y = scroll.getScrollY();
        under.push(u);
        guideOpen = null;
        personOpen = null;
        activityOpen = false;
        savedOpen = false;
        guideList = false;
    }

    /** Down to a tab's own page. */
    private void toTab() {
        under.clear();
        guideOpen = null;
        personOpen = null;
        activityOpen = false;
        savedOpen = false;
        guideList = false;
        searching = false;
        query = "";
        profileTab = 0;
    }

    private void atTop() { body.post(() -> scroll.scrollTo(0, 0)); }

    /** Back inside People: an open guide closes first. True when it did. */
    boolean back() {
        int y = 0;
        if (savedOpen) {
            savedOpen = false;
            host.backToSaved();
            return true;
        }
        if (pageOpen()) {                                 // onto the page it was opened from
            Under u = under.isEmpty() ? new Under() : under.pop();
            guideOpen = u.guide;
            personOpen = u.person;
            activityOpen = u.activity;
            savedOpen = u.saved;
            guideList = u.list;
            profileTab = u.part;
            y = u.y;
        } else if (!query.isEmpty() || searching) {       // 5.23: a search closes onto its page
            query = "";
            searching = false;
        } else if (cityOpen != null) cityOpen = null;     // 6.40: a city closes onto the cities
        else if (top() && tab == 1) tab = 0;              // 6.31, at the top: Friends closes onto your profile,
        else if (top() && tab == 0) tab = 2;              // and your profile onto the feed
        else return false;
        final int to = y;
        render();
        body.post(() -> scroll.scrollTo(0, to));
        return true;
    }

    /**
     * 6.31 (owner, of critique S-7: "do the alternative for me to see it"): People's own pages from its title row, not a
     * bar at the foot: the feed is People's page, your picture at the title's end opens your profile, Friends is a row of
     * your profile. Settings, People, People's pages: At the top (this) or At the foot (5.25's bar).
     */
    private boolean top() { return prefs.getBoolean("people_top", true); }

    private boolean searching;       // 6.31, at the top: the search key opened the box over the feed

    private JSONObject personOpen;   // 5.10: a person's page ({handle, name}), opened by tapping them

    PeopleScreen(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        setBackgroundColor(p.bg);
        setClickable(true);                         // the screen underneath must not get taps
        tab = Math.max(0, Math.min(2, prefs.getInt("people_tab", 2)));      // 5.21: a new phone opens on the feed
        if (top()) tab = 2;                          // 6.31, at the top: People opens on its feed, your profile is a page over it
        explore = prefs.getBoolean("people_explore", false);
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, -1));
        // 6.31 (critique S-15): pulled down at the top, the page is asked again, the sun turning in as it is pulled
        pullDisc = new ImageView(c);
        pullDisc.setImageDrawable(Ui.icon(c, Ui.Icon.SUN, p.mark()));
        pullDisc.setBackground(Ui.shape(c, p.panel, p.line, 99, false));
        int pd = Ui.dp(c, 9);
        pullDisc.setPadding(pd, pd, pd, pd);
        pullDisc.setElevation(Ui.dp(c, 4));
        pullDisc.setAlpha(0f);
        pullDisc.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(pullDisc, new LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scroll.setOnTouchListener((v, e) -> {
            pull(e);
            return false;
        });
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> maybeMore());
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

    private final ImageView pullDisc;
    private float pullFrom = -1;
    private float pulled;

    /** 6.31: the finger pulling the page down from its top; let go past 72 dp, the page is asked again. */
    private void pull(android.view.MotionEvent e) {
        Context c = getContext();
        float most = Ui.dp(c, 72);
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                pullFrom = scroll.getScrollY() == 0 ? e.getRawY() : -1;
                pulled = 0;
                break;
            case android.view.MotionEvent.ACTION_MOVE:
                if (pullFrom < 0 || scroll.getScrollY() > 0) {
                    if (pulled > 0) showPull(0);
                    pulled = 0;
                    if (scroll.getScrollY() > 0) pullFrom = -1;
                    break;
                }
                pulled = Math.max(0, (e.getRawY() - pullFrom) * 0.5f);
                showPull(Math.min(pulled, most * 1.4f));
                break;
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL:
                if (pulled >= most && e.getActionMasked() == android.view.MotionEvent.ACTION_UP) refresh();
                else showPull(0);
                pullFrom = -1;
                pulled = 0;
                break;
            default:
                break;
        }
    }

    private void showPull(float by) {
        float most = Ui.dp(getContext(), 72);
        pullDisc.animate().cancel();
        pullDisc.setTranslationY(insetTop + by - Ui.dp(getContext(), 40));
        pullDisc.setAlpha(Math.min(1f, by / most));
        pullDisc.setRotation(by * 2.5f);
    }

    /** The page asked again; the sun turns while the answers come. */
    private void refresh() {
        render();
        if (!Reveal.motion(getContext())) {
            showPull(0);
            return;
        }
        pullDisc.setAlpha(1f);
        pullDisc.animate().rotationBy(360).setDuration(700).setInterpolator(Ui.EASE_OUT).withEndAction(() ->
                pullDisc.animate().alpha(0f).translationY(insetTop - Ui.dp(getContext(), 40)).setDuration(220)
                        .setInterpolator(Ui.EASE_IN).start()).start();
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
                if (2 - tab == part && !pageOpen()) {
                    scroll.smoothScrollTo(0, 0);          // the part shown again: back to its top
                    return;
                }
                toTab();
                tab = 2 - part;
                prefs.edit().putInt("people_tab", tab).apply();
                cityOpen = null;
                atTop();
                render();
                if (Reveal.motion(getContext())) {          // 6.30: the page fades in, as the app's tabs do
                    body.setAlpha(0f);
                    body.animate().alpha(1f).setDuration(180).setInterpolator(Ui.EASE_OUT).start();
                }
            });
            bar.addView(k, new LinearLayout.LayoutParams(0, -1, 1f));
        }
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
        Ui.statusScrim(this, p, top);             // 6.30: nothing scrolls under the status bar
    }

    private void applyPadding() {
        int s = Ui.dp(getContext(), 16);
        boolean bar = Social.signedIn(getContext()) && !top();      // 6.31: no bar of People's own at the foot when at the top
        body.setPadding(s, insetTop + Ui.dp(getContext(), 12), s, insetBottom + Ui.dp(getContext(), (bar ? TabBar.HEIGHT_DP : 0) + 24));
        LayoutParams sl = (LayoutParams) switcher.getLayoutParams();
        sl.bottomMargin = insetBottom;                  // on the app's tab bar
        switcher.setLayoutParams(sl);
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        releaseMaps();
        super.onDetachedFromWindow();
    }

    // ---- the frame: back, title, tabs ----

    private void render() {
        Context c = getContext();
        generation++;
        cardsShown = 0;
        followKeys.clear();
        askedFollows = false;
        moreToCome = false;
        gettingMore = false;
        pageFoot = null;
        releaseMaps();
        body.removeAllViews();
        results = null;
        into = null;
        waiting = false;
        boolean atTop = top();
        if (atTop && tab != 2 && tab != 0 && tab != 1) tab = 2;
        body.addView(titleRow());                    // 4.13: a tab's page has its title (6.30: and the bell)
        paintSwitcher(Social.signedIn(c) && !atTop); // 5.23: Feed, Friends, Me at the foot (owner: "tabs should be down")
        applyPadding();
        if (guideOpen != null) renderGuide(guideOpen);
        else if (personOpen != null) renderPerson(personOpen);
        else if (activityOpen) renderActivity();
        else if (savedOpen) renderSaves();
        else if (!Social.signedIn(c)) renderFind();      // 6.40: signed out, People is Explore itself
        else if (tab == 0) renderMe();
        else if (tab == 1) renderFriends();
        else renderFind();
    }

    /** "People" and, signed in, the bell: what happened to you, with a dot while something is new. */
    private View titleRow() {
        Context c = getContext();
        LinearLayout r = row();
        boolean atTop = top() && Social.signedIn(c);
        // 6.41 (audit: two rows, "People" and then a lone Back): a guide, a person and the activity are one row
        if (guideOpen != null || personOpen != null || activityOpen) {
            Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back").small();
            back.setOnClickListener(v -> back());
            r.addView(back);
            TextView t = Ui.pageTitle(c, p, guideOpen != null ? "Guide" : personOpen != null ? "@" + personOpen.optString("handle") : "Activity");
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            return r;
        }
        boolean sub = atTop && tab != 2 && !savedOpen;
        if (sub) {                                   // 6.31, at the top: your profile and Friends are pages with Back
            Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, tab == 1 ? "Back to your profile" : "Back to the feed").small();
            back.setOnClickListener(v -> back());
            r.addView(back);
        }
        if (savedOpen) {
            Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back to Saved").small();
            back.setOnClickListener(v -> back());
            r.addView(back);
        }
        r.addView(Ui.pageTitle(c, p, savedOpen ? "Guides you saved" : sub ? (tab == 1 ? "Friends and followers" : "You") : "People"), new LinearLayout.LayoutParams(0, -2, 1f));
        if (savedOpen) return r;
        if (!Social.signedIn(c) || atTop && !sub) {                         // 6.31: the search opens its box over the feed
            Ui.IconButton find = new Ui.IconButton(c, p, Ui.Icon.SEARCH, "Search people, cities and landmarks").small();
            find.setSelected(searching || !query.isEmpty());
            find.setOnClickListener(v -> {
                boolean open = !(searching || !query.isEmpty());
                toTab();
                searching = open;
                tab = 2;
                cityOpen = null;
                atTop();
                render();
            });
            r.addView(find);
        }
        if (!Social.signedIn(c)) {                    // 6.40: a way in for who has an account; else it is asked when wanted
            r.addView(words("Sign in", "Sign in, or make an account", () -> AccountSheet.open((Activity) c, p, "Your account", true, this::render)));
            return r;
        }
        FrameLayout bell = new FrameLayout(c);
        Ui.IconButton b = new Ui.IconButton(c, p, Ui.Icon.BELL, "Activity: likes, follows and comments").small();
        bell.addView(b);
        View dot = new View(c);
        dot.setBackground(Ui.shape(c, p.accent, p.bg, 99, false));
        dot.setVisibility(GONE);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(Ui.dp(c, 11), Ui.dp(c, 11), Gravity.TOP | Gravity.END);
        dl.topMargin = Ui.dp(c, 9);
        dl.setMarginEnd(Ui.dp(c, 9));
        bell.addView(dot, dl);
        b.setOnClickListener(v -> {
            cover();
            activityOpen = true;
            atTop();
            render();
        });
        final int gen = generation;
        Social.activity(c, (error, json, cached) -> {
            if (gen != generation || error != null || cached || !(json instanceof JSONObject)) return;
            int unread = ((JSONObject) json).optInt("unread");
            dot.setVisibility(unread > 0 ? VISIBLE : GONE);
            host.peopleDot(unread > 0);
        });
        r.addView(bell);
        if (atTop && !sub) {                         // 6.31: your picture at the title's end opens your profile
            FrameLayout me = new FrameLayout(c);
            View av = avatar(Social.name(c), Social.handle(c), Social.avatarVersion(c), 30);
            me.addView(av, new FrameLayout.LayoutParams(Ui.dp(c, 30), Ui.dp(c, 30), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
            TextView you = Ui.text(c, "You", 12, 600, p.text);     // 6.40 (a blind run found it by trial): it says whose it is
            you.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            me.addView(you, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
            me.setClickable(true);
            Ui.pressable(me);
            me.setContentDescription("Your profile, your friends and your gear");
            me.setOnClickListener(v -> {
                toTab();
                tab = 0;
                atTop();
                render();
            });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48));
            ml.setMarginStart(Ui.dp(c, 2));
            r.addView(me, ml);
        }
        return r;
    }

    /**
     * 6.40 (with no account People was a page about accounts): the account is asked for when something needs one, in a sheet
     * over what you were doing, and then that happens.
     */
    private void account(String title, Runnable then) {
        if (Social.signedIn(getContext())) then.run();
        else AccountSheet.open((Activity) getContext(), p, title, false, () -> {
            render();
            then.run();
        });
    }

    /** A key that is only words, in the accent. */
    private TextView words(String label, String description, Runnable go) {
        Context c = getContext();
        TextView t = Ui.text(c, label, 15, 700, Ui.readable(p.accent));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(Ui.dp(c, 48));
        t.setMinWidth(Ui.dp(c, 48));
        t.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 6), 0);
        t.setSingleLine(true);
        t.setClickable(true);
        Ui.pressable(t);
        Ui.asButton(t);
        t.setContentDescription(description);
        t.setOnClickListener(v -> go.run());
        return t;
    }

    // ---- 6.40: following from a post ----

    private java.util.Set<String> follows;       // the handles you follow; null until they are known
    private boolean askedFollows;
    private final java.util.List<FollowKey> followKeys = new java.util.ArrayList<>();

    /** Whom you follow, asked once a page; the keys waiting for it then show, or stay away. */
    private void askFollows() {
        Context c = getContext();
        if (askedFollows || !Social.signedIn(c)) return;
        askedFollows = true;
        if (follows == null) takeFollows(Social.cached(c, "/api/me/network"));
        Social.network(c, (error, json, cached) -> {
            if (error == null) takeFollows(json);
        });
    }

    private void takeFollows(Object network) {
        if (!(network instanceof JSONObject)) return;
        follows = new Relations((JSONObject) network).following;
        for (FollowKey k : followKeys) k.known();
    }

    /** Follow, on a post's own row and beside a person: it turns to Following where it stands, and is gone the next time. */
    private final class FollowKey extends TextView {
        private final String handle;
        private boolean here;                   // pressed on this page: it stays to say so

        FollowKey(String handle) {
            super(PeopleScreen.this.getContext());
            this.handle = handle;
            Context c = getContext();
            setTextSize(15);
            setGravity(Gravity.CENTER);
            setSingleLine(true);
            setMinHeight(Ui.dp(c, 48));
            setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 4), 0);
            setTypeface(Ui.font(c, 700));
            setClickable(true);
            Ui.pressable(this);
            Ui.asButton(this);
            setOnClickListener(v -> account("Make an account to follow @" + handle, this::press));
            followKeys.add(this);
            known();
            askFollows();
        }

        void known() {
            boolean on = follows != null && follows.contains(handle);
            setVisibility(here || (Social.signedIn(getContext()) ? follows != null && !on : true) ? VISIBLE : GONE);
            setText(on ? "Following" : "Follow");
            setTextColor(on ? p.muted : Ui.readable(p.accent));
            setContentDescription(on ? "You follow @" + handle + ". Tap to unfollow" : "Follow @" + handle);
        }

        private void press() {
            if (handle.equals(Social.handle(getContext()))) return;
            if (follows == null) follows = new java.util.HashSet<>();
            boolean on = !follows.contains(handle);
            set(on);
            Social.Answer done = (error, json, cached) -> {
                if (error == null) return;
                set(!on);
                host.say(Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : error);
            };
            if (on) Social.follow(getContext(), handle, done);
            else Social.unfollow(getContext(), handle, done);
        }

        private void set(boolean on) {
            here = true;
            if (on) follows.add(handle);
            else follows.remove(handle);
            for (FollowKey k : followKeys) if (k.handle.equals(handle)) {
                k.here |= k.getVisibility() == VISIBLE;
                k.known();
            }
        }
    }

    // ---- 6.40: people to start with ----

    /** A new account follows nobody: a few people, each with three of their photos, in place of an empty feed. */
    private void peopleToFollow(LinearLayout box, JSONArray explore) {
        Context c = getContext();
        final int gen = generation;
        Social.get(c, "/api/people/suggested", (error, json, cached) -> {
            if (gen != generation) return;
            JSONArray who = json instanceof JSONArray && error == null ? (JSONArray) json : authors(explore);
            if (who.length() == 0) return;
            box.removeAllViews();
            in(box, () -> {
                heading(Ui.Icon.PEOPLE, "Follow a few people to start", null);
                for (int i = 0; i < Math.min(5, who.length()); i++) {
                    add(startRow(who.optJSONObject(i)), 0);
                    add(rule(), 0);
                }
            });
        }, true);
    }

    /** From a server that suggests nobody: who made the newest guides, those with the most first. */
    static JSONArray authors(JSONArray guides) {
        java.util.LinkedHashMap<String, JSONObject> by = new java.util.LinkedHashMap<>();
        try {
            for (int i = 0; i < guides.length(); i++) {
                JSONObject g = guides.optJSONObject(i);
                String h = g.optString("authorHandle");
                if (h.isEmpty()) continue;
                JSONObject o = by.get(h);
                if (o == null) by.put(h, o = new JSONObject().put("handle", h).put("name", g.optString("author"))
                        .put("avatar", g.optLong("authorAvatar")).put("city", g.optString("city")).put("photos", new JSONArray()));
                o.put("guides", o.optInt("guides") + 1);
                if (g.optInt("photos") > 0 && o.getJSONArray("photos").length() < 3)
                    o.getJSONArray("photos").put(new JSONObject().put("guide", g.optString("id")).put("n", 1));
            }
        } catch (org.json.JSONException ignored) {
        }
        java.util.List<JSONObject> l = new java.util.ArrayList<>(by.values());
        l.sort((a, b) -> b.optInt("guides") - a.optInt("guides"));
        return new JSONArray(l);
    }

    private View startRow(JSONObject who) {
        Context c = getContext();
        String h = who.optString("handle");
        LinearLayout r = personRow(who, null, null, null, null, null, null);
        LinearLayout words = (LinearLayout) r.getChildAt(1);
        String why = who.optString("why");
        TextView line = (TextView) words.getChildAt(1);
        String city = who.optString("city");
        line.setText(!why.isEmpty() && !why.startsWith("shoots") ? cap(why)
                : plural(who.optInt("guides"), "guide") + (city.isEmpty() ? "" : " · " + city));
        line.setSingleLine(true);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        JSONArray pics = who.optJSONArray("photos");
        for (int i = 0; pics != null && i < Math.min(3, pics.length()); i++) {
            JSONObject o = pics.optJSONObject(i);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40));
            l.setMarginStart(Ui.dp(c, 4));
            r.addView(photoSquare(o.optString("guide"), o.optInt("n", 1), 8), l);
        }
        r.addView(new FollowKey(h));
        return r;
    }

    private static String cap(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }

    /** One of a guide's photos, cut square, in a frame that is grey until it comes. */
    private ImageView photoSquare(String guide, int n, int radiusDp) {
        Context c = getContext();
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.shape(c, p.raised, 0, radiusDp, false));
        iv.setOutlineProvider(rounded(radiusDp));
        iv.setClipToOutline(true);
        iv.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        String key = guide + ":0:" + n;
        Bitmap have = OWN.get(key);
        if (have != null) iv.setImageBitmap(have);
        else Social.guidePhoto(c, guide, n, bm -> {
            if (bm == null) return;
            OWN.put(key, bm);
            iv.setImageBitmap(bm);
        });
        return iv;
    }

    // ---- 6.40: Explore opens near you ----

    /**
     * One strip before the first post, the first of these that has something: the guides where a coming trip goes, the
     * guides near you, the landmarks near you without one ({@link NearLight}). Where you are is not known: one row that
     * asks. None of them: the light coming back this week, from the guides shown.
     */
    private void openWith(LinearLayout box, JSONArray feed) {
        Context c = getContext();
        final int gen = generation;
        final double[] here = NearLight.lastKnown(c);
        new Thread(() -> {
            NearLight.Strip s = NearLight.find(c.getApplicationContext(), here, System.currentTimeMillis());
            post(() -> {
                if (gen != generation || box.getParent() == null) return;
                if (s != null) in(box, () -> nearStrip(s));
                else if (here == null && !prefs.getBoolean("near_no", false)) in(box, this::askWhere);
                else lightThisWeek(box, feed);
            });
        }).start();
    }

    private void askWhere() {
        Context c = getContext();
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 64));
        r.setBackground(Ui.shape(c, p.panel, p.line, 12, false));
        r.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10));
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, Ui.Icon.LOCATE, p.mark()));
        r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
        LinearLayout w = new LinearLayout(c);
        w.setOrientation(LinearLayout.VERTICAL);
        w.addView(Ui.text(c, "See guides near you", 16, 700, p.text));
        w.addView(Ui.text(c, "Use my location", 14, 400, p.muted));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(w, wl);
        r.setClickable(true);
        Ui.pressable(r);
        Ui.asButton(r);
        r.setContentDescription("See guides near you: use my location");
        r.setOnClickListener(v -> {
            final int gen = generation;
            host.myLocation(true, at -> {
                if (at == null && !NearLight.mayLocate(c)) prefs.edit().putBoolean("near_no", true).apply();
                if (gen == generation) render();
            });
        });
        add(r, 14);
    }

    private void nearStrip(NearLight.Strip s) {
        Context c = getContext();
        heading(s.kind == NearLight.TRIP ? Ui.Icon.GLOBE : s.kind == NearLight.NEAR ? Ui.Icon.LOCATE : Ui.Icon.SUN, s.title, null);
        if (!s.words.isEmpty()) add(Ui.text(c, s.words, 14, 400, p.muted), 2);
        android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(c);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout tiles = row();
        tiles.setGravity(Gravity.TOP);
        strip.addView(tiles);
        boolean first = s.kind == NearLight.FIRST;
        for (int i = 0; i < s.tiles.size(); i++) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, first ? 148 : 250));
            if (i > 0) l.setMarginStart(Ui.dp(c, 10));
            tiles.addView(nearTile(s.tiles.get(i), first), l);
        }
        add(strip, 10);
        rise(strip, 0);
    }

    private View nearTile(NearLight.Tile t, boolean first) {
        Context c = getContext();
        Trip.Line l = t.next;
        TimeZone tz = l == null ? TimeZone.getDefault() : Zones.of(c, l.subLat, l.subLon);
        String when = l == null ? "" : Fmt.day(c, l.timeMs, tz) + " · " + Fmt.time(c, l.timeMs, tz);
        if (first) return tile(null, 0, l, "", t.name, when, "Sunset, from " + Fmt.distance(t.metres),
                ". No guide yet. Plan it", () -> host.planPlace(t.place));
        String far = t.metres > 0 ? Fmt.distance(t.metres) + " from you" : "";
        return tile(t.guide, t.guide.optInt("photos"), l, t.guide.optString("city"), t.name, when, far, ". Opens the guide",
                () -> openGuide(t.guide, false));
    }

    /** 6.40: the guides kept with the bookmark, as they were kept; the account's own list joins them when it answers. */
    private void renderSaves() {
        Context c = getContext();
        final int gen = generation;
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        add(box, 0);
        Runnable fill = () -> in(box, () -> {
            box.removeAllViews();
            java.util.List<JSONObject> l = GuideSaves.list(c);
            if (l.isEmpty()) add(Ui.text(c, "No saved guides. Tap the bookmark under a guide to save it.", 15, 400, p.muted), 12);
            for (JSONObject g : l) guide(g, false);
        });
        fill.run();
        if (Social.signedIn(c) && Social.newer(c)) Social.get(c, "/api/me/saves", (error, json, cached) -> {
            if (gen == generation && error == null && json instanceof JSONArray && GuideSaves.merge(c, (JSONArray) json)) fill.run();
        });
    }

    /** 6.30: the bell's page: who liked, followed, asked or commented, newest first; opening it marks all seen. */
    private void renderActivity() {
        Context c = getContext();
        load(Social.ACTIVITY, false, true, null, new Fill() {
            @Override public void show(Object json) {
                JSONArray items = ((JSONObject) json).optJSONArray("items");
                if (items == null || items.length() == 0) {
                    emptyState("Nothing yet", "When someone likes or comments on your guides, follows you or asks to be friends, it shows here.",
                            null, null, null);
                    return;
                }
                for (int i = 0; i < items.length(); i++) {
                    if (PeopleCheck.what(items.optJSONObject(i)).isEmpty()) continue;     // a kind a later app knows
                    if (i > 0) add(rule(), 0);
                    add(activityRow(items.optJSONObject(i)), 0);
                }
            }
            @Override public void fresh(Object json) {
                Social.activitySeen(c);
                host.peopleDot(false);
            }
        });
    }

    private View activityRow(JSONObject a) {
        Context c = getContext();
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 64));
        r.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10));
        String name = a.optString("name"), handle = a.optString("handle"), title = a.optString("title");
        r.addView(avatar(name, handle, a.optLong("avatar"), 40));
        String kind = a.optString("kind");
        String what = PeopleCheck.what(a);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(name);
        sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, name.length(), 0);
        sb.append(what).append(".");
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView w = Ui.text(c, "", 15, 400, p.text);
        w.setText(sb);
        w.setMaxLines(3);
        w.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(w);
        words.addView(Ui.text(c, ago(a.optLong("created")), 13, 400, p.muted));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        Ui.Icon ic = "like".equals(kind) ? Ui.Icon.HEART_ON : "comment".equals(kind) ? Ui.Icon.COMMENT
                : "follow".equals(kind) ? Ui.Icon.PERSON_ADD : Ui.Icon.PEOPLE;
        ImageView mark = new ImageView(c);
        mark.setImageDrawable(Ui.icon(c, ic, a.optBoolean("seen") ? p.muted : p.mark()));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20));
        ml.setMarginStart(Ui.dp(c, 10));
        if ("follow".equals(kind)) r.addView(new FollowKey(handle));          // 6.40: answered where it is said
        else if ("friend_ask".equals(kind)) r.addView(words("Accept", "Accept @" + handle + " as a friend",
                () -> Social.befriend(c, handle, then("You and " + name + " are friends."))));
        else r.addView(mark, ml);
        r.setClickable(true);
        Ui.pressable(r);
        r.setContentDescription(sb + " " + ago(a.optLong("created")) + (a.optBoolean("seen") ? "" : ", new"));
        String guide = a.optString("guide");
        r.setOnClickListener(v -> {
            if (!guide.isEmpty()) {
                openGuideById(guide, "comment".equals(kind));
            } else {
                try {
                    openPerson(new JSONObject().put("handle", handle).put("name", name));
                } catch (org.json.JSONException ignored) {
                }
            }
        });
        return r;
    }

    /** How long ago, short: "now", "5 min", "3 h", "2 d", "4 w", else the month. Seconds since 1970. */
    static String ago(long sec) {
        if (sec <= 0) return "";
        long d = System.currentTimeMillis() / 1000L - sec;
        if (d < 60) return "now";
        if (d < 3600) return (d / 60) + "\u00a0min";
        if (d < 86400) return (d / 3600) + "\u00a0h";
        if (d < 7 * 86400) return (d / 86400) + "\u00a0d";
        if (d < 8 * 7 * 86400) return (d / (7 * 86400)) + "\u00a0w";
        return new java.text.SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(new java.util.Date(sec * 1000L));
    }

    private void add(View v, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), topDp);
        if (into != null) {                          // 6.31: a profile's part fills its own box
            into.addView(v, l);
            return;
        }
        if (results != null && !query.isEmpty() && body.indexOfChild(results) >= 0) v.setVisibility(GONE);   // 6.30: under a search
        body.addView(v, l);
    }

    private LinearLayout into;                       // 6.31: where add() puts things while a profile's part is filled
    private int profileTab;                          // 6.31: Guides, Photos or Map on a profile
    private final java.util.List<TripMap> maps = new java.util.ArrayList<>();

    /**
     * 6.31 (critique S-8, profiles that show work): under a profile, Guides | Photos | Map. Guides: the grid (5.21).
     * Photos: every photo of their guides, three to a row, square; a tap opens its guide. Map: every place they stood,
     * numbered, the subject's line from each; a tap on a number opens its guide.
     */
    private void profileParts(JSONArray list, String handle, boolean mine) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int photos = 0;
        for (int i = 0; i < list.length(); i++) photos += list.optJSONObject(i).optInt("photos");
        final int own = photos;
        JSONArray[] others = {new JSONArray()};             // 6.40: their photos under other people's guides
        String[] parts = {"Guides · " + list.length(), photos > 0 ? "Photos · " + photos : "Photos", "Map"};
        FrameLayout tabsHolder = new FrameLayout(c);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            releaseMaps();
            box.removeAllViews();
            in(box, () -> {
                if (profileTab == 1) photoGrid(list, others[0]);
                else if (profileTab == 2) placesMap(list);
                else if (list.length() == 0 && mine) firstGuide();
                else if (list.length() == 0) add(Ui.note(c, p, Ui.Icon.GLOBE, "No public guides yet."), 8);
                else grid(list, mine);
            });
        };
        java.util.function.IntConsumer[] pick = new java.util.function.IntConsumer[1];
        pick[0] = i -> {                             // the tabs drawn again with the new one lit, and the part filled
            profileTab = i;
            tabsHolder.removeAllViews();
            tabsHolder.addView(Ui.tabs(c, p, parts, i, pick[0]));
            fill[0].run();
        };
        tabsHolder.addView(Ui.tabs(c, p, parts, profileTab, pick[0]));
        add(tabsHolder, 24);
        add(box, 0);
        if (mine && list.length() == 0) tabsHolder.setVisibility(GONE);     // nothing to switch between yet
        fill[0].run();
        final int gen = generation;
        if (Social.newer(c)) Social.get(c, "/api/people/" + Social.enc(handle) + "/results", (error, json, cached) -> {
            if (gen != generation || error != null || !(json instanceof JSONArray) || ((JSONArray) json).length() == 0) return;
            others[0] = seen((JSONArray) json, "result");
            tabsHolder.setVisibility(VISIBLE);
            parts[1] = "Photos · " + (own + others[0].length());
            pick[0].accept(profileTab);
        });
    }

    /** 6.40: a profile with nothing on it: the shots you have, those with a photo first, one tap from being up. */
    private void firstGuide() {
        Context c = getContext();
        List<Trip.Line> shots = new java.util.ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c)) if (!l.todo && l.timeMs > 0) shots.add(l);
        java.util.Map<String, Integer> photos = new java.util.HashMap<>();
        for (Trip.Line l : shots) photos.put(l.id, Photos.list(c, l.id).size());
        shots.sort((a, b) -> Integer.compare(photos.get(b.id) > 0 ? 1 : 0, photos.get(a.id) > 0 ? 1 : 0));
        if (shots.isEmpty()) {
            emptyState("Your first guide goes here", "Save a shot first. After you take it, publish it from here.", null, null, null);
            return;
        }
        emptyState("Your first guide goes here", "Where you stood, when, and your photo.", "Publish a shot", "Publish a shot: pick one you saved", () -> {
            String[] names = new String[shots.size()];
            for (int i = 0; i < names.length; i++) {
                int n = photos.get(shots.get(i).id);
                names[i] = shots.get(i).name + (n == 0 ? "" : n == 1 ? " · 1 photo" : " · " + n + " photos");
            }
            PickSheet.open((Activity) c, p, "Publish a shot", names, null, -1, i -> host.publishShot(shots.get(i)));
        });
    }

    private void releaseMaps() {
        for (TripMap m : maps) m.release();
        maps.clear();
    }

    /** A profile's Photos: each guide's own photos, three to a row, square, as they come; a tap opens the guide. */
    private void photoGrid(JSONArray list, JSONArray others) {
        Context c = getContext();
        java.util.List<JSONObject> with = new java.util.ArrayList<>();
        for (int i = 0; i < list.length(); i++) if (list.optJSONObject(i).optInt("photos") > 0) with.add(list.optJSONObject(i));
        if (with.isEmpty() && others.length() == 0) {
            add(Ui.note(c, p, Ui.Icon.PHOTO, "No photos yet. A photo added to a shot goes up with its guide."), 12);
            return;
        }
        android.widget.GridLayout grid = new android.widget.GridLayout(c);
        grid.setColumnCount(3);
        add(grid, 12);
        int gap = Ui.dp(c, 3);
        for (JSONObject g : with) {
            for (int n = 1; n <= 3; n++) {
                final int no = n;
                String key = photoKey(g, n);
                java.util.function.Consumer<Bitmap> put = bm -> {
                    if (bm == null) return;
                    OWN.put(key, bm);
                    ImageView iv = new ImageView(c) {
                        @Override protected void onMeasure(int w, int h) {
                            super.onMeasure(w, w);           // square
                        }
                    };
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setBackgroundColor(p.raised);
                    fadeIn(iv, bm);
                    iv.setContentDescription("Photo " + no + " of the guide " + g.optString("title") + ". Opens the guide");
                    iv.setOnClickListener(v -> openGuide(g, false));
                    Ui.pressable(iv);
                    android.widget.GridLayout.LayoutParams l = new android.widget.GridLayout.LayoutParams(
                            android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                            android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
                    l.width = 0;
                    l.setMargins(gap / 2, gap / 2, gap / 2, gap / 2);
                    grid.addView(iv, l);
                };
                Bitmap have = OWN.get(key);
                if (have != null) put.accept(have);
                else Social.guidePhoto(c, g.optString("id"), n, put);
            }
        }
        for (int i = 0; i < others.length(); i++) {              // 6.40: "I shot this": what they took of others' guides
            JSONObject r = others.optJSONObject(i);
            FrameLayout f = new FrameLayout(c) {
                @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }
            };
            f.addView(resultPhoto(r), new FrameLayout.LayoutParams(-1, -1));
            f.setClickable(true);
            Ui.pressable(f);
            Ui.asButton(f);
            f.setContentDescription("Photo of the guide " + r.optString("title") + ". Opens the guide");
            f.setOnClickListener(v -> openGuideById(r.optString("guide")));
            android.widget.GridLayout.LayoutParams l = new android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
            l.width = 0;
            l.setMargins(gap / 2, gap / 2, gap / 2, gap / 2);
            grid.addView(f, l);
        }
    }

    /** A profile's Map: every place they stood for their guides' shots, numbered in their guides' order. */
    private void placesMap(JSONArray list) {
        Context c = getContext();
        java.util.List<TripMap.Stop> stops = new java.util.ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject g = list.optJSONObject(i);
            for (Trip.Line l : FeedMedia.shots(g)) {
                TripMap.Stop same = null;
                for (TripMap.Stop s : stops)
                    if (Astro.distance(s.lat, s.lon, l.youLat, l.youLon) < TripMap.SAME_PLACE_M) same = s;
                if (same == null) {
                    same = new TripMap.Stop(stops.size() + 1, l.youLat, l.youLon, l.subLat, l.subLon);
                    same.open = () -> openGuide(g, false);
                    stops.add(same);
                }
                if (l.moon) same.moon = true;
                else same.sun = true;
            }
        }
        if (stops.isEmpty()) {
            add(Ui.note(c, p, Ui.Icon.LAYERS, "No places yet."), 12);
            return;
        }
        TripMap map = new TripMap(c, p, stops, host::styleMap);
        maps.add(map);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, Ui.dp(c, 320));
        l.topMargin = Ui.dp(c, 12);
        (into != null ? into : body).addView(map, l);
        add(Ui.note(c, p, Ui.Icon.INFO, plural(stops.size(), "place") + " to stand. A number opens its guide."), 8);
    }

    private void heading(String words) {
        TextView h = Ui.text(getContext(), words, 18, 700, p.text);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        add(h, 28);
    }

    /** What a page does with an answer: show it; then, once the answer shown is the server's own, what needs a new one. */
    private interface Fill {
        void show(Object json);
        default void fresh(Object json) {}
    }

    private boolean waiting;         // a page is waiting for a network: it asks again by itself when one comes

    /** {@code fill} puts its views into {@code box}. */
    private void in(LinearLayout box, Runnable fill) {
        LinearLayout was = into;
        into = box;
        try {
            fill.run();
        } finally {
            into = was;
        }
    }

    /**
     * 6.40 (the server sleeps between visits, and People was an empty page for ten seconds): the last answer shows at once,
     * and the new one takes its place when it comes and differs (never under a finger that has scrolled on). With no answer
     * kept: {@code wait} until it comes, "Still loading…" after three seconds, and with no network a page that says so
     * with Try again. {@code main}: the page itself; a part of a page only says it needs a network.
     */
    private void load(String path, boolean open, boolean main, View wait, Fill fill) {
        Context c = getContext();
        LinearLayout slot = new LinearLayout(c);
        slot.setOrientation(LinearLayout.VERTICAL);
        add(slot, 0);
        final int gen = generation;
        final Object old = Social.cached(c, path);
        final String had = old == null ? "" : old.toString();      // (a like pressed meanwhile changes the object itself)
        if (old != null) in(slot, () -> fill.show(old));
        else if (wait != null) slot.addView(wait, margins(16));
        else slot.addView(Ui.text(c, "Loading…", 14, false, p.muted), margins(16));
        Runnable slow = () -> {
            if (gen == generation && old == null) slot.addView(Ui.text(c, "Still loading…", 14, false, p.muted), 0, margins(12));
        };
        if (main) later.postDelayed(slow, 3000);
        Social.get(c, path, (error, json, cached) -> {
            later.removeCallbacks(slow);
            if (gen != generation) return;
            if (json != null && error == null) {
                boolean same = old != null && had.equals(json.toString());
                boolean reading = old != null && scroll.getScrollY() > Math.max(1, scroll.getHeight());
                if (!same && !reading) {
                    slot.removeAllViews();
                    in(slot, () -> fill.show(json));
                }
                in(slot, () -> fill.fresh(reading ? old : json));
                return;
            }
            boolean none = Social.NEEDS_NETWORK.equals(error);
            waiting |= none;
            if (old != null) {
                slot.addView(Ui.note(c, p, Ui.Icon.CLOCK, none ? "No network. This is what you saw last time." : String.valueOf(error)), 0, margins(12));
                return;
            }
            slot.removeAllViews();
            if (main) in(slot, () -> noAnswer(none ? null : error));
            else slot.addView(Ui.note(c, p, Ui.Icon.WARNING, none ? Social.OFFLINE : String.valueOf(error)), margins(12));
        }, open);
    }

    /** No network, or a server that does not answer: a drawn sky, what is wrong, what still works, and Try again. */
    private void noAnswer(String error) {
        Context c = getContext();
        View sky = new View(c);
        sky.setBackground(new FeedMedia.Poster(c, null, ""));
        sky.setClipToOutline(true);
        sky.setOutlineProvider(rounded(16));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 148));
        sl.topMargin = Ui.dp(c, 20);
        into.addView(sky, sl);
        TextView t = Ui.text(c, error == null ? "No network" : "The server did not answer", 20, 700, p.text);
        Ui.asHeading(t);
        add(t, 18);
        add(Ui.text(c, error == null ? "Your shots and plans work without one." : error, 15, 400, p.muted), 4);
        TextView again = Ui.button(c, p, "Try again", true);
        again.setOnClickListener(v -> render());
        add(again, 18);
    }

    /** A network came back: a page that waits for one asks again. */
    void networkBack() { if (waiting) post(this::render); }

    private android.view.ViewOutlineProvider rounded(float dp) {
        final int r = Ui.dp(getContext(), dp);
        return new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        };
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
            if (error != null) host.say(Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : error);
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

    void putAvatar(Uri uri) {
        Context c = getContext();
        host.say("Saving your picture…");
        new Thread(() -> {                                  // read and cut off the main thread
            byte[] jpeg = Social.avatarJpeg(c, uri);
            post(() -> {
                if (jpeg == null) host.say("This photo could not be opened. Choose another.");
                else Social.setAvatar(c, jpeg, then("Your picture is on your profile."));
            });
        }).start();
    }

    /** Your avatar: choose a picture (cut to a square from its middle), or take it off. */
    private void avatarMenu(boolean has) {
        Context c = getContext();
        Runnable choose = () -> host.pickPicture("avatar", this::putAvatar);
        if (!has) {
            choose.run();
            return;
        }
        PickSheet.open((android.app.Activity) c, p, "Your picture", new String[]{"Choose another picture", "Remove it"}, null, -1,
                i -> {
                    if (i == 0) choose.run();
                    else Social.setAvatar(c, null, then("Your picture was removed."));
                });
    }

    private View rule() {
        View v = new View(getContext());
        v.setBackgroundColor(p.line);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(getContext(), 1))));
        return v;
    }

    /** 6.41: what a block does, said once for every place that offers it. */
    private static String blockWords(String handle) {
        return "Block @" + handle + "? You stop following each other, are no longer friends, and no longer see each other's guides.";
    }

    /** Who sees a guide of yours, in the words of the Publish page; Hidden when the server took it out of sight (6.41). */
    private String levelWords(JSONObject g) {
        if ("hidden".equals(g.optString("state"))) return "Hidden";
        String level = g.optString("level");
        return "friends".equals(level) ? "Friends" : "link".equals(level) ? "Only with the link" : "Everyone";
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

    /** 6.40 (a strip of tiles stood over the photos): your gear in a line under your words; it opens the cameras. */
    private View gearLine() {
        Context c = getContext();
        List<Cameras.Camera> cams = Cameras.load(c);
        double lo = Double.MAX_VALUE, hi = 0;
        for (Cameras.Camera cam : cams) {
            lo = Math.min(lo, cam.range()[0]);
            hi = Math.max(hi, cam.range()[1]);
        }
        String words = cams.isEmpty() ? "Add your camera" : (cams.size() == 1 ? cams.get(0).name : cams.size() + " cameras") + " · "
                + (Math.round(lo) == Math.round(hi) ? "" : Math.round(lo) + " to ") + Math.round(hi) + " mm";
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 48));
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, Ui.Icon.CAMERA, p.muted));
        r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
        TextView t = Ui.text(c, words, 14, 600, p.text);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(c, 8));
        r.addView(t, tl);
        ImageView chev = new ImageView(c);
        chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
        r.addView(chev, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
        r.setClickable(true);
        Ui.pressable(r);
        Ui.asButton(r);
        r.setContentDescription("Your gear: " + words);
        r.setOnClickListener(v -> {
            if (cams.isEmpty()) {
                CameraDialog.show(c, p, -1, host::say, this::render);
                return;
            }
            String[] names = new String[cams.size() + 1];
            for (int i = 0; i < cams.size(); i++) names[i] = cams.get(i).name + " · " + cams.get(i).describe();
            names[cams.size()] = "Add a camera";
            PickSheet.open((Activity) c, p, "Your gear", names, null, -1,
                    i -> CameraDialog.show(c, p, i < cams.size() ? i : -1, host::say, this::render));
        });
        return r;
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
        card.addView(banner, new LinearLayout.LayoutParams(-1, Ui.dp(c, 76)));   // 6.40: lower, the work comes sooner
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
            TextView line = Ui.text(c, none ? "Say what you shoot, and where." : bio, 15, 400, none ? p.muted : p.text);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
            ll.topMargin = Ui.dp(c, 10);
            words.addView(line, ll);
        }
        if (me) words.addView(gearLine(), margins(4));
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
        if (!shots.isEmpty()) pr.banner.setBackground(new FeedMedia.Poster(getContext(), shots.get(0), g.optString("city")));
        // 6.31 (critique S-8): the banner is their own work when they have a photo: the most liked guide's first photo
        JSONObject best = null;
        for (int i = 0; i < guides.length(); i++) {
            JSONObject x = guides.optJSONObject(i);
            if (x.optInt("photos") > 0 && (best == null || x.optInt("likes") > best.optInt("likes"))) best = x;
        }
        if (best == null) return;
        final int gen = generation;
        String key = photoKey(best, 1);
        java.util.function.Consumer<Bitmap> put = bm -> {
            if (bm == null || gen != generation) return;
            OWN.put(key, bm);
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            pr.banner.addView(iv, 0, new FrameLayout.LayoutParams(-1, -1));
            fadeIn(iv, bm);
        };
        Bitmap have = OWN.get(key);
        if (have != null) put.accept(have);
        else Social.guidePhoto(getContext(), best.optString("id"), 1, put);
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
            LinearLayout meta = row();                   // 6.41: its name is on the cover, not said again under it
            meta.setPadding(0, Ui.dp(c, 8), 0, 0);
            ImageView heart = new ImageView(c);
            heart.setImageDrawable(Ui.icon(c, Ui.Icon.HEART, g.optBoolean("liked") ? p.accent : p.muted));
            meta.addView(heart, new LinearLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14)));
            TextView m = Ui.text(c, g.optInt("likes") + (mine ? " · " + levelWords(g) : ""), 12, 400, p.muted);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
            ml.setMarginStart(Ui.dp(c, 4));
            meta.addView(m, ml);
            cell.addView(meta);
            cell.setClickable(true);
            Ui.pressable(cell);
            cell.setContentDescription("Open the guide " + g.optString("title"));
            cell.setOnClickListener(v -> {
                openGuide(g, false);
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
        load("/api/me", false, true, null, json -> {
            JSONObject me = (JSONObject) json;
            String handle = me.optString("handle");
            LinearLayout edit = iconKey(Ui.Icon.EDIT, "Edit", "Edit your profile", false, () -> editProfile(me));
            LinearLayout share = iconKey(Ui.Icon.SHARE, "Share", "Share your profile", false, () -> {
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
            numbers(pr, handle, true);
            load("/api/me/guides", false, false, null, j3 -> {
                bannerFrom(pr, (JSONArray) j3);
                profileParts((JSONArray) j3, handle, true);  // 6.31: Guides | Photos | Map
            });
        });
    }

    /** A profile's numbers, when they come (the last ones at once). */
    private void numbers(Profile pr, String handle, boolean me) {
        Context c = getContext();
        final int gen = generation;
        java.util.function.Consumer<Object> put = j -> {
            JSONObject st = j instanceof JSONObject ? ((JSONObject) j).optJSONObject("stats") : null;
            if (st != null) stats(pr, st, me);
        };
        put.accept(Social.cached(c, Social.personPath(handle)));
        Social.profile(c, handle, (error, json, cached) -> { if (gen == generation) put.accept(json); });
    }

    private static String plural(int n, String one) { return n + " " + (n == 1 ? one : one + "s"); }

    private void editProfile(JSONObject me) {
        Context c = getContext();
        LinearLayout w = new LinearLayout(c);
        w.setOrientation(LinearLayout.VERTICAL);
        w.setPadding(Ui.dp(c, 20), Ui.dp(c, 4), Ui.dp(c, 20), 0);
        // 6.32: the handle is checked as it is typed, as at sign-up, and says when it may change again
        HandleField handle = new HandleField(c, p, null).yours(me.optString("handle"), me.optLong("handleNext"));
        EditText name = field(c, "Name", me.optString("name"));
        EditText bio = field(c, "A line about you (160 characters)", me.optString("bio"));
        bio.setSingleLine(false);
        w.addView(name);
        w.addView(handle.view);
        w.addView(bio);
        new android.app.AlertDialog.Builder(c, p.night ? android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK
                : android.app.AlertDialog.THEME_DEVICE_DEFAULT_LIGHT)
                .setTitle("Your profile")
                .setView(w)
                .setPositiveButton("Save", (d, i) -> {
                    String h = handle.handle();
                    String wrong = HandleField.problem(h);
                    if (h.isEmpty() || !wrong.isEmpty()) {
                        host.say(h.isEmpty() ? "A handle cannot be empty: nothing saved." : wrong + " Nothing saved.");
                        return;
                    }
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
        searchBox();
        load("/api/me/network", false, true, null, json -> {
            JSONObject n = (JSONObject) json;
            boolean lonely = size(n, "friends") + size(n, "following") + size(n, "followers") + size(n, "requests_in") + size(n, "requests_out") == 0;
            if (lonely) {
                emptyState("No one here yet", "Search for people above. Follow someone to see their public guides. Friends also see "
                        + "each other's guides for friends.", null, null, null);
                return;
            }
            JSONArray asked = n.optJSONArray("requests_in");
            if (asked != null && asked.length() > 0) requests(asked);
            Relations rel = new Relations(n);
            // 6.30 (critique S-9: Unfriend and Unfollow were the loudest thing on every row): each row's key says where you
            // stand (Friends, Asked, Following); its menu holds the undoing, and Block
            people("Friends", n.optJSONArray("friends"), "No friends yet. Search for people above.", h -> {
                String fh = h.optString("handle");
                person(h, "Friends", "You are friends with @" + fh + ". Tap for more", () -> relationMenu(fh,
                        new String[]{"Unfriend", "Block @" + fh}, () -> Social.unfriend(c, fh, then(null))), null, null, null);
            });
            people("Waiting for an answer", n.optJSONArray("requests_out"), null, h -> {
                String fh = h.optString("handle");
                person(h, "Asked", "You asked @" + fh + " to be friends. Tap for more", () -> relationMenu(fh,
                        new String[]{"Cancel the request", "Block @" + fh}, () -> Social.unfriend(c, fh, then(null))), null, null, null);
            });
            people("Following", n.optJSONArray("following"), "You follow nobody yet.", h -> {
                String fh = h.optString("handle");
                person(h, "Following", "You follow @" + fh + ". Tap for more", () -> relationMenu(fh,
                        new String[]{"Unfollow", "Block @" + fh}, () -> Social.unfollow(c, fh, then(null))), null, null, null);
            });
            // 5.21: a follower you do not follow yet is offered Follow back
            people("Followers", n.optJSONArray("followers"), "Nobody follows you yet.", h -> {
                String fh = h.optString("handle");
                if (rel.following.contains(fh)) person(h, "Following", "You follow @" + fh + ". Tap for more", () -> relationMenu(fh,
                        new String[]{"Unfollow", "Block @" + fh}, () -> Social.unfollow(c, fh, then(null))), null, null, null);
                else person(h, "Follow back", "Follow @" + fh + " back", () -> Social.follow(c, fh, then(null)), null, null, null);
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
                    () -> Social.befriend(c, handle, then(null)),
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
        if (keyName == null) box.addView(new ThreePoints(c, p), new LinearLayout.LayoutParams(Ui.dp(c, 168), Ui.dp(c, 72)));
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
            return following.contains(h) ? () -> Social.unfollow(c, h, then(null)) : () -> Social.follow(c, h, then(null));
        }
        String[] friendKey(String h) {
            if (friends.contains(h)) return new String[]{"Friends", "You are friends with @" + h + ". Tap to unfriend"};
            if (askedOut.contains(h)) return new String[]{"Asked", "You asked @" + h + " to be friends. Tap to cancel"};
            if (askedIn.contains(h)) return new String[]{"Accept", "Accept @" + h + " as a friend"};
            return new String[]{"Ask to be friends", "Ask @" + h + " to be friends"};
        }
        Runnable friendAction(Context c, String h) {
            if (friends.contains(h)) return () -> confirm("Unfriend @" + h + "?", "Unfriend",
                    () -> Social.unfriend(c, h, then(null)));
            if (askedOut.contains(h)) return () -> Social.unfriend(c, h, then(null));
            if (askedIn.contains(h)) return () -> Social.befriend(c, h, then(null));
            return () -> Social.befriend(c, h, then("Asked @" + h + " to be friends: they see it in Friends."));
        }
    }

    /** A relation key's menu: its first item undoes it, the second blocks. */
    private void relationMenu(String handle, String[] items, Runnable undo) {
        Context c = getContext();
        PickSheet.open((Activity) c, p, "@" + handle, items, null, -1, i -> {
            if (i == 0) undo.run();
            else confirm(blockWords(handle), "Block",
                    () -> Social.block(c, handle, then(null)));
        });
    }

    private void confirm(String question, String yes, Runnable go) {
        new android.app.AlertDialog.Builder(getContext(), Ui.dialogTheme(p)).setMessage(question)
                .setPositiveButton(yes, (d, w) -> go.run()).setNegativeButton("Cancel", null).show();
    }

    private void openPerson(JSONObject who) {
        if (who.optString("handle").equals(Social.handle(getContext()))) {     // yourself: your own page
            toTab();
            tab = 0;
            prefs.edit().putInt("people_tab", tab).apply();
        } else {
            cover();
            personOpen = who;
        }
        profileTab = 0;                              // 6.31: a profile opens on its guides
        atTop();
        render();
    }

    /**
     * A person's page (5.10, Ali: "I can't open anyone's profile"): Back, their cover (disc, name, @handle, line, figures),
     * where you stand with them as two keys, then their guides (public, and friends-only once friends), and Block.
     */
    private void renderPerson(JSONObject who) {
        Context c = getContext();
        String handle = who.optString("handle");
        load(Social.personPath(handle), true, true, null, json -> {
            JSONObject pr = (JSONObject) json;
            String name = pr.optString("name", who.optString("name"));
            Relations rel = new Relations(pr.optJSONObject("relation"), handle);
            String[] f = rel.followKey(handle), fr = rel.friendKey(handle);
            boolean following = rel.following.contains(handle);
            // 5.21: Follow is the main key until you follow; then the friend key, when it asks to be accepted
            LinearLayout k1 = iconKey(following ? Ui.Icon.PERSON_CHECK : Ui.Icon.PERSON_ADD, f[0], f[1], !following,
                    () -> account("Make an account to follow", rel.followAction(c, handle)));
            LinearLayout k2 = iconKey(iconFor(fr[0]), fr[0], fr[1],
                    "Accept".equals(fr[0]), () -> account("Make an account to be friends", rel.friendAction(c, handle)));
            Runnable block = () -> account("Make an account to block", () -> confirm(blockWords(handle), "Block", () -> Social.block(c, handle, (er, js, ca) -> {
                if (er != null) host.say(Social.NEEDS_NETWORK.equals(er) ? Social.OFFLINE : er);
                else {
                    host.say("Blocked @" + handle + ".");
                    back();
                    return;
                }
                render();
            })));
            boolean newer = Social.newer(c);                 // 6.40: a server that takes the report of a person
            // 6.43 (a blind run: an icon beside Follow, with no words): asking to be friends is in the ⋯, in words; once asked,
            // or friends, or to be accepted, it is a key again, which says so
            boolean ask = "Ask to be friends".equals(fr[0]);
            LinearLayout more = iconKey(Ui.Icon.MORE, "", "More: " + (ask ? "ask to be friends, " : "") + (newer ? "report or " : "") + "block @" + handle, false, () -> {
                java.util.List<String> names = new java.util.ArrayList<>();
                java.util.List<Runnable> acts = new java.util.ArrayList<>();
                if (ask) { names.add("Ask to be friends"); acts.add(() -> account("Make an account to be friends", rel.friendAction(c, handle))); }
                if (newer) { names.add("Report @" + handle); acts.add(() -> reportThing("person", handle, null)); }
                names.add("Block @" + handle);
                acts.add(block);
                if (acts.size() == 1) block.run();
                else PickSheet.open((Activity) c, p, name, names.toArray(new String[0]), null, -1, i -> acts.get(i).run());
            });
            Profile view = ask ? profile(name, handle, pr.optLong("avatar"), pr.optString("bio"), false, k1, more)
                    : profile(name, handle, pr.optLong("avatar"), pr.optString("bio"), false, k1, k2, more);
            add(view.card, 8);
            rise(view.card, cardsShown++);
            JSONObject st = pr.optJSONObject("stats");
            if (st != null) stats(view, st, false);
            load(Social.personPath(handle) + "/guides", true, false, null, j2 -> {
                bannerFrom(view, (JSONArray) j2);
                profileParts((JSONArray) j2, handle, false); // 6.31: Guides | Photos | Map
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
        f.setHint("People, cities, landmarks");     // 6.40: not people alone
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(0, 0, 0, 0);
        f.setTextSize(16);
        f.setText(query);
        f.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1f);
        fl.setMarginStart(Ui.dp(c, 8));
        search.addView(f, fl);
        Ui.IconButton clear = new Ui.IconButton(c, p, Ui.Icon.CLOSE, "Clear the search").small();
        clear.setVisibility(query.isEmpty() ? INVISIBLE : VISIBLE);
        clear.setOnClickListener(v -> f.setText(""));
        search.addView(clear);
        add(search, 14);
        results = new LinearLayout(c);
        results.setOrientation(LinearLayout.VERTICAL);
        add(results, 0);
        final int at = body.indexOfChild(results);
        // 6.30 (critique S-10: a search needed two characters and a press on Search): the answer comes as you type, a
        // third of a second after the last key, in place of the page under the box (which comes back when it is cleared)
        Runnable go = () -> {
            query = f.getText().toString().trim();
            clear.setVisibility(query.isEmpty() ? INVISIBLE : VISIBLE);
            for (int i = at + 1; i < body.getChildCount(); i++) body.getChildAt(i).setVisibility(query.isEmpty() ? VISIBLE : GONE);
            fillResults();
        };
        f.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence t, int a, int b, int d) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                if (typing != null) later.removeCallbacks(typing);
                if (e.toString().trim().equals(query)) return;
                typing = go;
                later.postDelayed(typing, e.toString().trim().isEmpty() ? 0 : 350);
            }
        });
        f.setOnEditorActionListener((v, action, ev) -> {
            if (typing != null) later.removeCallbacks(typing);
            go.run();
            Ui.hideKeyboard(f);
            return true;
        });
        if (!query.isEmpty()) fillResults();
        else if (searching) Ui.showKeyboard(f);      // 6.31: the title's search key brings the keyboard with the box
        return !query.isEmpty();
    }

    /**
     * The search's answer: people, cities and guides (6.40; it was people alone). A server that searches all three is asked
     * once; from an older one the people come as before, and the cities and guides are those this phone has seen.
     */
    private void fillResults() {
        Context c = getContext();
        LinearLayout box = results;
        if (box == null) return;
        box.removeAllViews();
        if (query.isEmpty()) return;
        if (query.length() < 2) {
            box.addView(Ui.text(c, "Type one more letter.", 14, false, p.muted), margins(10));
            return;
        }
        box.addView(Ui.text(c, "Looking…", 14, false, p.muted), margins(10));
        final String q = query;
        final int gen = generation;
        java.util.function.BooleanSupplier now = () -> gen == generation && q.equals(query) && box == results;
        if (Social.newer(c)) Social.get(c, "/api/search?q=" + android.net.Uri.encode(q), (error, json, cached) -> {
            if (!now.getAsBoolean()) return;
            JSONObject o = json instanceof JSONObject ? (JSONObject) json : new JSONObject();
            JSONArray none = new JSONArray(), pe = o.optJSONArray("people"), ci = o.optJSONArray("cities"), gu = o.optJSONArray("guides");
            showResults(box, q, pe == null ? none : pe, ci == null ? none : ci, gu == null ? none : gu, json == null ? error : null, now);
        });
        else Social.get(c, "/api/cities", (e1, j1, c1) -> Social.search(c, q, (error, json, cached) -> {
            if (!now.getAsBoolean()) return;
            JSONArray cities = new JSONArray(), found = new JSONArray(), all = j1 instanceof JSONArray ? (JSONArray) j1 : new JSONArray();
            String low = q.toLowerCase(java.util.Locale.ROOT);
            for (int i = 0; i < all.length(); i++)
                if (all.optJSONObject(i).optString("name", all.optJSONObject(i).optString("city")).toLowerCase(java.util.Locale.ROOT).contains(low)) cities.put(all.opt(i));
            for (JSONObject g : seenGuides()) if (holds(g, low) && found.length() < 10) found.put(g);
            boolean in = Social.signedIn(c);                    // (an older server finds people for an account only)
            showResults(box, q, json instanceof JSONArray ? (JSONArray) json : new JSONArray(), cities, found, in && error != null ? error : null, now);
        }), true);
    }

    /** The guides this phone has from Explore and the feed, each once. */
    private List<JSONObject> seenGuides() {
        java.util.Map<String, JSONObject> all = new java.util.LinkedHashMap<>();
        for (boolean ex : new boolean[]{true, false}) {
            Object o = Social.cached(getContext(), Social.feedPath(ex, null));
            if (o instanceof JSONArray) for (int i = 0; i < ((JSONArray) o).length(); i++) {
                JSONObject g = ((JSONArray) o).optJSONObject(i);
                all.put(g.optString("id"), g);
            }
        }
        return new java.util.ArrayList<>(all.values());
    }

    private static boolean holds(JSONObject g, String low) {
        StringBuilder all = new StringBuilder(g.optString("title")).append(' ').append(g.optString("city"));
        JSONArray s = g.optJSONArray("shots");
        for (int i = 0; s != null && i < s.length(); i++) all.append(' ').append(s.optJSONObject(i).optString("name"));
        return all.toString().toLowerCase(java.util.Locale.ROOT).contains(low);
    }

    private void showResults(LinearLayout box, String q, JSONArray who, JSONArray cities, JSONArray found, String error,
            java.util.function.BooleanSupplier now) {
        Context c = getContext();
        Runnable fill = () -> in(box, () -> {
            box.removeAllViews();
            if (error != null) add(Ui.note(c, p, Ui.Icon.WARNING, Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : error), 10);
            else if (who.length() + cities.length() + found.length() == 0) add(Ui.text(c, "Nothing found for “" + q + "”.", 14, false, p.muted), 10);
            JSONArray guides = seen(found, "guide");
            if (cities.length() > 0) heading("Cities");
            for (int i = 0; i < cities.length(); i++) {
                JSONObject ct = cities.optJSONObject(i);
                String name = ct.optString("name", ct.optString("city"));
                add(resultRow(Ui.Icon.GLOBE, null, name, plural(ct.optInt("guides"), "guide"), "Open the guides of " + name, () -> {
                    query = "";
                    searching = false;
                    tab = 2;
                    cityOpen = ct.optString("slug");
                    cityName = name;
                    atTop();
                    render();
                }), 4);
            }
            if (guides.length() > 0) heading("Guides");
            for (int i = 0; i < guides.length(); i++) {
                JSONObject g = guides.optJSONObject(i);
                String by = g.optString("author"), city = g.optString("city");
                add(resultRow(Ui.Icon.PHOTO, g.optInt("photos") > 0 ? photoSquare(g.optString("id"), 1, 8) : null, Trip.shownName(g.optString("title")),
                        by + (by.isEmpty() || city.isEmpty() ? "" : " · ") + city, "Open the guide " + g.optString("title"), () -> openGuide(g, false)), 4);
            }
        });
        if (who.length() == 0) {
            fill.run();
            return;
        }
        // 5.10 (Ali): each row says where you stand with them (Following, Asked, Friends), from your network
        Social.network(c, (e2, j2, c2) -> {
            if (!now.getAsBoolean()) return;
            Relations rel = new Relations(j2 instanceof JSONObject ? (JSONObject) j2 : null);
            fill.run();
            LinearLayout people = new LinearLayout(c);
            people.setOrientation(LinearLayout.VERTICAL);
            in(people, () -> {
                heading("People");
                for (int i = 0; i < who.length(); i++) {
                    JSONObject h = who.optJSONObject(i);
                    String handle = h.optString("handle");
                    String[] fk = rel.followKey(handle);
                    people.addView(personRow(h, fk[0], fk[1], () -> account("Make an account to follow", rel.followAction(c, handle)), null, null, null));
                    people.addView(rule());
                }
            });
            box.addView(people, 0);
        });
    }

    /** A city or a guide in the search's answer. */
    private View resultRow(Ui.Icon icon, View photo, String name, String line, String description, Runnable go) {
        Context c = getContext();
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 64));
        FrameLayout f = new FrameLayout(c);
        f.setBackground(Ui.shape(c, p.raised, 0, 8, false));
        if (photo == null) {
            ImageView ic = new ImageView(c);
            ic.setImageDrawable(Ui.icon(c, icon, p.muted));
            f.addView(ic, new FrameLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22), Gravity.CENTER));
        } else f.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        r.addView(f, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 2; i++) {
            TextView t = Ui.text(c, i == 0 ? name : line, i == 0 ? 16 : 14, i == 0 ? 600 : 400, i == 0 ? p.text : p.muted);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(t);
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        r.setClickable(true);
        Ui.pressable(r);
        Ui.asButton(r);
        r.setContentDescription(description);
        r.setOnClickListener(v -> go.run());
        return r;
    }

    private LinearLayout.LayoutParams margins(int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Ui.dp(getContext(), topDp);
        return l;
    }

    private void renderFind() {
        Context c = getContext();
        if (!top() || searching || !query.isEmpty()) searchBox();   // 6.31, at the top: behind the title's search key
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
            guides(Social.cityPath(cityOpen), "No public guides here yet.");
            return;
        }
        boolean in = Social.signedIn(c);
        final boolean all = explore || !in;
        // 6.30 (critique S-2: a new account's feed was empty): Following, or Explore, everyone's newest public guides
        if (in) add(Ui.segmented(c, p, new String[]{"Following", "Explore"}, explore ? 1 : 0, i -> {
            if ((i == 1) == explore) return;
            explore = i == 1;
            prefs.edit().putBoolean("people_explore", explore).apply();
            render();
        }), 12);
        else add(Ui.text(c, "Guides from photographers: where they stood, and when.", 15, 400, p.muted), 2);
        // 6.40: one strip at most before the first post: near you in Explore (6.31: the light this week in Following)
        LinearLayout strip = new LinearLayout(c);
        strip.setOrientation(LinearLayout.VERTICAL);
        add(strip, 0);
        load(Social.feedPath(all, null), all, true, skeletons(), new Fill() {
            @Override public void show(Object json) {
                JSONArray feed = (JSONArray) json;
                if (all) posts(others(feed), true);
                else if (feed.length() == 0) quiet();
                else {
                    showGuides(feed, "");
                    if (feed.length() < 20) cities();   // a feed with more pages keeps its foot for them
                }
            }
            @Override public void fresh(Object json) {
                if (all) openWith(strip, (JSONArray) json);
                else lightThisWeek(strip, (JSONArray) json);
                pageOn((JSONArray) json);
            }
        });
    }

    /** 6.40: nobody followed yet: a few people to follow, then everyone's newest. */
    private void quiet() {
        LinearLayout start = new LinearLayout(getContext());
        start.setOrientation(LinearLayout.VERTICAL);
        add(start, 0);
        load(Social.feedPath(true, null), true, true, skeletons(), json -> {
            JSONArray l = others((JSONArray) json);
            peopleToFollow(start, l);
            heading(Ui.Icon.GLOBE, "Newest from everyone", null);
            posts(l, false);
        });
    }

    /** Explore's posts: those with photos of their own first (as they came, else), the cities after the third. */
    private void posts(JSONArray list, boolean withCities) {
        if (list.length() == 0) {
            add(Ui.text(getContext(), "No guides from others yet. Publish a shot: yours is the first.", 15, 400, p.muted), 16);
            return;
        }
        int n = 0;
        for (int pass = 0; pass < 2; pass++)
            for (int i = 0; i < list.length(); i++) {
                JSONObject g = list.optJSONObject(i);
                if (g.optInt("photos") > 0 != (pass == 0)) continue;
                guide(g, false);
                if (++n == Math.min(3, list.length()) && withCities) cities();
            }
    }

    /** Without your own: you know those. */
    private JSONArray others(JSONArray feed) {
        String me = Social.handle(getContext());
        JSONArray out = new JSONArray();
        for (int i = 0; i < feed.length(); i++)
            if (me.isEmpty() || !feed.optJSONObject(i).optString("authorHandle").equals(me)) out.put(feed.optJSONObject(i));
        return seen(out, "guide");
    }

    // ---- 6.31: pages, pull to refresh, skeletons, the light this week ----

    private JSONObject lastShown;        // the last guide of the feed shown: the next page starts after it
    private boolean moreToCome, gettingMore;
    private View pageFoot;

    /** After a page of the feed: when it was full, the next comes as the page's foot scrolls into sight. */
    private void pageOn(JSONArray feed) {
        if (feed.length() == 0) return;
        lastShown = feed.optJSONObject(feed.length() - 1);
        moreToCome = feed.length() >= 20;
        if (!moreToCome) return;
        pageFoot = skeletons();
        add(pageFoot, 16);
        body.post(this::maybeMore);
    }

    /** Called as the page scrolls: the next page when its foot is near. */
    private void maybeMore() {
        if (!moreToCome || gettingMore || pageFoot == null || !(pageFoot.getParent() instanceof LinearLayout)) return;
        final LinearLayout list = (LinearLayout) pageFoot.getParent();
        if (list.getTop() + pageFoot.getTop() - scroll.getScrollY() > scroll.getHeight() + Ui.dp(getContext(), 600)) return;
        gettingMore = true;
        final int gen = generation;
        final View foot = pageFoot;
        Social.get(getContext(), Social.feedPath(explore || !Social.signedIn(getContext()), lastShown), (error, json, cached) -> {
            gettingMore = false;
            if (gen != generation || pageFoot != foot) return;
            list.removeView(foot);
            pageFoot = null;
            in(list, () -> {
                if (!(json instanceof JSONArray) || cached) {
                    moreToCome = false;
                    if (error != null) add(Ui.note(getContext(), p, Ui.Icon.WARNING, Social.NEEDS_NETWORK.equals(error)
                            ? "More needs a network." : error), 12);
                    return;
                }
                JSONArray more = (JSONArray) json, show = explore ? others(more) : more;
                int before = cardsShown;
                cardsShown = 6;                          // a page further down comes without the stagger
                for (int i = 0; i < show.length(); i++) guide(show.optJSONObject(i), false);
                cardsShown = Math.max(before, cardsShown);
                if (more.length() == 0) moreToCome = false;
                else pageOn(more);
                if (!moreToCome) {
                    TextView end = Ui.text(getContext(), explore || !Social.signedIn(getContext()) ? "That is every public guide." : "You are up to date.", 13, false, p.muted);
                    end.setGravity(Gravity.CENTER);
                    add(end, 20);
                }
            });
        }, explore || !Social.signedIn(getContext()));
    }

    /** Two posts drawn as grey shapes: the author's disc and two lines, the picture, a line under it; they breathe. */
    private View skeletons() {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        box.setContentDescription("Loading guides");
        int grey = p.raised;
        for (int k = 0; k < 2; k++) {
            LinearLayout head = row();
            head.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 10));
            View disc = new View(c);
            disc.setBackground(Ui.shape(c, grey, 0, 99, false));
            head.addView(disc, new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));
            LinearLayout lines = new LinearLayout(c);
            lines.setOrientation(LinearLayout.VERTICAL);
            View a = new View(c), b = new View(c);
            a.setBackground(Ui.shape(c, grey, 0, 6, false));
            b.setBackground(Ui.shape(c, grey, 0, 6, false));
            lines.addView(a, new LinearLayout.LayoutParams(Ui.dp(c, 140), Ui.dp(c, 12)));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 10));
            bl.topMargin = Ui.dp(c, 8);
            lines.addView(b, bl);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.setMarginStart(Ui.dp(c, 10));
            head.addView(lines, ll);
            box.addView(head);
            View pic = new View(c) {
                @Override protected void onMeasure(int w, int h) {
                    int width = MeasureSpec.getSize(w);
                    setMeasuredDimension(width, Math.max(Ui.dp(c, 148), Math.min(Ui.dp(c, 200), width / 2)));
                }
            };
            pic.setBackground(Ui.shape(c, grey, 0, 12, false));
            box.addView(pic, new LinearLayout.LayoutParams(-1, -2));
            View line = new View(c);
            line.setBackground(Ui.shape(c, grey, 0, 6, false));
            LinearLayout.LayoutParams lnl = new LinearLayout.LayoutParams(Ui.dp(c, 180), Ui.dp(c, 12));
            lnl.topMargin = Ui.dp(c, 12);
            lnl.bottomMargin = Ui.dp(c, 16);
            box.addView(line, lnl);
        }
        if (Reveal.motion(c)) {
            android.animation.ObjectAnimator breathe = android.animation.ObjectAnimator.ofFloat(box, View.ALPHA, 1f, 0.45f);
            breathe.setDuration(900);
            breathe.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            breathe.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            breathe.setInterpolator(Ui.EASE_OUT);
            box.addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) { breathe.start(); }
                @Override public void onViewDetachedFromWindow(View v) { breathe.cancel(); }
            });
        }
        return box;
    }

    /**
     * 6.31 (critique S-14, the reason to open the feed no other app has): the guides shown whose light comes back in the
     * next seven days, each shot on its next day with the same picture (Reschedule), soonest first, as a strip of cards:
     * the landmark, the day and the time, the side of the day; a tap opens its guide. Worked out off the main thread.
     */
    private void lightThisWeek(LinearLayout box, JSONArray feed) {
        Context c = getContext();
        final int gen = generation;
        java.util.List<JSONObject> guides = new java.util.ArrayList<>();
        for (int i = 0; i < feed.length() && guides.size() < 20; i++) guides.add(feed.optJSONObject(i));
        new Thread(() -> {
            long now = System.currentTimeMillis(), week = now + 7 * 86_400_000L;
            java.util.List<Object[]> found = new java.util.ArrayList<>();     // {guide, line at its next day}
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (JSONObject g : guides) {
                for (Trip.Line l : FeedMedia.shots(g)) {
                    if (gen != generation) return;
                    String key = Math.round(l.subLat * 2000) + ":" + Math.round(l.subLon * 2000) + ":" + l.moon;
                    if (seen.contains(key)) continue;
                    Trip.Line next = null;
                    if (l.timeMs > now && l.timeMs < week) next = l;
                    else if (l.timeMs > 0 && l.timeMs <= now) {
                        try {
                            for (Reschedule.Option o : Reschedule.options(l, now, 7, 0, 0))
                                if (o.timeMs > now) {
                                    next = Reschedule.moved(l, o);
                                    break;
                                }
                        } catch (RuntimeException ignored) {
                        }
                    }
                    if (next == null) continue;
                    seen.add(key);
                    found.add(new Object[]{g, next});
                }
            }
            found.sort((a, b) -> Long.compare(((Trip.Line) a[1]).timeMs, ((Trip.Line) b[1]).timeMs));
            post(() -> {
                if (gen != generation || found.isEmpty() || box.getParent() == null) return;
                in(box, () -> {
                    heading(Ui.Icon.SUN, "Light this week", null);
                    add(Ui.text(c, "When the light is back at these guides.", 14, 400, p.muted), 2);
                    android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(c);
                    strip.setHorizontalScrollBarEnabled(false);
                    LinearLayout tiles = row();
                    tiles.setGravity(Gravity.TOP);
                    strip.addView(tiles);
                    for (int i = 0; i < Math.min(8, found.size()); i++) {
                        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, 132));
                        if (i > 0) l.setMarginStart(Ui.dp(c, 10));
                        tiles.addView(weekTile((JSONObject) found.get(i)[0], (Trip.Line) found.get(i)[1]), l);
                    }
                    add(strip, 10);
                    rise(strip, 0);
                });
            });
        }).start();
    }

    /** One card of the light this week: the landmark, "Friday · 5:42 PM", the side of the day. */
    private View weekTile(JSONObject g, Trip.Line l) {
        Context c = getContext();
        TimeZone tz = Zones.of(c, l.subLat, l.subLon);
        double[] a = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
        double[] b = l.moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
        String name = l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : Trip.shownName(g.optString("title"));
        return tile(g, 0, l, g.optString("city"), name, Fmt.day(c, l.timeMs, tz) + " · " + Fmt.time(c, l.timeMs, tz),
                Fmt.side(l.moon, b[1] > a[1], a[1]), ". Opens the guide", () -> openGuide(g, false));
    }

    /** A strip's card: the guide's photo when it has one, else the moment drawn; a name and two lines on its foot. */
    private View tile(JSONObject g, int photos, Trip.Line l, String city, String name, String second, String third, String says, Runnable go) {
        Context c = getContext();
        FrameLayout f = new FrameLayout(c);
        f.setBackground(new FeedMedia.Poster(c, l, city));
        f.setClipToOutline(true);
        f.setOutlineProvider(rounded(16));
        if (photos > 0) {
            ImageView iv = photoSquare(g.optString("id"), 1, 0);
            iv.setBackground(null);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        }
        View shade = new View(c);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xCC000000, 0x33000000, 0x00000000}));
        f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 10));
        TextView n = Ui.text(c, name, 15, 700, 0xFFFFFFFF);
        n.setShadowLayer(Ui.dp(c, 3), 0, Ui.dp(c, 1), 0x99000000);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(n);
        for (String s : new String[]{second, third}) {
            if (s.isEmpty()) continue;
            TextView t = Ui.text(c, s, 13, 600, 0xF2FFFFFF);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(t);
        }
        f.addView(words, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        f.setClickable(true);
        Ui.pressable(f);
        Ui.asButton(f);
        f.setContentDescription(name + (second.isEmpty() ? "" : ", " + second) + (third.isEmpty() ? "" : ", " + third) + says);
        f.setOnClickListener(v -> go.run());
        return f;
    }

    private void guides(String path, String empty) {
        load(path, true, true, skeletons(), json -> showGuides((JSONArray) json, empty));
    }

    private void showGuides(JSONArray list, String empty) {
        list = seen(list, "guide");
        if (list.length() == 0) add(Ui.text(getContext(), empty, 14, false, p.muted), 6);
        for (int i = 0; i < list.length(); i++) guide(list.optJSONObject(i), false);
    }

    private void cities() {
        load("/api/cities", true, false, new View(getContext()), json -> {
            if (((JSONArray) json).length() == 0) return;
            heading(Ui.Icon.GLOBE, "Cities", null);
            citiesStrip((JSONArray) json);
        });
    }

    private void citiesStrip(JSONArray list) {
        Context c = getContext();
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

    private final java.util.HashMap<String, LikeKey> likeKeys = new java.util.HashMap<>();

    private LinearLayout likeKey(JSONObject g) {
        LikeKey k = new LikeKey(g);
        likeKeys.put(g.optString("id"), k);
        return k;
    }

    /** The like, on the key that shows the guide now (making an account draws the page again). */
    private void likeNow(JSONObject g) {
        LikeKey k = likeKeys.get(g.optString("id"));
        if (k != null) k.toggle();
    }

    /**
     * The like key: a heart and the count. 6.30 (critique S-3): it flips at the tap (filled in the accent, a small pop,
     * the count ticks) and goes back only if the server says no; your own guide's likes are a count (5.10).
     */
    private final class LikeKey extends LinearLayout {
        private final JSONObject g;
        private final ImageView heart;
        private final TextView count;
        private final boolean mine;
        private boolean busy;

        LikeKey(JSONObject g) {
            super(PeopleScreen.this.getContext());
            this.g = g;
            Context c = getContext();
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(Ui.dp(c, 48));
            setMinimumWidth(Ui.dp(c, 48));
            setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
            mine = g.optString("authorHandle").equals(Social.handle(c));
            heart = new ImageView(c);
            count = Ui.text(c, "", 14, 600, p.text);
            addView(heart, new LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            LayoutParams cl = new LayoutParams(-2, -2);
            cl.setMarginStart(Ui.dp(c, 6));
            addView(count, cl);
            paint();
            if (mine) return;
            setClickable(true);
            Ui.pressable(this);
            Ui.asButton(this);
            setOnClickListener(v -> {
                account("Make an account to like it", () -> likeNow(g));
            });
        }

        void paint() {
            Context c = getContext();
            boolean on = g.optBoolean("liked");
            int n = g.optInt("likes");
            heart.setImageDrawable(Ui.icon(c, on ? Ui.Icon.HEART_ON : Ui.Icon.HEART, on ? p.accent : p.text));
            count.setText(n == 0 ? "" : String.valueOf(n));
            count.setVisibility(n == 0 ? GONE : VISIBLE);
            setContentDescription(mine ? plural(n, "like")
                    : (on ? "Unlike" : "Like") + " the guide " + g.optString("title") + ", " + plural(n, "like"));
        }

        void toggle() {
            // a tap while the last one is on its way is kept: what the heart shows is sent once that answer comes
            boolean was = g.optBoolean("liked");
            set(!was, Math.max(0, g.optInt("likes") + (was ? -1 : 1)));
            paint();
            if (!was && Reveal.motion(getContext())) {
                heart.setScaleX(0.7f);
                heart.setScaleY(0.7f);
                heart.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).setInterpolator(Ui.EASE_OUT)
                        .withEndAction(() -> heart.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
            }
            if (!busy) send(was, g.optInt("likes") + (was ? 1 : -1));
        }

        /** Sends what the heart shows; {@code beforeLiked} and {@code beforeCount}: what to go back to if it fails. */
        private void send(boolean beforeLiked, int beforeCount) {
            busy = true;
            boolean want = g.optBoolean("liked");
            Social.Answer done = (error, json, cached) -> {
                busy = false;
                if (error != null) {
                    set(beforeLiked, Math.max(0, beforeCount));
                    paint();
                    host.say(Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : error);
                    return;
                }
                boolean now = json instanceof JSONObject ? ((JSONObject) json).optBoolean("liked") : want;
                int count = json instanceof JSONObject ? ((JSONObject) json).optInt("likes") : g.optInt("likes");
                if (g.optBoolean("liked") != now) send(now, count);       // tapped again meanwhile: send that too
                else {
                    set(now, count);
                    paint();
                }
            };
            if (want) Social.like(getContext(), g.optString("id"), 0, done);
            else Social.unlike(getContext(), g.optString("id"), 0, done);
        }

        private void set(boolean liked, int likes) {
            try {
                g.put("liked", liked);
                g.put("likes", likes);
            } catch (org.json.JSONException ignored) {
            }
        }
    }

    /** The comment key: a bubble and how many; in a list it opens the guide at its comments, on the guide it scrolls there. */
    private View commentKey(JSONObject g, boolean whole) {
        Context c = getContext();
        LinearLayout k = row();
        k.setMinimumHeight(Ui.dp(c, 48));
        k.setMinimumWidth(Ui.dp(c, 48));
        k.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, Ui.Icon.COMMENT, p.text));
        k.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
        int n = g.optInt("comments");
        if (n > 0) {
            TextView t = Ui.text(c, String.valueOf(n), 14, 600, p.text);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.setMarginStart(Ui.dp(c, 6));
            k.addView(t, tl);
        }
        k.setClickable(true);
        Ui.pressable(k);
        Ui.asButton(k);
        k.setContentDescription(n == 0 ? "Comment on " + g.optString("title") : plural(n, "comment") + ": open them");
        k.setOnClickListener(v -> {
            if (whole) scrollToComments();
            else openGuide(g, true);
        });
        return k;
    }

    private View actionIcon(Ui.Icon icon, String description, Runnable go) {
        Context c = getContext();
        FrameLayout k = new FrameLayout(c);
        k.setMinimumHeight(Ui.dp(c, 48));
        k.setMinimumWidth(Ui.dp(c, 44));
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Ui.icon(c, icon, p.text));
        k.addView(ic, new FrameLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22), Gravity.CENTER));
        k.setClickable(true);
        Ui.pressable(k);
        Ui.asButton(k);
        k.setContentDescription(description);
        k.setOnClickListener(v -> go.run());
        return k;
    }

    /** 6.40: a guide goes out as its link, or as a picture that says who shot it (a story's shape). */
    private void shareGuide(JSONObject g) {
        Context c = getContext();
        String url = g.optString("url");
        if ("friends".equals(g.optString("level")) || url.isEmpty()) {
            host.say("Only friends can see this guide, so it has no link to share.");
            return;
        }
        String words = g.optString("title") + " on SunWhere: " + url;
        List<Trip.Line> shots = FeedMedia.shots(g);
        PickSheet.open((Activity) c, p, "Share the guide", shots.isEmpty() ? new String[]{"Send the link"} : new String[]{"Send the link", "Share as a picture"},
                null, -1, i -> {
            if (i == 0) {
                try {
                    c.startActivity(Ui.chooser(c, new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, words),
                            "Share the guide").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (android.content.ActivityNotFoundException e) {
                    host.say("No app on this phone can share text.");
                }
                return;
            }
            Bitmap have = OWN.get(photoKey(g, 1));
            if (have != null || g.optInt("photos") == 0) sendCard(g, shots.get(0), have, words);
            else Social.guidePhoto(c, g.optString("id"), 1, bm -> sendCard(g, shots.get(0), bm, words));
        });
    }

    private void sendCard(JSONObject g, Trip.Line shot, Bitmap photo, String words) {
        Activity a = (Activity) getContext();
        ShareCard.Data d = guideCard(a, g, shot, photo);
        new CardSheet(a, p, shape -> ShareCard.shot(a, d, shape), words,
                () -> host.say("The picture could not be made or sent from this phone.")).show();
    }

    /** The guide's card: its title, its first shot's moment and photo, and who shot it. */
    static ShareCard.Data guideCard(Context c, JSONObject g, Trip.Line shot, Bitmap photo) {
        ShareCard.Data d = new ShareCard.Data();
        d.title = Trip.shownName(g.optString("title"));
        d.city = g.optString("city").isEmpty() ? null : g.optString("city");
        d.photo = photo;
        d.by = g.optString("authorHandle").isEmpty() ? null : "@" + g.optString("authorHandle");
        ShareCard.fill(c, d, shot, Zones.of(c, shot.subLat, shot.subLon));
        return d;
    }

    /** 6.30 (critique S-11: a post needs a way to report it): Copy the link, Report, Block its author. */
    private void postMenu(JSONObject g) {
        Context c = getContext();
        String handle = g.optString("authorHandle");
        boolean web = !"friends".equals(g.optString("level"));
        java.util.List<String> items = new java.util.ArrayList<>();
        boolean mine = handle.equals(Social.handle(c));
        if (mine) items.add("Edit or take down");
        if (web) items.add("Copy the link");
        if (!mine) items.add("Report this guide");
        if (!mine && !handle.isEmpty()) items.add("Block @" + handle);
        PickSheet.open((Activity) c, p, Trip.shownName(g.optString("title")), items.toArray(new String[0]), null, -1, i -> {
            String it = items.get(i);
            if (it.startsWith("Copy")) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("SunWhere guide", g.optString("url")));
                host.say("Link copied.");
            } else if (it.startsWith("Edit")) host.editGuide(g);
            else if (it.startsWith("Report")) reportThing("guide", g.optString("id"), () -> { if (guideOpen == g) back(); });
            else account("Make an account to block", () -> confirm(blockWords(handle),
                    "Block", () -> Social.block(c, handle, (er, js, ca) -> {
                        if (er != null) host.say(Social.NEEDS_NETWORK.equals(er) ? Social.OFFLINE : er);
                        else {
                            host.say("Blocked @" + handle + ".");
                            if (guideOpen != null) {
                                back();
                                return;
                            }
                        }
                        render();
                    })));
        });
    }


    private View commentsHead;

    private void scrollToComments() {
        if (commentsHead == null) return;
        scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, commentsHead.getTop() - Ui.dp(getContext(), 12))));
    }

    /**
     * One guide in a list, as a feed's card (5.16, owner: "revamp the whole page, like a social app, feed like cards"): who
     * made it and where, at the top; the picture the phone draws from its shots ({@link FeedMedia}: the landmarks' photos,
     * the moment written on them); then the like key, the title and its words. Each thing said once; the server's old card
     * is not used. A tap opens it here (5.4); a tap on its author opens their page (5.10).
     */
    private void guide(JSONObject g, boolean mine) {
        Context c = getContext();
        // 6.30 (critique: a card inside a card): a post is the author, the cover edge to edge, the actions, its words;
        // posts are parted by a hairline, as a feed's are
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        Runnable open = () -> openGuide(g, false);
        card.addView(byline(g, mine, 36));
        card.addView(tappableCover(g, open));
        card.addView(caption(g, mine, false));
        if (cardsShown > 0 || body.getChildCount() > 2) add(rule(), 12);
        add(card, 4);
        rise(card, cardsShown++);
    }

    private void openGuide(JSONObject g, boolean comments) {
        cover();
        guideOpen = g;
        toComments = comments;
        atTop();
        render();
    }

    /** 6.40: a guide by its id (a link, See it after publishing, an activity's row): asked for, then opened. */
    void openGuideById(String id) { openGuideById(id, false); }

    /** 6.40: something of yours went up, changed or came down: the page under it says so. */
    void published() {
        final JSONObject was = guideOpen;
        if (was == null) {
            render();
            return;
        }
        Social.guide(getContext(), was.optString("id"), (error, json, cached) -> {
            if (guideOpen != was || cached || Social.NEEDS_NETWORK.equals(error)) return;
            if (json instanceof JSONObject) {
                guideOpen = (JSONObject) json;
                render();
            } else back();                                     // it is down
        });
    }

    /** 6.40: a person by their handle: a link to their page. */
    void openPersonBy(String handle) {
        try {
            openPerson(new JSONObject().put("handle", handle).put("name", handle));
        } catch (org.json.JSONException ignored) {
        }
    }

    private void openGuideById(String id, boolean comments) {
        Social.guide(getContext(), id, (error, json, cached) -> {
            if (json instanceof JSONObject) openGuide((JSONObject) json, comments);
            else host.say(Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : "That guide is gone.");
        });
    }

    /**
     * 6.30: the cover answers a tap (opens the guide, or nothing when it is open) and a double tap (likes it, a heart
     * bursting where the finger is), as a feed's picture does. Your own guide's double tap only opens nothing.
     */
    private View tappableCover(JSONObject g, Runnable open) {
        Context c = getContext();
        android.view.GestureDetector[] gesture = new android.view.GestureDetector[1];
        // 6.31: the gestures are read before the photos' pager takes the finger, so a tap and a double tap still work on it
        FrameLayout f = new FrameLayout(c) {
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
                if (gesture[0] != null) gesture[0].onTouchEvent(e);
                super.dispatchTouchEvent(e);
                return true;
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent e) { return true; }
        };
        // 6.31 (owner: "show photos first when a guide has them"; critique S-1): the author's own photos lead, swiped
        // through; with none, the drawn cover (5.23)
        f.addView(g.optInt("photos") > 0 ? photosFirst(g, f) : guideCover(g, false), new FrameLayout.LayoutParams(-1, -2));
        boolean mine = g.optString("authorHandle").equals(Social.handle(c));
        android.view.GestureDetector gd = new android.view.GestureDetector(c, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                if (open != null) open.run();
                return true;
            }
            @Override public boolean onDoubleTap(android.view.MotionEvent e) {
                if (mine) return true;
                if (!Social.signedIn(c)) {
                    account("Make an account to like it", () -> likeNow(g));
                    return true;
                }
                burst(f, e.getX(), e.getY());
                LikeKey k = likeKeys.get(g.optString("id"));
                if (k != null && !g.optBoolean("liked")) k.toggle();
                return true;
            }
        });
        gesture[0] = gd;
        f.setClickable(true);
        f.setContentDescription((open != null ? "Open the guide " : "The guide ") + g.optString("title"));
        if (open != null) f.setOnClickListener(v -> open.run());       // TalkBack's double tap is a click
        return f;
    }

    /**
     * 6.31 (critique S-1): a guide's own photos, as a feed shows them: 4:5 (never taller than 62% of the window), swiped
     * one to the next, dots under them, and on each the shot it was taken for ("Kingdom Centre · 5:42 PM · Sunset"). Until
     * they come, the moment drawn; when none comes (no network), the drawn cover in its place.
     */
    private View photosFirst(JSONObject g, FrameLayout holder) {
        Context c = getContext();
        String id = g.optString("id");
        PhotoPager pager = new PhotoPager(c);
        List<Trip.Line> shots = FeedMedia.shots(g);
        pager.placeholder(new FeedMedia.Poster(c, shots.isEmpty() ? null : shots.get(0), g.optString("city")));
        Bitmap[] got = new Bitmap[3];
        int[] answered = {0};
        for (int n = 1; n <= 3; n++) {
            final int no = n;
            java.util.function.Consumer<Bitmap> one = bm -> {
                got[no - 1] = bm;
                if (bm != null) OWN.put(photoKey(g, no), bm);
                if (++answered[0] < 3) return;
                java.util.List<Bitmap> pics = new java.util.ArrayList<>();
                java.util.List<String> tags = new java.util.ArrayList<>();
                for (int i = 0; i < 3; i++) if (got[i] != null) {
                    pics.add(got[i]);
                    tags.add(photoTag(g, i + 1));
                }
                if (pics.isEmpty()) {                   // none came: the drawn cover, as a guide without photos
                    int at = holder.indexOfChild(pager);
                    if (at >= 0) {
                        holder.removeView(pager);
                        holder.addView(guideCover(g, false), at, new FrameLayout.LayoutParams(-1, -2));
                    }
                    return;
                }
                pager.show(pics, tags, g.optString("authorHandle").equals(Social.handle(c)) ? "Your photo"
                        : "Photo by @" + g.optString("authorHandle"));
            };
            Bitmap have = OWN.get(photoKey(g, n));
            if (have != null) one.accept(have);
            else Social.guidePhoto(c, id, n, one);
        }
        pager.setContentDescription(g.optString("title") + ", " + plural(Math.max(1, g.optInt("photos")), "photo"));
        return pager;
    }

    /** The words on a photo: the shot it was taken for, its time and side of the day; else the guide's first moment. */
    private String photoTag(JSONObject g, int n) {
        Context c = getContext();
        JSONArray a = g.optJSONArray("shots");
        JSONObject shot = null;
        if (a != null) for (int i = 0; i < a.length() && shot == null; i++)
            if (a.optJSONObject(i).optInt("photo") == n) shot = a.optJSONObject(i);
        if (shot == null && a != null && a.length() > 0) shot = a.optJSONObject(0);
        if (shot == null) return "";
        Trip.Line l = ShotLink.decode(shot.optString("code"));
        String name = l != null && l.subjectName != null && !l.subjectName.isEmpty() ? l.subjectName : shot.optString("name");
        if (l == null || l.timeMs <= 0) return name;
        TimeZone tz = Zones.of(c, l.subLat, l.subLon);
        double[] x = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
        double[] y = l.moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
        return (name.isEmpty() ? "" : name + " · ") + Fmt.time(c, l.timeMs, tz) + " · " + Fmt.side(l.moon, y[1] > x[1], x[1]);
    }

    /**
     * 6.31: photos side by side, one to the width, swiped one to the next (a fling or a drag past a third goes on), dots
     * under them, each photo's words in its lower left and whose it is in its upper right.
     */
    final class PhotoPager extends FrameLayout {
        private final android.widget.HorizontalScrollView strip;
        private final LinearLayout pages;
        private final LinearLayout dots;
        private int page, count = 1;
        private final java.util.List<TextView> tagViews = new java.util.ArrayList<>();

        PhotoPager(Context c) {
            super(c);
            setBackgroundColor(p.raised);
            strip = new android.widget.HorizontalScrollView(c) {
                @Override public void fling(int v) {
                    flinging = true;
                    int to = Math.max(0, Math.min(count - 1, page + (v > 0 ? 1 : -1)));
                    go(to);
                }
                @Override public boolean onTouchEvent(android.view.MotionEvent e) {
                    boolean r = super.onTouchEvent(e);
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP || e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL)
                        post(() -> { if (!flinging) settle(); flinging = false; });
                    return r;
                }
                boolean flinging;
                @Override protected void onScrollChanged(int l, int t, int ol, int ot) {
                    super.onScrollChanged(l, t, ol, ot);
                    int w = Math.max(1, getWidth());
                    paintDots(Math.round(l / (float) w));
                }
            };
            strip.setHorizontalScrollBarEnabled(false);
            strip.setOverScrollMode(OVER_SCROLL_NEVER);
            pages = new LinearLayout(c);
            strip.addView(pages, new android.widget.HorizontalScrollView.LayoutParams(-2, -1));
            addView(strip, new LayoutParams(-1, -1));
            dots = new LinearLayout(c);
            dots.setGravity(Gravity.CENTER);
            LayoutParams dl = new LayoutParams(-1, Ui.dp(c, 22), Gravity.BOTTOM);
            dl.bottomMargin = Ui.dp(c, 6);
            addView(dots, dl);
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            int most = Math.round(getResources().getDisplayMetrics().heightPixels * 0.62f);
            int ht = Math.min(most, Math.round(width * 1.25f));
            for (int i = 0; i < pages.getChildCount(); i++) pages.getChildAt(i).getLayoutParams().width = width;
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ht, MeasureSpec.EXACTLY));
        }

        void placeholder(android.graphics.drawable.Drawable d) {
            pages.removeAllViews();
            View v = new View(getContext());
            v.setBackground(d);
            pages.addView(v, new LinearLayout.LayoutParams(Math.max(1, getWidth()), -1));
        }

        void show(java.util.List<Bitmap> pics, java.util.List<String> tags, String whose) {
            Context c = getContext();
            pages.removeAllViews();
            tagViews.clear();
            count = pics.size();
            for (int i = 0; i < pics.size(); i++) {
                FrameLayout pg = new FrameLayout(c);
                ImageView img = new ImageView(c);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                pg.addView(img, new FrameLayout.LayoutParams(-1, -1));
                fadeIn(img, pics.get(i));
                View shade = new View(c);
                shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{0x8C000000, 0x00000000}));
                pg.addView(shade, new FrameLayout.LayoutParams(-1, Ui.dp(c, 96), Gravity.BOTTOM));
                String tag = tags.get(i);
                if (!tag.isEmpty()) {
                    TextView t = Ui.text(c, tag, 13, 600, 0xFFFFFFFF);
                    t.setShadowLayer(Ui.dp(c, 3), 0, Ui.dp(c, 1), 0x99000000);
                    t.setMaxLines(2);
                    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
                    tl.setMargins(Ui.dp(c, 14), 0, Ui.dp(c, 14), Ui.dp(c, count > 1 ? 30 : 12));
                    pg.addView(t, tl);
                    tagViews.add(t);
                }
                TextView who = Ui.text(c, whose, 11, 600, 0xF2FFFFFF);
                who.setPadding(Ui.dp(c, 8), Ui.dp(c, 3), Ui.dp(c, 8), Ui.dp(c, 3));
                who.setBackground(Ui.shape(c, 0x8C000000, 0, 10, false));
                FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
                wl.setMargins(0, Ui.dp(c, 10), Ui.dp(c, 10), 0);
                pg.addView(who, wl);
                pages.addView(pg, new LinearLayout.LayoutParams(Math.max(1, getWidth()), -1));
            }
            page = 0;
            paintDots(0);
            requestLayout();
        }

        private void go(int to) {
            page = to;
            strip.smoothScrollTo(to * strip.getWidth(), 0);
            paintDots(to);
        }

        private void settle() {
            int w = Math.max(1, strip.getWidth());
            float at = strip.getScrollX() / (float) w;
            int to = at - page > 0.33f ? page + 1 : page - at > 0.33f ? page - 1 : page;
            go(Math.max(0, Math.min(count - 1, to)));
        }

        private void paintDots(int on) {
            Context c = getContext();
            dots.removeAllViews();
            if (count < 2) return;
            for (int i = 0; i < count; i++) {
                View d = new View(c);
                d.setBackground(Ui.shape(c, i == on ? 0xFFFFFFFF : 0x80FFFFFF, 0, 99, false));
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, i == on ? 7 : 6), Ui.dp(c, i == on ? 7 : 6));
                l.setMargins(Ui.dp(c, 3), 0, Ui.dp(c, 3), 0);
                dots.addView(d, l);
            }
            setContentDescription(getContentDescription() == null ? null
                    : getContentDescription().toString().replaceAll(", photo \\d+ of \\d+$", "") + ", photo " + (on + 1) + " of " + count);
        }
    }

    /** The heart that bursts where a double tap liked a cover: grows, then fades (none with animations off). */
    private void burst(FrameLayout over, float x, float y) {
        Context c = getContext();
        if (!Reveal.motion(c)) return;
        ImageView h = new ImageView(c);
        h.setImageDrawable(Ui.icon(c, Ui.Icon.HEART_ON, 0xFFFFFFFF));
        h.setElevation(Ui.dp(c, 4));
        int size = Ui.dp(c, 88);
        over.addView(h, new FrameLayout.LayoutParams(size, size));
        h.setX(x - size / 2f);
        h.setY(y - size / 2f);
        h.setScaleX(0.3f);
        h.setScaleY(0.3f);
        h.setAlpha(0f);
        h.animate().scaleX(1.1f).scaleY(1.1f).alpha(1f).setDuration(220).setInterpolator(Ui.EASE_OUT).withEndAction(() ->
                h.animate().scaleX(1.3f).scaleY(1.3f).alpha(0f).setStartDelay(160).setDuration(260).setInterpolator(Ui.EASE_IN)
                        .withEndAction(() -> over.removeView(h)).start()).start();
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
        head.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 10));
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
        String when = ago(g.optLong("updated"));                     // 6.30: when it was shared, as a feed says it
        if (!when.isEmpty()) where = where.isEmpty() ? when : where + " · " + when;
        if (!where.isEmpty()) {
            TextView w = Ui.text(c, where, 13, 400, p.muted);
            w.setSingleLine(true);
            w.setEllipsize(android.text.TextUtils.TruncateAt.END);
            who.addView(w);
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 10));
        head.addView(who, wl);
        if (me) head.addView(Ui.text(c, levelWords(g), 13, 600, p.muted));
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
            head.addView(new FollowKey(handle));       // 6.40: from the post itself, for someone you do not follow yet
        }
        return head;
    }

    /** 6.40: keeps the guide (Saved, Guides you saved); filled while it is kept. */
    private View bookmark(JSONObject g) {
        Context c = getContext();
        FrameLayout[] k = new FrameLayout[1];
        Runnable paint = () -> {
            boolean on = GuideSaves.has(c, g.optString("id"));
            ((ImageView) k[0].getChildAt(0)).setImageDrawable(Ui.icon(c, on ? Ui.Icon.SAVED_ON : Ui.Icon.SAVED, on ? p.accent : p.text));
            k[0].setContentDescription((on ? "Saved. Remove from your guides: " : "Save the guide ") + g.optString("title"));
        };
        k[0] = (FrameLayout) actionIcon(Ui.Icon.SAVED, "", () -> {
            boolean on = !GuideSaves.has(c, g.optString("id"));
            GuideSaves.set(c, g, on, false);
            paint.run();
            if (on) host.say("Saved. Find it in Saved, under Guides you saved.");
        });
        paint.run();
        return k[0];
    }

    /** Under the picture: the like key, then the title and the guide's own words (two lines in a list). */
    private LinearLayout caption(JSONObject g, boolean mine, boolean whole) {
        Context c = getContext();
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 8));
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(-Ui.dp(c, 8), 0, 0, 0);
        actions.addView(likeKey(g));
        actions.addView(commentKey(g, whole));
        actions.addView(actionIcon(Ui.Icon.SHARE, "Share the guide " + g.optString("title"), () -> shareGuide(g)));
        boolean own = mine || g.optString("authorHandle").equals(Social.handle(c));
        actions.addView(actionIcon(Ui.Icon.MORE, own ? "More: edit or take down" : "More: copy the link, report, block", () -> postMenu(g)));
        View fill = new View(c);
        actions.addView(fill, new LinearLayout.LayoutParams(0, 1, 1f));
        if (!own) actions.addView(bookmark(g));     // 6.40: in the month's place
        col.addView(actions);
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        // 5.23: the title is on the drawn cover; said here only to TalkBack. 6.31: a post led by its photos says it here
        col.setContentDescription(g.optString("title"));
        if (g.optInt("photos") > 0) {
            TextView tt = Ui.text(c, Trip.shownName(g.optString("title")), 16, 700, p.text);
            tt.setMaxLines(2);
            tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.addView(tt);
            CharSequence meta = monthYear(g);
            List<Trip.Line> ls = FeedMedia.shots(g);
            int sun = 0, moon = 0;
            for (Trip.Line l : ls) if (l.moon) moon++; else sun++;
            if (!ls.isEmpty()) meta = Trip.shotCount(sun, moon);
            if (meta.length() > 0) {
                TextView mt = Ui.text(c, "", 13, 500, p.muted);
                mt.setText(meta);
                text.addView(mt);
            }
        }
        // 6.40: who else shot it (a server that keeps their photos says so)
        JSONArray by = g.optJSONArray("resultBy");
        int shotBy = g.optInt("results");
        if (!whole && shotBy > 0 && by != null && by.length() > 0) {
            TextView t = Ui.text(c, "Shot by " + by.optString(0) + (shotBy == 1 ? "" : shotBy == 2 && by.length() > 1 ? " and " + by.optString(1)
                    : " and " + plural(shotBy - 1, "other")), 14, 600, p.text);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.dp(c, 2);
            text.addView(t, tl);
        }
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
        // 5.16: the guide open is its feed card made whole: who and where, the cover, the like key and its words.
        // 5.23 (owner: "the cover is the drawn one"): the booklet cover a trip has, never a mosaic of photos
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        boolean mine = g.optString("authorHandle").equals(Social.handle(c));
        card.addView(byline(g, mine, 40));
        card.addView(tappableCover(g, null));
        card.addView(caption(g, mine, true));
        // 6.31 (critique S-4, "the product's unique social action"): someone's guide becomes your own trip in one press
        JSONArray all = g.optJSONArray("shots");
        int count = all == null ? 0 : all.length();
        if (mine) {                              // 6.40: yours to change or take down, in sight (it was behind three pages)
            TextView edit = Ui.button(c, p, "Edit or take down", false);
            edit.setOnClickListener(v -> host.editGuide(g));
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
            el.topMargin = Ui.dp(c, 6);
            card.addView(edit, el);
            if ("hidden".equals(g.optString("state")) && !g.optString("stateReason").isEmpty()) {     // 6.41: it was never said
                LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
                hl.topMargin = Ui.dp(c, 8);
                card.addView(Ui.note(c, p, Ui.Icon.WARNING, g.optString("stateReason")).color(p.bad), hl);
            }
        } else if (count > 0) {
            LinearLayout keys = row();
            TextView save = Ui.button(c, p, "Plan it as a trip", true);
            save.setContentDescription("Plan " + (count == 1 ? "this shot" : "these " + count + " shots") + " as a new trip of yours");
            save.setOnClickListener(v -> {
                GuideSaves.set(c, g, true, true);       // 6.40: its author sees that it was of use
                host.saveGuide(g);
            });
            keys.addView(save, new LinearLayout.LayoutParams(0, -2, 1f));
            if (g.has("results")) {                       // 6.40: your own photo of it, where the server keeps them
                TextView shot = Ui.button(c, p, "I shot this", false);
                shot.setContentDescription("I shot this: add your photo to this guide");
                shot.setOnClickListener(v -> shotThis(g));
                LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
                kl.setMarginStart(Ui.dp(c, 8));
                keys.addView(shot, kl);
            }
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
            sl.topMargin = Ui.dp(c, 6);
            card.addView(keys, sl);
            Ui.Note why = Ui.note(c, p, Ui.Icon.CLOCK, "Each shot on its next day with the same light.");
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
            wl.topMargin = Ui.dp(c, 8);
            card.addView(why, wl);
        }
        add(card, 4);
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
        if (n == 0) add(Ui.text(c, "This guide has no shots.", 14, false, p.muted), 6);
        if (guideList) {
            add(rule(), 8);
            for (int i = 0; i < n; i++) shotRow(shots.optJSONObject(i), i + 1);
        } else for (int i = 0; i < n; i++) shotCard(g, shots.optJSONObject(i), i + 1);
        if (g.has("results")) results(g);
        comments(g);
        // 6.40: no "Open the web page" key: Share holds the link, and a tapped link comes back to the app now (app links)
    }

    private void shotThis(JSONObject g) {
        account("Make an account to add yours", () -> ResultSheet.open((Activity) getContext(), p, g, null,
                got -> host.pickPicture("guide:" + g.optString("id"), got), this::render));
    }

    /** 6.40: under a guide's shots, the photos others took of it: who, and when; one opens whole. */
    private void results(JSONObject g) {
        Context c = getContext();
        int n = g.optInt("results");
        if (n == 0) return;                          // 6.41: no line about it: I shot this is a key over the shots
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        add(box, 0);
        load("/api/guides/" + Social.enc(g.optString("id")) + "/results", true, false, new View(c), json -> {
            JSONArray all = seen((JSONArray) json, "result");
            if (all.length() == 0) return;
            java.util.Set<String> who = new java.util.HashSet<>();
            for (int i = 0; i < all.length(); i++) who.add(all.optJSONObject(i).optString("handle"));
            heading(Ui.Icon.PHOTO, "Shot by " + (who.size() == 1 ? (all.optJSONObject(0).optBoolean("mine") ? "you" : all.optJSONObject(0).optString("name"))
                    : who.size() + " people"), null);
            android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(c);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout tiles = row();
            tiles.setGravity(Gravity.TOP);
            strip.addView(tiles);
            for (int i = 0; i < all.length(); i++) {
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, 136), -2);
                if (i > 0) l.setMarginStart(Ui.dp(c, 10));
                tiles.addView(resultTile(g, all.optJSONObject(i)), l);
            }
            add(strip, 10);
        });
    }

    private String resultWho(JSONObject r) {
        long taken = r.optLong("taken", r.optLong("created")) * 1000L;
        return (r.optBoolean("mine") ? "You" : r.optString("name")) + (taken > 0 ? " · " + Fmt.day(getContext(), taken, TimeZone.getDefault()) : "");
    }

    private View resultTile(JSONObject g, JSONObject r) {
        Context c = getContext();
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        ImageView iv = resultPhoto(r);
        iv.setOutlineProvider(rounded(12));
        iv.setClipToOutline(true);
        col.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 136), Ui.dp(c, 136)));
        LinearLayout who = row();
        who.setPadding(0, Ui.dp(c, 6), 0, 0);
        who.addView(avatar(r.optString("name"), r.optString("handle"), r.optLong("avatar"), 24));
        TextView t = Ui.text(c, resultWho(r), 13, 600, p.text);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(c, 6));
        who.addView(t, tl);
        col.addView(who);
        col.setClickable(true);
        Ui.pressable(col);
        Ui.asButton(col);
        col.setContentDescription("Photo by " + r.optString("name") + ": open it");
        col.setOnClickListener(v -> openResult(g, r));
        return col;
    }

    private ImageView resultPhoto(JSONObject r) {
        Context c = getContext();
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(p.raised);
        String path = r.optString("photo");
        Bitmap have = OWN.get(path);
        if (have != null) iv.setImageBitmap(have);
        else Social.picture(c, path, bm -> {
            if (bm == null) return;
            OWN.put(path, bm);
            iv.setImageBitmap(bm);
        });
        return iv;
    }

    /** Someone's photo whole: who, when, which shot, what they said of it; its ⋯ reports it or takes yours down. */
    private void openResult(JSONObject g, JSONObject r) {
        Activity a = (Activity) getContext();
        OverPage o = new OverPage(a, p, r.optBoolean("mine") ? "Your photo" : r.optString("name"), false);
        ImageView iv = resultPhoto(r);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.62f));
        iv.setContentDescription("The photo");
        o.body.addView(iv, OverPage.under(a, 4));
        JSONArray shots = g.optJSONArray("shots");
        JSONObject shot = shots == null ? null : shots.optJSONObject(Math.max(1, r.optInt("shot", 1)) - 1);
        String name = shot == null || shot.optString("name").isEmpty() ? Trip.shownName(g.optString("title")) : shot.optString("name");
        o.body.addView(Ui.text(a, name, 18, 700, p.text), OverPage.under(a, 14));
        o.body.addView(Ui.text(a, resultWho(r), 14, 400, p.muted), OverPage.under(a, 2));
        if (!r.optString("words").isEmpty()) o.body.addView(Ui.text(a, r.optString("words"), 16, 400, p.text), OverPage.under(a, 10));
        boolean mine = r.optBoolean("mine");
        TextView more = Ui.button(a, p, r.optBoolean("canDelete") ? "Take it down" : "Report it", false);
        more.setOnClickListener(v -> {
            if (!r.optBoolean("canDelete")) reportThing("result", r.optString("id"), o::close);
            else confirm(mine ? "Take your photo down?" : "Take this photo off your guide?", "Take it down", () -> Social.deleteResult(a, r.optString("id"), (er, js, ca) -> {
                if (er != null) host.say(Social.NEEDS_NETWORK.equals(er) ? Social.OFFLINE : er);
                else {
                    try {
                        g.put("results", Math.max(0, g.optInt("results") - 1));
                    } catch (org.json.JSONException ignored) {
                    }
                    o.close();
                    render();
                }
            }));
        });
        o.foot.addView(more, OverPage.under(a, 0));
        o.show();
    }

    // ---- 6.40: reports: gone for whoever reported it at once ----

    private java.util.Set<String> hidden() { return prefs.getStringSet("hidden_things", new java.util.HashSet<>()); }

    private void hide(String kind, String id) {
        java.util.Set<String> h = new java.util.HashSet<>(hidden());
        h.add(kind + ":" + id);
        prefs.edit().putStringSet("hidden_things", h).apply();
    }

    /** The rows you have not reported. */
    private JSONArray seen(JSONArray list, String kind) {
        java.util.Set<String> h = hidden();
        if (h.isEmpty()) return list;
        JSONArray out = new JSONArray();
        for (int i = 0; i < list.length(); i++)
            if (!h.contains(kind + ":" + list.optJSONObject(i).optString("id"))) out.put(list.optJSONObject(i));
        return out;
    }

    private void reportThing(String kind, String id, Runnable then) {
        Context c = getContext();
        account("Make an account to report it", () -> {
            String[] why = {"Spam or an advert", "Hurtful or hateful", "Shows someone's home", "Someone else's work", "Something else"};
            PickSheet.open((Activity) c, p, "What is wrong with it?", why, null, -1, i -> {
                Social.Answer done = (er, js, ca) -> {
                    if (er != null) {
                        host.say(Social.NEEDS_NETWORK.equals(er) ? Social.OFFLINE : er);
                        return;
                    }
                    hide(kind, id);
                    host.say("Hidden for you. We will look at it.");
                    if (then != null) then.run();
                    render();
                };
                if (kind.equals("guide")) Social.report(c, id, why[i], done);
                else Social.report(c, kind, id, why[i], done);
            });
        });
    }

    /**
     * 6.30 (critique S-6: a guide with only a heart is a gallery, not a conversation): its comments, oldest first, each the
     * writer's disc, name, how long ago and the words; a press and hold takes yours down (the guide's owner: any). Under
     * them the box to write one, with the send key.
     */
    private void comments(JSONObject g) {
        Context c = getContext();
        int n = g.optInt("comments");
        heading(Ui.Icon.COMMENT, n == 0 ? "Comments" : "Comments · " + n, null);
        commentsHead = body.getChildAt(body.getChildCount() - 1);
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        add(list, 4);
        TextView wait = Ui.text(c, "Loading…", 14, false, p.muted);
        list.addView(wait);
        final int gen = generation;
        Runnable[] load = new Runnable[1];
        java.util.function.Consumer<JSONArray> fill = a -> {
            list.removeAllViews();
            if (a.length() == 0) list.addView(Ui.text(c, "No comments yet. Say what you think, or where you shot it from.", 14, false, p.muted));
            for (JSONObject m : inOrder(seen(a, "comment"))) list.addView(commentRow(g, m, load));
            try {
                g.put("comments", a.length());
            } catch (org.json.JSONException ignored) {
            }
        };
        load[0] = () -> Social.comments(c, g.optString("id"), (error, json, cached) -> {
            if (gen != generation) return;
            if (json instanceof JSONArray) fill.accept((JSONArray) json);
            else {
                list.removeAllViews();
                list.addView(Ui.note(c, p, Ui.Icon.WARNING, Social.NEEDS_NETWORK.equals(error) ? "Comments need a network." : String.valueOf(error)));
            }
            if (toComments) {
                toComments = false;
                scrollToComments();
            }
        });
        load[0].run();
        answer = null;
        LinearLayout to = row();                       // 6.40: whom the words answer, over the box
        to.setVisibility(GONE);
        add(to, 8);
        if (!prefs.getBoolean("said_kind", false)) add(Ui.note(c, p, Ui.Icon.PEOPLE, "Be kind. Do not say where anyone lives."), 10);
        LinearLayout box = row();
        box.setGravity(Gravity.BOTTOM);
        box.setBackground(Ui.shape(c, p.panel, p.line, p.keyRadius() > 20 ? 24 : 12, false));
        box.setPadding(Ui.dp(c, 14), Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2));
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setBackground(null);
        f.setHint("Add a comment");
        f.setTextSize(15);
        f.setMaxLines(4);
        f.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        f.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        box.addView(f, new LinearLayout.LayoutParams(0, -2, 1f));
        commentField = f;
        Ui.IconButton send = new Ui.IconButton(c, p, Ui.Icon.SEND, "Send the comment");
        answerTo = m -> {
            answer = m;
            if (m == null) TYPED_TO.remove(g.optString("id"));
            else TYPED_TO.put(g.optString("id"), m);
            to.removeAllViews();
            to.setVisibility(m == null ? GONE : VISIBLE);
            f.setHint(m == null ? "Add a comment" : "Your reply");
            if (m == null) return;
            to.addView(Ui.text(c, "Replying to @" + m.optString("handle"), 14, 600, p.muted), new LinearLayout.LayoutParams(0, -2, 1f));
            Ui.IconButton no = new Ui.IconButton(c, p, Ui.Icon.CLOSE, "Not a reply").small();
            no.setOnClickListener(x -> answerTo.accept(null));
            to.addView(no);
        };
        String on = g.optString("id");                  // 6.40: what is typed stays until it is sent, whatever draws the page again
        String was = TYPED.get(on);
        if (was != null) f.setText(was);
        if (TYPED_TO.get(on) != null) answerTo.accept(TYPED_TO.get(on));
        f.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(android.text.Editable e) { TYPED.put(on, e.toString()); }
        });
        send.setOnClickListener(v -> {
            String t = f.getText().toString().trim();
            if (t.isEmpty()) return;
            String parent = answer == null ? null : answer.optString("parent").isEmpty() || answer.isNull("parent") ? answer.optString("id") : answer.optString("parent");
            prefs.edit().putBoolean("said_kind", true).apply();
            if (!Social.signedIn(c)) {                  // 6.40: the account first, then the comment goes, and the page shows it
                Ui.hideKeyboard(f);
                account("Make an account to comment", () -> Social.comment(c, g.optString("id"), t, parent, (error, json, cached) -> {
                    if (error != null) host.say(Social.NEEDS_NETWORK.equals(error) ? "No network. Your comment was not sent." : error);
                    else {
                        TYPED.remove(on);
                        TYPED_TO.remove(on);
                    }
                    toComments = true;
                    render();
                }));
                return;
            }
            send.setEnabled(false);
            Social.comment(c, g.optString("id"), t, parent, (error, json, cached) -> {
                send.setEnabled(true);
                if (error == null) {
                    TYPED.remove(on);
                    TYPED_TO.remove(on);
                }
                if (gen != generation) return;
                if (error != null) {
                    host.say(Social.NEEDS_NETWORK.equals(error) ? "No network. Your comment was not sent." : error);
                    return;
                }
                f.setText("");
                answerTo.accept(null);
                if (json instanceof JSONArray) fill.accept((JSONArray) json);
            });
        });
        box.addView(send);
        add(box, 12);
    }

    /** Comments typed and not sent, by their guide; and whom each answers. */
    private static final java.util.Map<String, String> TYPED = new java.util.HashMap<>();
    private static final java.util.Map<String, JSONObject> TYPED_TO = new java.util.HashMap<>();
    private EditText commentField;
    private JSONObject answer;                                          // the comment being answered, or null
    private java.util.function.Consumer<JSONObject> answerTo = m -> { };

    /** Oldest first, each answer under what it answers. */
    static java.util.List<JSONObject> inOrder(JSONArray a) {
        java.util.List<JSONObject> out = new java.util.ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < a.length(); i++) ids.add(a.optJSONObject(i).optString("id"));
        for (int i = 0; i < a.length(); i++) {
            JSONObject m = a.optJSONObject(i);
            if (!m.isNull("parent") && ids.contains(m.optString("parent"))) continue;
            out.add(m);
            for (int k = 0; k < a.length(); k++)
                if (!a.optJSONObject(k).isNull("parent") && a.optJSONObject(k).optString("parent").equals(m.optString("id"))) out.add(a.optJSONObject(k));
        }
        return out;
    }

    private View commentRow(JSONObject g, JSONObject m, Runnable[] reload) {
        Context c = getContext();
        LinearLayout r = row();
        r.setGravity(Gravity.TOP);
        boolean reply = !m.isNull("parent") && !m.optString("parent").isEmpty();      // 6.40: one step in, under what it answers
        r.setPadding(Ui.dp(c, reply ? 42 : 0), Ui.dp(c, 10), 0, Ui.dp(c, 6));
        String name = m.optString("name"), handle = m.optString("handle");
        View disc = avatar(name, handle, m.optLong("avatar"), 32);
        r.addView(disc);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        android.text.SpannableStringBuilder head = new android.text.SpannableStringBuilder(m.optBoolean("mine") ? "You" : name);
        head.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, head.length(), 0);
        int from = head.length();
        String when = ago(m.optLong("created"));
        if (!when.isEmpty()) {
            head.append("  ").append(when);
            head.setSpan(new android.text.style.ForegroundColorSpan(p.muted), from, head.length(), 0);
        }
        TextView h = Ui.text(c, "", 14, 400, p.text);
        h.setText(head);
        col.addView(h);
        TextView words = Ui.text(c, m.optString("text"), 15, 400, p.text);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.topMargin = Ui.dp(c, 2);
        col.addView(words, wl);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        cl.setMarginStart(Ui.dp(c, 10));
        r.addView(col, cl);
        r.setContentDescription((m.optBoolean("mine") ? "You" : name) + ", " + when + ": " + m.optString("text"));
        if (!m.optBoolean("mine") && !handle.isEmpty()) {
            disc.setClickable(true);
            disc.setOnClickListener(v -> {
                try {
                    openPerson(new JSONObject().put("handle", handle).put("name", name));
                } catch (org.json.JSONException ignored) {
                }
            });
        }
        // 6.40 (taking a comment down was a press and hold nobody could know of): ⋯ holds all that can be done to it
        java.util.List<String> items = new java.util.ArrayList<>();
        java.util.List<Runnable> acts = new java.util.ArrayList<>();
        boolean newer = g.has("results");
        if (newer) {
            items.add("Reply");
            acts.add(() -> {
                answerTo.accept(m);
                if (commentField != null) Ui.showKeyboard(commentField);
            });
        }
        if (m.optBoolean("canDelete")) {
            items.add("Take it down");
            acts.add(() -> confirm("Take this comment down?", "Take it down", () -> Social.deleteComment(c, m.optString("id"), (er, js, ca) -> {
                if (er != null) host.say(Social.NEEDS_NETWORK.equals(er) ? Social.OFFLINE : er);
                else reload[0].run();
            })));
        }
        if (!m.optBoolean("mine") && newer) {
            items.add("Report it");
            acts.add(() -> reportThing("comment", m.optString("id"), null));
        }
        if (!m.optBoolean("mine") && !handle.isEmpty()) {
            items.add("Block @" + handle);
            acts.add(() -> account("Make an account to block", () -> confirm(blockWords(handle), "Block",
                    () -> Social.block(c, handle, then("Blocked @" + handle + ".")))));
        }
        if (!items.isEmpty()) {
            View more = actionIcon(Ui.Icon.MORE, "More on " + (m.optBoolean("mine") ? "your" : name + "'s") + " comment", () ->
                    PickSheet.open((Activity) c, p, m.optBoolean("mine") ? "Your comment" : name, items.toArray(new String[0]), null, -1, i -> acts.get(i).run()));
            r.addView(more);
        }
        return r;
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
        // 6.41 (audit: "Sun going down · 11:06…"): one shot: its time first, then its side of the day; a tile: its time
        if (shots.size() == 1 && shots.get(0).timeMs > 0) {
            Trip.Line l = shots.get(0);
            double[] a = l.moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
            double[] b = l.moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
            count.setText(Fmt.time(c, l.timeMs, tz) + (compact ? "" : " · " + Fmt.sideLine(l.moon, b[1] > a[1], a[1], "")));
            count.setTextColor(l.moon ? Trip.CoverArt.MOON_INK : Trip.CoverArt.SUN_INK);
        } else count.setText(Trip.shotCount(sun, moon));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(c, compact ? 2 : 4);
        words.addView(count, cl);
        box.addView(words, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.START));
        box.setContentDescription(g.optString("title") + (days.isEmpty() ? "" : ", " + days) + ", " + count.getText());
        return box;
    }

    /** Guides' own photos in memory, at most 24 MB of them. */
    private static final android.util.LruCache<String, Bitmap> OWN = new android.util.LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount(); }
    };

    /** 6.40: with when the guide last changed, so a photo taken off or put on shows at once. */
    private static String photoKey(JSONObject g, int n) { return g.optString("id") + ":" + g.optLong("updated") + ":" + n; }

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
        TextView num = Ui.text(c, String.valueOf(number), 13, 700, Ui.onBody(p, moon));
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
        // 6.41: as a trip's card (Trip.guideCard): the side of the day, then where you stand; where the body is only when it
        // is not behind the subject, and never "off the line" (6.30: a shared guide's shot)
        String at = l.where();
        TextView side = Ui.text(c, l.timeMs > 0 ? Fmt.side(moon, rising, alt) + ("behind subject".equals(at) ? "" : " · " + at)
                : (moon ? "Moon " : "Sun ") + at, 13.5f, 700, bodyColour);
        side.setMaxLines(2);
        side.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sdl = new LinearLayout.LayoutParams(-1, -2);
        sdl.topMargin = Ui.dp(c, 4);
        right.addView(side, sdl);
        right.addView(Ui.text(c, "Distance " + Fmt.distance(dist).replace(' ', '\u00A0') + (l.timeMs > 0 ? " · " + Fmt.up(alt).replace(' ', '\u00A0')
                + (moon ? " · " + Math.round(Astro.moonLit(l.timeMs) * 100) + "%\u00A0lit" : "") : ""), 12.5f, 400, p.muted));
        View rl = rule();
        LinearLayout.LayoutParams rll = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1)));
        rll.topMargin = Ui.dp(c, 8);
        rll.bottomMargin = Ui.dp(c, 8);
        right.addView(rl, rll);
        TextView what = Ui.text(c, subject, 14.5f, 700, p.text);
        what.setMaxLines(2);
        what.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(what);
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
        card.setOnClickListener(v -> host.openShot(code, guideOpen == null ? null : guideOpen.optString("id")));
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
            words.setOnClickListener(v -> host.openShot(code, guideOpen == null ? null : guideOpen.optString("id")));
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
        String key = photoKey(g, own);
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
        Ui.GlyphView disc = new Ui.GlyphView(c, moon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN, moon ? p.violet : p.amber, 28);
        if (moon && l.timeMs > 0) disc.setMoon((float) Astro.moonLit(l.timeMs), Astro.moonWaxing(l.timeMs));   // 6.41: as lit as it is then
        r.addView(disc, gl);
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.text(c, shot.optString("name"), 16, 600, p.text);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(nm);
        TimeZone tz = l == null ? TimeZone.getDefault() : Zones.of(c, l.subLat, l.subLon);     // 6.41: the place's, as its card
        if (l != null) {
            String side = (moon ? "Moon " : "Sun ") + l.where();
            if (l.timeMs > 0) {
                double[] a = moon ? Astro.moon(l.timeMs, l.youLat, l.youLon) : Astro.sun(l.timeMs, l.youLat, l.youLon);
                double[] b = moon ? Astro.moon(l.timeMs + 300_000, l.youLat, l.youLon) : Astro.sun(l.timeMs + 300_000, l.youLat, l.youLon);
                side = Fmt.dayShort(c, l.timeMs, tz) + " · " + Fmt.side(moon, b[1] > a[1], a[1]);   // 6.41: the day was the part cut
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
            else host.openShot(code, guideOpen == null ? null : guideOpen.optString("id"));
        });
        add(r, 0);
        rise(r, cardsShown++);
        add(rule(), 0);
    }
}
