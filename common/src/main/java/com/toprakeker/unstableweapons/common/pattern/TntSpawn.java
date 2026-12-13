package com.toprakeker.unstableweapons.common.pattern;

/**
 * One primed TNT of a pattern. Offsets are relative to the centre of the target block column: the platform spawns
 * at (x + 0.5 + dx, y + dy, z + 0.5 + dz) where x, y, z is the target block.
 *
 * @param vx         initial velocity, blocks/tick (also vy, vz)
 * @param fuse       fuse ticks
 * @param delayTicks ticks after the strike fires before this TNT is spawned (0 = same tick)
 */
public record TntSpawn(double dx, double dy, double dz, double vx, double vy, double vz, int fuse, int delayTicks) {
}
