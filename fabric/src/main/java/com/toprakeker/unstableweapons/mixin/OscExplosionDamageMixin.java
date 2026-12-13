package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.world.explosion.ExplosionImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** OSC "explosion damage": entity damage of a nuke / stab TNT with a {@code uw_dmg=<m>} tag is multiplied by m. */
@Mixin(ExplosionImpl.class)
public abstract class OscExplosionDamageMixin {

    @Shadow @Final private Entity entity;

    @ModifyArg(method = "damageEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;damage(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;F)Z"),
            index = 2)
    private float uw$oscDamage(float amount) {
        if (entity == null) return amount;
        Set<String> tags = entity.getCommandTags();
        if (tags.isEmpty()) return amount;
        return amount * OscPatternSettings.tagValue(tags, OscPatternSettings.DAMAGE_TAG_PREFIX, 1f);
    }
}
