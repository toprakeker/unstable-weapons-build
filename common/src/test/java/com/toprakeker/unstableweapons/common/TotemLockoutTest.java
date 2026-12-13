package com.toprakeker.unstableweapons.common;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotemLockoutTest {

    @BeforeEach
    void clean() {
        TotemLockout.reset();
    }

    @Test
    void locksForExactlyTenTicksAfterAPop() {
        UUID a = UUID.randomUUID();
        assertFalse(TotemLockout.locked(a));
        TotemLockout.popped(a);
        for (int t = 0; t < TotemLockout.TICKS; t++) {
            assertTrue(TotemLockout.locked(a), "tick " + t);
            TotemLockout.tick();
        }
        assertFalse(TotemLockout.locked(a));
        assertEquals(0, TotemLockout.size(), "expired entries are removed");
    }

    @Test
    void perEntityAndRestartsOnANewPop() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        TotemLockout.popped(a);
        assertFalse(TotemLockout.locked(b));
        for (int t = 0; t < 5; t++) TotemLockout.tick();
        TotemLockout.popped(a);
        for (int t = 0; t < 9; t++) TotemLockout.tick();
        assertTrue(TotemLockout.locked(a));
        TotemLockout.tick();
        assertFalse(TotemLockout.locked(a));
    }

    /** Vanilla rejects a hit while cooldown > max / 2: the held cooldown must reject for exactly TICKS ticks. */
    @Test
    void heldCooldownRejectsForExactlyTheWindow() {
        for (int max : new int[] {20, 10, 0, 40}) {
            int cd = TotemLockout.holdTicks(0, max);
            int rejected = 0;
            while (cd > max / 2) {
                rejected++;
                cd--;
            }
            assertEquals(TotemLockout.TICKS, rejected, "max " + max);
        }
        assertEquals(20, TotemLockout.holdTicks(0, 20));
        assertEquals(20, TotemLockout.holdTicks(13, 20), "a difference-hit pop gets the full window again");
        assertEquals(25, TotemLockout.holdTicks(25, 20), "a longer running cooldown is kept");
    }

    @Test
    void lastDamageBeatsEveryHit() {
        assertTrue(Float.MAX_VALUE >= TotemLockout.LAST_DAMAGE);
        assertFalse(1.0e30f > TotemLockout.LAST_DAMAGE, "vanilla: amount <= lastDamage is rejected");
    }
}
