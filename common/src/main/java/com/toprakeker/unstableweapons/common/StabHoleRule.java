package com.toprakeker.unstableweapons.common;

/** When does a stab blast count as "the world kept its blocks"? Pure logic, see StabBlastSim (Fabric). */
public final class StabHoleRule {

    private StabHoleRule() {
    }

    /**
     * @param destroysBlocks the explosion's destruction type is not KEEP
     * @param vanillaCount   blocks vanilla put on the destroy list
     * @param keptCount      how many of those are still non-air after the explosion
     * @param predictedCount blocks the stab simulation says a block-breaking blast would remove
     */
    public static boolean blocksKept(boolean destroysBlocks, int vanillaCount, int keptCount, int predictedCount) {
        if (predictedCount <= 0) return false; // nothing to simulate
        if (!destroysBlocks) return true;
        if (vanillaCount == 0) return true; // Carpet explosionNoBlockDamage: resistances forced to bedrock, empty list
        return keptCount * 2 > vanillaCount; // a protection mod / plugin cancelled most of the destruction
    }
}
