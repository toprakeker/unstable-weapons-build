package com.toprakeker.unstableweapons.common;

import java.util.Locale;

/** Parses "-2" (kick), "-1" (permanent) and "45s" / "30m" / "2h" / "7d". */
public final class DurationParser {

    public enum Kind { KICK, PERMANENT, TIMED }

    /** {@code unit} is one of s, m, h, d for timed values and 0 otherwise. */
    public record Duration(Kind kind, long amount, char unit) {

        public long seconds() {
            if (kind != Kind.TIMED) return -1;
            return amount * switch (unit) {
                case 'm' -> 60L;
                case 'h' -> 3600L;
                case 'd' -> 86400L;
                default -> 1L;
            };
        }

        /** "Permanent", "Kick (no ban)", "1 Hour", "45 Seconds". */
        public String describe() {
            if (kind == Kind.KICK) return "Kick (no ban)";
            if (kind == Kind.PERMANENT) return "Permanent";
            String name = switch (unit) {
                case 'm' -> "Minute";
                case 'h' -> "Hour";
                case 'd' -> "Day";
                default -> "Second";
            };
            return amount + " " + name + (amount == 1 ? "" : "s");
        }
    }

    private DurationParser() {
    }

    /** @return null when the text is not a valid duration */
    public static Duration parse(String text) {
        if (text == null) return null;
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.equals("-2")) return new Duration(Kind.KICK, 0, (char) 0);
        if (t.equals("-1")) return new Duration(Kind.PERMANENT, 0, (char) 0);
        if (t.length() < 2) return null;
        char unit = t.charAt(t.length() - 1);
        if ("smhd".indexOf(unit) < 0) return null;
        String digits = t.substring(0, t.length() - 1);
        if (digits.length() > 9 || !digits.chars().allMatch(Character::isDigit)) return null;
        long amount = Long.parseLong(digits);
        if (amount <= 0) return null;
        return new Duration(Kind.TIMED, amount, unit);
    }

    /** A positive timed duration (railgun delay): "-1"/"-2" are rejected. */
    public static Duration parseTimed(String text) {
        Duration d = parse(text);
        return d != null && d.kind() == Kind.TIMED ? d : null;
    }
}
