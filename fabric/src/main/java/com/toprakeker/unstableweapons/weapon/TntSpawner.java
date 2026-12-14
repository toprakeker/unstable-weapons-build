package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.pattern.StabColumn;
import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import com.toprakeker.unstableweapons.common.pattern.StrikeAudit;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import java.util.List;
import java.util.Set;
import net.minecraft.block.BlockState;
import net.minecraft.entity.TntEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Turns pattern output (common TntSpawn / StabColumn) into primed TNT in a Fabric world. */
public final class TntSpawner {

    private TntSpawner() {
    }

    /**
     * Spawns every TNT now or after its delayTicks; kicks are handed to {@link PatternRuntime}.
     * @param extraTags command tags besides {@code tag} (explosion power / damage), may be empty
     * @return TNT spawned in this tick
     */
    public static int spawn(ServerWorld world, BlockPos target, List<TntSpawn> spawns, String tag, List<String> extraTags) {
        return spawn(world, target, spawns, tag, extraTags, null);
    }

    /**
     * @param audit when not null, every TNT is followed until it is gone and one "strike audit" line is logged
     *              (only for patterns that spawn all their TNT at once)
     */
    public static int spawn(ServerWorld world, BlockPos target, List<TntSpawn> spawns, String tag, List<String> extraTags,
                            StrikeAudit audit) {
        int now = 0;
        boolean atOnce = true;
        for (TntSpawn s : spawns) atOnce &= s.delayTicks() <= 0;
        if (!atOnce) audit = null;
        TntEntity[] all = audit == null ? null : new TntEntity[spawns.size()];
        for (int i = 0; i < spawns.size(); i++) {
            TntSpawn s = spawns.get(i);
            if (s.delayTicks() <= 0) {
                TntEntity tnt = one(world, target, s, tag, extraTags, audit, i);
                if (all != null) all[i] = tnt;
                now++;
            } else {
                UnstableWeapons.get().scheduler().after(world.getServer(), s.delayTicks(),
                        () -> one(world, target, s, tag, extraTags, null, 0));
            }
        }
        if (audit != null) PatternRuntime.audit(audit, target, spawns, all);
        return now;
    }

    public static int spawn(ServerWorld world, BlockPos target, List<TntSpawn> spawns, String tag) {
        return spawn(world, target, spawns, tag, List.of());
    }

    private static TntEntity one(ServerWorld world, BlockPos t, TntSpawn s, String tag, List<String> extraTags,
                                 StrikeAudit audit, int index) {
        TntEntity tnt = new TntEntity(world, t.getX() + 0.5 + s.dx(), t.getY() + s.dy(), t.getZ() + 0.5 + s.dz(), null);
        tnt.setFuse(s.fuse());
        tnt.setVelocity(s.vx(), s.vy(), s.vz());
        if (tag != null) tnt.addCommandTag(tag);
        for (String x : extraTags) tnt.addCommandTag(x);
        world.spawnEntity(tnt);
        if (s.hasKick()) PatternRuntime.kick(tnt, s.fuse(), s.kickAge(), new Vec3d(s.kvx(), s.kvy(), s.kvz()), audit, index);
        return tnt;
    }

    /**
     * Tovek Orbital Strike's stab column walk: from the build limit down, every non-air block (with the vanilla hop
     * velocity, which lifts the blast under a standing player's feet), stopping after the first roof block or after
     * {@code depth} levels (0 = whole column). {@link #spawnLevel} puts {@code perBlock} instant TNT in one level.
     * The column point is (target centre + dx, dz), not snapped; the blocks walked are the ones under it.
     */
    public static final class Column implements StabQueue.Column {
        private final ServerWorld world;
        private final double x, z;
        private final StabColumn col;
        private final Set<String> roofBlocks;
        private final int depth;
        private final String tag;
        private final List<String> extraTags;
        private int[] snapshot;

        public Column(ServerWorld world, BlockPos target, StabColumn col, Set<String> roofBlocks, int depth, String tag,
                      List<String> extraTags) {
            this.world = world;
            this.x = target.getX() + 0.5 + col.dx();
            this.z = target.getZ() + 0.5 + col.dz();
            this.col = col;
            this.roofBlocks = roofBlocks;
            this.depth = depth;
            this.tag = tag;
            this.extraTags = extraTags;
        }

        /**
         * Walks the column now and keeps the result: a multi-column stab takes every column's levels when it fires,
         * so its depth counts from the untouched surface (otherwise each column would dig {@code depth} levels below
         * the holes of the columns before it). Columns in chunks that are not loaded at fire time are walked when they
         * run.
         */
        public Column snapshot() {
            // a column in a chunk that is not loaded yet is walked when it runs instead (it may be loaded by then)
            if (world.isChunkLoaded(MathHelper.floor(x) >> 4, MathHelper.floor(z) >> 4)) snapshot = walk();
            return this;
        }

        @Override
        public int[] levels() {
            return snapshot != null ? snapshot : walk();
        }

        private int[] walk() {
            int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return new int[0];
            BlockPos.Mutable pos = new BlockPos.Mutable(bx, 0, bz);
            int[] out = new int[16];
            int n = 0;
            for (int y = world.getTopYInclusive(); y >= world.getBottomY(); y--) {
                pos.setY(y);
                BlockState state = world.getBlockState(pos);
                if (state.isAir()) continue;
                if (n == out.length) out = java.util.Arrays.copyOf(out, n * 2);
                out[n++] = y;
                if (!roofBlocks.isEmpty() && roofBlocks.contains(Registries.BLOCK.getId(state.getBlock()).toString())) break;
                if (depth > 0 && n >= depth) break;
            }
            return java.util.Arrays.copyOf(out, n);
        }

        @Override
        public int spawn(int y) {
            BlockPos pos = BlockPos.ofFloored(x, y, z);
            // every level of the walk gets its TNT, even when a neighbouring column has blown it away meanwhile: each
            // column of a shaped stab is the column a default stab fires on the ground as it was at fire time
            if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) return 0;
            for (int i = 0; i < col.perBlock(); i++) {
                TntEntity hop = new TntEntity(world, x, y, z, null);
                hop.setFuse(0);
                hop.addCommandTag(tag);
                for (String t : extraTags) hop.addCommandTag(t);
                world.spawnEntity(hop);
            }
            return col.perBlock();
        }

        @Override
        public int perBlock() {
            return col.perBlock();
        }

        /** Walks and spawns the whole column now. @return TNT spawned */
        public int runNow() {
            int n = 0;
            for (int y : levels()) n += spawn(y);
            return n;
        }
    }
}
