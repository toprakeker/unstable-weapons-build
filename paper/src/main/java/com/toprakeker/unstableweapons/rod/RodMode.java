package com.toprakeker.unstableweapons.rod;

import org.bukkit.event.player.PlayerFishEvent;

/**
 * How weapon fishing rods behave (Paper twin of the Fabric RodMode). Active mode = global setting "rod".
 * Register new modes in {@code UnstableWeaponsPlugin#registerRodModes} (before the config is loaded).
 */
public interface RodMode {

    String id();

    /** Any PlayerFishEvent (cast, reel, bite, ...) with one of our rods. Cancel the event to stop vanilla. */
    void onFish(PlayerFishEvent event, RodUse use);

    /** Every server tick, for every registered mode. */
    default void tick() {
    }

    /** Plugin enabled and worlds loaded: restore persisted bobbers here. */
    default void onEnable() {
    }

    default void onDisable() {
    }
}
