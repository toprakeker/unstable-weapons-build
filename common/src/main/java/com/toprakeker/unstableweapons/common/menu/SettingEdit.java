package com.toprakeker.unstableweapons.common.menu;

import com.toprakeker.unstableweapons.common.menu.SettingLabels.Label;
import com.toprakeker.unstableweapons.common.menu.SettingLabels.Unit;
import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingType;
import com.toprakeker.unstableweapons.common.settings.Settings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * What a click on a setting button does, without any platform code: booleans toggle, numbers go up (left click) or
 * down (right click) by a step (shift = x10) and are clamped to the key's limits, choices cycle (right click =
 * back), text keys are edited in chat. Also the button itself (icon, current value, default, what a click does).
 */
public final class SettingEdit {

    private SettingEdit() {
    }

    /** +/- step of a number key: the label's step, else one that fits the range (ticks: 1 s = 20 ticks). */
    public static double step(SettingKey key, Label label) {
        if (label != null && label.step() > 0) return label.step();
        double span = key.max() - key.min();
        if (key.type() == SettingType.DOUBLE) {
            if (span <= 2) return 0.05;
            if (span <= 100) return 0.5;
            if (span <= 2000) return 1;
            return 10;
        }
        if (label != null && label.unit() == Unit.TICKS && span >= 1000) return 20;
        if (span <= 100) return 1;
        if (span <= 2000) return 10;
        return 100;
    }

    /** The value a number key gets from a click: current +/- step (x10 with shift), clamped, as text for Settings.set. */
    public static String bump(SettingKey key, Object current, Click click, double step) {
        double v = ((Number) current).doubleValue();
        double d = step * (click.shift() ? 10 : 1) * (click.right() ? -1 : 1);
        double n = clamp(v + d, key.min(), key.max());
        if (key.type() == SettingType.INT) return String.valueOf((long) Math.rint(n));
        BigDecimal b = BigDecimal.valueOf(n).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        return b.toPlainString();
    }

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Next (or with {@code back} the previous) choice, wrapping around. */
    public static String cycle(SettingKey key, Object current, boolean back) {
        List<String> c = key.choices();
        if (c.isEmpty()) return String.valueOf(current);
        int i = c.indexOf(String.valueOf(current));
        int n = c.size();
        int next = i < 0 ? 0 : back ? (i - 1 + n) % n : (i + 1) % n;
        return c.get(next);
    }

    /**
     * Applies a click to {@code settings}. @return null when nothing changed (text keys: edited in chat),
     * "" when the value changed, or an error message
     */
    public static String apply(Settings settings, SettingKey key, Label label, Click click) {
        Object cur = settings.get(key.path());
        String raw;
        switch (key.type()) {
            case BOOL -> raw = String.valueOf(!((Boolean) cur));
            case INT, DOUBLE -> raw = bump(key, cur, click, step(key, label));
            case CHOICE -> raw = cycle(key, cur, click.right());
            default -> {
                return null;
            }
        }
        String err = settings.set(key.path(), raw);
        return err == null ? "" : err;
    }

    /** "On" / "Off", "40 ticks (2 s)", "57 blocks", "Rings". */
    public static String show(SettingKey key, Label label, Object value) {
        if (value instanceof Boolean b) return b ? "On" : "Off";
        if (key.type() == SettingType.CHOICE) return WeaponVariants.label(String.valueOf(value));
        if (value instanceof Number n && label != null) {
            String num = key.format(value);
            return switch (label.unit()) {
                case TICKS -> num + " ticks (" + seconds(n.doubleValue() / 20.0) + " s)";
                case NONE -> num;
                case TIMES -> "x" + num;
                default -> num + " " + label.unit().suffix;
            };
        }
        return MenuText.cut(key.format(value), 40);
    }

    private static String seconds(double s) {
        return BigDecimal.valueOf(s).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** The menu button of one setting (click handling is done by the caller with {@link #apply}). */
    public static Icon icon(String scope, SettingKey key, Object value) {
        Label label = SettingLabels.of(scope, key);
        Object def = key.defaultValue();
        boolean isDefault = String.valueOf(def).equals(String.valueOf(value));
        Icon i;
        switch (key.type()) {
            case BOOL -> {
                boolean on = (Boolean) value;
                i = Icon.of(on ? "minecraft:lime_dye" : "minecraft:red_dye", label.name()).color(on ? "green" : "red");
            }
            case INT, DOUBLE -> i = Icon.of(label.unit() == Unit.TICKS || label.unit() == Unit.SECONDS
                    ? "minecraft:clock" : "minecraft:repeater", label.name()).color("yellow");
            case CHOICE -> i = Icon.of("minecraft:name_tag", label.name()).color("aqua");
            default -> i = Icon.of("minecraft:writable_book", label.name()).color("white");
        }
        String desc = SettingLabels.description(key);
        if (!desc.isEmpty()) i.wrap(desc, "gray");
        if (label.hint() != null) i.wrap(label.hint(), "dark_gray");
        i.lore("Now: " + show(key, label, value), isDefault ? "white" : "gold");
        i.lore("Default: " + show(key, label, def), "dark_gray");
        switch (key.type()) {
            case BOOL -> i.lore("Click to turn " + ((Boolean) value ? "off" : "on"), "yellow");
            case INT, DOUBLE -> {
                String st = key.format(key.type() == SettingType.INT ? (Object) (int) step(key, label) : (Object) step(key, label));
                i.lore("Range: " + key.format(key.type() == SettingType.INT ? (Object) (int) key.min() : (Object) key.min())
                        + " to " + key.format(key.type() == SettingType.INT ? (Object) (int) key.max() : (Object) key.max()), "dark_gray");
                i.lore("Left click: +" + st + "   Right click: -" + st, "yellow");
                i.lore("Shift-click: 10 times as much", "yellow");
            }
            case CHOICE -> {
                List<String> c = key.choices();
                i.wrap("Options: " + String.join(", ", c.stream().map(WeaponVariants::label).toList()), "dark_gray");
                i.lore("Click: next   Right click: back", "yellow");
            }
            default -> i.lore("Click to change it in the chat", "yellow");
        }
        i.glint(!isDefault);
        return i;
    }
}
