package dev.qawalah.sunlighn;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 6.40 (an account was asked for in Settings, and what you were doing was lost): the account's three fields, put into the
 * page that needs one: a name, a handle and a password, or, for someone who has an account, the name and password.
 */
final class AccountFields {
    final LinearLayout view;
    final EditText name, password;
    private final HandleField handle;
    private final TextView problem, other;
    private final Activity a;
    private final Runnable changed;
    boolean signIn;
    private boolean busy;

    /** {@code changed}: the fields turned from a new account to one you have, or back (the main key's words follow). */
    AccountFields(Activity a, Ui.Palette p, Runnable changed) {
        this.a = a;
        this.changed = changed;
        view = OverPage.column(a);
        name = field(p, "Your name (shown on your guides)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        view.addView(name);
        handle = new HandleField(a, p, name);
        handle.field.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        view.addView(handle.view);
        password = field(p, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        view.addView(password);
        problem = Ui.text(a, "", 14, 500, p.bad);
        problem.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        problem.setVisibility(View.GONE);
        view.addView(problem, OverPage.under(a, 8));
        other = Ui.text(a, "", 15, 600, Ui.readable(p.accent));
        other.setGravity(android.view.Gravity.CENTER_VERTICAL);
        other.setMinHeight(Ui.dp(a, 48));
        other.setClickable(true);
        Ui.pressable(other);
        Ui.asButton(other);
        other.setOnClickListener(v -> turn());
        view.addView(other, OverPage.under(a, 4));
        paint();
    }

    private EditText field(Ui.Palette p, String hint, int type) {
        EditText f = new EditText(a);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setHint(hint);
        f.setTextSize(16);
        f.setInputType(type);
        f.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        f.setMinHeight(Ui.dp(a, 48));
        return f;
    }

    private void paint() {
        name.setHint(signIn ? "Your name or handle" : "Your name (shown on your guides)");
        handle.view.setVisibility(signIn ? View.GONE : View.VISIBLE);
        password.setHint(signIn ? "Your password" : "A password, 8 or more characters");
        other.setText(signIn ? "Make a new account" : "I have an account");
        say(null);
    }

    /** From a new account to one you have, or back. */
    void turn() {
        signIn = !signIn;
        paint();
        if (changed != null) changed.run();
    }

    void say(String words) {
        problem.setText(words == null ? "" : words);
        problem.setVisibility(words == null ? View.GONE : View.VISIBLE);
        if (words != null) problem.post(() -> problem.requestRectangleOnScreen(new android.graphics.Rect(0, 0, problem.getWidth(), problem.getHeight())));
    }

    /** Makes the account, or signs in; {@code ok} runs on the main thread once it is there; what went wrong is said here. */
    void go(Runnable ok) {
        if (busy) return;
        String n = name.getText().toString().trim(), pw = password.getText().toString();
        if (!signIn && !Social.validName(n)) {
            say("A name is 2 to 30 letters, digits, spaces, dots or dashes.");
            return;
        }
        if (!signIn && !HandleField.problem(handle.handle()).isEmpty()) {
            say("A handle: " + HandleField.problem(handle.handle()));
            return;
        }
        if (pw.length() < (signIn ? 1 : 8)) {
            say(signIn ? "Type your password." : "A password is 8 or more characters.");
            return;
        }
        busy = true;
        say(signIn ? "Signing in…" : "Making your account…");
        Social.Done done = (error, extra) -> a.runOnUiThread(() -> {
            busy = false;
            if (error != null) {
                say(error);
                return;
            }
            if (a instanceof MainActivity) ((MainActivity) a).syncSaved();
            ok.run();
        });
        if (signIn) Social.recover(a, n, pw, done);
        else Social.signUp(a, n, handle.handle(), pw, "", done);
    }
}
