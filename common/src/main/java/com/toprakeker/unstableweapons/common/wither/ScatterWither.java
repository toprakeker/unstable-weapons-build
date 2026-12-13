package com.toprakeker.unstableweapons.common.wither;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The default salvo with nuke-style jitter: every skull keeps its ring (polar angle, so the bowl and its landing
 * radius are unchanged) but gets an independent uniform random azimuth, exactly like the default nuke's TNT get a
 * random angle on their ring. The straight-down skull stays straight down. No extra blast: plain vanilla wither
 * skull explosions only.
 */
public final class ScatterWither implements WitherType {

    @Override
    public String id() {
        return "scatter";
    }

    @Override
    public List<DomePath.Lane> lanes(int count, double maxPolarDeg, RandomGenerator rng) {
        List<DomePath.Lane> even = DomePath.lanes(count, maxPolarDeg);
        List<DomePath.Lane> out = new ArrayList<>(even.size());
        for (DomePath.Lane l : even) {
            double s = Math.sqrt(l.x() * l.x() + l.z() * l.z()); // sin(polar), 0 for the centre lane
            double a = rng.nextDouble() * (2 * Math.PI);
            out.add(new DomePath.Lane(s * Math.cos(a), l.y(), s * Math.sin(a)));
        }
        return out;
    }

    @Override
    public boolean extraBlast() {
        return false;
    }
}
