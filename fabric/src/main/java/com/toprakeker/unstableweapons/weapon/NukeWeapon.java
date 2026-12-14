package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.pattern.NukeParams;
import com.toprakeker.unstableweapons.common.pattern.NukeType;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.pattern.StrikeAudit;
import com.toprakeker.unstableweapons.common.pattern.StrikeIsolation;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import java.util.ArrayList;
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
        // every strike has its own id: its TNT ignore the blasts of other strikes (osc nuke isolateStrikes)
        int strike = StrikeIsolation.nextId();
        List<String> tags = explosionTags(s);
        if (s.getBool(StrikeIsolation.ISOLATE)) tags.add(StrikeIsolation.tag(strike));
        StrikeAudit audit = !s.getBool(StrikeIsolation.AUDIT) ? null : new StrikeAudit(strike,
                type.id() + " size " + p.size(), req.block().getX() + 0.5, req.block().getZ() + 0.5, spawns);
        int n = TntSpawner.spawn(req.world(), req.block(), spawns, ArsenalIds.NUKE_TAG, tags, audit);
        return FireResult.ok(n, "nuke " + type.id() + " size " + p.size() + ": " + spawns.size() + " TNT");
    }

    /** Command tags carrying the OSC explosion power / damage multiplier (none at the defaults). */
    static List<String> explosionTags(Settings s) {
        List<String> tags = new ArrayList<>(3);
        String p = OscPatternSettings.powerTag(s.getDouble(OscPatternSettings.POWER));
        String d = OscPatternSettings.damageTag(s.getDouble(OscPatternSettings.DAMAGE));
        if (p != null) tags.add(p);
        if (d != null) tags.add(d);
        return tags;
    }
}
