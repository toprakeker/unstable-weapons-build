package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;

/** 5x5 grid of columns {@value #SPACING} blocks apart (Orbital+ "square"): x outer loop -10..10, z inner loop. */
public final class SquareStab extends LayoutStab {

    public static final int SPACING = 5;
    public static final int HALF = 2;

    public SquareStab() {
        super("square");
    }

    @Override
    protected void layout(List<double[]> out) {
        for (int i = -HALF; i <= HALF; i++) {
            for (int j = -HALF; j <= HALF; j++) out.add(new double[] {i * SPACING, j * SPACING});
        }
    }
}
