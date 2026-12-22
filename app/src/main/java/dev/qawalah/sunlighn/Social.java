package dev.qawalah.sunlighn;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * The phone's side of the SunWhere server (server 0.1, 2026-11-26; owner: "for the time being also allow offline use").
 * Offline first: nothing here is needed to use the app, nothing waits for the network on the screen. A shot is published
 * by putting it in the <b>outbox</b>; the outbox is sent whenever there is a network (on opening the app, when a network
 * comes back, after a press) and an entry that could not be sent stays until it can. Accounts have no email: a name,
 * a token kept here, a recovery code shown once. Private shots are never sent.
 */
final class Social {
    private Social() {}

    /** Where the server lives; the owner changes it in Settings (an address, no trailing slash). */
    static final String DEFAULT_BASE = "https://sunwhere.fly.dev";

    /** Publish levels (server 0.2). 3.36 phones stored "listed"; it reads as public. */
    static final String LISTED = "public", LINK = "link", FRIENDS = "friends";
    private static final int CARD_MAX = 3_000_000, PHOTO_MAX = 3_000_000;

    private static final Object LOCK = new Object();
    private static boolean running;
    /** The last thing the owner can act on, said in Settings and on Your shot; null when all is well. */
    static volatile String lastError;
    /** 6.40: what the server refused, by the shot's, trip's or photo's id, until it is tried again. */
    private static final java.util.Map<String, String> REFUSED = new java.util.concurrent.ConcurrentHashMap<>();
    static final String SIGN_IN_AGAIN = "Your account was not accepted. Sign in again in Settings.";

    static String refused(String id) { return REFUSED.get(id); }

