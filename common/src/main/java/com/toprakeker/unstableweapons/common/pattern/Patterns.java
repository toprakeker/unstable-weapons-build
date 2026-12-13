package com.toprakeker.unstableweapons.common.pattern;

import com.toprakeker.unstableweapons.common.wither.DefaultWither;
import com.toprakeker.unstableweapons.common.wither.ScatterWither;
import com.toprakeker.unstableweapons.common.wither.WitherType;

/**
 * The type registries shared by Fabric and Paper. To add a type: write a class implementing the interface and add
 * one register line here (the first entry of each registry is the default).
 */
public final class Patterns {

    public static final PatternRegistry<NukeType> NUKES = new PatternRegistry<>("nuke type");
    public static final PatternRegistry<StabType> STABS = new PatternRegistry<>("stab type");
    public static final PatternRegistry<WitherType> WITHERS = new PatternRegistry<>("wither cannon type");

    static {
        NUKES.register(new DefaultNuke());
        NUKES.register(new RingsNuke());
        NUKES.register(new MushroomNuke());
        NUKES.register(new SupernovaNuke());
        NUKES.register(new RedstoneNuke());
        NUKES.register(new CompressedNuke());
        STABS.register(new DefaultStab());
        STABS.register(new SquareStab());
        STABS.register(CircleStab.circle());
        STABS.register(CircleStab.wide());
        STABS.register(new StarStab());
        STABS.register(new SpiralStab());
        WITHERS.register(new DefaultWither());
        WITHERS.register(new ScatterWither());
    }

    private Patterns() {
    }
}
