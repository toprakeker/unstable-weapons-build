package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.settings.Settings;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Everything a weapon needs to fire.
 *
 * @param world    dimension of the target
 * @param block    target block (the block in the crosshair / the command position; nuke and stab use its column)
 * @param point    exact target point; rods and commands give the centre of the block's top face
 * @param shooter  who fired (player, any entity through /execute as, or null for console / magazines)
 * @param settings the weapon system's settings with the item's overrides on top
 * @param itemData copy of the item's data compound (empty for commands)
 * @param source   what triggered the shot
 */
public record FireRequest(ServerWorld world, BlockPos block, Vec3d point, Entity shooter, Settings settings,
                          NbtCompound itemData, Source source) {

    public enum Source { ROD, ITEM, COMMAND, OTHER }

    public static Vec3d topCentre(BlockPos block) {
        return Vec3d.ofCenter(block).add(0, 0.5, 0);
    }

    public ServerPlayerEntity player() {
        return shooter instanceof ServerPlayerEntity p ? p : null;
    }

    public FireRequest withShooter(Entity newShooter) {
        return new FireRequest(world, block, point, newShooter, settings, itemData, source);
    }
}
