package dev.qawalah.sunlighn;

/**
 * What a camera sees: where the sun or moon lands in a frame pointed along your line.
 * Full-frame sensor (36 x 24 mm), rectilinear lens. Plain Java so it can be tested anywhere.
 */
final class FrameMath {
    private FrameMath() {}

    /** Focal lengths offered, in mm (full-frame equivalent). */
    static final int[] FOCALS = {14, 24, 35, 50, 85, 135, 200, 400};

    static final double FOCAL_MIN = 14, FOCAL_MAX = 600;

    /** What the subject is, so its outline can be drawn to scale, with a usual height in metres for each. */
    static final String[] KINDS = {"Person", "Tree", "House", "Building", "Tower", "Peak"};
    static final double[] KIND_HEIGHTS = {1.8, 10, 8, 30, 100, 300};
    /** Width of the outline as a share of its height. */
    static final double[] KIND_WIDTHS = {0.32, 0.62, 1.25, 0.55, 0.2, 2.6};

    /** The nearest common lens if the focal length is within 7% of it, else the focal length itself. */
    static double snapFocal(double f) {
        for (int std : FOCALS) if (Math.abs(f - std) / std < 0.07) return std;
        return Math.max(FOCAL_MIN, Math.min(FOCAL_MAX, f));
    }

    /** The next common lens above (dir > 0) or below the focal length. */
    static double stepFocal(double f, int dir) {
        if (dir > 0) {
            for (int std : FOCALS) if (std > f + 0.5) return std;
            return FOCALS[FOCALS.length - 1];
        }
        for (int i = FOCALS.length - 1; i >= 0; i--) if (FOCALS[i] < f - 0.5) return FOCALS[i];
        return FOCALS[0];
    }

    /** How high the top of something height metres tall stands above the horizon from metres away, in degrees. */
    static double topAngle(double height, double metres) {
        if (height <= 0 || metres <= 0) return 0;
        return Math.toDegrees(Math.atan2(height, metres));
    }

    // ---- the ground (3.2): you and the subject need not stand on the same level ----

    /** Your eye above your feet, metres. */
    static final double EYE = 1.6;

    /** How much higher the subject's foot is than your eye: the subject's ground less yours, less your eye height. */
    static double rise(double subjectGround, double youGround) {
        return subjectGround - youGround - EYE;
    }

    /** How high the subject's foot is from your eye, degrees: below the horizon (negative) when you stand higher. */
    /** The earth's radius, metres, and the share of the curve the air bends back (standard refraction). */
    static final double EARTH_R = 6371000, REFRACTION_K = 0.13;

    /**
     * The land's horizon this way (3.12): the highest angle, degrees, at which the ground stands from your eye, for
     * ground heights {@code heights} (metres above the sea) at {@code dists} metres away along the line, your ground
     * at {@code youGround}. The earth's curve lowers far ground by d² (1 − k) / 2R. NaN entries are skipped; with none
     * known it is -90 (nothing hides anything).
     */
    static double landHorizon(double youGround, double[] dists, double[] heights) {
        double best = -90;
        for (int i = 0; i < dists.length; i++) {
            if (Double.isNaN(heights[i]) || dists[i] <= 0) continue;
            // 3.12.2: a lone spike is a tower in the surface model, not land: each point counts at most as high as the
            // lower of its neighbours, so only rises a few points wide (hills) stand.
            double h = heights[i];
            if (i > 0 && !Double.isNaN(heights[i - 1])) h = Math.min(h, Math.max(heights[i - 1], i + 1 < heights.length
                    && !Double.isNaN(heights[i + 1]) ? heights[i + 1] : heights[i - 1]));
            else if (i + 1 < heights.length && !Double.isNaN(heights[i + 1])) h = Math.min(h, heights[i + 1]);
            double drop = dists[i] * dists[i] * (1 - REFRACTION_K) / (2 * EARTH_R);
            best = Math.max(best, Math.toDegrees(Math.atan2(h - drop - (youGround + EYE), dists[i])));
        }
        return best;
    }

    /**
     * The distances the land's horizon is read at: 40 steps from 1 km to 25 km, closer together near you. Not nearer:
     * the terrain model holds roofs in towns, and a roof 200 m away would pass for a hill (3.12.1).
     */
    static double[] horizonDistances() {
        double[] d = new double[40];
        for (int i = 0; i < d.length; i++) d[i] = 1000 * Math.pow(25000 / 1000.0, i / (double) (d.length - 1));
        return d;
    }

    static double baseAngle(double rise, double metres) {
        if (metres <= 0) return 0;
        return Math.toDegrees(Math.atan2(rise, metres));
    }

    /** How high the subject's top is from your eye, degrees, with its foot {@code rise} metres above your eye. */
    static double topAngle(double height, double metres, double rise) {
        if (metres <= 0) return 0;
        return Math.toDegrees(Math.atan2(rise + Math.max(0, height), metres));
    }

