package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.Targeting;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Vanilla rod mode (TOS + Wither Cannon behaviour, see the Fabric twin): CAST weapons fire rod.delay after the
 * cast at the crosshair block and break on reel; REEL weapons fire on reel; burned rods just break.
 */
public final class VanillaRodMode implements RodMode {

    public static final String ID = "vanilla";

    private final Set<String> scheduled = new HashSet<>();

    @Override
    public String id() {
        return ID;
    }

    private static boolean isReel(PlayerFishEvent.State s) {
        return switch (s) {
            case REEL_IN, CAUGHT_FISH, CAUGHT_ENTITY, IN_GROUND, FAILED_ATTEMPT -> true;
            default -> false;
        };
    }

    @Override
    public void onFish(PlayerFishEvent event, RodUse u) {
        UnstableWeaponsPlugin plugin = UnstableWeaponsPlugin.get();
        ArsenalState state = plugin.state();
        PlayerFishEvent.State s = event.getState();
        boolean cast = s == PlayerFishEvent.State.FISHING;
        if (!cast && !isReel(s)) return;
        boolean infinite = RodItems.infinite(u.data());
        if (!infinite && state.isBurned(u.itemUuid())) {
            event.setCancelled(true);
            if (!cast && event.getHook() != null) event.getHook().remove();
            destroy(u.player(), u.hand());
            return;
        }
        WeaponInfo.Trigger trigger = u.weapon().info().trigger();
        if (trigger == WeaponInfo.Trigger.REEL) {
            if (cast) return; // vanilla cast
            reel(event, u, state, infinite);
            return;
        }
        if (trigger != WeaponInfo.Trigger.CAST) return;
        if (!cast && scheduled.contains(u.itemUuid())) {
            // reeling in after the cast: the rod breaks in every game mode, the strike still lands
            event.setCancelled(true);
            if (event.getHook() != null) event.getHook().remove();
            if (!infinite) destroy(u.player(), u.hand());
            else RodHandler.firedIfKept(u.player(), u.hand(), u.itemUuid());
            return;
        }
        // !cast here: another rod's bobber is out (one bobber per player), this click reels it in the vanilla way;
        // this rod still fires at the crosshair, as on Fabric
        Player player = u.player();
        Block target = Targeting.lookedAtBlock(player);
        if (target == null) {
            event.setCancelled(true);
            player.sendActionBar(Component.text("No block in crosshair!", NamedTextColor.RED));
            return;
        }
        scheduled.add(u.itemUuid());
        Weapon weapon = u.weapon();
        UUID playerId = player.getUniqueId();
        int delay = (int) Math.round(plugin.config().global().getDouble("rod.delay") * 20) + 1;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            scheduled.remove(u.itemUuid());
            if (!infinite) {
                state.burn(u.itemUuid());
                RodItems.breakRod(Bukkit.getPlayer(playerId), u.itemUuid()); // single use: gone the moment it fires
            }
            var weapons = plugin.weapons();
            weapons.fire(weapon, FireRequest.at(target, Bukkit.getPlayer(playerId), weapons.settingsFor(weapon, u.data()),
                    u.data(), FireRequest.Source.ROD));
        }, delay);
        // let the vanilla cast go ahead
    }

    private void reel(PlayerFishEvent event, RodUse u, ArsenalState state, boolean infinite) {
        event.setCancelled(true);
        if (event.getHook() != null) event.getHook().remove();
        var weapons = UnstableWeaponsPlugin.get().weapons();
        var settings = weapons.settingsFor(u.weapon(), u.data());
        double range = settings.schema().get("aimRange") != null ? settings.getDouble("aimRange") : Targeting.RANGE;
        Block target = Targeting.lookedAtBlock(u.player(), range);
        if (target == null) {
            u.player().sendActionBar(Component.text("Target too far away or sky.", NamedTextColor.RED));
            return;
        }
        if (!infinite) {
            state.burn(u.itemUuid());
            destroy(u.player(), u.hand());
        }
        weapons.fire(u.weapon(), FireRequest.at(target, u.player(), settings, u.data(), FireRequest.Source.ROD));
        if (infinite) RodHandler.firedIfKept(u.player(), u.hand(), u.itemUuid());
    }

    /** Breaks the item outright (creative too) with the vanilla break effect. */
    public static void destroy(Player player, EquipmentSlot hand) {
        player.getInventory().setItem(hand, null);
        try {
            player.broadcastSlotBreak(hand);
        } catch (RuntimeException e) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, SoundCategory.PLAYERS, 0.8f, 1.0f);
        }
    }
}
