package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.pattern.StabColumn;
import com.toprakeker.unstableweapons.common.pattern.StabParams;
import com.toprakeker.unstableweapons.common.pattern.StabType;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import java.util.HashSet;
import java.util.List;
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
        StabParams p = new StabParams(s.getInt("stab.tntPerBlock"), s.getInt(OscPatternSettings.STAB_SHAPE_TNT_PER_BLOCK),
                s.getInt("stab.depth"), s.getInt(OscPatternSettings.STAB_COLUMN_INTERVAL),
                s.getInt(OscPatternSettings.STAB_COLUMNS_PER_TICK));
        Set<String> roof = roofSet(s.getString("stab.roofBlocks"));
        List<String> tags = NukeWeapon.explosionTags(s);
        List<StabColumn> cols = type.columns(p);
        PatternRuntime.ensureStarted();
        int now = 0;
        if (cols.size() == 1 && cols.get(0).delayTicks() <= 0) {
            // the TOS stab: the whole column in this very tick
            now = new TntSpawner.Column(req.world(), req.x(), req.z(), cols.get(0), roof, p.depth(), ArsenalIds.STAB_TAG, tags).runNow();
        } else {
            // multi-column: stab.columnsPerTick whole columns every stab.columnInterval ticks; each column goes off in
            // one tick like the default stab (never split), paced by the queue (time debt over stab.targetMspt)
            StabQueue q = PatternRuntime.stabQueue(s.getInt(OscPatternSettings.STAB_TNT_PER_TICK),
                    s.getInt(OscPatternSettings.STAB_TARGET_MSPT));
            long t = Bukkit.getCurrentTick();
            for (StabColumn col : cols) {
                // the queue runs at the start of a tick: +1 so column 0 does not wait a tick less than on Fabric
                q.add(t + 1 + col.delayTicks(), new TntSpawner.Column(req.world(), req.x(), req.z(), col, roof, p.depth(),
                        ArsenalIds.STAB_TAG, tags).snapshot(), s.getInt(OscPatternSettings.STAB_TNT_PER_TICK), true);
            }
        }
        int columns = cols.size();
        return FireResult.ok(now, "stab " + type.id() + ": " + columns + " column(s), " + now + " TNT now");
    }
}
