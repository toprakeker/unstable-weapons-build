package com.toprakeker.unstableweapons.common.pattern;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class NukePatternTest {

    @Test
    void ringCounts() {
        int[] expected = {84, 50, 70, 70, 70, 70, 90, 100, 100, 100, 100, 100};
        for (int k = 1; k <= expected.length; k++) assertEquals(expected[k - 1], NukePattern.ringCount(k), "ring " + k);
        assertEquals(100, NukePattern.ringCount(32));
    }

    @Test
    void ringSpeeds() {
        assertEquals(0.21, NukePattern.ringSpeed(1), 1e-12);
        assertEquals(1.785, NukePattern.ringSpeed(10), 1e-12);
        assertEquals(1.89, NukePattern.ringSpeed(11), 1e-12);
        assertEquals(2.065, NukePattern.ringSpeed(12), 1e-12);
        assertEquals(5.565, NukePattern.ringSpeed(32), 1e-12);
    }

    @Test
    void totals() {
        assertEquals(85, NukePattern.total(1));
        assertEquals(805, NukePattern.total(10));
        assertEquals(905, NukePattern.total(11));
        assertEquals(1805, NukePattern.total(20));
        assertEquals(3005, NukePattern.total(32));
    }

    @Test
    void velocitiesMatchCountsAndSpeedsForEverySize() {
        RandomGenerator rng = RandomGenerator.of("L64X128MixRandom");
        for (int size = NukePattern.MIN_SIZE; size <= NukePattern.MAX_SIZE; size++) {
            List<double[]> v = NukePattern.velocities(size, rng);
            assertEquals(NukePattern.total(size), v.size());
            assertArrayEquals(new double[] {0, 0}, v.get(0));
            Map<Double, Integer> perSpeed = new TreeMap<>();
            for (double[] h : v.subList(1, v.size())) {
                perSpeed.merge(Math.round(Math.hypot(h[0], h[1]) * 1000) / 1000.0, 1, Integer::sum);
            }
            assertEquals(size, perSpeed.size(), "distinct speeds for size " + size);
            for (int k = 1; k <= size; k++) {
                double s = Math.round(NukePattern.ringSpeed(k) * 1000) / 1000.0;
                assertEquals(NukePattern.ringCount(k), perSpeed.get(s), "size " + size + " ring " + k);
            }
        }
    }

    @Test
    void anglesAreRandomNotEvenlySpaced() {
        List<double[]> a = NukePattern.velocities(3, RandomGenerator.of("L64X128MixRandom"));
        List<double[]> b = NukePattern.velocities(3, RandomGenerator.of("L64X128MixRandom"));
        boolean differ = false;
        for (int i = 1; i < a.size(); i++) differ |= a.get(i)[0] != b.get(i)[0];
        assertTrue(differ);
    }
}
