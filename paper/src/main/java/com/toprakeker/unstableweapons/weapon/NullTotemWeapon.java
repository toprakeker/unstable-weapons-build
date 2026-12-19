package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.UuidList;
import com.toprakeker.unstableweapons.common.weapon.VoidRule;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

/** Totem of Null (Paper twin): tagged players go to the void after the delay, pushed by wind charges. */
public final class NullTotemWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.NULL_TOTEM, WeaponKeys.SYS_NULL_TOTEM, "Totem of Null",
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
        List<Entity> victims = new ArrayList<>();
        Entity subject = WeaponSupport.subject(req);
        if (subject != null) victims.add(subject);
        else {
            String totem = req.itemData() == null ? null : req.itemData().getString(ArsenalIds.ITEM_UUID);
            String tags = totem == null ? null : UnstableWeaponsPlugin.get().state().section(ArsenalState.SECTION_NULL_TOTEMS).getString(totem);
            String linked = req.itemData() == null ? null : req.itemData().getString(WeaponKeys.THORNS_TARGETS);
            String all = (tags == null ? "" : tags) + "," + (linked == null ? "" : linked);
            for (UuidList.Entry e : UuidList.parse(all)) {
                Entity v = WeaponSupport.entity(e.id());
                if (v != null && v.isValid() && !v.isDead()) victims.add(v);
            }
        }
        if (victims.isEmpty()) return FireResult.ok(0, "no tagged player online");
        int charges = req.settings().getInt("windCharges");
        int depth = MafiaWeapon.configuredDepth();
        List<String> names = new ArrayList<>();
        int spawned = 0;
        for (Entity v : victims) {
            Location at = v.getLocation();
            names.add(MafiaWeapon.sendToVoid(v, depth));
            spawned += windCharges(at.getWorld(), at.getX(), at.getZ(), charges);
        }
        return FireResult.ok(spawned, String.join(", ", names) + " sent to the void, " + spawned + " wind charges");
    }

    static int windCharges(World world, double x, double z, int count) {
        Class<? extends Fireball> type = Compat.entityClass("BreezeWindCharge", Fireball.class); // 1.20.5+
        if (type == null) return 0;
        double y = world.getMinHeight() - 1;
        int n = 0;
        for (double[] o : VoidRule.windChargeOffsets(count, ThreadLocalRandom.current())) {
            Fireball c;
            try {
                c = Compat.spawn(world, new Location(world, x + o[0], y, z + o[2]), type, wc -> {
                    Compat.stopAcceleration(wc);
                    wc.setVelocity(new Vector(0, VoidRule.WIND_CHARGE_VY, 0));
                    wc.addScoreboardTag(WeaponKeys.NULL_CHARGE_TAG);
                });
            } catch (IllegalArgumentException notEnabled) {
                return n; // 1.20.5 / 1.20.6: wind charges are an experimental feature, off unless the world enables it
            }
            if (c.isValid()) n++;
        }
        return n;
    }
}
