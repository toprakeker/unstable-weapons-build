package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.pattern.StrikeIsolation;
import com.toprakeker.unstableweapons.weapon.StrikeMember;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Caches the strike id of a nuke TNT (its {@code uw_strike=} tag), asked once per explosion that reaches it. */
@Mixin(TntEntity.class)
public abstract class StrikeTntMixin implements StrikeMember {

    @Unique private int uw$strike = -1;

    @Override
    public int uw$strikeId() {
        if (uw$strike < 0) uw$strike = StrikeIsolation.idOf(((Entity) (Object) this).getCommandTags());
        return uw$strike;
    }
}
