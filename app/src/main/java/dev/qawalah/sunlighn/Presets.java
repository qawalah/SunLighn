package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * The four ready-made choices (5.0, How you want it; 5.8, owner: "show these 4 options for a quick edit of the shot from
 * the AI planner"): Sun on top, Silhouette, Sunset behind, Lit by low sun. Each a plain drawing (5.0.1) and its name, two
 * by two, the one the choices match ringed in the accent.
 */
final class Presets {
    private Presets() {}

    static final int ON_TOP = 0, SILHOUETTE = 1, SETTING = 2, LIT = 3;

    /** {behind (0 subject, 1 you), where it sits, light}. */
    static final int[][] SITS = {
            {0, Spots.ON_TOP, Spots.ANY}, {0, Spots.MIDDLE, Spots.ANY}, {0, Spots.HORIZON, Spots.SETS}, {1, Spots.ON_TOP, Spots.ANY}};
    /** The body's heights each asks for, lo and hi. */
    static final float[][] HEIGHTS = {{3, 8}, {2, 8}, {0, 4}, {2, 10}};

    static String[] names(boolean moon) {
        return new String[]{(moon ? "Moon" : "Sun") + " on top", "Silhouette", moon ? "Moonset behind" : "Sunset behind",
                moon ? "Moonlit" : "Lit by low sun"};
    }

    /** The four as tiles, two by two; {@code on} ringed (-1: none); a tap gives its number. */
    static View grid(Context c, Ui.Palette p, boolean moon, int on, IntConsumer pick) {
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        String[] names = names(moon);
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(c);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                if (i > 0) rl.topMargin = Ui.dp(c, 8);
                grid.addView(row, rl);
            }
            final int k = i;
            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 6));
            tile.setBackground(Ui.shape(c, p.panel, k == on ? (moon ? p.violet : p.amber) : p.line, 16, false));
            View pic = picture(c, p, moon, k);
            pic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(pic, new LinearLayout.LayoutParams(-1, Ui.dp(c, 56)));
            TextView name = Ui.text(c, names[k], 13.5f, k == on ? 700 : 500, p.text);   // 6.28 (critique P2-6): grey read as disabled; the chosen one is ringed and bold
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            nl.topMargin = Ui.dp(c, 4);
            tile.addView(name, nl);
            tile.setClickable(true);
            Ui.pressable(tile);
            tile.setContentDescription(names[k] + (k == on ? ", chosen" : ""));
            tile.setOnClickListener(v -> pick.accept(k));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % 2 == 1) tl.setMarginStart(Ui.dp(c, 8));
            row.addView(tile, tl);
        }
        return grid;
    }

    /**
     * A preset's picture (5.0.1, owner: "make the graphics much simpler, no viewfinder views"): a plain drawing, a
     * horizon, the subject and the body where the preset puts it.
     */
    static View picture(Context c, Ui.Palette p, boolean moon, int k) {
        final int ink = p.text, line = p.line, body = moon ? p.violet : p.amber, bg = p.panel;   // the shot's body, not the app's accent
        return new View(c) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
                float ground = h * 0.78f, cx = w / 2f;
                float tw = 12 * d, th = h * 0.42f;                         // the subject: a slim tower
                float r = 9 * d;                                           // the body
                float bx = cx, by;
                switch (k) {
                    case 0: by = ground - th - r; break;                   // on top
                    case 1: by = ground - th * 0.5f; r = 14 * d; break;    // behind the middle: a silhouette
                    case 2: bx = cx + 30 * d; by = ground; break;          // setting on the horizon, beside it
                    default: bx = 14 * d; by = ground - 6 * d; break;      // low, behind you: it lights the subject
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(body);
                if (k == 2) {
                    cv.save();
                    cv.clipRect(0, 0, w, ground);
                    cv.drawCircle(bx, by, r * 1.2f, paint);
                    cv.restore();
                } else if (k == 3) {
                    paint.setStrokeWidth(1.5f * d);
                    paint.setStyle(Paint.Style.STROKE);
                    cv.drawLine(bx + r + 3 * d, by - 2 * d, cx - tw / 2 - 4 * d, ground - th * 0.6f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    cv.drawCircle(bx, by, r * 0.8f, paint);
                } else cv.drawCircle(bx, by, r, paint);
                if (moon && k != 3) {                                     // the moon: a crescent's bite
                    paint.setColor(bg);
                    if (k == 2) { cv.save(); cv.clipRect(0, 0, w, ground); }
                    cv.drawCircle(bx + r * 0.55f, by - r * 0.35f, r * (k == 2 ? 1.0f : 0.85f), paint);
                    if (k == 2) cv.restore();
                }
                // the subject: lit in the body's colour when the light comes from behind you
                paint.setColor(k == 3 ? body : ink);
                cv.drawRect(cx - tw / 2, ground - th, cx + tw / 2, ground, paint);
                paint.setColor(line);
                paint.setStrokeWidth(Math.max(1, d));
                cv.drawLine(8 * d, ground, w - 8 * d, ground, paint);
            }
        };
    }
}
