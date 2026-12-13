package com.toprakeker.unstableweapons.common.weapon;

/**
 * Ids, tags and item-data keys of the weapons added on top of the merged TOS / Wither Cannon set (boss cannon,
 * mafia rod, thorns machine, totem of null, stasis totem, magazine). Weapon ids are lower case (the registry
 * lower-cases lookups, so {@code nullTotem} typed in a command still resolves).
 */
public final class WeaponKeys {

    public static final String BOSS = "boss";
    public static final String MAFIA = "mafia";
    public static final String THORNS = "thorns";
    public static final String NULL_TOTEM = "nulltotem";
    public static final String STASIS_TOTEM = "stasistotem";
    public static final String MAGAZINE = "magazine";

    /** Settings systems (command path {@code /orbital settings systems <id>}). */
    public static final String SYS_BOSS = "boss";
    public static final String SYS_THORNS = "thorns";
    public static final String SYS_NULL_TOTEM = "nullTotem";
    public static final String SYS_MAFIA = "mafia";
    public static final String SYS_MAGAZINE = "magazine";

    /** Entity tags. */
    public static final String BOSS_TAG = "toa_boss";
    public static final String NULL_CHARGE_TAG = "toa_null_charge";
    public static final String STASIS_COPY_TAG = "toa_stasis_copy";

    /**
     * Item data: uuid of the entity a weapon acts on (the hooked entity of a mafia / thorns rod, the
     * {@code as <entity>} of /orbital debug fire). Read by mafia, thorns, totems, stasis.
     */
    public static final String SUBJECT = "subject";
    /**
     * Item data: comma separated uuids of the players a thorns rod / Totem of Null is linked to (written by
     * /orbital give|link thorns|nullTotem &lt;victims&gt;; same key as ArsenalIds.ITEM_TARGETS of the rods agent).
     */
    public static final String THORNS_TARGETS = "targets";
    /** FireRequest item data of a rod shot: uuid of the entity the rod's bobber hooked (rod modes write it). */
    public static final String HOOKED = "hooked";
    /** Item data on a totem kept by manual totem stasis: id shared with its copy in the barrel. */
    public static final String TOTEM_LINK = "totem_link";
    /** Item data on the un-interactable copy inside a barrel (value = link id). */
    public static final String STASIS_COPY = "stasis_copy";

    /** ArsenalState section of manual totem stasis copies: link id -> "dimension;x;y;z". */
    public static final String SECTION_TOTEM_STASIS = "totemStasis";

    private WeaponKeys() {
    }
}
