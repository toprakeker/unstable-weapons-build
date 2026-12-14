package com.toprakeker.unstableweapons.common.pattern;

/**
 * Inputs of a stab pattern (from the "osc" settings).
 *
 * @param perBlock       TNT per non-air level of a column (TOS default 4)
 * @param depth          how many non-air levels from the top are hit; 0 = the whole column (TOS behaviour)
 * @param columnInterval ticks between two groups of columns of a shaped stab (0 = every column at once)
 * @param columnsPerTick columns that start together in one group
 */
public record StabParams(int perBlock, int depth, int columnInterval, int columnsPerTick) {

    /** Default column rate: 5 columns every tick, so a 261-column spiral has started every column after 53 ticks. */
    public static final int DEFAULT_COLUMN_INTERVAL = 1;
    public static final int DEFAULT_COLUMNS_PER_TICK = 5;

    public StabParams {
        columnInterval = Math.max(0, columnInterval);
        columnsPerTick = Math.max(1, columnsPerTick);
    }

    /** The default column rate. */
    public StabParams(int perBlock, int depth) {
        this(perBlock, depth, DEFAULT_COLUMN_INTERVAL, DEFAULT_COLUMNS_PER_TICK);
    }

    /** Start tick (after the strike fires) of the {@code i}-th column. */
    public int delayOf(int i) {
        return (i / columnsPerTick) * columnInterval;
    }
}
