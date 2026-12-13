package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Concentric rings with no randomness at all: every TNT of a strike is computed from (size) alone, so two strikes
 * with the same size are identical bit for bit (StrictMath trig).
 *
 * <p>Geometry (the measured Orbital+ "rings" nuke, spec 3.2): all TNT spawn at rest at one point {@value #HEIGHT}
 * blocks above the target. Ring k = 1..size holds {@code 60 + 10k} TNT; after {@value #KICK_AGE} ticks of falling
 * each gets a purely horizontal velocity {@code 0.2 + 0.1k} at angle {@code 360 deg * i / n}, starting exactly at 0
 * (east). So neighbouring rings land a constant ~3 blocks apart and every ring is perfectly evenly spaced. Ring k
 * has fuse {@code 94 + k}: the rings go off from the inside out, one tick apart.
 */
public final class RingsNuke implements NukeType {

    public static final double HEIGHT = 75;
    public static final int KICK_AGE = 3;
    public static final int BASE_FUSE = 94;

    @Override
    public String id() {
        return "rings";
    }

    public static int ringCount(int k) {
        return 60 + 10 * k;
    }

    public static double ringSpeed(int k) {
        return 0.2 + 0.1 * k;
    }

    public static int total(int size) {
        return 60 * size + 5 * size * (size + 1);
    }

    @Override
    public List<TntSpawn> spawns(NukeParams p, RandomGenerator rng) {
        int size = Math.max(1, p.size());
        List<TntSpawn> out = new ArrayList<>(total(size));
        for (int k = 1; k <= size; k++) {
            double h = ringSpeed(k);
            int n = ringCount(k);
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                out.add(TntSpawn.kicked(HEIGHT, BASE_FUSE + k, KICK_AGE, h * StrictMath.cos(a), 0, h * StrictMath.sin(a)));
            }
        }
        return out;
    }
}
