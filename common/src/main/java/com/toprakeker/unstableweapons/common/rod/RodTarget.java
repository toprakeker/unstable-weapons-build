package com.toprakeker.unstableweapons.common.rod;

/** Which block a resting bobber marks: the block it sits on (or floats in), found by scanning down from it. */
public final class RodTarget {

    /** Max blocks scanned below a bobber that is still in the air. */
    public static final int SCAN = 96;

    @FunctionalInterface
    public interface Probe {
        /** True for air (fluids are not air: a bobber floating on water marks the water block). */
        boolean isAir(int x, int y, int z);
    }

    private RodTarget() {
    }

    /**
     * Y of the target block under a bobber at (x, y, z). A bobber resting on a block stands exactly on its top face
     * (y = block + 1), so the scan starts just below the bobber. Air all the way down (void, unloaded): the bobber's
     * own block.
     */
    public static int blockY(double x, double y, double z, int minY, Probe probe) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int start = (int) Math.floor(y - 0.05);
        for (int yy = start; yy >= Math.max(minY, start - SCAN); yy--) {
            if (!probe.isAir(bx, yy, bz)) return yy;
        }
        return start;
    }
}
