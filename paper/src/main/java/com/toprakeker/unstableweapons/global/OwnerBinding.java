package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.global.Ownership;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Targeting;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Orbital Ownership on Paper (same rules / hooks as the Fabric OwnerBinding; rules in common Ownership). */
public final class OwnerBinding {

    private OwnerBinding() {
    }

    public static String owner(ItemData.Snapshot data) {
        String s = data == null ? null : data.getString(ArsenalIds.ITEM_OWNER);
        return s == null || s.isEmpty() ? null : s;
    }

    public static String ownerName(ItemData.Snapshot data) {
        return data == null ? null : data.getString(ArsenalIds.ITEM_OWNER_NAME);
    }

    public static void setOwner(ItemStack stack, Player owner) {
        ItemData.edit(stack, pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_OWNER), PersistentDataType.STRING, owner.getUniqueId().toString());
            pdc.set(ItemData.key(ArsenalIds.ITEM_OWNER_NAME), PersistentDataType.STRING, owner.getName());
        });
    }

    private static Player online(String uuid) {
        try {
            return Bukkit.getPlayer(UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean enabled() {
        return UnstableWeaponsPlugin.get().config().global().getBool(GlobalKeys.ORBITAL_OWNERSHIP);
    }

    /** @return false when the use must be refused (owner offline); stamps the first user of an unowned item */
    public static boolean allowUse(Player user, ItemStack stack) {
        ItemData.Snapshot data = ItemData.read(stack);
        String owner = owner(data);
        if (owner == null) {
            setOwner(stack, user);
            return true;
        }
        Ownership.Decision d = Ownership.decide(enabled(), owner, user.getUniqueId().toString(), online(owner) != null);
        if (d == Ownership.Decision.OWNER_OFFLINE) {
            user.sendActionBar(Component.text(Ownership.offlineMessage(ownerName(data)), NamedTextColor.RED));
            return false;
        }
        return true;
    }

    /** See the Fabric twin: unchanged, redirected to the owner's crosshair (railgun: shot by the owner), or null. */
    public static FireRequest redirect(FireRequest req) {
        if (req.source() != FireRequest.Source.ROD && req.source() != FireRequest.Source.ITEM) return req;
        Player user = req.player();
        String owner = owner(req.itemData());
        if (user == null || owner == null) return req;
        Player ownerPlayer = online(owner);
        Ownership.Decision d = Ownership.decide(enabled(), owner, user.getUniqueId().toString(), ownerPlayer != null);
        if (d == Ownership.Decision.NORMAL) return req;
        String name = ownerPlayer != null ? ownerPlayer.getName() : ownerName(req.itemData());
        if (d == Ownership.Decision.OWNER_OFFLINE) {
            user.sendActionBar(Component.text(Ownership.offlineMessage(name), NamedTextColor.RED));
            return null;
        }
        if (req.source() == FireRequest.Source.ITEM) {
            user.sendActionBar(Component.text("Fired by " + name + "'s aim", NamedTextColor.GOLD));
            return req.withShooter(ownerPlayer);
        }
        double range = req.settings().schema().get("aimRange") != null ? req.settings().getDouble("aimRange") : Targeting.RANGE;
        Block target = Targeting.lookedAtBlock(ownerPlayer, range);
        if (target == null) {
            user.sendActionBar(Component.text(Ownership.noTargetMessage(name), NamedTextColor.RED));
            return null;
        }
        user.sendActionBar(Component.text("Fired where " + name + " is looking", NamedTextColor.GOLD));
        UnstableWeaponsPlugin.get().getLogger().info("orbitalOwnership: " + user.getName() + " used " + name
                + "'s weapon, redirected to " + target.getX() + " " + target.getY() + " " + target.getZ() + " in "
                + target.getWorld().getName());
        return new FireRequest(target.getWorld(), target.getX(), target.getY(), target.getZ(),
                FireRequest.topCentre(target.getX(), target.getY(), target.getZ()), req.shooter(), req.settings(),
                req.itemData(), req.source());
    }
}
