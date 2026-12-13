package com.toprakeker.unstableweapons.weapon.stab;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.StabHoleRule;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionBehavior;

/**
 * Stab Shot on a server where explosions keep blocks (Carpet explosionNoBlockDamage, a protection mod, ...).
 *
 * In vanilla every stab TNT digs out the blocks around it, so the next TNT of the column sees the player through
 * the hole and hits (and launches) them much harder. When the world keeps its blocks, this class remembers which
 * blocks each stab blast would have removed ("virtual air", only for the current tick, since every stab TNT
 * explodes in the tick after it is spawned) and the damage / knockback exposure of later stab blasts ignores those
 * blocks. Nothing is removed from the world and other explosions are untouched.
 */
public final class StabBlastSim {

    /** Virtual air per dimension; cleared at the end of every server tick. */
    private static final Map<RegistryKey<World>, LongOpenHashSet> VIRTUAL_AIR = new HashMap<>();

    /** A stab blast only predicts holes when a living entity is this close (blast reach 2*power + hole size). */
    private static final double EXTRA_REACH = 8.0;

    public static final boolean DEBUG = Boolean.getBoolean("toa.stabdebug");

    public static int holeCount(World world) {
        LongOpenHashSet set = holes(world);
        return set == null ? 0 : set.size();
    }

    private StabBlastSim() {
    }

    public static boolean isStab(Entity source) {
        return source != null && source.getCommandTags().contains(ArsenalIds.STAB_TAG);
    }

    public static void endTick() {
        if (!VIRTUAL_AIR.isEmpty()) VIRTUAL_AIR.clear(); // all stab TNT of a shot explode in the same tick
    }

    private static LongOpenHashSet holes(World world) {
        return VIRTUAL_AIR.get(world.getRegistryKey());
    }

    public static boolean anyHoles() {
        return !VIRTUAL_AIR.isEmpty();
    }

    public static boolean isHole(World world, BlockPos pos) {
        LongOpenHashSet set = holes(world);
        return set != null && set.contains(pos.asLong());
    }

    public static boolean hasHoles(World world) {
        LongOpenHashSet set = holes(world);
        return set != null && !set.isEmpty();
    }

    /** Is a living entity close enough that this blast's holes can matter for anyone's exposure? */
    public static boolean worthSimulating(ServerWorld world, Vec3d pos, float power) {
        double r = power * 2.0 + EXTRA_REACH;
        return !world.getEntitiesByClass(LivingEntity.class, new Box(pos.subtract(r, r, r), pos.add(r, r, r)),
                e -> !e.isSpectator()).isEmpty();
    }

    /**
     * The blocks this blast would destroy in a world that allows it: vanilla's 16x16x16 ray walk with the real blast
     * resistances, where earlier stab holes of this tick already count as air.
     */
    public static List<BlockPos> predictDestroyed(Explosion explosion, ServerWorld world, ExplosionBehavior behavior,
            Vec3d center, float power, Random random) {
        LongOpenHashSet holes = holes(world);
        LongOpenHashSet out = new LongOpenHashSet();
        BlockPos.Mutable p = new BlockPos.Mutable();
        for (int j = 0; j < 16; j++) {
            for (int k = 0; k < 16; k++) {
                for (int l = 0; l < 16; l++) {
                    if (j != 0 && j != 15 && k != 0 && k != 15 && l != 0 && l != 15) continue;
                    double dx = j / 15.0F * 2.0F - 1.0F;
                    double dy = k / 15.0F * 2.0F - 1.0F;
                    double dz = l / 15.0F * 2.0F - 1.0F;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= len;
                    dy /= len;
                    dz /= len;
                    float h = power * (0.7F + random.nextFloat() * 0.6F);
                    double x = center.x, y = center.y, z = center.z;
                    for (; h > 0.0F; h -= 0.22500001F) {
                        p.set(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z));
                        if (!world.isInBuildLimit(p)) break;
                        long key = p.asLong();
                        if (holes == null || !holes.contains(key)) {
                            BlockState state = world.getBlockState(p);
                            FluidState fluid = world.getFluidState(p);
                            Optional<Float> res = behavior.getBlastResistance(explosion, world, p, state, fluid);
                            if (res.isPresent()) h -= (res.get() + 0.3F) * 0.3F;
                            if (h > 0.0F && !state.isAir() && behavior.canDestroyBlock(explosion, world, p, state, h)) {
                                out.add(key);
                            }
                        }
                        x += dx * 0.3F;
                        y += dy * 0.3F;
                        z += dz * 0.3F;
                    }
                }
            }
        }
        List<BlockPos> list = new ArrayList<>(out.size());
        for (long key : out) list.add(BlockPos.fromLong(key));
        return list;
    }

    /** Remember predicted blocks the world kept as virtual air for the rest of this tick. */
    public static int addHoles(ServerWorld world, List<BlockPos> predicted) {
        LongOpenHashSet set = VIRTUAL_AIR.computeIfAbsent(world.getRegistryKey(), k -> new LongOpenHashSet());
        int added = 0;
        for (BlockPos pos : predicted) {
            if (!world.getBlockState(pos).isAir() && set.add(pos.asLong())) added++;
        }
        return added;
    }

    /** Did the explosion keep (most of) the blocks vanilla wanted to destroy? */
    public static boolean keptBlocks(ServerWorld world, List<BlockPos> vanillaList, List<BlockPos> predicted,
            boolean destroysBlocks) {
        int kept = 0;
        for (BlockPos pos : vanillaList) if (!world.getBlockState(pos).isAir()) kept++;
        return StabHoleRule.blocksKept(destroysBlocks, vanillaList.size(), kept, predicted.size());
    }

    /** {@code ExplosionImpl.calculateReceivedDamage} with this tick's stab holes treated as air. */
    public static float exposure(Vec3d center, Entity entity) {
        World world = entity.getEntityWorld();
        LongOpenHashSet holes = holes(world);
        Box box = entity.getBoundingBox();
        double d = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double e = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double f = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        double g = (1.0 - Math.floor(1.0 / d) * d) / 2.0;
        double h = (1.0 - Math.floor(1.0 / f) * f) / 2.0;
        if (d < 0.0 || e < 0.0 || f < 0.0) return 0.0F;
        int hits = 0, total = 0;
        for (double k = 0.0; k <= 1.0; k += d) {
            for (double l = 0.0; l <= 1.0; l += e) {
                for (double m = 0.0; m <= 1.0; m += f) {
                    Vec3d from = new Vec3d(MathHelper.lerp(k, box.minX, box.maxX) + g, MathHelper.lerp(l, box.minY, box.maxY),
                            MathHelper.lerp(m, box.minZ, box.maxZ) + h);
                    if (!blocked(world, holes, new RaycastContext(from, center, RaycastContext.ShapeType.COLLIDER,
                            RaycastContext.FluidHandling.NONE, entity))) hits++;
                    total++;
                }
            }
        }
        return (float) hits / total;
    }

    private static boolean blocked(World world, LongOpenHashSet holes, RaycastContext ctx) {
        Boolean hit = BlockView.raycast(ctx.getStart(), ctx.getEnd(), ctx, (c, pos) -> {
            if (holes != null && holes.contains(pos.asLong())) return null;
            BlockState state = world.getBlockState(pos);
            VoxelShape shape = c.getBlockShape(state, world, pos);
            BlockHitResult r = world.raycastBlock(c.getStart(), c.getEnd(), pos, shape, state);
            return r == null ? null : Boolean.TRUE;
        }, c -> Boolean.FALSE);
        return hit;
    }
}
