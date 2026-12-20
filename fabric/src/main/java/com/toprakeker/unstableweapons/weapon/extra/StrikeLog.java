package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;

/**
 * The "strike done" INFO line for every weapon (ci/NEEDS.md #3). Called by WeaponRegistry after every fire.
 * Instant weapons log at once; TNT / skull weapons are watched until their tagged entities are gone; thorns,
 * magazine sequences and barrel stasis log from their own runners.
 */
public final class StrikeLog {

    private static final class Watch {
        final ServerWorld world;
        final String tag, weapon, variant, details;
        final int x, y, z;
        final long started;
        boolean seen;
        int emptyPolls;

        Watch(ServerWorld world, String tag, String weapon, String variant, int x, int y, int z, String details, long now) {
            this.world = world;
            this.tag = tag;
            this.weapon = weapon;
            this.variant = variant;
            this.x = x;
            this.y = y;
            this.z = z;
            this.details = details;
            this.started = now;
        }
    }

    private static final List<Watch> WATCHES = new ArrayList<>();

    private StrikeLog() {
    }

    public static void afterFire(Weapon w, FireRequest req, FireResult r) {
        if (!r.fired()) return;
        String id = w.id();
        int x = req.block().getX(), y = req.block().getY(), z = req.block().getZ();
        String variant = variant(w, req);
        long now = req.world().getServer().getTicks();
        switch (id) {
            case "nuke" -> WATCHES.add(new Watch(req.world(), ArsenalIds.NUKE_TAG, id, variant, x, y, z, count(r, "TNT"), now));
            case "stab" -> WATCHES.add(new Watch(req.world(), ArsenalIds.STAB_TAG, id, variant, x, y, z, count(r, "TNT"), now));
            case "wither" -> WATCHES.add(new Watch(req.world(), ArsenalIds.WITHER_SKULL_TAG, id, variant, x, y, z, r.message(), now));
            case WeaponKeys.THORNS, WeaponKeys.MAGAZINE, "resonator", "airdefense" -> { } // their runners log when they end
            default -> WeaponSupport.done(id, variant, x, y, z, r.message());
        }
    }

    private static String count(FireResult r, String what) {
        return r.spawned() >= 0 ? r.spawned() + " " + what : r.message();
    }

    private static String variant(Weapon w, FireRequest req) {
        var s = req.settings();
        String key = switch (w.id()) {
            case "nuke" -> "nuke.type";
            case "stab" -> "stab.type";
            default -> "type";
        };
        return s.schema().get(key) != null ? s.getString(key) : "default";
    }

    /** Every 10 ticks: a watched strike is done once its tagged entities are gone (2 empty polls in a row). */
    public static void tick(MinecraftServer server) {
        if (WATCHES.isEmpty() || server.getTicks() % 10 != 0) return;
        long now = server.getTicks();
        for (Iterator<Watch> it = WATCHES.iterator(); it.hasNext(); ) {
            Watch wt = it.next();
            int n = 0;
            for (Entity e : wt.world.iterateEntities()) if (e.getCommandTags().contains(wt.tag)) n++;
            if (n > 0) {
                wt.seen = true;
                wt.emptyPolls = 0;
            } else if (wt.seen || now - wt.started > 200) {
                wt.emptyPolls++;
            }
            boolean timeout = now - wt.started > 20 * 60 * 20;
            if (wt.emptyPolls >= 2 || timeout) {
                WeaponSupport.done(wt.weapon, wt.variant, wt.x, wt.y, wt.z, wt.details + (timeout ? ", watch timeout" : ""));
                it.remove();
            }
        }
    }
}
