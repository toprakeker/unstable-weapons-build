package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.common.weapon.UuidList;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.HookMemory;
import com.toprakeker.unstableweapons.weapon.extra.ThornsMachines;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.Entity;

/**
 * Thorns Machine (Orbital+): continuous thorns damage on linked targets from anywhere: first hit {@code delay}
 * ticks after the trigger, then every {@code interval} ticks, until every target died (or {@code duration}).
 * Targets: the debug-fire subject; else the rod's linked players (item data thorns_targets, written by
 * /orbital link thorns); else what the reeled bobber hooked; else the nearest living entity at the target point.
 */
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
        if (subject != null) targets.add(subject.getUuid());
        if (targets.isEmpty()) {
            for (UuidList.Entry e : UuidList.parse(Nbt.string(req.itemData(), WeaponKeys.THORNS_TARGETS).orElse(""))) targets.add(e.id());
        }
        if (targets.isEmpty()) {
            UUID hooked = HookMemory.take(req.shooter(), req.world().getServer().getTicks());
            if (hooked != null) targets.add(hooked);
        }
        if (targets.isEmpty()) {
            Entity near = WeaponSupport.nearestLiving(req.world(), req.point(), 3.0, req.shooter());
            if (near != null) targets.add(near.getUuid());
        }
        if (targets.isEmpty()) return FireResult.fail("no thorns targets (link the rod to players first)");
        ThornsMachines.start(req.world().getServer(), req.shooter(), targets, req.settings(), req.block());
        return FireResult.ok(0, "thorns machine on " + targets.size() + " target(s)");
    }
}
