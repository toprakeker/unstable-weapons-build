package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Hammer strike (the measured Orbital+ "redstone" nuke, spec 3.5; no redstone is placed). N = max(size, 2) rings
 * hang at rest {@value #HEIGHT} blocks above the target and at age {@value #KICK_AGE} are slammed into the ground
 * (vy = -7.75 + 0.75((N-1-j)/N)^2) while spreading out at h = 0.15 + 0.5j, random angle per TNT. Ring j holds
 * 15(j+1) TNT, the outermost ring twice the one before it (30(N-1)). Fuse {@value #FUSE}.
 */
public final class RedstoneNuke implements NukeType {

    public static final double HEIGHT = 140.5;
    public static final int FUSE = 80;
    public static final int KICK_AGE = 61;

    @Override
    public String id() {
        return "redstone";
    }

    public static int rings(int size) {
        return Math.max(size, 2);
    }

    public static int ringCount(int j, int rings) {
        return j < rings - 1 ? 15 * (j + 1) : 30 * (rings - 1);
    }

    public static int total(int size) {
        int n = 0, r = rings(size);
        for (int j = 0; j < r; j++) n += ringCount(j, r);
        return n;
    }

    @Override
    public List<TntSpawn> spawns(NukeParams p, RandomGenerator rng) {
        int rings = rings(Math.max(1, p.size()));
        List<TntSpawn> out = new ArrayList<>(total(p.size()));
        for (int j = 0; j < rings; j++) {
            double h = 0.15 + 0.5 * j;
            double f = (double) (rings - 1 - j) / rings;
            double vy = -7.75 + 0.75 * f * f;
            for (int t = 0, n = ringCount(j, rings); t < n; t++) {
                double a = rng.nextDouble() * 2 * Math.PI;
                out.add(TntSpawn.kicked(HEIGHT, FUSE, KICK_AGE, h * Math.cos(a), vy, h * Math.sin(a)));
            }
        }
        return out;
    }
}
