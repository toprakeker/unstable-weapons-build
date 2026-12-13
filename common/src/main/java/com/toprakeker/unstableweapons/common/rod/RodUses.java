package com.toprakeker.unstableweapons.common.rod;

/**
 * Rod durability = number of shots (setting "durability &lt;weapon&gt;", 1-64, default 1). Infinite rods never
 * break. The damage bar shows the uses left: damage = maxDamage - uses (one use left = red sliver, like TOS).
 */
public final class RodUses {

    public static final int MIN = 1;
    public static final int MAX = 64;
    public static final int DEFAULT = 1;

    /** After a shot: uses left and whether the rod breaks now. */
    public record AfterFire(int left, boolean broken) {
    }

    private RodUses() {
    }

    public static int clamp(int uses) {
        return Math.max(MIN, Math.min(MAX, uses));
    }

    public static AfterFire afterFire(int left, boolean infinite) {
        if (infinite) return new AfterFire(Math.max(left, 1), false);
        int now = Math.max(0, left - 1);
        return new AfterFire(now, now <= 0);
    }

    /** Item damage for the bar (vanilla fishing rod max damage is 64). */
    public static int damage(int left, boolean infinite, int maxDamage) {
        if (infinite) return 0;
        int l = Math.max(1, Math.min(maxDamage, left));
        return Math.max(0, maxDamage - l);
    }
}
