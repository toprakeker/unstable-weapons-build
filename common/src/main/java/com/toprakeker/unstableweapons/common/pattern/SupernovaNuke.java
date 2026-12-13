package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Supernova (the measured Orbital+ "supernova" nuke, spec 3.4): everything hangs at rest {@value #HEIGHT} blocks
 * above the target and at age {@value #KICK_AGE} bursts out in 3D. Fuse {@value #FUSE}. With
 * {@code m = max(1, 10 size / 31)} and every count {@code floor(base * m)}:
 * <ul>
 *   <li>4 core shells, 40/50/70/90 TNT at 0.3/0.8/1.4/2.1 blocks/tick, uniform random directions on the sphere;</li>
 *   <li>equatorial ring, 30 TNT, horizontal at 3.8, random angle;</li>
 *   <li>two orbit rings of 15 at 2.8 on the vertical great circles through X (x-y plane) and Z (z-y plane);</li>
 *   <li>axis, 10 TNT straight up or down at a random 2..4 blocks/tick.</li>
 * </ul>
 * The equatorial ring lands ~150 blocks out, so the strike needs that much loaded world.
 */
public final class SupernovaNuke implements NukeType {

    public static final double HEIGHT = 75;
    public static final int FUSE = 100;
    public static final int KICK_AGE = 11;

    static final int[] SHELL_BASE = {40, 50, 70, 90};
    static final double[] SHELL_SPEED = {0.3, 0.8, 1.4, 2.1};
    static final int EQUATOR_BASE = 30;
    static final double EQUATOR_SPEED = 3.8;
    static final int ORBIT_BASE = 15;
    static final double ORBIT_SPEED = 2.8;
    static final int AXIS_BASE = 10;

    @Override
    public String id() {
        return "supernova";
    }

    public static double scale(int size) {
        return Math.max(1.0, 10.0 * size / 31.0);
    }

    public static int count(int base, int size) {
        return (int) Math.floor(base * scale(size));
    }

    public static int total(int size) {
        int n = 0;
        for (int b : SHELL_BASE) n += count(b, size);
        return n + count(EQUATOR_BASE, size) + 2 * count(ORBIT_BASE, size) + count(AXIS_BASE, size);
    }

    @Override
    public List<TntSpawn> spawns(NukeParams p, RandomGenerator rng) {
        int size = Math.max(1, p.size());
        List<TntSpawn> out = new ArrayList<>(total(size));
        for (int s = 0; s < SHELL_BASE.length; s++) {
            double v = SHELL_SPEED[s];
            for (int i = 0, n = count(SHELL_BASE[s], size); i < n; i++) {
                // uniform on the sphere: z = cos(polar) uniform in [-1, 1], azimuth uniform
                double y = 2 * rng.nextDouble() - 1;
                double a = rng.nextDouble() * 2 * Math.PI;
                double r = Math.sqrt(Math.max(0, 1 - y * y));
                out.add(kick(v * r * Math.cos(a), v * y, v * r * Math.sin(a)));
            }
        }
        for (int i = 0, n = count(EQUATOR_BASE, size); i < n; i++) {
            double a = rng.nextDouble() * 2 * Math.PI;
            out.add(kick(EQUATOR_SPEED * Math.cos(a), 0, EQUATOR_SPEED * Math.sin(a)));
        }
        int orbit = count(ORBIT_BASE, size);
        for (int i = 0; i < orbit; i++) {
            double a = rng.nextDouble() * 2 * Math.PI;
            out.add(kick(ORBIT_SPEED * Math.cos(a), ORBIT_SPEED * Math.sin(a), 0));
        }
        for (int i = 0; i < orbit; i++) {
            double a = rng.nextDouble() * 2 * Math.PI;
            out.add(kick(0, ORBIT_SPEED * Math.sin(a), ORBIT_SPEED * Math.cos(a)));
        }
        for (int i = 0, n = count(AXIS_BASE, size); i < n; i++) {
            double v = 2 + 2 * rng.nextDouble();
            out.add(kick(0, rng.nextBoolean() ? v : -v, 0));
        }
        return out;
    }

    private static TntSpawn kick(double vx, double vy, double vz) {
        return TntSpawn.kicked(HEIGHT, FUSE, KICK_AGE, vx, vy, vz);
    }
}
