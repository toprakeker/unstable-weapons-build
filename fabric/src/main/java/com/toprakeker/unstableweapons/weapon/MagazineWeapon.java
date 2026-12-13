package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.Magazines;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import net.minecraft.entity.Entity;

/**
 * Magazine rod (Orbital+): reeling fires the shooter's magazine (setting magazine rod = sequence | all).
 * /orbital strike &lt;pos&gt; magazine and debug fire do the same for the executing entity / subject.
 */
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
        String key = Magazines.key(owner);
        boolean all = "all".equals(req.settings().getString("rod"));
        return Magazines.fire(req.world().getServer(), key, owner, all);
    }
}
