package com.toprakeker.unstableweapons.rod;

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
        return data.getInt(ArsenalIds.ITEM_USES, RodUses.DEFAULT);
    }

    public static boolean infinite(NbtCompound data) {
        return data.getBoolean(ArsenalIds.ITEM_INFINITE, false);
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

    /** Writes uses left / infinite to the item and shows them on the damage bar (fishing rods only). */
    public static void applyUses(ItemStack stack, int left, boolean infinite) {
        ItemData.edit(stack, d -> {
            d.putInt(ArsenalIds.ITEM_USES, left);
            if (infinite) d.putBoolean(ArsenalIds.ITEM_INFINITE, true);
            else d.remove(ArsenalIds.ITEM_INFINITE);
        });
        if (stack.isOf(Items.FISHING_ROD)) {
            stack.setDamage(RodUses.damage(left, infinite, stack.getMaxDamage()));
            if (infinite) stack.set(DataComponentTypes.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
            else stack.remove(DataComponentTypes.UNBREAKABLE);
        } else if (infinite) {
            stack.set(DataComponentTypes.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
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

    /** Base item the weapon is built on. */
    public static net.minecraft.item.Item baseItem(WeaponInfo info) {
        return switch (info.item()) {
            case CROSSBOW -> Items.CROSSBOW;
            case TOTEM -> Items.TOTEM_OF_UNDYING;
            default -> Items.FISHING_ROD;
        };
    }
}
