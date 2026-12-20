package com.toprakeker.unstableweapons.modern;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.compat.DamageApi;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.tag.DamageTypeTags;

/** Loaded by Compat only when org.bukkit.damage exists (Paper 1.20.4+). */
public final class DamageApiImpl implements DamageApi {

    /** org.bukkit.tag.DamageTypeTags: 1.21.3+. */
    private static final boolean TAGS = Compat.present("org.bukkit.tag.DamageTypeTags");

    @Override
    public void thorns(LivingEntity target, double amount, Entity attacker) {
        DamageSource src = attacker != null
                ? DamageSource.builder(DamageType.THORNS).withCausingEntity(attacker).withDirectEntity(attacker).build()
                : DamageSource.builder(DamageType.MAGIC).build();
        target.damage(amount, src);
    }

    @Override
    public void sonicBoom(LivingEntity target, double amount, Entity shooter) {
        DamageSource.Builder b = DamageSource.builder(DamageType.SONIC_BOOM);
        if (shooter != null) b = b.withCausingEntity(shooter).withDirectEntity(shooter);
        target.damage(amount, b.build());
    }

    @Override
    public void explosion(LivingEntity target, double amount) {
        target.damage(amount, DamageSource.builder(DamageType.EXPLOSION).build());
    }

    @Override
    public boolean bypassesInvulnerability(EntityDamageEvent event) {
        DamageType type = event.getDamageSource().getDamageType();
        if (TAGS) return DamageTypeTags.BYPASSES_INVULNERABILITY.isTagged(type);
        return type == DamageType.OUT_OF_WORLD || type == DamageType.GENERIC_KILL; // the tag's vanilla members
    }
}
