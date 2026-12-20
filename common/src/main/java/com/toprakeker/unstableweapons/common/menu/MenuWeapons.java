package com.toprakeker.unstableweapons.common.menu;

import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.common.weapon.Category;
import java.util.ArrayList;
import java.util.List;

/** Names, icons and one-line descriptions of the weapons, tools and variants for the "Get weapons" / "Get tools" pages. */
public final class MenuWeapons {

    /** Picker order: the weapons, then the tools ({@link Category}); ids registered later follow in registry order. */
    public static final List<String> ORDER;

    static {
        List<String> o = new ArrayList<>(Category.WEAPONS);
        o.addAll(Category.TOOLS);
        ORDER = List.copyOf(o);
    }

    private MenuWeapons() {
    }

    /** Weapons in picker order. */
    public static List<String> ordered(List<String> registered) {
        List<String> out = new ArrayList<>();
        for (String id : ORDER) if (registered.contains(id)) out.add(id);
        for (String id : registered) if (!out.contains(id)) out.add(id);
        return out;
    }

    /** The weapons or the tools among the registered ids, in picker order. */
    public static List<String> ordered(List<String> registered, Category category) {
        List<String> out = new ArrayList<>();
        for (String id : ordered(registered)) if (Category.of(id) == category) out.add(id);
        return out;
    }

    public static String name(String id, String fallback) {
        return switch (id) {
            case "nuke" -> "Nuke";
            case "stab" -> "Stab";
            case "wither" -> "Wither Cannon";
            case "wolf" -> "Orbital Wolves";
            case "railgun" -> "Railgun";
            case "boss" -> "Boss Cannon";
            case "resonator" -> "Sonic Resonator";
            case "airdefense" -> "Air Defense";
            case "mafia" -> "Mafia Rod";
            case "thorns" -> "Thorns Machine";
            case "stasis" -> "Stasis Rod";
            case "stasistotem" -> "Stasis Totem";
            case "nulltotem" -> "Totem of Null";
            case "magazine" -> "Magazine Rod";
            default -> fallback == null ? MenuText.humanize(id) : MenuText.capital(fallback);
        };
    }

    public static String item(String id) {
        return switch (id) {
            case "nuke" -> "minecraft:tnt";
            case "stab" -> "minecraft:pointed_dripstone";
            case "wither" -> "minecraft:wither_skeleton_skull";
            case "wolf" -> "minecraft:bone";
            case "railgun" -> "minecraft:crossbow";
            case "boss" -> "minecraft:warden_spawn_egg";
            case "resonator" -> "minecraft:sculk_shrieker";
            case "airdefense" -> "minecraft:firework_rocket";
            case "mafia" -> "minecraft:lead";
            case "thorns" -> "minecraft:cactus";
            case "stasis" -> "minecraft:ender_pearl";
            case "stasistotem", "nulltotem" -> "minecraft:totem_of_undying";
            case "magazine" -> "minecraft:chest";
            default -> "minecraft:fishing_rod";
        };
    }

    /** What the weapon does, one short sentence. */
    public static String description(String id) {
        return switch (id) {
            case "nuke" -> "Rains rings of TNT down on the target.";
            case "stab" -> "Digs a TNT shaft straight down to bedrock.";
            case "wither" -> "Fires a bowl of wither skulls at the target.";
            case "wolf" -> "Drops a pack of strong wolves on the target.";
            case "railgun" -> "A crossbow that fires a burst of fast arrows.";
            case "boss" -> "Spawns bosses at the target.";
            case "resonator" -> "Hits everyone under the ring, including you; above the ring you are safe. Ignores armor, 1 totem per pulse.";
            case "airdefense" -> "A flak fountain: a cloud of exploding TNT in the sky hits flyers; no block damage.";
            case "mafia" -> "Hook a player, reel: they fall into the void.";
            case "thorns" -> "Hurts the chosen players from anywhere.";
            case "stasis" -> "Teleports you to a saved spot.";
            case "stasistotem" -> "When it pops it teleports you to a saved spot.";
            case "nulltotem" -> "When it pops the chosen players fall into the void.";
            case "magazine" -> "Fires the strikes in your magazine.";
            default -> "";
        };
    }

    /** How the item is used, one short sentence. */
    public static String howTo(String id) {
        return switch (id) {
            case "railgun" -> "Use the crossbow while looking at the target.";
            case "stasistotem", "nulltotem" -> "Hold it in a hand; it works when it pops.";
            case "mafia", "thorns" -> "Cast at the victim, reel to fire.";
            case "stasis" -> "Cast the rod, use it again to teleport.";
            default -> "Look at the target, cast, use again to fire.";
        };
    }

    /** Pick-the-victims weapons. */
    public static boolean needsVictims(String id) {
        return id.equals("thorns") || id.equals("nulltotem");
    }

    /** Weapons with a saved teleport spot. */
    public static boolean hasSpot(String id) {
        return id.equals("stasis") || id.equals("stasistotem");
    }

    public static String variantItem(String weapon, String variant) {
        String key = weapon + ":" + variant;
        return switch (key) {
            case "nuke:default" -> "minecraft:tnt";
            case "nuke:rings" -> "minecraft:target";
            case "nuke:mushroom" -> "minecraft:red_mushroom";
            case "nuke:supernova" -> "minecraft:nether_star";
            case "nuke:redstone" -> "minecraft:redstone_block";
            case "nuke:compressed" -> "minecraft:anvil";
            case "stab:default" -> "minecraft:pointed_dripstone";
            case "stab:square" -> "minecraft:iron_block";
            case "stab:circle" -> "minecraft:snowball";
            case "stab:wide_circle" -> "minecraft:slime_ball";
            case "stab:star" -> "minecraft:firework_star";
            case "stab:spiral" -> "minecraft:nautilus_shell";
            case "wither:default" -> "minecraft:wither_skeleton_skull";
            case "wither:scatter" -> "minecraft:skeleton_skull";
            case "boss:wither" -> "minecraft:wither_spawn_egg";
            case "boss:warden" -> "minecraft:warden_spawn_egg";
            case "boss:creaking" -> "minecraft:creaking_spawn_egg";
            default -> item(weapon);
        };
    }

    public static String variantDescription(String weapon, String variant) {
        return switch (weapon + ":" + variant) {
            case "nuke:default" -> "Classic: TNT rings spread out at random.";
            case "nuke:rings" -> "Perfectly even rings, the same every time.";
            case "nuke:mushroom" -> "A tall stem with a wide cap slammed down.";
            case "nuke:supernova" -> "A huge sphere that lands far out.";
            case "nuke:redstone" -> "Rings slammed straight down, hard.";
            case "nuke:compressed" -> "Waves of TNT dig one deep, narrow hole.";
            case "stab:default" -> "One shaft down to bedrock.";
            case "stab:square" -> "A 5 x 5 grid of shafts.";
            case "stab:circle" -> "A round pit about 50 blocks wide.";
            case "stab:wide_circle" -> "A bigger round pit, about 100 blocks wide.";
            case "stab:star" -> "A star-shaped pit.";
            case "stab:spiral" -> "Three spiral arms.";
            case "wither:default" -> "An even bowl of skulls with extra blasts.";
            case "wither:scatter" -> "Skulls spread at random, normal blasts.";
            case "boss:wither" -> "Spawns withers.";
            case "boss:warden" -> "Spawns wardens.";
            case "boss:creaking" -> "Spawns creakings.";
            default -> "The " + WeaponVariants.label(variant) + " variant.";
        };
    }
}
