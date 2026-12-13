package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;

/**
 * Three-armed Archimedean spiral (Orbital+ "spiral"): r = b phi with b = 32/pi, arms rotated by 120 degrees. Each
 * arm has {@value #PER_ARM} columns at equal arc length s_k = k L / 90 (k = 4..90, L = b (2.5 pi)^2 / 2 = 100 pi),
 * i.e. r_k = sqrt(2 b s_k) (16.9 .. 80 blocks), phi_k = r_k / b; arm 0 ends at r = 80 on +Z. Fired arm 0 inside
 * out, then arm 1, then arm 2 (261 columns).
 */
public final class SpiralStab extends LayoutStab {

    public static final int ARMS = 3;
    public static final double B = 32 / Math.PI;
    public static final int STEPS = 90;
    public static final int FIRST = 4;
    public static final int PER_ARM = STEPS - FIRST + 1;
    public static final double LENGTH = B * (2.5 * Math.PI) * (2.5 * Math.PI) / 2;

    public SpiralStab() {
        super("spiral");
    }

    public static double radius(int k) {
        return Math.sqrt(2 * B * (k * LENGTH / STEPS));
    }

    @Override
    protected void layout(List<double[]> out) {
        for (int a = 0; a < ARMS; a++) {
            double rot = 2 * Math.PI * a / ARMS;
            for (int k = FIRST; k <= STEPS; k++) {
                double r = radius(k);
                out.add(polar(r, r / B + rot));
            }
        }
    }
}
