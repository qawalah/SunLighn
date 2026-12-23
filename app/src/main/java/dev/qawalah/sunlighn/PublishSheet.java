package dev.qawalah.sunlighn;

import android.app.Activity;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 6.40 (publishing was a list of three levels, with no photo, no words, and nothing said of what goes up): the page a
 * shot or a trip is published from: the photo first, a line of your own words, who sees it, what it shows, Publish. With no
 * account the account's fields stand on the same page. Then the same page says what happened, with See it and Share.
 */
final class PublishSheet extends OverPage {
    interface Host {
        /** {@code what}: what it is for, should the screen be gone when it comes. */
        void pickPicture(String what, Consumer<Uri> got);
        /** Open the guide in People. */
        void openGuide(String id);
        void shareText(String words);
        /** Something of the shot changed (its photos, what is published): the screen under this draws itself again. */
        void changed();
        /** The photo of a shot planned from someone's guide goes under that guide instead. */
        void addToGuide(String guide, Uri photo);
        /** Tell me about likes and comments: the phone's own question comes now. */
        void allowNotes();
    }

    private static final String[] WHO = {"Everyone", "Friends", "Anyone with the link"};
    private static final String[] LEVELS = {Social.LISTED, Social.FRIENDS, Social.LINK};
    /** Words written and not published yet, kept when the page closes. */
    private static final Map<String, String> DRAFTS = new HashMap<>();

    private final Host host;
    private final String id;                      // the shot's id, or the trip's key
    private final Trip.Line shot;                 // null for a trip
    private final Trip.TripDef trip;
    private final List<Trip.Line> shots;
    private final String dates;
    private final org.json.JSONObject guide;      // a guide of yours whose shot is not on this phone; else null
    private int level;
    private String words;
    private AccountFields account;
    private TextView main;

