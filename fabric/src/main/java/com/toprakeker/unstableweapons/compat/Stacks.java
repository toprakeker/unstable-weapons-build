package com.toprakeker.unstableweapons.compat;

import com.mojang.authlib.GameProfile;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Unit;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Stacks {

    private Stacks() {
    }

    /** Player head profile of an online player. */
    public static ProfileComponent profile(GameProfile profile) {
        return ProfileComponent.ofStatic(profile);
    }

    public static void setUnbreakable(ItemStack stack) {
        stack.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
    }

    /** Protection {@code level} on {@code stack} (enchantments from the world's registry). */
    public static void addProtection(ItemStack stack, ServerWorld world, int level) {
        stack.addEnchantment(world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION), level);
    }

    /** Holds off death when held (totem of undying and, from 1.21.2, any death_protection item). */
    public static boolean savesFromDeath(ItemStack stack) {
        return stack.contains(DataComponentTypes.DEATH_PROTECTION);
    }

    /** Makes a totem copy useless as a totem. */
    public static void neverSaves(ItemStack stack) {
        stack.remove(DataComponentTypes.DEATH_PROTECTION);
    }
}