    /**
     * How high the sun or moon must be for where it should sit, with the subject's foot {@code rise} metres above
     * your eye: on the horizon (or on the subject's ground when that stands higher), behind the middle, or just on
     * top. Never below {@link #LOWEST}.
     */
    static double targetAlt(int place, double height, double metres, double rise) {
        double base = baseAngle(rise, metres), top = topAngle(height, metres, rise);
        double alt = place == 0 ? Math.max(LOWEST, base) : place == 1 ? (base + top) / 2 : top + BODY_RADIUS;
        return Math.max(LOWEST, alt);
    }

    /**
     * How far away a subject height metres tall must be for its top to stand topAngle degrees up, with its foot
     * {@code rise} metres above your eye. When you stand so high that the top would be below the horizon from any
     * distance, a quarter of its height is kept, so the answer stays a place to stand.
     */
    static double distanceFor(double height, double topAngle, double rise) {
        double up = Math.max(0.25 * height, height + rise);
        return up / Math.tan(Math.toRadians(Math.max(0.05, Math.min(89, topAngle))));
    }

    /** The sun's or moon's radius in the sky, degrees (both are about half a degree across). */
    static final double BODY_RADIUS = 0.27;
    /** Lower than this the sun is lost in the haze of the horizon: never aim below it. */
    static final double LOWEST = 0.5;

    /**
     * How high the sun or moon must be for where it should sit on a subject height metres tall, seen from metres
     * away: place 0 on the horizon, 1 behind the middle of the subject, 2 just on top (its lower edge on the top).
     */
    static double targetAlt(int place, double height, double metres) {
        return targetAlt(place, height, metres, 0);
    }

    /** The lens (snapped to a common one) that makes the subject a third of the picture's height. */
    static double lensForThird(double height, double metres, boolean portrait) {
        double fov = 3 * topAngle(height, metres);
        if (fov >= 170) return FOCAL_MIN;
        if (fov <= 0) return FOCAL_MAX;
        double f = sensorHeight(portrait) / (2 * Math.tan(Math.toRadians(fov / 2)));
        return snapFocal(Math.max(FOCAL_MIN, Math.min(FOCAL_MAX, f)));
    }

    static double sensorWidth(boolean portrait) { return portrait ? 24 : 36; }
    static double sensorHeight(boolean portrait) { return portrait ? 36 : 24; }

    /** Horizontal field of view in degrees. */
    static double fovH(double focalMm, boolean portrait) {
        return Math.toDegrees(2 * Math.atan(sensorWidth(portrait) / (2 * focalMm)));
    }

    /** Vertical field of view in degrees. */
    static double fovV(double focalMm, boolean portrait) {
        return Math.toDegrees(2 * Math.atan(sensorHeight(portrait) / (2 * focalMm)));
    }

