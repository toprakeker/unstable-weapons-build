package com.toprakeker.unstableweapons.common.wither;

import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Wither cannon settings coming from older files.
 * <ul>
 *   <li>{@link #upgradeLegacy}: the withercannon section of an Unstable Weapons 0.1.0 config, which had
 *       {@code aimRange} (the aim distance, now {@code range} as in Wither Cannon 1.0.8) and the Orbital+ style
 *       {@code range} (landing radius, 0 = radius), {@code shots-amount} (0 = shots), {@code density} (skull factor)
 *       and {@code interval} keys. They are folded into the 1.0.8 keys so a strike stays what it was.</li>
 *   <li>{@link #importWitherCannon}: the values of an Orbital Wither Cannon 1.0.8 config
 *       ({@code config/withercannon.json} / {@code plugins/WitherCannon/config.yml}) found on the server. Runs once per
 *       server (the config remembers it in {@code migrations}); a key is taken only while the Unstable Weapons
 *       value is still its default, so a value already changed through /orbital settings is kept.</li>
 * </ul>
 */
public final class WitherCannonMigration {

    /** Marker stored in the config's {@code migrations} list once withercannon.json / config.yml was imported. */
    public static final String MARKER = "withercannon-1.0.8";

    /** The Wither Cannon 1.0.8 config keys, in its order. Same names in Unstable Weapons. */
    public static final List<String> KEYS = List.of("shots", "skulls", "radius", "flightTicks", "maxLiveSkulls",
            "extraBlastPower", "range");

    private WitherCannonMigration() {
    }

    /**
     * Rewrites a 0.1.0 withercannon section in place (no-op for a current one).
     * @return one line per changed key (for the log)
     */
    public static List<String> upgradeLegacy(Map<String, Object> raw) {
        List<String> notes = new ArrayList<>();
        if (raw == null || !raw.containsKey("aimRange")) return notes; // current format: `range` is the aim distance
        Object aim = raw.remove("aimRange");
        Object oldRange = raw.remove("range"); // Orbital+ alias: landing radius, 0 = use radius
        raw.put("range", aim);
        notes.add("withercannon: aimRange " + aim + " -> range (Wither Cannon 1.0.8 name of the aim distance)");
        double r = num(oldRange, 0);
        if (r > 0) {
            raw.put("radius", r);
            notes.add("withercannon: old landing-radius alias range=" + oldRange + " -> radius");
        }
        Object shotsAmount = raw.remove("shots-amount");
        if (num(shotsAmount, 0) > 0) {
            raw.put("shots", (int) num(shotsAmount, 0));
            notes.add("withercannon: shots-amount=" + shotsAmount + " -> shots");
        }
        Object density = raw.remove("density");
        double d = num(density, 1.0);
        if (d != 1.0) {
            long skulls = Math.round(num(raw.get("skulls"), 1500) * d);
            raw.put("skulls", (int) Math.max(1, Math.min(2500, skulls)));
            notes.add("withercannon: density=" + density + " folded into skulls=" + raw.get("skulls"));
        }
        Object interval = raw.remove("interval");
        if (num(interval, 0) > 0) {
            notes.add("withercannon: interval=" + interval + " dropped (Wither Cannon 1.0.8 times its salvos itself)");
        }
        return notes;
    }

    /**
     * Copies the Wither Cannon 1.0.8 values into {@code uw} where {@code uw} still holds the default.
     * @param wc key -> value as read (and clamped) by the copied 1.0.8 config code; missing keys are skipped
     * @return one line per imported key
     */
    public static List<String> importWitherCannon(Settings uw, Map<String, ?> wc) {
        List<String> notes = new ArrayList<>();
        if (wc == null) return notes;
        for (String k : KEYS) {
            Object v = wc.get(k);
            SettingKey key = uw.schema().get(k);
            if (v == null || key == null) continue;
            Object current = uw.get(k);
            if (!same(current, key.defaultValue())) {
                notes.add("withercannon: " + k + " kept at " + current + " (changed in Unstable Weapons; withercannon " + v + ")");
                continue;
            }
            if (same(current, v)) continue;
            String err = uw.set(k, String.valueOf(v));
            notes.add(err == null ? "withercannon: " + k + " = " + uw.get(k) + " (from the Wither Cannon config)"
                    : "withercannon: " + k + " = " + v + " not taken: " + err);
        }
        return notes;
    }

    /** Convenience: the 7 values of a Wither Cannon config object, in {@link #KEYS} order. */
    public static Map<String, Object> values(int shots, int skulls, double radius, int flightTicks, int maxLiveSkulls,
                                             double extraBlastPower, double range) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("shots", shots);
        m.put("skulls", skulls);
        m.put("radius", radius);
        m.put("flightTicks", flightTicks);
        m.put("maxLiveSkulls", maxLiveSkulls);
        m.put("extraBlastPower", extraBlastPower);
        m.put("range", range);
        return m;
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) return Double.compare(x.doubleValue(), y.doubleValue()) == 0;
        return Objects.equals(a, b);
    }

    private static double num(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return def;
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
