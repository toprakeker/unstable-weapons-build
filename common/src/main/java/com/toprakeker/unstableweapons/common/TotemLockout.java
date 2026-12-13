package com.toprakeker.unstableweapons.common;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * At most one totem every 0.5 s. The mod skips the vanilla damage cooldown so every stab TNT blast and every cannon skull counts, but once a
 * totem pops on an entity nothing may pop another one on it for the next 10 ticks, whatever the source:
 * <ul>
 *   <li>at the pop the entity's last damage is raised to the maximum and its hurt cooldown is kept at least at the
 *   vanilla value ({@link #holdTicks}), so vanilla itself rejects every hit for 10 ticks (the "bigger hit gets the
 *   difference" rule can no longer let a second hit through);</li>
 *   <li>the mod does not skip the cooldown of a locked entity ({@link #locked}).</li>
 * </ul>
 */
public final class TotemLockout {

    /** Length of the window after a pop: vanilla blocks new damage while the cooldown is above 10 of its 20 ticks. */
    public static final int TICKS = 10;

    /** Last damage written at a pop: every later hit is smaller, so vanilla rejects it while the cooldown runs. */
    public static final float LAST_DAMAGE = Float.MAX_VALUE;

    private static final Map<UUID, Long> UNTIL = new HashMap<>();
    private static long now;

    private TotemLockout() {
    }

    /** A totem just popped on this entity. */
    public static void popped(UUID id) {
        UNTIL.put(id, now + TICKS);
    }

    /** True while the cooldown must be left alone for this entity. */
    public static boolean locked(UUID id) {
        Long until = UNTIL.get(id);
        return until != null && now < until;
    }

    /**
     * Hurt cooldown to set at a pop. Vanilla rejects hits while the cooldown is above half its full length, so
     * {@code max / 2 + TICKS} keeps it rejecting for exactly {@link #TICKS} more ticks (20 with the vanilla length
     * of 20); a longer cooldown that is already running is kept.
     */
    public static int holdTicks(int current, int max) {
        return Math.max(current, max / 2 + TICKS);
    }

    /** Once per server tick. */
    public static void tick() {
        now++;
        if (!UNTIL.isEmpty()) UNTIL.values().removeIf(until -> until <= now);
    }

    public static int size() {
        return UNTIL.size();
    }

    public static void reset() {
        UNTIL.clear();
        now = 0;
    }
}
