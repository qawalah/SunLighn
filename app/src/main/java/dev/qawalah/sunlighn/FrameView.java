package dev.qawalah.sunlighn;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.Random;

/**
 * The viewfinder: the scene a camera pointed along your line would see. The sky takes its colour from the sun's
 * height and glows on the sun's side; the sun and the moon are where they really are, as big as they really are,
 * on the paths they travel; the subject stands on the horizon to scale. The bright corners mark what the lens
 * takes in; the dimmed part around it is what is just outside the picture.
 *
 * Touch: pinch changes the lens, a sideways drag turns (6.5; the time is on the scale), up and down tilts, a double tap aims again.
 */
final class FrameView extends View {
    interface Listener {
        /** 6.45: the chip of a body out of the picture was tapped: turn to it. */
        default void onLook(boolean moon) { }
        /** 6.45: the subject's chip: back to it. */
        default void onLookBack() { }
        /** 6.45: a tap on the picture, on nothing. */
        default void onTap() { }
        void onScrubPx(float dxPx);
        void onTilt(double pitch);
        void onFocal(double focalMm, boolean settled);
        void onAimReset();
        /** Plan a frame: the body was dragged to this place in the sky. */
        default void onBodyAt(double az, double alt, boolean settled) {}
        /** Plan a frame: a pinch made the subject this many times bigger. */
        default void onSubjectScale(double factor, boolean settled) {}
        /** Build the shot: the picture was dragged (off the body): swing by dAz, tilt by dPitch, degrees (3.3). */
        default void onFrame(double dAzDeg, double dPitchDeg, boolean settled) {}
        /** 6.1, Where I'll stand: a sideways drag turns the view by this many degrees (the time is on the scale). */
        default void onTurn(double dAzDeg) {}
        /** 6.59: one of the year's lined-up moments was tapped: go to it. */
        default void onYearHit(long timeMs) {}
    }

    /** 6.1: a sideways drag turns (Where I'll stand), instead of moving the time. */
    private boolean turns;

    void setTurns(boolean on) { turns = on; }

    private final float k, sp;
    /** 6.28 (audit P3-1): {@code v} sp in px by the system\'s curve. */
    private float sp(float v) { return Ui.spPx(getContext(), v); }
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF frame = new RectF();
    private final RectF tmp = new RectF();
    private Listener listener;

    // The camera
    private double azCenter, pitch, focal = 35;
    private boolean portrait, live;
    // The sky now
    private double sunAz, sunAlt, moonAz, moonAlt, moonLit;
    private boolean moonWaxing;
    // The paths: one sample every ten minutes; a label on the samples that fall on a full hour
    private double[] pSunAz, pSunAlt, pMoonAz, pMoonAlt;
    private String[] pLabels;
    // The subject and the line
    private double subjectAz, subjectDist, subjectHeight;
    private double subjectRise = -FrameMath.EYE;   // the subject's foot above your eye, metres
    private int subjectKind;
    private double lineAz;
    private boolean lineIsBehind;      // the sun is wanted behind you: the line points away from the subject
    private int topInset, bottomInset;
    private float headroomDp = 88;              // room kept over the picture (the compass strip, the bar)
    // Plan a frame: the body is put where you want it (drag) and the subject made as big as you want it (pinch).
    private boolean compose, composeMoon, composeSolved;
    private boolean still;     // a small picture to look at (How you want it, Your shot): no touch, no labels (3.3)
    private int only = -1;     // the shot's body only: 0 the sun, 1 the moon; -1 both (owner, 3.4)
    private boolean ar;        // AR (3.5): the camera is behind; no drawn sky, land or dimmed edges
    private boolean cross;     // a cross in the middle, to point at a landmark while calibrating
    private boolean dragged;           // the body has been dragged once: "Drag the moon" has done its job

    // Stars: fixed points in the sky, faint, only to say "night".
    private static final int STARS = 260;
    private final float[] starAz = new float[STARS], starAlt = new float[STARS], starMag = new float[STARS];

    private final GestureDetector taps;
    private final ScaleGestureDetector pinch;
    private boolean pinching;
    private int axis;                  // 0 undecided, 1 sideways (time), 2 up/down (tilt)
    private float downX, downY, lastX, lastY;
    private float pxPerUnit, cx, cy;
    private boolean wasOnLine;

