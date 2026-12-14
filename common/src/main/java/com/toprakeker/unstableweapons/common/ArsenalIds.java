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
    /** Dimension of the stasis / stasis totem coordinates ("minecraft:overworld"; missing = the user's world). */
    public static final String ITEM_STASIS_DIM = "stasis_dim";
    /** Rod uses left (int, 1-64) and the never-breaks flag (byte/int 1) written by /orbital give | link. */
    public static final String ITEM_USES = "uses";
    public static final String ITEM_INFINITE = "infinite";
    /** Linked victims of thorns rods / Totems of Null: comma separated player uuids, and their names (same order). */
    public static final String ITEM_TARGETS = "targets";
    public static final String ITEM_TARGET_NAMES = "target_names";
    /** Unstable rods: the armed bobber (dimension + exact position), mirrored from ArsenalState section "rods". */
    public static final String ITEM_BOBBER_DIM = "bobber_dim";
    public static final String ITEM_BOBBER_X = "bobber_x";
    public static final String ITEM_BOBBER_Y = "bobber_y";
    public static final String ITEM_BOBBER_Z = "bobber_z";
    /** Unstable rods: the block the caster looked at when casting (the strike target; none = the bobber). */
    public static final String ITEM_AIM_DIM = "aim_dim";
    public static final String ITEM_AIM_X = "aim_x";
    public static final String ITEM_AIM_Y = "aim_y";
    public static final String ITEM_AIM_Z = "aim_z";
    /** Only in FireRequest.itemData of a rod shot: uuid of the entity the rod's bobber hooked (mafia rod). */
    public static final String ITEM_HOOKED = "hooked";

    /** Permission node (Paper) for op-level commands. */
    public static final String PERM_ADMIN = "unstableweapons.admin";

    private ArsenalIds() {
    }
}
