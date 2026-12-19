package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.global.Ownership;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Targeting;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import java.util.UUID;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

/**
 * Orbital Ownership on Fabric (rules in common Ownership). Owner = item data "owner" (uuid) + "owner_name":
 * written by /orbital give (receiver) and /orbital link (linker), or by the first use of an item without one.
 * {@link #allowUse} runs in RodHandler before a rod mode / item sees the click (refuses while the owner is
 * offline, nothing is used up); {@link #redirect} runs in WeaponRegistry.fire for ROD / ITEM shots.
 */
public final class OwnerBinding {

    private OwnerBinding() {
    }

    public static String owner(NbtCompound data) {
        return Nbt.string(data, ArsenalIds.ITEM_OWNER).filter(s -> !s.isEmpty()).orElse(null);
    }

    public static String ownerName(NbtCompound data) {
        return Nbt.string(data, ArsenalIds.ITEM_OWNER_NAME).orElse(null);
    }

    /** Sets the owner (give / link). */
    public static void setOwner(ItemStack stack, ServerPlayerEntity owner) {
        ItemData.edit(stack, d -> {
            d.putString(ArsenalIds.ITEM_OWNER, owner.getUuidAsString());
            d.putString(ArsenalIds.ITEM_OWNER_NAME, owner.getName().getString());
        });
    }

    private static ServerPlayerEntity online(MinecraftServer server, String uuid) {
        try {
            return server.getPlayerManager().getPlayer(UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean enabled() {
        return UnstableWeapons.get().config().global().getBool(GlobalKeys.ORBITAL_OWNERSHIP);
    }

    /** @return false when the click must be refused (owner offline); stamps the first user of an unowned item */
    public static boolean allowUse(ServerPlayerEntity user, ItemStack stack) {
        NbtCompound data = ItemData.read(stack);
        String owner = owner(data);
        if (owner == null) {
            setOwner(stack, user);
            return true;
        }
        MinecraftServer server = user.getEntityWorld().getServer();
        Ownership.Decision d = Ownership.decide(enabled(), owner, user.getUuidAsString(), online(server, owner) != null);
        if (d == Ownership.Decision.OWNER_OFFLINE) {
            user.sendMessage(Text.literal(Ownership.offlineMessage(ownerName(data))).formatted(Formatting.RED), true);
            return false;
        }
        return true;
    }

    /**
     * The request to fire after ownership: unchanged, aimed at the owner's crosshair (railgun: shot by the owner),
     * or null when it must not fire (owner offline / owner not looking at a block); the user is told why.
     */
    public static FireRequest redirect(FireRequest req) {
        if (req.source() != FireRequest.Source.ROD && req.source() != FireRequest.Source.ITEM) return req;
        ServerPlayerEntity user = req.player();
        String owner = owner(req.itemData());
        if (user == null || owner == null) return req;
        MinecraftServer server = req.world().getServer();
        ServerPlayerEntity ownerPlayer = online(server, owner);
        Ownership.Decision d = Ownership.decide(enabled(), owner, user.getUuidAsString(), ownerPlayer != null);
        if (d == Ownership.Decision.NORMAL) return req;
        String name = ownerPlayer != null ? ownerPlayer.getName().getString() : ownerName(req.itemData());
        if (d == Ownership.Decision.OWNER_OFFLINE) {
            user.sendMessage(Text.literal(Ownership.offlineMessage(name)).formatted(Formatting.RED), true);
            return null;
        }
        if (req.source() == FireRequest.Source.ITEM) {
            user.sendMessage(Text.literal("Fired by " + name + "'s aim").formatted(Formatting.GOLD), true);
            return req.withShooter(ownerPlayer); // railgun: from the owner's eyes along the owner's look
        }
        double range = req.settings().schema().get("aimRange") != null ? req.settings().getDouble("aimRange") : Targeting.RANGE;
        BlockPos target = Targeting.lookedAtBlock(ownerPlayer, range);
        if (target == null) {
            user.sendMessage(Text.literal(Ownership.noTargetMessage(name)).formatted(Formatting.RED), true);
            return null;
        }
        user.sendMessage(Text.literal("Fired where " + name + " is looking").formatted(Formatting.GOLD), true);
        UnstableWeapons.LOG.info("orbitalOwnership: {} used {}'s weapon, redirected to {} in {}", user.getName().getString(),
                name, target.toShortString(), ownerPlayer.getEntityWorld().getRegistryKey().getValue());
        return new FireRequest((ServerWorld) ownerPlayer.getEntityWorld(), target, FireRequest.topCentre(target), req.shooter(),
                req.settings(), req.itemData(), req.source());
    }
}
