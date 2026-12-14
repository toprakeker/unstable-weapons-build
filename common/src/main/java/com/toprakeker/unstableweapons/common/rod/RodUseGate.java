package com.toprakeker.unstableweapons.common.rod;

import java.util.HashMap;
import java.util.Map;

/**
 * One click = one rod action. While the use button is held, the vanilla client sends a new "use item" every 4
 * ticks; with a rod that does not break (infinite, or uses left) that became cast, fire, cast, fire ...: a strike
 * every 8 ticks, at whatever spot the bobber had reached 4 ticks into its flight. The gate lets the first use of
 * a rod through and swallows the repeats of a held button.
 *
 * <p>Best signal: when the use packet ARRIVED (Fabric stamps it on the network thread). The client repeats a held
 * button every 4 of its ticks whatever the server does, so a use that arrived within {@value #HELD_TICKS} nominal
 * ticks of the previous use of the same rod (accepted or not) is a repeat, and anything later is a new click, even
 * when a lag tick (a 484-TNT stab) made the server handle both in one burst.
 *
 * <p>Without an arrival time (Paper, Carpet fake players) the server only knows when it HANDLED the use: a repeat
 * is a use within {@value #HELD_TICKS} nominal ticks of wall time, or within one server tick (a lagging server
 * handles the queued repeats in a burst). That fallback also swallows a real second click made during a lag tick
 * that directly follows the first one.
 */
public final class RodUseGate {

    /** Vanilla repeats a held use every 4 ticks; uses closer than this many ticks are the same held click. */
    public static final int HELD_TICKS = 6;
    /** No arrival time known. */
    public static final long UNKNOWN = Long.MIN_VALUE;
    private static final int PRUNE_AT = 256;

    private record Last(long tick, long ms, long arrivalMs) {
    }

    private final Map<String, Last> last = new HashMap<>();

    /** {@link #accept(String, long, long, long, double)} without an arrival time. */
    public boolean accept(String rodId, long tick, long nowMs, double msPerTick) {
        return accept(rodId, tick, nowMs, UNKNOWN, msPerTick);
    }

    /**
     * @param rodId     the rod's item uuid
     * @param tick      server tick counter
     * @param nowMs     wall clock, milliseconds (any origin, same clock as arrivalMs)
     * @param arrivalMs when the use packet arrived (same clock), or {@link #UNKNOWN}
     * @param msPerTick nominal tick length (50 at 20 TPS; follows /tick rate, which the client follows too)
     * @return true for a fresh click, false for a held-button repeat that must be ignored
     */
    public boolean accept(String rodId, long tick, long nowMs, long arrivalMs, double msPerTick) {
        Last p = last.put(rodId, new Last(tick, nowMs, arrivalMs));
        if (last.size() > PRUNE_AT) prune(nowMs, msPerTick);
        if (p == null) return true;
        if (arrivalMs != UNKNOWN && p.arrivalMs != UNKNOWN && arrivalMs >= p.arrivalMs) {
            return arrivalMs - p.arrivalMs > HELD_TICKS * msPerTick;
        }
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
