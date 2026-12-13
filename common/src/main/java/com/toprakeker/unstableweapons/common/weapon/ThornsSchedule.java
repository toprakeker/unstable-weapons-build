package com.toprakeker.unstableweapons.common.weapon;

/**
 * Timing of one thorns machine (Orbital+: first hit {@code delay} ticks after the trigger, then one every
 * {@code interval} ticks; Thorns-like damage between min and max). {@link #tick()} once per server tick returns
 * true when a hit is due. duration 0 = runs until stopped (the platform stops it when every target is dead).
 */
public final class ThornsSchedule {

    private final int delay;
    private final int interval;
    private final int duration;
    private int age;
    private int hits;

    public ThornsSchedule(int delay, int interval, int duration) {
        this.delay = Math.max(0, delay);
        this.interval = Math.max(1, interval);
        this.duration = Math.max(0, duration);
    }

    /** Advances one tick. @return true when a thorns hit lands in this tick */
    public boolean tick() {
        age++;
        if (expired()) return false;
        int first = Math.max(1, delay);
        if (age < first || (age - first) % interval != 0) return false;
        hits++;
        return true;
    }

    public boolean expired() {
        return duration > 0 && age > delay + duration;
    }

    public int hits() {
        return hits;
    }

    public int age() {
        return age;
    }

    /** One hit between min and max (uniform; {@code u} in [0, 1)). */
    public static float damage(double min, double max, double u) {
        double lo = Math.min(min, max), hi = Math.max(min, max);
        return (float) (lo + (hi - lo) * u);
    }
}
