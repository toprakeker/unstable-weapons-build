package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;

/**
 * Nested five-pointed stars (Orbital+ "star"): the centre column, then {@value #STARS} star outlines with outer
 * radius {@code R_k = 30k/7} and inner radius {@code 0.4 R_k}. Outer points at 90, 162, 234, 306, 18 degrees (the
 * first one on +Z), inner points halfway between (126, 198, ...). The outline is walked from the +Z point with
 * increasing angle, outer -> inner -> outer; each of its 10 edges gets {@code p = round(edge / 3.5)} columns at
 * fractions i/p (i = 0..p-1) from its start vertex: 10, 20, 30, 40, 40, 50, 60 columns per star, 251 in total.
 */
public final class StarStab extends LayoutStab {

    public static final int STARS = 7;
    public static final double OUTER = 30;
    public static final double INNER_RATIO = 0.4;
    public static final double COLUMN_SPACING = 3.5;

    public StarStab() {
        super("star");
    }

    public static double outerRadius(int k) {
        return OUTER * k / STARS;
    }

    /** Columns per edge of star k. */
    public static int perEdge(int k) {
        double[] a = vertex(k, 0), b = vertex(k, 1);
        return (int) Math.round(Math.hypot(b[0] - a[0], b[1] - a[1]) / COLUMN_SPACING);
    }

    /** Vertex v (0..9) of star k: even = outer point, odd = inner point; v = 0 is the +Z point. */
    public static double[] vertex(int k, int v) {
        double r = outerRadius(k) * (v % 2 == 0 ? 1 : INNER_RATIO);
        return polar(r, Math.toRadians(90 + 36 * (v % 10)));
    }

    @Override
    protected void layout(List<double[]> out) {
        out.add(new double[] {0, 0});
        for (int k = 1; k <= STARS; k++) {
            int p = perEdge(k);
            for (int e = 0; e < 10; e++) {
                double[] a = vertex(k, e), b = vertex(k, e + 1);
                for (int i = 0; i < p; i++) {
                    double f = (double) i / p;
                    out.add(new double[] {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f});
                }
            }
        }
    }
}
