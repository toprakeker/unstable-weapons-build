package com.toprakeker.unstableweapons.common.weapon;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.List;

/**
 * Settings of the weapons agent's systems (boss, thorns, nullTotem, mafia, magazine) and the extra keys of the
 * existing ones (wolf effects, railgun accuracy, wither density/interval/range/shots-amount, durability per
 * system, the global totemStasis switch). Called once at the end of ArsenalSchemas' static block. Keys another
 * agent already declared are left alone, so the order of parallel additions does not matter.
 */
public final class WeaponSystems {

    private static boolean done;

    private WeaponSystems() {
    }

    public static synchronized void register() {
        if (done) return;
        done = true;
        ArsenalSchemas.system(new SettingsSchema(WeaponKeys.SYS_BOSS)
                .add(SettingKey.choice("type", "warden", () -> BossTypes.IDS, "boss to spawn: wither, warden or creaking"))
                .add(SettingKey.integer("amount", 50, 1, 500, "bosses per strike"))
                .add(SettingKey.integer("delay", 20, 0, 72_000, "ticks before the bosses spawn")));
        ArsenalSchemas.system(new SettingsSchema(WeaponKeys.SYS_THORNS)
                .add(SettingKey.integer("delay", 20, 0, 72_000, "ticks before the first thorns hit"))
                .add(SettingKey.integer("interval", 20, 1, 72_000, "ticks between thorns hits"))
                .add(SettingKey.decimal("damage.min", 3.3, 0, 1000, "smallest thorns hit (HP)"))
                .add(SettingKey.decimal("damage.max", 4.0, 0, 1000, "largest thorns hit (HP)"))
                .add(SettingKey.integer("duration", 0, 0, 1_728_000, "ticks the machine runs, 0 = until every target is dead")));
        ArsenalSchemas.system(new SettingsSchema(WeaponKeys.SYS_NULL_TOTEM)
                .add(SettingKey.integer("delay", 20, 0, 72_000, "ticks between the pop and the void"))
                .add(SettingKey.integer("windCharges", 200, 0, 1000, "wind charges pushing each victim down")));
        ArsenalSchemas.system(new SettingsSchema(WeaponKeys.SYS_MAFIA)
                .add(SettingKey.integer("depth", 19, 1, 512, "blocks below the world bottom the victim is sent to"))
                .add(SettingKey.integer("windCharges", 200, 0, 1000, "wind charges fired down below the victim (Orbital+)"))
                .add(SettingKey.integer("delay", 0, 0, 72_000, "ticks between the reel and the void")));
        ArsenalSchemas.system(new SettingsSchema(WeaponKeys.SYS_MAGAZINE)
                .add(SettingKey.integer("interval", 20, 1, 72_000, "ticks between shots of fire sequence"))
                .add(SettingKey.choice("rod", "sequence", () -> List.of("sequence", "all"),
                        "what a magazine rod fires: sequence (one by one) or all (at once)"))
                .add(SettingKey.integer("size", 64, 1, 1000, "most queued strikes per player")));

        addIfAbsent(ArsenalSchemas.WOLF, SettingKey.text("effects", WolfEffects.DEFAULT_TEXT,
                "potion effects of summoned wolves (wolf effects list|add|remove)", WolfEffects::validate));
        addIfAbsent(ArsenalSchemas.RAILGUN, SettingKey.decimal("accuracy", 0.0, 0, 50,
                "random shift of the barrage centre away from the crosshair (0 = centre)"));
        addIfAbsent(ArsenalSchemas.WITHER_CANNON, SettingKey.decimal("density", 1.0, 0.01, 10,
                "multiplies the skulls per salvo"));
        addIfAbsent(ArsenalSchemas.WITHER_CANNON, SettingKey.integer("interval", 0, 0, 72_000,
                "ticks between salvos, 0 = automatic (next salvo just before the previous lands)"));
        addIfAbsent(ArsenalSchemas.WITHER_CANNON, SettingKey.decimal("range", 0, 0, 200,
                "landing radius in blocks, 0 = use radius"));
        addIfAbsent(ArsenalSchemas.WITHER_CANNON, SettingKey.integer("shots-amount", 0, 0, 100,
                "salvos per strike, 0 = use shots"));
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) {
            // strictly single use by default, like the other orbital plugins (durability=N / infinite per item)
            addIfAbsent(sys, SettingKey.integer("durability", 1, 1, 64, "uses before the rod breaks"));
        }
        if (ArsenalSchemas.GLOBAL.get("totemStasis") == null) {
            ArsenalSchemas.GLOBAL.add(SettingKey.bool("totemStasis", true,
                    "manual totem stasis: a totem put into a powered barrel leaves a copy that a pop removes"));
        }
    }

    private static void addIfAbsent(String system, SettingKey key) {
        SettingsSchema s = ArsenalSchemas.SYSTEMS.get(system);
        if (s != null && s.get(key.path()) == null) s.add(key);
    }

    /** Wither cannon values with the Orbital+ style aliases applied (0 = keep the classic key). */
    public static int witherShots(int shots, int shotsAmount) {
        return shotsAmount > 0 ? shotsAmount : shots;
    }

    public static double witherRadius(double radius, double range) {
        return range > 0 ? range : radius;
    }

    public static int witherSkulls(int skulls, double density) {
        return (int) Math.max(1, Math.min(2500, Math.round(skulls * density)));
    }
}
