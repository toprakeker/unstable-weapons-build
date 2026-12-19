package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import com.toprakeker.unstableweapons.common.pattern.StabColumn;
import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import com.toprakeker.unstableweapons.common.pattern.StrikeAudit;
import com.toprakeker.unstableweapons.common.pattern.StrikeIsolation;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import java.util.Arrays;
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

    /**
     * Spawns every TNT now or after its delayTicks; kicks are handed to {@link PatternRuntime}.
     * @param extraTags scoreboard tags besides {@code tag} (explosion power / damage), may be empty
     * @return TNT spawned in this tick
     */
    public static int spawn(World world, int x, int y, int z, List<TntSpawn> spawns, String tag, List<String> extraTags) {
        return spawn(world, x, y, z, spawns, tag, extraTags, null);
    }

    /**
     * @param audit when not null, every TNT is followed until it is gone and one "strike audit" line is logged
     *              (only for patterns that spawn all their TNT at once)
     */
    public static int spawn(World world, int x, int y, int z, List<TntSpawn> spawns, String tag, List<String> extraTags,
                            StrikeAudit audit) {
        int now = 0;
        boolean atOnce = true;
        for (TntSpawn s : spawns) atOnce &= s.delayTicks() <= 0;
        final StrikeAudit au = atOnce ? audit : null;
        TNTPrimed[] all = au == null ? null : new TNTPrimed[spawns.size()];
        for (int i = 0; i < spawns.size(); i++) {
            TntSpawn s = spawns.get(i);
            if (s.delayTicks() <= 0) {
                TNTPrimed tnt = one(world, x, y, z, s, tag, extraTags, au, i);
                if (all != null) all[i] = tnt;
                now++;
            } else {
                Bukkit.getScheduler().runTaskLater(UnstableWeaponsPlugin.get(),
                        () -> one(world, x, y, z, s, tag, extraTags, null, 0), s.delayTicks());
            }
        }
        PatternRuntime.strikeSpawned(StrikeIsolation.idOf(extraTags), now);
        if (au != null) PatternRuntime.audit(au, x, y, z, spawns, all);
        return now;
    }

    public static int spawn(World world, int x, int y, int z, List<TntSpawn> spawns, String tag) {
        return spawn(world, x, y, z, spawns, tag, List.of());
    }

    private static TNTPrimed one(World world, int x, int y, int z, TntSpawn s, String tag, List<String> extraTags,
                                 StrikeAudit audit, int index) {
        TNTPrimed tnt = Compat.spawn(world, new Location(world, x + 0.5 + s.dx(), y + s.dy(), z + 0.5 + s.dz()), TNTPrimed.class, t -> {
            t.setFuseTicks(s.fuse());
            t.setVelocity(new Vector(s.vx(), s.vy(), s.vz()));
            if (tag != null) t.addScoreboardTag(tag);
            tag(t, extraTags);
        });
        if (s.hasKick()) PatternRuntime.kick(tnt, s.fuse(), s.kickAge(), new Vector(s.kvx(), s.kvy(), s.kvz()), audit, index);
        return tnt;
    }

    /** Extra tags + the explosion power from a {@code uw_power=} tag (Bukkit: the TNT's yield). */
    static void tag(TNTPrimed t, List<String> extraTags) {
        for (String x : extraTags) {
            t.addScoreboardTag(x);
            if (x.startsWith(OscPatternSettings.POWER_TAG_PREFIX)) {
                t.setYield(OscPatternSettings.tagValue(List.of(x), OscPatternSettings.POWER_TAG_PREFIX, t.getYield()));
            }
        }
    }

    /** TOS stab column walk (see the Fabric twin); the column point is (target centre + dx, dz), not snapped. */
    public static final class Column implements StabQueue.Column {
        private final World world;
        private final double x, z;
        private final StabColumn col;
        private final Set<String> roofBlocks;
        private final int depth;
        private final String tag;
        private final List<String> extraTags;
        private int[] snapshot;

        public Column(World world, int tx, int tz, StabColumn col, Set<String> roofBlocks, int depth, String tag,
                      List<String> extraTags) {
            this.world = world;
            this.x = tx + 0.5 + col.dx();
            this.z = tz + 0.5 + col.dz();
            this.col = col;
            this.roofBlocks = roofBlocks;
            this.depth = depth;
            this.tag = tag;
            this.extraTags = extraTags;
        }

        /** Walks the column now and keeps the result (see the Fabric twin). */
        public Column snapshot() {
            // a column in a chunk that is not loaded yet is walked when it runs instead (it may be loaded by then)
            if (world.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)) snapshot = walk();
            return this;
        }

        @Override
        public int[] levels() {
            return snapshot != null ? snapshot : walk();
        }

        private int[] walk() {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return new int[0];
            int[] out = new int[16];
            int n = 0;
            for (int y = world.getMaxHeight() - 1; y >= world.getMinHeight(); y--) {
                Material type = world.getBlockAt(bx, y, bz).getType();
                if (type.isAir()) continue;
                if (n == out.length) out = Arrays.copyOf(out, n * 2);
                out[n++] = y;
                if (!roofBlocks.isEmpty() && roofBlocks.contains(type.getKey().toString())) break;
                if (depth > 0 && n >= depth) break;
            }
            return Arrays.copyOf(out, n);
        }

        @Override
        public int spawn(int y) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            // every level of the walk gets its TNT, even when a neighbouring column has blown it away meanwhile: each
            // column of a shaped stab is the column a default stab fires on the ground as it was at fire time
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return 0;
            for (int i = 0; i < col.perBlock(); i++) {
                // vanilla constructor velocity (the small hop) is kept: it lifts the blast under a standing player's feet
                Compat.spawn(world, new Location(world, x, y, z), TNTPrimed.class, t -> {
                    t.setFuseTicks(0);
                    t.addScoreboardTag(tag);
                    tag(t, extraTags);
                });
            }
            return col.perBlock();
        }

        @Override
        public int perBlock() {
            return col.perBlock();
        }

        public int runNow() {
            int n = 0;
            for (int y : levels()) n += spawn(y);
            return n;
        }
    }
}
