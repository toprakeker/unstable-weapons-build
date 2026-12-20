package com.toprakeker.unstableweapons.common.menu;

import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingType;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Plain-English names, units and +/- steps of the settings shown in the menus ("Explosion size" instead of
 * "nuke.size"). Keys not listed here still get a menu button: the name is generated from the path
 * ({@link MenuText#humanize}) and the unit guessed from the key's description, so every SettingKey declared in
 * ArsenalSchemas is reachable without touching this file.
 */
public final class SettingLabels {

    /** How a number is shown. TICKS are shown as ticks + seconds. */
    public enum Unit {
        NONE(""), TICKS("ticks"), SECONDS("s"), BLOCKS("blocks"), HP("HP"), MS("ms"), TIMES("x"), TNT("TNT"),
        DEGREES("degrees"), BLOCKS_PER_TICK("blocks/tick"), PER_SECOND("per second");

        public final String suffix;

        Unit(String suffix) {
            this.suffix = suffix;
        }
    }

    /** name = button name, unit = number unit, step = +/- step (0 = automatic), hint = extra lore line (or null). */
    public record Label(String name, Unit unit, double step, String hint) {
    }

    private static final Map<String, Label> LABELS = new HashMap<>();
    /** Read-only view for the tests ("scope:path" -> label). */
    public static final Map<String, Label> LABELS_FOR_TESTS = java.util.Collections.unmodifiableMap(LABELS);

    private static void put(String scope, String path, String name, Unit unit, double step, String hint) {
        LABELS.put(scope + ":" + path, new Label(name, unit, step, hint));
    }

    private static void put(String scope, String path, String name, Unit unit) {
        put(scope, path, name, unit, 0, null);
    }

    private static void put(String scope, String path, String name) {
        put(scope, path, name, Unit.NONE, 0, null);
    }

    static {
        String g = "global";
        put(g, "rod", "Rod mode", Unit.NONE, 0, "Unstable: cast to aim, use again to fire. Vanilla: fires right after the cast.");
        put(g, "rod.delay", "Rod fire delay (vanilla mode)", Unit.SECONDS, 0.25, null);
        put(g, "rod.aimRange", "Rod aim range", Unit.BLOCKS, 16, null);
        put(g, "rod.glow", "Glowing rod bobbers");
        put(g, "performanceMode", "Performance mode", Unit.NONE, 0, "Explosions of the weapons drop no items: less lag.");
        put(g, "orbitalOwnership", "Weapon ownership", Unit.NONE, 0, "A weapon used by someone else fires where its owner looks.");
        put(g, "pearl.disappear", "Pearls vanish on death");
        put(g, "messages.proximity", "Proximity messages", Unit.NONE, 0, "Chat, join, leave and death messages only reach nearby players.");
        put(g, "messages.proximity.range", "Proximity range", Unit.BLOCKS, 10, null);
        put(g, "death.sound", "Death sound");
        put(g, "death.kick", "Kick on death");
        put(g, "death.sound.id", "Death sound (id)");
        put(g, "death.sound.range", "Death sound range", Unit.BLOCKS, 50, null);
        put(g, "deathban", "Death ban");
        put(g, "deathban.duration", "Ban length");
        put(g, "deathban.message", "Ban message");
        put(g, "deathban.delay", "Ban delay", Unit.SECONDS, 1, null);
        put(g, "deathban.deaths", "Deaths before the ban");
        put(g, "recipe", "Crafting (/orbital craft)");
        put(g, "recipe.nuke", "Nuke recipe");
        put(g, "recipe.stab", "Stab recipe");
        put(g, "totemStasis", "Totem stasis (barrels)");

        String o = "osc";
        put(o, "multi-dimensional", "Works in every dimension", Unit.NONE, 0, "Off: nuke and stab only work in the Overworld.");
        put(o, "nuke.size", "Explosion size", Unit.NONE, 1, "Rings of TNT in a nuke (bigger = wider and heavier).");
        put(o, "nuke.type", "Nuke shape");
        put(o, "nuke.delay", "Nuke delay", Unit.TICKS);
        put(o, "nuke.height", "Nuke drop height", Unit.BLOCKS, 4, null);
        put(o, "nuke.fuse", "Nuke fuse", Unit.TICKS, 5, null);
        put(o, "nuke.isolateStrikes", "Keep nuke shapes apart");
        put(o, "nuke.audit", "Nuke audit log (debug)");
        put(o, "stab.type", "Stab shape");
        put(o, "stab.delay", "Stab delay", Unit.TICKS);
        put(o, "stab.depth", "Stab depth", Unit.BLOCKS, 4, "0 = all the way down to bedrock.");
        put(o, "stab.tntPerBlock", "TNT per level (single stab)", Unit.TNT, 1, null);
        put(o, "stab.shapeTntPerBlock", "TNT per level (shaped stabs)", Unit.TNT, 1, null);
        put(o, "stab.roofBlocks", "Stab roof blocks");
        put(o, "stab.ignoreHurtCooldown", "Stab ignores hit cooldown");
        put(o, "stab.columnInterval", "Time between stab columns", Unit.TICKS, 1, null);
        put(o, "stab.columnsPerTick", "Stab columns at once", Unit.NONE, 1, null);
        put(o, "stab.maxTntPerTick", "Most stab TNT per tick", Unit.TNT, 100, "0 = no limit.");
        put(o, "stab.targetMspt", "Stab lag limit", Unit.MS, 5, "0 = no limit.");
        put(o, "explosion.power", "Explosion power", Unit.NONE, 0.5, "4 = vanilla TNT.");
        put(o, "explosion.damage", "Explosion damage", Unit.TIMES, 0.1, null);
        put(o, "durability", "Uses per rod", Unit.NONE, 1, null);

        put("wolf", "amount", "Wolves per strike", Unit.NONE, 10, null);
        put("wolf", "delay", "Wolf delay", Unit.TICKS);
        put("wolf", "armor", "Wolves wear armor");
        put("wolf", "effects", "Wolf effects");

        put("railgun", "amount", "Arrows per shot", Unit.NONE, 5, null);
        put("railgun", "delay", "Railgun delay", Unit.TICKS, 2, null);
        put("railgun", "velocity", "Arrow speed", Unit.NONE, 100, "Blocks per tick.");
        put("railgun", "damage", "Arrow damage", Unit.HP, 100, null);
        put("railgun", "precision", "Arrow spread", Unit.BLOCKS, 0.5, null);
        put("railgun", "accuracy", "Aim offset", Unit.BLOCKS, 0.5, null);

        put("stasis", "delay", "Teleport delay", Unit.TICKS);

        String w = "withercannon";
        put(w, "type", "Cannon pattern");
        // Orbital Wither Cannon 1.0.8 keys (same names as its withercannon.json)
        put(w, "shots", "Salvos (shots)", Unit.NONE, 1, "How many times the cannon fires.");
        put(w, "skulls", "Skulls per salvo", Unit.NONE, 50, "At the default radius; other radii keep the density.");
        put(w, "radius", "Landing radius", Unit.BLOCKS, 1, "Where the rim skulls land.");
        put(w, "flightTicks", "Flight time", Unit.TICKS, 5, "Rim flight at the default radius (skull speed).");
        put(w, "maxLiveSkulls", "Most skulls flying at once", Unit.NONE, 100, "All cannons together.");
        put(w, "extraBlastPower", "Extra blast power", Unit.NONE, 0.5, "TNT is 4, 0 = off.");
        put(w, "range", "Aim range", Unit.BLOCKS, 8, "Farthest block the rod can aim at.");
        put(w, "delay", "Cannon delay", Unit.TICKS);

        put("boss", "type", "Boss");
        put("boss", "amount", "Bosses per strike", Unit.NONE, 5, null);
        put("boss", "delay", "Boss delay", Unit.TICKS);

        String rs = "resonator";
        put(rs, "radius", "Dome radius", Unit.BLOCKS, 2, "Hits everyone under the ring, including you; above the ring you are safe.");
        put(rs, "pulses", "Pulses", Unit.NONE, 1, "Each pulse pops at most one totem: 4 pulses beat 3 totems.");
        put(rs, "pulseInterval", "Time between pulses", Unit.TICKS, 5, "11 ticks or more (hurt cooldown).");
        put(rs, "damage", "Damage per pulse", Unit.HP, 100, "sonic_boom damage: armor and Protection do not help.");
        put(rs, "maxHitsPerTick", "Most hits per tick", Unit.NONE, 10, "Spreads big crowds over a few ticks (less lag).");
        put(rs, "particles", "Particle amount", Unit.NONE, 10, "Percent; performance mode halves it.");
        put(rs, "soundVolume", "Sound volume", Unit.TIMES, 0.25, null);
        put(rs, "delay", "Resonator delay", Unit.TICKS);

        String ad = "airdefense";
        put(ad, "mode", "TNT or explosions only", Unit.NONE, 0, "Direct: no TNT entities, only the blasts (lighter).");
        put(ad, "aim", "Aim", Unit.NONE, 0, "Grid: each TNT aims at its own spot of the cloud. Free: random throws.");
        put(ad, "launchHeight", "Launch height", Unit.BLOCKS, 1, "Above the target block.");
        put(ad, "minAlt", "Lowest blasts", Unit.BLOCKS, 1, "Above the launch point.");
        put(ad, "maxAlt", "Cloud height", Unit.BLOCKS, 5, "Highest blasts above the launch point.");
        put(ad, "radius", "Cloud radius", Unit.BLOCKS, 5, "The cloud is twice as wide (radius 50 = ~100 blocks).");
        put(ad, "cone", "Launch cone", Unit.DEGREES, 5, "From straight up.");
        put(ad, "speedMin", "Slowest launch speed", Unit.BLOCKS_PER_TICK, 0.1, null);
        put(ad, "speedMax", "Fastest launch speed", Unit.BLOCKS_PER_TICK, 0.1, null);
        put(ad, "fuseMin", "Shortest flight", Unit.TICKS, 1, null);
        put(ad, "fuseMax", "Longest flight", Unit.TICKS, 5, null);
        put(ad, "rate", "TNT launch rate", Unit.PER_SECOND, 100, "Cloud density; mostly a visual setting.");
        put(ad, "duration", "Fountain time", Unit.SECONDS, 1, null);
        put(ad, "power", "Explosion power", Unit.NONE, 0.5, "TNT is 4; reach is twice the power. Blocks never break.");
        put(ad, "damageScale", "Damage", Unit.TIMES, 0.05, "1 = vanilla TNT damage. Presets set it.");
        put(ad, "hurt", "Who is hurt", Unit.NONE, 0, "Airborne: everyone off the ground. Standing players are safe.");
        put(ad, "protectShooter", "Spare the shooter", Unit.NONE, 0, "On: the one who fired it is never hurt.");
        put(ad, "protectTeam", "Spare the shooter's team", Unit.NONE, 0, "On: scoreboard teammates of the shooter are never hurt.");
        put(ad, "popInterval", "Time between totem pops", Unit.SECONDS, 0.5,
                "After a totem pops, Air Defense leaves that target alone this long. 0 = no limit.");
        put(ad, "maxPopsPerTarget", "Most totems per target", Unit.NONE, 1, "Per fountain and target. 0 = no limit.");
        put(ad, "ignoreCooldown", "Skip hurt cooldown", Unit.NONE, 0, "Off: vanilla 0.5 s hurt cooldown. On: every blast hits (Heavy).");
        put(ad, "knockback", "Knockback", Unit.TIMES, 0.1, null);
        put(ad, "soundEvery", "Explosion sound every", Unit.NONE, 1, "Blasts per sound, 0 = silent.");
        put(ad, "particle", "Explosion particle", Unit.NONE, 0, "Large or small: small is lighter for the clients.");
        put(ad, "smoke", "Smoke per blast", Unit.NONE, 1, "Particles; 0 = no smoke (lighter).");
        put(ad, "maxAlive", "Most TNT in flight", Unit.TNT, 500, "All fountains together; over it TNT is skipped.");
        put(ad, "delay", "Air Defense delay", Unit.TICKS);

        put("thorns", "delay", "First hit after", Unit.TICKS);
        put("thorns", "interval", "Time between hits", Unit.TICKS, 5, null);
        put("thorns", "damage.min", "Smallest hit", Unit.HP, 0.1, null);
        put("thorns", "damage.max", "Largest hit", Unit.HP, 0.1, null);
        put("thorns", "duration", "Runs for", Unit.TICKS, 100, "0 = until every victim is dead.");

        put("nullTotem", "delay", "Void delay", Unit.TICKS);
        put("nullTotem", "windCharges", "Wind charges", Unit.NONE, 10, null);

        put("mafia", "depth", "Void depth", Unit.BLOCKS, 1, "Blocks below the bottom of the world.");
        put("mafia", "windCharges", "Wind charges", Unit.NONE, 10, null);
        put("mafia", "delay", "Mafia delay", Unit.TICKS);

        put("magazine", "interval", "Time between shots", Unit.TICKS, 5, null);
        put("magazine", "rod", "Magazine rod fires");
        put("magazine", "size", "Magazine size", Unit.NONE, 8, null);
    }

    private SettingLabels() {
    }

    /** Label of a key in a scope ("global" or a system id); generated when not in the table. */
    public static Label of(String scope, SettingKey key) {
        Label l = LABELS.get(scope + ":" + key.path());
        if (l == null && key.path().equals("durability")) l = LABELS.get("osc:durability");
        if (l == null) l = new Label(MenuText.humanize(key.path()), guessUnit(key), 0, null);
        return l;
    }

    static Unit guessUnit(SettingKey key) {
        if (key.type() != SettingType.INT && key.type() != SettingType.DOUBLE) return Unit.NONE;
        String d = key.description() == null ? "" : key.description().toLowerCase(Locale.ROOT);
        if (d.contains("ticks")) return Unit.TICKS;
        if (d.contains("seconds")) return Unit.SECONDS;
        if (d.contains("(hp)")) return Unit.HP;
        if (d.contains(" ms") || d.contains("milliseconds")) return Unit.MS;
        if (d.contains("blocks")) return Unit.BLOCKS;
        return Unit.NONE;
    }

    /** "Rings in the nuke" etc: the key's own description, as a sentence. */
    public static String description(SettingKey key) {
        String d = key.description() == null ? "" : key.description().trim();
        if (d.isEmpty()) return "";
        d = MenuText.capital(d);
        return d.endsWith(".") ? d : d + ".";
    }

    /** Friendly names of the weapon systems (settings pages). */
    public static String systemName(String system) {
        return switch (system) {
            case "osc" -> "Nuke & Stab";
            case "wolf" -> "Orbital Wolves";
            case "railgun" -> "Railgun";
            case "stasis" -> "Stasis";
            case "withercannon" -> "Wither Cannon";
            case "boss" -> "Boss Cannon";
            case "resonator" -> "Sonic Resonator";
            case "airdefense" -> "Air Defense";
            case "thorns" -> "Thorns Machine";
            case "nullTotem" -> "Totem of Null";
            case "mafia" -> "Mafia Rod";
            case "magazine" -> "Magazine";
            default -> MenuText.humanize(system);
        };
    }

    /** Icon item of a weapon system. */
    public static String systemItem(String system) {
        return switch (system) {
            case "osc" -> "minecraft:tnt";
            case "wolf" -> "minecraft:bone";
            case "railgun" -> "minecraft:crossbow";
            case "stasis" -> "minecraft:ender_pearl";
            case "withercannon" -> "minecraft:wither_skeleton_skull";
            case "boss" -> "minecraft:warden_spawn_egg";
            case "resonator" -> "minecraft:sculk_shrieker";
            case "airdefense" -> "minecraft:firework_rocket";
            case "thorns" -> "minecraft:cactus";
            case "nullTotem" -> "minecraft:totem_of_undying";
            case "mafia" -> "minecraft:lead";
            case "magazine" -> "minecraft:chest";
            default -> "minecraft:paper";
        };
    }
}
