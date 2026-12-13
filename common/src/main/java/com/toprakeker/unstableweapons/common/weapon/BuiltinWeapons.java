package com.toprakeker.unstableweapons.common.weapon;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo.ItemBase;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo.Trigger;

/** The weapons merged from Tovek Orbital Strike 1.0.3 and Orbital Wither Cannon 1.0.8. */
public final class BuiltinWeapons {

    public static final WeaponInfo NUKE = new WeaponInfo("nuke", ArsenalSchemas.OSC, "Nuke Shot", ItemBase.FISHING_ROD, Trigger.CAST);
    public static final WeaponInfo STAB = new WeaponInfo("stab", ArsenalSchemas.OSC, "Stab Shot", ItemBase.FISHING_ROD, Trigger.CAST);
    public static final WeaponInfo WOLF = new WeaponInfo("wolf", ArsenalSchemas.WOLF, "Orbital Wolf", ItemBase.FISHING_ROD, Trigger.CAST);
    public static final WeaponInfo STASIS = new WeaponInfo("stasis", ArsenalSchemas.STASIS, "Stasis", ItemBase.FISHING_ROD, Trigger.CAST);
    public static final WeaponInfo RAILGUN = new WeaponInfo("railgun", ArsenalSchemas.RAILGUN, "Railgun", ItemBase.CROSSBOW, Trigger.USE);
    public static final WeaponInfo WITHER = new WeaponInfo("wither", ArsenalSchemas.WITHER_CANNON, "wither cannon", ItemBase.FISHING_ROD, Trigger.REEL);

    private BuiltinWeapons() {
    }
}
