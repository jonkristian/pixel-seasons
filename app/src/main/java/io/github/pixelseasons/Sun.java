package io.github.pixelseasons;

import java.time.Instant;

/**
 * The sun's height above the horizon, in degrees, for a place and an instant (the usual low-precision almanac
 * formulas, good to well under a degree). The scene's light follows this rather than the clock, so a December
 * afternoon in Trondheim is dark at three and a June night never quite gets there.
 */
final class Sun {
    private Sun() {}

    static double elevation(Instant t, double lat, double lon) {
        double n = t.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545.0;
        double meanLon = 280.460 + 0.9856474 * n;
        double g = Math.toRadians(357.528 + 0.9856003 * n);
        double lambda = Math.toRadians(meanLon + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g));
        double eps = Math.toRadians(23.439 - 0.0000004 * n);
        double dec = Math.asin(Math.sin(eps) * Math.sin(lambda));
        double ra = Math.atan2(Math.cos(eps) * Math.sin(lambda), Math.cos(lambda));
        double gmst = 280.46061837 + 360.98564736629 * n;
        double hourAngle = Math.toRadians(gmst + lon) - ra;
        double la = Math.toRadians(lat);
        return Math.toDegrees(Math.asin(Math.sin(la) * Math.sin(dec)
                + Math.cos(la) * Math.cos(dec) * Math.cos(hourAngle)));
    }

    /** 0 in full night (sun 12 degrees down or more), 1 in daylight (6 degrees up), smooth between. */
    static float daylight(double elevation) {
        double t = (elevation + 12) / 18.0;
        return (float) Math.max(0, Math.min(1, t));
    }
}
