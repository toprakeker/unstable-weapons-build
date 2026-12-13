package com.toprakeker.unstableweapons.common.weapon;

import java.util.random.RandomGenerator;

/**
 * Railgun arrow directions. {@code accuracy} shifts the centre of the whole barrage once per shot (0 = on the
 * crosshair), {@code precision} scatters each arrow around that centre (0 = all identical). Both are gaussian
 * per axis, in units of {@link #ACCURACY_SIGMA} / {@link #PRECISION_SIGMA} of the unit look vector.
 */
public final class RailgunAim {

    /** Per-axis scatter of one arrow per unit of precision (TOS value: ~0.3 blocks at 40 blocks). */
    public static final double PRECISION_SIGMA = 0.0075;
    /** Per-axis shift of the barrage centre per unit of accuracy (~0.4 blocks at 40 blocks). */
    public static final double ACCURACY_SIGMA = 0.01;

    private RailgunAim() {
    }

    /** @return {@code amount} unit vectors {x, y, z} */
    public static double[][] directions(double lx, double ly, double lz, int amount, double accuracy, double precision,
                                        RandomGenerator rng) {
        double[] look = normalise(lx, ly, lz);
        double[] centre = look;
        if (accuracy > 0) {
            double s = ACCURACY_SIGMA * accuracy;
            centre = normalise(look[0] + rng.nextGaussian() * s, look[1] + rng.nextGaussian() * s, look[2] + rng.nextGaussian() * s);
        }
        double s = PRECISION_SIGMA * precision;
        double[][] out = new double[amount][];
        for (int i = 0; i < amount; i++) {
            out[i] = s > 0 ? normalise(centre[0] + rng.nextGaussian() * s, centre[1] + rng.nextGaussian() * s,
                    centre[2] + rng.nextGaussian() * s) : centre.clone();
        }
        return out;
    }

    static double[] normalise(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-12) return new double[] {0, -1, 0};
        return new double[] {x / l, y / l, z / l};
    }
}
