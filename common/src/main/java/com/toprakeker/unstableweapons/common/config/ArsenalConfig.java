package com.toprakeker.unstableweapons.common.config;

import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * All persisted settings: the global ones plus one {@link Settings} per weapon system. File format agnostic: the
 * platform turns {@link #toTree()} into JSON (Fabric, config/unstableweapons.json) or YAML (Paper,
 * plugins/UnstableWeapons/config.yml) and back through {@link #fromTree(Map)}:
 * <pre>{ "global": { "rod.delay": 0.75, ... }, "systems": { "osc": { "nuke.size": 10, ... }, ... } }</pre>
 */
public final class ArsenalConfig {

    private final Settings global = ArsenalSchemas.GLOBAL.create();
    private final Map<String, Settings> systems = new LinkedHashMap<>();

    public ArsenalConfig() {
        for (SettingsSchema s : ArsenalSchemas.SYSTEMS.values()) systems.put(s.id(), s.create());
    }

    public Settings global() {
        return global;
    }

    /** @return null when there is no such system */
    public Settings system(String id) {
        return systems.get(id);
    }

    public Map<String, Settings> systems() {
        return systems;
    }

    public Map<String, Object> toTree() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("global", global.toMap());
        Map<String, Object> sys = new LinkedHashMap<>();
        for (Map.Entry<String, Settings> e : systems.entrySet()) sys.put(e.getKey(), e.getValue().toMap());
        root.put("systems", sys);
        return root;
    }

    /** @return warnings about unknown keys / bad values (the rest is still loaded) */
    @SuppressWarnings("unchecked")
    public List<String> fromTree(Map<String, ?> root) {
        List<String> warnings = new ArrayList<>();
        if (root == null) return warnings;
        if (root.get("global") instanceof Map<?, ?> g) warnings.addAll(global.load((Map<String, ?>) g));
        Map<?, ?> sys = root.get("systems") instanceof Map<?, ?> m ? m : Map.of();
        for (Map.Entry<String, Settings> e : systems.entrySet()) {
            Object v = sys.get(e.getKey());
            warnings.addAll(e.getValue().load(v instanceof Map<?, ?> vm ? (Map<String, ?>) vm : null));
        }
        for (Object k : sys.keySet()) if (!systems.containsKey(String.valueOf(k))) warnings.add("unknown system '" + k + "' ignored");
        return warnings;
    }

    public void resetAll() {
        global.reset();
        systems.values().forEach(Settings::reset);
    }
}
