package com.toprakeker.unstableweapons.compat;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageEvent;

/** Damage types with a causing entity (Paper 1.20.4+). See {@link Compat#damage()}. */
public interface DamageApi {

    /** Thorns damage blamed on the attacker (vanilla thorns death message), magic damage without one. */
    void thorns(LivingEntity target, double amount, Entity attacker);

    /** minecraft:sonic_boom damage (ignores armour), blamed on the shooter when it is not null. */
    void sonicBoom(LivingEntity target, double amount, Entity shooter);

    /** minecraft:explosion damage without an attacker (Air Defense blasts). */
    void explosion(LivingEntity target, double amount);

    /** Damage that ignores invulnerability (void, /kill). */
    boolean bypassesInvulnerability(EntityDamageEvent event);
}
