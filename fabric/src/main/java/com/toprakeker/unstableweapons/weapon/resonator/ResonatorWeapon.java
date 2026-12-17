package com.toprakeker.unstableweapons.weapon.resonator;

import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.global.Globals;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;

/**
 * Sonic Resonator (sonic-proto concept 6): a sky ring charges over the target, fires a sonic-boom column down, the
 * impact shrieks and a dome of sonic booms expands; every living target the shell reaches takes vanilla sonic_boom
 * damage (ignores armor and enchantments, totems still work), {@code pulses} times. The whole sequence is
 * {@link com.toprakeker.unstableweapons.common.resonator.ResonatorSequence}; this class only starts it.
 */
public final class ResonatorWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(ResonatorSettings.WEAPON, ResonatorSettings.SYSTEM,
            ResonatorSettings.DISPLAY_NAME, WeaponInfo.ItemBase.FISHING_ROD, WeaponInfo.Trigger.CAST);

    @Override
    public WeaponInfo info() {
        return INFO;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt(ResonatorSettings.DELAY);
    }

    @Override
    public FireResult fire(FireRequest req) {
        boolean perf = Globals.global().getBool(GlobalKeys.PERFORMANCE_MODE);
        ResonatorSettings.Params p = ResonatorSettings.params(req.settings(), perf);
        int id = Resonators.start(req, p);
        return FireResult.ok(0, String.format(java.util.Locale.ROOT, "resonator #%d: radius %.0f, %d pulse(s) %d ticks apart, %.0f damage",
                id, p.radius(), p.pulses(), p.interval(), p.damage()));
    }
}
