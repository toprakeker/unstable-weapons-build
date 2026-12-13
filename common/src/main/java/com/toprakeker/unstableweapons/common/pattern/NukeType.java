package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * A nuke shape. Pure geometry: returns every TNT (offset, velocity, fuse, delay); the platform spawns them.
 * Register new types in {@link Patterns#NUKES}; the id becomes a valid value of the "nuke.type" setting.
 */
public interface NukeType extends Identified {

    List<TntSpawn> spawns(NukeParams params, RandomGenerator rng);
}
