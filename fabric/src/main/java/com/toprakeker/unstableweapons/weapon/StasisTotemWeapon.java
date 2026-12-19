package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;

/**
 * Stasis Totem (Orbital+): a totem linked to coordinates (item data stasis_x/y/z, /orbital link stasisTotem);
 * when it pops the holder is teleported there after the stasis delay. Debug fire / strike: the subject (or the
 * executing entity) goes to the linked coordinates or the command position.
 */
public final class StasisTotemWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.STASIS_TOTEM, ArsenalSchemas.STASIS, "Stasis Totem",
            WeaponInfo.ItemBase.TOTEM, WeaponInfo.Trigger.COMMAND);

    @Override
    public WeaponInfo info() {
        return INFO;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("delay");
    }

    @Override
    public FireResult fire(FireRequest req) {
        Entity e = WeaponSupport.subject(req);
        if (e == null) e = req.shooter();
        if (e == null) return FireResult.fail("stasis totem needs an entity to teleport (use as <entity>)");
        BlockPos dest = StasisWeapon.destination(req.itemData(), req.block());
        Entities.teleport(e, req.world(), dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, e.getYaw(), e.getPitch());
        return FireResult.ok(0, "teleported " + e.getName().getString() + " to " + dest.toShortString());
    }
}
