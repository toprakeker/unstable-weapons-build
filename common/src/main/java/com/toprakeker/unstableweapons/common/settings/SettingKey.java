package com.toprakeker.unstableweapons.common.settings;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Declaration of one setting: dotted path, type, default, limits and a one-line description. The path doubles as
 * the command path ("nuke.size" -> "... nuke size <value>") and as the key in the config file.
 * Declare keys in {@code ArsenalSchemas}; parsing, persistence and the command tree come for free.
 */
public final class SettingKey {

    private final String path;
    private final SettingType type;
    private final Object def;
    private final double min;
    private final double max;
    private final Supplier<List<String>> choices;
    private final Function<String, String> validator;
    private final String description;

    private SettingKey(String path, SettingType type, Object def, double min, double max,
                       Supplier<List<String>> choices, Function<String, String> validator, String description) {
        if (path == null || path.isBlank() || path.startsWith(".") || path.endsWith(".") || path.contains(" ")) {
            throw new IllegalArgumentException("bad setting path: " + path);
        }
        this.path = path;
        this.type = type;
        this.def = def;
        this.min = min;
        this.max = max;
        this.choices = choices;
        this.validator = validator;
        this.description = description;
    }

    public static SettingKey bool(String path, boolean def, String description) {
        return new SettingKey(path, SettingType.BOOL, def, 0, 0, null, null, description);
    }

    public static SettingKey integer(String path, int def, int min, int max, String description) {
        if (def < min || def > max) throw new IllegalArgumentException(path + ": default outside limits");
        return new SettingKey(path, SettingType.INT, def, min, max, null, null, description);
    }

    public static SettingKey decimal(String path, double def, double min, double max, String description) {
        if (def < min || def > max) throw new IllegalArgumentException(path + ": default outside limits");
        return new SettingKey(path, SettingType.DOUBLE, def, min, max, null, null, description);
    }

    public static SettingKey text(String path, String def, String description) {
        return text(path, def, description, v -> null);
    }

    /** @param validator returns an error message, or null when the value is fine */
    public static SettingKey text(String path, String def, String description, Function<String, String> validator) {
        if (validator.apply(def) != null) throw new IllegalArgumentException(path + ": invalid default");
        return new SettingKey(path, SettingType.STRING, def, 0, 0, null, validator, description);
    }

    /** @param choices allowed values, read every time (registries may grow after the key is declared) */
    public static SettingKey choice(String path, String def, Supplier<List<String>> choices, String description) {
        return new SettingKey(path, SettingType.CHOICE, def, 0, 0, choices, null, description);
    }

    public String path() {
        return path;
    }

    public SettingType type() {
        return type;
    }

    public Object defaultValue() {
        return def;
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public String description() {
        return description;
    }

    public List<String> choices() {
        return choices == null ? List.of() : choices.get();
    }

    /** Values offered by tab completion. */
    public List<String> suggestions() {
        return switch (type) {
            case BOOL -> List.of("enabled", "disabled");
            case CHOICE -> choices();
            case INT, DOUBLE, STRING -> List.of(format(def));
        };
    }

    /** Parses user / config text into a stored value. @throws IllegalArgumentException with a readable message */
    public Object parse(String raw) {
        String v = raw == null ? "" : raw.trim();
        switch (type) {
            case BOOL -> {
                return switch (v.toLowerCase(Locale.ROOT)) {
                    case "true", "enabled", "enable", "on", "yes" -> Boolean.TRUE;
                    case "false", "disabled", "disable", "off", "no" -> Boolean.FALSE;
                    default -> throw new IllegalArgumentException("Invalid value! Use enabled or disabled");
                };
            }
            case INT -> {
                int n;
                try {
                    n = Integer.parseInt(v);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid number!");
                }
                if (n < min || n > max) {
                    throw new IllegalArgumentException(path + " must be between " + (int) min + " and " + (int) max + "!");
                }
                return n;
            }
            case DOUBLE -> {
                double d;
                try {
                    d = Double.parseDouble(v);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid number!");
                }
                if (!Double.isFinite(d)) throw new IllegalArgumentException("Invalid number!");
                if (d < min || d > max) {
                    throw new IllegalArgumentException(path + " must be between " + fmt(min) + " and " + fmt(max) + "!");
                }
                return d;
            }
            case CHOICE -> {
                List<String> ok = choices();
                for (String c : ok) if (c.equalsIgnoreCase(v)) return c;
                throw new IllegalArgumentException("Unknown " + path + " '" + v + "'. Use one of: " + String.join(", ", ok));
            }
            default -> {
                String err = validator.apply(v);
                if (err != null) throw new IllegalArgumentException(err);
                return v;
            }
        }
    }

    /** A value read from a config file (Boolean / Number / String) as a stored value, or null when invalid. */
    public Object coerceOrNull(Object stored) {
        if (stored == null) return null;
        try {
            if (stored instanceof Number n) {
                if (type == SettingType.INT) {
                    double d = n.doubleValue();
                    if (d != Math.rint(d)) return null;
                    return parse(String.valueOf((long) d));
                }
                if (type == SettingType.DOUBLE) return parse(String.valueOf(n.doubleValue()));
            }
            return parse(String.valueOf(stored));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Human readable value ("enabled", "0.75", "default"). */
    public String format(Object value) {
        if (value instanceof Boolean b) return b ? "enabled" : "disabled";
        if (value instanceof Double d) return fmt(d);
        return String.valueOf(value);
    }

    private static String fmt(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }
}
