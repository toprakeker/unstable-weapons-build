package com.toprakeker.unstableweapons.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;

/** Plain nested maps (common code's persistence format) to and from YAML sections of state.yml. */
public final class YamlMaps {

    private YamlMaps() {
    }

    public static Map<String, Object> fromSection(ConfigurationSection s) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (s == null) return m;
        for (String k : s.getKeys(false)) {
            Object v = s.get(k);
            if (v instanceof ConfigurationSection inner) m.put(k, fromSection(inner));
            else if (v instanceof Map<?, ?> raw) m.put(k, plain(raw));
            else if (v != null) m.put(k, v);
        }
        return m;
    }

    private static Map<String, Object> plain(Map<?, ?> raw) {
        Map<String, Object> m = new LinkedHashMap<>();
        raw.forEach((k, v) -> m.put(String.valueOf(k), v instanceof Map<?, ?> in ? plain(in) : v));
        return m;
    }

    /** Replaces the whole content of a live section with {@code map}. */
    public static void replace(ConfigurationSection live, Map<String, ?> map) {
        for (String k : List.copyOf(live.getKeys(false))) live.set(k, null);
        write(live, map);
    }

    public static void write(ConfigurationSection s, Map<String, ?> map) {
        if (map == null) return;
        map.forEach((k, v) -> {
            if (v instanceof Map<?, ?> m) {
                @SuppressWarnings("unchecked")
                Map<String, ?> inner = (Map<String, ?>) m;
                write(s.createSection(k), inner);
            } else {
                s.set(k, v);
            }
        });
    }
}
