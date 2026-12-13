package com.toprakeker.unstableweapons.rod;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ActionResult;

/**
 * How weapon fishing rods behave. The active mode is the global setting "rod" (/oconfig rod &lt;id&gt;).
 * {@link VanillaRodMode} keeps Tovek Orbital Strike / Wither Cannon behaviour; the Unstable mode (rod-bound,
 * persistent bobbers) plugs in by implementing this and registering it in {@code UnstableWeapons#registerRodModes}
 * (before the config is loaded, so "rod": "unstable" in the file is accepted).
 */
public interface RodMode {

    /** Value of the "rod" setting. */
    String id();

    /**
     * A player right-clicked with one of our fishing rods (cast or reel). Return PASS to let vanilla cast / reel,
     * SUCCESS / FAIL to swallow the click.
     */
    ActionResult onUse(RodUse use);

    /** Every server tick, for every registered mode (active or not). */
    default void tick(MinecraftServer server) {
    }

    /** Server started (worlds loaded): restore persisted bobbers here. */
    default void onServerStarted(MinecraftServer server) {
    }

    /** Server stopping: save / clean up. */
    default void onServerStopping(MinecraftServer server) {
    }
}
