package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.common.rod.RodModeNames;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Registered rod modes by id; {@link #current()} follows the global "rod" setting, falling back to vanilla. */
public final class RodModes {

    private final Map<String, RodMode> modes = new LinkedHashMap<>();
    private final Supplier<String> selected;

    public RodModes(Supplier<String> selected) {
        this.selected = selected;
    }

    public RodMode register(RodMode mode) {
        if (modes.putIfAbsent(mode.id(), mode) != null) throw new IllegalArgumentException("rod mode '" + mode.id() + "' twice");
        RodModeNames.add(mode.id());
        return mode;
    }

    public RodMode get(String id) {
        return modes.get(id);
    }

    public RodMode current() {
        RodMode m = modes.get(selected.get());
        return m != null ? m : modes.get(VanillaRodMode.ID);
    }

    public Collection<RodMode> all() {
        return modes.values();
    }
}
