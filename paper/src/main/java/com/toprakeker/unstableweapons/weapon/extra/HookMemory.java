package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;

/** Remembers what a mafia / thorns rod had hooked when it was reeled (runs before RodHandler, LOWEST). */
public final class HookMemory implements Listener {

    private record Hooked(UUID entity, int tick) {
    }

    private static final Map<UUID, Hooked> HOOKED = new HashMap<>();

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFish(PlayerFishEvent e) {
        Entity caught = e.getCaught();
        if (caught == null && e.getHook() != null) caught = e.getHook().getHookedEntity();
        if (caught == null) return;
        Player p = e.getPlayer();
        ItemStack main = p.getInventory().getItemInMainHand(), off = p.getInventory().getItemInOffHand();
        String id = ItemData.weaponId(main);
        if (id == null) id = ItemData.weaponId(off);
        if (!WeaponKeys.MAFIA.equals(id) && !WeaponKeys.THORNS.equals(id)) return;
        HOOKED.put(p.getUniqueId(), new Hooked(caught.getUniqueId(), Bukkit.getCurrentTick()));
    }

    public static UUID take(Entity player) {
        if (player == null) return null;
        Hooked h = HOOKED.remove(player.getUniqueId());
        return h != null && Bukkit.getCurrentTick() - h.tick <= 1 ? h.entity : null;
    }
}
