package com.toprakeker.unstableweapons.common.pattern;

/**
 * One column of a stab pattern. The platform walks the column from the build limit down, spawns {@code perBlock}
 * instant TNT (fuse 0, tagged toa_stab) at every non-air block, stops after a roof block or {@code depth} levels.
 *
 * @param dx         block offset from the target column
 * @param dz         block offset from the target column
 * @param perBlock   TNT per non-air level
 * @param delayTicks ticks after the strike fires before this column is walked
 */
public record StabColumn(int dx, int dz, int perBlock, int delayTicks) {
}
