package com.toprakeker.unstableweapons.common.pattern;

/**
 * Adaptive pacing for the stab queue, driven by the measured tick time.
 *
 * <p>TNT budget (split columns): a stab TNT is cheap to spawn but costs ~1-2 ms when it explodes the next tick (deep
 * stone, block / light updates), so when the last tick took longer than the target, the budget shrinks in
 * proportion; when it was below, it grows by 1/8 (at least {@value #STEP}). Never below {@value #MIN} (the strike
 * always progresses), never above the configured cap.
 *
 * <p>Time debt (whole columns): a stab column goes off in one tick (as the default stab does), which can take far
 * longer than the target. Every tick over the target adds its excess to a debt; every tick under it pays back the
 * spare time. The next whole column starts only once the debt is paid ({@link #atomicReady()}), so the average tick
 * time stays at the target while the shape goes down column by column.
 */
public final class StabBudget {

    public static final int MIN = 8;
    public static final int STEP = 8;
    public static final int START = 16; // a stab TNT can cost several ms: start low, grow while ticks stay fast

    private int current = START;
    private double debtMs;

    public int current() {
        return current;
    }

    /** Tick time (ms) still to pay back before the next whole column. */
    public double debtMs() {
        return debtMs;
    }

    /** True when the next whole (atomic) column may go off. */
    public boolean atomicReady() {
        return debtMs <= 0;
    }

    public void reset() {
        current = START;
        debtMs = 0;
    }

    /**
     * @param lastTickMs work time of the tick that just ended
     * @param targetMs   wanted tick time (0 = no adaptation: the cap alone limits, no time debt)
     * @param cap        configured most TNT per tick (0 = no cap)
     * @return the budget for the next tick (0 = unlimited)
     */
    public int update(double lastTickMs, int targetMs, int cap) {
        if (targetMs <= 0) {
            debtMs = 0;
            return cap;
        }
        debtMs = Math.max(0, debtMs + lastTickMs - targetMs);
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
