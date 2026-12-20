package com.toprakeker.unstableweapons.common.settings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Current values of one {@link SettingsSchema}. Get / set by dotted key; every value is validated by its key.
 * Platforms persist {@link #toMap()} (Fabric JSON, Paper YAML) and read it back with {@link #load(Map)}.
 */
public final class Settings {

    private final SettingsSchema schema;
    private final Map<String, Object> values = new LinkedHashMap<>();

    Settings(SettingsSchema schema) {
        this.schema = schema;
        reset();
    }

    public SettingsSchema schema() {
        return schema;
    }

    private SettingKey key(String path) {
        SettingKey k = schema.get(path);
        if (k == null) throw new IllegalArgumentException("Unknown setting " + schema.id() + "." + path);
        return k;
    }

    public Object get(String path) {
        return values.get(key(path).path());
    }

    public int getInt(String path) {
        return ((Number) get(path)).intValue();
    }

    public double getDouble(String path) {
        return ((Number) get(path)).doubleValue();
    }

    public float getFloat(String path) {
        return ((Number) get(path)).floatValue();
    }

    public boolean getBool(String path) {
        return (Boolean) get(path);
    }

    public String getString(String path) {
        return String.valueOf(get(path));
    }

    /** Readable value, e.g. "enabled". */
    public String format(String path) {
        return key(path).format(get(path));
    }

    /** Parses and stores {@code raw}. @return null on success, else the error message (value unchanged) */
    public String set(String path, String raw) {
        SettingKey k = schema.get(path);
        if (k == null) return "Unknown setting '" + path + "'";
        try {
            values.put(k.path(), k.parse(raw));
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /** Stores an already typed value (validated through the key). */
    public void setValue(String path, Object value) {
        String err = set(path, value == null ? null : String.valueOf(value));
        if (err != null) throw new IllegalArgumentException(err);
    }

    public void reset() {
        values.clear();
        for (SettingKey k : schema.keys()) values.put(k.path(), k.defaultValue());
    }

    public void reset(String path) {
        SettingKey k = key(path);
        values.put(k.path(), k.defaultValue());
    }

    /**
     * Sets every value of a preset of the schema. @return null on success, else the error (nothing changed)
     */
    public String applyPreset(String name) {
        SettingsSchema.Preset p = schema.preset(name);
        if (p == null) {
            List<String> names = new ArrayList<>();
            for (SettingsSchema.Preset q : schema.presets()) names.add(q.name());
            return names.isEmpty() ? schema.id() + " has no presets"
                    : "Unknown preset '" + name + "'! Use one of: " + String.join(", ", names);
        }
        for (Map.Entry<String, String> e : p.values().entrySet()) values.put(e.getKey(), schema.get(e.getKey()).parse(e.getValue()));
        return null;
    }

    /** Snapshot for persistence: path -> Boolean / Integer / Double / String, in declaration order. */
    public Map<String, Object> toMap() {
        return new LinkedHashMap<>(values);
    }

    /**
     * Reads a persisted map. Unknown keys are ignored, bad values fall back to the default.
     * @return one warning per ignored / reset entry
     */
    public List<String> load(Map<String, ?> raw) {
        List<String> warnings = new ArrayList<>();
        reset();
        if (raw == null) return warnings;
        for (Map.Entry<String, ?> e : raw.entrySet()) {
            SettingKey k = schema.get(e.getKey());
            if (k == null) {
                warnings.add(schema.id() + ": unknown key '" + e.getKey() + "' ignored");
                continue;
            }
            Object v = k.coerceOrNull(e.getValue());
            if (v == null) {
                warnings.add(schema.id() + ": bad value '" + e.getValue() + "' for " + e.getKey() + ", using default");
                v = k.defaultValue();
            }
            values.put(k.path(), v);
        }
        return warnings;
    }

    public Settings copy() {
        Settings s = new Settings(schema);
        s.values.putAll(values);
        return s;
    }

    /**
     * Copy with per-item overrides on top (e.g. a rod given with "nuke.size=5"). Unknown keys and bad values are
     * skipped, so an item made by an older version never breaks.
     */
    public Settings withOverrides(Map<String, ?> overrides) {
        Settings s = copy();
        if (overrides == null) return s;
        // "preset=heavy" first, so single keys given with it win whatever the map order
        for (Map.Entry<String, ?> e : overrides.entrySet()) {
            if ("preset".equalsIgnoreCase(e.getKey()) && e.getValue() != null) s.applyPreset(String.valueOf(e.getValue()));
        }
        for (Map.Entry<String, ?> e : overrides.entrySet()) {
            if ("preset".equalsIgnoreCase(e.getKey())) continue;
            SettingKey k = schema.get(e.getKey());
            if (k == null && e.getKey() != null) {
                // Paper stores item overrides as NamespacedKeys, which are lower case: "flightticks" = "flightTicks"
                for (SettingKey c : schema.keys()) {
                    if (c.path().equalsIgnoreCase(e.getKey())) {
                        k = c;
                        break;
                    }
                }
            }
            if (k == null || e.getValue() == null) continue;
            try {
                s.values.put(k.path(), k.parse(String.valueOf(e.getValue())));
            } catch (IllegalArgumentException ignored) {
                // keep the system value
            }
        }
        return s;
    }

    /** "key = value" lines, for list commands. */
    public List<String> describe() {
        List<String> out = new ArrayList<>();
        for (SettingKey k : schema.keys()) out.add(k.path() + " = " + k.format(values.get(k.path())));
        return out;
    }
}
