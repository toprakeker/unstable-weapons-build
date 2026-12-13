package com.toprakeker.unstableweapons.common.wither;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Orbital Wither Cannon 1.0.8: perfectly even, deterministic directions ({@link DomePath#lanes}, no randomness at
 * all) plus the configured extra blast where each skull explodes.
 */
public final class DefaultWither implements WitherType {

    @Override
    public String id() {
        return "default";
    }

    @Override
    public List<DomePath.Lane> lanes(int count, double maxPolarDeg, RandomGenerator rng) {
        return DomePath.lanes(count, maxPolarDeg);
    }

    @Override
    public boolean extraBlast() {
        return true;
    }
}
