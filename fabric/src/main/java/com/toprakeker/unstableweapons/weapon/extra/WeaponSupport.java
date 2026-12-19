package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Helpers shared by the weapons agent's weapons (subject lookup, nearest victim, strike-done log). */
public final class WeaponSupport {

    private WeaponSupport() {
    }

    /** Any loaded entity by uuid, players first. */
    public static Entity entity(MinecraftServer server, UUID id) {
        if (id == null) return null;
        var p = server.getPlayerManager().getPlayer(id);
        if (p != null) return p;
        for (ServerWorld w : server.getWorlds()) {
            Entity e = w.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    /** The entity named by the item data's "subject" (hooked entity / debug fire "as"), or null. */
    public static Entity subject(FireRequest req) {
        String s = Nbt.string(req.itemData(), WeaponKeys.SUBJECT).orElse("");
        if (s.isEmpty()) return null;
        try {
            return entity(req.world().getServer(), UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Nearest living entity within {@code radius} of {@code at} (players preferred), not {@code exclude}. */
    public static LivingEntity nearestLiving(ServerWorld world, Vec3d at, double radius, Entity exclude) {
        Box box = new Box(at, at).expand(radius);
        return world.getEntitiesByClass(LivingEntity.class, box, e -> e != exclude && e.isAlive()
                        && e.squaredDistanceTo(at) <= radius * radius).stream()
                .min(Comparator.<LivingEntity>comparingInt(e -> e instanceof PlayerEntity ? 0 : 1)
                        .thenComparingDouble(e -> e.squaredDistanceTo(at)))
                .orElse(null);
    }

    /** One INFO line per finished strike (CI waits for it): "strike done weapon variant at x y z (details)". */
    public static void done(String weapon, String variant, int x, int y, int z, String details) {
        UnstableWeapons.LOG.info("strike done {} {} at {} {} {} ({})", weapon, variant, x, y, z, details);
    }
}