    private PublishSheet(Activity a, Ui.Palette p, Host host, String id, Trip.Line shot, Trip.TripDef trip, List<Trip.Line> shots, String dates,
            org.json.JSONObject guide) {
        super(a, p, name(trip, guide != null || Social.levelOf(a, id) != null), false);
        this.guide = guide;
        this.host = host;
        this.id = id;
        this.shot = shot;
        this.trip = trip;
        this.shots = shots;
        this.dates = dates;
        String lv = guide != null ? Social.level(guide.optString("level")) : Social.levelOf(a, id);
        for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i].equals(lv)) level = i;
        String kept = DRAFTS.get(id);
        words = kept != null ? kept : guide != null ? guide.optString("summary") : Social.words(a, id);
        if (guide == null) Social.keepOldPhotosOf(a, id);
        form();
    }

    /** 6.41: one that is up already is your guide, wherever it is opened from. */
    private static String name(Trip.TripDef trip, boolean up) {
        return up ? "Your guide" : trip != null ? "Publish the trip" : "Publish the shot";
    }

    /** 6.40: your own guide by itself: its shot or trip is not on this phone, so its words, who sees it, or down. */
    static void guide(Activity a, Ui.Palette p, org.json.JSONObject g, Host host) {
        new PublishSheet(a, p, host, "guide:" + g.optString("id"), null, null, new ArrayList<>(), "", g).show();
    }

    static void shot(Activity a, Ui.Palette p, Trip.Line shot, Host host) {
        List<Trip.Line> one = new ArrayList<>();
        one.add(shot);
        new PublishSheet(a, p, host, shot.id, shot, null, one, "", null).show();
    }

    static void trip(Activity a, Ui.Palette p, Trip.TripDef trip, List<Trip.Line> shots, String dates, Host host) {
        new PublishSheet(a, p, host, Social.tripKey(trip.id), null, trip, shots, dates, null).show();
    }

    private String accountKey() { return account.signIn ? "Sign in and publish" : "Make an account and publish"; }

    private void form() {
        body.removeAllViews();
        foot.removeAllViews();
        boolean up = guide != null || Social.levelOf(a, id) != null;
        title(name(trip, up));
        List<File> photos = new ArrayList<>();
        for (Trip.Line l : shots) for (File f : Social.sharedPhotos(a, l.id)) photos.add(f);
        int kept = -photos.size();                      // photos that stay on this phone
        for (Trip.Line l : shots) kept += Photos.list(a, l.id).size();
        if (guide != null) {
            if (guide.optInt("photos") > 0) {
                LinearLayout at = new LinearLayout(a);
                body.addView(at, new LinearLayout.LayoutParams(-1, photoHeight()));
                Social.guidePhoto(a, guide.optString("id"), 1, b -> {
                    if (b != null) at.addView(framed(a, p, b), new LinearLayout.LayoutParams(-1, -1));
                });
            }
            body.addView(Ui.note(a, p, Ui.Icon.PHONE, "The shot is not on this phone. You can still change the words and who sees it."), under(a, 8));
        } else if (!photos.isEmpty()) body.addView(photo(photos), new LinearLayout.LayoutParams(-1, photoHeight()));
        else if (shot != null && kept == 0) {
            body.addView(addPhoto(a, p, "Add your photo", this::pick), new LinearLayout.LayoutParams(-1, Ui.dp(a, 176)));
            if (!up) {                                   // 6.41: a guide that is up went without one already
                TextView or = Ui.text(a, "Or publish the plan without one.", 14, 400, p.muted);
                or.setGravity(Gravity.CENTER);
                body.addView(or, under(a, 8));
            }
        } else if (kept == 0) body.addView(Ui.note(a, p, Ui.Icon.PHOTO, "No photos yet: add them on each shot."), under(a, 4));

        if (kept > 0) {                                  // kept off it once, or never offered for it (an older app's guide)
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(Ui.text(a, kept == 1 ? "1 photo is left out." : kept + " photos are left out.", 15, 400, p.text),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            TextView add = Ui.smallButton(a, p, kept == 1 ? "Add it" : "Add them");
            add.setMinHeight(Ui.dp(a, 48));
            add.setOnClickListener(v -> {
                for (Trip.Line l : shots) for (File f : Photos.list(a, l.id)) Social.keepPrivate(a, f, false);
                form();
            });
            r.addView(add);
            body.addView(r, under(a, 10));
        }

        body.addView(wordsField(a, p, "Say something about it", "Where to park, which lens, what was in the way.", 300, words, t -> {
            words = t;
            DRAFTS.put(id, t);
        }), under(a, 18));

        LinearLayout holder = new LinearLayout(a);
        Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            holder.removeAllViews();
            holder.addView(Ui.dropdown(a, p, "Who sees it", WHO, level, i -> {
                level = i;
                paint[0].run();
            }), new LinearLayout.LayoutParams(-1, -2));
        };
        paint[0].run();
        body.addView(holder, under(a, 14));
        body.addView(Ui.note(a, p, Ui.Icon.LOCATE, "It shows where you stand, to a few metres."), under(a, 12));
        body.addView(Ui.note(a, p, Ui.Icon.HOME, "Only photos you took. Nobody's home."), under(a, 6));
        if (up) {
            TextView down = Ui.button(a, p, "Take it down", false);
            down.setOnClickListener(v -> {
                takeDown();
            });
            body.addView(down, under(a, 18));
        }
        if (Social.signedIn(a)) account = null;
        else {
            TextView who = Ui.text(a, "You need an account to publish", 18, 700, p.text);
            Ui.asHeading(who);
            body.addView(who, under(a, 24));
            // the fields stay as typed when the page is drawn again (a photo added)
            if (account == null) account = new AccountFields(a, p, () -> main.setText(accountKey()));
            else ((android.view.ViewGroup) account.view.getParent()).removeView(account.view);
            body.addView(account.view, under(a, 4));
        }
        main = Ui.button(a, p, account != null ? accountKey() : up ? "Publish the changes" : "Publish", true);
        main.setOnClickListener(v -> {
            if (account != null) account.go(this::publish);
            else publish();
        });
        foot.addView(main, under(a, 0));
        // 6.40: planned from someone's guide: the photo may belong there (only a server that keeps such photos)
        String from = shot == null || up || photos.isEmpty() || !Social.newer(a) ? null : GuideSaves.from(a, shot.id);
        if (from != null) {
            TextView under = Ui.button(a, p, "Add it to the guide it came from", false);
            under.setOnClickListener(v -> {
                close();
                host.addToGuide(from, Uri.fromFile(photos.get(0)));
            });
            foot.addView(under, under(a, 8));
        }
    }

    /** Four by five as a feed shows it, never more than half the window. */
    private int photoHeight() {
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        return Math.min(Math.round(m.heightPixels * 0.46f), Math.round((Math.min(m.widthPixels, Ui.dp(a, Ui.PAGE_MAX_DP)) - Ui.dp(a, 32)) * 1.25f));
    }

    private View photo(List<File> photos) {
        FrameLayout f = framed(a, p, Photos.decode(photos.get(0), 1080));
        f.setContentDescription(photos.size() == 1 ? "Your photo" : "The first of " + photos.size() + " photos");
        if (photos.size() > 1) {
            TextView n = Ui.text(a, photos.size() + " photos", 13, 600, 0xFFFFFFFF);
            n.setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 4));
            n.setBackground(Ui.shape(a, 0x99000000, 0, 10, false));
            FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            l.setMargins(0, Ui.dp(a, 10), Ui.dp(a, 10), 0);
            f.addView(n, l);
        }
        return f;
    }

    static FrameLayout framed(Activity a, Ui.Palette p, android.graphics.Bitmap b) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Ui.shape(a, p.raised, 0, 16, false));
        f.setClipToOutline(true);
        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setImageBitmap(b);
        img.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        f.addView(img, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    /** The place a photo goes: a dashed frame that is a key. */
    static View addPhoto(Activity a, Ui.Palette p, String label, Runnable go) {
        LinearLayout f = column(a);
        f.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = Ui.shape(a, p.panel, 0, 16, false);
        g.setStroke(Math.max(1, Ui.dp(a, 1.5f)), p.muted, Ui.dp(a, 7), Ui.dp(a, 5));
        f.setBackground(g);
        ImageView ic = new ImageView(a);
        ic.setImageDrawable(Ui.icon(a, Ui.Icon.PHOTO, p.text));
        f.addView(ic, new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32)));
        TextView t = Ui.text(a, label, 17, 700, p.text);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.dp(a, 8);
        f.addView(t, tl);
        f.setClickable(true);
        Ui.pressable(f);
        Ui.asButton(f);
        f.setContentDescription(label);
        f.setOnClickListener(v -> go.run());
        return f;
    }

    /** A box to write in, its name over it. */
    static LinearLayout wordsField(Activity a, Ui.Palette p, String label, String hint, int most, String has, Consumer<String> typed) {
        LinearLayout col = column(a);
        col.addView(Ui.text(a, label, 15, 700, p.text));
        EditText f = new EditText(a);
        Ui.ink(f, p);
        f.setBackground(Ui.shape(a, p.panel, p.line, 12, false));
        f.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 12));
        f.setTextSize(15);
        f.setHint(hint);
        f.setContentDescription(label);
        f.setMinLines(2);
        f.setMaxLines(6);
        f.setGravity(Gravity.TOP);
        f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        f.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(most)});
        f.setText(has);
        f.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(android.text.Editable e) { typed.accept(e.toString().trim()); }
        });
        col.addView(f, under(a, 8));
        return col;
    }

    /** Down only once the server says so: until then it says what it waits for. */
    private void takeDown() {
        DRAFTS.remove(id);
        done("Taking it down…", "This takes a few seconds.", false);
        String mine = guide == null ? id : Social.entryOf(a, guide.optString("id"));
        if (mine != null) Social.unpublish(a, mine, () -> downWas(!Social.waiting(a, mine), Social.lastError));
        else Social.deleteGuide(a, guide.optString("id"), (error, json, cached) -> {
            boolean net = Social.NEEDS_NETWORK.equals(error);
            downWas(error == null, net ? "It is still up: taking it down needs a network." : error);
        });
    }

    private void downWas(boolean down, String why) {
        host.changed();
        if (getParent() == null) return;
        if (down) done("Taken down", "Nobody sees it any more." + (guide != null ? "" : " Your " + (trip != null ? "trip" : "shot") + " stays on this phone."), false);
        else done("It is still up", why == null ? "It comes down when there is a network." : why, false);
    }

    private void pick() {
        host.pickPicture("shot:" + shot.id, uri -> {
            new Thread(() -> {
                File f = Photos.add(a, shot.id, uri);
                a.runOnUiThread(() -> {
                    if (f == null) android.widget.Toast.makeText(a, "This photo could not be opened. Choose another.", android.widget.Toast.LENGTH_LONG).show();
                    host.changed();
                    form();
                });
            }).start();
        });
    }

    private void publish() {
        boolean first = !a.getSharedPreferences("sunlighn", Activity.MODE_PRIVATE).getBoolean("notes_asked", false);
        DRAFTS.put(id, words);                     // let go of once it is up, or safe in what waits
        done("Publishing…", "This takes a few seconds.", first);
        Runnable after = () -> {
            host.changed();
            if (getParent() != null) result(first);
        };
        if (guide != null) Social.changeGuide(a, guide, LEVELS[level], words, (error, json, cached) -> {
            host.changed();
            if (getParent() == null) return;
            if (error != null) notUp(Social.NEEDS_NETWORK.equals(error) ? Social.OFFLINE : error);
            else {
                DRAFTS.remove(id);
                done("Published", "Your changes are up.", first);
            }
        });
        else if (trip != null) Social.publishTrip(a, trip.id, trip.name, dates, shots, LEVELS[level], words, after);
        else Social.publish(a, shot, LEVELS[level], words, after);
    }

    /** Why it did not go, and back to the page with the words as they were. */
    private void notUp(String why) {
        done("It was not published", why, false);
        foot.removeAllViews();
        TextView again = Ui.button(a, p, "Change it", true);
        again.setOnClickListener(v -> form());
        foot.addView(again, under(a, 0));
    }

    /** What came of it: up (and when others see it), waiting for a network, or why not. */
    private void result(boolean first) {
        String st = Social.status(a, id);
        if (Social.waiting(a, id)) {
            DRAFTS.remove(id);                     // the words are kept with what waits
            done(Social.lastError == null ? "It waits for a network" : "It is not up yet",
                    Social.lastError == null ? "It goes up by itself when you have one." : Social.lastError, first);
            return;
        }
        if (Social.refused(id) != null || st == null) {
            notUp(Social.refused(id) != null ? Social.refused(id) : "It did not go up. Try again.");
            return;
        }
        DRAFTS.remove(id);
        String city = shots.isEmpty() || shots.get(0).city == null ? "" : shots.get(0).city;
        String where = level == 0 ? (city.isEmpty() ? "It is in Explore." : "It is in " + city + "'s guides.")
                : level == 1 ? "Your friends see it." : "Anyone with the link sees it.";
        done("Published", Social.held(a, id) ? "Others see it in about 10 minutes." : where, first);
        TextView see = Ui.button(a, p, "See it", true);
        see.setOnClickListener(v -> {
            String g = Social.guideOf(a, id);
            close();
            host.openGuide(g);
        });
        foot.removeAllViews();
        foot.addView(see, under(a, 0));
        String url = Social.url(a, id);
        if (url != null && level != 1) {
            TextView share = Ui.button(a, p, "Share", false);
            share.setOnClickListener(v -> host.shareText((trip != null ? trip.name : shot.name) + " on SunWhere: " + url));
            foot.addView(share, under(a, 8));
        }
    }

    private void done(String title, String line, boolean ask) {
        title(title);
        body.removeAllViews();
        foot.removeAllViews();
        TextView t = Ui.text(a, line, 17, 400, p.text);
        t.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(t, under(a, 0));
        if (ask) askNotes();
        TextView ok = Ui.button(a, p, "Done", false);
        ok.setOnClickListener(v -> close());
        foot.addView(ok, under(a, 0));
    }

    /** Once, after the first publish: shall the phone tell you when something comes back? */
    private void askNotes() {
        if (a.getSharedPreferences("sunlighn", Activity.MODE_PRIVATE).getBoolean("notes_asked", false)) return;
        LinearLayout box = column(a);
        box.setBackground(Ui.shape(a, p.panel, p.line, 16, false));
        box.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        box.addView(Ui.text(a, "Get a notification when someone likes or comments?", 16, 700, p.text));
        box.addView(Ui.text(a, "At most twice a day.", 14, 400, p.muted), under(a, 2));
        LinearLayout keys = new LinearLayout(a);
        TextView yes = Ui.smallButton(a, p, "Allow"), no = Ui.smallButton(a, p, "Not now");
        for (TextView k : new TextView[]{yes, no}) {
            k.setMinHeight(Ui.dp(a, 48));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            if (k == no) l.setMarginStart(Ui.dp(a, 10));
            keys.addView(k, l);
        }
        android.content.SharedPreferences prefs = a.getSharedPreferences("sunlighn", Activity.MODE_PRIVATE);
        yes.setOnClickListener(v -> {
            prefs.edit().putBoolean("notes_asked", true).apply();
            box.setVisibility(GONE);
            host.allowNotes();
        });
        no.setOnClickListener(v -> {
            prefs.edit().putBoolean("notes_asked", true).apply();
            box.setVisibility(GONE);
        });
        box.addView(keys, under(a, 12));
        body.addView(box, under(a, 24));
    }
}
