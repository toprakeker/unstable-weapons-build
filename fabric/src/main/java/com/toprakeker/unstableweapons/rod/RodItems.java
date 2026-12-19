package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.compat.Stacks;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.rod.RodUses;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.function.Consumer;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/** Rod item helpers: uses / infinite on the item (data + damage bar), personal names, finding a rod by uuid. */
public final class RodItems {

    private RodItems() {
    }

    public static int uses(NbtCompound data) {
        return Nbt.integer(data, ArsenalIds.ITEM_USES, RodUses.DEFAULT);
    }

    public static boolean infinite(NbtCompound data) {
        return Nbt.bool(data, ArsenalIds.ITEM_INFINITE, false);
    }

    /** A fresh weapon item with uses, infinite flag and (optional) personal name. */
    public static ItemStack create(Weapon w, int uses, boolean infinite, String name, Consumer<NbtCompound> fill) {
        ItemStack stack = ItemData.create(w, d -> {
            d.putInt(ArsenalIds.ITEM_USES, RodUses.clamp(uses));
            if (infinite) d.putBoolean(ArsenalIds.ITEM_INFINITE, true);
            fill.accept(d);
        });
        applyUses(stack, RodUses.clamp(uses), infinite);
        if (name != null && !name.isBlank()) stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name));
        return stack;
    }

    /**
     * Shows the variant baked into the item (its override of the weapon's variant key, e.g. nuke.type=rings):
     * name "Nuke Shot (Rings)" (no suffix for default) and a "Variant: Rings" lore line. No variant: unchanged.
     *
     * @param baseName personal display name or null (= the weapon's default name)
     */
    public static void applyVariant(ItemStack stack, Weapon w, String variant, String baseName) {
        if (variant == null || variant.isEmpty()) return;
        String base = baseName != null && !baseName.isBlank() ? baseName : w.info().displayName();
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(com.toprakeker.unstableweapons.common.rod.WeaponVariants.displayName(base, variant)));
        String lore = com.toprakeker.unstableweapons.common.rod.WeaponVariants.loreLine(variant);
        stack.set(DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(java.util.List.of(
                Text.literal(lore).styled(s -> s.withColor(net.minecraft.util.Formatting.GRAY).withItalic(false)))));
    }

    /** Writes uses left / infinite to the item and shows them on the damage bar (fishing rods only). */
    public static void applyUses(ItemStack stack, int left, boolean infinite) {
        ItemData.edit(stack, d -> {
            d.putInt(ArsenalIds.ITEM_USES, left);
            if (infinite) d.putBoolean(ArsenalIds.ITEM_INFINITE, true);
            else d.remove(ArsenalIds.ITEM_INFINITE);
        });
        if (stack.isOf(Items.FISHING_ROD)) {
            stack.setDamage(RodUses.damage(left, infinite, stack.getMaxDamage()));
            if (infinite) Stacks.setUnbreakable(stack);
            else stack.remove(DataComponentTypes.UNBREAKABLE);
        } else if (infinite) {
            Stacks.setUnbreakable(stack);
        }
    }

    /** The stack with this item uuid in the player's inventory (hotbar, main, armour, offhand), or null. */
    public static ItemStack find(ServerPlayerEntity p, String uuid) {
        if (p == null || uuid == null) return null;
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty() && uuid.equals(ItemData.uuid(ItemData.read(s)))) return s;
        }
        ItemStack off = p.getOffHandStack();
        if (!off.isEmpty() && uuid.equals(ItemData.uuid(ItemData.read(off)))) return off;
        return null;
    }

    /**
     * Removes the rod with this uuid from the player's inventory at once, with the vanilla item-break sound and
     * particles (a rod in a hand breaks like a worn-out tool). Infinite rods stay.
     *
     * @return true when a rod was removed
     */
    public static boolean breakRod(ServerPlayerEntity p, String uuid) {
        ItemStack s = find(p, uuid);
        if (s == null || infinite(ItemData.read(s))) return false;
        if (s == p.getMainHandStack()) {
            VanillaRodMode.destroy(p, net.minecraft.util.Hand.MAIN_HAND, s);
        } else if (s == p.getOffHandStack()) {
            VanillaRodMode.destroy(p, net.minecraft.util.Hand.OFF_HAND, s);
        } else {
            var inv = p.getInventory();
            for (int i = 0; i < inv.size(); i++) {
                if (inv.getStack(i) == s) inv.setStack(i, ItemStack.EMPTY);
            }
            p.getEntityWorld().playSound(null, p.getX(), p.getY(), p.getZ(), net.minecraft.sound.SoundEvents.ENTITY_ITEM_BREAK.value(),
                    net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 0.8f + p.getEntityWorld().random.nextFloat() * 0.4f);
        }
        return true;
    }

    /** Base item the weapon is built on. */
    public static net.minecraft.item.Item baseItem(WeaponInfo info) {
        return switch (info.item()) {
            case CROSSBOW -> Items.CROSSBOW;
            case TOTEM -> Items.TOTEM_OF_UNDYING;
            default -> Items.FISHING_ROD;
        };
    }
}
