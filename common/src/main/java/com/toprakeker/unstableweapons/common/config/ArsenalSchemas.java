package com.toprakeker.unstableweapons.common.config;

import com.toprakeker.unstableweapons.common.DurationParser;
import com.toprakeker.unstableweapons.common.Recipe;
import com.toprakeker.unstableweapons.common.pattern.NukePattern;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.rod.RodModeNames;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every setting the mod knows, shared by Fabric and Paper. GLOBAL backs {@code /oconfig <key> <value>}; each
 * system backs {@code /orbital settings systems <system> <key> <value>}. To add a setting: add one key below.
 * To add a weapon system: create a schema and put it into {@link #SYSTEMS} (before the config is loaded).
 */
public final class ArsenalSchemas {

    public static final String OSC = "osc";
    public static final String WOLF = "wolf";
    public static final String RAILGUN = "railgun";
    public static final String STASIS = "stasis";
    public static final String WITHER_CANNON = "withercannon";

    public static final SettingsSchema GLOBAL = new SettingsSchema("global")
            .add(SettingKey.choice("rod", "unstable", RodModeNames::ids,
                    "rod behaviour: vanilla (one bobber per player) or a registered rod mode"))
            .add(SettingKey.decimal("rod.delay", 0.75, 0, 60,
                    "seconds between casting a cast-trigger rod (nuke, stab, wolf, stasis) and the strike"))
            .add(SettingKey.integer("rod.aimRange", 512, 0, 4096,
                    "unstable rods: blocks to look for the target when casting (0 = the bobber's spot is the target)"))
            .add(SettingKey.bool("rod.glow", false,
                    "bobbers of armed Unstable rods glow (seen through walls by every player)"))
            .add(SettingKey.bool("performanceMode", false,
                    "lag reducer: explosions of orbital TNT / skulls drop no block items"))
            .add(SettingKey.bool("orbitalOwnership", false,
                    "weapons used by someone else fire where their owner is looking (refused while the owner is offline)"))
            .add(SettingKey.bool("pearl.disappear", false, "thrown ender pearls vanish when the thrower dies"))
            .add(SettingKey.bool("messages.proximity", false,
                    "chat, join / leave and death messages only reach players within range"))
            .add(SettingKey.decimal("messages.proximity.range", 50, 0, 1_000_000, "proximity message range (blocks)"))
            .add(SettingKey.bool("death.sound", true, "play a sound around a player who dies (always on with deathban)"))
            .add(SettingKey.bool("death.kick", false, "kick players right after they die"))
            .add(SettingKey.text("death.sound.id", "minecraft:entity.wither.spawn", "sound played on death"))
            .add(SettingKey.decimal("death.sound.range", 500, 0, 1_000_000, "death sound range (blocks)"))
            .add(SettingKey.bool("deathban", false, "ban players after deathban.deaths deaths"))
            .add(SettingKey.text("deathban.duration", "-1", "-2 kick, -1 permanent, or 45s / 30m / 2h / 7d",
                    v -> DurationParser.parse(v) == null ? "Invalid format! Use format like: -2, -1, 30s, 5m, 1h, 7d" : null))
            .add(SettingKey.text("deathban.message", "You Died! You have been Banned for %death.ban.duration%.",
                    "kick / ban message; %death.ban.duration% is replaced"))
            .add(SettingKey.integer("deathban.delay", 0, 0, 86_400, "seconds between death and ban"))
            .add(SettingKey.integer("deathban.deaths", 1, 1, 1000, "deaths until the ban"))
            .add(SettingKey.bool("recipe", false, "allow /orbital craft"))
            .add(SettingKey.text("recipe.nuke", "minecraft:tnt*16,minecraft:netherite_block*1,minecraft:redstone_block*1",
                    "ingredients of /orbital craft nuke", ArsenalSchemas::recipeError))
            .add(SettingKey.text("recipe.stab", "minecraft:tnt*7,minecraft:netherite_block*1,minecraft:diamond*1",
                    "ingredients of /orbital craft stab", ArsenalSchemas::recipeError));

    private static final Map<String, SettingsSchema> SYSTEMS_MUTABLE = new LinkedHashMap<>();
    /** Weapon systems by id, in command order. */
    public static final Map<String, SettingsSchema> SYSTEMS = Collections.unmodifiableMap(SYSTEMS_MUTABLE);

    static {
        system(new SettingsSchema(OSC)
                .add(SettingKey.bool("multi-dimensional", true, "nuke / stab also fire outside the Overworld"))
                .add(SettingKey.integer("nuke.size", NukePattern.DEFAULT_SIZE, NukePattern.MIN_SIZE, NukePattern.MAX_SIZE,
                        "rings in the nuke"))
                .add(SettingKey.choice("nuke.type", "default", Patterns.NUKES::ids, "nuke shape"))
                .add(SettingKey.integer("nuke.delay", 0, 0, 72_000, "ticks before the nuke spawns"))
                .add(SettingKey.integer("nuke.height", 72, 1, 512, "spawn height above the target"))
                .add(SettingKey.integer("nuke.fuse", 80, 0, 1200, "nuke TNT fuse ticks"))
                .add(SettingKey.choice("stab.type", "default", Patterns.STABS::ids, "stab shape"))
                .add(SettingKey.integer("stab.delay", 0, 0, 72_000, "ticks before the stab spawns"))
                .add(SettingKey.integer("stab.depth", 0, 0, 4064, "non-air levels hit from the top, 0 = whole column"))
                .add(SettingKey.integer("stab.tntPerBlock", 4, 1, 64, "TNT per non-air level"))
                .add(SettingKey.text("stab.roofBlocks", "minecraft:obsidian",
                        "comma separated blocks that stop the column (the roof level is still hit)"))
                .add(SettingKey.bool("stab.ignoreHurtCooldown", true,
                        "every stab blast skips the 0.5 s damage cooldown (at most one totem per 0.5 s)")));
        system(new SettingsSchema(WOLF)
                .add(SettingKey.integer("amount", 150, 1, 500, "wolves per strike"))
                .add(SettingKey.integer("delay", 0, 0, 72_000, "ticks before the wolves spawn"))
                .add(SettingKey.bool("armor", true, "wolves wear wolf armour")));
        system(new SettingsSchema(RAILGUN)
                .add(SettingKey.integer("amount", 45, 1, 500, "arrows per shot"))
                .add(SettingKey.integer("delay", 82, 0, 72_000, "ticks between using the railgun and the arrows"))
                .add(SettingKey.decimal("velocity", 1500, 0.1, 100_000, "arrow speed (blocks/tick)"))
                .add(SettingKey.decimal("damage", 1500, 0, 1_000_000, "arrow base damage"))
                .add(SettingKey.decimal("precision", 1.0, 0, 50, "scatter radius of the arrows (0 = all on the crosshair)")));
        system(new SettingsSchema(STASIS)
                .add(SettingKey.integer("delay", 0, 0, 72_000, "ticks before the teleport")));
        // Orbital Wither Cannon 1.0.8 config (withercannon.json / config.yml): the same 7 keys, names, defaults,
        // limits and meaning (WitherCannon README "Config"); type / delay / durability are Unstable Weapons extras.
        // skulls: 1-2500 here as in WC Paper; the Fabric build clamps it to 1500 like WC Fabric (CannonConfig.clamp).
        system(new SettingsSchema(WITHER_CANNON)
                .add(SettingKey.choice("type", "default", Patterns.WITHERS::ids,
                        "default = Wither Cannon 1.0.8 (even bowl + extra blast); scatter = random azimuths, vanilla blasts"))
                .add(SettingKey.integer("shots", 10, 1, 100, "salvos per rod"))
                .add(SettingKey.integer("skulls", 1500, 1, 2500,
                        "skulls per salvo at the default radius; other radii scale this to keep the same density"))
                .add(SettingKey.decimal("radius", 57, 4, 200, "default rim landing radius (blocks)"))
                .add(SettingKey.integer("flightTicks", 100, 5, 400,
                        "ticks for the rim to land at the default radius (sets the skull speed for every radius)"))
                .add(SettingKey.integer("maxLiveSkulls", 4000, 0, 50_000,
                        "most cannon skulls flying at once (all cannons); over it salvos spawn fewer skulls"))
                .add(SettingKey.decimal("extraBlastPower", 2.0, 0, 20,
                        "extra explosion where each skull explodes, on top of its own blast (TNT is 4, 0 = off)"))
                .add(SettingKey.decimal("range", 400, 8, 1024, "max aim distance (blocks)"))
                .add(SettingKey.integer("delay", 0, 0, 72_000, "ticks before the first salvo"))
                .alias("aimRange", "range")); // name of `range` up to 0.1.0 (rod code still asks for aimRange)
        // patterns agent: osc explosion power / damage, stab TNT budget
        com.toprakeker.unstableweapons.common.pattern.OscPatternSettings.register();
        // Sonic Resonator (before WeaponSystems, which adds the durability key to every system)
        com.toprakeker.unstableweapons.common.resonator.ResonatorSettings.register();
        // Air Defense flak fountain (also before WeaponSystems)
        com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings.register();
        // weapons agent: boss, thorns, nullTotem, mafia, magazine + extra keys (keep last: it fills in durability)
        com.toprakeker.unstableweapons.common.weapon.WeaponSystems.register();
    }

    private ArsenalSchemas() {
    }

    /** Registers a weapon system schema. Call before the config is loaded (static init or mod init). */
    public static synchronized SettingsSchema system(SettingsSchema schema) {
        if (SYSTEMS_MUTABLE.putIfAbsent(schema.id(), schema) != null) {
            throw new IllegalArgumentException("system '" + schema.id() + "' registered twice");
        }
        return schema;
    }

    /** Item id check for recipe settings; the platforms plug in their item registry (globals). Default: any id. */
    public static volatile java.util.function.Predicate<String> itemExists = id -> true;

    private static String recipeError(String v) {
        java.util.List<Recipe.Ingredient> r = Recipe.parse(v);
        if (r == null) return "Invalid recipe! Use format like: minecraft:tnt*16,minecraft:diamond*1";
        // itemExists is still null while GLOBAL validates its defaults during class init (field declared below it)
        java.util.function.Predicate<String> exists = itemExists;
        for (Recipe.Ingredient i : r) if (exists != null && !exists.test(i.id())) return "Unknown item '" + i.id() + "' in the recipe";
        return null;
    }
}
