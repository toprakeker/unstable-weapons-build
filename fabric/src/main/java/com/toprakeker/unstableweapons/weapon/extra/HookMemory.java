package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Remembers what a mafia / thorns rod's vanilla bobber had hooked at the moment of the reel click, before any
 * rod mode discards the bobber. Registered as a UseItemCallback BEFORE RodHandler; always returns PASS.
 * The weapons read it back with {@link #take} (valid for the same server tick + 1).
 */
public final class HookMemory {

    private record Hooked(UUID entity, int tick) {
    }

    private static final Map<UUID, Hooked> HOOKED = new HashMap<>();

    private HookMemory() {
    }

    public static ActionResult onUse(ServerPlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        String id = ItemData.weaponId(stack);
        if (!WeaponKeys.MAFIA.equals(id) && !WeaponKeys.THORNS.equals(id)) return ActionResult.PASS;
        FishingBobberEntity hook = player.fishHook;
        Entity hooked = hook == null ? null : hook.getHookedEntity();
        if (hooked != null) {
            HOOKED.put(player.getUuid(), new Hooked(hooked.getUuid(), player.getEntityWorld().getServer().getTicks()));
            UnstableWeapons.LOG.info("{} rod of {} reeled with {} hooked", id, player.getName().getString(), hooked.getName().getString());
        }
        return ActionResult.PASS;
    }

    /** The entity hooked by this player's last reel (this or the previous tick), removed from memory. */
    public static UUID take(Entity player, int nowTick) {
        if (player == null) return null;
        Hooked h = HOOKED.remove(player.getUuid());
        return h != null && nowTick - h.tick <= 1 ? h.entity : null;
    }
}
