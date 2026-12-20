package com.toprakeker.unstableweapons.common.airdefense;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.List;

/**
 * Air Defense (flak fountain): weapon id, settings system and its keys. Registered from ArsenalSchemas' static block
 * before WeaponSystems, so the system also gets the shared {@code durability} key (default 1).
 *
 * <p>Defaults are the ones Toprak picked on the airtest server (rate 2000, cloud height 70, radius 50, launch height
 * 0); the rest are the prototype's.
 */
public final class AirDefenseSettings {

    public static final String WEAPON = "airdefense";
    public static final String SYSTEM = "airdefense";
    public static final String DISPLAY_NAME = "Air Defense";

    /** Tag of every Air Defense TNT entity. */
    public static final String TNT_TAG = "uw_airdefense";

    public static final String MODE = "mode";
    public static final String AIM = "aim";
    public static final String LAUNCH_HEIGHT = "launchHeight";
    public static final String MIN_ALT = "minAlt";
    public static final String MAX_ALT = "maxAlt";
    public static final String RADIUS = "radius";
    public static final String CONE = "cone";
    public static final String SPEED_MIN = "speedMin";
    public static final String SPEED_MAX = "speedMax";
    public static final String FUSE_MIN = "fuseMin";
    public static final String FUSE_MAX = "fuseMax";
    public static final String RATE = "rate";
    public static final String DURATION = "duration";
    public static final String POWER = "power";
    public static final String HURT = "hurt";
    public static final String IGNORE_COOLDOWN = "ignoreCooldown";
    public static final String KNOCKBACK = "knockback";
    public static final String SOUND_EVERY = "soundEvery";
    public static final String PARTICLE = "particle";
    public static final String SMOKE = "smoke";
    public static final String MAX_ALIVE = "maxAlive";
    public static final String DELAY = "delay";

    public static final List<String> MODES = List.of("tnt", "direct");
    public static final List<String> AIMS = List.of("grid", "free");
    public static final List<String> HURTS = List.of("airborne", "gliding", "all", "none");
    public static final List<String> PARTICLES = List.of("large", "small");

    public static final int MAX_FUSE = 200;

    private static boolean done;

    private AirDefenseSettings() {
    }

    public static synchronized void register() {
        if (done) return;
        done = true;
        ArsenalSchemas.system(schema());
    }

    /** The settings system (also used by the unit tests on its own). */
    public static SettingsSchema schema() {
        return new SettingsSchema(SYSTEM)
                .add(SettingKey.choice(MODE, "tnt", () -> MODES, "tnt = real TNT flies out and explodes; direct = explosions only (lighter)"))
                .add(SettingKey.choice(AIM, "grid", () -> AIMS, "grid = every TNT aims at a random spot of the cloud; free = random cone throw"))
                .add(SettingKey.decimal(LAUNCH_HEIGHT, 0, 0, 256, "launch point height above the target, blocks"))
                .add(SettingKey.decimal(MIN_ALT, 2, 0, 320, "lowest blasts, blocks above the launch point"))
                .add(SettingKey.decimal(MAX_ALT, 70, 1, 320, "cloud height: highest blasts, blocks above the launch point"))
                .add(SettingKey.decimal(RADIUS, 50, 1, 160, "cloud radius in blocks (the cloud is twice as wide)"))
                .add(SettingKey.decimal(CONE, 65, 0, 90, "half-angle of the launch cone from straight up, degrees"))
                .add(SettingKey.decimal(SPEED_MIN, 0.8, 0.05, 10, "slowest launch speed, blocks per tick"))
                .add(SettingKey.decimal(SPEED_MAX, 1.8, 0.05, 10, "fastest launch speed, blocks per tick"))
                .add(SettingKey.integer(FUSE_MIN, 8, 1, MAX_FUSE, "shortest flight before the blast, ticks"))
                .add(SettingKey.integer(FUSE_MAX, 40, 1, MAX_FUSE, "longest flight before the blast, ticks"))
                .add(SettingKey.decimal(RATE, 2000, 1, 20_000, "TNT launched per second"))
                .add(SettingKey.decimal(DURATION, 10, 0.05, 600, "seconds the fountain keeps launching"))
                .add(SettingKey.decimal(POWER, 4, 0, 16, "explosion power (TNT is 4); blocks never break"))
                .add(SettingKey.choice(HURT, "airborne", () -> HURTS, "who is hurt: airborne (off the ground), gliding (elytra), all, none"))
                .add(SettingKey.bool(IGNORE_COOLDOWN, true, "skip the hurt cooldown (still at most one totem every 0.5 s)"))
                .add(SettingKey.decimal(KNOCKBACK, 1.0, 0, 10, "knockback multiplier for the entities that are hurt"))
                .add(SettingKey.integer(SOUND_EVERY, 6, 0, 1000, "one explosion sound every N blasts (0 = silent)"))
                .add(SettingKey.choice(PARTICLE, "large", () -> PARTICLES, "explosion particle: large or small"))
                .add(SettingKey.integer(SMOKE, 2, 0, 20, "extra smoke particles per blast"))
                .add(SettingKey.integer(MAX_ALIVE, 6000, 1, 100_000, "most TNT in flight at once (all fountains)"))
                .add(SettingKey.integer(DELAY, 0, 0, 72_000, "ticks before the fountain starts"));
    }

