package com.toprakeker.unstableweapons.common.pattern;

/**
 * Inputs of a stab pattern (from the "osc" settings).
 *
 * @param perBlock       TNT per non-air level of the default (single) stab column (TOS default 4)
 * @param shapePerBlock  TNT per non-air level of each column of a shaped (multi-column) stab (default 2: half the
 *                       default stab; still digs to bedrock, narrower shafts, half the cost per column)
 * @param depth          how many non-air levels from the top are hit; 0 = the whole column (TOS behaviour)
 * @param columnInterval ticks between two groups of columns of a shaped stab (0 = every column at once)
 * @param columnsPerTick columns that start together in one group
 */
public record StabParams(int perBlock, int shapePerBlock, int depth, int columnInterval, int columnsPerTick) {

    /** Default column rate: one column every 2 ticks (the queue's time debt spaces them further on a busy server). */
    public static final int DEFAULT_COLUMN_INTERVAL = 2;
    public static final int DEFAULT_COLUMNS_PER_TICK = 1;
    /** TNT per level: the single (TOS) stab and each column of a shaped stab. */
    public static final int DEFAULT_TNT_PER_BLOCK = 4;
    public static final int DEFAULT_SHAPE_TNT_PER_BLOCK = 2;

    public StabParams {
        perBlock = Math.max(1, perBlock);
        shapePerBlock = Math.max(1, shapePerBlock);
        columnInterval = Math.max(0, columnInterval);
        columnsPerTick = Math.max(1, columnsPerTick);
    }

    /** The mod defaults with this depth. */
    public static StabParams defaults(int depth) {
        return new StabParams(DEFAULT_TNT_PER_BLOCK, DEFAULT_SHAPE_TNT_PER_BLOCK, depth, DEFAULT_COLUMN_INTERVAL,
                DEFAULT_COLUMNS_PER_TICK);
    }

    /** Start tick (after the strike fires) of the {@code i}-th column. */
    public int delayOf(int i) {
        return (i / columnsPerTick) * columnInterval;
    }
}
