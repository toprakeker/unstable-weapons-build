package com.toprakeker.unstableweapons.common.menu;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * One screen of the chest menu: title, rows (1-6) and the buttons by slot. Slots without a button show
 * {@link Icon#filler()}. Both platforms render a Page the same way and send clicks back to {@link MenuSession}.
 */
public final class Page {

    /** What a click does. */
    @FunctionalInterface
    public interface Action {
        void run(Click click);
    }

    /** A slot's icon and its click action (null = only shows something). */
    public record Button(Icon icon, Action action) {
    }

    private final String id;
    private final String title;
    private final int rows;
    private final Map<Integer, Button> buttons = new TreeMap<>();

    public Page(String id, String title, int rows) {
        if (rows < 1 || rows > 6) throw new IllegalArgumentException("rows 1..6: " + rows);
        this.id = id;
        this.title = title;
        this.rows = rows;
    }

    public Page set(int slot, Icon icon, Action action) {
        if (slot < 0 || slot >= size()) throw new IllegalArgumentException("slot " + slot + " outside " + id);
        buttons.put(slot, new Button(icon, action));
        return this;
    }

    public Page show(int slot, Icon icon) {
        return set(slot, icon, null);
    }

    /** Stable page id (main, weapons, variants, order, victims, systems, keys, server, immortal, rods, magazine, help). */
    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public int rows() {
        return rows;
    }

    public int size() {
        return rows * 9;
    }

    /** @return null for an empty (filler) slot */
    public Button at(int slot) {
        return buttons.get(slot);
    }

    public Map<Integer, Button> buttons() {
        return Collections.unmodifiableMap(buttons);
    }

    /** The icon of a slot, filler when empty. */
    public Icon icon(int slot) {
        Button b = buttons.get(slot);
        return b == null ? Icon.filler() : b.icon();
    }

    /** Slot of the first button whose name equals {@code name} (case-insensitive), or -1. Tests and bots use it. */
    public int find(String name) {
        for (Map.Entry<Integer, Button> e : buttons.entrySet()) {
            if (e.getValue().icon().name().equalsIgnoreCase(name)) return e.getKey();
        }
        return -1;
    }

    /** Slot of the first button whose name starts with {@code prefix} (case-insensitive), or -1. */
    public int findPrefix(String prefix) {
        String p = prefix.toLowerCase(java.util.Locale.ROOT);
        for (Map.Entry<Integer, Button> e : buttons.entrySet()) {
            if (e.getValue().icon().name().toLowerCase(java.util.Locale.ROOT).startsWith(p)) return e.getKey();
        }
        return -1;
    }
}
