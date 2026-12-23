package dev.qawalah.sunlighn;

import java.util.Random;

/**
 * The poster art of a shared shot (6.41, owner: "the sharable cards were also shit"): the sky at that hour, the subject by
 * its kind, the sun or the moon where it will stand against it, a far and a near skyline, and dark ground for the words.
 * Plain Java with no drawing library: an {@link Ink} lays the shapes down, one on the phone, one on the server
 * ({@code server/.../Poster.java} is a copy: change both).
 */
final class Poster {
    private Poster() {}

    /** What the art is drawn with. Colours are ARGB. */
    interface Ink {
        /** The box filled from its top to its foot with these colours at these places (0..1). */
        void sky(float x, float y, float w, float h, int[] colours, float[] at);
        void rect(float x, float y, float w, float h, int colour);
        void circle(float cx, float cy, float r, int colour);
        /** Light round a point, gone at r. */
        void glow(float cx, float cy, float r, int colour);
        /** A filled outline: x, y, x, y… */
        void shape(float[] xy, int colour);
        /** Shapes until {@link #unclip} stay in this box. */
        void clip(float x, float y, float w, float h);
        void unclip();
    }

    /** One shot's facts. */
    static final class Scene {
        boolean moon, behindYou;
        double alt = 3;                 // the body's height
        double subjectAngle = 4;        // the subject's top, seen from where you stand
        double off;                     // degrees the body stands right of the subject
        int kind = 4;                   // FrameMath.KINDS
        String seed = "";
        String name = "";               // the subject's name: a bridge, a mosque… has its own outline
        double lit = 1;                 // the moon: how much of it is lit, and whether it is growing
        boolean waxing = true;
        /** The subject's own outline when its city was drawn: x, y of 0..100, y down, and its width for its height. */
        float[][] own;
        float ownWide = 0.4f;
    }

    /** Sky from top to horizon, then the haze (the far skyline), the near skyline, the ground, the body, its light. */
    static final class Look {
        final int[] sky;
        final float[] at;
        final int far, near, ground, body, light;
        Look(int[] sky, float[] at, int far, int near, int ground, int body, int light) {
            this.sky = sky; this.at = at; this.far = far; this.near = near; this.ground = ground; this.body = body; this.light = light;
        }
    }

    static Look look(boolean moon, double alt) {
        if (moon) return new Look(new int[]{0xFF0B1030, 0xFF232A5E, 0xFF5B4E94, 0xFFB08BB0}, new float[]{0, .45f, .8f, 1},
                0xFF4A427C, 0xFF1A1A3C, 0xFF0D0E24, 0xFFF6F1E3, 0xFFC9BEF2);
        if (alt < -1) return new Look(new int[]{0xFF141C44, 0xFF39407A, 0xFF9A5F86, 0xFFF0966A}, new float[]{0, .45f, .8f, 1},
                0xFF6B4673, 0xFF25183A, 0xFF140E26, 0xFFFFC27A, 0xFFFF9A5C);
        if (alt <= 10) return new Look(new int[]{0xFF27336B, 0xFF8C4F7C, 0xFFE8714E, 0xFFFFC069}, new float[]{0, .38f, .74f, 1},
                0xFFB9544F, 0xFF3B1D3A, 0xFF1E1026, 0xFFFFF0C2, 0xFFFFD27A);
        return new Look(new int[]{0xFF1E5C98, 0xFF62A6CF, 0xFFBFDDE0, 0xFFF8E7C0}, new float[]{0, .48f, .85f, 1},
                0xFF7FA6B4, 0xFF1F4A66, 0xFF102A40, 0xFFFFFBEB, 0xFFFFF1BF);
    }

    /** How wide each kind stands for its height, on a poster (rounder than life for the slim ones). */
    private static final float[] WIDE = {0.40f, 0.72f, 1.15f, 0.46f, 0.27f, 2.3f};

