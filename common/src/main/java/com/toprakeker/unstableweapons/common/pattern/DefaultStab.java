package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;

/** Tovek Orbital Strike's stab: a single column at the target, {@code perBlock} TNT per level, no delay. */
public final class DefaultStab implements StabType {

    @Override
    public String id() {
        return "default";
    }

    @Override
    public List<StabColumn> columns(StabParams p) {
        return List.of(new StabColumn(0, 0, p.perBlock(), 0));
    }
}
