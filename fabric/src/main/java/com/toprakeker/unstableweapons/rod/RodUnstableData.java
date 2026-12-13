package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import net.minecraft.nbt.NbtCompound;

/** The armed bobber mirrored into the rod's item data (ArsenalState stays the source of truth). */
final class RodUnstableData {

    private RodUnstableData() {
    }

    static void putBobber(NbtCompound d, ArmedRod r) {
        d.putString(ArsenalIds.ITEM_BOBBER_DIM, r.dim());
        d.putDouble(ArsenalIds.ITEM_BOBBER_X, r.x());
        d.putDouble(ArsenalIds.ITEM_BOBBER_Y, r.y());
        d.putDouble(ArsenalIds.ITEM_BOBBER_Z, r.z());
    }

    static void clearBobber(NbtCompound d) {
        d.remove(ArsenalIds.ITEM_BOBBER_DIM);
        d.remove(ArsenalIds.ITEM_BOBBER_X);
        d.remove(ArsenalIds.ITEM_BOBBER_Y);
        d.remove(ArsenalIds.ITEM_BOBBER_Z);
    }
}
