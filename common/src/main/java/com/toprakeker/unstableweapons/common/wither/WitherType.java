package com.toprakeker.unstableweapons.common.wither;

import com.toprakeker.unstableweapons.common.pattern.Identified;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * A wither cannon salvo shape: the unit flight directions of the skulls (all leave one apex above the target) and
 * whether the extra blast runs. Called once per salvo, so random types re-roll every salvo.
 * Register in {@code Patterns.WITHERS}; the id becomes a valid value of the withercannon "type" setting.
 */
public interface WitherType extends Identified {

    List<DomePath.Lane> lanes(int count, double maxPolarDeg, RandomGenerator rng);

    /** False: plain vanilla wither skull explosions only, the extraBlastPower setting is ignored. */
    boolean extraBlast();
}