    FrameView(Context c) {
        super(c);
        k = Ui.dp(c, 1);
        sp = c.getResources().getDisplayMetrics().scaledDensity;
        text.setTypeface(Ui.font(c, 600));
        Random r = new Random(7);
        for (int i = 0; i < STARS; i++) {
            starAz[i] = r.nextFloat() * 360;
            starAlt[i] = (float) Math.toDegrees(Math.asin(r.nextFloat()));   // even over the dome
            starMag[i] = 0.25f + r.nextFloat() * r.nextFloat() * 0.75f;
        }
        taps = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (listener != null && !onChip(e)) listener.onAimReset();
                return true;
            }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (listener == null || still || compose) return false;
                long hit = yearHitAt(e.getX(), e.getY());
                if (hit > 0) listener.onYearHit(hit);
                else if (near(chipMoon, e)) listener.onLook(true);
                else if (near(chipSun, e)) listener.onLook(false);
                else if (near(chipSubject, e)) listener.onLookBack();
                else listener.onTap();
                return true;
            }
        });
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                pinching = true;
                return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (compose) {
                    if (listener != null) listener.onSubjectScale(d.getScaleFactor(), false);
                    return true;
                }
                double f = Math.max(FrameMath.FOCAL_MIN, Math.min(FrameMath.FOCAL_MAX, focal * d.getScaleFactor()));
                if (listener != null) listener.onFocal(f, false);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) {
                if (compose) {
                    if (listener != null) listener.onSubjectScale(1, true);
                    return;
                }
                double snapped = FrameMath.snapFocal(focal);
                if (snapped != focal) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (listener != null) listener.onFocal(snapped, true);
            }
        });
        setContentDescription("Viewfinder. Pinch to change the lens, drag sideways to turn the camera, "
                + "up or down to tilt, the scale under the picture for the time, double tap to aim at the subject again.");
    }

    void setListener(Listener l) { listener = l; }

    /** How far up the picture looks, in degrees. */
    double pitch() { return pitch; }

    /** The subject's chip, where it was last drawn (empty when the subject is in the picture). */
    RectF subjectChip() { return chipSubject; }

    /** The bearing the picture looks at. */
    double lookingAt() { return Astro.norm360(azCenter); }

    private final RectF chipSun = new RectF(), chipMoon = new RectF(), chipSubject = new RectF();

    private boolean near(RectF r, MotionEvent e) {
        return !r.isEmpty() && e.getX() > r.left - 12 * k && e.getX() < r.right + 12 * k && Math.abs(e.getY() - r.centerY()) < 22 * k;
    }

    private boolean onChip(MotionEvent e) { return near(chipMoon, e) || near(chipSun, e) || near(chipSubject, e); }

    // ---- buildings (3.14): walls standing on the land, from OpenStreetMap; optional (Settings, Buildings) ----

    private Buildings.Area houses;
    private double housesLat = Double.NaN, housesLon = Double.NaN;
    private double[][] hAz, hTop, hFoot;      // per building, per corner: bearing from you, top and foot heights (degrees)
    private double[] hNear;                   // per building: its nearest corner, metres
    private double[][] hE, hN;                // per building, per corner: metres east and north of you (shadows, 3.17)
    private int[] hOwn;                       // 6.23.3: per building, its place among the subject's own (-1: none)
    private double[] hH;                      // per building: its height, metres
    private double[] hB;                      // 6.38: per building: where it starts above the ground (a floating part)
    private double[][] ownE, ownN;            // the subject's own building(s): corners, metres east and north of you
    private double[] ownH;                    // their mapped heights, metres
    private boolean[] ownGuess;               // and whether each height is a guess
    private final Path hPath = new Path(), hRim = new Path();

    /**
     * The buildings to draw from where you stand, null for none. The building you stand in and the subject's own are
     * left out (the subject is drawn as itself). Far ones first, so near ones stand in front.
     */
    void setBuildings(Buildings.Area a, double youLat, double youLon, double subLat, double subLon) {
        if (a == houses && youLat == housesLat && youLon == housesLon) return;
        houses = a;
        housesLat = youLat;
        housesLon = youLon;
        hAz = hTop = hFoot = null;
        hNear = null;
        hE = hN = null;
        hH = null;
        hOwn = null;
        ownE = ownN = null;
        ownH = null;
        ownGuess = null;
        if (a != null) {
            double pe = a.east(youLon), pn = a.north(youLat), se = a.east(subLon), sn = a.north(subLat);
            java.util.List<Integer> keep = new java.util.ArrayList<>();
            java.util.List<double[]> az = new java.util.ArrayList<>(), top = new java.util.ArrayList<>(), foot = new java.util.ArrayList<>();
            java.util.List<Double> near = new java.util.ArrayList<>();
            java.util.List<double[]> ee = new java.util.ArrayList<>(), nn = new java.util.ArrayList<>();
            java.util.List<Double> hh = new java.util.ArrayList<>();
            java.util.List<Double> hb = new java.util.ArrayList<>();
            java.util.List<Integer> ho = new java.util.ArrayList<>();
            java.util.List<double[]> oe = new java.util.ArrayList<>(), on = new java.util.ArrayList<>();
            java.util.List<Double> oh = new java.util.ArrayList<>();
            java.util.List<Boolean> og = new java.util.ArrayList<>();
            for (Buildings.B b : a.list) {
                if (Buildings.inside(b, pe, pn)) continue;
                boolean holds = Buildings.inside(b, se, sn);
                int ownAt = -1;
                if (holds || Buildings.distanceTo(b, se, sn) < Buildings.SUBJECT_WITHIN) {
                    // the subject's own: drawn as the subject, in its real shape (owner, 2026-12-08: "show the subject
                    // itself", the Sphinx drawn as a block)
                    double[] ce = new double[b.e.length], cn = new double[b.e.length];
                    for (int i = 0; i < b.e.length; i++) { ce[i] = b.e[i] - pe; cn[i] = b.n[i] - pn; }
                    oe.add(ce);
                    on.add(cn);
                    oh.add(b.height);
                    og.add(b.guessed);
                    // 6.23.3 (owner: "the viewfinder doesn't show both towers"): a building only beside the pin (the
                    // subject between two towers) is also kept as a building, drawn as one whenever it is not drawn as
                    // the subject (its height not the subject's): it vanished before
                    if (holds) continue;
                    ownAt = oe.size() - 1;
                }
                int corners = b.e.length;
                double[] z = new double[corners], t = new double[corners], f = new double[corners];
                double[] ce = new double[corners], cn = new double[corners];
                double least = Double.MAX_VALUE;
                for (int i = 0; i < corners; i++) {
                    double de = b.e[i] - pe, dn = b.n[i] - pn, d = Math.max(1, Math.hypot(de, dn));
                    ce[i] = de;
                    cn[i] = dn;
                    z[i] = Astro.norm360(Math.toDegrees(Math.atan2(de, dn)));
                    t[i] = Buildings.topAlt(b.height, d);
                    f[i] = b.floats() ? Buildings.topAlt(b.base, d) : Buildings.footAlt(d);   // 6.38: a floating part
                    least = Math.min(least, d);
                }
                if (least > Buildings.NEAR && b.height < 40) continue;
                az.add(z);
                top.add(t);
                foot.add(f);
                near.add(least);
                ee.add(ce);
                nn.add(cn);
                hh.add(b.height);
                hb.add(b.base);
                ho.add(ownAt);
                keep.add(keep.size());
            }
            if (!oe.isEmpty()) {
                ownE = oe.toArray(new double[0][]);
                ownN = on.toArray(new double[0][]);
                ownH = new double[oh.size()];
                ownGuess = new boolean[og.size()];
                for (int i = 0; i < ownH.length; i++) { ownH[i] = oh.get(i); ownGuess[i] = og.get(i); }
            }
            Integer[] order = keep.toArray(new Integer[0]);
            java.util.Arrays.sort(order, (x, y) -> Double.compare(near.get(y), near.get(x)));
            int n = order.length;
            hAz = new double[n][];
            hTop = new double[n][];
            hFoot = new double[n][];
            hNear = new double[n];
            hE = new double[n][];
            hN = new double[n][];
            hH = new double[n];
            hB = new double[n];
            hOwn = new int[n];
            for (int i = 0; i < n; i++) {
                hOwn[i] = ho.get(order[i]);
                hE[i] = ee.get(order[i]);
                hN[i] = nn.get(order[i]);
                hH[i] = hh.get(order[i]);
                hB[i] = hb.get(order[i]);
                hAz[i] = az.get(order[i]);
                hTop[i] = top.get(order[i]);
                hFoot[i] = foot.get(order[i]);
                hNear[i] = near.get(order[i]);
            }
        }
        invalidate();
    }

    /** The buildings, far ({@code far}: beyond the subject) or near: one flat silhouette each with a faint lit top. */
    private final Path hOutline = new Path();

    private void drawBuildings(Canvas c, boolean far) {
        if (hAz == null || ar) return;
        double half = Math.toDegrees(Math.atan(getWidth() / 2f / pxPerUnit)) + 4;
        int sky = horizonColor();
        boolean[] own = ownShown();
        for (int b = 0; b < hAz.length; b++) {
            if (far != (hNear[b] > subjectDist)) continue;
            if (drawnAsSubject(own, b)) continue;
            double[] az = hAz[b], top = hTop[b], foot = hFoot[b];
            int corners = az.length;
            boolean left = true, right = true;
            for (double z : az) {
                double d = FrameMath.diff(z, azCenter);
                if (d > -half) left = false;
                if (d < half) right = false;
            }
            if (left || right) continue;                      // wholly outside the picture
            hPath.reset();
            hRim.reset();
            for (int i = 0; i < corners; i++) {
                int j = (i + 1) % corners;
                float[] b1 = at(az[i], foot[i]), t1 = at(az[i], top[i]), t2 = at(az[j], top[j]), b2 = at(az[j], foot[j]);
                if (b1 == null || t1 == null || t2 == null || b2 == null) continue;
                // one wall; all turned the same way, so walls that overlap fill together (no holes)
                double area = (t1[0] - b1[0]) * (t1[1] + b1[1]) + (t2[0] - t1[0]) * (t2[1] + t1[1])
                        + (b2[0] - t2[0]) * (b2[1] + t2[1]) + (b1[0] - b2[0]) * (b1[1] + b2[1]);
                if (area >= 0) {
                    hPath.moveTo(b1[0], b1[1]); hPath.lineTo(t1[0], t1[1]); hPath.lineTo(t2[0], t2[1]); hPath.lineTo(b2[0], b2[1]);
                } else {
                    hPath.moveTo(b2[0], b2[1]); hPath.lineTo(t2[0], t2[1]); hPath.lineTo(t1[0], t1[1]); hPath.lineTo(b1[0], b1[1]);
                }
                hPath.close();
                hRim.moveTo(t1[0], t1[1]);
                hRim.lineTo(t2[0], t2[1]);
            }
            if (hPath.isEmpty()) continue;
            // far ones take some of the sky's haze; near ones are nearly the land's darkest
            float haze = (float) Math.min(0.55, hNear[b] / 3000.0);
            paint.setStyle(Paint.Style.FILL);
            // 6.26 (owner: "make the buildings slightly more visible, at night they are hard to see against a dark
            // background"): against a dark sky they are lifted a little towards a blue-grey and given a clearer lit edge
            int sl = (((sky >> 16) & 255) * 3 + ((sky >> 8) & 255) * 6 + (sky & 255)) / 10;
            float dark = Math.max(0f, Math.min(1f, (110 - sl) / 80f));
            int body = mix(mix(groundFar(), 0xFF000000, 0.35), sky, haze);
            paint.setColor(mix(body, 0xFF8FA2C8, 0.16f * dark));
            c.drawPath(hPath, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            // 6.26.1 (owner: "give the buildings an outline to make them more visible"): the silhouette's own edge, the walls
            // joined into one shape so the hidden walls behind draw no lines
            try {
                hOutline.reset();
                if (!hOutline.op(hPath, hPath, Path.Op.UNION)) hOutline.set(hPath);
            } catch (RuntimeException e) {
                hOutline.set(hPath);
            }
            paint.setStrokeWidth(Math.max(1, 1.1f * k));
            paint.setColor(Ui.withAlpha(mix(sky, 0xFFFFFFFF, 0.5 + 0.2 * dark), 120 + (int) (90 * dark)));
            c.drawPath(hOutline, paint);
            paint.setStrokeWidth(Math.max(1, (0.8f + 0.7f * dark) * k));
            paint.setColor(Ui.withAlpha(mix(sky, 0xFFFFFFFF, 0.4 + 0.25 * dark), 70 + (int) (110 * dark)));
            c.drawPath(hRim, paint);
        }
    }

    /**
     * Shadows (3.17): the shot's body (the sun unless the shot is the moon's) throws the subject's and the buildings'
     * shadows away from it on the ground, in one soft dark shape (overlaps do not double). Not in AR (the camera has
     * its own) or in Build the shot's planning sky; the strength fades as the body comes down.
     */
    private void drawShadows(Canvas c) {
        try {
            drawShadowsNow(c);
        } catch (RuntimeException e) {          // shadows are a nicety: never the reason the viewfinder ends
            CrashLog.caught(getContext(), "drawShadows", e);
            sPath.reset();
        }
    }

    private void drawShadowsNow(Canvas c) {
        if (ar || compose || !shadowsOn) return;
        boolean byMoon = only == 1;
        double az = byMoon ? moonAz : sunAz, alt = byMoon ? moonAlt : sunAlt;
        double s = Shadows.strength(alt, byMoon);
        if (s <= 0) return;
        sPath.reset();
        sPath.setFillType(Path.FillType.WINDING);
        if (hE != null) {
            boolean[] shown = ownShown();
            for (int b = 0; b < hE.length; b++) {
                if (drawnAsSubject(shown, b)) continue;
                double[][] hull = Shadows.part(hE[b], hN[b], hB[b], hH[b], az, alt);
                if (hull == null) continue;
                addGround(hull[0], hull[1], Double.NaN);
            }
        }
        boolean[] own = ownToDraw();
        if (own != null) {
            double[] v = Shadows.vector(az, alt, subjectHeight);
            if (v != null) for (int b = 0; b < ownE.length; b++) {
                if (!own[b]) continue;
                double[][] hull = Shadows.hull(ownE[b], ownN[b], v[0], v[1]);
                addGround(hull[0], hull[1], subjectRise);
            }
        } else if (subjectHeight > 0 && subjectDist > 0) {
            double[] v = Shadows.vector(az, alt, subjectHeight);
            if (v != null) {
                double ra = Math.toRadians(subjectAz);
                double[][] q = Shadows.flat(Math.sin(ra) * subjectDist, Math.cos(ra) * subjectDist, subjectAz,
                        subjectHeight * FrameMath.KIND_WIDTHS[subjectKind], v[0], v[1]);
                addGround(q[0], q[1], subjectRise);
            }
        }
        if (sPath.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb((int) (112 * s), 0, 0, 0));
        c.drawPath(sPath, paint);
    }

    private final Path sPath = new Path();

    /** One shadow outline on the ground; {@code rise} is the subject's ground (NaN: yours, level with you). */
    private void addGround(double[] es, double[] ns, double rise) {
        int m = es.length;
        float[] xs = new float[m], ys = new float[m];
        for (int i = 0; i < m; i++) {
            double d = Math.max(1, Math.hypot(es[i], ns[i]));
            double a = Astro.norm360(Math.toDegrees(Math.atan2(es[i], ns[i])));
            float[] q = at(a, Double.isNaN(rise) ? Buildings.footAlt(d) : FrameMath.baseAngle(rise, d));
            if (q == null) return;                       // behind the camera: left out
            xs[i] = q[0];
            ys[i] = q[1];
        }
        boolean out = true;
        for (int i = 0; i < m && out; i++) if (xs[i] > -getWidth() && xs[i] < 2f * getWidth()) out = false;
        if (out) return;
        double area = 0;
        for (int i = 0; i < m; i++) { int j = (i + 1) % m; area += xs[i] * ys[j] - xs[j] * ys[i]; }
        for (int k2 = 0; k2 < m; k2++) {
            int i = area >= 0 ? k2 : m - 1 - k2;
            if (k2 == 0) sPath.moveTo(xs[i], ys[i]); else sPath.lineTo(xs[i], ys[i]);
        }
        sPath.close();
    }

    private boolean[] impossible;     // per whole degree of height: false where the body can never be
    private String impossibleWhy;

    /** Build the shot: shade the heights where the body can never be, and say why once. Null clears it. */
    void setImpossible(boolean[] byDegree, String why) {
        impossible = byDegree;
        impossibleWhy = why;
        boolean any = false;
        if (byDegree != null) for (boolean b : byDegree) any |= !b;
        setContentDescription(any && why != null ? "Impossible: " + why : "Compose it yourself. Drag the "
                + (composeMoon ? "moon" : "sun") + " to where you want it. Pinch to make the subject bigger or smaller.");
        invalidate();
    }

    /** Plan a frame: only the chosen body shows, it can be dragged, and a pinch sizes the subject. */
    /** Only the shot's body: nothing about the other (owner, 3.4: "I do not care where the moon is"). */
    void setOnly(boolean moon) {
        only = moon ? 1 : 0;
        snapFades();
        invalidate();
    }

    /** 4.10 (owner: "AR should have an option to show both sun and moon"): both bodies, their paths and discs. */
    void setBoth(boolean on, boolean moon) {
        only = on ? -1 : moon ? 1 : 0;
        snapFades();
        invalidate();
    }

    boolean showsBoth() { return only == -1; }

    /** 5.14: which bodies show: 0 the sun, 1 the moon, -1 both. */
    void setShowing(int which) {
        only = which;
        fadeBodies();
    }

    // 6.24 (owner: "when switching between moon and sun the app flicks, I want smooth animation"): each body fades in or
    // out (its path, disc, ring and words together) instead of appearing at once.
    private float sunFade = 1f, moonFade = 1f;
    private android.animation.ValueAnimator fader;

    private void snapFades() {
        if (fader != null) fader.cancel();
        sunFade = only != 1 ? 1f : 0f;
        moonFade = only != 0 ? 1f : 0f;
    }

    private void fadeBodies() {
        if (fader != null) fader.cancel();
        final float s0 = sunFade, m0 = moonFade, s1 = only != 1 ? 1f : 0f, m1 = only != 0 ? 1f : 0f;
        if (!Reveal.motion(getContext()) || getWidth() == 0 || !isShown()) { sunFade = s1; moonFade = m1; invalidate(); return; }
        fader = android.animation.ValueAnimator.ofFloat(0f, 1f);
        fader.setDuration(320);
        fader.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        fader.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            sunFade = s0 + (s1 - s0) * t;
            moonFade = m0 + (m1 - m0) * t;
            invalidate();
        });
        fader.start();
    }

    /** Draws what follows at this alpha (a layer only while a body fades). */
    private int faded(Canvas c, float a) {
        if (a >= 0.999f) return -1;
        return c.saveLayerAlpha(null, Math.round(a * 255));
    }

    private static void unfade(Canvas c, int saved) { if (saved >= 0) c.restoreToCount(saved); }

    /** What is being drawn now (while a body fades out it is still drawn). */
    private boolean drawsSun() { return sunFade > 0.001f; }

    private boolean drawsMoon() { return moonFade > 0.001f; }

    /** AR: the live camera shows behind, so the scene draws only what the camera cannot (the frame fills the view). */
    void setAr(boolean on) {
        ar = on;
        invalidate();
    }

    boolean isAr() { return ar; }

    void setCross(boolean on) {
        cross = on;
        invalidate();
    }

    boolean showsCross() { return cross; }

    boolean showsSun() { return only != 1; }

    boolean showsMoon() { return only != 0; }

    /** A still picture: the frame fills the view, nothing to grab, no compass, scale or labels. */
    private boolean free;      // Now (3.24): no subject and no line, only the sky, the land, the buildings and the body

    void setFree(boolean on) {
        free = on;
        invalidate();
    }

    void setStill(boolean on) {
        still = on;
        setClickable(false);
        invalidate();
    }

    /** The height of the body being shown (the sun, or the moon when it is the moon's picture), degrees. */
    double bodyAlt() { return compose && composeMoon ? moonAlt : sunAlt; }

    void setCompose(boolean moon, boolean solved) {
        compose = true;
        composeMoon = moon;
        composeSolved = solved;
        if (impossible == null && !still) setContentDescription("Compose it yourself. Drag the " + (moon ? "moon" : "sun")
                + " to where you want it. Pinch to make the subject bigger or smaller.");
        invalidate();
    }

    /** Room kept over the picture inside the top inset (3.16: the Answer band has none; the 3.8 screen 88 dp). */
    void setHeadroom(float dp) {
        headroomDp = dp;
        invalidate();
    }

    void setInsets(int top, int bottom) {
        topInset = top;
        bottomInset = bottom;
        invalidate();
    }

    void setLens(double focalMm, boolean portrait) {
        this.focal = focalMm;
        this.portrait = portrait;
        invalidate();
    }

    void setAim(double azCenter, double pitch, boolean live) {
        this.azCenter = azCenter;
        this.pitch = pitch;
        this.live = live;
        invalidate();
    }

    double focal() { return focal; }

    void setBodies(double sunAz, double sunAlt, double moonAz, double moonAlt, double moonLit, boolean waxing) {
        this.sunAz = sunAz;
        this.sunAlt = sunAlt;
        this.moonAz = moonAz;
        this.moonAlt = moonAlt;
        this.moonLit = moonLit;
        this.moonWaxing = waxing;
        boolean on = !compose && ((showsSun() && onLine(sunAz, sunAlt)) || (showsMoon() && onLine(moonAz, moonAlt)));
        if (on && !wasOnLine) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        wasOnLine = on;
        invalidate();
    }

    void setPaths(double[] sunAz, double[] sunAlt, double[] moonAz, double[] moonAlt, String[] labels) {
        pSunAz = sunAz;
        pSunAlt = sunAlt;
        pMoonAz = moonAz;
        pMoonAlt = moonAlt;
        pLabels = labels;
        invalidate();
    }

    void setSubject(double az, double metres, double height, int kind, double lineAz, boolean lineIsBehind) {
        setSubject(az, metres, height, kind, lineAz, lineIsBehind, -FrameMath.EYE);
    }

    /** The same, with the subject's foot {@code rise} metres above your eye (negative: you stand higher). */
    void setSubject(double az, double metres, double height, int kind, double lineAz, boolean lineIsBehind, double rise) {
        subjectRise = rise;
        subjectAz = az;
        subjectDist = metres;
        subjectHeight = height;
        subjectKind = kind;
        this.lineAz = lineAz;
        this.lineIsBehind = lineIsBehind;
        invalidate();
    }

    private boolean onLine(double az, double alt) {
        return !compose && !free && alt >= -1 && Math.abs(FrameMath.diff(az, lineAz)) < 0.3;
    }

    // ---- sky colours by the sun's height: night, twilight, golden light, day ----

    private static final double[] KEY_ALT = {-18, -12, -6, -1, 3, 10, 30};
    // Night is a deep blue with a glow at the horizon, never black: the land and the subject must read against it
    // (3.1.1, the owner found the all-black scene unreadable).
    private static final int[] KEY_HORIZON = {0xFF1E2A50, 0xFF2A3A6E, 0xFF8A4B6E, 0xFFF29A5C, 0xFFFFC27A, 0xFFFFE2B0, 0xFFCFE6FF};
    private static final int[] KEY_ZENITH = {0xFF0A1330, 0xFF0F1B42, 0xFF13224F, 0xFF22407A, 0xFF3F74C2, 0xFF4C8BE0, 0xFF3E86E8};
    // Build the shot plans, it does not judge exposure: a calm blue-grey sky at any hour, the same every time.
    private static final int PLAN_HORIZON = 0xFF7E90B8, PLAN_ZENITH = 0xFF33466E;
    private static final int PLAN_GROUND_FAR = 0xFF27324C, PLAN_GROUND_NEAR = 0xFF161D2F;
    // The bodies' own colours, for their paths, rings and grips.
    static final int SUN_INK = 0xFFFFD166, MOON_INK = 0xFFC4B5FD;

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private static int keyed(int[] colors, double alt) {
        if (alt <= KEY_ALT[0]) return colors[0];
        for (int i = 1; i < KEY_ALT.length; i++) {
            if (alt <= KEY_ALT[i]) return mix(colors[i - 1], colors[i], (alt - KEY_ALT[i - 1]) / (KEY_ALT[i] - KEY_ALT[i - 1]));
        }
        return colors[colors.length - 1];
    }

    private int skyAt(double elevation) {
        double t = Math.max(0, Math.min(1, elevation / 55.0));
        return mix(horizonColor(), compose ? PLAN_ZENITH : keyed(KEY_ZENITH, sunAlt), Math.sqrt(t));
    }

    private int horizonColor() { return compose ? PLAN_HORIZON : keyed(KEY_HORIZON, sunAlt); }
    private int groundFar() { return compose ? PLAN_GROUND_FAR : mix(horizonColor(), 0xFF05070D, 0.62); }
    private int groundNear() { return compose ? PLAN_GROUND_NEAR : mix(horizonColor(), 0xFF020308, 0.92); }

    /** The height above the horizon that a row of the picture looks at, in degrees (at the middle of the view). */
    private double elevationAt(float y) {
        return pitch + Math.toDegrees(Math.atan((cy - y) / pxPerUnit));
    }

    // 6.28 (audit P2-1: the viewfinder made arrays, path effects and shaders on every frame while it plays): scratch
    // arrays for the hot loops, the dashes made once, the glows made once per size and moved by a matrix
    private final double[] proj = new double[2];
    private final float[] pt = new float[2];
    private DashPathEffect dashGrip, dashPath, dashLine;
    private final android.graphics.Matrix glowAt = new android.graphics.Matrix();
    private RadialGradient sunGlow, moonGlow;
    private float sunGlowR = -1, moonGlowR = -1;
    private int moonGlowA = -1;
    private LinearGradient skyShader;
    private int[] skyColors;
    private int skyH = -1;
    private boolean shadowsOn = true;

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shadowsOn = Shadows.on(getContext());       // read once a showing, not in every draw
    }

    /** {@link #at} into the scratch point; false when behind the camera. The point is reused: copy what you keep. */
    private boolean atInto(double az, double alt) {
        if (!FrameMath.project(az, alt, azCenter, pitch, proj)) return false;
        pt[0] = cx + (float) proj[0] * pxPerUnit;
        pt[1] = cy + (float) proj[1] * pxPerUnit;
        return true;
    }

    private float[] at(double az, double alt) {
        double[] q = FrameMath.project(az, alt, azCenter, pitch);
        if (q == null) return null;
        return new float[]{cx + (float) q[0] * pxPerUnit, cy + (float) q[1] * pxPerUnit};
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        // The picture: as large as fits between the bars at the top and the panel at the bottom.
        float aspect = portrait ? 2f / 3f : 3f / 2f;
        float availTop = still || ar ? 0 : topInset + headroomDp * k, availBottom = still ? h : ar ? h : h - bottomInset - 12 * k;
        float fw = ar ? w : still ? Math.min(w, (availBottom - availTop) * aspect) : Math.min(w - 24 * k, (availBottom - availTop) * aspect);
        float fh = fw / aspect;
        cx = w / 2f;
        cy = availTop + (availBottom - availTop) / 2f;
        frame.set(cx - fw / 2, cy - fh / 2, cx + fw / 2, cy + fh / 2);
        pxPerUnit = (float) (fw / (FrameMath.sensorWidth(portrait) / focal));

        if (!ar) drawSky(c, w, h);
        float[] hz = at(azCenter, 0);
        float yH = hz == null ? (pitch > 0 ? h + 1000 : -1000) : hz[1];
        if (!ar) drawStars(c);
        if (compose) drawImpossible(c, w, h);
        float[] sun = at(sunAz, sunAlt), moon = at(moonAz, moonAlt);
        float least = (compose ? 7 : 5) * k;     // a speck at a wide lens: big enough to see and to grab
        float sunR = Math.max(least, (float) (Math.tan(Math.toRadians(0.265)) * pxPerUnit));
        float moonR = Math.max(least, (float) (Math.tan(Math.toRadians(0.26)) * pxPerUnit));
        findWords(composeMoon ? moon : sun, composeMoon ? moonR : sunR, sun, moon);
        if (yearOn) drawYearPaths(c);
        if (drawsMoon()) { int fl = faded(c, moonFade); drawPath(c, pMoonAz, pMoonAlt, MOON_INK, !showsSun(), moonAz, moonAlt); unfade(c, fl); }
        if (drawsSun()) { int fl = faded(c, sunFade); drawPath(c, pSunAz, pSunAlt, SUN_INK, true, sunAz, sunAlt); unfade(c, fl); }
        if (!compose && !still && !free) drawLine(c, yH);

        if (drawsMoon() && moon != null && moonAlt > -2) { int fl = faded(c, moonFade); drawMoon(c, moon[0], moon[1], moonR); unfade(c, fl); }
        if (drawsSun() && sun != null && sunAlt > -2) { int fl = faded(c, sunFade); drawSun(c, sun[0], sun[1], sunR); unfade(c, fl); }

        if (!ar) {
            drawGround(c, w, h, yH, sun);
            drawShadows(c);                       // on the ground, under everything that stands on it
            drawBuildings(c, true);               // beyond the subject: behind it
            names.clear();
            if (!free && !hideSubject) drawSubject(c, yH);
            if (!free) drawExtras(c, yH);         // 6.3: the other subjects named in Describe it
            // between you and the subject: in front of it. 6.48: while you compose they are glass, all of them one pane
            // (each see-through by itself, a street of them still hid the subject): you must see what you are placing
            int pane = compose && hAz != null ? c.saveLayerAlpha(0, 0, w, h, 64) : -1;
            drawBuildings(c, false);
            if (pane >= 0) c.restoreToCount(pane);
        } else if (!free) {
            drawSubjectMarker(c);                 // the camera shows the real subject: only where it is
        }

        if (yearOn && !compose && !still) drawYearHits(c);
        if (drawsSun() && sun != null && onLine(sunAz, sunAlt)) { int fl = faded(c, sunFade); ring(c, sun[0], sun[1], sunR, SUN_INK); unfade(c, fl); }
        if (drawsMoon() && moon != null && onLine(moonAz, moonAlt)) { int fl = faded(c, moonFade); ring(c, moon[0], moon[1], moonR, MOON_INK); unfade(c, fl); }
        if (still) {
            // nothing to grab, nothing to read: the picture only
        } else if (compose) {
            // A grip round the body says it can be moved.
            float[] q = composeMoon ? moon : sun;
            if (q != null) {
                float r = (composeMoon ? moonR : sunR) + 12 * k;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * k);
                paint.setColor(composeMoon ? MOON_INK : SUN_INK);
                if (dashGrip == null) dashGrip = new DashPathEffect(new float[]{4 * k, 5 * k}, 0);
                paint.setPathEffect(dashGrip);
                c.drawCircle(q[0], q[1], r, paint);
                paint.setPathEffect(null);
                if (!dragged) label(c, dragWords(), q[0], q[1] - r - 10 * k, 0xFFFFFFFF, 12);
            }
        } else {
            // 6.24 (owner: the "moon is behind" pills covered the subject): fixed slots on the picture's side, under the
            // compass, the sun's first and the moon's under it
            chipSun.setEmpty();
            chipMoon.setEmpty();
            if (drawsSun()) { int fl = faded(c, sunFade); tag(c, "Sun", sunAz, sunAlt, sun, sunR, SUN_INK, 0); unfade(c, fl); }
            if (drawsMoon()) { int fl = faded(c, moonFade); tag(c, "Moon", moonAz, moonAlt, moon, moonR, 0xFFD9DEF2, drawsSun() ? 1 : 0); unfade(c, fl); }
            tagSubject(c, drawsSun() && drawsMoon() ? 2 : 1);
        }

        if (!ar) {
            drawOutside(c, w, h);
            // after the dimming (6.40): a name just under the picture read as switched off
            for (Object[] o : names) label(c, (String) o[0], (Float) o[1], (Float) o[2], 0xF2FFFFFF, 12);
        }
        if (cross) drawCross(c);
        if (still) return;
        if (!compose || composeSolved) drawCompass(c, w);
        if (heights) drawHeights(c, yH);
        if (compose) drawImpossibleWhy(c, composeMoon ? moon : sun, composeMoon ? moonR : sunR);
    }

    /** AR: a small ring where the subject's foot is, named. */
    private void drawSubjectMarker(Canvas c) {
        if (Math.abs(FrameMath.diff(subjectAz, azCenter)) > 80) return;
        float[] q = at(subjectAz, FrameMath.baseAngle(subjectRise, subjectDist));
        if (q == null) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * k);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(q[0], q[1], 9 * k, paint);
        label(c, "Subject", q[0], q[1] + 24 * k, 0xFFFFFFFF, 12);
    }

    /** The cross to point at a landmark while calibrating the compass. */
    private void drawCross(Canvas c) {
        float x = getWidth() / 2f, y = frame.centerY(), r = 22 * k;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.5f * k);
        paint.setColor(0x99000000);
        c.drawLine(x - r, y, x + r, y, paint);
        c.drawLine(x, y - r, x, y + r, paint);
        paint.setStrokeWidth(2 * k);
        paint.setColor(0xFFFFFFFF);
        c.drawLine(x - r, y, x + r, y, paint);
        c.drawLine(x, y - r, x, y + r, paint);
    }

    /** The heights the body can never reach in the picture: red lines across them, the sky still seen through. */
    private void drawImpossible(Canvas c, int w, int h) {
        if (impossible == null) return;
        Path bands = new Path();
        for (int a = 0; a < impossible.length; a++) {
            if (impossible[a]) continue;
            float[] lo = at(azCenter, Math.max(-1, a - 0.5)), hi = at(azCenter, a + 0.5);
            if (lo == null || hi == null) continue;
            float top = a == impossible.length - 1 ? 0 : hi[1];    // the last degree shades everything above it
            bands.addRect(0, Math.max(0, top), w, Math.min(h, lo[1]), Path.Direction.CW);
        }
        if (bands.isEmpty()) return;
        c.save();
        c.clipPath(bands);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x38E5484D);          // red, so "shaded red" under the picture is what you see
        c.drawRect(0, 0, w, h, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * k);
        paint.setColor(0x99F87171);
        float gap = 10 * k;
        for (float x = -h; x < w; x += gap) c.drawLine(x, h, x + h, 0, paint);
        c.restore();
        // The reason is drawn last, over the picture (drawImpossibleWhy).
    }

    /**
     * 3.22: why the sky is shaded, on the shading (it was a red line under every answer): near the top of the picture,
     * drawn last so the subject and the sun never cover it, and moved off the sun if it sits there.
     */
    private void drawImpossibleWhy(Canvas c, float[] body, float bodyR) {
        if (impossible == null || impossibleWhy == null) return;
        // The shaded band that shows most in the picture (a band can sit between heights that are possible: the
        // highest ones count as possible when no sunset passes them, 3.22.2 on the phone)
        float bestTop = 0, bestBottom = 0;
        boolean above = false;   // 3.23 (phase 3, B-08): the strip just above the picture is shaded (it often is)
        for (int a = 0; a < impossible.length; a++) {
            if (impossible[a]) continue;
            int e = a;
            while (e + 1 < impossible.length && !impossible[e + 1]) e++;
            float[] lo = at(azCenter, Math.max(-1, a - 0.5)), hi = at(azCenter, e + 0.5);
            float lowY = lo == null ? frame.bottom : lo[1];
            float upY = e == impossible.length - 1 || hi == null ? -1e6f : hi[1];   // the last degree shades all above
            if (upY <= frame.top - 30 * k && lowY >= frame.top - 2 * k) above = true;
            float top = Math.max(frame.top, upY), bottom = Math.min(frame.bottom, lowY);
            if (bottom - top > bestBottom - bestTop) {
                bestTop = top;
                bestBottom = bottom;
            }
            a = e;
        }
        // Under the compass numbers when the band starts at the picture's top, never past the band's lower edge
        float y = bestTop + (bestTop <= frame.top + 1 ? 42 * k : 16 * k), bottom = bestBottom - 12 * k;
        if (body != null && Math.abs(body[1] - y) < bodyR + 40 * k) y = body[1] + bodyR + 40 * k;
        if (bestBottom - bestTop < 28 * k || y > bottom) {
            // No room inside the picture: in the shading just above it, under the keys
            y = frame.top - 16 * k;
            if (!above || y - 12 * k < topInset + headroomDp * k - 4 * k) return;
        }
        text.setTextSize(sp(12f));
        // Clear of the heights scale on the right: the short words when the long ones would reach it
        String s = text.measureText(impossibleWhy) + 20 * k < frame.width() - 2 * 48 * k ? impossibleWhy
                : "The " + (composeMoon ? "moon" : "sun") + " can't be here";
        pill(c, s, frame.centerX(), y, 0xD92A0E10, 0xFFFECACA);
    }

    private static final float[] SKY_STOPS = {0f, 1 / 6f, 2 / 6f, 3 / 6f, 4 / 6f, 5 / 6f, 1f};

    private void drawSky(Canvas c, int w, int h) {
        int n = 7;
        int[] colors = new int[n];
        for (int i = 0; i < n; i++) colors[i] = skyAt(Math.max(0, elevationAt(h * SKY_STOPS[i])));
        if (skyShader == null || skyH != h || !java.util.Arrays.equals(colors, skyColors)) {
            skyShader = new LinearGradient(0, 0, 0, h, colors, SKY_STOPS, Shader.TileMode.CLAMP);
            skyColors = colors;
            skyH = h;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(skyShader);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // The sky is brighter and warmer on the sun's side, most of all when the sun is low.
        if (sunAlt > -10 && !compose) {
            float[] s = at(sunAz, Math.max(sunAlt, -2));
            if (s != null) {
                double low = Math.max(0, Math.min(1, (25 - sunAlt) / 25));
                double up = Math.max(0, Math.min(1, (sunAlt + 10) / 10));
                int a = (int) (150 * up * (0.45 + 0.55 * low));
                int warm = mix(0xFFFFF1D0, 0xFFFF9A4D, low);
                float r = (float) Math.max(w * 0.9, pxPerUnit * Math.tan(Math.toRadians(14)));
                paint.setShader(new RadialGradient(s[0], s[1], r,
                        new int[]{Ui.withAlpha(warm, a), Ui.withAlpha(warm, a / 3), Ui.withAlpha(warm, 0)},
                        new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
            }
        }
    }

    private void drawStars(Canvas c) {
        if (sunAlt > -5 || compose) return;
        float dark = (float) Math.min(1, (-5 - sunAlt) / 9);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < STARS; i++) {
            if (Math.abs(FrameMath.diff(starAz[i], azCenter)) > 100) continue;
            float[] q = at(starAz[i], starAlt[i]);
            if (q == null || q[0] < 0 || q[0] > getWidth() || q[1] < 0 || q[1] > getHeight()) continue;
            float low = Math.min(1, starAlt[i] / 12f);          // haze near the horizon hides them
            paint.setColor(Color.argb((int) (230 * dark * starMag[i] * low), 255, 255, 255));
            c.drawCircle(q[0], q[1], (0.6f + starMag[i]) * k, paint);
        }
    }

    // ---- 6.59 (owner: "a button to show all alignment as multiple instances, and all paths of moon and sun through the year
    // as a way to see if it ever come on that path"): the year at once ----

    /** One day's path: azimuths and heights every 15 minutes. */
    static final class DayPath { final double[] az, alt; DayPath(double[] az, double[] alt) { this.az = az; this.alt = alt; } }
    /** One lined-up moment of the year: when, where, which body, and its label ("Mar 3"). */
    static final class YearHit { final long timeMs; final double az, alt; final boolean moon; final String label;
        YearHit(long t, double az, double alt, boolean moon, String label) { timeMs = t; this.az = az; this.alt = alt; this.moon = moon; this.label = label; } }

    private boolean yearOn;
    private java.util.List<DayPath> yearSun, yearMoon;
    private java.util.List<YearHit> yearHits;
    private final java.util.List<float[]> hitSpots = new java.util.ArrayList<>();   // x, y, index: where each was drawn

    void setYear(boolean on, java.util.List<DayPath> sun, java.util.List<DayPath> moon, java.util.List<YearHit> hits) {
        yearOn = on;
        yearSun = sun;
        yearMoon = moon;
        yearHits = hits;
        invalidate();
    }

    boolean yearShown() { return yearOn; }

    private void drawYearPaths(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setPathEffect(null);
        paint.setStrokeWidth(1.2f * k);
        if (drawsMoon() && yearMoon != null) { paint.setColor(Ui.withAlpha(MOON_INK, (int) (70 * moonFade))); for (DayPath d : yearMoon) yearPath(c, d); }
        if (drawsSun() && yearSun != null) { paint.setColor(Ui.withAlpha(SUN_INK, (int) (90 * sunFade))); for (DayPath d : yearSun) yearPath(c, d); }
    }

    private void yearPath(Canvas c, DayPath d) {
        path.reset();
        boolean pen = false;
        for (int i = 0; i < d.az.length; i++) {
            if (d.alt[i] < -1 || Math.abs(FrameMath.diff(d.az[i], azCenter)) > 85 || !atInto(d.az[i], d.alt[i])) { pen = false; continue; }
            if (!pen) { path.moveTo(pt[0], pt[1]); pen = true; } else path.lineTo(pt[0], pt[1]);
        }
        c.drawPath(path, paint);
    }

    /** The lined-up moments as small discs, each with its day where there is room; drawn over the subject. */
    private void drawYearHits(Canvas c) {
        hitSpots.clear();
        if (yearHits == null) return;
        java.util.List<RectF> used = new java.util.ArrayList<>();
        text.setTextSize(sp(10f));
        text.setTextAlign(Paint.Align.LEFT);
        for (int i = 0; i < yearHits.size(); i++) {
            YearHit h = yearHits.get(i);
            if (h.moon ? !drawsMoon() : !drawsSun()) continue;
            if (Math.abs(FrameMath.diff(h.az, azCenter)) > 85) continue;
            float[] q = at(h.az, h.alt);
            if (q == null || q[0] < 0 || q[0] > getWidth() || q[1] < 0 || q[1] > getHeight()) continue;
            int ink = h.moon ? MOON_INK : SUN_INK;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(ink, 200));
            c.drawCircle(q[0], q[1], 4.2f * k, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f * k);
            paint.setColor(0xCCFFFFFF);
            c.drawCircle(q[0], q[1], 4.2f * k, paint);
            hitSpots.add(new float[]{q[0], q[1], i});
            float tw = text.measureText(h.label);
            RectF r = new RectF(q[0] + 7 * k, q[1] - 7 * k, q[0] + 9 * k + tw, q[1] + 6 * k);
            boolean free = true;
            for (RectF u : used) if (RectF.intersects(u, r)) { free = false; break; }
            if (!free) continue;
            used.add(r);
            text.setColor(0xFFF5F2EC);
            text.setShadowLayer(3 * k, 0, k, 0xCC000000);
            c.drawText(h.label, r.left, q[1] + 4 * k, text);
            text.setShadowLayer(0, 0, 0, 0);
        }
    }

    /** The lined-up moment drawn under a tap, or -1. */
    private long yearHitAt(float x, float y) {
        if (!yearOn || yearHits == null) return -1;
        float best = 24 * k;
        long t = -1;
        for (float[] s0 : hitSpots) {
            float d = (float) Math.hypot(s0[0] - x, s0[1] - y);
            if (d < best) { best = d; t = yearHits.get((int) s0[2]).timeMs; }
        }
        return t;
    }

    /** Where a body travels: a fine dashed curve with a dot and the time on every full hour. */
    private void drawPath(Canvas c, double[] az, double[] alt, int color, boolean labels, double bodyAz, double bodyAlt) {
        if (az == null) return;
        path.reset();
        boolean pen = false;
        for (int i = 0; i < az.length; i++) {
            if (alt[i] < -1.5 || Math.abs(FrameMath.diff(az[i], azCenter)) > 85 || !atInto(az[i], alt[i])) { pen = false; continue; }
            if (!pen) { path.moveTo(pt[0], pt[1]); pen = true; } else path.lineTo(pt[0], pt[1]);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2 * k);
        paint.setColor(Ui.withAlpha(color, 215));
        if (dashPath == null) dashPath = new DashPathEffect(new float[]{1.5f * k, 5 * k}, 0);
        paint.setPathEffect(dashPath);
        c.drawPath(path, paint);
        paint.setPathEffect(null);
        text.setTextSize(sp(11f));
        text.setTextAlign(Paint.Align.CENTER);
        // 6.40 (visual audit 7): no hour beside the body itself (this path's own: it was measured to the sun, so the moon's
        // ring had "4:00 AM" written through it)
        float[] now = at(bodyAz, bodyAlt);
        boolean tight = hoursTight(az, alt);
        int wrote = hours(c, az, alt, color, labels, now, tight ? 0 : -1);
        if (labels && tight && wrote == 0) hours(c, az, alt, color, true, now, 1);
    }

    /** 6.41 (audit: "2:00 PM" under "Drag the sun", "1:00 PM" under the "Sun down" chip): words no hour may touch. */
    private final RectF[] taken = {new RectF(), new RectF()};
    private int takenN;

    private String dragWords() { return composeMoon ? "Drag the moon" : "Drag the sun"; }

    /** Where this frame's words lie: "Drag the sun" over the grip {@code grip}, or the chips of the bodies out of sight. */
    private void findWords(float[] grip, float gripR, float[] sun, float[] moon) {
        takenN = 0;
        if (still) return;
        if (compose) {
            if (dragged || grip == null) return;
            text.setTextSize(sp(12f));
            float half = text.measureText(dragWords()) / 2 + 4 * k, y = grip[1] - gripR - 22 * k;
            taken[takenN++].set(grip[0] - half, y - 9 * k, grip[0] + half, y + 9 * k);
            return;
        }
        String s = drawsSun() ? awayWords("Sun", sunAz, sunAlt, sun) : null, m = drawsMoon() ? awayWords("Moon", moonAz, moonAlt, moon) : null;
        if (s != null && !s.isEmpty()) chipAt(s, 0, taken[takenN++]);
        if (m != null && !m.isEmpty()) chipAt(m, drawsSun() ? 1 : 0, taken[takenN++]);
    }

    /** The dots and names of the hours on a path: {@code which} -1 all of them, 0 the even ones, 1 the odd. How many were named. */
    private int hours(Canvas c, double[] az, double[] alt, int color, boolean labels, float[] now, int which) {
        int wrote = 0;
        for (int i = 0; i < az.length; i++) {
            if (pLabels == null || pLabels[i] == null || alt[i] < 0) continue;
            if (Math.abs(FrameMath.diff(az[i], azCenter)) > 85) continue;
            float[] q = at(az[i], alt[i]);
            if (q == null) continue;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.withAlpha(color, 230));
            c.drawCircle(q[0], q[1], 2.6f * k, paint);
            if (!labels || which >= 0 && evenHour(pLabels[i]) != (which == 0)) continue;
            // 6.40: the words stand off the path, on the side it falls away from (8 dp over the dot, the path struck them out)
            float[] a = at(az[Math.max(0, i - 1)], alt[Math.max(0, i - 1)]), b = at(az[Math.min(az.length - 1, i + 1)], alt[Math.min(az.length - 1, i + 1)]);
            float nx = 0, ny = -1;
            if (a != null && b != null) {
                float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.hypot(dx, dy);
                if (len > 0.5f) {
                    nx = dy / len;
                    ny = -dx / len;
                    if (ny > 0) { nx = -nx; ny = -ny; }          // the upper side of the path
                }
            }
            float half = text.measureText(pLabels[i]) / 2, tall = sp(5f);
            float off = 7 * k + Math.abs(nx) * half + Math.abs(ny) * tall;
            float x = q[0] + nx * off, y = q[1] + ny * off;
            // No hour under the keys, over the compass or the chip along the picture's top, or over the heights on its
            // right (audit 3.2.2); whole inside the picture or not at all (5.1.5)
            float top = Math.max(topInset + headroomDp * k, frame.top + 30 * k);
            boolean clear = y - tall > top && x + half < frame.right - 46 * k && x - half > frame.left + 4 * k;
            if (chip && linedChipShown() && y - tall < frame.top + 66 * k && x - half < frame.left + 104 * k) clear = false;
            // clear of the body's ring, and of its name to the right of it
            if (now != null && x + half > now[0] - 26 * k && x - half < now[0] + 48 * k && Math.abs(y - now[1]) < 26 * k + tall) clear = false;
            for (int j = 0; j < takenN; j++) if (taken[j].intersects(x - half, y - tall, x + half, y + tall)) clear = false;
            if (!clear) continue;
            label(c, pLabels[i], x, y, Ui.withAlpha(color, 240), 11);
            wrote++;
        }
        return wrote;
    }

    /** 6.40: the hours come closer than 60 dp together near the picture's middle: only every second one is written. */
    private boolean hoursTight(double[] az, double[] alt) {
        float[] last = null;
        int at = -1;
        for (int i = 0; i < az.length; i++) {
            if (pLabels == null || pLabels[i] == null || alt[i] < 0 || Math.abs(FrameMath.diff(az[i], azCenter)) > 85) continue;
            float[] q = at(az[i], alt[i]);
            if (q == null) continue;
            boolean in = frame.contains(q[0], q[1]);
            if (last != null && i - at <= 6 && (in || frame.contains(last[0], last[1])) && Math.hypot(q[0] - last[0], q[1] - last[1]) < 60 * k) return true;
            last = q;
            at = i;
        }
        return false;
    }

    /** "4:00 AM", "16:00": an even hour? (the same ones however the path moves on with the time) */
    static boolean evenHour(String label) {
        int h = 0;
        for (int i = 0; i < label.length() && Character.isDigit(label.charAt(i)); i++) h = h * 10 + Character.digit(label.charAt(i), 10);
        return h % 2 == 0;
    }

    /** Your line, standing up from the horizon: where the sun or moon has to be. */
    private void drawLine(Canvas c, float yH) {
        if (Math.abs(FrameMath.diff(lineAz, azCenter)) > 80) return;
        float[] base = at(lineAz, 0), top = at(lineAz, 60);
        if (base == null) return;
        float ty = top == null ? 0 : top[1];
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * k);
        paint.setColor(0x80FFFFFF);
        if (dashLine == null) dashLine = new DashPathEffect(new float[]{5 * k, 6 * k}, 0);
        paint.setPathEffect(dashLine);
        c.drawLine(base[0], base[1], top == null ? base[0] : top[0], ty, paint);
        paint.setPathEffect(null);
    }

    private void drawSun(Canvas c, float x, float y, float r) {
        float glow = Math.max(r * 7, 30 * k);
        paint.setStyle(Paint.Style.FILL);
        if (sunGlow == null || sunGlowR != glow) {
            sunGlow = new RadialGradient(0, 0, glow, new int[]{0xCCFFE9A8, 0x55FFB45A, 0x00FF9F40},
                    new float[]{0f, 0.3f, 1f}, Shader.TileMode.CLAMP);
            sunGlowR = glow;
        }
        glowAt.setTranslate(x, y);
        sunGlow.setLocalMatrix(glowAt);
        paint.setShader(sunGlow);
        c.drawCircle(x, y, glow, paint);
        paint.setShader(null);
        // Low in the sky the sun is deep orange; high up it is near white.
        paint.setColor(mix(0xFFFF8A3D, 0xFFFFFBEA, Math.max(0, Math.min(1, sunAlt / 12))));
        c.drawCircle(x, y, r, paint);
    }

    /** The moon with its real phase: a faint whole disc and the lit part bright. */
    private void drawMoon(Canvas c, float x, float y, float r) {
        paint.setStyle(Paint.Style.FILL);
        // A soft glow, so the moon is the brightest thing in the picture even when it is a thin crescent.
        float glow = Math.max(r * 5, 24 * k);
        int ga = (int) (0x70 * (0.45 + 0.55 * moonLit));
        if (moonGlow == null || moonGlowR != glow || moonGlowA != ga) {
            moonGlow = new RadialGradient(0, 0, glow, new int[]{ga << 24 | 0xF4F1E6, 0x00F4F1E6}, null, Shader.TileMode.CLAMP);
            moonGlowR = glow;
            moonGlowA = ga;
        }
        glowAt.setTranslate(x, y);
        moonGlow.setLocalMatrix(glowAt);
        paint.setShader(moonGlow);
        c.drawCircle(x, y, glow, paint);
        paint.setShader(null);
        paint.setColor(0x52F4F1E6);
        c.drawCircle(x, y, r, paint);
        paint.setColor(mix(0xFFF6C89A, 0xFFF4F1E6, Math.max(0, Math.min(1, moonAlt / 10))));
        float f = (float) moonLit;
        if (f > 0.98f) {
            c.drawCircle(x, y, r, paint);
        } else if (f > 0.02f) {
            path.reset();
            tmp.set(x - r, y - r, x + r, y + r);
            path.arcTo(tmp, -90, 180);
            float rx = r * Math.abs(1 - 2 * f);
            tmp.set(x - rx, y - r, x + rx, y + r);
            path.arcTo(tmp, 90, f > 0.5f ? 180 : -180);
            path.close();
            c.save();
            if (!moonWaxing) c.scale(-1, 1, x, y);
            c.drawPath(path, paint);
            c.restore();
        }
    }

    /** The land: haze at the horizon that takes the sky's colour, darker towards your feet. */
    private void drawGround(Canvas c, int w, int h, float yH, float[] sun) {
        if (yH >= h) return;
        float top = Math.max(yH, 0);
        int far = groundFar(), near = groundNear();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, top, 0, Math.max(top + 1, Math.min(h, top + 0.5f * pxPerUnit)),
                far, near, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, paint);
        paint.setShader(null);
        // The horizon, a fine pale line: where the land ends and the sky begins.
        if (yH > 0) {
            paint.setColor(0x66FFFFFF);
            c.drawRect(0, yH - 0.5f * k, w, yH + 0.5f * k, paint);
        }
        // A thin bright rim where the low sun meets the land.
        if (sun != null && sunAlt > -3 && sunAlt < 12 && yH > 0 && !compose) {
            float r = (float) (pxPerUnit * Math.tan(Math.toRadians(9)));
            paint.setShader(new RadialGradient(sun[0], yH, r, new int[]{0x99FFD9A0, 0x00FFD9A0}, null, Shader.TileMode.CLAMP));
            c.drawRect(sun[0] - r, yH - 1.5f * k, sun[0] + r, yH + 1.5f * k, paint);
            paint.setShader(null);
        }
    }

    /**
     * The subject's own building(s) to draw it by, or null: those whose mapped height is near the subject's (a tower's
     * pin on a wide podium does not turn the podium into a 300 m block) and not wider than 400 m.
     */
    private boolean[] ownToDraw() {
        if (ownE == null || subjectHeight <= 0) return null;
        boolean[] use = new boolean[ownE.length];
        boolean any = false;
        for (int b = 0; b < ownE.length; b++) {
            // its own height may be a guess (9 m): the shape is the map's, the height the subject's
            if (!ownGuess[b] && Math.abs(ownH[b] - subjectHeight) > Math.max(3, subjectHeight * 0.35)) continue;
            double minE = Double.MAX_VALUE, maxE = -Double.MAX_VALUE, minN = Double.MAX_VALUE, maxN = -Double.MAX_VALUE;
            for (int i = 0; i < ownE[b].length; i++) {
                minE = Math.min(minE, ownE[b][i]); maxE = Math.max(maxE, ownE[b][i]);
                minN = Math.min(minN, ownN[b][i]); maxN = Math.max(maxN, ownN[b][i]);
            }
            if (Math.max(maxE - minE, maxN - minN) > 400) continue;
            use[b] = any = true;
        }
        return any ? use : null;
    }

    /** For the tests: the subject is drawn as its own mapped building; how many other buildings are in the scene. */
    boolean ownForTest() { return ownShown() != null; }
    int othersForTest() { return hAz == null ? 0 : hAz.length; }

    /** The own buildings the subject is drawn by now (as drawSubject decides), or null. */
    private boolean[] ownShown() {
        return drawingExtra || hideSubject ? null : ownToDraw();
    }

    /** 6.23.3: building {@code b} of the drawn list stands beside the pin and is drawn as the subject: not again. */
    private boolean drawnAsSubject(boolean[] own, int b) {
        return own != null && hOwn != null && hOwn[b] >= 0 && hOwn[b] < own.length && own[hOwn[b]];
    }

    /** The subject's own building(s) as one silhouette in {@code path}, at the subject's height, on its ground. */
    private boolean ownOutline(boolean[] use) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        for (int b = 0; b < ownE.length; b++) {
            if (!use[b]) continue;
            int corners = ownE[b].length;
            float[][] foot = new float[corners][], top = new float[corners][];
            for (int i = 0; i < corners; i++) {
                double d = Math.max(1, Math.hypot(ownE[b][i], ownN[b][i]));
                double az = Astro.norm360(Math.toDegrees(Math.atan2(ownE[b][i], ownN[b][i])));
                foot[i] = at(az, FrameMath.baseAngle(subjectRise, d));
                top[i] = at(az, FrameMath.topAngle(subjectHeight, d, subjectRise));
            }
            for (int i = 0; i < corners; i++) {
                int j = (i + 1) % corners;
                float[] b1 = foot[i], t1 = top[i], t2 = top[j], b2 = foot[j];
                if (b1 == null || t1 == null || t2 == null || b2 == null) continue;
                double area = (t1[0] - b1[0]) * (t1[1] + b1[1]) + (t2[0] - t1[0]) * (t2[1] + t1[1])
                        + (b2[0] - t2[0]) * (b2[1] + t2[1]) + (b1[0] - b2[0]) * (b1[1] + b2[1]);
                if (area >= 0) {
                    path.moveTo(b1[0], b1[1]); path.lineTo(t1[0], t1[1]); path.lineTo(t2[0], t2[1]); path.lineTo(b2[0], b2[1]);
                } else {
                    path.moveTo(b2[0], b2[1]); path.lineTo(t2[0], t2[1]); path.lineTo(t1[0], t1[1]); path.lineTo(b1[0], b1[1]);
                }
                path.close();
            }
            // the roof too, so a low wide shape reads whole from above
            boolean ok = true;
            for (float[] q : top) if (q == null) ok = false;
            if (ok && corners > 2) {
                path.moveTo(top[0][0], top[0][1]);
                for (int i = 1; i < corners; i++) path.lineTo(top[i][0], top[i][1]);
                path.close();
            }
        }
        tmp.setEmpty();
        if (!path.isEmpty()) path.computeBounds(tmp, true);
        return tmp.height() >= 2 * k;
    }

    // ---- 6.3, Describe it: the other subjects (the sun between two towers: both drawn, the gap between not) ----

    private double[][] extras;          // {az, metres, height, kind, rise}
    private String[] extraNames;
    private boolean hideSubject, drawingExtra;
    private String labelOverride;

    void setExtras(double[][] extras, String[] names, boolean hideSubject) {
        this.extras = extras;
        this.extraNames = names;
        this.hideSubject = hideSubject;
        invalidate();
    }

    private void drawExtras(Canvas c, float yH) {
        if (extras == null) return;
        double az = subjectAz, dist = subjectDist, hgt = subjectHeight, rise = subjectRise;
        int kind = subjectKind;
        drawingExtra = true;
        try {
            for (int i = 0; i < extras.length; i++) {
                subjectAz = extras[i][0];
                subjectDist = extras[i][1];
                subjectHeight = extras[i][2];
                subjectKind = (int) extras[i][3];
                subjectRise = extras[i][4];
                labelOverride = extraNames != null && i < extraNames.length ? extraNames[i] : null;
                drawSubject(c, yH);
            }
        } finally {
            drawingExtra = false;
            labelOverride = null;
            subjectAz = az;
            subjectDist = dist;
            subjectHeight = hgt;
            subjectKind = kind;
            subjectRise = rise;
        }
    }

    /** The names under the subjects, {words, x, y}: written over the buildings in front. */
    private final java.util.ArrayList<Object[]> names = new java.util.ArrayList<>();

    /** The subject, standing on the horizon in the direction of the line, drawn to scale when its height is known. */
    private void drawSubject(Canvas c, float yH) {
        if (Math.abs(FrameMath.diff(subjectAz, azCenter)) > 80) return;
        double baseAlt = FrameMath.baseAngle(subjectRise, subjectDist);
        float[] base = at(subjectAz, baseAlt);
        if (base == null) return;
        float x = base[0], y = base[1];
        if (y < yH - 1.5f * k) drawHill(c, x, y, yH);   // higher ground: the subject stands on a rise of the land
        // 3.22 (owner: "the subject must stand out from the background"): the subject in its own blue, the colour that
        // marks it on the maps, with a pale lit edge and a thin light outline; the buildings stay dark grey.
        int fill = mix(Ui.ROUTE_BLUE, 0xFF000000, 0.35), rim = mix(Ui.ROUTE_BLUE, 0xFFFFFFFF, 0.65);
        if (subjectHeight > 0) {
            float[] t = at(subjectAz, FrameMath.topAngle(subjectHeight, subjectDist, subjectRise));
            float hp = t == null ? 0 : y - t[1];
            boolean[] own = drawingExtra || hideSubject ? null : ownToDraw();
            boolean real = own != null && ownOutline(own);        // the building itself, as the map has it
            if (real || hp >= 2 * k) {
                if (!real) outline(x, y + 1.5f * k, (float) (hp * FrameMath.KIND_WIDTHS[subjectKind]), hp);
                paint.setStyle(Paint.Style.FILL);
                boolean byMoon = only == 1 || (compose && composeMoon);
                double lightAz = byMoon ? moonAz : sunAz, lightAlt = byMoon ? moonAlt : sunAlt;
                if (lightAlt > -6) {
                    // 3.16: a silhouette lit on the light's side, as the camera sees it: the shape in the rim's colour,
                    // then itself again moved away from the light, so only a thin edge on that side stays lit.
                    double side = FrameMath.diff(lightAz, subjectAz);
                    float d = Math.max(1, 1.3f * k);
                    float dx = Math.abs(side) < 2 ? 0 : side > 0 ? -d : d;
                    c.save();
                    c.clipPath(path);
                    paint.setColor(rim);
                    c.drawPath(path, paint);
                    c.translate(dx, d * (dx == 0 ? 1f : 0.6f));
                    paint.setColor(fill);
                    c.drawPath(path, paint);
                    c.restore();
                } else {
                    paint.setColor(fill);
                    c.drawPath(path, paint);
                }
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1, k));
                paint.setColor(0x8CFFFFFF);
                c.drawPath(path, paint);
            }
        }
        // A small marker so the subject is found even when it is a speck, or has no height yet.
        subjectDot(c, paint, x, y, k * 0.75f);
        // Its name sits under its feet, out of the sky where the sun and moon are.
        String label = labelOverride != null ? labelOverride
                : name != null ? name : subjectHeight > 0 ? "Subject · " + Fmt.height(subjectHeight) + " tall" : "Subject";
        // 6.39: written after the buildings between you and it, which cut its name
        names.add(new Object[]{label, x, Math.min(getHeight() - bottomInset + 40 * k, y + 24 * k)});
    }

    /** 6.40 (visual audit 10): the subject's mark on every map and in the picture: an ink dot in a white ring (blue is You). */
    static void subjectDot(Canvas c, Paint paint, float x, float y, float k) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(x, y, 7 * k, paint);
        paint.setColor(0xFF1C1B19);
        c.drawCircle(x, y, 5 * k, paint);
    }

    /** The land rising from the horizon to the subject's foot: a soft hill as wide as it is gentle. */
    private void drawHill(Canvas c, float x, float top, float yH) {
        float up = yH - top, half = Math.max(70 * k, up * 7);
        path.reset();
        path.moveTo(x - half, yH);
        path.cubicTo(x - half * 0.45f, yH, x - half * 0.3f, top, x, top);
        path.cubicTo(x + half * 0.3f, top, x + half * 0.45f, yH, x + half, yH);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(groundFar());
        c.drawPath(path, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, k));
        paint.setColor(0x66FFFFFF);
        c.drawPath(path, paint);
    }

    /**
     * The subject by kind, feet at (x, y), wp wide and hp tall (3.16, owner chose the pictograms): built like Otl
     * Aicher's Ulm pictograms, of circles and straight edges, solid, at the proportions the app works with.
     */
    private void outline(float x, float y, float wp, float hp) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        float l = x - wp / 2, r = x + wp / 2, t = y - hp, thin = Math.max(0.6f * k, 0.04f * wp);
        switch (subjectKind) {
            case 0: {   // person: head, shoulders and body, two legs
                float head = Math.min(wp * 0.32f, hp * 0.1f);
                path.addCircle(x, t + head, head, Path.Direction.CW);
                tmp.set(l, t + head * 2 + hp * 0.03f, r, t + hp * 0.6f);
                path.addRoundRect(tmp, wp * 0.3f, wp * 0.3f, Path.Direction.CW);
                path.addRect(l + wp * 0.08f, t + hp * 0.56f, x - wp * 0.04f, y, Path.Direction.CW);
                path.addRect(x + wp * 0.04f, t + hp * 0.56f, r - wp * 0.08f, y, Path.Direction.CW);
                break;
            }
            case 1: {   // tree: a round crown on a straight trunk
                float crown = Math.min(wp / 2, hp * 0.36f);
                path.addCircle(x, t + crown, crown, Path.Direction.CW);
                path.addRect(x - Math.max(thin, wp * 0.08f), t + crown, x + Math.max(thin, wp * 0.08f), y, Path.Direction.CW);
                break;
            }
            case 2: {   // house: a roof at 45 degrees over the walls, a door
                float drop = Math.min(wp / 2, hp * 0.55f), eaves = t + drop;
                path.moveTo(l, eaves);
                path.lineTo(x, t);
                path.lineTo(r, eaves);
                path.close();
                path.addRect(l + wp * 0.08f, eaves - 0.5f, r - wp * 0.08f, y, Path.Direction.CW);
                path.addRect(x - wp * 0.07f, y - hp * 0.3f, x + wp * 0.07f, y, Path.Direction.CCW);   // the door, open
                break;
            }
            case 3:     // building: a block
                path.addRect(l, t, r, y, Path.Direction.CW);
                break;
            case 4: {   // tower: a tapering shaft, a round pod, a mast
                float podY = t + hp * 0.3f, pod = Math.min(wp * 0.45f, hp * 0.06f);
                path.moveTo(l, y);
                path.lineTo(x - wp * 0.14f, podY);
                path.lineTo(x + wp * 0.14f, podY);
                path.lineTo(r, y);
                path.close();
                path.addCircle(x, podY, pod, Path.Direction.CW);
                path.addRect(x - thin / 2, t, x + thin / 2, podY, Path.Direction.CW);
                break;
            }
            default: {  // peak: a summit and a lower shoulder beside it
                path.moveTo(l, y);
                path.lineTo(x, t);
                path.lineTo(x + wp * 0.16f, t + hp * 0.42f);
                path.lineTo(x + wp * 0.24f, t + hp * 0.3f);
                path.lineTo(r, y);
                path.close();
            }
        }
    }

    private void ring(Canvas c, float x, float y, float r, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * k);
        paint.setColor(color);
        c.drawCircle(x, y, r + 7 * k, paint);
        // 6.26.1 (owner: "move the lined up pill, keep it on the side, it is covering the view"): a small chip at a fixed
        // place, the picture's top left just under the compass, never over the subject or the body
        // 6.28 (critique P1-1): not on a small still picture (Your shot, Where to stand): the ring says it, the sheet too
        // 6.40 (visual audit 6): nor under the Answer band, which says "Lined up" itself
        if (still || !chip) return;
        text.setTextSize(sp(12f));
        String s = "\u25cf Lined up";
        float w = text.measureText(s) + 20 * k;
        pill(c, s, frame.left + 8 * k + w / 2, frame.top + 40 * k + 10 * k, color, 0xFF1A1203);
    }

    /** 6.26.1: the Lined up chip holds the top left slot, so a chip pointing left starts below it. */
    private boolean linedChipShown() {
        return chip && !still && (drawsSun() && sunAlt > -2 && onLine(sunAz, sunAlt) || drawsMoon() && moonAlt > -2 && onLine(moonAz, moonAlt));
    }

    private boolean chip, heights = true, behindSaid;
    private String name;

    /** 6.44: the subject's own name under it (the viewfinder), not "Subject · 330 m tall". */
    void setName(String n) { name = n == null || n.trim().isEmpty() ? null : n.length() > 26 ? n.substring(0, 25).trim() + "\u2026" : n; }

    /** 6.44: whether the degrees stand down the picture's side. */
    void setHeights(boolean on) { if (heights != on) { heights = on; invalidate(); } }

    /** 6.44: "Lined up behind you" is said over the picture: no chip says it again. */
    void setBehindSaid(boolean on) { behindSaid = on; }

    /** Whether the picture says "Lined up" itself (the Camera layout: nothing else there does). */
    void setChip(boolean on) { chip = on; }

    /**
     * The name beside a body when it is small, or which way to turn when it is out of sight. 6.24 (owner: the pills "are
     * in front and annoying covering the subject, they need to be on the side or in a fixed position"): a body out of the
     * picture is a small chip hugging the picture's side, at a fixed slot just under the compass (slot 0 the sun, 1 the
     * moon): an arrow and a few words, left when it is to the left, else right.
     */
    private void tag(Canvas c, String name, double az, double alt, float[] q, float r, int color, int slot) {
        String s = awayWords(name, az, alt, q);
        if (s == null) {
            if (onLine(az, alt)) return;                       // the ring already names it
            if (r < 12 * k) {
                text.setTextSize(sp(12f));
                text.setTextAlign(Paint.Align.LEFT);
                text.setColor(0x80000000);
                c.drawText(name, q[0] + r + 7 * k + k, q[1] + 4 * k + k, text);
                text.setColor(color);
                c.drawText(name, q[0] + r + 7 * k, q[1] + 4 * k, text);
            }
            return;
        }
        if (s.isEmpty()) return;
        chipAt(s, slot, tmp);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x990B1220);
        c.drawRoundRect(tmp, tmp.height() / 2, tmp.height() / 2, paint);
        (name.equals("Moon") ? chipMoon : chipSun).set(tmp);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(color);
        c.drawText(s, tmp.centerX(), tmp.centerY() + text.getTextSize() * 0.35f, text);
    }

    /** 6.45 (a blind run, looking at the moon: "Big Ben is gone, and nothing says where"): the way back to the subject. */
    private void tagSubject(Canvas c, int slot) {
        chipSubject.setEmpty();
        if (free || still) return;
        double off = FrameMath.diff(subjectAz, azCenter), halfW = Math.toDegrees(Math.atan(frame.width() / 2 / pxPerUnit));
        if (Math.abs(off) < halfW) return;
        String n = name == null ? "Subject" : name.length() > 18 ? name.substring(0, 17).trim() + "\u2026" : name;
        chipAt(off < 0 ? "\u2190 " + n : n + " \u2192", slot, chipSubject);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x990B1220);
        c.drawRoundRect(chipSubject, chipSubject.height() / 2, chipSubject.height() / 2, paint);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xFFF5F2EC);
        c.drawText(off < 0 ? "\u2190 " + n : n + " \u2192", chipSubject.centerX(), chipSubject.centerY() + text.getTextSize() * 0.35f, text);
    }

    /** What the chip of a body out of sight says; null when it is in the picture. */
    private String awayWords(String name, double az, double alt, float[] q) {
        if (alt < -1) return name + " down";
        if (q != null && q[0] > 0 && q[0] < getWidth() && q[1] > topInset && q[1] < getHeight()) return null;
        double off = FrameMath.diff(az, azCenter);
        double halfW = Math.toDegrees(Math.atan(frame.width() / 2 / pxPerUnit));
        if (Math.abs(off) > 120 && behindSaid) return "";
        if (Math.abs(off) > 150) return name + " behind you";
        if (Math.abs(off) <= halfW && q != null) return (q[1] < frame.top ? "\u2191 " : "\u2193 ") + name;
        // 6.44 (blind runs: "Moon 45°" beside "22° up": which of the two is the height?): the side in words
        String deg = name + ", " + Math.round(Math.abs(off)) + "\u00b0 " + (off < 0 ? "left" : "right");
        return off < 0 ? "\u2190 " + deg : deg + " \u2192";
    }

    /** Where that chip lies: on the left when its body is to the left, else on the right. */
    private void chipAt(String s, int slot, RectF into) {
        text.setTextSize(sp(11f));
        float w = text.measureText(s) + 16 * k, h = 20 * k;
        boolean left = s.startsWith("\u2190");
        if (left && linedChipShown()) slot += 1;                       // 6.26.1: below the Lined up chip
        float y = frame.top + 40 * k + slot * (h + 6 * k);
        float x = left ? frame.left + 8 * k : frame.right - 46 * k - w;   // clear of the heights on the right
        into.set(x, y, x + w, y + h);
    }

    /** What is outside the picture is dimmed; bright corners mark the frame. */
    private void drawOutside(Canvas c, int w, int h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x8C050810);           // the picture is the brightest part of the screen
        c.drawRect(0, 0, w, frame.top, paint);
        c.drawRect(0, frame.bottom, w, h, paint);
        c.drawRect(0, frame.top, frame.left, frame.bottom, paint);
        c.drawRect(frame.right, frame.top, w, frame.bottom, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * k);
        paint.setStrokeCap(Paint.Cap.SQUARE);
        paint.setColor(0xE6FFFFFF);
        float a = 16 * k;
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? frame.left : frame.right, y = i < 2 ? frame.top : frame.bottom;
            c.drawLine(x, y, x + (i % 2 == 0 ? a : -a), y, paint);
            c.drawLine(x, y, x, y + (i < 2 ? a : -a), paint);
        }
    }

    /** A compass along the top of the picture: which way the camera looks. */
    private void drawCompass(Canvas c, int w) {
        float y = frame.top;
        double half = Math.toDegrees(Math.atan(frame.width() / 2 / pxPerUnit));
        int step = half > 30 ? 15 : half > 12 ? 5 : half > 4 ? 2 : 1;
        text.setTextSize(sp(11f));
        text.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, k));
        int first = (int) Math.floor((azCenter - half) / step) * step;
        for (int a = first; a <= azCenter + half + step; a += step) {
            float x = cx + (float) Math.tan(Math.toRadians(a - azCenter)) * pxPerUnit;
            if (x < frame.left + 4 * k || x > frame.right - 4 * k) continue;
            boolean room = x > frame.left + 18 * k && x < frame.right - 44 * k;   // clear of the heights on the right
            int n = ((a % 360) + 360) % 360;
            boolean major = n % (step * 3) == 0 || n % 45 == 0;
            paint.setColor(major ? 0xF2FFFFFF : 0x99FFFFFF);
            c.drawLine(x, y, x, y + (major ? 9 : 5) * k, paint);
            if (major && room) {
                String s = n % 45 == 0 ? Astro.compass(n) : n + "°";
                label(c, s, x, y + 22 * k, n % 45 == 0 ? 0xFFFFFFFF : 0xE6FFFFFF, 10.5f);
            }
        }
    }

    /** Heights above the horizon along the right edge of the picture. */
    private void drawHeights(Canvas c, float yH) {
        double span = FrameMath.fovV(focal, portrait);
        int step = span > 50 ? 10 : span > 20 ? 5 : span > 8 ? 2 : 1;
        text.setTextSize(sp(10.5f));
        text.setTextAlign(Paint.Align.RIGHT);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, k));
        for (int a = 0; a <= 90; a += step) {
            float[] q = at(azCenter, a);
            if (q == null || q[1] < frame.top + 30 * k) break;
            if (q[1] > frame.bottom - 6 * k) continue;
            paint.setColor(a == 0 ? 0xF2FFFFFF : 0x99FFFFFF);
            c.drawLine(frame.right - (a == 0 ? 12 : 6) * k, q[1], frame.right, q[1], paint);
            text.setShadowLayer(3 * k, 0, k, 0xB3000000);
            text.setColor(0xE6FFFFFF);
            c.drawText(a + "°", frame.right - 15 * k, q[1] + 4 * k, text);
            text.clearShadowLayer();
        }
    }

    /** Words straight on the scene, with a soft shadow so they read on any sky. */
    private void label(Canvas c, String s, float x, float y, int color, float size) {
        text.setTextSize(sp(size));
        text.setTextAlign(Paint.Align.CENTER);
        float w = text.measureText(s);
        x = Math.max(w / 2 + 6 * k, Math.min(getWidth() - w / 2 - 6 * k, x));
        text.setShadowLayer(4 * k, 0, k, 0xCC000000);
        text.setColor(color);
        c.drawText(s, x, y + text.getTextSize() * 0.35f, text);
        text.clearShadowLayer();
    }

    private void pill(Canvas c, String s, float x, float y, int bg, int fg) {
        text.setTextSize(sp(12f));
        text.setTextAlign(Paint.Align.CENTER);
        float w = text.measureText(s) + 20 * k, h = 24 * k;
        x = Math.max(w / 2 + 4 * k, Math.min(getWidth() - w / 2 - 4 * k, x));
        tmp.set(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bg);
        c.drawRoundRect(tmp, h / 2, h / 2, paint);
        text.setColor(fg);
        c.drawText(s, x, y + text.getTextSize() * 0.35f, text);
    }

    // ---- touch ----

    private boolean grabBody;   // Build the shot: this drag began on the sun or moon (else it frames the picture)

    /** Where the subject's foot is drawn, and the moon (for tests and checks of what is in the picture). */
    float[] subjectOnScreen() { return at(subjectAz, FrameMath.baseAngle(subjectRise, subjectDist)); }

    float[] moonOnScreen() { return moonAlt > -2 ? at(moonAz, moonAlt) : null; }

    float[] subjectTopOnScreen() {
        return at(subjectAz, subjectHeight > 0 ? FrameMath.topAngle(subjectHeight, subjectDist, subjectRise)
                : FrameMath.baseAngle(subjectRise, subjectDist));
    }

    double aimAz() { return azCenter; }

    double aimPitch() { return pitch; }

    /** The picture the lens takes in, on screen. */
    RectF frameRect() { return new RectF(frame); }

    /** Where the body being placed is drawn (Build the shot), or null. */
    float[] bodyOnScreen() {
        if (!compose) return null;
        return composeMoon ? at(moonAz, moonAlt) : at(sunAz, sunAlt);
    }

    /** Is this point on the body, generously: its ring and a finger's width round it (at least 48 dp across). */
    boolean onBody(float x, float y) {
        float[] q = bodyOnScreen();
        if (q == null) return false;
        float least = 7 * k;
        float r = Math.max(least, (float) (Math.tan(Math.toRadians(0.265)) * pxPerUnit)) + 12 * k;
        return Math.hypot(x - q[0], y - q[1]) <= Math.max(r + 24 * k, 24 * k);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (still) return super.onTouchEvent(e);    // a tap may open the viewfinder; nothing moves
        pinch.onTouchEvent(e);
        taps.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = lastY = e.getY();
                axis = 0;
                pinching = false;
                grabBody = compose && onBody(e.getX(), e.getY());
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (pinching || e.getPointerCount() > 1) {
                    lastX = e.getX();
                    lastY = e.getY();
                    return true;
                }
                if (axis == 0) {
                    float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                    if (Math.max(dx, dy) > 10 * k) axis = dx >= dy ? 1 : 2;
                    else return true;
                }
                if (compose && !grabBody) {             // off the body: the picture follows the finger
                    if (listener != null) {
                        double degPerPx = Math.toDegrees(Math.atan(1 / pxPerUnit));
                        listener.onFrame(-(e.getX() - lastX) * degPerPx, (e.getY() - lastY) * degPerPx, false);
                    }
                } else if (compose) {
                    dragged = true;
                    if (listener != null) {
                        double[] at = FrameMath.unproject((e.getX() - cx) / pxPerUnit, (e.getY() - 28 * k - cy) / pxPerUnit,
                                azCenter, pitch);                    // the body rides above the finger, in sight
                        listener.onBodyAt(at[0], at[1], false);
                    }
                } else if (listener != null) {
                    if (axis == 1 && turns && !live) {
                        listener.onTurn(-(e.getX() - lastX) * Math.toDegrees(Math.atan(1 / pxPerUnit)));
                    } else if (axis == 1) {
                        listener.onScrubPx(e.getX() - lastX);
                    } else if (!live) {
                        double degPerPx = Math.toDegrees(Math.atan(1 / pxPerUnit));
                        listener.onTilt(pitch + (e.getY() - lastY) * degPerPx);   // drag down: look higher
                    }
                }
                lastX = e.getX();
                lastY = e.getY();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                if (compose && !grabBody && listener != null && axis != 0 && !pinching) {
                    listener.onFrame(0, 0, true);
                } else if (compose && listener != null && axis != 0 && !pinching) {
                    double[] at = FrameMath.unproject((e.getX() - cx) / pxPerUnit, (e.getY() - 28 * k - cy) / pxPerUnit,
                            azCenter, pitch);
                    listener.onBodyAt(at[0], at[1], true);
                }
                return true;
        }
        return true;
    }
}
