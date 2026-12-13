package com.toprakeker.unstableweapons.common;

/**
 * Every identifier the mod puts into the world. All of them differ from Tovek Orbital Strike ("tovek_*") and Orbital
 * Wither Cannon ("nexus_wither_cannon") so the three jars can be installed side by side without reacting to each
 * other's entities or items.
 */
public final class ArsenalIds {

    /** Fabric mod id, Paper plugin namespace, PersistentState id and item data root key. */
    public static final String MOD_ID = "unstableweapons";
    public static final String PLUGIN_NAME = "UnstableWeapons";

    /** Entity tags (Fabric command tags / Paper scoreboard tags). */
    public static final String STAB_TAG = "toa_stab";
    public static final String NUKE_TAG = "toa_nuke";
    public static final String RAILGUN_TAG = "toa_railgun";
    public static final String WOLF_TAG = "toa_wolf";
    public static final String WITHER_SKULL_TAG = "toa_wither_skull";

    /** Item data keys (inside the mod's own compound / PDC namespace). */
    public static final String ITEM_WEAPON = "weapon";
    public static final String ITEM_UUID = "uuid";
    /** Per-item setting overrides: a compound of "settingKey" -> value for the weapon's system. */
    public static final String ITEM_OVERRIDES = "overrides";
    /** Owner of the item (Orbital Ownership): player uuid and last known name. */
    public static final String ITEM_OWNER = "owner";
    public static final String ITEM_OWNER_NAME = "owner_name";
    public static final String ITEM_STASIS_X = "stasis_x";
    public static final String ITEM_STASIS_Y = "stasis_y";
    public static final String ITEM_STASIS_Z = "stasis_z";

    /** Permission node (Paper) for op-level commands. */
    public static final String PERM_ADMIN = "unstableweapons.admin";

    private ArsenalIds() {
    }
}
