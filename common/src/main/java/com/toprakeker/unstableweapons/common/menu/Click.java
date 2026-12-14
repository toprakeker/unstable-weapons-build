package com.toprakeker.unstableweapons.common.menu;

/**
 * A click on a menu slot as the menu understands it. Everything else a client can do in a container (number keys,
 * drop, middle click, double-click collect, drag) arrives as {@link #OTHER} and is ignored; the platform cancels the
 * inventory action itself in every case.
 */
public enum Click {
    LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT, OTHER;

    public boolean shift() {
        return this == SHIFT_LEFT || this == SHIFT_RIGHT;
    }

    public boolean right() {
        return this == RIGHT || this == SHIFT_RIGHT;
    }

    /** Vanilla click parameters: PICKUP (mode 0) / QUICK_MOVE (mode 1) with button 0 = left, 1 = right. */
    public static Click of(int mode, int button) {
        if (mode == 0) return button == 0 ? LEFT : button == 1 ? RIGHT : OTHER;
        if (mode == 1) return button == 0 ? SHIFT_LEFT : button == 1 ? SHIFT_RIGHT : OTHER;
        return OTHER;
    }

    /** "left", "right", "shift_left", "shift_right" (debug command). */
    public static Click parse(String s) {
        for (Click c : values()) if (c.name().equalsIgnoreCase(s)) return c;
        return LEFT;
    }
}
