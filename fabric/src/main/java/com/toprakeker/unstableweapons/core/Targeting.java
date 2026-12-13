package com.toprakeker.unstableweapons.core;

import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

/** The block an entity is looking at. */
public final class Targeting {

    public static final double RANGE = 500.0;

    private Targeting() {
    }

    public static BlockPos lookedAtBlock(Entity viewer) {
        return lookedAtBlock(viewer, RANGE);
    }

    /** First block on the look ray within {@code range}; fluids and entities are ignored. Null when nothing is hit. */
    public static BlockPos lookedAtBlock(Entity viewer, double range) {
        HitResult hit = viewer.raycast(range, 1.0f, false);
        return hit.getType() == HitResult.Type.BLOCK ? ((BlockHitResult) hit).getBlockPos() : null;
    }
}
