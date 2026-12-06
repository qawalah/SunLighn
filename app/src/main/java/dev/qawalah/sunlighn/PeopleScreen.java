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
    private static final java.util.HashMap<String, Bitmap> CARDS = new java.util.HashMap<>();   // guide id -> its picture

    /** Back inside People: an open guide closes first. True when it did. */
    boolean back() {
        if (guideOpen == null) return false;
        guideOpen = null;
        render();
        return true;
    }

    PeopleScreen(Context c, Ui.Palette p, Host host) {
        super(c);
        this.p = p;
        this.host = host;
        prefs = c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE);
        setBackgroundColor(p.bg);
        setClickable(true);                         // the screen underneath must not get taps
        tab = Math.max(0, Math.min(2, prefs.getInt("people_tab", 0)));
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, -1));
        applyPadding();
        render();
    }

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyPadding();
    }

    private void applyPadding() {
        int s = Ui.dp(getContext(), 16);
        body.setPadding(s, insetTop + Ui.dp(getContext(), 12), s, insetBottom + Ui.dp(getContext(), 24));
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        super.onDetachedFromWindow();
    }

    // ---- the frame: back, title, tabs ----

    private void render() {
        Context c = getContext();
        generation++;
        body.removeAllViews();
        body.addView(Ui.pageTitle(c, p, "People"));  // 4.13: a tab's page has its title only
        body.addView(Ui.tabs(c, p, new String[]{"Me", "Friends", "Find"}, tab, t -> {
            tab = t;
            prefs.edit().putInt("people_tab", tab).apply();
            render();
        }), new LinearLayout.LayoutParams(-2, -2));
        if (!Social.signedIn(c)) {
            add(Ui.note(c, p, Ui.Icon.INFO, "Make an account in Settings, Sharing online, to share shots and add friends."), 16);
            return;
        }
        if (guideOpen != null) {
            renderGuide(guideOpen);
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

    private void heading(String words) { add(Ui.text(getContext(), words, 16, 700, p.text), 22); }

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
        k.setMinHeight(Ui.dp(getContext(), 40));
        k.setContentDescription(description);
        k.setOnClickListener(v -> go.run());
        return k;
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

    /** A person's disc: the first letter of the name on the accent (you) or the panel (everyone else). */
    private View avatar(String name, int sizeDp, boolean me) {
        Context c = getContext();
        TextView t = Ui.text(c, name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT),
                sizeDp * 0.42f, 700, me ? p.ink : p.text);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.shape(c, me ? p.accent : p.panel, me ? 0 : p.line, sizeDp, false));
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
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
        f.setPadding(0, Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10));
        f.addView(Ui.text(c, String.valueOf(n), 20, 700, p.text));
        f.addView(Ui.text(c, n == 1 ? one : many, 12, false, p.muted));
        f.setContentDescription(n + " " + (n == 1 ? one : many));
        return f;
    }

    /** Your cameras (5.5, owner: "my camera settings should be in the profile"): the same list the AI planner uses, kept in the account. */
    private void cameras() {
        Context c = getContext();
        heading("Your cameras");
        List<Cameras.Camera> cams = Cameras.load(c);
        if (cams.isEmpty()) add(Ui.text(c, "No camera yet. The AI planner plans for the lenses you add here.", 14, false, p.muted), 6);
        for (int i = 0; i < cams.size(); i++) {
            final int idx = i;
            Cameras.Camera cam = cams.get(i);
            LinearLayout r = row();
            r.setMinimumHeight(Ui.dp(c, 56));
            r.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
            r.setClickable(true);
            Ui.pressable(r);
            r.setContentDescription("Edit " + cam.name);
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(Ui.text(c, cam.name, 15, 600, p.text));
            double[] rg = cam.range();
            words.addView(Ui.text(c, cam.describe() + " · " + Math.round(rg[0]) + (Math.round(rg[0]) == Math.round(rg[1]) ? "" : " to " + Math.round(rg[1]))
                    + " mm full frame", 12, false, p.muted));
            r.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
            ImageView chev = new ImageView(c);
            chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
            r.addView(chev, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
            r.setOnClickListener(v -> CameraDialog.show(c, p, idx, host::say, this::render));
            add(r, 0);
            add(rule(), 0);
        }
        LinearLayout keys = row();
        keys.addView(key("Add a camera", "Add a camera", () -> CameraDialog.show(c, p, -1, host::say, this::render)));
        add(keys, 10);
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
            LinearLayout head = row();
            head.addView(avatar(me.optString("name"), 64, true));
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(Ui.text(c, me.optString("name"), 20, 700, p.text));
            words.addView(Ui.text(c, "@" + handle, 14, 500, p.muted));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
            wl.setMarginStart(Ui.dp(c, 14));
            head.addView(words, wl);
            add(head, 18);
            String bio = me.optString("bio");
            add(Ui.text(c, bio.isEmpty() ? "Add a line about you." : bio, 14, false, bio.isEmpty() ? p.muted : p.text), 12);
            LinearLayout keys = row();
            keys.addView(key("Edit profile", "Edit your profile", () -> editProfile(me)));
            add(keys, 12);
            final int gen2 = generation;
            Social.profile(c, handle, (e2, j2, c2) -> {
                if (gen2 != generation || j2 == null) return;
                JSONObject st = ((JSONObject) j2).optJSONObject("stats");
                if (st == null) return;
                add(rule(), 18);
                LinearLayout r1 = row(), r2 = row();
                LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(0, -2, 1f);
                r1.addView(figure(st.optInt("guides"), "guide", "guides"), third);
                r1.addView(figure(st.optInt("cities"), "city", "cities"), new LinearLayout.LayoutParams(0, -2, 1f));
                r1.addView(figure(st.optInt("likes"), "like", "likes"), new LinearLayout.LayoutParams(0, -2, 1f));
                r2.addView(figure(st.optInt("followers"), "follower", "followers"), new LinearLayout.LayoutParams(0, -2, 1f));
                r2.addView(figure(st.optInt("following"), "following", "following"), new LinearLayout.LayoutParams(0, -2, 1f));
                r2.addView(figure(st.optInt("friends"), "friend", "friends"), new LinearLayout.LayoutParams(0, -2, 1f));
                add(r1, 0);
                add(rule(), 0);
                add(r2, 0);
                add(rule(), 0);
                add(Ui.note(c, p, Ui.Icon.INFO, "Only public guides count in your numbers. Friends-only and link-only guides do not."), 12);
            });
            final int gen3 = generation;
            Social.myGuides(c, (e3, j3, c3) -> {
                if (gen3 != generation) return;
                cameras();
                if (!(j3 instanceof JSONArray)) return;
                JSONArray list = (JSONArray) j3;
                heading("Your guides" + (list.length() > 0 ? " · " + list.length() : ""));
                if (list.length() == 0) {
                    add(Ui.text(c, "Nothing published yet. Open a shot or a trip, then Share, Publish online.", 14, false, p.muted), 6);
                    return;
                }
                for (int i = 0; i < list.length(); i++) guide(list.optJSONObject(i), true);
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
        loading();
        final int gen = generation;
        Social.network(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONObject n = (JSONObject) json;
            boolean lonely = size(n, "friends") + size(n, "following") + size(n, "followers") + size(n, "requests_in") + size(n, "requests_out") == 0;
            if (lonely) {
                add(Ui.text(c, "No one here yet", 20, 700, p.text), 24);
                add(Ui.text(c, "Follow people to see their public guides. Add friends to see theirs too, friends-only ones included.", 14, false, p.muted), 6);
                LinearLayout go = row();
                go.addView(key("Find people", "Go to Find", () -> {
                    tab = 2;
                    prefs.edit().putInt("people_tab", tab).apply();
                    render();
                }));
                add(go, 14);
                return;
            }
            people("Friend requests", n.optJSONArray("requests_in"), "Nobody has asked you.", h -> {
                person(h, "Accept", "Accept @" + h.optString("handle"), () -> Social.befriend(c, h.optString("handle"), then("You are friends with @" + h.optString("handle") + ".")),
                        "Decline", "Decline @" + h.optString("handle"), () -> Social.unfriend(c, h.optString("handle"), then(null)));
            });
            people("Friends", n.optJSONArray("friends"), "No friends yet. Find people in Find.", h -> {
                person(h, "Unfriend", "Unfriend @" + h.optString("handle"), () -> Social.unfriend(c, h.optString("handle"), then(null)), null, null, null);
            });
            people("Asked, waiting", n.optJSONArray("requests_out"), null, h -> {
                person(h, "Cancel", "Cancel the request to @" + h.optString("handle"), () -> Social.unfriend(c, h.optString("handle"), then(null)), null, null, null);
            });
            people("Following", n.optJSONArray("following"), "You follow nobody. Find people in Find.", h -> {
                person(h, "Unfollow", "Unfollow @" + h.optString("handle"), () -> Social.unfollow(c, h.optString("handle"), then(null)), null, null, null);
            });
            people("Followers", n.optJSONArray("followers"), "Nobody follows you yet.", h -> {
                person(h, "Block", "Block @" + h.optString("handle"), () -> Social.block(c, h.optString("handle"), then("Blocked @" + h.optString("handle") + ".")), null, null, null);
            });
            people("Blocked", n.optJSONArray("blocked"), null, h -> {
                person(h, "Unblock", "Unblock @" + h.optString("handle"), () -> Social.unblock(c, h.optString("handle"), then(null)), null, null, null);
            });
        });
    }

    private static int size(JSONObject n, String key) {
        JSONArray a = n.optJSONArray(key);
        return a == null ? 0 : a.length();
    }

    private interface PerRow { void each(JSONObject person); }

    private void people(String title, JSONArray list, String empty, PerRow each) {
        int n = list == null ? 0 : list.length();
        if (n == 0 && empty == null) return;
        heading(title + (n > 0 ? " · " + n : ""));
        if (n == 0) {
            add(Ui.text(getContext(), empty, 14, false, p.muted), 6);
            return;
        }
        for (int i = 0; i < n; i++) each.each(list.optJSONObject(i));
    }

    /** One person: their disc, name and @handle, and up to two keys (the first one the main one when it asks to accept). */
    private void person(JSONObject who, String k1, String d1, Runnable r1, String k2, String d2, Runnable r2) {
        Context c = getContext();
        LinearLayout r = row();
        r.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
        r.addView(avatar(who.optString("name"), 44, false));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Ui.text(c, who.optString("name"), 15, 600, p.text));
        words.addView(Ui.text(c, "@" + who.optString("handle"), 13, false, p.muted));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        if (k1 != null) {
            TextView k = key(k1, d1, r1);
            if ("Accept".equals(k1)) {                          // the one answer a request waits for
                k.setTextColor(p.ink);
                k.setBackground(Ui.shape(c, p.accent, 0, p.keyRadius(), false));
            }
            r.addView(k, keyParams());
        }
        if (k2 != null) r.addView(key(k2, d2, r2), keyParams());
        add(r, 0);
        add(rule(), 0);
    }

    // ---- Find ----

    private void renderFind() {
        Context c = getContext();
        LinearLayout search = row();
        search.setBackground(Ui.shape(c, p.panel, p.line, p.keyRadius() > 20 ? 24 : 12, false));
        search.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 4), 0);
        android.widget.ImageView lens = new android.widget.ImageView(c);
        lens.setImageDrawable(Ui.icon(c, Ui.Icon.SEARCH, p.muted));
        search.addView(lens, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        EditText f = new EditText(c);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setBackground(null);
        f.setHint("Search people by handle");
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
        search.addView(key("Search", "Search people", go), keyParams());
        add(search, 14);
        if (!query.isEmpty()) {
            heading("People matching “" + query + "”");
            loading();
            final int gen = generation;
            Social.search(c, query, (error, json, cached) -> {
                if (gen != generation) return;
                body.removeViewAt(body.getChildCount() - 1);
                if (!status(error, json, cached)) return;
                JSONArray list = (JSONArray) json;
                if (list.length() == 0) add(Ui.text(c, "Nobody with that handle.", 14, false, p.muted), 6);
                for (int i = 0; i < list.length(); i++) {
                    JSONObject h = list.optJSONObject(i);
                    String handle = h.optString("handle");
                    person(h, "Follow", "Follow @" + handle, () -> Social.follow(c, handle, then("Following @" + handle + ".")),
                            "Friend", "Ask @" + handle + " to be friends", () -> Social.befriend(c, handle, then("Asked @" + handle + ".")));
                }
            });
            return;
        }
        if (cityOpen != null) {
            LinearLayout up = row();
            up.addView(key("‹ All cities", "Back to all cities", () -> {
                cityOpen = null;
                render();
            }));
            add(up, 14);
            heading(cityName);
            guides(Social::cityGuides, cityOpen, "No public guides here yet.");
            return;
        }
        heading("From people you follow");
        final int gen = generation;
        loading();
        Social.feed(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            showGuides((JSONArray) json, "Nothing yet. Follow people to see their public guides, and friends' guides.");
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

    private void cities() {
        Context c = getContext();
        heading("Cities");
        final int gen = generation;
        loading();
        Social.cities(c, (error, json, cached) -> {
            if (gen != generation) return;
            body.removeViewAt(body.getChildCount() - 1);
            if (!status(error, json, cached)) return;
            JSONArray list = (JSONArray) json;
            if (list.length() == 0) add(Ui.text(c, "No public guides yet. Be the first: Publish a shot.", 14, false, p.muted), 6);
            for (int i = 0; i < list.length(); i++) {
                JSONObject ct = list.optJSONObject(i);
                LinearLayout r = row();
                r.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10));
                r.setClickable(true);
                r.setContentDescription("Guides in " + ct.optString("name"));
                r.addView(Ui.text(c, ct.optString("name"), 15, 600, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
                r.addView(Ui.text(c, plural(ct.optInt("guides"), "guide"), 13, false, p.muted));
                android.widget.ImageView chev = new android.widget.ImageView(c);
                chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18));
                cl.setMarginStart(Ui.dp(c, 6));
                r.addView(chev, cl);
                r.setOnClickListener(v -> {
                    cityOpen = ct.optString("slug");
                    cityName = ct.optString("name");
                    render();
                });
                add(r, 0);
                add(rule(), 0);
            }
        });
    }

    /** The guide's picture: kept per guide; until it comes (or when it has none) a quiet panel with the body's glyph. */
    private void cardInto(ImageView iv, JSONObject g) {
        Context c = getContext();
        String id = g.optString("id");
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(p.panel);
        iv.setClipToOutline(true);
        iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(c, 10));
            }
        });
        Bitmap have = CARDS.get(id);
        if (have != null) {
            iv.setImageBitmap(have);
            return;
        }
        iv.setImageDrawable(Ui.icon(c, Ui.Icon.PLAN, p.muted));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 16));
        if (!g.optBoolean("hasCard") || "friends".equals(g.optString("level"))) return;     // none on the web: nothing to fetch
        final int gen = generation;
        Social.cardImage(c, id, bm -> {
            if (bm == null) return;
            CARDS.put(id, bm);
            if (gen != generation && guideOpen == null) return;
            iv.setPadding(0, 0, 0, 0);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(bm);
        });
    }

    /** The like key: a heart and the count; lit when you liked it. Updates itself on the answer. */
    private LinearLayout likeKey(JSONObject g) {
        Context c = getContext();
        LinearLayout k = row();
        k.setMinimumHeight(Ui.dp(c, 48));
        k.setMinimumWidth(Ui.dp(c, 48));
        k.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 4), 0);
        k.setClickable(true);
        Ui.pressable(k);
        ImageView heart = new ImageView(c);
        TextView count = Ui.text(c, "", 13, 600, p.text);
        k.addView(heart, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginStart(Ui.dp(c, 6));
        k.addView(count, cl);
        boolean mine = g.optString("authorHandle").equals(Social.handle(c));
        Runnable paint = () -> {
            boolean on = g.optBoolean("liked");
            heart.setImageDrawable(Ui.icon(c, Ui.Icon.HEART, on ? p.accent : p.muted));
            count.setText(String.valueOf(g.optInt("likes")));
            count.setTextColor(on ? p.text : p.muted);
            k.setContentDescription((on ? "Unlike" : "Like") + " the guide " + g.optString("title") + ", " + plural(g.optInt("likes"), "like"));
        };
        paint.run();
        k.setAlpha(mine ? 0.5f : 1f);
        k.setOnClickListener(v -> {
            if (mine) {
                host.say("You cannot like your own guide.");
                return;
            }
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

    /** One guide in a list: its picture, title, where and who, how many shots, and the like key. A tap opens it here (5.4). */
    private void guide(JSONObject g, boolean mine) {
        Context c = getContext();
        LinearLayout r = row();
        r.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10));
        r.setClickable(true);
        Ui.pressable(r);
        r.setContentDescription("Open the guide " + g.optString("title"));
        r.setOnClickListener(v -> {
            guideOpen = g;
            body.post(() -> scroll.scrollTo(0, 0));
            render();
        });
        ImageView pic = new ImageView(c);
        cardInto(pic, g);
        r.addView(pic, new LinearLayout.LayoutParams(Ui.dp(c, 72), Ui.dp(c, 72)));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(c, g.optString("title"), 15, 600, p.text);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(title);
        String by = g.optString("authorHandle").isEmpty() ? g.optString("author") : "@" + g.optString("authorHandle");
        words.addView(Ui.text(c, g.optString("city") + (mine ? "" : " · " + by), 13, false, p.muted));
        words.addView(Ui.text(c, shotCount(g) + " · " + monthYear(g) + (mine ? " · " + levelWords(g.optString("level")) : ""), 12, false, p.muted));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        r.addView(likeKey(g));
        add(r, 0);
        add(rule(), 0);
    }

    // ---- an open guide (5.4) ----

    private void renderGuide(JSONObject g) {
        Context c = getContext();
        LinearLayout top = row();
        Ui.IconButton back = new Ui.IconButton(c, p, Ui.Icon.BACK, "Back to the list").small();
        back.setOnClickListener(v -> back());
        top.addView(back);
        add(top, 10);
        ImageView pic = new ImageView(c);
        cardInto(pic, g);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 190));
        pl.topMargin = Ui.dp(c, 8);
        body.addView(pic, pl);
        add(Ui.text(c, g.optString("title"), 22, 700, p.text), 16);
        add(Ui.text(c, g.optString("city") + (monthYear(g).isEmpty() ? "" : " · " + monthYear(g)), 14, false, p.muted), 4);
        LinearLayout by = row();
        String handle = g.optString("authorHandle");
        by.addView(avatar(g.optString("author"), 32, handle.equals(Social.handle(c))));
        LinearLayout bw = new LinearLayout(c);
        bw.setOrientation(LinearLayout.VERTICAL);
        bw.addView(Ui.text(c, g.optString("author"), 14, 600, p.text));
        bw.addView(Ui.text(c, "@" + handle + " · " + levelWords(g.optString("level")), 12, false, p.muted));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, -2, 1f);
        bl.setMarginStart(Ui.dp(c, 10));
        by.addView(bw, bl);
        by.addView(likeKey(g));
        add(by, 14);
        String summary = g.optString("summary");
        if (!summary.isEmpty()) add(Ui.text(c, summary, 14, false, p.text), 12);
        JSONArray shots = g.optJSONArray("shots");
        int n = shots == null ? 0 : shots.length();
        heading(n == 1 ? "The shot" : "The shots · " + n);
        if (n == 0) add(Ui.text(c, "This guide holds no shot.", 14, false, p.muted), 6);
        add(rule(), 6);
        for (int i = 0; i < n; i++) shotRow(shots.optJSONObject(i));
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

    /** One shot of a guide: its body, name and moment; a tap opens it in the app (Your shot, offered to save). */
    private void shotRow(JSONObject shot) {
        Context c = getContext();
        String code = shot.optString("code");
        Trip.Line l = ShotLink.decode(code);
        LinearLayout r = row();
        r.setMinimumHeight(Ui.dp(c, 56));
        r.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
        r.setClickable(true);
        Ui.pressable(r);
        r.setContentDescription("Open the shot " + shot.optString("name"));
        boolean moon = l != null && l.moon;
        r.addView(new Ui.GlyphView(c, moon ? Ui.GlyphView.Kind.MOON : Ui.GlyphView.Kind.SUN, moon ? p.violet : p.amber, 24),
                new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Ui.text(c, shot.optString("name"), 15, 600, p.text));
        if (l != null) {
            String when = l.timeMs > 0 ? " · " + Fmt.when(c, l.timeMs, java.util.TimeZone.getDefault()) : "";
            words.addView(Ui.text(c, (moon ? "Moon " : "Sun ") + l.where() + when, 12, false, p.muted));
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(Ui.dp(c, 12));
        r.addView(words, wl);
        ImageView chev = new ImageView(c);
        chev.setImageDrawable(Ui.icon(c, Ui.Icon.CHEV_RIGHT, p.muted));
        r.addView(chev, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
        r.setOnClickListener(v -> {
            if (l == null) host.say("This shot could not be opened.");
            else host.openShot(code);
        });
        add(r, 0);
        add(rule(), 0);
    }
}
