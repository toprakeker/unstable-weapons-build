package com.toprakeker.unstableweapons.common.pattern;

/**
 * Adaptive TNT-per-tick budget for the stab queue. A stab TNT is cheap to spawn but costs ~1-2 ms when it explodes
 * the next tick (deep stone, block / light updates), so the budget follows the measured tick time: when the last
 * tick took longer than the target, the budget shrinks in proportion; when it was below, it grows by 1/8 (at
 * least {@value #STEP}). Never below {@value #MIN} (the strike always progresses), never above the configured cap.
 */
public final class StabBudget {

    public static final int MIN = 8;
    public static final int STEP = 8;
    public static final int START = 16; // a stab TNT can cost several ms: start low, grow while ticks stay fast

    private int current = START;

    public int current() {
        return current;
    }

    public void reset() {
        current = START;
    }

    /**
     * @param lastTickMs work time of the tick that just ended
     * @param targetMs   wanted tick time (0 = no adaptation: the cap alone limits)
     * @param cap        configured most TNT per tick (0 = no cap)
     * @return the budget for the next tick (0 = unlimited)
     */
    public int update(double lastTickMs, int targetMs, int cap) {
        if (targetMs <= 0) return cap;
        int upper = cap <= 0 ? Integer.MAX_VALUE : cap;
        if (lastTickMs > targetMs) {
            current = (int) Math.max(MIN, Math.floor(current * targetMs / lastTickMs));
        } else if (lastTickMs < targetMs * 0.8) {
            current = (int) Math.min((long) upper, (long) current + Math.max(STEP, current / 8));
        }
        current = Math.min(Math.max(MIN, current), upper);
        return current;
    }
}
