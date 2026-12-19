package com.toprakeker.unstableweapons.compat;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.DyeColor;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Wolves {

    private Wolves() {
    }

    public static void tame(WolfEntity wolf, PlayerEntity owner) {
        wolf.setTamedBy(owner);
    }

    public static void collar(WolfEntity wolf, DyeColor color) {
        wolf.setComponent(DataComponentTypes.WOLF_COLLAR, color);
    }
}
