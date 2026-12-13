package com.toprakeker.unstableweapons.common.pattern;

/**
 * One primed TNT of a pattern. Offsets are relative to the centre of the target block column: the platform spawns
 * at (x + 0.5 + dx, y + dy, z + 0.5 + dz) where x, y, z is the target block.
 *
 * <p>Optional kick: the platform overwrites the velocity with (kvx, kvy, kvz) right before the TNT's
 * {@code kickAge}-th move (moves counted from 1, so after {@code kickAge - 1} moves; this is "set at age a" in
 * reference/observed/spec.md). Moves are counted by the fuse, not by server ticks, which keeps the shape right on
 * Paper, where {@code max-tnt-per-tick} can skip TNT ticks.
 *
 * @param vx         initial velocity, blocks/tick (also vy, vz)
 * @param fuse       fuse ticks
 * @param delayTicks ticks after the strike fires before this TNT is spawned (0 = same tick)
 * @param kickAge    the move that first uses the kick velocity; -1 = never
 */
public record TntSpawn(double dx, double dy, double dz, double vx, double vy, double vz, int fuse, int delayTicks,
                       int kickAge, double kvx, double kvy, double kvz) {

    public TntSpawn(double dx, double dy, double dz, double vx, double vy, double vz, int fuse, int delayTicks) {
        this(dx, dy, dz, vx, vy, vz, fuse, delayTicks, -1, 0, 0, 0);
    }

    /** A TNT spawned at rest at (0, dy, 0) whose velocity is set at {@code age}. */
    public static TntSpawn kicked(double dy, int fuse, int age, double kvx, double kvy, double kvz) {
        return new TntSpawn(0, dy, 0, 0, 0, 0, fuse, 0, age, kvx, kvy, kvz);
    }

    public boolean hasKick() {
        return kickAge >= 0;
    }

    /** Horizontal speed of the launch velocity, or of the kick when there is one. */
    public double horizontalSpeed() {
        return hasKick() ? Math.hypot(kvx, kvz) : Math.hypot(vx, vz);
    }
}
