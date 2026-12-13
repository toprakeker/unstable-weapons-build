package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Tovek Orbital Strike's nuke: one centre TNT plus {@code size} rings, all spawned in the same tick at one point
 * {@code height} above the target, falling at -0.03 with ring speeds from {@link NukePattern} and independent
 * uniform random angles (the only randomness).
 */
public final class DefaultNuke implements NukeType {

    public static final double FALL_SPEED = -0.03;

    @Override
    public String id() {
        return "default";
    }

    @Override
    public List<TntSpawn> spawns(NukeParams p, RandomGenerator rng) {
        List<double[]> v = NukePattern.velocities(p.size(), rng);
        List<TntSpawn> out = new ArrayList<>(v.size());
        for (double[] h : v) out.add(new TntSpawn(0, p.height(), 0, h[0], FALL_SPEED, h[1], p.fuse(), 0));
        return out;
    }
}
