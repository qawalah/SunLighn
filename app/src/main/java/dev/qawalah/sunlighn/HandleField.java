package dev.qawalah.sunlighn;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.Locale;

/**
 * 6.31 (critique S-12, a sign-up made for a social profile): the handle chosen when an account is made, "@sara_k", with a
 * line under it that says as it is typed whether it can be had ("@sara_k is free", "@sara is taken", what a handle may
 * be). It starts from the name typed above it until it is typed in itself. Left empty, the server makes one from the name.
 */
final class HandleField {
    final LinearLayout view;
    final EditText field;
    private final TextView line;
    private final Ui.Palette p;
    private final android.os.Handler later = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pending;
    private boolean typed;           // typed in itself: the name no longer fills it
    private boolean filling;
    private String asked = "";
    private String own = "";         // 6.32: on the profile, the handle the account has now
    private boolean locked;

    HandleField(Context c, Ui.Palette p, EditText name) {
        this.p = p;
        view = new LinearLayout(c);
        view.setOrientation(LinearLayout.VERTICAL);
        field = new EditText(c);
        Ui.ink(field, p);
        field.setSingleLine(true);
        field.setHint("Handle, like sara_k (people find you by it)");
        field.setTextSize(16);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(21)});
        view.addView(field, new LinearLayout.LayoutParams(-1, -2));
        line = Ui.text(c, "", 13, 500, p.muted);
        line.setPadding(Ui.dp(c, 4), Ui.dp(c, 2), 0, 0);
        line.setVisibility(View.GONE);
        line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        view.addView(line, new LinearLayout.LayoutParams(-1, -2));
        // 6.40 (testers got "mona_testmona_test_ro"): while the name fills it, a touch selects it all, so typing replaces it
        field.setSelectAllOnFocus(true);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) {
                if (!filling) typed = e.length() > 0;
                field.setSelectAllOnFocus(!typed);
                check();
            }
        });
        if (name != null) name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) {
                if (!typed) fill(suggest(e.toString()));
            }
        });
    }

    /** Words the app puts in: the name still fills it afterwards. */
    void fill(String handle) {
        filling = true;
        field.setText(handle);
        filling = false;
    }

    /**
     * 6.32 (the profile's Edit profile): the field holds the account's handle; it says so rather than "taken", and while
     * the handle may not change yet (once in 30 days, server 0.10's handleNext, in seconds) it is shut and says when.
     */
    HandleField yours(String handle, long nextSec) {
        own = clean(handle == null ? "" : handle);
        typed = true;
        fill(own);
        locked = nextSec * 1000L > System.currentTimeMillis();
        field.setEnabled(!locked);
        if (locked) {
            field.setAlpha(0.6f);
            say("You can change it again on " + Fmt.dayShort(field.getContext(), nextSec * 1000L, java.util.TimeZone.getDefault())
                    + ". It changes once in 30 days.", false);
        } else {
            say("Your handle. It can change once in 30 days.", false);
        }
        return this;
    }

    /** The handle as the server takes it: lowercase, no "@". */
    String handle() { return clean(field.getText().toString()); }

    static String clean(String s) { return s.trim().replaceFirst("^@", "").toLowerCase(Locale.ROOT); }

    /** A first guess from the name, as the server makes one: Latin letters and digits, joined by underscores. */
    static String suggest(String name) {
        String n = java.text.Normalizer.normalize(name == null ? "" : name, java.text.Normalizer.Form.NFKD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (n.length() > 16) n = n.substring(0, 16).replaceAll("_+$", "");
        return n.length() < 3 ? "" : n;
    }

    /** What is wrong with the handle as it is written, or "" when it may be asked for. */
    static String problem(String h) {
        if (h.isEmpty()) return "";
        if (h.length() < 3) return "A handle has at least 3 characters.";
        if (h.length() > 20) return "A handle has at most 20 characters.";
        if (!h.matches("[a-z0-9_]+")) return "A handle has only the letters a to z, digits and underscores.";
        return "";
    }

    private void check() {
        if (pending != null) later.removeCallbacks(pending);
        String h = handle();
        if (locked) return;
        if (!own.isEmpty() && h.equals(own)) {
            say("Your handle. It can change once in 30 days.", false);
            return;
        }
        if (h.isEmpty()) {
            line.setVisibility(View.GONE);
            return;
        }
        String wrong = problem(h);
        if (!wrong.isEmpty()) {
            say(wrong, true);
            return;
        }
        say("Checking @" + h + "…", false);
        pending = () -> {
            asked = h;
            Social.handleFree(field.getContext(), h, (error, json, cached) -> {
                if (!h.equals(asked) || !h.equals(handle())) return;
                if (cached || error != null || !(json instanceof JSONObject)) {
                    say(own.isEmpty() ? "Checked when the account is made." : "Checked when you save.", false);
                    return;
                }
                JSONObject o = (JSONObject) json;
                if (o.optBoolean("free")) say("@" + h + " is free.", false);
                else if ("taken".equals(o.optString("reason"))) say("@" + h + " is taken. Try another.", true);
                else if ("reserved".equals(o.optString("reason"))) say("@" + h + " is kept for the app. Try another.", true);
                else say(o.optString("reason", "Not a handle."), true);
            });
        };
        later.postDelayed(pending, 400);
    }

    private void say(String words, boolean bad) {
        line.setText(words);
        line.setTextColor(bad ? p.bad : p.muted);
        line.setVisibility(View.VISIBLE);
    }
}
