package com.toprakeker.unstableweapons.common.rod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One armed Unstable rod: the rod (item uuid) whose bobber is out, and where that bobber is. The bobber position is
 * the target the rod controls. Lives in {@link RodBook}; persisted in ArsenalState section "rods".
 * Positions are exact bobber coordinates; the target block is worked out at fire time ({@link RodTarget}).
 */
public final class ArmedRod {

    private final String id;
    private String owner;
    private String ownerName;
    private String weapon;
    private String dim;
    private double x;
    private double y;
    private double z;
    private boolean landed;
    private String hooked;
    /** The block the caster looked at when casting (dimension + block), or null: then the bobber is the target. */
    private String aimDim;
    private int[] aim;

    public ArmedRod(String id, String owner, String ownerName, String weapon, String dim, double x, double y, double z) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.weapon = weapon;
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public String id() {
        return id;
    }

    /** Uuid of the player who cast it (for the visible bobber; anyone holding the rod can fire it). */
    public String owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public String weapon() {
        return weapon;
    }

    /** Dimension id, e.g. "minecraft:overworld". */
    public String dim() {
        return dim;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    /** True once the bobber came to rest (ground, water, hooked entity); the position is frozen from then on. */
    public boolean landed() {
        return landed;
    }

    /** Uuid of the entity the bobber hooked, or null. */
    public String hooked() {
        return hooked;
    }

    /**
     * New bobber position. While flying it follows the bobber; once landed it stays put.
     *
     * @return true when something changed
     */
    public boolean move(String newDim, double nx, double ny, double nz, boolean nowLanded) {
        if (landed) return false;
        boolean changed = !newDim.equals(dim) || nx != x || ny != y || nz != z || nowLanded;
        dim = newDim;
        x = nx;
        y = ny;
        z = nz;
        landed = nowLanded;
        return changed;
    }

    /** Freezes the current position (owner left mid-flight, or the flight took too long). */
    public boolean land() {
        if (landed) return false;
        landed = true;
        return true;
    }

    public boolean hook(String entityUuid) {
        if (entityUuid == null ? hooked == null : entityUuid.equals(hooked)) return false;
        hooked = entityUuid;
        return true;
    }

    /** Sets the looked-at target block (null clears it). */
    public void aim(String dimension, int[] block) {
        if (block == null || dimension == null) {
            aimDim = null;
            aim = null;
        } else {
            aimDim = dimension;
            aim = new int[] {block[0], block[1], block[2]};
        }
    }

    /** True when the rod has a looked-at target block (it then fires there, not at the bobber). */
    public boolean hasAim() {
        return aim != null;
    }

    /** Looked-at target block {x, y, z}, or null. */
    public int[] aimBlock() {
        return aim == null ? null : aim.clone();
    }

    public String aimDim() {
        return aimDim;
    }

    public void setOwner(String uuid, String name) {
        owner = uuid;
        ownerName = name;
    }

    public long blockX() {
        return (long) Math.floor(x);
    }

    public long blockZ() {
        return (long) Math.floor(z);
    }

    /** Flat map for ArsenalState (Fabric NbtCompound / Paper YAML section). */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        if (owner != null) m.put("owner", owner);
        if (ownerName != null) m.put("ownerName", ownerName);
        m.put("weapon", weapon);
        m.put("dim", dim);
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        m.put("landed", landed);
        if (hooked != null) m.put("hooked", hooked);
        if (aim != null) {
            m.put("aimDim", aimDim);
            m.put("aimX", aim[0]);
            m.put("aimY", aim[1]);
            m.put("aimZ", aim[2]);
        }
        return m;
    }

    /** @return null when the map is unusable (missing weapon / dimension / coordinates) */
    public static ArmedRod fromMap(String id, Map<String, ?> m) {
        if (id == null || m == null) return null;
        Object w = m.get("weapon"), d = m.get("dim");
        Double px = num(m.get("x")), py = num(m.get("y")), pz = num(m.get("z"));
        if (w == null || d == null || px == null || py == null || pz == null) return null;
        ArmedRod r = new ArmedRod(id, str(m.get("owner")), str(m.get("ownerName")), String.valueOf(w), String.valueOf(d),
                px, py, pz);
        Object l = m.get("landed");
        r.landed = l instanceof Boolean b ? b : l != null && (l.toString().equals("1") || l.toString().equalsIgnoreCase("true"));
        r.hooked = str(m.get("hooked"));
        Double ax = num(m.get("aimX")), ay = num(m.get("aimY")), az = num(m.get("aimZ"));
        String ad = str(m.get("aimDim"));
        if (ax != null && ay != null && az != null && ad != null) {
            r.aim(ad, new int[] {(int) Math.floor(ax), (int) Math.floor(ay), (int) Math.floor(az)});
        }
        return r;
    }

    private static String str(Object o) {
        return o == null || o.toString().isEmpty() ? null : o.toString();
    }

    private static Double num(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return null;
        try {
            return Double.parseDouble(o.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "%s %s at %s %.1f %.1f %.1f%s%s", id, weapon, dim, x, y, z,
                landed ? "" : " (flying)", aim == null ? "" : " aim " + aim[0] + " " + aim[1] + " " + aim[2]);
    }
}
