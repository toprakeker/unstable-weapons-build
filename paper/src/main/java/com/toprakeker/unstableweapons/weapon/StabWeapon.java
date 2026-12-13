package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.pattern.StabColumn;
import com.toprakeker.unstableweapons.common.pattern.StabParams;
import com.toprakeker.unstableweapons.common.pattern.StabType;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.World;

public final class StabWeapon implements Weapon {

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.STAB;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("stab.delay");
    }

    public static Set<String> roofSet(String csv) {
        Set<String> out = new HashSet<>();
        for (String id : csv.split(",")) {
            String t = id.trim();
            if (!t.isEmpty()) out.add(t.contains(":") ? t : "minecraft:" + t);
        }
        return out;
    }

    @Override
    public FireResult fire(FireRequest req) {
        Settings s = req.settings();
        if (!s.getBool("multi-dimensional") && req.world().getEnvironment() != World.Environment.NORMAL) {
            return FireResult.fail("The orbital strike cannon only works in the Overworld");
        }
        StabType type = Patterns.STABS.getOrDefault(s.getString("stab.type"));
        StabParams p = new StabParams(s.getInt("stab.tntPerBlock"), s.getInt("stab.depth"));
        Set<String> roof = roofSet(s.getString("stab.roofBlocks"));
        int now = 0, columns = 0;
        for (StabColumn col : type.columns(p)) {
            columns++;
            if (col.delayTicks() <= 0) {
                now += TntSpawner.stabColumn(req.world(), req.x(), req.z(), col, roof, p.depth(), ArsenalIds.STAB_TAG);
            } else {
                Bukkit.getScheduler().runTaskLater(UnstableWeaponsPlugin.get(), () -> TntSpawner.stabColumn(req.world(),
                        req.x(), req.z(), col, roof, p.depth(), ArsenalIds.STAB_TAG), col.delayTicks());
            }
        }
        return FireResult.ok(now, "stab " + type.id() + ": " + columns + " column(s), " + now + " TNT now");
    }
}
