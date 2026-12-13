package com.toprakeker.unstableweapons.common.weapon;

import static org.junit.jupiter.api.Assertions.*;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class RailgunAimTest {

    @Test
    void zeroAccuracyZeroPrecisionAllOnTheLook() {
        double[][] d = RailgunAim.directions(0, 0, 2, 45, 0, 0, new SplittableRandom(1));
        assertEquals(45, d.length);
        for (double[] v : d) assertArrayEquals(new double[] {0, 0, 1}, v, 1e-12);
    }

    @Test
    void precisionScattersAroundCentre() {
        double[][] d = RailgunAim.directions(0, 0, 1, 2000, 0, 4, new SplittableRandom(7));
        double sx = 0, sxx = 0;
        for (double[] v : d) {
            assertEquals(1.0, Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-9);
            sx += v[0];
            sxx += v[0] * v[0];
        }
        double mean = sx / d.length, sd = Math.sqrt(sxx / d.length - mean * mean);
        assertEquals(0, mean, 0.003);
        assertEquals(RailgunAim.PRECISION_SIGMA * 4, sd, 0.004);
    }

    @Test
    void accuracyShiftsTheWholeBarrage() {
        // with precision 0 every arrow shares the shifted centre
        double[][] d = RailgunAim.directions(1, 0, 0, 10, 5, 0, new SplittableRandom(3));
        for (double[] v : d) assertArrayEquals(d[0], v, 1e-12);
        assertTrue(Math.abs(d[0][1]) + Math.abs(d[0][2]) > 1e-4, "centre moved off the look");
        // same seed, same result (deterministic for tests)
        assertArrayEquals(d[0], RailgunAim.directions(1, 0, 0, 1, 5, 0, new SplittableRandom(3))[0], 0);
    }
}
