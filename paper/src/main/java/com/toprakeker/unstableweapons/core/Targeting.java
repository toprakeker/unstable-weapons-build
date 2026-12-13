package com.toprakeker.unstableweapons.core;

import org.bukkit.FluidCollisionMode;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.RayTraceResult;

/** The block an entity is looking at. */
public final class Targeting {

    public static final double RANGE = 500.0;

    private Targeting() {
    }

    public static Block lookedAtBlock(LivingEntity viewer) {
        return lookedAtBlock(viewer, RANGE);
    }

    /** First block on the look ray within {@code range}; fluids and entities are ignored. Null when nothing is hit. */
    public static Block lookedAtBlock(LivingEntity viewer, double range) {
        RayTraceResult hit = viewer.rayTraceBlocks(range, FluidCollisionMode.NEVER);
        return hit == null ? null : hit.getHitBlock();
    }
}