    /**
     * Draws the art over the whole w x h: the horizon at {@code horizon}, the subject's middle at {@code sx}, standing
     * {@code tall} high; the ground under it is left plain for the words.
     */
    static void draw(Ink ink, Scene s, float w, float h, float horizon, float sx, float tall) {
        Look k = look(s.moon, s.alt);
        boolean dark = s.moon || s.alt < -1;
        ink.sky(0, 0, w, horizon, k.sky, k.at);
        Random rnd = new Random(s.seed.hashCode() * 31L + 7);
        if (dark) for (int i = 0; i < 70; i++) {
            float x = rnd.nextFloat() * w, y = rnd.nextFloat() * horizon * 0.6f;
            ink.circle(x, y, w * (0.0009f + rnd.nextFloat() * 0.0013f), 0x88FFFFFF);
        }
        // the body: its height against the subject's as you will see it; its size is the poster's, not the lens's
        float r = Math.min(w, h * 0.8f) * 0.155f;
        double per = tall / Math.max(0.3, s.subjectAngle);
        float by = s.alt > s.subjectAngle ? (float) (horizon - tall - Math.max(r * 0.96, (s.alt - s.subjectAngle) * per))
                : (float) (horizon - s.alt * per);
        by = Math.max(by, r * 1.5f);
        by = Math.min(by, horizon + r * 0.35f);
        float bx = sx + (float) Math.max(-w * 0.26, Math.min(w * 0.26, s.off * per));
        if (Math.abs(s.off) < 0.35) bx = sx;
        if (s.behindYou) bx = -r * 0.3f;                       // its light comes in from the side
        ink.clip(0, 0, w, horizon);
        ink.glow(bx, by, r * 4.2f, (k.light & 0xFFFFFF) | 0x70000000);
        ink.circle(bx, by, r * 1.62f, (k.light & 0xFFFFFF) | 0x26000000);
        ink.circle(bx, by, r * 1.28f, (k.light & 0xFFFFFF) | 0x33000000);
        if (!s.behindYou) {
            ink.circle(bx, by, r, k.body);
            if (s.moon) {
                seas(ink, bx, by, r);
                if (s.lit < 0.97) phase(ink, bx, by, r * 1.01f, s.lit, s.waxing, mix(k.sky[1], k.sky[2], 0.35f));
            }
        }
        ink.unclip();
        float side = WIDE[Math.max(0, Math.min(WIDE.length - 1, s.kind))] * tall;
        int known = s.own == null ? known(s.name) : -1;
        if (known >= 0) {
            side = KNOWN_WIDE[known] * tall;
            if (side > w * 0.62f) { tall *= w * 0.62f / side; side = w * 0.62f; }   // a wide one keeps its shape
        }
        if (s.own != null) side = s.ownWide * tall;
        boolean wild = known < 0 && s.own == null && (s.kind == 1 || s.kind == 5);             // a tree or a peak stands in hills, not in a city
        if (wild) {
            hills(ink, rnd, w, horizon, tall * 0.34f, k.far);
            if (s.kind == 5) subject(ink, s, k, known, sx, horizon, side, tall);
            hills(ink, rnd, w, horizon, tall * 0.17f, k.near);
            if (s.kind != 5) subject(ink, s, k, known, sx, horizon, side, tall);
        } else {
            row(ink, rnd, w, horizon, tall * 0.44f, k.far, 0, sx, side * 0.5f, false);
            row(ink, rnd, w, horizon, tall * 0.25f, k.near, dark ? 0xCCFFD58A : 0, sx, side * 0.62f, true);
            subject(ink, s, k, known, sx, horizon, side, tall);
        }
        ink.rect(0, horizon - 1, w, h - horizon + 1, k.ground);
        // the body's light on the ground, broken as on wet stone or water
        if (!s.behindYou) for (int i = 0; i < 6; i++) {
            float y = horizon + h * (0.010f + i * 0.0105f), half = r * (1.25f - i * 0.17f) * (0.75f + rnd.nextFloat() * 0.4f);
            float x = bx + (rnd.nextFloat() - 0.5f) * r * 0.5f;
            ink.rect(x - half, y, half * 2, h * 0.0032f, (k.light & 0xFFFFFF) | (0x96 - i * 0x16) << 24);
        }
    }

