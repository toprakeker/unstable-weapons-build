package com.toprakeker.unstableweapons.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A crafting recipe for /orbital craft, written in config as "minecraft:tnt*16,minecraft:diamond*1". */
public final class Recipe {

    public record Ingredient(String id, int amount) {
    }

    private Recipe() {
    }

    /** @return null when the text is not a valid recipe */
    public static List<Ingredient> parse(String text) {
        if (text == null || text.isBlank()) return null;
        List<Ingredient> out = new ArrayList<>();
        for (String part : text.split(",")) {
            String p = part.trim().toLowerCase(Locale.ROOT);
            if (p.isEmpty()) continue;
            int star = p.lastIndexOf('*');
            String id = star < 0 ? p : p.substring(0, star).trim();
            int amount = 1;
            if (star >= 0) {
                try {
                    amount = Integer.parseInt(p.substring(star + 1).trim());
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            if (id.isEmpty() || amount < 1 || amount > 4096) return null;
            out.add(new Ingredient(id.contains(":") ? id : "minecraft:" + id, amount));
        }
        return out.isEmpty() ? null : out;
    }

    /** "x16 Tnt, x1 Netherite Block". */
    public static String describe(List<Ingredient> recipe) {
        List<String> parts = new ArrayList<>();
        for (Ingredient i : recipe) parts.add("x" + i.amount() + " " + prettyName(i.id()));
        return String.join(", ", parts);
    }

    /** "minecraft:redstone_block" -> "Redstone Block". */
    public static String prettyName(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }
}
