package com.toprakeker.unstableweapons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.toprakeker.unstableweapons.weapon.stab.StabBlastSim;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionBehavior;
import net.minecraft.world.explosion.ExplosionImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stab Shot blasts in a world that keeps its blocks: damage and knockback exposure ignore the blocks earlier stab
 * blasts of the same tick would have dug out (see {@link StabBlastSim}). Only explosions of tovek_stab TNT.
 */
@Mixin(ExplosionImpl.class)
public abstract class ExplosionImplMixin {

    @Shadow @Final private ServerWorld world;
    @Shadow @Final private Entity entity;
    @Shadow @Final private float power;
    @Shadow @Final private Vec3d pos;
    @Shadow @Final private ExplosionBehavior behavior;
    @Shadow @Final private Explosion.DestructionType destructionType;

    @Unique private List<BlockPos> toa$predicted;

    @WrapOperation(method = "explode",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/explosion/ExplosionImpl;getBlocksToDestroy()Ljava/util/List;"))
    private List<BlockPos> toa$predictStabHoles(ExplosionImpl self, Operation<List<BlockPos>> original) {
        List<BlockPos> vanilla = original.call(self);
        toa$predicted = null;
        if (StabBlastSim.isStab(entity) && StabBlastSim.worthSimulating(world, pos, power)) {
            toa$predicted = StabBlastSim.predictDestroyed((Explosion) self, world, behavior, pos, power, world.random);
            toa$vanillaList = vanilla;
        }
        return vanilla;
    }

    @Unique private List<BlockPos> toa$vanillaList;

    @WrapOperation(method = "damageEntities",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/explosion/ExplosionImpl;calculateReceivedDamage(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/entity/Entity;)F"))
    private float toa$exposureThroughHoles(Vec3d center, Entity target, Operation<Float> original) {
        float h;
        if (StabBlastSim.isStab(entity) && StabBlastSim.hasHoles(world)) {
            h = StabBlastSim.exposure(center, target);
        } else {
            h = original.call(center, target);
        }
        if (StabBlastSim.DEBUG && StabBlastSim.isStab(entity) && target instanceof net.minecraft.entity.player.PlayerEntity) {
            com.toprakeker.unstableweapons.UnstableWeapons.LOG.info(String.format("stabdbg c=%.3f,%.3f,%.3f h=%.3f d=%.3f holes=%d",
                    center.x, center.y, center.z, h, Math.sqrt(target.squaredDistanceTo(center)), StabBlastSim.holeCount(world)));
        }
        return h;
    }

    @Inject(method = "explode", at = @At("RETURN"))
    private void toa$rememberHoles(CallbackInfoReturnable<Integer> cir) {
        List<BlockPos> predicted = toa$predicted;
        toa$predicted = null;
        if (predicted == null || predicted.isEmpty()) return;
        boolean destroys = destructionType != Explosion.DestructionType.KEEP;
        if (StabBlastSim.keptBlocks(world, toa$vanillaList, predicted, destroys)) {
            StabBlastSim.addHoles(world, predicted);
        }
        toa$vanillaList = null;
    }
}
