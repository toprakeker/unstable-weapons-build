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
        putAim(d, r);
    }

    static void putAim(NbtCompound d, ArmedRod r) {
        int[] a = r.aimBlock();
        if (a == null) return;
        d.putString(ArsenalIds.ITEM_AIM_DIM, r.aimDim());
        d.putInt(ArsenalIds.ITEM_AIM_X, a[0]);
        d.putInt(ArsenalIds.ITEM_AIM_Y, a[1]);
        d.putInt(ArsenalIds.ITEM_AIM_Z, a[2]);
    }

    static void clearBobber(NbtCompound d) {
        d.remove(ArsenalIds.ITEM_AIM_DIM);
        d.remove(ArsenalIds.ITEM_AIM_X);
        d.remove(ArsenalIds.ITEM_AIM_Y);
        d.remove(ArsenalIds.ITEM_AIM_Z);
        d.remove(ArsenalIds.ITEM_BOBBER_DIM);
        d.remove(ArsenalIds.ITEM_BOBBER_X);
        d.remove(ArsenalIds.ITEM_BOBBER_Y);
        d.remove(ArsenalIds.ITEM_BOBBER_Z);
    }
}
