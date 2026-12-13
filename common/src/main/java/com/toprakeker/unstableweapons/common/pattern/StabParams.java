package com.toprakeker.unstableweapons.common.pattern;

/**
 * Inputs of a stab pattern (from the "osc" settings).
 *
 * @param perBlock TNT per non-air level of a column (TOS default 4)
 * @param depth    how many non-air levels from the top are hit; 0 = the whole column (TOS behaviour)
 */
public record StabParams(int perBlock, int depth) {
}
