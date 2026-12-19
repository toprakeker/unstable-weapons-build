package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.rod.RodUseGate;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.Weapon;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Entry point of every use of our items. Fishing rods: PlayerFishEvent -> active {@link RodMode} (THE hook for
 * vanilla / unstable rods). USE-trigger items (railgun crossbow): PlayerInteractEvent, fired here.
 */
public final class RodHandler implements Listener {

    private static final java.util.Set<PlayerFishEvent.State> CLICK_STATES = java.util.EnumSet.of(
            PlayerFishEvent.State.FISHING, PlayerFishEvent.State.REEL_IN, PlayerFishEvent.State.IN_GROUND,
            PlayerFishEvent.State.CAUGHT_ENTITY, PlayerFishEvent.State.CAUGHT_FISH, PlayerFishEvent.State.FAILED_ATTEMPT);
    /** Click semantics of rods (as Tovek Orbital Strike: no gate), plus the held-button guard of rods that survive a shot. */
    private static final RodUseGate GATE = new RodUseGate();

    /**
     * Called by the rod modes when a use fired the rod's weapon (or, vanilla CAST mode, reeled a scheduled shot) and
     * the rod is still in the hand (infinite / uses left): the rest of that held press must not cast it again.
     */
    static void firedIfKept(Player player, EquipmentSlot hand, String rodId) {
        ItemStack now = player.getInventory().getItem(hand);
        if (now != null && now.getType() == Material.FISHING_ROD
                && rodId.equals(ItemData.read(now).getString(ArsenalIds.ITEM_UUID))) {
            GATE.fired(rodId);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        EquipmentSlot hand = event.getHand() != null ? event.getHand() : EquipmentSlot.HAND;
        ItemStack stack = player.getInventory().getItem(hand);
        Weapon w = weaponRod(stack);
        if (w == null) { // the event hand can be unknown for reel states: check both hands
            hand = EquipmentSlot.HAND;
            stack = player.getInventory().getItemInMainHand();
            w = weaponRod(stack);
            if (w == null) {
                hand = EquipmentSlot.OFF_HAND;
                stack = player.getInventory().getItemInOffHand();
                w = weaponRod(stack);
            }
        }
        if (w == null) return;
        if (!com.toprakeker.unstableweapons.global.OwnerBinding.allowUse(player, stack)) { // orbitalOwnership
            event.setCancelled(true);
            return;
        }
        ItemData.Snapshot data = ItemData.read(stack);
        String uuid = data.getString(ArsenalIds.ITEM_UUID);
        if (uuid == null) return;
        // every click goes to the rod mode like in TOS (fast double click = cast + fire); only a rod that just fired
        // and stayed (infinite / uses left) ignores the rest of a held press (no arrival time on Paper: handling
        // time, see RodUseGate). Only the states a click causes count (not a fish biting, the bobber hitting something).
        if (CLICK_STATES.contains(event.getState()) && !GATE.accept(uuid, Bukkit.getCurrentTick(),
                System.nanoTime() / 1_000_000L, 1000.0 / Math.max(0.1, Compat.tickRate()))) {
            event.setCancelled(true);
            return;
        }
        UnstableWeaponsPlugin.get().rodModes().current().onFish(event, new RodUse(player, hand, stack, w, data, uuid));
    }

    private static Weapon weaponRod(ItemStack stack) {
        if (stack == null || stack.getType() != Material.FISHING_ROD) return null;
        Weapon w = UnstableWeaponsPlugin.get().weapons().get(ItemData.weaponId(stack));
        return w != null && w.info().item() == WeaponInfo.ItemBase.FISHING_ROD ? w : null;
    }

    /** Railgun (TOS): consumed at once, fires after its delay setting. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack stack = event.getItem();
        Weapon w = UnstableWeaponsPlugin.get().weapons().get(ItemData.weaponId(stack));
        if (w == null || w.info().trigger() != WeaponInfo.Trigger.USE) return;
        EquipmentSlot hand = event.getHand() == EquipmentSlot.OFF_HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!com.toprakeker.unstableweapons.global.OwnerBinding.allowUse(player, stack)) return; // orbitalOwnership
        ItemData.Snapshot data = ItemData.read(stack);
        String uuid = data.getString(ArsenalIds.ITEM_UUID);
        ArsenalState state = UnstableWeaponsPlugin.get().state();
        if (state.isBurned(uuid)) {
            VanillaRodMode.destroy(player, hand);
            return;
        }
        state.burn(uuid);
        VanillaRodMode.destroy(player, hand);
        var weapons = UnstableWeaponsPlugin.get().weapons();
        var b = player.getLocation().getBlock();
        weapons.fire(w, new FireRequest(player.getWorld(), b.getX(), b.getY(), b.getZ(),
                player.getEyeLocation().toVector(), player, weapons.settingsFor(w, data), data, FireRequest.Source.ITEM));
    }
}
