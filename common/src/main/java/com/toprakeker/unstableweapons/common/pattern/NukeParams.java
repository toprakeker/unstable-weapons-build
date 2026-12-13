package com.toprakeker.unstableweapons.common.pattern;

/**
 * Inputs of a nuke pattern (from the "osc" settings).
 *
 * @param size   number of rings, 1-32
 * @param height spawn height above the target block (TOS: 72)
 * @param fuse   fuse ticks (TOS: 80)
 */
public record NukeParams(int size, int height, int fuse) {

    public static final NukeParams TOS_DEFAULT = new NukeParams(NukePattern.DEFAULT_SIZE, 72, 80);
}
