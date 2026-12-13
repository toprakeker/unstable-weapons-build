package com.toprakeker.unstableweapons.mixin.global;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.toprakeker.unstableweapons.global.PerformanceMode;
import java.util.function.BiConsumer;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Performance mode: blocks blown up by orbital TNT / skulls drop nothing (the block still breaks / ignites). */
@Mixin(ExplosionImpl.class)
public abstract class PerformanceExplosionMixin {

    private static final BiConsumer<ItemStack, BlockPos> UW_NO_DROPS = (stack, pos) -> { };

    @Shadow @Final private Entity entity;

    @WrapOperation(method = "destroyBlocks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/block/BlockState;onExploded(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/explosion/Explosion;Ljava/util/function/BiConsumer;)V"))
    private void uw$performanceNoDrops(BlockState state, ServerWorld world, BlockPos pos, Explosion explosion,
                                      BiConsumer<ItemStack, BlockPos> drops, Operation<Void> original) {
        original.call(state, world, pos, explosion, PerformanceMode.suppressDrops(entity) ? UW_NO_DROPS : drops);
    }
}
