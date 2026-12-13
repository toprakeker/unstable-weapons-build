package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/** Weapons by id, plus the one place that applies settings, delays and logging when anything fires. */
public final class WeaponRegistry {

    private final Map<String, Weapon> weapons = new LinkedHashMap<>();

    public Weapon register(Weapon w) {
        if (weapons.putIfAbsent(w.id(), w) != null) throw new IllegalArgumentException("weapon '" + w.id() + "' registered twice");
        return w;
    }

    /** @return null when unknown */
    public Weapon get(String id) {
        return id == null ? null : weapons.get(id.toLowerCase(Locale.ROOT));
    }

    public List<String> ids() {
        return new ArrayList<>(weapons.keySet());
    }

    public Collection<Weapon> all() {
        return weapons.values();
    }

    /** The weapon's system settings with the item's overrides on top. */
    public Settings settingsFor(Weapon w, NbtCompound itemData) {
        ArsenalConfig cfg = UnstableWeapons.get().config();
        Settings sys = cfg.system(w.info().system());
        if (sys == null) throw new IllegalStateException("no settings system '" + w.info().system() + "' for " + w.id());
        return sys.withOverrides(ItemData.overrides(itemData));
    }

    /** Fires now or after the weapon's delay setting. */
    public FireResult fire(Weapon w, FireRequest request) {
        FireRequest req = com.toprakeker.unstableweapons.global.OwnerBinding.redirect(request); // orbitalOwnership
        if (req == null) return FireResult.fail(w.id() + ": the owner of this weapon is offline or not aiming at a block");
        int delay = w.delayTicks(req.settings());
        if (delay <= 0) return fireNow(w, req);
        MinecraftServer server = req.world().getServer();
        Entity shooter = req.shooter();
        java.util.UUID playerId = shooter instanceof ServerPlayerEntity p ? p.getUuid() : null;
        UnstableWeapons.get().scheduler().after(server, delay, () -> {
            Entity s = shooter;
            if (playerId != null) s = server.getPlayerManager().getPlayer(playerId); // respawned / left
            else if (s != null && s.isRemoved()) s = null;
            fireNow(w, req.withShooter(s));
        });
        return FireResult.ok(-1, w.id() + " scheduled in " + delay + " ticks");
    }

    private static FireResult fireNow(Weapon w, FireRequest req) {
        FireResult r;
        try {
            r = w.fire(req);
        } catch (RuntimeException e) {
            UnstableWeapons.LOG.error("weapon {} failed", w.id(), e);
            return FireResult.fail(w.id() + " failed: " + e);
        }
        UnstableWeapons.LOG.info("fired {} at {} {} {} in {} by {} ({}): {}", w.id(), req.block().getX(), req.block().getY(),
                req.block().getZ(), req.world().getRegistryKey().getValue(),
                req.shooter() == null ? "-" : req.shooter().getName().getString(), req.source(), r.message());
        com.toprakeker.unstableweapons.weapon.extra.StrikeLog.afterFire(w, req, r); // "strike done" line
        return r;
    }
}
