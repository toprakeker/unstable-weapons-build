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

    private Globals() {
    }

    public static Settings global() {
        return UnstableWeapons.get().config().global();
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Globals::apply);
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
