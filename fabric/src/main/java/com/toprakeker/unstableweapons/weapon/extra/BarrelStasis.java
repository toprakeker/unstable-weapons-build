package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.compat.Stacks;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.UUID;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Manual totem stasis (Orbital+, /oconfig totemStasis): a regular totem put into a POWERED barrel stays in the
 * barrel as an un-interactable copy (no death protection, cannot be clicked out or pulled by hoppers) while the
 * player gets the original back, linked to the copy. Comparators beside the barrel read the copy (signal 1).
 * When the linked totem pops anywhere, the copy is removed: the comparator turns off and whatever it drives
 * fires. Links: ArsenalState section totemStasis, link id -> "dimension;x;y;z".
 */
public final class BarrelStasis {

    private BarrelStasis() {
    }

    private static boolean enabled() {
        return UnstableWeapons.get().config().global().getBool("totemStasis");
    }

    public static boolean isCopy(ItemStack s) {
        return s != null && !s.isEmpty() && s.isOf(Items.TOTEM_OF_UNDYING)
                && Nbt.string(ItemData.read(s), WeaponKeys.STASIS_COPY).filter(v -> !v.isEmpty()).isPresent();
    }

    /** Every server tick: players looking into a powered barrel that holds a plain totem arm it. */
    public static void tick(MinecraftServer server) {
        if (!enabled()) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!(p.currentScreenHandler instanceof GenericContainerScreenHandler g)) continue;
            if (!(g.getInventory() instanceof BarrelBlockEntity barrel) || !(barrel.getWorld() instanceof ServerWorld w)) continue;
            BlockPos pos = barrel.getPos();
            if (!w.isReceivingRedstonePower(pos)) continue;
            for (int i = 0; i < barrel.size(); i++) {
                ItemStack s = barrel.getStack(i);
                if (!s.isOf(Items.TOTEM_OF_UNDYING) || isCopy(s)) continue;
                arm(server, p, w, pos, barrel, i, s);
            }
        }
    }

    private static void arm(MinecraftServer server, ServerPlayerEntity p, ServerWorld w, BlockPos pos,
                            BarrelBlockEntity barrel, int slot, ItemStack original) {
        String link = Nbt.string(ItemData.read(original), WeaponKeys.TOTEM_LINK).filter(v -> !v.isEmpty())
                .orElse(UUID.randomUUID().toString());
        ItemStack keep = original.copy();
        ItemData.edit(keep, d -> d.putString(WeaponKeys.TOTEM_LINK, link));
        ItemStack copy = original.copyWithCount(1);
        Stacks.neverSaves(copy); // a copy never saves anyone (no dupe)
        ItemData.edit(copy, d -> {
            d.remove(WeaponKeys.TOTEM_LINK);
            d.putString(WeaponKeys.STASIS_COPY, link);
        });
        copy.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Totem Stasis").formatted(Formatting.LIGHT_PURPLE));
        copy.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        barrel.setStack(slot, copy);
        barrel.markDirty();
        if (!p.getInventory().insertStack(keep)) p.dropItem(keep, false);
        ArsenalState st = ArsenalState.get(server);
        st.section(WeaponKeys.SECTION_TOTEM_STASIS).putString(link,
                w.getRegistryKey().getValue() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
        st.markDirty();
        p.sendMessage(Text.literal("Totem stasis armed at " + pos.toShortString()).formatted(Formatting.LIGHT_PURPLE), true);
        UnstableWeapons.LOG.info("totem stasis armed by {} at {} {} {} (link {})", p.getName().getString(), pos.getX(),
                pos.getY(), pos.getZ(), link);
    }

    /** The linked totem popped: empty its barrel copies. */
    public static void onPop(MinecraftServer server, String link, LivingEntity holder) {
        if (!enabled()) return;
        ArsenalState st = ArsenalState.get(server);
        NbtCompound sec = st.section(WeaponKeys.SECTION_TOTEM_STASIS);
        String where = Nbt.string(sec, link).orElse("");
        if (where.isEmpty()) return;
        sec.remove(link);
        st.markDirty();
        String[] f = where.split(";");
        if (f.length != 4) return;
        Identifier dim = Identifier.tryParse(f[0]);
        ServerWorld w = dim == null ? null : server.getWorld(RegistryKey.of(RegistryKeys.WORLD, dim));
        if (w == null) return;
        BlockPos pos = new BlockPos(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]));
        BlockEntity be = w.getBlockEntity(pos);
        int removed = 0;
        if (be instanceof BarrelBlockEntity barrel) {
            for (int i = 0; i < barrel.size(); i++) {
                ItemStack s = barrel.getStack(i);
                if (link.equals(Nbt.string(ItemData.read(s), WeaponKeys.STASIS_COPY).orElse(""))) {
                    barrel.setStack(i, ItemStack.EMPTY);
                    removed++;
                }
            }
            barrel.markDirty();
            w.updateComparators(pos, w.getBlockState(pos).getBlock());
        }
        WeaponSupport.done("totemstasis", "barrel", pos.getX(), pos.getY(), pos.getZ(),
                removed + " copy removed after " + holder.getName().getString() + "'s totem popped");
    }
}
