package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.common.menu.Icon;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/** Turns menu {@link Icon}s into item stacks, and makes / recognises the "Weapon Menu" star. */
public final class MenuItems {

    /** CUSTOM_DATA key of the Weapon Menu star (its own root key, never a weapon). */
    public static final String MENU_TAG = "uw_menu";

    private MenuItems() {
    }

    static MutableText text(String s, String color) {
        Formatting f = color == null ? null : Formatting.byName(color);
        return Text.literal(s).styled(st -> st.withItalic(false).withColor(f == null ? Formatting.WHITE : f));
    }

    public static ItemStack stack(Icon icon, MinecraftServer server) {
        Identifier id = Identifier.tryParse(icon.item());
        Item item = id == null ? Items.PAPER : Registries.ITEM.getOptionalValue(id).orElse(Items.PAPER);
        ItemStack s = new ItemStack(item, icon.count());
        s.set(DataComponentTypes.CUSTOM_NAME, text(icon.name(), icon.color()));
        if (!icon.lore().isEmpty()) {
            List<Text> lines = new ArrayList<>();
            for (Icon.Line l : icon.lore()) lines.add(text(l.text(), l.color()));
            s.set(DataComponentTypes.LORE, new LoreComponent(lines));
        }
        if (icon.glint()) s.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (icon.head() != null && server != null) {
            try {
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(UUID.fromString(icon.head()));
                if (p != null) s.set(DataComponentTypes.PROFILE, ProfileComponent.ofStatic(p.getGameProfile()));
            } catch (IllegalArgumentException ignored) {
                // not a uuid: plain head
            }
        }
        return s;
    }

    /** The Weapon Menu star: right click opens the menu. */
    public static ItemStack menuStar() {
        ItemStack s = stack(Icon.of("minecraft:nether_star", "Weapon Menu").color("aqua")
                .lore("Right click to open the menu", "yellow").glint(true), null);
        NbtCompound nbt = new NbtCompound();
        nbt.putBoolean(MENU_TAG, true);
        s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
        return s;
    }

    public static boolean isMenuStar(ItemStack s) {
        if (s == null || s.isEmpty() || !s.isOf(Items.NETHER_STAR)) return false;
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        return c != null && c.copyNbt().contains(MENU_TAG);
    }
}
