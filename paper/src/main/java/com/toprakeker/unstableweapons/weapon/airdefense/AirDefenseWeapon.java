package com.toprakeker.unstableweapons.weapon.airdefense;

import com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.Locale;

/**
 * Air Defense: a flak fountain at the target. Primed TNT is thrown up out of the launch point ({@code launchHeight}
 * above the target block) and blown up in the sky, so the air above the target is one exploding cloud for
 * {@code duration} seconds. No block damage; by default only entities off the ground (elytra flyers) are hurt. The
 * whole schedule is {@link com.toprakeker.unstableweapons.common.airdefense.AirDefenseField}.
 */
public final class AirDefenseWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(AirDefenseSettings.WEAPON, AirDefenseSettings.SYSTEM,
            AirDefenseSettings.DISPLAY_NAME, WeaponInfo.ItemBase.FISHING_ROD, WeaponInfo.Trigger.CAST);

    @Override
    public WeaponInfo info() {
        return INFO;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt(AirDefenseSettings.DELAY);
    }

    @Override
    public FireResult fire(FireRequest req) {
        AirDefenseSettings.Params p = AirDefenseSettings.params(req.settings());
        int id = AirDefenses.start(req, p);
        return FireResult.ok(0, String.format(Locale.ROOT, "air defense #%d: %s/%s %.0f TNT/s for %.1f s, radius %.0f, height %.0f-%.0f, hurt %s",
                id, p.direct() ? "direct" : "tnt", p.grid() ? "grid" : "free", p.rate(), p.durationTicks() / 20.0,
                p.radius(), p.minAlt(), p.maxAlt(), p.hurt()));
    }
}
