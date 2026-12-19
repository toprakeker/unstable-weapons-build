package com.toprakeker.unstableweapons.compat;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Events {

    private Events() {
    }

    /** Right click with an item, server side only. */
    public interface UseItem {
        ActionResult use(ServerPlayerEntity player, ServerWorld world, Hand hand);
    }

    public static void useItem(UseItem handler) {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            return handler.use(sp, (ServerWorld) world, hand);
        });
    }
}