    /** The moon's dark side, laid over it in the sky's colour. */
    private static void phase(Ink ink, float x, float y, float r, double lit, boolean waxing, int sky) {
        int n = 40;
        float[] xy = new float[(n + 1) * 4];
        double inner = 1 - 2 * lit;                                  // where the line between light and dark crosses the middle
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * i / n, half = Math.sin(a), up = -Math.cos(a);
            int j = i * 2, o = (n + 1) * 4 - 2 - i * 2;
            float dark = waxing ? -1 : 1;
            xy[j] = (float) (x + dark * half * r);
            xy[j + 1] = (float) (y + up * r);
            xy[o] = (float) (x + dark * -inner * half * r);
            xy[o + 1] = (float) (y + up * r);
        }
        ink.shape(xy, (sky & 0xFFFFFF) | 0xE6000000);
    }

    private static void seas(Ink ink, float x, float y, float r) {
        float[][] m = {{-.32f, -.28f, .25f}, {.2f, -.42f, .15f}, {.36f, .06f, .21f}, {-.14f, .3f, .17f}, {.12f, .56f, .1f}};
        for (float[] c : m) ink.circle(x + c[0] * r, y + c[1] * r, c[2] * r, 0x24887AA8);
    }

    /** A row of roofs along the horizon, low round the subject so it stands free. */
    private static void row(Ink ink, Random rnd, float w, float horizon, float tall, int colour, int lights, float sx, float clear, boolean near) {
        float x = -w * 0.02f;
        while (x < w * 1.02f) {
            float bw = w * (near ? 0.045f + rnd.nextFloat() * 0.055f : 0.035f + rnd.nextFloat() * 0.06f);
            float mid = x + bw / 2, d = Math.abs(mid - sx);
            float free = Math.min(1, Math.max(0.28f, (d - clear) / (w * 0.22f)));
            float bh = tall * (0.45f + rnd.nextFloat() * 0.55f) * free;
            float top = horizon - bh;
            int roof = rnd.nextInt(7);
            ink.rect(x, top, bw + 1, bh + 1, colour);
            if (roof == 0) ink.shape(new float[]{x, top + 1, mid, top - bw * 0.42f, x + bw, top + 1}, colour);
            else if (roof == 1) ink.rect(x + bw * 0.25f, top - bw * 0.22f, bw * 0.5f, bw * 0.24f, colour);
            else if (roof == 2) ink.rect(mid - w * 0.0014f, top - bw * 0.6f, w * 0.0028f, bw * 0.62f, colour);
            else if (roof == 3) ink.circle(mid, top + 1, bw * 0.3f, colour);
            if (lights != 0) for (float yy = top + w * 0.012f; yy < horizon - w * 0.012f; yy += w * 0.016f)
                for (float xx = x + w * 0.009f; xx < x + bw - w * 0.01f; xx += w * 0.0135f)
                    if (rnd.nextInt(4) == 0) ink.rect(xx, yy, w * 0.0046f, w * 0.0068f, lights);
            x += bw + (rnd.nextInt(4) == 0 ? w * 0.008f : 0);
        }
    }

    private static void hills(Ink ink, Random rnd, float w, float horizon, float tall, int colour) {
        double a = rnd.nextDouble() * 6, b = rnd.nextDouble() * 6;
        int n = 60;
        float[] xy = new float[(n + 3) * 2];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            xy[i * 2] = (float) (t * w);
            xy[i * 2 + 1] = horizon - tall * (float) (0.55 + 0.28 * Math.sin(t * 5.2 + a) + 0.17 * Math.sin(t * 11 + b));
        }
        xy[n * 2 + 2] = w; xy[n * 2 + 3] = horizon + 1;
        xy[n * 2 + 4] = 0; xy[n * 2 + 5] = horizon + 1;
        ink.shape(xy, colour);
    }

    /** The outlines by kind, x and y of 0..100 with y up; the first list is the body, the rest stand on it. */
    private static final float[][][] KINDS = {
            {   // a person, seen from behind
                    {34, 0, 47, 0, 49, 44, 51, 44, 53, 0, 66, 0, 68, 50, 76, 50, 79, 74, 70, 83, 56, 85, 44, 85, 30, 83, 21, 74, 24, 50, 32, 50}},
            {{46, 0, 54, 0, 53, 45, 47, 45}},
            {{7, 0, 93, 0, 93, 55, 7, 55}, {0, 53, 50, 100, 100, 53}, {72, 60, 82, 60, 82, 94, 72, 94}},
            {{0, 0, 100, 0, 100, 50, 0, 50}, {12, 49, 88, 49, 88, 78, 12, 78}, {28, 77, 72, 77, 72, 91, 28, 91}, {47, 90, 53, 90, 51, 100, 49, 100}},
            {{36, 0, 64, 0, 58, 66, 42, 66}, {20, 62, 80, 62, 92, 68, 86, 73, 66, 76, 34, 76, 14, 73, 8, 68}, {43, 75, 57, 75, 54, 84, 46, 84}, {47.5f, 83, 52.5f, 83, 51, 100, 49, 100}},
            {{0, 0, 14, 22, 24, 34, 34, 60, 42, 70, 50, 100, 57, 84, 66, 66, 74, 58, 86, 26, 100, 0}}
    };

    // ---- outlines known by the subject's own name ----

    private static final String[] KNOWN_NAMES = {
            "eiffel", "big ben|elizabeth tower|clock tower|clocktower", "bridge|pont |ponte |puente|brücke", "mosque|masjid|minaret|jami|camii",
            "church|cathedral|basilica|chapel|abbey|notre-dame|notre dame|sagrada|duomo|st paul|saint paul|sacr", "lighthouse|faro |phare", "pyramid|giza|giseh",
            "arc de|triumphal arch|gateway arch|puerta de|brandenburg", "castle|fort |fortress|citadel|alcazar|alcázar|qasr|palace fort", "windmill|water mill"};
    /** Tower-like, then wide: the width for the height. */
    private static final float[] KNOWN_WIDE = {0.46f, 0.25f, 2.5f, 1.25f, 0.95f, 0.36f, 1.65f, 0.95f, 1.45f, 0.95f};
    private static final float[][][] KNOWN = {
            {{0, 0, 17, 0, 31, 24, 69, 24, 83, 0, 100, 0, 72, 31, 28, 31}, {29, 30, 40, 30, 46, 58, 54, 58, 60, 30, 71, 30, 58, 63, 42, 63},
                    {43, 62, 57, 62, 52.5f, 93, 47.5f, 93}, {26, 29, 74, 29, 74, 33, 26, 33}, {38, 59, 62, 59, 62, 63, 38, 63}, {45, 91, 55, 91, 55, 94, 45, 94}, {49, 93, 51, 93, 50.4f, 100, 49.6f, 100}},
            {{24, 0, 76, 0, 74, 64, 26, 64}, {14, 63, 86, 63, 86, 67, 14, 67}, {23, 66, 77, 66, 77, 81, 23, 81}, {14, 80, 86, 80, 86, 82.5f, 14, 82.5f}, {26, 82, 74, 82, 58, 91, 50, 100, 42, 91}},
            {{0, 21, 100, 21, 100, 28, 0, 28}, {25, 0, 35, 0, 34, 84, 26, 84}, {65, 0, 75, 0, 74, 84, 66, 84}, {24.5f, 83, 35.5f, 83, 30, 100}, {64.5f, 83, 75.5f, 83, 70, 100},
                    {34, 66, 66, 66, 66, 71, 34, 71}, {26, 80, 26, 75, 12, 43, 0, 30, 0, 27, 13, 39}, {74, 80, 74, 75, 88, 43, 100, 30, 100, 27, 87, 39}},
            {{14, 0, 86, 0, 86, 34, 14, 34}, {29, 33, 71, 33, 71, 44, 29, 44}, {71.6f, 41.3f, 73.1f, 44.4f, 73.8f, 47.7f, 74f, 51.1f, 73.4f, 54.4f, 72.2f, 57.6f, 70.3f, 60.6f, 67.9f, 63.3f, 65f, 65.6f, 61.6f, 67.5f, 57.9f, 68.9f, 50, 79, 42.1f, 68.9f, 38.4f, 67.5f, 35, 65.6f, 32.1f, 63.3f, 29.7f, 60.6f, 27.8f, 57.6f, 26.6f, 54.4f, 26, 51.1f, 26.2f, 47.7f, 26.9f, 44.4f, 28.4f, 41.3f},
                    {3, 0, 10, 0, 9.5f, 78, 3.5f, 78}, {1.5f, 60, 11.5f, 60, 11.5f, 63, 1.5f, 63}, {3.5f, 77, 9.5f, 77, 6.5f, 100}, {90, 0, 97, 0, 96.5f, 78, 90.5f, 78}, {88.5f, 60, 98.5f, 60, 98.5f, 63, 88.5f, 63}, {90.5f, 77, 96.5f, 77, 93.5f, 100}},
            {{30, 0, 96, 0, 96, 34, 30, 34}, {28, 33, 38, 50, 89, 50, 98, 33}, {6, 0, 34, 0, 34, 62, 6, 62}, {3, 61, 37, 61, 20, 94}, {19, 90, 21, 90, 21, 100, 19, 100}, {16.5f, 95, 23.5f, 95, 23.5f, 97, 16.5f, 97}},
            {{22, 0, 78, 0, 66, 72, 34, 72}, {24, 71, 76, 71, 76, 75, 24, 75}, {35, 74, 65, 74, 65, 88, 35, 88}, {30, 87, 70, 87, 50, 100}},
            {{0, 0, 100, 0, 50, 100}},
            {{0, 0, 30, 0, 30, 44, 30.4f, 48.1f, 31.5f, 52, 33.4f, 55.7f, 35.9f, 58.8f, 38.9f, 61.5f, 42.3f, 63.4f, 46.1f, 64.6f, 50, 65, 53.9f, 64.6f, 57.7f, 63.4f, 61.1f, 61.5f, 64.1f, 58.8f, 66.6f, 55.7f, 68.5f, 52, 69.6f, 48.1f, 70, 44, 70, 0, 100, 0, 100, 78, 0, 78}, {-3, 77, 103, 77, 103, 83, -3, 83}, {4, 82, 96, 82, 96, 100, 4, 100}},
            {{8, 0, 92, 0, 92, 44, 8, 44}, {0, 0, 20, 0, 20, 66, 0, 66}, {80, 0, 100, 0, 100, 66, 80, 66}, {38, 0, 62, 0, 62, 86, 38, 86},
                    {0, 65, 5, 65, 5, 72, 0, 72}, {7.5f, 65, 12.5f, 65, 12.5f, 72, 7.5f, 72}, {15, 65, 20, 65, 20, 72, 15, 72}, {80, 65, 85, 65, 85, 72, 80, 72}, {87.5f, 65, 92.5f, 65, 92.5f, 72, 87.5f, 72}, {95, 65, 100, 65, 100, 72, 95, 72},
                    {38, 85, 43.5f, 85, 43.5f, 93, 38, 93}, {47.2f, 85, 52.8f, 85, 52.8f, 93, 47.2f, 93}, {56.5f, 85, 62, 85, 62, 93, 56.5f, 93}, {49.5f, 92, 50.5f, 92, 50.5f, 100, 49.5f, 100},
                    {25, 43, 29, 43, 29, 49, 25, 49}, {32, 43, 36, 43, 36, 49, 32, 49}, {64, 43, 68, 43, 68, 49, 64, 49}, {71, 43, 75, 43, 75, 49, 71, 49}},
            {{34, 0, 66, 0, 60, 56, 40, 56}, {38, 55, 62, 55, 50, 70}, {47, 56, 53, 62, 98, 100, 100, 97}, {53, 56, 47, 62, 2, 100, 0, 97}, {47, 63, 53, 57, 92, 14, 89, 11}, {53, 63, 47, 57, 8, 14, 11, 11}}
    };

    /** The outline this name has, or -1. */
    static int known(String name) {
        if (name == null || name.isEmpty()) return -1;
        String n = " " + name.toLowerCase(java.util.Locale.ROOT) + " ";
        for (int i = 0; i < KNOWN_NAMES.length; i++) for (String w : KNOWN_NAMES[i].split("\\|")) if (n.contains(w)) return i;
        return -1;
    }

    private static void subject(Ink ink, Scene s, Look k, int known, float sx, float horizon, float wide, float tall) {
        int fill = s.behindYou ? mix(k.near, s.moon ? 0xFFDAD3F5 : 0xFFFFC98A, 0.62f) : mix(k.ground, k.near, 0.25f);
        float left = sx - wide / 2;
        if (s.own != null) {
            for (float[] part : s.own) {
                float[] xy = new float[part.length];
                for (int i = 0; i < part.length; i += 2) {
                    xy[i] = left + part[i] / 100f * wide;
                    xy[i + 1] = horizon - tall + part[i + 1] / 100f * tall;
                }
                ink.shape(xy, fill);
            }
            return;
        }
        int kind = Math.max(0, Math.min(KINDS.length - 1, s.kind));
        for (float[] part : known >= 0 ? KNOWN[known] : KINDS[kind]) {
            float[] xy = new float[part.length];
            for (int i = 0; i < part.length; i += 2) {
                xy[i] = left + part[i] / 100f * wide;
                xy[i + 1] = horizon - part[i + 1] / 100f * tall + (part[i + 1] == 0 ? 1 : 0);
            }
            ink.shape(xy, fill);
        }
        if (known == 1) ink.circle(sx, horizon - tall * 0.735f, wide * 0.17f, mix(fill, k.light, s.behindYou ? 0.2f : 0.8f));   // the clock
        if (known >= 0) return;
        if (kind == 0) ink.circle(sx, horizon - tall * 0.93f, tall * 0.07f, fill);
        else if (kind == 1) {
            float[][] crown = {{0, .68f, .30f}, {-.21f, .56f, .20f}, {.21f, .57f, .20f}, {-.13f, .80f, .19f}, {.14f, .79f, .19f}, {0, .47f, .17f}};
            for (float[] c : crown) ink.circle(sx + c[0] * tall, horizon - c[1] * tall, c[2] * tall, fill);
        } else if (kind == 5) {                                    // snow, and the side away from the light
            float x = left, t = tall;
            ink.shape(new float[]{x + wide * .5f, horizon - t, x + wide * .57f, horizon - t * .84f, x + wide * .535f, horizon - t * .80f,
                    x + wide * .51f, horizon - t * .85f, x + wide * .475f, horizon - t * .78f, x + wide * .445f, horizon - t * .78f}, mix(fill, k.light, 0.75f));
        }
    }

    static int mix(int a, int b, float t) {
        int r = 0xFF000000;
        for (int i = 0; i < 24; i += 8) {
            int x = a >> i & 0xFF, y = b >> i & 0xFF;
            r |= Math.round(x + (y - x) * t) << i;
        }
        return r;
    }
}
