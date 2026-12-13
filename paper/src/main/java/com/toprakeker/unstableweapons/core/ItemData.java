package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * The plugin's data on an item: PersistentDataContainer keys in the "unstableweapons" namespace (weapon, uuid,
 * overrides = nested container of key -> string, stasis_x/y/z, ...). Other plugins' keys (Tovek Orbital Strike,
 * Wither Cannon) live in their own namespaces, so items never collide. Snapshot reads return an {@link Snapshot}
 * map; writes go through {@link #edit}.
 */
public final class ItemData {

    private static Plugin plugin;

    private ItemData() {
    }

    public static void init(Plugin p) {
        plugin = p;
    }

    public static NamespacedKey key(String name) {
        return new NamespacedKey(plugin, name);
    }

    /** Plain copy of our keys: String / Integer / Double values, "overrides" as a Map. */
    public static final class Snapshot extends LinkedHashMap<String, Object> {
        public int getInt(String key, int fallback) {
            return get(key) instanceof Number n ? n.intValue() : fallback;
        }

        public double getDouble(String key, double fallback) {
            return get(key) instanceof Number n ? n.doubleValue() : fallback;
        }

        public String getString(String key) {
            Object v = get(key);
            return v == null ? null : String.valueOf(v);
        }

        @SuppressWarnings("unchecked")
        public Map<String, Object> overrides() {
            return get(ArsenalIds.ITEM_OVERRIDES) instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        }
    }

    public static ItemStack create(Weapon weapon, Consumer<PersistentDataContainer> fill) {
        var info = weapon.info();
        Material base = switch (info.item()) {
            case CROSSBOW -> Material.CROSSBOW;
            case TOTEM -> Material.TOTEM_OF_UNDYING;
            default -> Material.FISHING_ROD;
        };
        ItemStack stack = new ItemStack(base);
        stack.editMeta(meta -> {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(key(ArsenalIds.ITEM_WEAPON), PersistentDataType.STRING, info.id());
            pdc.set(key(ArsenalIds.ITEM_UUID), PersistentDataType.STRING, UUID.randomUUID().toString());
            fill.accept(pdc);
            // plain custom name, exactly what an anvil rename produces (italic, white)
            meta.displayName(Component.text(info.displayName()).decoration(TextDecoration.ITALIC, true).color(NamedTextColor.WHITE));
            if (meta instanceof Damageable d) {
                if (base == Material.FISHING_ROD) d.setDamage(base.getMaxDurability() - 1);
                if (base == Material.CROSSBOW) d.setDamage(464);
            }
            if (meta instanceof CrossbowMeta cm) cm.addChargedProjectile(new ItemStack(Material.ARROW));
        });
        weapon.decorate(stack);
        return stack;
    }

    public static void edit(ItemStack stack, Consumer<PersistentDataContainer> change) {
        stack.editMeta(meta -> change.accept(meta.getPersistentDataContainer()));
    }

    /** Weapon id, or null when the item is not ours. */
    public static String weaponId(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return null;
        return stack.getItemMeta().getPersistentDataContainer().get(key(ArsenalIds.ITEM_WEAPON), PersistentDataType.STRING);
    }

    public static Snapshot read(ItemStack stack) {
        Snapshot out = new Snapshot();
        if (stack == null || !stack.hasItemMeta()) return out;
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        for (NamespacedKey k : pdc.getKeys()) {
            if (!k.getNamespace().equals(plugin.getName().toLowerCase(java.util.Locale.ROOT))) continue;
            Object v = value(pdc, k);
            if (v != null) out.put(k.getKey(), v);
        }
        return out;
    }

    private static Object value(PersistentDataContainer pdc, NamespacedKey k) {
        if (pdc.has(k, PersistentDataType.STRING)) return pdc.get(k, PersistentDataType.STRING);
        if (pdc.has(k, PersistentDataType.INTEGER)) return pdc.get(k, PersistentDataType.INTEGER);
        if (pdc.has(k, PersistentDataType.DOUBLE)) return pdc.get(k, PersistentDataType.DOUBLE);
        if (pdc.has(k, PersistentDataType.TAG_CONTAINER)) {
            PersistentDataContainer inner = pdc.get(k, PersistentDataType.TAG_CONTAINER);
            Map<String, Object> m = new LinkedHashMap<>();
            for (NamespacedKey ik : inner.getKeys()) {
                Object v = value(inner, ik);
                if (v != null) m.put(ik.getKey(), v);
            }
            return m;
        }
        return null;
    }

    public static void putOverrides(PersistentDataContainer pdc, Map<String, ?> overrides) {
        if (overrides.isEmpty()) return;
        PersistentDataContainer inner = pdc.getAdapterContext().newPersistentDataContainer();
        // keys with dots are valid NamespacedKey paths
        overrides.forEach((k, v) -> inner.set(key(k.toLowerCase(java.util.Locale.ROOT)), PersistentDataType.STRING, String.valueOf(v)));
        pdc.set(key(ArsenalIds.ITEM_OVERRIDES), PersistentDataType.TAG_CONTAINER, inner);
    }
}
