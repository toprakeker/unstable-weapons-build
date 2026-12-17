package com.toprakeker.unstableweapons.common.weapon;

/**
 * Platform independent description of a weapon.
 *
 * @param id          lower-case id used by commands, item data and the registry ("nuke", "wither", ...)
 * @param system      settings system it reads ("osc", "withercannon", ...; see ArsenalSchemas)
 * @param displayName default item name
 * @param item        what the item is built on
 * @param trigger     when the vanilla rod mode fires it
 */
public record WeaponInfo(String id, String system, String displayName, ItemBase item, Trigger trigger) {

    /** Weapon or tool (menus, help); see {@link Category}. */
    public Category category() {
        return Category.of(id);
    }

    public enum ItemBase { FISHING_ROD, CROSSBOW, TOTEM, NONE }

    public enum Trigger {
        /** Fired rod-delay ticks after the cast, at the block in the crosshair at cast time (Tovek Orbital Strike). */
        CAST,
        /** Fired when the cast rod is reeled in, at the block in the crosshair at that moment (Wither Cannon). */
        REEL,
        /** Fired on right click with the item (railgun crossbow). */
        USE,
        /** Never fired by an item, only by commands / other systems. */
        COMMAND
    }
}
