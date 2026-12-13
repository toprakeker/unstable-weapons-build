package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Orbital deaths never name a player: railgun "X was shot by an arrow" (TOS), cannon skull hit "X was shot by a
 * skull" and cannon skull blast "X blew up" (Wither Cannon).
 */
@Mixin(DamageSource.class)
public abstract class DamageSourceMixin {

    @Shadow
    public abstract Entity getSource();

    @Inject(method = "getDeathMessage", at = @At("HEAD"), cancellable = true)
    private void toa$anonymous(LivingEntity killed, CallbackInfoReturnable<Text> cir) {
        Entity direct = getSource();
        if (direct == null) return;
        String name = killed.getName().getString();
        if (direct.getCommandTags().contains(ArsenalIds.RAILGUN_TAG)) {
            cir.setReturnValue(Text.literal(name + " was shot by an arrow"));
        } else if (WitherCannonAccess.isCannonSkull(direct)) {
            boolean explosion = ((DamageSource) (Object) this).isIn(DamageTypeTags.IS_EXPLOSION);
            cir.setReturnValue(Text.literal(name + (explosion ? " blew up" : " was shot by a skull")));
        }
    }
}
