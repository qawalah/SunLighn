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
 * page that needs one: a name, a handle, a password and an email (optional), or, for someone who has an account, the name and
 * password, with Forgot password. 6.41: Settings' two keys open the same form ({@link AccountSheet}).
 */
final class AccountFields {
    final LinearLayout view;
    /** The one hint for a new password, wherever one is chosen. */
    static final String CHOOSE = "Choose a password (8 or more characters)";
    final EditText name, password, email;
    private final HandleField handle;
    private final TextView problem, other, lost, forgot;
    private final Ui.Palette p;
    /** Signed in by a password set again (Forgot password), not by the main key. */
    Runnable cameBack;
    private final Activity a;
    private final Runnable changed;
    boolean signIn;
    private boolean busy;

    /** {@code changed}: the fields turned from a new account to one you have, or back (the main key's words follow). */
    AccountFields(Activity a, Ui.Palette p, Runnable changed) {
        this.a = a;
        this.p = p;
        this.changed = changed;
        view = OverPage.column(a);
        name = field(p, "Your name (shown on your guides)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        view.addView(name);
        handle = new HandleField(a, p, name);
        handle.field.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        view.addView(handle.view);
        password = field(p, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        view.addView(password);
        email = field(p, "Email, to reset the password (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setImeOptions(EditorInfo.IME_ACTION_DONE);
        view.addView(email);
        lost = Ui.text(a, LOST, 13, 400, p.muted);
        view.addView(lost, OverPage.under(a, 4));
        forgot = words("Forgot password", p.text, () -> SettingsSheet.forgotPassword(a, p, () -> {
            if (!Social.signedIn(a)) return;             // the code was wrong: said already
            if (a instanceof MainActivity) ((MainActivity) a).syncSaved();
            if (cameBack != null) cameBack.run();
            else say("Signed in as " + Social.name(a) + ".");
        }));
        view.addView(forgot, OverPage.under(a, 4));
        problem = Ui.text(a, "", 14, 500, p.bad);
        problem.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        problem.setVisibility(View.GONE);
        view.addView(problem, OverPage.under(a, 8));
        other = words("", Ui.readable(p.accent), this::turn);
        view.addView(other, OverPage.under(a, 4));
        paint();
    }

    /** What a new account without an email is told, before and not after. */
    static final String LOST = "Without it, a lost password cannot be reset.";

    private TextView words(String s, int colour, Runnable go) {
        TextView t = Ui.text(a, s, 15, 600, colour);
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setMinHeight(Ui.dp(a, 48));
        t.setClickable(true);
        Ui.pressable(t);
        Ui.asButton(t);
        t.setOnClickListener(v -> go.run());
        return t;
    }

    private EditText field(Ui.Palette p, String hint, int type) {
        EditText f = new EditText(a);
        Ui.ink(f, p);
        f.setSingleLine(true);
        f.setHint(hint);
        f.setTextSize(16);
        f.setInputType(type);
        f.setTypeface(Ui.font(a, 400));                  // a password field falls back to monospace
        f.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        f.setMinHeight(Ui.dp(a, 48));
        return f;
    }

    private void paint() {
        name.setHint(signIn ? "Your name or handle" : "Your name (shown on your guides)");
        handle.view.setVisibility(signIn ? View.GONE : View.VISIBLE);
        email.setVisibility(signIn ? View.GONE : View.VISIBLE);
        lost.setVisibility(signIn ? View.GONE : View.VISIBLE);
        forgot.setVisibility(signIn ? View.VISIBLE : View.GONE);
        password.setHint(signIn ? "Your password" : CHOOSE);
        password.setImeOptions(signIn ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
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
            say("A name is 2 to 30 letters, digits, spaces, dots, dashes or underscores.");
            return;
        }
        if (!signIn && !HandleField.problem(handle.handle()).isEmpty()) {
            say(HandleField.problem(handle.handle()));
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
            if (extra != null) SettingsSheet.recoveryCode(a, p, extra);
        });
        if (signIn) Social.recover(a, n.startsWith("@") ? n.substring(1) : n, pw, done);
        else Social.signUp(a, n, handle.handle(), pw, email.getText().toString(), done);
    }
}
