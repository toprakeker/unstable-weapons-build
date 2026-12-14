package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.List;

/**
 * A multi-column stab: a fixed list of column points (absolute orientation, not snapped to blocks), fired in list
 * order, {@link StabParams#columnsPerTick()} columns every {@link StabParams#columnInterval()} ticks (settings
 * {@code stab.columnsPerTick} / {@code stab.columnInterval}; Orbital+ fired one column every {@value #COLUMN_GAP}
 * ticks). Each column is a whole stab column down to the same depth with the same power, but with
 * {@link StabParams#shapePerBlock()} TNT per level (setting {@code stab.shapeTntPerBlock}, default 2 = half the
 * default stab's 4): narrower shafts that stay apart, half the TNT per column.
 * Deterministic: the points depend on nothing but the type (StrictMath trig).
 */
public abstract class LayoutStab implements StabType {

    /** Orbital+'s column gap (ticks); ours is a setting. */
    public static final int COLUMN_GAP = 2;

    private final String id;
    private List<double[]> points;

    protected LayoutStab(String id) {
        this.id = id;
    }

    @Override
    public final String id() {
        return id;
    }

    /** The column points {dx, dz} in firing order. */
    protected abstract void layout(List<double[]> out);

    public final synchronized List<double[]> points() {
        if (points == null) {
            List<double[]> p = new ArrayList<>();
            layout(p);
            points = List.copyOf(p);
        }
        return points;
    }

    @Override
    public final List<StabColumn> columns(StabParams p) {
        List<double[]> pts = points();
        List<StabColumn> out = new ArrayList<>(pts.size());
        for (int i = 0; i < pts.size(); i++) {
            double[] pt = pts.get(i);
            out.add(new StabColumn(pt[0], pt[1], p.shapePerBlock(), p.delayOf(i)));
        }
        return out;
    }

    /** n points on a circle of radius r at 360 deg * i / n (+ phase), starting at +X (east), towards +Z. */
    protected static void ring(List<double[]> out, double r, int n, double phaseRad) {
        for (int i = 0; i < n; i++) {
            double a = phaseRad + 2 * Math.PI * i / n;
            out.add(new double[] {r * StrictMath.cos(a), r * StrictMath.sin(a)});
        }
    }

    protected static double[] polar(double r, double rad) {
        return new double[] {r * StrictMath.cos(rad), r * StrictMath.sin(rad)};
    }
}
