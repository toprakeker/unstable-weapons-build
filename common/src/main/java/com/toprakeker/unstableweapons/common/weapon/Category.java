package com.toprakeker.unstableweapons.common.weapon;

import java.util.List;
import java.util.Locale;

/**
 * Weapons hurt or wreck what they hit; tools move, link or pick their victims. The one place that says which id is
 * which: menus ("Get weapons" / "Get tools", "Weapon settings" / "Tool settings"), help pages and docs read it. Ids,
 * commands, config keys and item data are the same for both.
 */
public enum Category {
    WEAPON("weapon", "weapons", "Weapons"),
    TOOL("tool", "tools", "Tools");

    /** Weapon ids in picker order. */
    public static final List<String> WEAPONS = List.of("nuke", "stab", "wither", "wolf", "railgun", "boss", "resonator", "airdefense");
    /** Tool ids in picker order. */
    public static final List<String> TOOLS = List.of("mafia", "thorns", "stasis", "stasistotem", "nulltotem", "magazine");
    /** Settings systems used only by tools (stasis also backs the stasis totem); every other system is a weapon's. */
    public static final List<String> TOOL_SYSTEMS = List.of("stasis", "thorns", "nullTotem", "mafia", "magazine");

    private final String noun, plural, title;

    Category(String noun, String plural, String title) {
        this.noun = noun;
        this.plural = plural;
        this.title = title;
    }

    /** "weapon" / "tool" */
    public String noun() {
        return noun;
    }

    /** "weapons" / "tools" */
    public String plural() {
        return plural;
    }

    /** "Weapons" / "Tools" */
    public String title() {
        return title;
    }

    /** Whether the id is in one of the two lists. */
    public static boolean known(String id) {
        String k = key(id);
        return WEAPONS.contains(k) || TOOLS.contains(k);
    }

    /** Category of a weapon / tool id; an id added later without a category counts as a weapon. */
    public static Category of(String id) {
        return TOOLS.contains(key(id)) ? TOOL : WEAPON;
    }

    /** Category of a settings system ({@code /orbital settings systems <id>}). */
    public static Category ofSystem(String system) {
        if (system == null) return WEAPON;
        for (String s : TOOL_SYSTEMS) if (s.equalsIgnoreCase(system)) return TOOL;
        return WEAPON;
    }

    private static String key(String id) {
        return id == null ? "" : id.toLowerCase(Locale.ROOT);
    }
}
