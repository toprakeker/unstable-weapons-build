package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeapons;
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
import net.minecraft.world.World;

/** Orbital Strike Cannon, stab mode. Columns from the "stab.type" setting (pattern registry). */
public final class StabWeapon implements Weapon {

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.STAB;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("stab.delay");
    }

    /** "minecraft:obsidian, crying_obsidian" -> ids with namespace. */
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
        if (!s.getBool("multi-dimensional") && req.world().getRegistryKey() != World.OVERWORLD) {
            return FireResult.fail("The orbital strike cannon only works in the Overworld");
        }
        StabType type = Patterns.STABS.getOrDefault(s.getString("stab.type"));
        StabParams p = new StabParams(s.getInt("stab.tntPerBlock"), s.getInt("stab.depth"));
        Set<String> roof = roofSet(s.getString("stab.roofBlocks"));
        int now = 0, columns = 0;
        for (StabColumn col : type.columns(p)) {
            columns++;
            if (col.delayTicks() <= 0) {
                now += TntSpawner.stabColumn(req.world(), req.block(), col, roof, p.depth(), ArsenalIds.STAB_TAG);
            } else {
                UnstableWeapons.get().scheduler().after(req.world().getServer(), col.delayTicks(),
                        () -> TntSpawner.stabColumn(req.world(), req.block(), col, roof, p.depth(), ArsenalIds.STAB_TAG));
            }
        }
        return FireResult.ok(now, "stab " + type.id() + ": " + columns + " column(s), " + now + " TNT now");
    }
}
