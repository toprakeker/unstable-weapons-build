package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.pattern.NukeParams;
import com.toprakeker.unstableweapons.common.pattern.NukeType;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.world.World;

/** Orbital Strike Cannon, nuke mode. Shape from the "nuke.type" setting (pattern registry). */
public final class NukeWeapon implements Weapon {

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.NUKE;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("nuke.delay");
    }

    @Override
    public FireResult fire(FireRequest req) {
        Settings s = req.settings();
        if (!s.getBool("multi-dimensional") && req.world().getRegistryKey() != World.OVERWORLD) {
            return FireResult.fail("The orbital strike cannon only works in the Overworld");
        }
        NukeType type = Patterns.NUKES.getOrDefault(s.getString("nuke.type"));
        NukeParams p = new NukeParams(s.getInt("nuke.size"), s.getInt("nuke.height"), s.getInt("nuke.fuse"));
        List<TntSpawn> spawns = type.spawns(p, ThreadLocalRandom.current());
        int n = TntSpawner.spawn(req.world(), req.block(), spawns, ArsenalIds.NUKE_TAG);
        return FireResult.ok(n, "nuke " + type.id() + " size " + p.size() + ": " + spawns.size() + " TNT");
    }
}
