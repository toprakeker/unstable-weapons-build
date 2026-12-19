package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;

/**
 * Stasis (TOS): teleports the shooter to the middle of a block column, keeping the view direction. Destination:
 * the coordinates linked on the item (stasis_x/y/z, each may be missing = crosshair), else the target block. An unlinked
 * height on a solid target (the crosshair / strike block) means "stand on it": the first free block above.
 */
public final class StasisWeapon implements Weapon {

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.STASIS;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("delay");
    }

    @Override
    public FireResult fire(FireRequest req) {
        if (req.shooter() == null) return FireResult.fail("stasis needs an entity to teleport (use /execute as)");
        BlockPos dest = destination(req.itemData(), req.block());
        if (Nbt.integer(req.itemData(), ArsenalIds.ITEM_STASIS_Y).isEmpty()) {
            var world = req.world();
            for (int i = 0; i < 384 && !world.getBlockState(dest).getCollisionShape(world, dest).isEmpty(); i++) {
                dest = dest.up();
            }
        }
        var e = req.shooter();
        Entities.teleport(e, req.world(), dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, e.getYaw(), e.getPitch());
        return FireResult.ok(0, "teleported " + e.getName().getString() + " to " + dest.toShortString());
    }

    public static BlockPos destination(NbtCompound data, BlockPos lookedAt) {
        return new BlockPos(Nbt.integer(data, ArsenalIds.ITEM_STASIS_X).orElse(lookedAt.getX()),
                Nbt.integer(data, ArsenalIds.ITEM_STASIS_Y).orElse(lookedAt.getY()),
                Nbt.integer(data, ArsenalIds.ITEM_STASIS_Z).orElse(lookedAt.getZ()));
    }
}
