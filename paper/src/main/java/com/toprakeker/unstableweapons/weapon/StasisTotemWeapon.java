package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/** Stasis Totem (Paper twin): the holder goes to the totem's linked coordinates when it pops. */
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
        var d = req.itemData();
        int x = d == null ? req.x() : d.getInt(ArsenalIds.ITEM_STASIS_X, req.x());
        int y = d == null ? req.y() : d.getInt(ArsenalIds.ITEM_STASIS_Y, req.y());
        int z = d == null ? req.z() : d.getInt(ArsenalIds.ITEM_STASIS_Z, req.z());
        Location from = e.getLocation();
        e.teleport(new Location(req.world(), x + 0.5, y, z + 0.5, from.getYaw(), from.getPitch()));
        return FireResult.ok(0, "teleported " + e.getName() + " to " + x + ", " + y + ", " + z);
    }
}
