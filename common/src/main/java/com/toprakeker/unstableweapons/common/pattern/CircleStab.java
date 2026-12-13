package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;

/**
 * Concentric rings of columns. {@code circle} (Orbital+): the centre, then rings r = 4k, k = 1..6, ring k holding
 * {@code floor(2 pi r / 4) + 1} columns (7, 13, 19, 26, 32, 38; 136 in total, ~4 blocks apart along the ring) at
 * 360 deg * i / n from east, inner ring first.
 *
 * <p>{@code wide_circle} (our own): the same rule with rings every 6 blocks out to r = 48 (k = 1..8) and columns
 * ~6 blocks apart along each ring: 7, 13, 19, 26, 32, 38, 44, 51 + the centre = 231 columns, a ~55 block wide
 * crater (circle: ~30).
 */
public final class CircleStab extends LayoutStab {

    private final double ringStep;
    private final int rings;
    private final double arcSpacing;

    public CircleStab(String id, double ringStep, int rings, double arcSpacing) {
        super(id);
        this.ringStep = ringStep;
        this.rings = rings;
        this.arcSpacing = arcSpacing;
    }

    public static CircleStab circle() {
        return new CircleStab("circle", 4, 6, 4);
    }

    public static CircleStab wide() {
        return new CircleStab("wide_circle", 6, 8, 6);
    }

    public static int ringColumns(double r, double arcSpacing) {
        return (int) Math.floor(2 * Math.PI * r / arcSpacing) + 1;
    }

    public double radius(int k) {
        return ringStep * k;
    }

    public int rings() {
        return rings;
    }

    public double arcSpacing() {
        return arcSpacing;
    }

    @Override
    protected void layout(List<double[]> out) {
        out.add(new double[] {0, 0});
        for (int k = 1; k <= rings; k++) {
            double r = radius(k);
            ring(out, r, ringColumns(r, arcSpacing), 0);
        }
    }
}