    /**
     * Everything a fountain needs, resolved once per strike. Pairs (minAlt/maxAlt, speedMin/speedMax,
     * fuseMin/fuseMax) are put in order, so a min above its max is not an error: the two values are swapped.
     */
    public record Params(boolean direct, boolean grid, double launchHeight, double minAlt, double maxAlt, double radius,
                         double cone, double speedMin, double speedMax, int fuseMin, int fuseMax, double rate,
                         int durationTicks, float power, String hurt, boolean ignoreCooldown, double knockback,
                         int soundEvery, boolean largeParticle, int smoke, int maxAlive) {

        /** Ticks a TNT is in the air on average (grid: the flight time clamp decides; free: the fuse range). */
        public double avgFuse() {
            return (fuseMin + fuseMax) / 2.0;
        }
    }

    public static Params params(Settings s) {
        double a1 = s.getDouble(MIN_ALT), a2 = s.getDouble(MAX_ALT);
        double s1 = s.getDouble(SPEED_MIN), s2 = s.getDouble(SPEED_MAX);
        int f1 = clamp(s.getInt(FUSE_MIN), 1, MAX_FUSE), f2 = clamp(s.getInt(FUSE_MAX), 1, MAX_FUSE);
        String hurt = s.getString(HURT);
        if (!HURTS.contains(hurt)) hurt = "airborne";
        return new Params(
                "direct".equals(s.getString(MODE)),
                !"free".equals(s.getString(AIM)),
                Math.max(0, s.getDouble(LAUNCH_HEIGHT)),
                Math.max(0, Math.min(a1, a2)), Math.max(0, Math.max(a1, a2)),
                Math.max(1, s.getDouble(RADIUS)),
                Math.max(0, Math.min(90, s.getDouble(CONE))),
                Math.max(0.05, Math.min(s1, s2)), Math.max(0.05, Math.max(s1, s2)),
                Math.min(f1, f2), Math.max(f1, f2),
                Math.max(0, s.getDouble(RATE)),
                (int) Math.max(1, Math.round(s.getDouble(DURATION) * 20)),
                (float) Math.max(0, s.getDouble(POWER)),
                hurt,
                s.getBool(IGNORE_COOLDOWN),
                Math.max(0, s.getDouble(KNOCKBACK)),
                Math.max(0, s.getInt(SOUND_EVERY)),
                !"small".equals(s.getString(PARTICLE)),
                Math.max(0, s.getInt(SMOKE)),
                Math.max(1, s.getInt(MAX_ALIVE)));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
