package com.toprakeker.unstableweapons.common.rod;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ids of the rod modes the running platform registered ("vanilla" first). Backs the choices of the global "rod"
 * setting; the platform RodModes registry adds to it, nothing else should.
 */
public final class RodModeNames {

    private static final List<String> IDS = new CopyOnWriteArrayList<>(List.of("vanilla"));

    private RodModeNames() {
    }

    public static List<String> ids() {
        return List.copyOf(IDS);
    }

    public static void add(String id) {
        if (!IDS.contains(id)) IDS.add(id);
    }
}
