package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.pattern.StabColumn;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.util.Vector;

/** Turns pattern output (common TntSpawn / StabColumn) into primed TNT in a Bukkit world. */
public final class TntSpawner {

    private TntSpawner() {
    }

    /** @return TNT spawned in this tick (delayed ones are scheduled) */
    public static int spawn(World world, int x, int y, int z, List<TntSpawn> spawns, String tag) {
        int now = 0;
        for (TntSpawn s : spawns) {
            if (s.delayTicks() <= 0) {
                one(world, x, y, z, s, tag);
                now++;
            } else {
                Bukkit.getScheduler().runTaskLater(UnstableWeaponsPlugin.get(), () -> one(world, x, y, z, s, tag), s.delayTicks());
            }
        }
        return now;
    }

    private static void one(World world, int x, int y, int z, TntSpawn s, String tag) {
        world.spawn(new Location(world, x + 0.5 + s.dx(), y + s.dy(), z + 0.5 + s.dz()), TNTPrimed.class, t -> {
            t.setFuseTicks(s.fuse());
            t.setVelocity(new Vector(s.vx(), s.vy(), s.vz()));
            if (tag != null) t.addScoreboardTag(tag);
        });
    }

    /** TOS stab column walk (see the Fabric twin). @return TNT spawned */
    public static int stabColumn(World world, int tx, int tz, StabColumn col, Set<String> roofBlocks, int depth, String tag) {
        int count = 0, levels = 0;
        int x = tx + col.dx(), z = tz + col.dz();
        for (int y = world.getMaxHeight() - 1; y >= world.getMinHeight(); y--) {
            Material type = world.getBlockAt(x, y, z).getType();
            if (type.isAir()) continue;
            for (int i = 0; i < col.perBlock(); i++) {
                // vanilla constructor velocity (the small hop) is kept: it lifts the blast under a standing player's feet
                world.spawn(new Location(world, x + 0.5, y, z + 0.5), TNTPrimed.class, t -> {
                    t.setFuseTicks(0);
                    t.addScoreboardTag(tag);
                });
            }
            count += col.perBlock();
            levels++;
            if (!roofBlocks.isEmpty() && roofBlocks.contains(type.getKey().toString())) break;
            if (depth > 0 && levels >= depth) break;
        }
        return count;
    }
}
