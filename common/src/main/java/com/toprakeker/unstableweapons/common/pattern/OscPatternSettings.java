package com.toprakeker.unstableweapons.common.pattern;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;

/**
 * OSC keys of the patterns area, added to the "osc" system (called once from {@link ArsenalSchemas}):
 * {@code explosion.power} / {@code explosion.damage} (Orbital+ "OSC TNT power 4.0, damage mult x1.0": applied when a
 * nuke / stab TNT explodes, not on the entity field) and the stab spawn budget.
 */
public final class OscPatternSettings {

    public static final String POWER = "explosion.power";
    public static final String DAMAGE = "explosion.damage";
    public static final String STAB_TNT_PER_TICK = "stab.maxTntPerTick";
    public static final String STAB_TARGET_MSPT = "stab.targetMspt";
    public static final String STAB_COLUMN_INTERVAL = "stab.columnInterval";
    public static final String STAB_COLUMNS_PER_TICK = "stab.columnsPerTick";
    public static final String STAB_SHAPE_TNT_PER_BLOCK = "stab.shapeTntPerBlock";
    public static final int DEFAULT_MAX_TNT_PER_TICK = 2500;
    /** One normal tick: after a column's heavy tick, the next column waits until the average is back to 20 TPS. */
    public static final int DEFAULT_TARGET_MSPT = 50;
    public static final double VANILLA_POWER = 4.0;
    /** Command tags carrying a non-default power / damage multiplier on a nuke or stab TNT. */
    public static final String POWER_TAG_PREFIX = "uw_power=";
    public static final String DAMAGE_TAG_PREFIX = "uw_dmg=";

    private static boolean done;

    private OscPatternSettings() {
    }

    public static synchronized void register() {
        if (done) return;
        done = true;
        SettingsSchema osc = ArsenalSchemas.SYSTEMS.get(ArsenalSchemas.OSC);
        osc.add(SettingKey.decimal(POWER, VANILLA_POWER, 0, 64,
                "explosion power of nuke / stab TNT (vanilla TNT 4)"));
        osc.add(SettingKey.decimal(DAMAGE, 1.0, 0, 100,
                "multiplier on the damage nuke / stab explosions deal to entities"));
        osc.add(SettingKey.bool(StrikeIsolation.ISOLATE, true,
                "TNT of a nuke strike is not pushed by the explosions of other nuke strikes, so nukes fired close "
                        + "together in space and time each keep their shape (blocks and damage are not changed)"));
        osc.add(SettingKey.bool(StrikeIsolation.AUDIT, false,
                "debug: log one 'strike audit' line per nuke strike (kick / position error against the first "
                        + "undisturbed strike of the same type and size)"));
        osc.add(SettingKey.integer(STAB_SHAPE_TNT_PER_BLOCK, StabParams.DEFAULT_SHAPE_TNT_PER_BLOCK, 1, 64,
                "TNT per non-air level in each column of a shaped stab (square, circle, ...); the single stab uses "
                        + "stab.tntPerBlock"));
        osc.add(SettingKey.integer(STAB_COLUMN_INTERVAL, StabParams.DEFAULT_COLUMN_INTERVAL, 0, 200,
                "ticks between two groups of columns of a shaped stab (0 = all columns at once)"));
        osc.add(SettingKey.integer(STAB_COLUMNS_PER_TICK, StabParams.DEFAULT_COLUMNS_PER_TICK, 1, 1000,
                "columns of a shaped stab that start together in one group"));
        osc.add(SettingKey.integer(STAB_TNT_PER_TICK, DEFAULT_MAX_TNT_PER_TICK, 0, 1_000_000,
                "safety cap: most stab TNT spawned in one tick, server wide; a column is never split, so a column "
                        + "that does not fit waits for the next tick (0 = no cap)"));
        osc.add(SettingKey.integer(STAB_TARGET_MSPT, DEFAULT_TARGET_MSPT, 0, 60_000,
                "pacing of shaped stabs: after a tick slower than this (ms), the next column waits until fast ticks "
                        + "have paid the excess back, and the rest of the shape slips with it (0 = off)"));
    }

    /** Command tag for a non-default power, or null. */
    public static String powerTag(double power) {
        return Math.abs(power - VANILLA_POWER) < 1e-9 ? null : POWER_TAG_PREFIX + (float) power;
    }

    /** Command tag for a non-default damage multiplier, or null. */
    public static String damageTag(double mult) {
        return Math.abs(mult - 1.0) < 1e-9 ? null : DAMAGE_TAG_PREFIX + (float) mult;
    }

    /** Value of a tag with this prefix among the tags, or {@code fallback}. */
    public static float tagValue(Iterable<String> tags, String prefix, float fallback) {
        for (String t : tags) {
            if (t.startsWith(prefix)) {
                try {
                    return Float.parseFloat(t.substring(prefix.length()));
                } catch (NumberFormatException e) {
                    return fallback;
                }
            }
        }
        return fallback;
    }
}
