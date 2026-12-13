package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.settings.Settings;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.rule.GameRules;

/**
 * Global (/oconfig) systems on Fabric: performance mode, orbital ownership, pearl disappear, death kick (in
 * DeathHandler), proximity messages and Smart Immortality. Most of them are mixins under mixin/global that ask
 * the classes of this package; {@link #register()} wires the rest, {@link #apply} pushes settings that live in the
 * game (the ender pearl game rule) after every /oconfig change and on server start.
 */
public final class Globals {

    static {
        // recipe settings (/oconfig recipe nuke|stab) only accept items that exist
        com.toprakeker.unstableweapons.common.config.ArsenalSchemas.itemExists = id -> {
            net.minecraft.util.Identifier i = net.minecraft.util.Identifier.tryParse(id);
            return i != null && net.minecraft.registry.Registries.ITEM.containsId(i);
        };
    }

    private Globals() {
    }

    public static Settings global() {
        return UnstableWeapons.get().config().global();
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Globals::apply);
    }

    /**
     * pearl.disappear on: the dead player's thrown pearls vanish right away, in every dimension (the game rule alone
     * misses pearls whose owner already respawned when they tick next).
     */
    public static int discardPearls(MinecraftServer server, java.util.UUID owner) {
        java.util.List<net.minecraft.entity.Entity> gone = new java.util.ArrayList<>();
        for (net.minecraft.server.world.ServerWorld w : server.getWorlds()) {
            for (net.minecraft.entity.Entity e : w.iterateEntities()) {
                if (e instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pearl && pearl.getOwner() != null
                        && owner.equals(pearl.getOwner().getUuid())) gone.add(e);
            }
        }
        gone.forEach(net.minecraft.entity.Entity::discard);
        return gone.size();
    }

    /** Settings that are game state: pearl.disappear -> game rule ender_pearls_vanish_on_death. */
    public static void apply(MinecraftServer server) {
        if (server == null) return;
        boolean vanish = global().getBool(GlobalKeys.PEARL_DISAPPEAR);
        var rules = server.getOverworld().getGameRules();
        if (rules.getValue(GameRules.ENDER_PEARLS_VANISH_ON_DEATH) != vanish) {
            rules.setValue(GameRules.ENDER_PEARLS_VANISH_ON_DEATH, vanish, server);
            UnstableWeapons.LOG.info("pearl.disappear {}: game rule ender_pearls_vanish_on_death = {}",
                    vanish ? "on" : "off", vanish);
        }
    }
}
