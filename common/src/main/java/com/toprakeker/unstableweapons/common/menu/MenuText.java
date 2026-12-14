package com.toprakeker.unstableweapons.common.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small text helpers for menu names and lore. */
public final class MenuText {

    /** Lore line width (characters) before wrapping. */
    public static final int WRAP = 38;

    private MenuText() {
    }

    /** Word wrap; a single word longer than {@code width} is cut. */
    public static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        StringBuilder line = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            while (word.length() > width) {
                if (line.length() > 0) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                out.add(word.substring(0, width));
                word = word.substring(width);
            }
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** First letter upper case. */
    public static String capital(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "shapeTntPerBlock" / "shots-amount" / "damage.min" -> "Shape tnt per block" / "Shots amount" / "Damage min". */
    public static String humanize(String path) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '.' || c == '-' || c == '_') {
                b.append(' ');
            } else if (Character.isUpperCase(c) && i > 0 && Character.isLowerCase(path.charAt(i - 1))) {
                b.append(' ').append(Character.toLowerCase(c));
            } else {
                b.append(c);
            }
        }
        return capital(b.toString().replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT));
    }

    /** "minecraft:the_nether" -> "The Nether". */
    public static String dimension(String id) {
        if (id == null) return "?";
        String p = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        if (p.equals("overworld")) return "Overworld";
        StringBuilder b = new StringBuilder();
        for (String w : p.split("[_/]")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(capital(w));
        }
        return b.toString();
    }

    /** Cut to {@code max} characters with "...". */
    public static String cut(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 3)) + "...";
    }
}
