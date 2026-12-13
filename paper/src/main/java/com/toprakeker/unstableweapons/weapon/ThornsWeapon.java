package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.weapon.UuidList;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.HookMemory;
import com.toprakeker.unstableweapons.weapon.extra.ThornsMachines;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Entity;

/** Thorns Machine (Paper twin): continuous thorns damage on the linked targets. */
public final class ThornsWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.THORNS, WeaponKeys.SYS_THORNS, "Thorns Machine",
            WeaponInfo.ItemBase.FISHING_ROD, WeaponInfo.Trigger.REEL);

    @Override
    public WeaponInfo info() {
        return INFO;
    }

    @Override
    public FireResult fire(FireRequest req) {
        List<UUID> targets = new ArrayList<>();
        Entity subject = WeaponSupport.subject(req);
        if (subject != null) targets.add(subject.getUniqueId());
        if (targets.isEmpty() && req.itemData() != null) {
            for (UuidList.Entry e : UuidList.parse(req.itemData().getString(WeaponKeys.THORNS_TARGETS))) targets.add(e.id());
        }
        if (targets.isEmpty()) {
            UUID hooked = HookMemory.take(req.shooter());
            if (hooked != null) targets.add(hooked);
        }
        if (targets.isEmpty()) {
            Entity near = WeaponSupport.nearestLiving(req.point().toLocation(req.world()), 3.0, req.shooter());
            if (near != null) targets.add(near.getUniqueId());
        }
        if (targets.isEmpty()) return FireResult.fail("no thorns targets (link the rod to players first)");
        ThornsMachines.start(req.shooter(), targets, req.settings(), req.x(), req.y(), req.z());
        return FireResult.ok(0, "thorns machine on " + targets.size() + " target(s)");
    }
}
