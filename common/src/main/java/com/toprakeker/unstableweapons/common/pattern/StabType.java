package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;

/**
 * A stab shape: the list of columns (offset, TNT per level, delay). Pure geometry; the platform walks the world.
 * Register new types in {@link Patterns#STABS}; the id becomes a valid value of the "stab.type" setting.
 */
public interface StabType extends Identified {

    List<StabColumn> columns(StabParams params);
}
