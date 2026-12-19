package com.toprakeker.unstableweapons.compat;

import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Texts {

    private Texts() {
    }

    public static ClickEvent suggest(String command) {
        return new ClickEvent.SuggestCommand(command);
    }

    public static HoverEvent showText(Text text) {
        return new HoverEvent.ShowText(text);
    }
}
