package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/** Stasis (TOS): teleport to the linked coordinates (stasis_x/y/z on the item) or the target block column. */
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
        Entity e = req.shooter();
        if (e == null) return FireResult.fail("stasis needs an entity to teleport (use /execute as)");
        var d = req.itemData();
        int x = d.getInt(ArsenalIds.ITEM_STASIS_X, req.x());
        int y = d.getInt(ArsenalIds.ITEM_STASIS_Y, req.y());
        int z = d.getInt(ArsenalIds.ITEM_STASIS_Z, req.z());
        Location from = e.getLocation();
        e.teleport(new Location(req.world(), x + 0.5, y, z + 0.5, from.getYaw(), from.getPitch()));
        return FireResult.ok(0, "teleported " + e.getName() + " to " + x + ", " + y + ", " + z);
    }
}
