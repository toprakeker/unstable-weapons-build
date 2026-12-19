package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ChargedProjectilesComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/**
 * The mod's data on an item: CUSTOM_DATA -> {"unstableweapons": {weapon, uuid, overrides: {...}, ...}}.
 * A separate root compound, so Tovek Orbital Strike / Wither Cannon items are never mistaken for ours and vice versa.
 * Later features keep their per-item values (bobber position, uses left, linked coordinates, null-totem id, ...)
 * in the same compound through {@link #edit}.
 */
public final class ItemData {

    private ItemData() {
    }

    /** Fresh item for a weapon: base item from its info, default name, random uuid, then {@code fill}. */
    public static ItemStack create(Weapon weapon, Consumer<NbtCompound> fill) {
        var info = weapon.info();
        ItemStack stack = switch (info.item()) {
            case CROSSBOW -> new ItemStack(Items.CROSSBOW);
            case TOTEM -> new ItemStack(Items.TOTEM_OF_UNDYING);
            default -> new ItemStack(Items.FISHING_ROD);
        };
        NbtCompound data = new NbtCompound();
        data.putString(ArsenalIds.ITEM_WEAPON, info.id());
        data.putString(ArsenalIds.ITEM_UUID, UUID.randomUUID().toString());
        fill.accept(data);
        write(stack, data);
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(info.displayName()));
        switch (info.item()) {
            case FISHING_ROD -> stack.setDamage(stack.getMaxDamage() - 1); // one use left: red bar like TOS
            case CROSSBOW -> {
                stack.setDamage(464);
                stack.set(DataComponentTypes.CHARGED_PROJECTILES, ChargedProjectilesComponent.of(new ItemStack(Items.ARROW)));
            }
            default -> { }
        }
        weapon.decorate(stack);
        return stack;
    }

    /** Copy of our compound; empty when the item is not ours. */
    public static NbtCompound read(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new NbtCompound();
        NbtComponent c = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return new NbtCompound();
        return Nbt.compound(c.copyNbt(), ArsenalIds.MOD_ID).orElseGet(NbtCompound::new);
    }

    /** Replaces our compound, keeping any other mod's custom data on the stack. */
    public static void write(ItemStack stack, NbtCompound data) {
        NbtComponent c = stack.get(DataComponentTypes.CUSTOM_DATA);
        NbtCompound root = c == null ? new NbtCompound() : c.copyNbt();
        root.put(ArsenalIds.MOD_ID, data);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(root));
    }

    /** Read-modify-write of our compound. */
    public static void edit(ItemStack stack, Consumer<NbtCompound> change) {
        NbtCompound data = read(stack);
        change.accept(data);
        write(stack, data);
    }

    /** Weapon id, or null when the item is not ours. */
    public static String weaponId(ItemStack stack) {
        return Nbt.string(read(stack), ArsenalIds.ITEM_WEAPON).filter(s -> !s.isEmpty()).orElse(null);
    }

    public static String uuid(NbtCompound data) {
        return Nbt.string(data, ArsenalIds.ITEM_UUID).filter(s -> !s.isEmpty()).orElse(null);
    }

    /** Per-item setting overrides (stored as strings, parsed by the weapon's schema). */
    public static Map<String, Object> overrides(NbtCompound data) {
        Map<String, Object> out = new LinkedHashMap<>();
        NbtCompound o = Nbt.compound(data, ArsenalIds.ITEM_OVERRIDES).orElse(null);
        if (o == null) return out;
        for (String k : o.getKeys()) Nbt.string(o, k).ifPresent(v -> out.put(k, v));
        return out;
    }

    public static void putOverrides(NbtCompound data, Map<String, ?> overrides) {
        if (overrides.isEmpty()) return;
        NbtCompound o = Nbt.compound(data, ArsenalIds.ITEM_OVERRIDES).orElseGet(NbtCompound::new);
        overrides.forEach((k, v) -> o.putString(k, String.valueOf(v)));
        data.put(ArsenalIds.ITEM_OVERRIDES, o);
    }
}
