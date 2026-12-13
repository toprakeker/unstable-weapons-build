package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.pattern.StabColumn;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import java.util.List;
import java.util.Set;
import net.minecraft.block.BlockState;
import net.minecraft.entity.TntEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Turns pattern output (common TntSpawn / StabColumn) into primed TNT in a Fabric world. */
public final class TntSpawner {

    private TntSpawner() {
    }

    /** Spawns every TNT now or after its delayTicks. @return TNT spawned in this tick */
    public static int spawn(ServerWorld world, BlockPos target, List<TntSpawn> spawns, String tag) {
        int now = 0;
        for (TntSpawn s : spawns) {
            if (s.delayTicks() <= 0) {
                one(world, target, s, tag);
                now++;
            } else {
                UnstableWeapons.get().scheduler().after(world.getServer(), s.delayTicks(), () -> one(world, target, s, tag));
            }
        }
        return now;
    }

    private static void one(ServerWorld world, BlockPos t, TntSpawn s, String tag) {
        TntEntity tnt = new TntEntity(world, t.getX() + 0.5 + s.dx(), t.getY() + s.dy(), t.getZ() + 0.5 + s.dz(), null);
        tnt.setFuse(s.fuse());
        tnt.setVelocity(s.vx(), s.vy(), s.vz());
        if (tag != null) tnt.addCommandTag(tag);
        world.spawnEntity(tnt);
    }

    /**
     * Tovek Orbital Strike's stab column walk: from the build limit down, {@code perBlock} instant TNT in every non-air
     * block (with the vanilla hop velocity, which lifts the blast under a standing player's feet), stopping after
     * the first roof block or after {@code depth} levels (0 = whole column).
     * @return TNT spawned
     */
    public static int stabColumn(ServerWorld world, BlockPos target, StabColumn col, Set<String> roofBlocks, int depth,
                                 String tag) {
        int count = 0, levels = 0;
        int x = target.getX() + col.dx(), z = target.getZ() + col.dz();
        BlockPos.Mutable pos = new BlockPos.Mutable(x, 0, z);
        for (int y = world.getTopYInclusive(); y >= world.getBottomY(); y--) {
            pos.setY(y);
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) continue;
            for (int i = 0; i < col.perBlock(); i++) {
                TntEntity hop = new TntEntity(world, x + 0.5, y, z + 0.5, null);
                hop.setFuse(0);
                hop.addCommandTag(tag);
                world.spawnEntity(hop);
            }
            count += col.perBlock();
            levels++;
            if (!roofBlocks.isEmpty() && roofBlocks.contains(Registries.BLOCK.getId(state.getBlock()).toString())) break;
            if (depth > 0 && levels >= depth) break;
        }
        return count;
    }
}
