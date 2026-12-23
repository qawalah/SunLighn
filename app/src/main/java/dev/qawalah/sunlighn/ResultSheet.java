package dev.qawalah.sunlighn;

import android.app.Activity;
import android.net.Uri;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.Consumer;

/** 6.40: "I shot this": the photo you took of someone's guide, how it was, which of its shots, and up it goes. */
final class ResultSheet extends OverPage {
    private final Consumer<Consumer<Uri>> pick;
    private final JSONObject guide;
    private final Runnable changed;
    private Uri photo;
    private android.graphics.Bitmap seen;
    private String words = "";
    private int shot;
    private boolean sent;

    /** {@code pick}: the phone's picker. {@code photo}: one already chosen, or null. {@code changed}: it is up. */
    static void open(Activity a, Ui.Palette p, JSONObject guide, Uri photo, Consumer<Consumer<Uri>> pick, Runnable changed) {
        ResultSheet s = new ResultSheet(a, p, guide, pick, changed);
        s.show();
        if (photo != null) s.take(photo);
    }

    private ResultSheet(Activity a, Ui.Palette p, JSONObject guide, Consumer<Consumer<Uri>> pick, Runnable changed) {
        super(a, p, "I shot this", false);
        this.guide = guide;
        this.pick = pick;
        this.changed = changed;
        form();
    }

    private void take(Uri uri) {
        new Thread(() -> {
            android.graphics.Bitmap b = null;
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                byte[] jpeg = in == null ? null : Photos.clean(in);
                if (jpeg != null) b = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
            } catch (IOException | SecurityException ignored) {
            }
            final android.graphics.Bitmap got = b;
            a.runOnUiThread(() -> {
                if (got == null) {
                    android.widget.Toast.makeText(a, "This photo could not be opened. Choose another.", android.widget.Toast.LENGTH_LONG).show();
                    return;
                }
                photo = uri;
                seen = got;
                form();
            });
        }).start();
    }

    private void form() {
        body.removeAllViews();
        foot.removeAllViews();
        String by = guide.optString("author");
        TextView whose = Ui.text(a, Trip.shownName(guide.optString("title")) + (by.isEmpty() ? "" : ", a guide by " + by), 15, 400, p.muted);
        body.addView(whose, under(a, 0));
        if (seen == null) body.addView(PublishSheet.addPhoto(a, p, "Add your photo", () -> pick.accept(this::take)), size(176));
        else {
            android.widget.FrameLayout f = PublishSheet.framed(a, p, seen);
            f.setContentDescription("Your photo. Tap to choose another");
            f.setClickable(true);
            f.setOnClickListener(v -> pick.accept(this::take));
            body.addView(f, size(Math.min(380, a.getResources().getConfiguration().screenHeightDp * 46 / 100)));
        }
        body.addView(PublishSheet.wordsField(a, p, "How was it?", "Where you stood, what the light did.", 200, words, t -> words = t), under(a, 18));
        JSONArray shots = guide.optJSONArray("shots");
        int n = shots == null ? 0 : shots.length();
        if (n > 1) {
            String[] names = new String[n];
            for (int i = 0; i < n; i++) names[i] = (i + 1) + ". " + shots.optJSONObject(i).optString("name");
            LinearLayout holder = new LinearLayout(a);
            Runnable[] paint = new Runnable[1];
            paint[0] = () -> {
                holder.removeAllViews();
                holder.addView(Ui.dropdown(a, p, "Which shot", names, shot, i -> {
                    shot = i;
                    paint[0].run();
                }), new LinearLayout.LayoutParams(-1, -2));
            };
            paint[0].run();
            body.addView(holder, under(a, 14));
        }
        body.addView(Ui.note(a, p, Ui.Icon.HOME, "Only a photo you took. Nobody's home."), under(a, 12));
        TextView go = Ui.button(a, p, "Add my photo", true);
        go.setAlpha(seen == null ? 0.45f : 1f);
        go.setOnClickListener(v -> {
            if (seen == null) pick.accept(this::take);           // the one thing missing
            else send();
        });
        foot.addView(go, under(a, 0));
    }

    private LinearLayout.LayoutParams size(int dp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, Ui.dp(a, dp));
        l.topMargin = Ui.dp(a, 12);
        return l;
    }

    private void send() {
        if (sent) return;
        sent = true;
        say("Sending your photo…", "It goes up on its own if you close this.");
        new Thread(() -> {
            String id = null;
            try (InputStream in = a.getContentResolver().openInputStream(photo)) {
                if (in != null) id = Results.add(a, in, guide.optString("id"), shot + 1, words);
            } catch (IOException | SecurityException ignored) {
            }
            Social.syncNow(a);
            final String rid = id, error = id == null ? null : Social.refused(id);
            a.runOnUiThread(() -> {
                changed.run();
                if (rid == null) retry("That did not work", "The photo could not be read. Choose it again.");
                else if (Results.waiting(a, rid) && Social.SIGN_IN_AGAIN.equals(Social.lastError))
                    say("It is not up yet", Social.SIGN_IN_AGAIN);
                else if (Results.waiting(a, rid)) say("It waits for a network", "It goes up by itself when you have one.");
                else if (error != null) retry("Your photo was not added", error);
                else say("Your photo is up", Social.isNew(a) ? "Others see it in about 10 minutes." : "It is under the guide.");
            });
        }).start();
    }

    /** Why it did not go, and back to the page with the photo and the words as they were. */
    private void retry(String title, String line) {
        say(title, line);
        foot.removeAllViews();
        TextView again = Ui.button(a, p, "Change it", true);
        again.setOnClickListener(v -> {
            sent = false;
            title("I shot this");
            form();
        });
        foot.addView(again, under(a, 0));
    }

    private void say(String title, String line) {
        title(title);
        body.removeAllViews();
        foot.removeAllViews();
        TextView t = Ui.text(a, line, 17, 400, p.text);
        t.setGravity(Gravity.START);
        t.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(t, under(a, 0));
        TextView ok = Ui.button(a, p, "Done", false);
        ok.setOnClickListener(v -> close());
        foot.addView(ok, under(a, 0));
    }
}
