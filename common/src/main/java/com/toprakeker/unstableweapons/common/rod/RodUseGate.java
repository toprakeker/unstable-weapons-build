package com.toprakeker.unstableweapons.common.rod;

import java.util.HashMap;
import java.util.Map;

/**
 * Click semantics of weapon rods: the same as Tovek Orbital Strike 1.0.4 / Orbital Wither Cannon 1.0.8, which have
 * no click gate at all. Every use reaches the rod mode: the first one casts, the next one (any time later, even
 * 50 ms later or the 4-tick repeat of a held use button) reels and fires / breaks the rod. A held button on a
 * single-use rod is therefore cast + fire, exactly as in TOS, and a fast double click always fires.
 *
 * <p>The one guard left only matters for rods that are still there after they fired (infinite, or uses left;
 * TOS has no such rods): the vanilla client repeats a held use button every 4 client ticks, and with such a rod
 * that was cast, fire, cast, fire ... (a strike every 8 ticks; live incident: three strikes in one second from one
 * infinite rod). So after a rod FIRED and stayed in the hand ({@link #fired}), the uses that keep coming as part of
 * the same held press are swallowed: each one within {@value #HELD_TICKS} nominal ticks of the previous use of that
 * rod (swallowed or not). The first use after a longer gap (button released, clicked again) passes and ends the
 * guard. Casts and reels of a rod that has not just fired are never swallowed.
 *
 * <p>Timing: when the use packet ARRIVED is the best signal (Fabric stamps it on the network thread), so repeats
 * a lagging server handles in one burst are still told apart. Without an arrival time (Paper, Carpet fake players)
 * the server only knows when it HANDLED the use: a repeat is a use within {@value #HELD_TICKS} nominal ticks of wall
 * time, or within one server tick (a lagging server handles the queued repeats in a burst).
 */
public final class RodUseGate {

    /** Vanilla repeats a held use every 4 client ticks; uses closer than this many ticks are the same held press. */
    public static final int HELD_TICKS = 6;
    /** No arrival time known. */
    public static final long UNKNOWN = Long.MIN_VALUE;
    private static final int PRUNE_AT = 256;

    /** The latest use of a rod; {@code afterFire}: it fired (and the rod stayed) or it continued such a press. */
    private record Last(long tick, long ms, long arrivalMs, boolean afterFire) {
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
     * @return false only for a held-button repeat after the rod fired and stayed; true for everything else
     */
    public boolean accept(String rodId, long tick, long nowMs, long arrivalMs, double msPerTick) {
        Last p = last.get(rodId);
        boolean swallow = p != null && p.afterFire && sameHeldPress(p, tick, nowMs, arrivalMs, msPerTick);
        last.put(rodId, new Last(tick, nowMs, arrivalMs, swallow));
        if (last.size() > PRUNE_AT) prune(nowMs, msPerTick);
        return !swallow;
    }

    /**
     * The use just accepted for this rod fired its weapon and the rod is still there (infinite / uses left): the
     * rest of this held press must not cast it again.
     */
    public void fired(String rodId) {
        Last p = last.get(rodId);
        if (p != null) last.put(rodId, new Last(p.tick, p.ms, p.arrivalMs, true));
    }

    private static boolean sameHeldPress(Last p, long tick, long nowMs, long arrivalMs, double msPerTick) {
        double window = HELD_TICKS * msPerTick;
        if (arrivalMs != UNKNOWN && p.arrivalMs != UNKNOWN && arrivalMs >= p.arrivalMs) {
            return arrivalMs - p.arrivalMs <= window;
        }
        long dt = tick - p.tick;
        if (dt < 0) return false; // tick counter restarted
        if (dt <= 1) return true;
        return nowMs - p.ms <= window;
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
