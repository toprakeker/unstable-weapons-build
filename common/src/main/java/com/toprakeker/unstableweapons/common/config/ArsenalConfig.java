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
    /** One-time imports already done on this server (e.g. {@code WitherCannonMigration.MARKER}); persisted. */
    private final java.util.Set<String> migrations = new java.util.LinkedHashSet<>();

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

    public java.util.Set<String> migrations() {
        return migrations;
    }

    public Map<String, Object> toTree() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("global", global.toMap());
        Map<String, Object> sys = new LinkedHashMap<>();
        for (Map.Entry<String, Settings> e : systems.entrySet()) sys.put(e.getKey(), e.getValue().toMap());
        root.put("systems", sys);
        if (!migrations.isEmpty()) root.put("migrations", new ArrayList<>(migrations));
        return root;
    }

    /** @return warnings about unknown keys / bad values (the rest is still loaded) */
    @SuppressWarnings("unchecked")
    public List<String> fromTree(Map<String, ?> root) {
        List<String> warnings = new ArrayList<>();
        if (root == null) return warnings;
        if (root.get("global") instanceof Map<?, ?> g) warnings.addAll(global.load((Map<String, ?>) g));
        Map<?, ?> sys = root.get("systems") instanceof Map<?, ?> m ? m : Map.of();
        if (root.get("migrations") instanceof java.util.Collection<?> done) for (Object o : done) migrations.add(String.valueOf(o));
        for (Map.Entry<String, Settings> e : systems.entrySet()) {
            Object v = sys.get(e.getKey());
            if (e.getKey().equals(ArsenalSchemas.WITHER_CANNON) && v instanceof Map<?, ?> wm) {
                Map<String, Object> copy = new LinkedHashMap<>();
                wm.forEach((k, val) -> copy.put(String.valueOf(k), val));
                List<String> notes = com.toprakeker.unstableweapons.common.wither.WitherCannonMigration.upgradeLegacy(copy);
                if (!notes.isEmpty()) {
                    warnings.addAll(notes);
                    v = copy;
                }
            }
            if (e.getKey().equals(com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings.SYSTEM) && v instanceof Map<?, ?> am) {
                Map<String, Object> copy = new LinkedHashMap<>();
                am.forEach((k, val) -> copy.put(String.valueOf(k), val));
                List<String> notes = com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings.upgrade030(copy);
                if (!notes.isEmpty()) {
                    warnings.addAll(notes);
                    v = copy;
                }
            }
            warnings.addAll(e.getValue().load(v instanceof Map<?, ?> vm ? (Map<String, ?>) vm : null));
        }
        for (Object k : sys.keySet()) if (!systems.containsKey(String.valueOf(k))) warnings.add("unknown system '" + k + "' ignored");
        return warnings;
    }

    public void resetAll() {
        migrations.clear();
        global.reset();
        systems.values().forEach(Settings::reset);
    }
}
