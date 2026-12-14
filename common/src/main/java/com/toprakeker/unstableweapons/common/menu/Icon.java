package com.toprakeker.unstableweapons.common.menu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What a menu slot shows, platform-neutral: an item id ("minecraft:tnt"), a coloured name, lore lines, an optional
 * enchantment glint, a stack count and, for player heads, the uuid of an online player whose skin the head shows.
 * Colours are Minecraft colour names (gold, yellow, green, red, gray, aqua, white, ...). Fabric turns an Icon into an
 * ItemStack with components, Paper into an ItemStack with ItemMeta; unknown item ids fall back to paper.
 */
public final class Icon {

    /** One lore line. */
    public record Line(String text, String color) {
    }

    private final String item;
    private final String name;
    private String color = "white";
    private final List<Line> lore = new ArrayList<>();
    private boolean glint;
    private int count = 1;
    private String head;

    private Icon(String item, String name) {
        this.item = item;
        this.name = name;
    }

    public static Icon of(String item, String name) {
        return new Icon(item, name);
    }

    /** Black glass pane without a name: fills the empty slots (the buttons stand out against it). */
    public static Icon filler() {
        return new Icon("minecraft:black_stained_glass_pane", " ").color("gray");
    }

    public Icon color(String c) {
        this.color = c;
        return this;
    }

    /** Adds a grey lore line. */
    public Icon lore(String text) {
        return lore(text, "gray");
    }

    public Icon lore(String text, String c) {
        lore.add(new Line(text, c));
        return this;
    }

    /** Adds {@code text} wrapped to lines of at most {@link MenuText#WRAP} characters. */
    public Icon wrap(String text, String c) {
        for (String l : MenuText.wrap(text, MenuText.WRAP)) lore(l, c);
        return this;
    }

    public Icon glint(boolean on) {
        this.glint = on;
        return this;
    }

    /** Stack size shown on the icon, clamped to 1..64. */
    public Icon count(int n) {
        this.count = Math.max(1, Math.min(64, n));
        return this;
    }

    /** Player head showing the skin of this (online) player uuid. */
    public Icon head(String uuid) {
        this.head = uuid;
        return this;
    }

    public String item() {
        return item;
    }

    public String name() {
        return name;
    }

    public String color() {
        return color;
    }

    public List<Line> lore() {
        return Collections.unmodifiableList(lore);
    }

    public boolean glint() {
        return glint;
    }

    public int count() {
        return count;
    }

    public String head() {
        return head;
    }

    /** Name + lore as plain text (tests, logs). */
    public String plain() {
        StringBuilder b = new StringBuilder(name);
        for (Line l : lore) b.append(" | ").append(l.text());
        return b.toString();
    }
}
