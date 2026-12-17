package com.toprakeker.unstableweapons.common.resonator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Layout of the op test army ({@code /orbital debug army}): sonic-proto's army, a square grid of NoAI zombies in
 * unbreakable netherite with Protection IV and 0-3 totems each. The totem counts come from {@code new Random(42)}
 * exactly as in sonic-proto, so 1000 zombies are always 223 / 264 / 263 / 250 with 0 / 1 / 2 / 3 totems.
 */
public final class TestArmy {

    public static final long SEED = 42;

    /** One zombie: offset from the centre, yaw jitter (degrees), totems. */
    public record Member(double dx, double dz, float yawJitter, int totems) {
    }

    private TestArmy() {
    }

    public static List<Member> layout(int count, double spacing) {
        int cols = (int) Math.ceil(Math.sqrt(count));
        int rows = (int) Math.ceil(count / (double) cols);
        Random rnd = new Random(SEED);
        List<Member> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int r = i / cols, col = i % cols;
            double dx = (col - (cols - 1) / 2.0) * spacing;
            double dz = (r - (rows - 1) / 2.0) * spacing;
            float jitter = (float) rnd.nextGaussian() * 6f;
            int totems = rnd.nextInt(4);
            out.add(new Member(dx, dz, jitter, totems));
        }
        return out;
    }

    /** Zombies per totem class 0..3. */
    public static int[] perClass(List<Member> army) {
        int[] n = new int[4];
        for (Member m : army) n[m.totems()]++;
        return n;
    }
}