    /** Smallest signed angle from b to a, in -180..180. */
    static double diff(double a, double b) {
        double d = (a - b) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    /**
     * Where a point at (azimuth, altitude) lands for a camera looking at azCenter, tilted up by pitch degrees.
     * Returns {x, y} in units of the focal length (x to the right, y down), or null when it is behind the camera.
     */
    /** {@link #project} into {@code out} (6.28, audit P2-1: no array a point a frame); false when behind the camera. */
    static boolean project(double az, double alt, double azCenter, double pitch, double[] out) {
        double da = Math.toRadians(diff(az, azCenter)), a = Math.toRadians(alt), p = Math.toRadians(pitch);
        double vx = Math.cos(a) * Math.sin(da), vy = Math.sin(a), vz = Math.cos(a) * Math.cos(da);
        double y2 = vy * Math.cos(p) - vz * Math.sin(p);
        double z2 = vy * Math.sin(p) + vz * Math.cos(p);
        if (z2 <= 0.02) return false;
        out[0] = vx / z2;
        out[1] = -y2 / z2;
        return true;
    }

    static double[] project(double az, double alt, double azCenter, double pitch) {
        double da = Math.toRadians(diff(az, azCenter)), a = Math.toRadians(alt), p = Math.toRadians(pitch);
        double vx = Math.cos(a) * Math.sin(da), vy = Math.sin(a), vz = Math.cos(a) * Math.cos(da);
        double y2 = vy * Math.cos(p) - vz * Math.sin(p);
        double z2 = vy * Math.sin(p) + vz * Math.cos(p);
        if (z2 <= 0.02) return null;
        return new double[]{vx / z2, -y2 / z2};
    }

    /**
     * How far to tilt up when the user has not chosen. Wide lenses: the horizon sits a third up from the bottom.
     * Long lenses see only a sliver of sky, so aim at the body that matters, if it is up.
     */
    static double autoPitch(double fovV, double bodyAlt) {
        if (fovV >= 25 || bodyAlt < 0) return fovV / 6;
        return bodyAlt;
    }

    /**
     * Where to aim when the user has not chosen: the horizon a third up from the bottom whenever the body still
     * fits in the picture that way; otherwise up at the body, kept in the upper part of the frame.
     */
    static double aimPitch(double fovV, double bodyAlt) {
        if (bodyAlt < 0 || bodyAlt <= fovV * 0.6) return fovV / 6;
        return bodyAlt - fovV * 0.25;
    }

    /**
     * The opposite of project: the {azimuth, altitude} a point of the picture looks at. x and y are in focal
     * lengths from the middle of the frame (x right, y down), for a camera aimed at azCenter and tilted up by pitch.
     */
    static double[] unproject(double x, double y, double azCenter, double pitch) {
        double p = Math.toRadians(pitch);
        double vx = x, y2 = -y, z2 = 1;
        double vy = y2 * Math.cos(p) + z2 * Math.sin(p);
        double vz = -y2 * Math.sin(p) + z2 * Math.cos(p);
        double n = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double alt = Math.toDegrees(Math.asin(vy / n));
        double az = azCenter + Math.toDegrees(Math.atan2(vx, vz));
        return new double[]{((az % 360) + 360) % 360, alt};
    }

    /** How far away something height metres tall must be for its top to stand topAngle degrees up. */
    static double distanceFor(double height, double topAngle) {
        return height / Math.tan(Math.toRadians(Math.max(0.05, Math.min(89, topAngle))));
    }

    /**
     * 6.50: a place in the sky seen from straight above, as a point {east, south} in a circle of 1: the horizon is its
     * edge, overhead its middle. Below the horizon it stays on the edge. {@code turn} is the map's bearing.
     */
    static double[] dome(double az, double alt, double turn) {
        return dome(az, alt, turn, 0);
    }

    /**
     * 6.51: the same half ball of sky on a map tilted by {@code tilt} degrees: the horizon lies on the ground as an
     * ellipse and what is higher stands up over it. Flat (0) it is the circle seen from above.
     */
    static double[] dome(double az, double alt, double turn, double tilt) {
        double up = Math.toRadians(Math.max(0, alt)), a = Math.toRadians(az - turn), t = Math.toRadians(tilt);
        return new double[]{Math.sin(a) * Math.cos(up), -Math.cos(a) * Math.cos(up) * Math.cos(t) - standUp(alt, tilt)};
    }

    /** 6.55 (owner: "the 3D arcs higher"): how much higher than a true half ball the tilted sky stands, at least. */
    static final double LIFT = 1.7;
    /** 6.57 (owner: "even higher, specially when minimised"): the most, when the map has the room. */
    static final double LIFT_MAX = 3.2;
    /** The lift in use: the map sets it from the room it has (MainActivity.dayRoom), LIFT to LIFT_MAX. */
    static volatile double lift = 2.2;

    /** How far above its ground (in the circle's radius) a place in the sky stands on a map tilted by tilt degrees. */
    static double standUp(double alt, double tilt) {
        return lift * Math.sin(Math.toRadians(Math.max(0, alt))) * Math.sin(Math.toRadians(tilt));
    }

    /** The lift that puts the sky's top {@code above} radii over the pin, kept to LIFT..LIFT_MAX. */
    static double liftFor(double above, double tilt) {
        double t = Math.toRadians(tilt), s = Math.sin(t), c = Math.cos(t);
        if (s < 1e-3) return LIFT;
        double l = Math.sqrt(Math.max(0, above * above - c * c)) / s;
        return Math.max(LIFT, Math.min(LIFT_MAX, l));
    }

    /** The tilted sky's top above the pin, in radii (1 flat, a true half ball's 1 too; higher with LIFT). */
    static double domeTop(double tilt) { return domeTop(tilt, lift); }

    static double domeTop(double tilt, double l) {
        double t = Math.toRadians(tilt);
        return Math.max(1, Math.hypot(Math.cos(t), l * Math.sin(t)));
    }

    /**
     * Where on a day's path (samples of azimuth and height, evenly spaced) a finger at {x, y} of that circle is: the
     * nearest place, as a fraction 0..1 of the day. Of two equally near, the one closer to {@code near} (the fraction
     * before), and one above the horizon before one below it.
     */
    static double onDome(double[] az, double[] alt, double turn, double tilt, double x, double y, double near) {
        double best = near, bestScore = Double.MAX_VALUE;
        int n = az.length - 1;
        double[] p = dome(az[0], alt[0], turn, tilt);
        for (int i = 0; i < n; i++) {
            double[] q = dome(az[i + 1], alt[i + 1], turn, tilt);
            double dx = q[0] - p[0], dy = q[1] - p[1], len = dx * dx + dy * dy;
            double f = len < 1e-12 ? 0 : Math.max(0, Math.min(1, ((x - p[0]) * dx + (y - p[1]) * dy) / len));
            double at = (i + f) / n;
            double score = Math.hypot(x - p[0] - dx * f, y - p[1] - dy * f) + 0.3 * Math.abs(at - near)
                    + (alt[i] + (alt[i + 1] - alt[i]) * f < 0 ? 0.1 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = at;
            }
            p = q;
        }
        return best;
    }

    /** AR (3.5): what to add to the compass: the true bearing to a landmark less what the compass read, -180..180. */
    static double headingOffset(double trueBearing, double measured) {
        return diff(trueBearing, measured);
    }
}
