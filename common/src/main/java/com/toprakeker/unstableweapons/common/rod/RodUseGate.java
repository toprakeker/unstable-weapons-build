package com.toprakeker.unstableweapons.common.rod;

import java.util.HashMap;
import java.util.Map;

/**
 * One click = one rod action. While the use button is held, the vanilla client sends a new "use item" every 4
 * ticks; with a rod that does not break (infinite, or uses left) that became cast, fire, cast, fire ...: a strike
 * every 8 ticks, at whatever spot the bobber had reached 4 ticks into its flight. The gate lets the first use of
 * a rod through and swallows the repeats of a held button: every use that follows the previous use of the same rod
 * (accepted or not) within {@value #HELD_TICKS} nominal ticks of wall time, or within one server tick (a lagging
 * server handles the queued repeats in a burst). A new click after a pause passes again.
 */
public final class RodUseGate {

    /** Vanilla repeats a held use every 4 ticks; uses closer than this many ticks are the same held click. */
    public static final int HELD_TICKS = 6;
    private static final int PRUNE_AT = 256;

    private record Last(long tick, long ms) {
    }

    private final Map<String, Last> last = new HashMap<>();

    /**
     * @param rodId     the rod's item uuid
     * @param tick      server tick counter
     * @param nowMs     wall clock, milliseconds (any origin)
     * @param msPerTick nominal tick length (50 at 20 TPS; follows /tick rate, which the client follows too)
     * @return true for a fresh click, false for a held-button repeat that must be ignored
     */
    public boolean accept(String rodId, long tick, long nowMs, double msPerTick) {
        Last p = last.put(rodId, new Last(tick, nowMs));
        if (last.size() > PRUNE_AT) prune(nowMs, msPerTick);
        if (p == null) return true;
        long dt = tick - p.tick;
        if (dt < 0) return true; // tick counter restarted
        if (dt <= 1) return false;
        return nowMs - p.ms > HELD_TICKS * msPerTick;
    }

    private void prune(long nowMs, double msPerTick) {
        double keep = HELD_TICKS * msPerTick * 4;
        last.values().removeIf(l -> nowMs - l.ms > keep);
    }

    public void clear() {
        last.clear();
    }

    int size() {
        return last.size();
    }
}
