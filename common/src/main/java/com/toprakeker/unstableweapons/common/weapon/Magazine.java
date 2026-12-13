package com.toprakeker.unstableweapons.common.weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A player's strike queue (Orbital+ magazine): add, list, remove slot n (1-based), clear. Pure logic; the
 * platforms persist {@link #encode()} in ArsenalState section "magazines" under the player's uuid.
 */
public final class Magazine {

    private final List<MagazineEntry> entries = new ArrayList<>();
    private final int capacity;

    public Magazine(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    public static Magazine decode(List<String> stored, int capacity) {
        Magazine m = new Magazine(Math.max(capacity, stored == null ? 0 : stored.size()));
        if (stored != null) for (String s : stored) {
            MagazineEntry e = MagazineEntry.decode(s);
            if (e != null) m.entries.add(e);
        }
        return m;
    }

    public List<String> encode() {
        List<String> out = new ArrayList<>();
        for (MagazineEntry e : entries) out.add(e.encode());
        return out;
    }

    /** @return the new slot number (1-based), or -1 when full */
    public int add(MagazineEntry e) {
        if (entries.size() >= capacity) return -1;
        entries.add(e);
        return entries.size();
    }

    /** @return the removed entry, or null when the slot does not exist */
    public MagazineEntry remove(int slot) {
        if (slot < 1 || slot > entries.size()) return null;
        return entries.remove(slot - 1);
    }

    /** @return how many entries were removed */
    public int clear() {
        int n = entries.size();
        entries.clear();
        return n;
    }

    public List<MagazineEntry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