    static void refuse(String id, String why) {
        lastError = why;
        if (why == null) REFUSED.remove(id);
        else REFUSED.put(id, why);
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------ settings and account

    static String base(Context c) {
        String b = prefs(c).getString("social_base", DEFAULT_BASE);
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b.isEmpty() ? DEFAULT_BASE : b;
    }

    static void setBase(Context c, String b) {
        b = b == null ? "" : b.trim();
        if (!b.isEmpty() && !b.contains("://")) b = "https://" + b;
        prefs(c).edit().putString("social_base", b).remove("server_11").apply();
    }

    static String name(Context c) { return prefs(c).getString("social_name", ""); }

    /** The signed-in handle as last seen from the server ("" until People has asked). */
    static String handle(Context c) { return prefs(c).getString("social_handle", ""); }

    /** 6.31: when your picture was last set (0: none), as /api/me last said it. */
    static long avatarVersion(Context c) { return prefs(c).getLong("social_avatar", 0); }

    static boolean signedIn(Context c) { return !prefs(c).getString("social_token", "").isEmpty(); }

    /** Forgets the account on this phone (the server keeps it; the recovery code brings it back). */
    static void signOut(Context c) {
        // the next account on this phone must not see this one's people (the cached lists, the handle)
        prefs(c).edit().remove("social_token").remove("social_name").remove("social_email").remove("social_handle").remove("social_avatar").remove("social_since").remove("people_cache").remove("guide_saves_out").remove("results_out").remove("people_told").remove("people_notes").remove("cameras_pulled").apply();
        forgetAnswers(c);
    }

    interface Done {
        /** {@code error} is null on success; {@code extra} is the recovery code after a sign-up. */
        void done(String error, String extra);
    }

    static boolean validName(String n) {
        return n != null && n.trim().matches("^[\\p{L}\\p{N}][\\p{L}\\p{N} _.-]{1,29}$");
    }

    /** Makes an account (needs a network, once). The recovery code comes back to show once. */
    static void signUp(Context c, String name, String password, Done cb) { signUp(c, name, password, "", cb); }

    /** With an email (optional) the password can be reset by mail. */
    static void signUp(Context c, String name, String password, String email, Done cb) { signUp(c, name, "", password, email, cb); }

    /** 6.31 (critique S-12): with the handle chosen ("" lets the server make one from the name). */
    static void signUp(Context c, String name, String handle, String password, String email, Done cb) {
        Context app = c.getApplicationContext();
        async(() -> {
            String err = null, recovery = null;
            try {
                JSONObject body = new JSONObject().put("name", name.trim()).put("password", password).put("email", email.trim());
                String h = handle == null ? "" : handle.trim().replaceFirst("^@", "").toLowerCase(java.util.Locale.ROOT);
                if (!h.isEmpty()) body.put("handle", h);
                Reply r = call(app, "POST", "/api/accounts", null, body.toString().getBytes(StandardCharsets.UTF_8), "application/json");
                if (r.status == 201) {
                    JSONObject o = new JSONObject(r.text());
                    prefs(app).edit().putString("social_token", o.getString("token")).putString("social_name", o.getString("name"))
                            .putString("social_handle", o.optString("handle", ""))
                            .putLong("social_since", System.currentTimeMillis() / 1000L)
                            .putString("social_email", email.trim().toLowerCase(java.util.Locale.ROOT)).apply();
                    recovery = o.optString("recovery", null);
                } else err = r.error("The account could not be made.");
            } catch (IOException e) {
                err = "No network. Try again when you are online; the app works fully without an account.";
            } catch (JSONException e) {
                err = "The server's answer was not understood.";
            }
            cb.done(err, recovery);
        });
    }

    static String email(Context c) { return prefs(c).getString("social_email", ""); }

    /** 5.6: puts an email on the account ("" takes it off), so a forgotten password can be reset by mail. */
    static void setEmail(Context c, String email, Done cb) {
        Context app = c.getApplicationContext();
        async(() -> {
            String err = null;
            try {
                Reply r = call(app, "PUT", "/api/me/email", token(app), new JSONObject().put("email", email.trim()).toString().getBytes(StandardCharsets.UTF_8), "application/json");
                if (r.status == 200) prefs(app).edit().putString("social_email", email.trim().toLowerCase(java.util.Locale.ROOT)).apply();
                else err = r.error("The email could not be saved.");
            } catch (IOException e) {
                err = "No network. Try again when you are online.";
            } catch (JSONException e) {
                err = "The server's answer was not understood.";
            }
            cb.done(err, null);
        });
    }

    /** 5.6: asks the server to mail a six-digit code to the address (it says "sent" whether or not an account has it). */
    static void forgot(Context c, String email, Done cb) {
        Context app = c.getApplicationContext();
        async(() -> {
            String err = null;
            try {
                Reply r = call(app, "POST", "/api/accounts/forgot", null, new JSONObject().put("email", email.trim()).toString().getBytes(StandardCharsets.UTF_8), "application/json");
                if (r.status != 200) err = r.error("The code could not be sent.");
            } catch (IOException e) {
                err = "No network. Try again when you are online.";
            } catch (JSONException e) {
                err = "The server's answer was not understood.";
            }
            cb.done(err, null);
        });
    }

    /** 5.6: the mailed code and a new password give the account back. */
    static void reset(Context c, String email, String code, String password, Done cb) {
        Context app = c.getApplicationContext();
        async(() -> {
            String err = null;
            try {
                Reply r = call(app, "POST", "/api/accounts/reset", null, new JSONObject().put("email", email.trim()).put("code", code.trim())
                        .put("password", password).toString().getBytes(StandardCharsets.UTF_8), "application/json");
                if (r.status == 200) {
                    JSONObject o = new JSONObject(r.text());
                    prefs(app).edit().putString("social_token", o.getString("token")).putString("social_name", o.getString("name"))
                            .putString("social_email", email.trim().toLowerCase(java.util.Locale.ROOT)).apply();
                } else err = r.error("That code is wrong or has run out.");
            } catch (IOException e) {
                err = "No network. Try again when you are online.";
            } catch (JSONException e) {
                err = "The server's answer was not understood.";
            }
            cb.done(err, null);
        });
    }

    /** A new phone: the name and the password give the account back. */
    static void recover(Context c, String name, String code, Done cb) {
        Context app = c.getApplicationContext();
        async(() -> {
            String err = null;
            try {
                Reply r = call(app, "POST", "/api/accounts/recover", null,
                        new JSONObject().put("name", name.trim()).put("password", code).toString().getBytes(StandardCharsets.UTF_8), "application/json");
                if (r.status == 200) {
                    JSONObject o = new JSONObject(r.text());
                    prefs(app).edit().putString("social_token", o.getString("token")).putString("social_name", o.getString("name")).apply();
                } else err = r.error("The name and the password do not match.");
            } catch (IOException e) {
                err = "No network. Try again when you are online.";
            } catch (JSONException e) {
                err = "The server's answer was not understood.";
            }
            cb.done(err, null);
        });
    }

    /** Deletes the account and everything it published (needs a network); then forgets it here. */
    static void deleteAccount(Context c, Done cb) {
        Context app = c.getApplicationContext();
        async(() -> {
            String err = null;
            try {
                Reply r = call(app, "DELETE", "/api/me", token(app), null, null);
                if (r.status == 204 || r.status == 401) {
                    signOut(app);
                    prefs(app).edit().remove("social_outbox").remove("social_done").apply();
                } else err = r.error("The account could not be deleted.");
            } catch (IOException e) {
                err = "No network. Deleting needs one.";
            }
            cb.done(err, null);
        });
    }

    private static String token(Context c) { return prefs(c).getString("social_token", ""); }

    // ------------------------------------------------------------------ the outbox

    /** What Your shot says about a shot: null when it was never published, else one line. */
    static String status(Context c, String shotId) {
        synchronized (LOCK) {
            JSONObject pending = find(outbox(c), shotId);
            if (pending != null) return pending.optString("action").equals("delete")
                    ? "Waiting to be taken down when there is a network." : "Waiting for a network to publish.";
            JSONObject d = done(c).optJSONObject(shotId);
            if (d == null) return null;
            String lv = level(d.optString("level"));
            if (held(c, shotId)) return "Published. Others see it in 10 minutes";
            return lv.equals(LISTED) ? "Published in the city's guides" : lv.equals(FRIENDS) ? "Published for friends only" : "Link only, not listed";
        }
    }

    /** A stored level, with 3.36's "listed" read as public. */
    static String level(String stored) { return "listed".equals(stored) ? LISTED : stored == null || stored.isEmpty() ? LINK : stored; }

    /** The guide's page for a published shot, or null. */
    static String url(Context c, String shotId) {
        synchronized (LOCK) {
            JSONObject d = done(c).optJSONObject(shotId);
            return d == null ? null : d.optString("url", null);
        }
    }

    static boolean published(Context c, String shotId) {
        synchronized (LOCK) {
            return done(c).has(shotId) && find(outbox(c), shotId) == null;
        }
    }

    /** Publish (or change the level of) a saved shot: it is in the outbox at once and sent when a network allows. */
    static void publish(Context c, Trip.Line shot, String level, Runnable changed) { publish(c, shot, level, null, changed); }

    /** 6.40: with a line of your own words ({@code words} null: the ones it was published with stay). */
    static void publish(Context c, Trip.Line shot, String level, String words, Runnable changed) {
        queue(c, shot.id, "put", level, words);
        send(c, changed);
    }

    /** 6.40: the words a shot or a trip was published with (or waits to be), "" for none. */
    static String words(Context c, String id) {
        synchronized (LOCK) {
            JSONObject e = find(outbox(c), id);
            if (e != null && e.has("words")) return e.optString("words");
            JSONObject d = done(c).optJSONObject(id);
            return d == null ? "" : d.optString("words");
        }
    }

    /** 6.40: who sees a published (or waiting) shot or trip; null when it is neither. */
    static String levelOf(Context c, String id) {
        synchronized (LOCK) {
            JSONObject e = find(outbox(c), id);
            if (e != null) return "delete".equals(e.optString("action")) ? null : level(e.optString("level"));
            JSONObject d = done(c).optJSONObject(id);
            return d == null ? null : level(d.optString("level"));
        }
    }

    /** 6.40: the guide's id on the server for a published shot or trip, or null. */
    static String guideOf(Context c, String id) {
        synchronized (LOCK) {
            JSONObject d = done(c).optJSONObject(id);
            return d == null ? null : d.optString("guide", null);
        }
    }

    /** Is something of it still in the outbox? */
    static boolean waiting(Context c, String id) {
        synchronized (LOCK) {
            return find(outbox(c), id) != null;
        }
    }

    /** 6.40: an account so new that what it publishes waits before others see it. */
    static boolean isNew(Context c) {
        long since = prefs(c).getLong("social_since", 0);
        return since > 0 && System.currentTimeMillis() / 1000L < since + HOLD_S;
    }

    /** 6.40: does this server know results, saves, replies and reports of a comment (0.11)? Its guides say so. */
    static boolean newer(Context c) { return prefs(c).getBoolean("server_11", false); }

    private static void seeServer(Context c, String path, String answer) {
        if (answer.contains("\"results\":") && !newer(c)) prefs(c).edit().putBoolean("server_11", true).apply();
    }

    /**
     * 6.40 (a new account's first guide looked lost): the server keeps a new account's guides from other people for ten
     * minutes. True while yours still waits: as the server said when it went up (0.11), else from the account's age.
     */
    static boolean held(Context c, String id) {
        synchronized (LOCK) {
            JSONObject d = done(c).optJSONObject(id);
            return d != null && LISTED.equals(level(d.optString("level"))) && d.optLong("held") > System.currentTimeMillis() / 1000L;
        }
    }

    private static final long HOLD_S = 600;

    private static long heldUntil(Context c, JSONObject guide) {
        long now = System.currentTimeMillis() / 1000L, since = prefs(c).getLong("social_since", 0);
        if (guide != null && guide.has("held")) return guide.optBoolean("held") ? Math.max(now + 60, since + HOLD_S) : 0;
        return since > 0 && now < since + HOLD_S ? since + HOLD_S : 0;
    }

    // 6.40 (a photo taken off a published shot stayed online; one added later never went up): the guide follows the
    // shot's photos; one its owner keeps on the phone is left out

    private static final String PRIVATE = "photos_private";

    /** The shot's photos that go with its guide: all but those kept on this phone. */
    static List<File> sharedPhotos(Context c, String shotId) {
        java.util.Set<String> mine = prefs(c).getStringSet(PRIVATE, new java.util.HashSet<>());
        List<File> out = new java.util.ArrayList<>();
        for (File f : Photos.list(c, shotId)) if (!mine.contains(f.getName())) out.add(f);
        return out;
    }

    /** Keep a photo off the guide (or, {@code false}, let it go with it again). */
    static void keepPrivate(Context c, File photo, boolean on) {
        java.util.Set<String> mine = new java.util.HashSet<>(prefs(c).getStringSet(PRIVATE, new java.util.HashSet<>()));
        if (on ? mine.add(photo.getName()) : mine.remove(photo.getName())) prefs(c).edit().putStringSet(PRIVATE, mine).apply();
    }

    /** Is the shot in a guide of yours, its own or its trip's? */
    static boolean inGuide(Context c, String shotId) { return !guidesWith(c, shotId).isEmpty(); }

    private static List<String> guidesWith(Context c, String shotId) {
        List<String> out = new java.util.ArrayList<>();
        synchronized (LOCK) {
            if (levelOf(c, shotId) != null) out.add(shotId);
            String trip = null;
            for (Trip.Line l : Trip.loadLines(c)) if (l.id.equals(shotId)) trip = l.trip;
            if (trip != null && levelOf(c, tripKey(trip)) != null) out.add(tripKey(trip));
        }
        return out;
    }

    /** The shot's photos changed: its guide (and its trip's) goes up again as it is now, when a network allows. */
    static void photosChanged(Context c, String shotId, Runnable changed) {
        List<String> ids = guidesWith(c, shotId);
        if (ids.isEmpty()) return;
        for (String id : ids) queue(c, id, "put", levelOf(c, id), null);
        send(c, changed);
    }

    /** What stands between the shot's guide(s) and its photos as they are here: null when all is as here, "" when it waits. */
    static String photosBehind(Context c, String shotId) {
        String why = null;
        for (String id : guidesWith(c, shotId)) {
            if (refused(id) != null) return refused(id);
            if (waiting(c, id)) why = lastError == null ? "" : lastError;
        }
        return why;
    }

    // 6.40 (privacy): a guide published by an older app says nothing of its photos (no "photos" with it), and one added
    // since was never offered for it: all of the shot's photos stay here until the owner says they go

    private static List<Trip.Line> tripShots(Context c, String key) {
        List<Trip.Line> out = new java.util.ArrayList<>();
        for (Trip.Line l : Trip.loadLines(c)) if (l.trip != null && tripKey(l.trip).equals(key) && l.timeMs > 0 && !l.todo) out.add(l);
        return out;
    }

    /** True when the shot stands in such a guide: its photos (and its trip's) are now kept here, once. */
    static boolean keepOldPhotos(Context c, String shotId) {
        boolean any = false;
        for (String id : guidesWith(c, shotId)) any |= keepOldPhotosOf(c, id);
        return any;
    }

    /** The same by the guide's own key (a shot's id, or a trip's key). */
    static boolean keepOldPhotosOf(Context c, String id) {
        List<String> of = new java.util.ArrayList<>();
        synchronized (LOCK) {
            JSONObject all = done(c), d = all.optJSONObject(id);
            if (d == null || d.has("photos") || d.optBoolean("asked")) return false;
            if (id.startsWith("trip:")) for (Trip.Line l : tripShots(c, id)) of.add(l.id);
            else of.add(id);
            for (int i = of.size() - 1; i >= 0; i--) {         // a shot whose own guide is newer: those were chosen
                JSONObject own = all.optJSONObject(of.get(i));
                if (own != null && own.has("photos")) of.remove(i);
            }
            try {
                d.put("asked", true);
            } catch (JSONException ignored) {
            }
            prefs(c).edit().putString("social_done", all.toString()).apply();
        }
        for (String shot : of) for (File f : Photos.list(c, shot)) keepPrivate(c, f, true);
        return true;
    }

    // ---- 6.40: your own guide from its page in People ----

    /** The shot's id or the trip's key a guide was published from on this phone, or null. */
    static String entryOf(Context c, String guide) {
        synchronized (LOCK) {
            JSONObject d = done(c);
            for (java.util.Iterator<String> i = d.keys(); i.hasNext(); ) {
                String k = i.next();
                if (guide.equals(d.optJSONObject(k) == null ? null : d.optJSONObject(k).optString("guide"))) return k;
            }
        }
        return null;
    }

    /** Take a guide down by its id alone: published from another phone, or before the app was installed anew. */
    static void deleteGuide(Context c, String guide, Answer cb) { act(c, "DELETE", "/api/guides/" + enc(guide), null, cb); }

    /** New words or another level for a guide whose shots are not on this phone: the rest goes back as it came. */
    static void changeGuide(Context c, JSONObject g, String level, String words, Answer cb) {
        JSONObject b = new JSONObject();
        try {
            for (String k : new String[]{"title", "city", "month", "year", "shots"}) b.put(k, g.opt(k));
            b.put("summary", words).put("level", level).put("listed", LISTED.equals(level)).put("spot", true);
        } catch (JSONException ignored) {
        }
        act(c, "PUT", "/api/guides/" + enc(g.optString("id")), b, cb);
    }

    /** Take a published shot down; waits for a network like publishing does. */
    static void unpublish(Context c, String shotId, Runnable changed) {
        queue(c, shotId, "delete", LINK);
        send(c, changed);
    }

    /** The outbox and "done" key of a trip's guide (a shot's own id never starts with this). */
    static String tripKey(String tripId) { return "trip:" + tripId; }

    /**
     * Publish a trip (5.3): one guide holding its shots (at most 20), offline first like a shot. The trip's own shots are
     * looked up again when it is sent, so a shot changed while waiting goes up as it is then.
     */
    static void publishTrip(Context c, String tripId, String name, String dates, List<Trip.Line> shots, String level, Runnable changed) {
        publishTrip(c, tripId, name, dates, shots, level, null, changed);
    }

    static void publishTrip(Context c, String tripId, String name, String dates, List<Trip.Line> shots, String level, String words, Runnable changed) {
        JSONArray ids = new JSONArray();
        for (Trip.Line l : shots) ids.put(l.id);
        REFUSED.remove(tripKey(tripId));
        synchronized (LOCK) {
            String say = words == null ? words(c, tripKey(tripId)) : words;
            JSONArray out = outbox(c), keep = new JSONArray();
            for (int i = 0; i < out.length(); i++) if (!tripKey(tripId).equals(out.optJSONObject(i).optString("id"))) keep.put(out.optJSONObject(i));
            try {
                keep.put(new JSONObject().put("id", tripKey(tripId)).put("action", "put").put("level", level)
                        .put("name", name).put("dates", dates).put("lines", ids).put("words", say).put("at", System.nanoTime()));
            } catch (JSONException ignored) {
            }
            prefs(c).edit().putString("social_outbox", keep.toString()).apply();
        }
        send(c, changed);
    }

    static void queue(Context c, String shotId, String action, String level) { queue(c, shotId, action, level, null); }

    /** {@code words} null: those it has stay (a trip's name, days and shots stay with it too). */
    private static void queue(Context c, String shotId, String action, String level, String words) {
        REFUSED.remove(shotId);
        synchronized (LOCK) {
            JSONArray out = outbox(c);
            JSONArray keep = new JSONArray();
            JSONObject was = find(out, shotId), up = done(c).optJSONObject(shotId);
            String say = words == null ? words(c, shotId) : words;
            for (int i = 0; i < out.length(); i++) if (!shotId.equals(out.optJSONObject(i).optString("id"))) keep.put(out.optJSONObject(i));
            try {
                JSONObject e = new JSONObject().put("id", shotId).put("action", action).put("level", level).put("words", say)
                        .put("at", System.nanoTime());
                for (String k : new String[]{"name", "dates", "lines"}) {
                    Object v = was != null && was.has(k) ? was.opt(k) : up == null ? null : up.opt(k);
                    if (v != null) e.put(k, v);
                }
                keep.put(e);
            } catch (JSONException ignored) {
            }
            prefs(c).edit().putString("social_outbox", keep.toString()).apply();
        }
    }

    /** Sends what is waiting, off the screen's thread. Safe to call as often as you like. */
    static void sync(Context c, Runnable changed) {
        Context app = c.getApplicationContext();
        async(() -> {
            if (syncNow(app) && changed != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(changed);
        });
    }

    /** The outbox now; {@code after} runs whatever came of it (6.40: the publish page says what did). */
    private static void send(Context c, Runnable after) {
        Context app = c.getApplicationContext();
        async(() -> {
            syncNow(app);
            if (after != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(after);
        });
    }

    /** One pass over the outbox, on this thread. True when something was sent or dropped. */
    static boolean syncNow(Context c) {
        synchronized (LOCK) {
            long until = System.currentTimeMillis() + 60_000;   // another pass (a save starts one, 5.18): wait for it, then go
            while (running && System.currentTimeMillis() < until) {
                try {
                    LOCK.wait(1000);
                } catch (InterruptedException e) {
                    return false;
                }
            }
            if (running) return false;
            running = true;
        }
        boolean moved = false;
        try {
            if (!signedIn(c)) return false;
            lastError = null;                                       // 6.40: at the start: what this pass is refused stays said
            try {
                syncCameras(c);                                     // 4.2: the cameras ride along, offline first too
                if (SavedSync.sync(c, token(c))) moved = true;      // 5.18: the saved shots and trips, both ways
                GuideSaves.sync(c, token(c));                       // 6.40: the guides kept, and the photos of others' guides
                Results.sync(c, token(c));
            } catch (IOException offline) {
                return moved;
            }
            JSONArray out;
            synchronized (LOCK) { out = outbox(c); }
            for (int i = 0; i < out.length(); i++) {
                JSONObject e = out.optJSONObject(i);
                if (e == null) continue;
                int result;
                try {
                    result = e.optString("action").equals("delete") ? sendDelete(c, e) : sendPut(c, e);
                } catch (IOException offline) {
                    return moved;                                   // no network: all that is left waits
                }
                if (result == 401) {
                    lastError = SIGN_IN_AGAIN;
                    return moved;
                }
                if (result == 0) REFUSED.remove(e.optString("id"));
                finish(c, e);
                moved = true;
            }
        } finally {
            synchronized (LOCK) { running = false; LOCK.notifyAll(); }
        }
        return moved;
    }

    /** 0 sent, 4xx something wrong with this shot (said, dropped), 401 not signed in; IOException: offline. */
    private static int sendPut(Context c, JSONObject e) throws IOException {
        if (e.optString("id").startsWith("trip:")) return sendTrip(c, e);
        Trip.Line l = null;
        for (Trip.Line x : Trip.loadLines(c)) if (x.id.equals(e.optString("id"))) l = x;
        if (l == null) return 0;                                    // the shot was removed: nothing to publish
        String level = level(e.optString("level", LINK));
        String guideId = guideId(c, l.id);
        String tok = token(c);
        Calendar cal = Calendar.getInstance(TimeZone.getDefault());
        cal.setTimeInMillis(l.timeMs > 0 ? l.timeMs : System.currentTimeMillis());
        JSONObject body = new JSONObject();
        try {
            body.put("title", l.name == null || l.name.isEmpty() ? "Shot" : l.name);
            body.put("city", l.city == null || l.city.isEmpty() ? "Other places" : l.city);
            body.put("month", cal.get(Calendar.MONTH) + 1);
            body.put("year", cal.get(Calendar.YEAR));
            body.put("summary", e.optString("words", ""));         // 6.40: your own words, or none (was a sentence the app made)
            body.put("level", level);
            body.put("listed", LISTED.equals(level));              // a 0.1 server reads only this flag
            body.put("spot", true);                                 // 6.40: the publish page says the guide shows where you stand
            JSONObject one = new JSONObject().put("name", l.name == null ? "Shot" : l.name).put("code", ShotLink.encode(l));
            zone(c, l, one);
            if (!sharedPhotos(c, l.id).isEmpty()) one.put("photo", 1);     // 5.23: the shot's own photo, shown before the landmark's
            String about = Trip.about(c, l);                              // 5.26: the planner's words for the shot (server 0.7)
            if (!about.isEmpty()) one.put("about", about);
            body.put("shots", new JSONArray().put(one));
        } catch (JSONException ex) {
            return 0;
        }
        Reply r = call(c, "PUT", "/api/guides/" + guideId, tok, body.toString().getBytes(StandardCharsets.UTF_8), "application/json");
        if (r.status == 401) return 401;
        if (r.status == 429 || r.status >= 500) throw new IOException("server busy: " + r.status);
        if (r.status != 200 && r.status != 201) {
            refuse(l.id, r.error("The server did not take this shot."));
            return 400;
        }
        // the picture the link shows, then the photos: a failure here is a network failure (the entry stays)
        byte[] card = card(c, l);
        if (card != null && card.length <= CARD_MAX) mediaPut(c, "/api/guides/" + guideId + "/card", tok, card, "image/png");
        List<File> photos = new java.util.ArrayList<>();
        for (File f : sharedPhotos(c, l.id)) if (f.length() <= PHOTO_MAX && photos.size() < Photos.MAX) photos.add(f);
        for (int i = 0; i < photos.size(); i++)
            mediaPut(c, "/api/guides/" + guideId + "/photos/" + (i + 1), tok, Files.readAllBytes(photos.get(i).toPath()), "image/jpeg");
        JSONObject now = dropPhotos(c, guideId, tok, photos.size(), Photos.MAX, l.id);
        try {
            String url = new JSONObject(r.text()).optString("url", base(c) + "/g/" + guideId);
            synchronized (LOCK) {
                JSONObject d = done(c);
                d.put(l.id, new JSONObject().put("guide", guideId).put("url", url).put("level", level).put("words", e.optString("words", ""))
                        .put("photos", photos.size()).put("held", heldUntil(c, now)));
                prefs(c).edit().putString("social_done", d.toString()).apply();
            }
        } catch (JSONException ignored) {
        }
        return 0;
    }

    /** 6.40 (server 0.11): the zone the shot's time is said in on its page, when this phone knows it. */
    private static void zone(Context c, Trip.Line l, JSONObject shot) throws JSONException {
        if (Zones.known(c, l.subLat, l.subLon)) shot.put("zone", Zones.of(c, l.subLat, l.subLon).getID());
    }

    /**
     * 6.40 (privacy: a photo taken off a published shot stayed online): the photos past the {@code sent} ones come down.
     * How many are up is what was sent last time; when that is not known (an older app's guide), what the server says.
     * Answers with the guide as it stands there, or null.
     */
    private static JSONObject dropPhotos(Context c, String guideId, String tok, int sent, int most, String id) throws IOException {
        JSONObject g = null;
        Reply r = call(c, "GET", "/api/guides/" + guideId, tok, null, null);
        if (r.status == 200 && parse(r.text()) instanceof JSONObject) g = (JSONObject) parse(r.text());
        int before;
        synchronized (LOCK) {
            JSONObject d = done(c).optJSONObject(id);
            before = d == null ? 0 : d.optInt("photos");
        }
        if (g != null) before = Math.min(most, Math.max(before, g.optInt("photos")));
        for (int n = sent + 1; n <= before; n++) {
            Reply x = call(c, "DELETE", "/api/guides/" + guideId + "/photos/" + n, tok, null, null);
            if (x.status == 429 || x.status >= 500) throw new IOException("server busy");
        }
        return g;
    }

    /** A trip as one guide: its shots in time order, a card with its cities, and up to three photos from its shots. */
    private static int sendTrip(Context c, JSONObject e) throws IOException {
        String key = e.optString("id");
        java.util.Set<String> want = new java.util.HashSet<>();
        JSONArray ids = e.optJSONArray("lines");
        String name = e.optString("name", "Trip"), dates = e.optString("dates", "");
        if (ids == null) {                        // published before 6.40, which kept none of them: the trip as it is now
            ids = new JSONArray();
            for (Trip.Line l : tripShots(c, key)) ids.put(l.id);
            for (Trip.TripDef t : Trip.loadTrips(c)) if (tripKey(t.id).equals(key)) {
                name = t.name;
                dates = Trip.dateRange(t.start, t.days);
            }
        }
        for (int i = 0; i < ids.length(); i++) want.add(ids.optString(i));
        List<Trip.Line> shots = new java.util.ArrayList<>();
        for (Trip.Line x : Trip.loadLines(c)) if (want.contains(x.id) && x.timeMs > 0 && !x.todo) shots.add(x);
        if (shots.isEmpty()) {                                      // its shots were removed: what is up stays up, and it is said
            if (guideOf(c, key) != null) refuse(key, "None of its shots is left here. Take the guide down instead.");
            return 400;
        }
        java.util.Collections.sort(shots, (a, b) -> Long.compare(a.timeMs, b.timeMs));
        if (shots.size() > 20) shots = shots.subList(0, 20);
        String level = level(e.optString("level", LINK));
        String guideId = guideId(c, key);
        String tok = token(c);
        java.util.LinkedHashMap<String, Integer> cityCount = new java.util.LinkedHashMap<>();
        for (Trip.Line l : shots) {
            String cn = l.city == null || l.city.isEmpty() ? "Other places" : l.city;
            Integer n = cityCount.get(cn);
            cityCount.put(cn, n == null ? 1 : n + 1);
        }
        String city = cityCount.keySet().iterator().next();
        Calendar cal = Calendar.getInstance(TimeZone.getDefault());
        cal.setTimeInMillis(shots.get(0).timeMs);
        JSONObject body = new JSONObject();
        try {
            JSONArray arr = new JSONArray();
            int next = 1;
            for (Trip.Line l : shots) {
                JSONObject o = new JSONObject().put("name", l.name == null || l.name.isEmpty() ? "Shot" : l.name).put("code", ShotLink.encode(l));
                zone(c, l, o);
                File own = ownPhoto(c, l);
                if (own != null && next <= TRIP_PHOTOS) o.put("photo", next++);   // 5.23: each shot's own photo, by its number
                String about = Trip.about(c, l);                          // 5.26: the planner's words for the shot (server 0.7)
                if (!about.isEmpty()) o.put("about", about);
                arr.put(o);
            }
            body.put("title", name);
            body.put("city", city);
            body.put("month", cal.get(Calendar.MONTH) + 1);
            body.put("year", cal.get(Calendar.YEAR));
            body.put("summary", e.optString("words", ""));
            body.put("spot", true);
            body.put("level", level);
            body.put("listed", LISTED.equals(level));
            body.put("shots", arr);
        } catch (JSONException ex) {
            return 0;
        }
        Reply r = call(c, "PUT", "/api/guides/" + guideId, tok, body.toString().getBytes(StandardCharsets.UTF_8), "application/json");
        if (r.status == 401) return 401;
        if (r.status == 429 || r.status >= 500) throw new IOException("server busy: " + r.status);
        if (r.status != 200 && r.status != 201) {
            refuse(key, r.error("The server did not take this trip."));
            return 400;
        }
        byte[] card = null;
        try {
            java.util.LinkedHashMap<String, ShareCard.City> cities = new java.util.LinkedHashMap<>();
            for (Trip.Line l : shots) {
                String cn = l.city == null || l.city.isEmpty() ? "Other places" : l.city;
                ShareCard.City ct = cities.get(cn);
                if (ct == null) {
                    ct = new ShareCard.City();
                    ct.name = cn;
                    if (l.city != null && !l.city.isEmpty()) ct.cover = Covers.cached(c, l.city);
                    cities.put(cn, ct);
                }
                ct.shots++;
                if (ct.cover == null && ct.photo == null) {
                    ct.photo = Landmarks.kept(c, l.subjectName, l.subLat, l.subLon);
                    if (ct.photo == null) {
                        List<File> ph = sharedPhotos(c, l.id);
                        if (!ph.isEmpty()) ct.photo = Photos.decode(ph.get(0), 900);
                    }
                }
            }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ShareCard.trip(c, name, dates, shots.size(), new java.util.ArrayList<>(cities.values()), false)
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
            card = o.toByteArray();
        } catch (Throwable t) {                                      // a card that cannot be drawn must not stop the guide
            CrashLog.caught(c, "social trip card", t);
        }
        if (card != null && card.length <= CARD_MAX) mediaPut(c, "/api/guides/" + guideId + "/card", tok, card, "image/png");
        int slot = 1;                       // 5.23: the first photo of each shot that has one, in the order the shots name them
        for (Trip.Line l : shots) {
            File f = ownPhoto(c, l);
            if (f == null || slot > TRIP_PHOTOS) continue;
            mediaPut(c, "/api/guides/" + guideId + "/photos/" + slot++, tok, Files.readAllBytes(f.toPath()), "image/jpeg");
        }
        JSONObject now = dropPhotos(c, guideId, tok, slot - 1, TRIP_PHOTOS, key);
        try {
            String url = new JSONObject(r.text()).optString("url", base(c) + "/g/" + guideId);
            synchronized (LOCK) {
                JSONObject d = done(c);
                d.put(key, new JSONObject().put("guide", guideId).put("url", url).put("level", level).put("words", e.optString("words", ""))
                        .put("name", name).put("dates", dates).put("lines", ids)
                        .put("photos", slot - 1).put("held", heldUntil(c, now)));
                prefs(c).edit().putString("social_done", d.toString()).apply();
            }
        } catch (JSONException ignored) {
        }
        return 0;
    }

    private static int sendDelete(Context c, JSONObject e) throws IOException {
        String shot = e.optString("id");
        JSONObject d;
        synchronized (LOCK) { d = done(c).optJSONObject(shot); }
        if (d == null) return 0;
        Reply r = call(c, "DELETE", "/api/guides/" + d.optString("guide"), token(c), null, null);
        if (r.status == 401) return 401;
        if (r.status == 429 || r.status >= 500) throw new IOException("server busy");
        synchronized (LOCK) {                                       // gone, or never there (404): either way it is down
            JSONObject all = done(c);
            all.remove(shot);
            prefs(c).edit().putString("social_done", all.toString()).apply();
        }
        return 0;
    }

    static final int TRIP_PHOTOS = 20;

    /** A shot's first photo small enough to send, or null. */
    private static File ownPhoto(Context c, Trip.Line l) {
        for (File f : sharedPhotos(c, l.id)) if (f.length() <= PHOTO_MAX) return f;
        return null;
    }

    // ---- 5.23 (owner: "I should be able to add an avatar"): a square JPEG, public on your page

    private static final java.util.Map<String, android.graphics.Bitmap> AVATARS = new java.util.HashMap<>();
    private static final java.util.Set<String> AVATAR_ASKING = new java.util.HashSet<>();
    private static final java.util.Map<String, java.util.List<java.util.function.Consumer<android.graphics.Bitmap>>> AVATAR_WAIT = new java.util.HashMap<>();

    private static File avatarFile(Context c, String handle, long version) {
        return new File(new File(c.getFilesDir(), "avatars"), handle + "-" + version + ".jpg");
    }

    /** A person's avatar (version 0: none): from memory, this phone, or the server; null when none can be had. */
    static void avatar(Context c, String handle, long version, java.util.function.Consumer<android.graphics.Bitmap> got) {
        if (handle == null || handle.isEmpty() || version <= 0) return;
        String key = handle + "-" + version;
        android.graphics.Bitmap have = AVATARS.get(key);
        if (have != null) {
            got.accept(have);
            return;
        }
        synchronized (AVATAR_WAIT) {
            AVATAR_WAIT.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(got);
            if (!AVATAR_ASKING.add(key)) return;
        }
        Context app = c.getApplicationContext();
        async(() -> {
            android.graphics.Bitmap b = null;
            File f = avatarFile(app, handle, version);
            try {
                if (f.isFile()) b = android.graphics.BitmapFactory.decodeFile(f.getPath());
                if (b == null) {
                    Reply r = call(app, "GET", "/u/" + enc(handle) + "/avatar.jpg", null, null, null);
                    if (r.status == 200) {
                        b = android.graphics.BitmapFactory.decodeByteArray(r.body, 0, r.body.length);
                        if (b != null) {
                            File[] old = f.getParentFile().listFiles((d, n) -> n.startsWith(handle + "-"));
                            if (old != null) for (File o : old) o.delete();
                            f.getParentFile().mkdirs();
                            Files.write(f.toPath(), r.body);
                        }
                    }
                }
            } catch (IOException | RuntimeException ignored) {
            }
            final android.graphics.Bitmap bm = b;
            toMain(() -> {
                java.util.List<java.util.function.Consumer<android.graphics.Bitmap>> waiting;
                synchronized (AVATAR_WAIT) {
                    AVATAR_ASKING.remove(key);
                    waiting = AVATAR_WAIT.remove(key);
                }
                if (bm != null) AVATARS.put(key, bm);
                if (bm != null && waiting != null) for (java.util.function.Consumer<android.graphics.Bitmap> w : waiting) w.accept(bm);
            });
        });
    }

    /** The picture chosen, cut to a square from its middle, 480 px, without its EXIF. */
    static byte[] avatarJpeg(Context c, android.net.Uri src) {
        try (java.io.InputStream in = c.getContentResolver().openInputStream(src)) {
            byte[] clean = in == null ? null : Photos.clean(in);
            if (clean == null) return null;
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeByteArray(clean, 0, clean.length);
            if (b == null) return null;
            int side = Math.min(b.getWidth(), b.getHeight());
            android.graphics.Bitmap sq = android.graphics.Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
            android.graphics.Bitmap out = android.graphics.Bitmap.createScaledBitmap(sq, Math.min(480, side), Math.min(480, side), true);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, o);
            return o.toByteArray();
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    /** Puts your avatar on the server (null: takes it off); the answer is {avatar: version}. */
    static void setAvatar(Context c, byte[] jpeg, Answer cb) {
        Context app = c.getApplicationContext();
        if (!signedIn(app)) {
            toMain(() -> cb.answer("Make an account first, in Settings.", null, false));
            return;
        }
        async(() -> {
            String error = null;
            Object json = null;
            try {
                Reply r = call(app, jpeg == null ? "DELETE" : "PUT", "/api/me/avatar", token(app), jpeg, jpeg == null ? null : "image/jpeg");
                if (r.status >= 200 && r.status < 300) {
                    json = r.body.length == 0 ? new JSONObject() : parse(r.text());
                    long v = json instanceof JSONObject ? ((JSONObject) json).optLong("avatar") : 0;
                    String h = handle(app);
                    if (jpeg != null && v > 0 && !h.isEmpty()) {
                        File f = avatarFile(app, h, v);
                        File[] old = f.getParentFile() == null ? null : f.getParentFile().listFiles((d, n) -> n.startsWith(h + "-"));
                        if (old != null) for (File o : old) o.delete();
                        f.getParentFile().mkdirs();
                        Files.write(f.toPath(), jpeg);
                    }
                } else error = r.status == 404 ? "The server does not take avatars yet: it needs its update." : failure(r);
            } catch (IOException e) {
                error = NEEDS_NETWORK;
            }
            final String er = error;
            final Object js = json;
            toMain(() -> cb.answer(er, js, false));
        });
    }

    private static void mediaPut(Context c, String path, String tok, byte[] bytes, String type) throws IOException {
        Reply r = call(c, "PUT", path, tok, bytes, type);
        if (r.status == 429 || r.status >= 500) throw new IOException("server busy");
        // a 400 (too big, not the right kind) is left: the guide still stands without that picture
    }

    private static byte[] card(Context c, Trip.Line l) {
        try {
            ShareCard.Data d = new ShareCard.Data();
            d.title = l.name == null || l.name.isEmpty() ? "Shot" : l.name;
            d.city = l.city == null || l.city.isEmpty() ? null : l.city;
            d.moon = l.moon;
            d.moment = (l.moon ? "Moon " : "Sun ") + l.where() + (l.timeMs > 0 ? " · " + Fmt.when(c, l.timeMs, TimeZone.getDefault()) : "");
            d.detail = l.subjectName != null && !l.subjectName.equals(d.title) ? l.subjectName : null;
            d.hasLine = true;
            d.youLat = l.youLat; d.youLon = l.youLon; d.subLat = l.subLat; d.subLon = l.subLon;
            ShareCard.moment(c, d, l, TimeZone.getDefault());
            List<File> ph = sharedPhotos(c, l.id);
            if (!ph.isEmpty()) d.photo = Photos.decode(ph.get(0), 1600);
            android.graphics.Bitmap b = ShareCard.shot(c, d, false);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
            return o.toByteArray();
        } catch (Throwable t) {                                      // a card that cannot be drawn must not stop the guide
            CrashLog.caught(c, "social card", t);
            return null;
        }
    }

    /** The shot's guide id on the server: the same for ever, made once. */
    static String guideId(Context c, String shotId) {
        synchronized (LOCK) {
            JSONObject d = done(c).optJSONObject(shotId);
            if (d != null && !d.optString("guide").isEmpty()) return d.optString("guide");
            SharedPreferences p = prefs(c);
            JSONObject ids;
            try {
                ids = new JSONObject(p.getString("social_ids", "{}"));
            } catch (JSONException e) {
                ids = new JSONObject();
            }
            String id = ids.optString(shotId, "");
            if (id.isEmpty()) {
                id = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                try {
                    ids.put(shotId, id);
                } catch (JSONException ignored) {
                }
                p.edit().putString("social_ids", ids.toString()).apply();
            }
            return id;
        }
    }

    /** Sent: the entry goes, unless it was asked for again while it was on its way (6.40: that change was lost). */
    private static void finish(Context c, JSONObject sent) {
        synchronized (LOCK) {
            JSONArray out = outbox(c), keep = new JSONArray();
            for (int i = 0; i < out.length(); i++) {
                JSONObject o = out.optJSONObject(i);
                if (!sent.toString().equals(o.toString())) keep.put(o);
            }
            prefs(c).edit().putString("social_outbox", keep.toString()).apply();
        }
    }

    private static JSONArray outbox(Context c) {
        try {
            return new JSONArray(prefs(c).getString("social_outbox", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static JSONObject done(Context c) {
        try {
            return new JSONObject(prefs(c).getString("social_done", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static JSONObject find(JSONArray a, String id) {
        for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) return a.optJSONObject(i);
        return null;
    }

    /** A shot or trip saved or removed on this phone: the account's copy follows when there is a network. */
    static void savedChanged(Context c) {
        if (signedIn(c)) sync(c, null);
    }

    // ------------------------------------------------------------------ cameras (4.2, server 0.3)

    /**
     * The cameras changed on this phone: send them when there is a network (the outbox's own pass). Owner, 2026-11-28:
     * "cameras can be saved in user profile".
     */
    static void putCameras(Context c) {
        if (signedIn(c)) sync(c, null);
    }

    /** Cameras changed on this phone go up (the outbox's pass). Throws when there is no network: tried again next pass. */
    static void syncCameras(Context c) throws IOException {
        android.content.SharedPreferences sp = prefs(c);
        if (!sp.getBoolean("cameras_pulled", false) && !Cameras.fromJson(sp.getString("cameras", "[]")).isEmpty()) {
            // 6.9: the first pass after signing in or up: the gear set on this phone (the first start's Your gear, before an
            // account) joins the account's, instead of writing over it
            Reply got = call(c, "GET", "/api/me/cameras", token(c), null, null);
            if (got.status == 200) {
                List<Cameras.Camera> account = Cameras.fromJson(got.text());
                List<Cameras.Camera> mine = Cameras.fromJson(sp.getString("cameras", "[]"));
                List<Cameras.Camera> both = Cameras.merge(mine, account);
                String json = Cameras.toJson(both).toString();
                android.content.SharedPreferences.Editor e = sp.edit().putBoolean("cameras_pulled", true).putString("cameras", json);
                e.putBoolean("cameras_dirty", sp.getBoolean("cameras_dirty", false) || both.size() != account.size()).apply();
            } else if (got.status == 404) sp.edit().putBoolean("cameras_pulled", true).apply();   // an older server
        }
        if (!sp.getBoolean("cameras_dirty", false)) return;
        Reply r = call(c, "PUT", "/api/me/cameras", token(c), sp.getString("cameras", "[]").getBytes(StandardCharsets.UTF_8),
                "application/json");
        if (r.status >= 200 && r.status < 300) sp.edit().putBoolean("cameras_dirty", false).apply();
    }

    /**
     * None on this phone: the profile's cameras come down (a new phone, the same account), once. Asked when the AI planner
     * opens; {@code got} runs on the main thread when some came.
     */
    static void pullCameras(Context c, Runnable got) {
        Context app = c.getApplicationContext();
        android.content.SharedPreferences sp = prefs(app);
        if (!signedIn(app) || sp.getBoolean("cameras_pulled", false) || !Cameras.fromJson(sp.getString("cameras", "[]")).isEmpty()) return;
        async(() -> {
            try {
                Reply r = call(app, "GET", "/api/me/cameras", token(app), null, null);
                if (r.status != 200) return;
                sp.edit().putBoolean("cameras_pulled", true).apply();
                if (Cameras.fromJson(r.text()).isEmpty() || !Cameras.fromJson(sp.getString("cameras", "[]")).isEmpty()) return;
                sp.edit().putString("cameras", r.text()).apply();
                toMain(got);
            } catch (IOException offline) {
                // asked again the next time the planner opens
            }
        });
    }

    // ------------------------------------------------------------------ people, likes, feed (server 0.2)

    /** An answer on the main thread: the server's words as {@code error} (null when all is well), the JSON (a JSONObject or a
     *  JSONArray; null for "no content" or when there is nothing to show), and whether it is the last good answer from the
     *  cache because there was no network. */
    interface Answer {
        void answer(String error, Object json, boolean cached);
    }

    static final String NEEDS_NETWORK = "Needs a network";

    static void profile(Context c, String handle, Answer cb) { get(c, personPath(handle), cb, true); }

    static void network(Context c, Answer cb) { get(c, "/api/me/network", cb); }

    /** 5.16: a guide's own result photo (1 to 3), from its public page; null when it has none or there is no network. */
    static void guidePhoto(Context c, String guideId, int n, java.util.function.Consumer<android.graphics.Bitmap> got) {
        Context app = c.getApplicationContext();
        async(() -> {
            android.graphics.Bitmap b = null;
            try {
                String tk = signedIn(app) ? token(app) : null;      // 5.23: a friends-only guide's photos too
                Reply r = call(app, "GET", "/g/" + guideId + "/photo/" + n + ".jpg", tk, null, null);
                if (r.status == 200) b = android.graphics.BitmapFactory.decodeByteArray(r.body, 0, r.body.length);
            } catch (IOException | RuntimeException ignored) {
            }
            final android.graphics.Bitmap bm = b;
            toMain(() -> got.accept(bm));
        });
    }

    /** 6.31 (server 0.9): a page of the feed or Explore, after the guide last shown ({@code last} null: the first). */
    static String feedPath(boolean explore, JSONObject last) {
        return (explore ? "/api/explore" : "/api/feed")
                + (last == null ? "" : "?before=" + last.optLong("updated") + "&after=" + enc(last.optString("id")));
    }

    static String cityPath(String slug) { return "/api/cities/" + enc(slug) + "/guides"; }

    static String personPath(String handle) { return "/api/people/" + enc(handle); }

    /** What happened to you; 0.11 adds photos shot after your guide, saves and replies when asked for them. */
    static final String ACTIVITY = "/api/me/activity?kinds=2";

    /** 6.31 (server 0.9): whether a handle can be had: {handle, free, reason}. Anyone may ask. */
    static void handleFree(Context c, String handle, Answer cb) {
        get(c, "/api/handles/" + enc(handle.trim().replaceFirst("^@", "").toLowerCase(java.util.Locale.ROOT)), cb, true);
    }

    /** One guide, as a list gives it (an activity's guide opened). */
    static void guide(Context c, String id, Answer cb) { get(c, "/api/guides/" + enc(id), cb, true); }

    /** A guide's comments, oldest first; anyone who may see the guide. */
    static void comments(Context c, String guide, Answer cb) { get(c, "/api/guides/" + enc(guide) + "/comments", cb, true); }

    /** {@code parent}: the comment it answers, or null. */
    static void comment(Context c, String guide, String text, String parent, Answer cb) {
        JSONObject b = new JSONObject();
        try {
            b.put("text", text);
            if (parent != null) b.put("parent", parent);
        } catch (JSONException ignored) {
        }
        act(c, "POST", "/api/guides/" + enc(guide) + "/comments", b, cb);
    }

    static void deleteComment(Context c, String id, Answer cb) { act(c, "DELETE", "/api/comments/" + enc(id), null, cb); }

    /** What happened to me: {unread, items}. */
    static void activity(Context c, Answer cb) { get(c, ACTIVITY, cb); }

    static void activitySeen(Context c) { act(c, "POST", "/api/me/activity/seen", null, (e, j, ca) -> { }); }

    /** Reports a guide (the server hides it after a few reports). */
    static void report(Context c, String guide, String reason, Answer cb) {
        JSONObject b = new JSONObject();
        try {
            b.put("reason", reason);
        } catch (JSONException ignored) {
        }
        act(c, "POST", "/api/guides/" + enc(guide) + "/report", b, cb);
    }

    /** 6.40: a comment, a result or a person reported ({@code kind}). */
    static void report(Context c, String kind, String id, String reason, Answer cb) {
        JSONObject b = new JSONObject();
        try {
            b.put("kind", kind).put("id", id).put("reason", reason);
        } catch (JSONException ignored) {
        }
        act(c, "POST", "/api/report", b, cb);
    }

    static void deleteResult(Context c, String id, Answer cb) { act(c, "DELETE", "/api/results/" + enc(id), null, cb); }

    /** Someone's photo of a guide ("/r/{id}.jpg"), or null. */
    static void picture(Context c, String path, java.util.function.Consumer<android.graphics.Bitmap> got) {
        Context app = c.getApplicationContext();
        async(() -> {
            android.graphics.Bitmap b = null;
            try {
                Reply r = call(app, "GET", path, null, null, null);
                if (r.status == 200) b = android.graphics.BitmapFactory.decodeByteArray(r.body, 0, r.body.length);
            } catch (IOException ignored) {
            }
            final android.graphics.Bitmap bm = b;
            toMain(() -> got.accept(bm));
        });
    }

    static void search(Context c, String q, Answer cb) { get(c, "/api/people?q=" + urlEncode(q.trim()), cb); }

    static void saveProfile(Context c, String handle, String name, String bio, Answer cb) {
        JSONObject b = new JSONObject();
        try {
            if (handle != null) b.put("handle", handle);
            if (name != null) b.put("name", name);
            if (bio != null) b.put("bio", bio);
        } catch (JSONException ignored) {
        }
        act(c, "PUT", "/api/me/profile", b, cb);
    }

    static void follow(Context c, String handle, Answer cb) { act(c, "POST", "/api/people/" + enc(handle) + "/follow", null, cb); }

    static void unfollow(Context c, String handle, Answer cb) { act(c, "DELETE", "/api/people/" + enc(handle) + "/follow", null, cb); }

    static void befriend(Context c, String handle, Answer cb) { act(c, "POST", "/api/people/" + enc(handle) + "/friend", null, cb); }

    static void unfriend(Context c, String handle, Answer cb) { act(c, "DELETE", "/api/people/" + enc(handle) + "/friend", null, cb); }

    static void block(Context c, String handle, Answer cb) { act(c, "POST", "/api/people/" + enc(handle) + "/block", null, cb); }

    static void unblock(Context c, String handle, Answer cb) { act(c, "DELETE", "/api/people/" + enc(handle) + "/block", null, cb); }

    /** Like the guide (photo 0) or one of its photos (1 to 3). */
    static void like(Context c, String guide, int photo, Answer cb) { act(c, "POST", likePath(guide, photo), null, cb); }

    static void unlike(Context c, String guide, int photo, Answer cb) { act(c, "DELETE", likePath(guide, photo), null, cb); }

    private static String likePath(String guide, int photo) {
        return "/api/guides/" + enc(guide) + (photo > 0 ? "/photos/" + photo : "") + "/like";
    }

    /** A path part. The "UTF-8" String overload: the Charset one is Android 13 (minSdk is 24; ApiLevelTest guards it). */
    static String enc(String s) { return urlEncode(s).replace("+", "%20"); }

    static String urlEncode(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);                    // UTF-8 is always there
        }
    }

    // the last good answers, a file each in the cache folder (6.40: they sat in one preference, read whole for each page)

    private static File answerFile(Context c, String path) {
        return new File(new File(c.getCacheDir(), "people"), Integer.toHexString(path.hashCode()) + "-" + path.length() + ".json");
    }

    /** The last good answer for a path, or null: what People shows at once, before the new one. */
    static Object cached(Context c, String path) {
        File f = answerFile(c, path);
        if (!f.isFile()) return null;
        try {
            return parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        }
    }

    private static void remember(Context c, String path, String raw) {
        File f = answerFile(c, path), dir = f.getParentFile();
        try {
            dir.mkdirs();
            File[] all = dir.listFiles();
            if (all != null && all.length > 80) for (File o : all) o.delete();      // small: a handful of screens
            Files.write(f.toPath(), raw.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    private static void forgetAnswers(Context c) {
        File[] all = new File(c.getCacheDir(), "people").listFiles();
        if (all != null) for (File o : all) o.delete();
    }

    /** A read: answers from the server and keeps it; with no network, the last good answer and "Needs a network". */
    static void get(Context c, String path, Answer cb) { get(c, path, cb, false); }

    /** 6.40: an answer read on this (worker) thread, with an account when there is one; null when there is none. */
    static Object fetch(Context c, String path) {
        Context app = c.getApplicationContext();
        try {
            Reply r = call(app, "GET", path, signedIn(app) ? token(app) : null, null, null);
            return r.status == 200 ? parse(r.text()) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** {@code open}: the server answers anyone, so a phone with no account asks too (without a token). */
    static void get(Context c, String path, Answer cb, boolean open) {
        Context app = c.getApplicationContext();
        if (!open && !signedIn(app)) {
            toMain(() -> cb.answer("Make an account first, in Settings.", cached(app, path), cached(app, path) != null));
            return;
        }
        async(() -> {
            String error = null;
            Object json = null;
            boolean cache = false;
            try {
                Reply r = call(app, "GET", path, token(app), null, null);
                if (r.status == 200) {
                    json = parse(r.text());
                    remember(app, path, r.text());
                    seeServer(app, path, r.text());
                    if (path.equals("/api/me") && json instanceof JSONObject)
                        prefs(app).edit().putString("social_handle", ((JSONObject) json).optString("handle"))
                                .putLong("social_avatar", ((JSONObject) json).optLong("avatar")).apply();
                } else error = failure(r);
            } catch (IOException e) {
                error = NEEDS_NETWORK;
                json = cached(app, path);
                cache = json != null;
            }
            final String er = error;
            final Object js = json;
            final boolean ca = cache;
            toMain(() -> cb.answer(er, js, ca));
        });
    }

    /** A change: needs the network, never cached. */
    private static void act(Context c, String method, String path, JSONObject body, Answer cb) {
        Context app = c.getApplicationContext();
        if (!signedIn(app)) {
            toMain(() -> cb.answer("Make an account first, in Settings.", null, false));
            return;
        }
        async(() -> {
            String error = null;
            Object json = null;
            try {
                Reply r = call(app, method, path, token(app), body == null ? null : body.toString().getBytes(StandardCharsets.UTF_8),
                        body == null ? null : "application/json");
                if (r.status >= 200 && r.status < 300) json = r.body.length == 0 ? null : parse(r.text());
                else error = failure(r);
            } catch (IOException e) {
                error = NEEDS_NETWORK;
            }
            final String er = error;
            final Object js = json;
            toMain(() -> cb.answer(er, js, false));
        });
    }

    private static String failure(Reply r) {
        return r.status == 401 ? "Your account was not accepted. Sign in again in Settings." : r.error("The server could not do that.");
    }

    private static Object parse(String text) {
        try {
            return text.trim().startsWith("[") ? new JSONArray(text) : new JSONObject(text);
        } catch (JSONException e) {
            return null;
        }
    }

    private static void toMain(Runnable r) { new android.os.Handler(android.os.Looper.getMainLooper()).post(r); }

    // ------------------------------------------------------------------ plumbing

    /** A server's answer. */
    static final class Reply {
        int status;
        byte[] body = new byte[0];

        String text() { return new String(body, StandardCharsets.UTF_8); }

        /** The server's own sentence when it sent one. */
        String error(String fallback) {
            try {
                return new JSONObject(text()).optString("error", fallback);
            } catch (JSONException e) {
                return fallback;
            }
        }
    }

    /** One request. Throws IOException when the server cannot be reached (offline, no route, timeout). */
    static Reply call(Context c, String method, String path, String token, byte[] body, String type) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(base(c) + path).openConnection();
        h.setRequestMethod(method);
        h.setConnectTimeout(8000);
        h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", Places.USER_AGENT);
        if (token != null && !token.isEmpty()) h.setRequestProperty("Authorization", "Bearer " + token);
        if (body != null) {
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(body.length);
            h.setRequestProperty("Content-Type", type);
            try (OutputStream o = h.getOutputStream()) {
                o.write(body);
            }
        }
        Reply r = new Reply();
        r.status = h.getResponseCode();
        InputStream in = r.status >= 400 ? h.getErrorStream() : h.getInputStream();
        if (in != null) {
            try (InputStream i = in) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = i.read(buf)) > 0) o.write(buf, 0, n);
                r.body = o.toByteArray();
            }
        }
        h.disconnect();
        return r;
    }

    private static void async(Runnable r) {
        Thread t = new Thread(() -> {
            try {
                r.run();
            } catch (Throwable ignored) {                           // the network side never closes the app
            }
        }, "social");
        t.setDaemon(true);
        t.start();
    }
}
