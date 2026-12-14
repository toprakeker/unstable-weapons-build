package com.toprakeker.unstableweapons.weapon;

/** Implemented by TntEntity (StrikeTntMixin): the nuke strike a primed TNT belongs to. */
public interface StrikeMember {

    /** Strike id from the TNT's {@code uw_strike=} tag, 0 when it has none. */
    int uw$strikeId();
}
