package com.toprakeker.unstableweapons.common.wither;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure geometry for one salvo, as offsets from the target point (y is up).
 *
 * Every skull leaves one apex {@code height} above the target and flies in a
 * straight line at constant speed along its own direction. The directions cover
 * a spherical cap pointing down (polar angle 0 = straight down, up to
 * {@code maxPolarDeg}), so at any moment the salvo is a growing bowl: the lower
 * part of a sphere centred on the apex. The straight-down skulls reach the
 * ground first, the rim skulls travel furthest and land last.
 */
public final class DomePath {

    /** Unit flight direction of one skull; y < 0. */
    public record Lane(double x, double y, double z) {
    }

    private DomePath() {
    }

    /**
     * About {@code count} directions spread evenly over the downward cap: one
     * straight down plus rings of equal polar spacing, each ring holding
     * directions in proportion to its circumference, neighbouring rings staggered.
     */
    public static List<Lane> lanes(int count, double maxPolarDeg) {
        int target = Math.max(1, count);
        double maxPolar = Math.toRadians(clampAngle(maxPolarDeg));
        // ring count so spacing along a meridian ~ spacing within a ring
        double capArea = 2 * Math.PI * (1 - Math.cos(maxPolar));
        int rings = Math.max(1, (int) Math.round(maxPolar / Math.sqrt(capArea / target)));
        double total = 0;
        for (int k = 1; k <= rings; k++) total += Math.sin(maxPolar * k / rings);

        List<Lane> lanes = new ArrayList<>(target);
        lanes.add(new Lane(0, -1, 0));
        int remaining = target - 1;
        for (int k = 1; k <= rings && remaining > 0; k++) {
            double theta = maxPolar * k / rings;
            int n = k == rings
                    ? remaining
                    : Math.min(remaining, Math.max(3, (int) Math.round((target - 1) * Math.sin(theta) / total)));
            double s = Math.sin(theta), c = Math.cos(theta);
            double phase = (k % 2) * Math.PI / n;
            for (int i = 0; i < n; i++) {
                double a = phase + 2 * Math.PI * i / n;
                lanes.add(new Lane(s * Math.cos(a), -c, s * Math.sin(a)));
            }
            remaining -= n;
        }
        return lanes;
    }

    /** Offset from the target after {@code ticks} of flight at {@code speed} blocks/tick. */
    public static double[] at(Lane lane, double height, double speed, double ticks) {
        double d = speed * Math.max(0, ticks);
        return new double[] {lane.x() * d, height + lane.y() * d, lane.z() * d};
    }

    /** Ticks until this lane reaches the ground plane. */
    public static double landTicks(Lane lane, double height, double speed) {
        return height / (-lane.y()) / speed;
    }

    /** Speed that makes the rim (the longest path) land after {@code flightTicks}. */
    public static double speedFor(double height, double maxPolarDeg, int flightTicks) {
        double rimPath = height / Math.cos(Math.toRadians(clampAngle(maxPolarDeg)));
        return rimPath / Math.max(1, flightTicks);
    }

    public static double clampAngle(double deg) {
        return Math.max(5, Math.min(80, deg));
    }

    /** Ticks between salvos so the next one leaves just before the previous finishes landing. */
    public static int salvoInterval(int flightTicks, int leadTicks) {
        return Math.max(1, flightTicks - Math.max(0, leadTicks));
    }
}
