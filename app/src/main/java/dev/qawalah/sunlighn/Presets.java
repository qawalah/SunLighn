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
            tile.setPadding(Ui.dp(c, 5), Ui.dp(c, 5), Ui.dp(c, 5), Ui.dp(c, 8));
            android.graphics.drawable.GradientDrawable bg = Ui.shape(c, p.panel, k == on ? (moon ? p.violet : p.amber) : p.line, 16, false);
            if (k == on) bg.setStroke(Ui.dp(c, 2.5f), moon ? p.violet : p.amber);   // 6.33: the chosen one ringed so it reads
            tile.setBackground(bg);
            View pic = picture(c, p, moon, k);
            pic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(pic, new LinearLayout.LayoutParams(-1, Ui.dp(c, 84)));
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
     * A preset's picture. 5.0.1 (owner: "no viewfinder views") made it a horizon, a bar and a dot; 6.33 (owner: "revise
     * these graphics of the sun position, it's too simple") makes each a small scene, still drawn flat as a printed
     * map's pictures are: the sky in the light the choice gives, a far skyline, the subject as a tower with its crown,
     * the body with its glow where the choice puts it. Behind you shows you, your back to the low sun, and the tower lit
     * in its colour with its long shadow. The moon's are night scenes with stars.
     */
    static View picture(Context c, Ui.Palette p, boolean moon, int k) {
        final int body = moon ? p.violet : p.amber;   // the shot's body, not the app's accent
        return new View(c) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final android.graphics.Path path = new android.graphics.Path();
            final android.graphics.RectF box = new android.graphics.RectF();

            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
                if (w <= 0 || h <= 0) return;
                cv.save();
                path.reset();
                box.set(0, 0, w, h);
                path.addRoundRect(box, 12 * d, 12 * d, android.graphics.Path.Direction.CW);
                cv.clipPath(path);
                float ground = h * 0.8f, cx = k == LIT ? w * 0.66f : w / 2f;
                float tw = 11 * d, th = h * 0.5f, r = 8 * d;
                // the sky, in the light the choice gives
                int top, low;
                if (moon) { top = 0xFF141B33; low = k == SETTING ? mix(0xFF2E3560, body, 0.45f) : 0xFF2E3A62; }
                else if (k == ON_TOP) { top = 0xFFD5E0E8; low = 0xFFF5E4CC; }
                else if (k == SILHOUETTE) { top = 0xFFEFD6B4; low = mix(0xFFF3C08A, body, 0.35f); }
                else if (k == SETTING) { top = 0xFF5D6C88; low = mix(0xFFF0A066, body, 0.4f); }
                else { top = 0xFFC9D9E6; low = 0xFFEDF1F2; }
                paint.setShader(new android.graphics.LinearGradient(0, 0, 0, ground, top, low, android.graphics.Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, ground, paint);
                paint.setShader(null);
                if (moon) {                                               // a few stars, the same each time
                    paint.setColor(0xCCFFFFFF);
                    float[][] st = {{.08f, .14f}, {.22f, .32f}, {.36f, .1f}, {.63f, .2f}, {.78f, .08f}, {.9f, .3f}, {.14f, .52f}, {.86f, .5f}};
                    for (int i = 0; i < st.length; i++) cv.drawCircle(st[i][0] * w, st[i][1] * h, (i % 3 == 0 ? 1.1f : .7f) * d, paint);
                }
                // where the body is
                float bx = cx, by;
                switch (k) {
                    case ON_TOP: by = ground - th - 4 * d - r; break;                // its edge on the crown's tip
                    case SILHOUETTE: by = ground - th * 0.52f; r = 15 * d; break;    // the tower across its disc
                    case SETTING: bx = cx + 30 * d; by = ground + r * 0.15f; r = 10 * d; break;
                    default: bx = -2 * d; by = ground - 14 * d; r = 11 * d; break;   // behind you, at the edge
                }
                // the glow, then the far skyline in front of it, then the disc
                paint.setShader(new android.graphics.RadialGradient(bx, by, r * (k == SETTING ? 4.2f : 3.2f),
                        (body & 0x00FFFFFF) | (moon ? 0x55000000 : 0x77000000), body & 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
                cv.drawCircle(bx, by, r * (k == SETTING ? 4.2f : 3.2f), paint);
                paint.setShader(null);
                int far = moon ? 0xFF262E4E : k == SETTING ? mix(top, 0xFF2A2522, 0.55f) : k == SILHOUETTE ? mix(low, 0xFF2A2522, 0.35f) : mix(low, 0xFF8C8F96, 0.45f);
                paint.setColor(far);
                float[][] city = {{0, .12f}, {.07f, .2f}, {.13f, .09f}, {.2f, .16f}, {.27f, .07f}, {.58f, .13f}, {.65f, .22f}, {.72f, .1f}, {.8f, .17f}, {.88f, .08f}, {.94f, .14f}};
                for (int i = 0; i < city.length; i++) {
                    float x0 = city[i][0] * w, x1 = (i + 1 < city.length ? city[i + 1][0] : 1f) * w;
                    if (k == LIT && x0 < w * 0.3f) continue;                 // clear sky over you
                    cv.drawRect(x0, ground - city[i][1] * h, x1 + 1, ground, paint);
                }
                // the body's disc
                int disc = moon ? mix(0xFFFFFFFF, body, 0.22f) : body;
                paint.setColor(disc);
                if (k == SETTING) {
                    cv.save();
                    cv.clipRect(0, 0, w, ground);
                    cv.drawCircle(bx, by, r, paint);
                    cv.restore();
                } else cv.drawCircle(bx, by, r, paint);
                if (moon && k != SETTING && k != LIT) {                          // the moon's seas
                    paint.setColor(mix(disc, body, 0.35f));
                    cv.drawCircle(bx - r * 0.3f, by - r * 0.2f, r * 0.22f, paint);
                    cv.drawCircle(bx + r * 0.25f, by + r * 0.3f, r * 0.16f, paint);
                }
                // the ground
                int earth = moon ? 0xFF0E1222 : k == SILHOUETTE || k == SETTING ? 0xFF2B2624 : 0xFFB8B1A4;
                paint.setColor(earth);
                cv.drawRect(0, ground, w, h, paint);
                if (k == SETTING) {                                          // the light on the horizon
                    paint.setShader(new android.graphics.LinearGradient(bx - 40 * d, 0, bx + 40 * d, 0,
                            new int[]{body & 0x00FFFFFF, (body & 0x00FFFFFF) | 0xAA000000, body & 0x00FFFFFF}, null,
                            android.graphics.Shader.TileMode.CLAMP));
                    cv.drawRect(0, ground, w, ground + 1.5f * d, paint);
                    paint.setShader(null);
                }
                // the subject: a tower with a crown and a spire, dark against the light, or lit from behind you
                int ink = moon ? 0xFF070A14 : 0xFF22201E;
                if (k == LIT) {
                    paint.setColor(0x33000000);                              // its long shadow
                    path.reset();
                    path.moveTo(cx - tw / 2, ground);
                    path.lineTo(cx + tw / 2, ground);
                    path.lineTo(w + 4 * d, ground + (h - ground) * 0.9f);
                    path.lineTo(w + 4 * d, ground + (h - ground) * 0.45f);
                    path.close();
                    cv.drawPath(path, paint);
                }
                tower(cv, cx, ground, tw, th, d, k == LIT ? mix(body, 0xFFFFFFFF, moon ? 0.35f : 0.15f) : ink,
                        k == LIT ? mix(body, ink, 0.45f) : ink);
                if (k == LIT) {                                               // you, your back to the light
                    float px = w * 0.2f;
                    paint.setColor(ink);
                    cv.drawCircle(px, ground - 15 * d, 2.6f * d, paint);
                    box.set(px - 3 * d, ground - 12 * d, px + 3 * d, ground);
                    cv.drawRoundRect(box, 2 * d, 2 * d, paint);
                    paint.setColor(0x22000000);                              // your shadow, towards the tower
                    cv.drawRect(px, ground, px + 26 * d, ground + 2 * d, paint);
                    paint.setStrokeWidth(1.2f * d);                          // the light going past you
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor((body & 0x00FFFFFF) | 0x99000000);
                    paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{3 * d, 3 * d}, 0));
                    cv.drawLine(px + 8 * d, ground - 12 * d, cx - tw / 2 - 4 * d, ground - th * 0.62f, paint);
                    paint.setPathEffect(null);
                    paint.setStyle(Paint.Style.FILL);
                }
                cv.restore();
            }

            /** The subject: a shaft, a narrower crown, a spire; its right side a shade darker. */
            private void tower(Canvas cv, float cx, float ground, float tw, float th, float d, int face, int side) {
                float shaft = th - 6 * d;
                paint.setColor(face);
                cv.drawRect(cx - tw / 2, ground - shaft, cx + tw / 2, ground, paint);
                cv.drawRect(cx - tw * 0.32f, ground - th, cx + tw * 0.32f, ground - shaft + 1, paint);
                paint.setStrokeWidth(1.4f * d);
                cv.drawLine(cx, ground - th, cx, ground - th - 4 * d, paint);
                paint.setColor(side);
                cv.drawRect(cx + tw * 0.12f, ground - shaft, cx + tw / 2, ground, paint);
                cv.drawRect(cx + tw * 0.1f, ground - th, cx + tw * 0.32f, ground - shaft + 1, paint);
            }
        };
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }
}
