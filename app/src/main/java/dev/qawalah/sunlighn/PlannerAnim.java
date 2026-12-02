package dev.qawalah.sunlighn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * What the AI planner is doing, as a small scene (4.5, owner: "let the AI show animation"): a skyline on a ground line,
 * the sun (or the moon) travelling its arc over it, and pins dropping one by one on the ground, each with a dashed line
 * to the body: the places being found and lined up. Its step ({@link #setStep}) changes the emphasis: choosing places
 * (the body glows), finding them (the pins drop), working out the light (the lines follow the body), sharing out the
 * days (the pins are numbered). With the phone's animations off it stands still.
 */
final class PlannerAnim extends View {
    private final Ui.Palette p;
    private final boolean moon;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator anim;
    private float t = 0.35f;              // 0..1 round the loop
    private int step;

    PlannerAnim(Context c, Ui.Palette p, boolean moon) {
        super(c);
        this.p = p;
        this.moon = moon;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);    // the steps under it say it in words
    }

    void setStep(int step) {
        this.step = step;
        invalidate();
    }

    private static boolean animationsOn() {
        return android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!animationsOn()) return;
        anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(4200);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        anim = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), k = getResources().getDisplayMetrics().density;
        if (w <= 0 || h <= 0) return;
        float ground = h * 0.78f;
        int body = Ui.accentColor(Ui.ACCENT_FOLLOW, moon, p.night, p.design);

        // the ground and a calm skyline
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.withAlpha(p.text, 26));
        c.drawRect(0, ground, w, h, paint);
        paint.setColor(Ui.withAlpha(p.text, 60));
        float[][] blocks = {{0.08f, 0.10f, 0.30f}, {0.20f, 0.06f, 0.55f}, {0.28f, 0.08f, 0.38f}, {0.62f, 0.05f, 0.62f},
                {0.69f, 0.10f, 0.34f}, {0.83f, 0.07f, 0.46f}};
        for (float[] b : blocks) c.drawRect(b[0] * w, ground - b[2] * ground * 0.55f, (b[0] + b[1]) * w, ground, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * k);
        paint.setColor(Ui.withAlpha(p.text, 140));
        c.drawLine(0, ground, w, ground, paint);

        // the body on its arc, rising on the left and setting on the right
        double a = Math.PI * (0.08 + 0.84 * t);
        float bx = (float) (w / 2 - Math.cos(a) * w * 0.42), by = (float) (ground - Math.sin(a) * ground * 0.82);
        paint.setPathEffect(new DashPathEffect(new float[]{2 * k, 5 * k}, 0));
        paint.setColor(Ui.withAlpha(body, 110));
        android.graphics.RectF arc = new android.graphics.RectF(w * 0.08f, ground - ground * 0.82f, w * 0.92f, ground + ground * 0.82f);
        c.drawArc(arc, 180, 180, false, paint);
        paint.setPathEffect(null);

        // the pins: they drop one by one while places are found; numbered when the days are shared out
        float[] xs = {0.18f, 0.45f, 0.74f};
        float r = 9 * k;
        text.setTypeface(Ui.font(getContext(), 700));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(10.5f * k);
        text.setColor(0xFFFFFFFF);
        for (int i = 0; i < xs.length; i++) {
            float shown = step == 0 ? 0 : step == 1 ? clamp((t * 3.6f - i) * 1.6f) : 1;
            if (shown <= 0) continue;
            float px = xs[i] * w, drop = (1 - ease(shown)) * ground * 0.5f, py = ground - 2 * k - drop;
            if (step >= 2) {                                   // the line from the place to the body follows it
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.6f * k);
                paint.setColor(Ui.withAlpha(body, 150));
                paint.setPathEffect(new DashPathEffect(new float[]{5 * k, 4 * k}, -t * 60 * k));
                c.drawLine(px, py - r, bx, by, paint);
                paint.setPathEffect(null);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(px, py - r, r + 1.8f * k, paint);
            paint.setColor(step >= 3 ? body : Ui.routeBlue());
            c.drawCircle(px, py - r, r, paint);
            if (step >= 3) c.drawText(String.valueOf(i + 1), px, py - r - (text.descent() + text.ascent()) / 2, text);
        }

        // the body, glowing while Claude chooses
        float glow = step == 0 ? 0.5f + 0.5f * (float) Math.sin(t * Math.PI * 6) : 0.3f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.withAlpha(body, (int) (40 + 60 * glow)));
        c.drawCircle(bx, by, 16 * k + 6 * k * glow, paint);
        paint.setColor(body);
        c.drawCircle(bx, by, 10 * k, paint);
        if (moon) {                                            // a crescent: the sky bites it
            paint.setColor(p.bg);
            c.drawCircle(bx + 4.5f * k, by - 3 * k, 8.5f * k, paint);
        }
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    private static float ease(float v) { return 1 - (1 - v) * (1 - v) * (1 - v); }
}
