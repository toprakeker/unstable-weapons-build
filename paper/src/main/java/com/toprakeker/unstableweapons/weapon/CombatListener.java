package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.TotemLockout;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.util.Vector;

/**
 * Damage rules of the merged weapons (Paper has no mixins, so events do it): stab TNT and cannon skulls skip the
 * hurt cooldown (at most one totem every 0.5 s, TotemLockout), cannon skulls keep their lane and never hit each
 * other, orphan skulls are removed, and orbital deaths never name a player.
 */
public final class CombatListener implements Listener {

    /** Every hit counts: clear the 0.5 s damage cooldown, unless a totem popped on it in the last 10 ticks. */
    public static void skipCooldown(LivingEntity le) {
        if (!TotemLockout.locked(le.getUniqueId())) le.setNoDamageTicks(0);
    }

    /** Tagged skulls that no running strike owns (crash, reload) are removed. */
    public static void cleanOrphans() {
        for (World w : Bukkit.getWorlds()) for (WitherSkull s : w.getEntitiesByClass(WitherSkull.class)) orphan(s);
    }

    private static void orphan(WitherSkull s) {
        if (WitherCannonAccess.isCannon(s) && !WitherCannonAccess.LIVE.contains(s.getUniqueId())) s.remove();
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) if (en instanceof WitherSkull s) orphan(s);
    }

    // stab: the cooldown is checked before damage events fire, so reset it just before each stab TNT explodes
    @EventHandler(priority = EventPriority.MONITOR)
    public void onStabPrime(ExplosionPrimeEvent event) {
        if (!(event.getEntity() instanceof TNTPrimed tnt) || !tnt.getScoreboardTags().contains(ArsenalIds.STAB_TAG)) return;
        if (!UnstableWeaponsPlugin.get().config().system("osc").getBool("stab.ignoreHurtCooldown")) return;
        double reach = Math.max(4.0, event.getRadius() * 2.0);
        Location at = tnt.getLocation();
        for (Entity e : tnt.getNearbyEntities(reach, reach, reach)) {
            if (e instanceof LivingEntity living && living.getLocation().distanceSquared(at) <= reach * reach) skipCooldown(living);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSkullHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof WitherSkull skull) || !WitherCannonAccess.isCannon(skull)) return;
        Entity hit = e.getHitEntity();
        if (hit == null) return;
        if (WitherCannonAccess.isCannon(hit) || hit.equals(skull.getShooter())) e.setCancelled(true);
        else if (hit instanceof LivingEntity le) skipCooldown(le);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSkullPrime(ExplosionPrimeEvent e) {
        if (!WitherCannonAccess.isCannon(e.getEntity())) return;
        double r = e.getRadius() * 2.0 + 2.0;
        for (Entity en : e.getEntity().getNearbyEntities(r, r, r)) if (en instanceof LivingEntity le) skipCooldown(le);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (WitherCannonAccess.isCannon(e.getDamager()) && e.getEntity() instanceof LivingEntity le) skipCooldown(le);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSkullDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof WitherSkull && WitherCannonAccess.isCannon(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onExplode(EntityExplodeEvent e) {
        if (WitherCannonAccess.isCannon(e.getEntity())) restoreLanes(e.getLocation(), 6.0);
    }

    public static void restoreLanes(Location at, double r) {
        if (WitherCannonAccess.LANE.isEmpty()) return;
        for (Entity en : at.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(en instanceof WitherSkull)) continue;
            Vector lane = WitherCannonAccess.LANE.get(en.getUniqueId());
            if (lane != null) com.toprakeker.unstableweapons.compat.Compat.setMotion(en, lane); // skull motion (Paper 1.20.2)
        }
    }

    // at most one totem every 0.5 s: vanilla rejects every hit for 10 ticks after a pop
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent e) {
        LivingEntity le = e.getEntity();
        TotemLockout.popped(le.getUniqueId());
        le.setLastDamage(TotemLockout.LAST_DAMAGE);
        le.setNoDamageTicks(TotemLockout.holdTicks(le.getNoDamageTicks(), le.getMaximumNoDamageTicks()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        if (!(e.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent by)) return;
        String name = e.getEntity().getName();
        Entity damager = by.getDamager();
        if (damager.getScoreboardTags().contains(ArsenalIds.RAILGUN_TAG)) {
            e.deathMessage(Component.text(name + " was shot by an arrow"));
        } else if (WitherCannonAccess.isCannon(damager)) {
            boolean blast = by.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                    || by.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION;
            e.deathMessage(Component.text(name + (blast ? " blew up" : " was shot by a skull")));
        }
    }
}
