package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Compressed nuke (our own type; Orbital+ 1.4.0 lists it but does not ship it): a small, deep crater instead of a
 * wide one. Deterministic, no randomness.
 *
 * <p>The strike is {@code size + 1} waves of the same tight cluster: 19 drop points (the centre, 6 on a ring of
 * radius {@value #INNER_RADIUS}, 12 on a ring of radius {@value #OUTER_RADIUS}) with a stack of {@value #STACK} TNT
 * on each point (TNT on the same spot do not push each other). Each wave is dropped from {@value #HEIGHT} blocks at
 * {@value #LAUNCH_VY} blocks/tick, {@value #WAVE_GAP} ticks after the previous one, and its fuse is the fall time
 * to the floor the earlier waves have dug ({@value #DIG_PER_WAVE} blocks per wave, vanilla TNT physics) plus one
 * tick. So every wave falls into the hole of the one before and blows up at its bottom: a ~10 block wide shaft
 * about {@code 3 * (size + 1) + 4} blocks deep (size 10: ~40). The next wave is ~13 blocks above a blast when it
 * goes off, out of its knockback reach.
 */
public final class CompressedNuke implements NukeType {

    public static final double HEIGHT = 60;
    public static final double LAUNCH_VY = -1.0;
    public static final int WAVE_GAP = 7;
    public static final int DIG_PER_WAVE = 3;
    public static final int STACK = 3;
    public static final double INNER_RADIUS = 2.5;
    public static final double OUTER_RADIUS = 5.0;
    static final int INNER_POINTS = 6;
    static final int OUTER_POINTS = 12;

    @Override
    public String id() {
        return "compressed";
    }

    public static int waves(int size) {
        return Math.max(1, size) + 1;
    }

    public static int pointsPerWave() {
        return 1 + INNER_POINTS + OUTER_POINTS;
    }

    public static int total(int size) {
        return waves(size) * pointsPerWave() * STACK;
    }

    /** Ticks until a TNT launched down at {@code vy0} has fallen {@code drop} blocks (vanilla gravity + drag). */
    public static int fallTicks(double drop, double vy0) {
        double v = vy0, y = 0;
        int t = 0;
        while (-y < drop && t < 10_000) {
            v -= 0.04;
            y += v;
            v *= 0.98;
            t++;
        }
        return t;
    }

    /** Fuse of wave {@code w}: falls to the floor dug by the waves before it, then one tick on the floor. */
    public static int fuse(int w) {
        // spawn at target y + HEIGHT, the untouched floor (top of the target block) is at target y + 1
        return fallTicks(HEIGHT - 1 + DIG_PER_WAVE * w, LAUNCH_VY) + 1;
    }

    @Override
    public List<TntSpawn> spawns(NukeParams p, RandomGenerator rng) {
        int waves = waves(p.size());
        List<double[]> points = new ArrayList<>(pointsPerWave());
        points.add(new double[] {0, 0});
        ring(points, INNER_RADIUS, INNER_POINTS, 0);
        ring(points, OUTER_RADIUS, OUTER_POINTS, Math.PI / OUTER_POINTS);
        List<TntSpawn> out = new ArrayList<>(total(p.size()));
        for (int w = 0; w < waves; w++) {
            int fuse = fuse(w);
            for (double[] pt : points) {
                for (int s = 0; s < STACK; s++) {
                    out.add(new TntSpawn(pt[0], HEIGHT, pt[1], 0, LAUNCH_VY, 0, fuse, w * WAVE_GAP));
                }
            }
        }
        return out;
    }

    private static void ring(List<double[]> out, double r, int n, double phase) {
        for (int i = 0; i < n; i++) {
            double a = phase + 2 * Math.PI * i / n;
            out.add(new double[] {r * StrictMath.cos(a), r * StrictMath.sin(a)});
        }
    }
}
