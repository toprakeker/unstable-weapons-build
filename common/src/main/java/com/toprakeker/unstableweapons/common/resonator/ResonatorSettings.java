package com.toprakeker.unstableweapons.common.resonator;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;

/**
 * Sonic Resonator (sonic-proto concept 6): weapon id, settings system and its keys. Registered from ArsenalSchemas'
 * static block before WeaponSystems, so the system also gets the shared {@code durability} key (default 1).
 */
public final class ResonatorSettings {

    public static final String WEAPON = "resonator";
    public static final String SYSTEM = "resonator";
    public static final String DISPLAY_NAME = "Sonic Resonator";

    public static final String RADIUS = "radius";
    public static final String PULSES = "pulses";
    public static final String PULSE_INTERVAL = "pulseInterval";
    public static final String DAMAGE = "damage";
    public static final String MAX_HITS = "maxHitsPerTick";
    public static final String AFFECT_PLAYERS = "affectPlayers";
    public static final String AFFECT_MOBS = "affectMobs";
    public static final String EXCLUDE_TEAM = "excludeTeam";
    public static final String PARTICLES = "particles";
    public static final String SOUND_VOLUME = "soundVolume";
    public static final String DELAY = "delay";

    /** Smallest pulse interval: a target hit by one pulse must be out of its hurt cooldown (10 ticks) for the next. */
    public static final int MIN_INTERVAL = 11;
    public static final int MAX_PULSES = 10;

    /** Op test command: NoAI zombie army (sonic-proto's army). Tags of its members. */
    public static final String ARMY_TAG = "uw_army";
    public static final String ARMY_TOTEM_TAG = "uw_army_t"; // + 0..3

    private static boolean done;

    private ResonatorSettings() {
    }

    public static synchronized void register() {
        if (done) return;
        done = true;
        ArsenalSchemas.system(schema());
    }

    /** The settings system (also used by the unit tests on its own). */
    public static SettingsSchema schema() {
        return new SettingsSchema(SYSTEM)
                .add(SettingKey.integer(RADIUS, 36, 2, 96, "blocks around the target that the sonic dome reaches"))
                .add(SettingKey.integer(PULSES, 1, 1, MAX_PULSES, "sonic domes per strike (each pops at most one totem)"))
                .add(SettingKey.integer(PULSE_INTERVAL, 40, MIN_INTERVAL, 200, "ticks between two pulses (11 or more)"))
                .add(SettingKey.decimal(DAMAGE, 1000, 0, 1_000_000, "sonic_boom damage per pulse (HP), ignores armor"))
                .add(SettingKey.integer(MAX_HITS, 60, 1, 1000, "most targets damaged per tick (the rest wait)"))
                .add(SettingKey.bool(AFFECT_PLAYERS, true, "players are hit"))
                .add(SettingKey.bool(AFFECT_MOBS, true, "mobs and other living entities are hit"))
                .add(SettingKey.bool(EXCLUDE_TEAM, true, "the shooter's scoreboard team is spared"))
                .add(SettingKey.integer(PARTICLES, 100, 0, 100, "particle amount in percent (performance mode halves it)"))
                .add(SettingKey.decimal(SOUND_VOLUME, 1.0, 0, 4, "sound volume multiplier"))
                .add(SettingKey.integer(DELAY, 0, 0, 72_000, "ticks before the sky ring starts charging"));
    }

    /** Everything the sequence needs from the settings, resolved once per strike. */
    public record Params(double radius, int pulses, int interval, double damage, int maxHitsPerTick,
                         boolean players, boolean mobs, boolean excludeTeam, double particleFactor, float volume) {
    }

    public static Params params(Settings s, boolean performanceMode) {
        int pulses = clamp(s.getInt(PULSES), 1, MAX_PULSES);
        int interval = Math.max(MIN_INTERVAL, s.getInt(PULSE_INTERVAL));
        return new Params(Math.max(2, s.getInt(RADIUS)), pulses, interval, Math.max(0, s.getDouble(DAMAGE)),
                Math.max(1, s.getInt(MAX_HITS)), s.getBool(AFFECT_PLAYERS), s.getBool(AFFECT_MOBS), s.getBool(EXCLUDE_TEAM),
                particleFactor(s.getInt(PARTICLES), performanceMode), (float) Math.max(0, s.getDouble(SOUND_VOLUME)));
    }

    /** particles % of the setting, halved in performance mode. */
    public static double particleFactor(int percent, boolean performanceMode) {
        double f = clamp(percent, 0, 100) / 100.0;
        return performanceMode ? f * 0.5 : f;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
