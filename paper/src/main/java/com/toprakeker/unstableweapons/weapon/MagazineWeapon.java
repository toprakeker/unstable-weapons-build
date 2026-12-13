package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.Magazines;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import org.bukkit.entity.Entity;

/** Magazine rod (Paper twin): reeling fires the shooter's magazine. */
public final class MagazineWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.MAGAZINE, WeaponKeys.SYS_MAGAZINE, "Magazine",
            WeaponInfo.ItemBase.FISHING_ROD, WeaponInfo.Trigger.REEL);

    @Override
    public WeaponInfo info() {
        return INFO;
    }

    @Override
    public FireResult fire(FireRequest req) {
        Entity owner = WeaponSupport.subject(req);
        if (owner == null) owner = req.shooter();
        return Magazines.fire(Magazines.key(owner), owner, "all".equals(req.settings().getString("rod")));
    }
}
