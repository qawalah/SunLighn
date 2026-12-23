package dev.qawalah.sunlighn;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Share as a picture (6.41, owner: "the sharable cards were also shit"; it was a box asking Feed or Story, and the picture was
 * first seen in the other app): the picture itself, Post or Story, and Share.
 */
final class CardSheet extends OverPage {
    /** Draws the card in one of {@link ShareCard}'s shapes; on a worker. */
    interface Draw { Bitmap card(int shape); }

    private final Draw draw;
    private final String words;
    private final Runnable failed;
    private final Bitmap[] made = new Bitmap[2];
    private final ImageView view;
    private final TextView share;
    private int shape = ShareCard.POST;

    CardSheet(Activity a, Ui.Palette p, Draw draw, String words, Runnable failed) {
        super(a, p, "Share as a picture", false);
        this.draw = draw;
        this.words = words;
        this.failed = failed;
        view = new ImageView(a);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setContentDescription("The picture that will be shared");
        LinearLayout holder = new LinearLayout(a);
        body.addView(holder, under(a, 0));
        Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            holder.removeAllViews();
            holder.addView(Ui.segmented(a, p, new String[]{"Post", "Story"}, shape, i -> {
                shape = i;
                paint[0].run();
                paintCard();
            }), new LinearLayout.LayoutParams(-1, -2));
        };
        paint[0].run();
        FrameLayout frame = new FrameLayout(a);
        frame.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.58f));
        lp.topMargin = Ui.dp(a, 16);
        body.addView(frame, lp);
        share = Ui.button(a, p, "Share", true);
        share.setOnClickListener(v -> {
            Bitmap b = made[shape];
            if (b == null) return;                                   // still being drawn: a moment
            if (ShareCard.send(a, b, words)) close();
            else failed.run();
        });
        foot.addView(share, under(a, 0));
        paintCard();
    }

    private void paintCard() {
        int s = shape;
        view.setImageBitmap(made[s]);
        share.setAlpha(made[s] == null ? 0.45f : 1f);
        if (made[s] != null) return;
        new Thread(() -> {
            Bitmap b = null;
            try {
                b = draw.card(s);
            } catch (RuntimeException | OutOfMemoryError e) {
                CrashLog.caught(a, "share card", e);
            }
            final Bitmap got = b;
            a.runOnUiThread(() -> {
                if (got == null) {
                    close();
                    failed.run();
                    return;
                }
                made[s] = got;
                if (shape == s) paintCard();
            });
        }).start();
    }
}
