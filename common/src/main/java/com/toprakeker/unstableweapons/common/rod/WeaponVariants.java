package com.toprakeker.unstableweapons.common.rod;

import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.weapon.BossTypes;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Variants a weapon can be given / fired / linked with: {@code /orbital give P nuke rings}. A variant is the value of
 * one setting of the weapon's system, stored on the item as a per-item override (the same thing as
 * {@code nuke.type=rings}), so the item always fires that variant whatever the global setting says.
 * <pre>
 * nuke   -> osc nuke.type          (Patterns.NUKES)
 * stab   -> osc stab.type          (Patterns.STABS)
 * wither -> withercannon type      (Patterns.WITHERS)
 * boss   -> boss type              (BossTypes.IDS)
 * </pre>
 * Every other weapon has no variant.
 */
public final class WeaponVariants {

    /** One weapon's variant setting. */
    public record Spec(String weapon, String key, Supplier<List<String>> ids) {
    }

    private static final Map<String, Spec> SPECS = Map.of(
            "nuke", new Spec("nuke", "nuke.type", Patterns.NUKES::ids),
            "stab", new Spec("stab", "stab.type", Patterns.STABS::ids),
            "wither", new Spec("wither", "type", Patterns.WITHERS::ids),
            "boss", new Spec("boss", "type", () -> BossTypes.IDS));

    private WeaponVariants() {
    }

    /** @return null when the weapon has no variants */
    public static Spec of(String weaponId) {
        return weaponId == null ? null : SPECS.get(weaponId.toLowerCase(Locale.ROOT));
    }

    /** Valid variant ids of a weapon, empty when it has none. */
    public static List<String> ids(String weaponId) {
        Spec s = of(weaponId);
        return s == null ? List.of() : s.ids().get();
    }

    /** The setting key a variant is stored under, or null. */
    public static String key(String weaponId) {
        Spec s = of(weaponId);
        return s == null ? null : s.key();
    }

    /** Canonical id of {@code word} in {@code valid} (case-insensitive, '-' = '_'), or null. */
    public static String resolve(List<String> valid, String word) {
        if (word == null) return null;
        String w = word.toLowerCase(Locale.ROOT).replace('-', '_');
        for (String v : valid) if (v.equalsIgnoreCase(w)) return v;
        return null;
    }

    /** "Unknown nuke variant 'x'! Use one of: default, rings, ..." or the no-variant message. */
    public static String unknown(String weaponId, String word) {
        List<String> valid = ids(weaponId);
        if (valid.isEmpty()) return "Unknown argument '" + word + "': " + weaponId + " has no variants";
        return "Unknown " + weaponId + " variant '" + word + "'! Use one of: " + String.join(", ", valid);
    }

    /** "wide_circle" -> "Wide Circle". */
    public static String label(String id) {
        if (id == null || id.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String part : id.split("[_\\-\\s]+")) {
            if (part.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return b.toString();
    }

    /** The item name with the variant: "Nuke Shot" + rings = "Nuke Shot (Rings)"; no suffix for none / default. */
    public static String displayName(String base, String variant) {
        if (variant == null || variant.isEmpty() || variant.equalsIgnoreCase("default")) return base;
        return base + " (" + label(variant) + ")";
    }

    /** Lore line of an item with a baked variant, or null when it has none. */
    public static String loreLine(String variant) {
        return variant == null || variant.isEmpty() ? null : "Variant: " + label(variant);
    }

    /** The variant baked into an item's overrides (also an old {@code nuke.type=rings}), or null. */
    public static String fromOverrides(String weaponId, Map<String, ?> overrides) {
        String key = key(weaponId);
        if (key == null || overrides == null) return null;
        Object v = overrides.get(key);
        return v == null ? null : String.valueOf(v);
    }
}
