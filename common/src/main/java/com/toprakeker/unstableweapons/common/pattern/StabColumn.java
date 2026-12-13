package com.toprakeker.unstableweapons.common.pattern;

/**
 * One column of a stab pattern. The platform walks the column from the build limit down, spawns {@code perBlock}
 * instant TNT (fuse 0, tagged toa_stab) at every non-air block, stops after a roof block or {@code depth} levels.
 * The column point is not snapped to the block grid: the blocks walked are those under (x + 0.5 + dx, z + 0.5 + dz)
 * and the TNT spawn exactly there.
 *
 * @param dx         offset from the target block centre (blocks)
 * @param dz         offset from the target block centre (blocks)
 * @param perBlock   TNT per non-air level
 * @param delayTicks ticks after the strike fires before this column is walked
 */
public record StabColumn(double dx, double dz, int perBlock, int delayTicks) {
}
