package dev.qawalah.sunlighn;

import android.app.Activity;
import android.widget.TextView;

/** 6.40: the account asked for where it is wanted ("Like it as you: make an account"), and then what was wanted happens. */
final class AccountSheet extends OverPage {
    private AccountSheet(Activity a, Ui.Palette p, String title) { super(a, p, title, true); }

    static void open(Activity a, Ui.Palette p, String title, boolean signIn, Runnable then) {
        AccountSheet s = new AccountSheet(a, p, title);
        TextView[] key = new TextView[1];
        AccountFields[] f = new AccountFields[1];
        f[0] = new AccountFields(a, p, () -> key[0].setText(f[0].signIn ? "Sign in" : "Make my account"));
        s.body.addView(f[0].view, under(a, 0));
        key[0] = Ui.button(a, p, "Make my account", true);
        if (signIn) f[0].turn();
        key[0].setOnClickListener(v -> f[0].go(() -> {
            s.close();
            then.run();
        }));
        s.foot.addView(key[0], under(a, 0));
        s.show();
        f[0].name.requestFocus();
    }
}
