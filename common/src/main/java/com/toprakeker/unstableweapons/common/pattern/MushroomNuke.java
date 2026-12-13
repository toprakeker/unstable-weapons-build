package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Mushroom cloud (the measured Orbital+ "mushroom" nuke, spec 3.3). Everything spawns at one point
 * {@value #HEIGHT} blocks above the target, fuse {@value #FUSE}, random angle per TNT, in three groups:
 * <ol>
 *   <li>stem: K = size/2 rings, ring i has 70+5i TNT launched at spawn downwards and outwards
 *       (h = 0.125 + 0.1i, vy = -(0.4 + 0.35i)), a narrowing column of blasts;</li>
 *   <li>flat: rings i = K..size-1 with 70+5i TNT launched flat (vy 0) at h = 0.025 + 0.1K + 0.225(i-K+1);</li>
 *   <li>cap: M = floor(1.75 size) rings of 80+j TNT that hang at rest and at age {@value #CAP_AGE} are slammed down
 *       (vy = -7.5 + 0.5((M-1-j)/M)^2) and out (h = 0.75 + 0.35j), a wide disc around the stem.</li>
 * </ol>
 */
public final class MushroomNuke implements NukeType {

    public static final double HEIGHT = 150;
    public static final int FUSE = 80;
    public static final int CAP_AGE = 61;

    @Override
    public String id() {
        return "mushroom";
    }

    public static int stemRings(int size) {
        return size / 2;
    }

    public static int capRings(int size) {
        return (7 * size) / 4;
    }

    public static int total(int size) {
        int n = 0;
        for (int i = 0; i < size; i++) n += 70 + 5 * i;
        for (int j = 0, m = capRings(size); j < m; j++) n += 80 + j;
        return n;
    }

    @Override
    public List<TntSpawn> spawns(NukeParams p, RandomGenerator rng) {
        int size = Math.max(1, p.size());
        int stem = stemRings(size), cap = capRings(size);
        List<TntSpawn> out = new ArrayList<>(total(size));
        for (int i = 0; i < size; i++) {
            int n = 70 + 5 * i;
            double h, vy;
            if (i < stem) {
                h = 0.125 + 0.1 * i;
                vy = -(0.4 + 0.35 * i);
            } else {
                h = 0.025 + 0.1 * stem + 0.225 * (i - stem + 1);
                vy = 0;
            }
            for (int t = 0; t < n; t++) {
                double a = rng.nextDouble() * 2 * Math.PI;
                out.add(new TntSpawn(0, HEIGHT, 0, h * Math.cos(a), vy, h * Math.sin(a), FUSE, 0));
            }
        }
        for (int j = 0; j < cap; j++) {
            double h = 0.75 + 0.35 * j;
            double f = (double) (cap - 1 - j) / cap;
            double vy = -7.5 + 0.5 * f * f;
            for (int t = 0, n = 80 + j; t < n; t++) {
                double a = rng.nextDouble() * 2 * Math.PI;
                out.add(TntSpawn.kicked(HEIGHT, FUSE, CAP_AGE, h * Math.cos(a), vy, h * Math.sin(a)));
            }
        }
        return out;
    }
}
