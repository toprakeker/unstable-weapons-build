package com.toprakeker.unstableweapons.common.rod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every armed Unstable rod of the server, by rod (item) uuid, plus the uses left of multi-use rods.
 * Pure logic shared by Fabric and Paper; the platform mirrors {@link #toMap()} into ArsenalState section "rods"
 * after every change and reads it back with {@link #load(Map)} when the server starts.
 * <ul>
 *   <li>{@link #arm}: a rod was cast; a rod has at most one bobber, casting it again replaces the old entry.</li>
 *   <li>{@link #disarm}: the rod fired (or was cleared); returns the entry to fire at.</li>
 *   <li>uses: a rod made with N uses breaks when the N-th shot is fired; the state copy keeps dupes in check.</li>
 * </ul>
 */
public final class RodBook {

    private final Map<String, ArmedRod> armed = new LinkedHashMap<>();
    private final Map<String, Integer> uses = new LinkedHashMap<>();

    public ArmedRod arm(String rodId, String owner, String ownerName, String weapon, String dim, double x, double y, double z) {
        ArmedRod r = new ArmedRod(rodId, owner, ownerName, weapon, dim, x, y, z);
        armed.remove(rodId); // re-insert at the end: list order = arming order
        armed.put(rodId, r);
        return r;
    }

    public ArmedRod get(String rodId) {
        return rodId == null ? null : armed.get(rodId);
    }

    public boolean isArmed(String rodId) {
        return rodId != null && armed.containsKey(rodId);
    }

    /** @return the removed entry, or null when the rod was not armed */
    public ArmedRod disarm(String rodId) {
        return rodId == null ? null : armed.remove(rodId);
    }

    public Collection<ArmedRod> all() {
        return Collections.unmodifiableCollection(armed.values());
    }

    public int size() {
        return armed.size();
    }

    public List<ArmedRod> ownedBy(String owner) {
        List<ArmedRod> out = new ArrayList<>();
        for (ArmedRod r : armed.values()) if (owner != null && owner.equals(r.owner())) out.add(r);
        return out;
    }

    /** Removes every entry (of one owner when {@code owner} is not null). @return removed entries */
    public List<ArmedRod> clear(String owner) {
        List<ArmedRod> out = new ArrayList<>();
        armed.values().removeIf(r -> {
            boolean hit = owner == null || owner.equals(r.owner());
            if (hit) out.add(r);
            return hit;
        });
        return out;
    }

    /**
     * Uses left for a rod: the smaller of what the item says and what the server recorded (a duplicated rod cannot
     * fire more often than the original). Never below 0.
     */
    public int usesLeft(String rodId, int itemUses) {
        Integer s = uses.get(rodId);
        int left = s == null ? itemUses : Math.min(s, itemUses);
        return Math.max(0, left);
    }

    public void setUses(String rodId, int left) {
        uses.put(rodId, Math.max(0, left));
    }

    public void forgetUses(String rodId) {
        uses.remove(rodId);
    }

    /** {armed: {rodId: {...}}, uses: {rodId: n}}. */
    public Map<String, Object> toMap() {
        Map<String, Object> a = new LinkedHashMap<>();
        for (ArmedRod r : armed.values()) a.put(r.id(), r.toMap());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("armed", a);
        m.put("uses", new LinkedHashMap<>(uses));
        return m;
    }

    /** Replaces the content with a persisted map. @return number of unusable entries skipped */
    public int load(Map<String, ?> m) {
        armed.clear();
        uses.clear();
        if (m == null) return 0;
        int bad = 0;
        if (m.get("armed") instanceof Map<?, ?> a) {
            for (Map.Entry<?, ?> e : a.entrySet()) {
                ArmedRod r = e.getValue() instanceof Map<?, ?> rm ? ArmedRod.fromMap(String.valueOf(e.getKey()), cast(rm)) : null;
                if (r == null) {
                    bad++;
                    continue;
                }
                armed.put(r.id(), r);
            }
        }
        if (m.get("uses") instanceof Map<?, ?> u) {
            for (Map.Entry<?, ?> e : u.entrySet()) {
                if (e.getValue() instanceof Number n) uses.put(String.valueOf(e.getKey()), n.intValue());
                else {
                    try {
                        uses.put(String.valueOf(e.getKey()), Integer.parseInt(String.valueOf(e.getValue())));
                    } catch (NumberFormatException ex) {
                        bad++;
                    }
                }
            }
        }
        return bad;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> cast(Map<?, ?> m) {
        return (Map<String, ?>) m;
    }
}
