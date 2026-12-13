package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Weapons by id, plus the one place that applies settings, delays and logging when anything fires. */
public final class WeaponRegistry {

    private final Map<String, Weapon> weapons = new LinkedHashMap<>();

    public Weapon register(Weapon w) {
        if (weapons.putIfAbsent(w.id(), w) != null) throw new IllegalArgumentException("weapon '" + w.id() + "' registered twice");
        return w;
    }

    public Weapon get(String id) {
        return id == null ? null : weapons.get(id.toLowerCase(Locale.ROOT));
    }

    public List<String> ids() {
        return new ArrayList<>(weapons.keySet());
    }

    public Collection<Weapon> all() {
        return weapons.values();
    }

    /** System settings with the item's overrides on top (PDC keys are lower-case, matched case-insensitively). */
    public Settings settingsFor(Weapon w, ItemData.Snapshot data) {
        Settings sys = UnstableWeaponsPlugin.get().config().system(w.info().system());
        if (sys == null) throw new IllegalStateException("no settings system '" + w.info().system() + "' for " + w.id());
        Map<String, Object> raw = data == null ? Map.of() : data.overrides();
        if (raw.isEmpty()) return sys.copy();
        Map<String, Object> fixed = new LinkedHashMap<>();
        for (SettingKey k : sys.schema().keys()) {
            Object v = raw.get(k.path().toLowerCase(Locale.ROOT));
            if (v != null) fixed.put(k.path(), v);
        }
        return sys.withOverrides(fixed);
    }

    public FireResult fire(Weapon w, FireRequest request) {
        FireRequest req = com.toprakeker.unstableweapons.global.OwnerBinding.redirect(request); // orbitalOwnership
        if (req == null) return FireResult.fail(w.id() + ": the owner of this weapon is offline or not aiming at a block");
        int delay = w.delayTicks(req.settings());
        if (delay <= 0) return fireNow(w, req);
        Entity shooter = req.shooter();
        UUID playerId = shooter instanceof Player p ? p.getUniqueId() : null;
        Bukkit.getScheduler().runTaskLater(UnstableWeaponsPlugin.get(), () -> {
            Entity s = shooter;
            if (playerId != null) s = Bukkit.getPlayer(playerId);
            else if (s != null && !s.isValid()) s = null;
            fireNow(w, req.withShooter(s));
        }, delay);
        return FireResult.ok(-1, w.id() + " scheduled in " + delay + " ticks");
    }

    private static FireResult fireNow(Weapon w, FireRequest req) {
        FireResult r;
        try {
            r = w.fire(req);
        } catch (RuntimeException e) {
            UnstableWeaponsPlugin.get().getSLF4JLogger().error("weapon {} failed", w.id(), e);
            return FireResult.fail(w.id() + " failed: " + e);
        }
        UnstableWeaponsPlugin.get().getLogger().info("fired " + w.id() + " at " + req.x() + " " + req.y() + " " + req.z()
                + " in " + req.world().getName() + " by " + (req.shooter() == null ? "-" : req.shooter().getName())
                + " (" + req.source() + "): " + r.message());
        com.toprakeker.unstableweapons.weapon.extra.StrikeLog.afterFire(w, req, r); // "strike done" line
        return r;
    }
}
