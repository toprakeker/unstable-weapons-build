package com.toprakeker.unstableweapons.command;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.rod.PlayerProfile;
import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.rod.RodItems;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * Hands out weapon items (Paper twin of the Fabric GiveService): the one place /orbital give (and any menu) goes
 * through. The variant is baked into each item as the override of the weapon's variant key, so the item always
 * fires that variant; name "Nuke Shot (Rings)" + a "Variant: Rings" lore line.
 */
public final class GiveService {

    /** Outcome for the caller: ok + message ("Gave ..."), or the error message. */
    public record Result(boolean ok, String message, int given) {
        static Result fail(String message) {
            return new Result(false, message, 0);
        }
    }

    private GiveService() {
    }

    /**
     * @param giver     whose personal display name the items get (null = default name)
     * @param variant   variant word (any case, '-' = '_'), null = none (the item follows the global setting)
     * @param overrides raw per-item overrides "key=value ..." (null / empty = none), validated against the schema
     * @param fill      extra item data (linked coordinates / victims), may be null
     */
    public static Result give(Collection<Player> targets, Player giver, Weapon w, String variant, int amount, boolean infinite,
                              String overrides, Consumer<PersistentDataContainer> fill) {
        UnstableWeaponsPlugin mod = UnstableWeaponsPlugin.get();
        if (w == null) return Result.fail("Unknown weapon! Use one of: " + String.join(", ", mod.weapons().ids()));
        if (amount < 1 || amount > 64) return Result.fail("Amount must be between 1 and 64, got " + amount);
        Map<String, String> ov = new LinkedHashMap<>();
        if (variant != null) {
            String v = WeaponVariants.resolve(WeaponVariants.ids(w.id()), variant);
            if (v == null) return Result.fail(WeaponVariants.unknown(w.id(), variant));
            ov.put(WeaponVariants.key(w.id()), v);
        }
        String err = OrbitalCommand.parseOverrides(w, overrides, ov);
        if (err != null) return Result.fail(err);
        String baked = WeaponVariants.fromOverrides(w.id(), ov);
        PlayerProfile prof = mod.profiles().of(giver);
        int uses = RodCommands.durability(w, ov);
        String name = prof.displayName(w.id());
        int given = 0;
        for (Player p : targets) {
            for (int i = 0; i < amount; i++) {
                ItemStack stack = RodItems.create(w, uses, infinite, name, pdc -> {
                    ItemData.putOverrides(pdc, ov);
                    if (fill != null) fill.accept(pdc);
                });
                RodItems.applyVariant(stack, w, baked, name);
                com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(stack, p); // orbitalOwnership
                for (ItemStack left : p.getInventory().addItem(stack).values()) p.getWorld().dropItem(p.getLocation(), left);
                given++;
            }
        }
        String label = WeaponVariants.displayName(name != null ? name : w.info().displayName(), baked);
        return new Result(true, "Gave " + amount + " " + label + " to " + targets.size() + " player(s)"
                + (infinite ? ", infinite" : ", " + uses + " use(s) each")
                + (ov.isEmpty() ? "" : " with " + ov), given);
    }

    /** Items to one player (menus). */
    public static Result give(Player player, Weapon w, String variant, int amount, boolean infinite, String overrides) {
        return give(List.of(player), player, w, variant, amount, infinite, overrides, null);
    }
}
