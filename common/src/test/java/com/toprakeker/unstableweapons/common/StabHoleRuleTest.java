package com.toprakeker.unstableweapons.common;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StabHoleRuleTest {

    @Test
    void realBlockDamageNeedsNoSimulation() {
        assertFalse(StabHoleRule.blocksKept(true, 40, 0, 38));
        assertFalse(StabHoleRule.blocksKept(true, 40, 10, 38));
    }

    @Test
    void carpetNoBlockDamageEmptiesTheList() {
        assertTrue(StabHoleRule.blocksKept(true, 0, 0, 38));
    }

    @Test
    void keepDestructionTypeOrCancelledBlastIsSimulated() {
        assertTrue(StabHoleRule.blocksKept(false, 40, 40, 38));
        assertTrue(StabHoleRule.blocksKept(true, 40, 40, 38));
    }

    @Test
    void blastInOpenAirHasNothingToSimulate() {
        assertFalse(StabHoleRule.blocksKept(true, 0, 0, 0));
        assertFalse(StabHoleRule.blocksKept(false, 0, 0, 0));
    }
}
