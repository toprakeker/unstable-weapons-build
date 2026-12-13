package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** Pure maths of the nuke: how many TNT per ring, how fast, and the random angles. */
public final class NukePattern {

    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 32;
    public static final int DEFAULT_SIZE = 10;

    private NukePattern() {
    }

    /** TNT in ring {@code k} (1-based). */
    public static int ringCount(int k) {
        return switch (k) {
            case 1 -> 84;
            case 2 -> 50;
            case 3, 4, 5, 6 -> 70;
            case 7 -> 90;
            default -> 100;
        };
    }

    /** Horizontal speed (blocks/tick) of the TNT in ring {@code k}. */
    public static double ringSpeed(int k) {
        if (k <= 10) return 0.035 + 0.175 * k;
        if (k == 11) return 1.89;
        return 1.89 + 0.175 * (k - 11);
    }

    /** Centre TNT plus every ring up to {@code size}. */
    public static int total(int size) {
        int n = 1;
        for (int k = 1; k <= size; k++) n += ringCount(k);
        return n;
    }

    /**
     * Horizontal velocities {vx, vz}: the centre (0, 0) first, then each ring with independent uniform angles.
     */
    public static List<double[]> velocities(int size, RandomGenerator rng) {
        List<double[]> out = new ArrayList<>(total(size));
        out.add(new double[] {0, 0});
        for (int k = 1; k <= size; k++) {
            double speed = ringSpeed(k);
            for (int i = 0, n = ringCount(k); i < n; i++) {
                double angle = rng.nextDouble() * (2 * Math.PI);
                out.add(new double[] {speed * Math.cos(angle), speed * Math.sin(angle)});
            }
        }
        return out;
    }
}
