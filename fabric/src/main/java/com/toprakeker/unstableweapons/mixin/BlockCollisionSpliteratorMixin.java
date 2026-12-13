package com.toprakeker.unstableweapons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.toprakeker.unstableweapons.weapon.stab.StabBlastSim;
import net.minecraft.block.BlockState;
import net.minecraft.block.EntityShapeContext;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockCollisionSpliterator;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Stab TNT moves through this tick's simulated stab holes like it would through the real dug-out shaft. */
@Mixin(BlockCollisionSpliterator.class)
public abstract class BlockCollisionSpliteratorMixin {

    @Shadow @Final private ShapeContext context;

    @WrapOperation(method = "computeNext",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/BlockView;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockState;"))
    private BlockState toa$stabHolesAreAir(BlockView view, BlockPos pos, Operation<BlockState> original) {
        if (StabBlastSim.anyHoles() && context instanceof EntityShapeContext esc
                && StabBlastSim.isStab(esc.getEntity()) && StabBlastSim.isHole(esc.getEntity().getEntityWorld(), pos)) {
            return net.minecraft.block.Blocks.AIR.getDefaultState();
        }
        return original.call(view, pos);
    }
}
