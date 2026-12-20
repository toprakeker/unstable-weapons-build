package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;

/** The "strike done" INFO line for every weapon (Paper twin of the Fabric class). */
public final class StrikeLog {

    private static final class Watch {
        final World world;
        final String tag, weapon, variant, details;
        final int x, y, z;
        final long started;
        boolean seen;
        int emptyPolls;

        Watch(World world, String tag, String weapon, String variant, int x, int y, int z, String details, long now) {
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
        String variant = variant(w, req);
        long now = Bukkit.getCurrentTick();
        switch (id) {
            case "nuke" -> WATCHES.add(new Watch(req.world(), ArsenalIds.NUKE_TAG, id, variant, req.x(), req.y(), req.z(), count(r), now));
            case "stab" -> WATCHES.add(new Watch(req.world(), ArsenalIds.STAB_TAG, id, variant, req.x(), req.y(), req.z(), count(r), now));
            case "wither" -> WATCHES.add(new Watch(req.world(), ArsenalIds.WITHER_SKULL_TAG, id, variant, req.x(), req.y(), req.z(),
                    r.message(), now));
            case WeaponKeys.THORNS, WeaponKeys.MAGAZINE, "resonator", "airdefense" -> { }
            default -> WeaponSupport.done(id, variant, req.x(), req.y(), req.z(), r.message());
        }
    }

    private static String count(FireResult r) {
        return r.spawned() >= 0 ? r.spawned() + " TNT" : r.message();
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

    public static void tick() {
        long now = Bukkit.getCurrentTick();
        if (WATCHES.isEmpty() || now % 10 != 0) return;
        for (Iterator<Watch> it = WATCHES.iterator(); it.hasNext(); ) {
            Watch wt = it.next();
            int n = 0;
            for (Entity e : wt.world.getEntities()) if (e.getScoreboardTags().contains(wt.tag)) n++;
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
