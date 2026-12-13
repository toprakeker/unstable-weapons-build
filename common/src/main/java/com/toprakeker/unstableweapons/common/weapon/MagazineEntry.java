package com.toprakeker.unstableweapons.common.weapon;

/**
 * One queued strike of a player's magazine: weapon id at a block of a dimension. Stored as one string
 * ("dimension;x;y;z;weapon") in ArsenalState on both platforms.
 */
public record MagazineEntry(String dimension, int x, int y, int z, String weapon) {

    public MagazineEntry {
        if (dimension == null || dimension.isEmpty() || dimension.contains(";")) throw new IllegalArgumentException("bad dimension");
        if (weapon == null || weapon.isEmpty() || weapon.contains(";")) throw new IllegalArgumentException("bad weapon");
    }

    public String encode() {
        return dimension + ";" + x + ";" + y + ";" + z + ";" + weapon;
    }

    /** @return null when the text is not a valid entry */
    public static MagazineEntry decode(String s) {
        if (s == null) return null;
        String[] f = s.split(";");
        if (f.length != 5) return null;
        try {
            return new MagazineEntry(f[0], Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4]);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public String describe() {
        return weapon + " at " + x + " " + y + " " + z + (dimension.equals("minecraft:overworld") ? "" : " (" + dimension + ")");
    }
}
