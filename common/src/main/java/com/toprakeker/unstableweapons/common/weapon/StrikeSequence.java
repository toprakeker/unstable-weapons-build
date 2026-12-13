package com.toprakeker.unstableweapons.common.weapon;

import java.util.ArrayList;
import java.util.List;

/**
 * A running "fire sequence": a snapshot of magazine entries fired one by one, the first at once, then one every
 * {@code interval} ticks. {@link #tick()} is called once per server tick and returns what to fire now.
 * {@link #kill()} aborts it (magazine sequence kill).
 */
public final class StrikeSequence {

    private final String owner;
    private final List<MagazineEntry> entries;
    private final int interval;
    private int next;
    private int wait;
    private boolean killed;

    public StrikeSequence(String owner, List<MagazineEntry> entries, int interval) {
        this.owner = owner;
        this.entries = List.copyOf(entries);
        this.interval = Math.max(1, interval);
    }

    public String owner() {
        return owner;
    }

    /** Entries to fire in this tick (at most one). */
    public List<MagazineEntry> tick() {
        List<MagazineEntry> out = new ArrayList<>(1);
        if (killed || next >= entries.size()) return out;
        if (wait > 0) {
            wait--;
            return out;
        }
        out.add(entries.get(next++));
        wait = interval - 1;
        return out;
    }

    public boolean finished() {
        return killed || next >= entries.size();
    }

    public void kill() {
        killed = true;
    }

    public boolean killed() {
        return killed;
    }

    public int fired() {
        return next;
    }

    public int total() {
        return entries.size();
    }
}
