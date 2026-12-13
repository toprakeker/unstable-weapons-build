package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import java.util.Set;
import net.minecraft.entity.TntEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * OSC "explosion power": a nuke / stab TNT carrying a {@code uw_power=<p>} tag explodes with power p. The TNT's own
 * explosionPower field stays 4 (as observed on Orbital+); only the explosion changes.
 */
@Mixin(TntEntity.class)
public abstract class OscTntPowerMixin {

    @ModifyArg(method = "explode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;createExplosion(Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/damage/DamageSource;Lnet/minecraft/world/explosion/ExplosionBehavior;DDDFZLnet/minecraft/world/World$ExplosionSourceType;)V"),
            index = 6)
    private float uw$oscPower(float power) {
        Set<String> tags = ((TntEntity) (Object) this).getCommandTags();
        if (tags.isEmpty()) return power;
        return OscPatternSettings.tagValue(tags, OscPatternSettings.POWER_TAG_PREFIX, power);
    }
}
