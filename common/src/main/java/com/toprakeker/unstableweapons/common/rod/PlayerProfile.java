package com.toprakeker.unstableweapons.common.rod;

import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Personal settings of one player (/orbital settings feedback|durability|displayName|list|reset) and their named
 * presets (/orbital settings preset save|apply|remove|list). A preset stores the personal settings and a snapshot
 * of every weapon system's settings; applying restores the personal part, the system part only for admins (it is
 * server wide). Stored per player uuid in ArsenalState section "players" via {@link #toMap()} / {@link #load}.
 */
public final class PlayerProfile {

    public static final String FEEDBACK = "feedback";
    public static final String DURABILITY = "durability";
    public static final String DISPLAY_NAME = "displayName";
    private static final Pattern PRESET_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    /** A saved preset. */
    public record Preset(Map<String, Object> personal, Map<String, Map<String, Object>> systems) {
    }

    private final Settings settings;
    private final Map<String, Preset> presets = new TreeMap<>();

    public PlayerProfile(SettingsSchema schema) {
        this.settings = schema.create();
    }

    /**
     * The personal settings schema for the registered weapons: feedback (action bar messages for rod events),
     * durability.&lt;weapon&gt; (uses of rods you give / link, 1-64) and displayName.&lt;weapon&gt; (item name,
     * empty = the weapon's default name).
     */
    public static SettingsSchema schema(Collection<String> weaponIds) {
        SettingsSchema s = new SettingsSchema("player")
                .add(SettingKey.bool(FEEDBACK, true, "action bar messages when your rods arm, fire and break"));
        for (String w : weaponIds) {
            s.add(SettingKey.integer(DURABILITY + "." + w, RodUses.DEFAULT, RodUses.MIN, RodUses.MAX,
                    "uses of the " + w + " rods you give or link (" + RodUses.MIN + "-" + RodUses.MAX + ")"));
        }
        for (String w : weaponIds) {
            s.add(SettingKey.text(DISPLAY_NAME + "." + w, "", "name of the " + w + " items you give or link (empty = default)"));
        }
        return s;
    }

    public Settings settings() {
        return settings;
    }

    public boolean feedback() {
        return settings.getBool(FEEDBACK);
    }

    /** Uses for a new rod of this weapon (default when the weapon is unknown to the schema). */
    public int durability(String weapon) {
        String k = DURABILITY + "." + weapon;
        return settings.schema().get(k) == null ? RodUses.DEFAULT : settings.getInt(k);
    }

    /** Personal item name, or null for the weapon's default. */
    public String displayName(String weapon) {
        String k = DISPLAY_NAME + "." + weapon;
        if (settings.schema().get(k) == null) return null;
        String v = settings.getString(k);
        return v == null || v.isBlank() ? null : v;
    }

    /** @return error or null */
    public static String checkPresetName(String name) {
        return name != null && PRESET_NAME.matcher(name).matches() ? null
                : "Preset names are 1-32 letters, digits, '_' or '-'";
    }

    /** @return error or null */
    public String savePreset(String name, Map<String, Map<String, Object>> systems) {
        String err = checkPresetName(name);
        if (err != null) return err;
        Map<String, Map<String, Object>> sys = new LinkedHashMap<>();
        if (systems != null) systems.forEach((k, v) -> sys.put(k, new LinkedHashMap<>(v)));
        presets.put(name.toLowerCase(Locale.ROOT), new Preset(settings.toMap(), sys));
        return null;
    }

    /** Restores the personal part. @return the preset (its systems for the caller to apply), or null when unknown */
    public Preset applyPreset(String name) {
        Preset p = name == null ? null : presets.get(name.toLowerCase(Locale.ROOT));
        if (p == null) return null;
        settings.load(p.personal());
        return p;
    }

    public boolean removePreset(String name) {
        return name != null && presets.remove(name.toLowerCase(Locale.ROOT)) != null;
    }

    public List<String> presetNames() {
        return new ArrayList<>(presets.keySet());
    }

    /** {settings: {...}, presets: {name: {personal: {...}, systems: {sys: {...}}}}}. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("settings", stringify(settings.toMap()));
        Map<String, Object> ps = new LinkedHashMap<>();
        presets.forEach((name, p) -> {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("personal", stringify(p.personal()));
            Map<String, Object> sys = new LinkedHashMap<>();
            p.systems().forEach((k, v) -> sys.put(k, stringify(v)));
            pm.put("systems", sys);
            ps.put(name, pm);
        });
        m.put("presets", ps);
        return m;
    }

    /** Reads {@link #toMap()} output back (values may come back as strings); bad values fall back to defaults. */
    public void load(Map<String, ?> m) {
        presets.clear();
        if (m == null) {
            settings.reset();
            return;
        }
        settings.load(m.get("settings") instanceof Map<?, ?> s ? cast(s) : null);
        if (m.get("presets") instanceof Map<?, ?> ps) {
            for (Map.Entry<?, ?> e : ps.entrySet()) {
                if (!(e.getValue() instanceof Map<?, ?> pm)) continue;
                Map<String, Object> personal = pm.get("personal") instanceof Map<?, ?> pp ? new LinkedHashMap<>(cast(pp)) : Map.of();
                Map<String, Map<String, Object>> systems = new LinkedHashMap<>();
                if (pm.get("systems") instanceof Map<?, ?> sm) {
                    for (Map.Entry<?, ?> se : sm.entrySet()) {
                        if (se.getValue() instanceof Map<?, ?> sv) systems.put(String.valueOf(se.getKey()), new LinkedHashMap<>(cast(sv)));
                    }
                }
                presets.put(String.valueOf(e.getKey()), new Preset(personal, systems));
            }
        }
    }

    private static Map<String, Object> stringify(Map<String, ?> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        in.forEach((k, v) -> out.put(k, String.valueOf(v)));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }
}
