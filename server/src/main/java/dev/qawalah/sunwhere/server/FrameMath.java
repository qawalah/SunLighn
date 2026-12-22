package dev.qawalah.sunwhere.server;

/** The one method {@link Astro} (a copy of the app's) needs of the app's FrameMath. */
final class FrameMath {
    private FrameMath() {}

    /** a less b, in degrees, -180 to 180. */
    static double diff(double a, double b) {
        double d = (a - b) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
