package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import java.util.Comparator;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Helpers shared by the weapons agent's weapons (Paper twin). */
public final class WeaponSupport {

    private WeaponSupport() {
    }

    public static Entity entity(UUID id) {
        return id == null ? null : Bukkit.getEntity(id);
    }

    public static Entity subject(FireRequest req) {
        String s = req.itemData() == null ? null : req.itemData().getString(WeaponKeys.SUBJECT);
        if (s == null || s.isEmpty()) return null;
        try {
            return entity(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static LivingEntity nearestLiving(Location at, double radius, Entity exclude) {
        return at.getWorld().getNearbyEntities(at, radius, radius, radius, e -> e instanceof LivingEntity le && !le.isDead()
                        && e != exclude && e.getLocation().distanceSquared(at) <= radius * radius).stream()
                .map(e -> (LivingEntity) e)
                .min(Comparator.<LivingEntity>comparingInt(e -> e instanceof Player ? 0 : 1)
                        .thenComparingDouble(e -> e.getLocation().distanceSquared(at)))
                .orElse(null);
    }

    public static void done(String weapon, String variant, int x, int y, int z, String details) {
        UnstableWeaponsPlugin.get().getLogger().info("strike done " + weapon + " " + variant + " at " + x + " " + y + " " + z
                + " (" + details + ")");
    }
}
