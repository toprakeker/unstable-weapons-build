package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Server-wide spawn queue for stab columns with a TNT-per-tick budget, so a 261-column spiral at depth 276 is spread
 * over ticks instead of stalling the server (Orbital+ froze / hit the watchdog there).
 *
 * <p>Columns run in the order they were added once their due tick is reached. A column is walked (its levels are
 * fixed) when it starts; its levels are then spawned top-down, as many whole levels per tick as the budget allows
 * (the first level of a tick always goes, so every tick makes progress). A column that did not finish keeps the
 * queue: the next column starts only after it. {@code atomic} columns (the single-column default stab, where the
 * whole column must go off in one tick) are never split: they wait for a tick with room, or take a fresh tick alone.
 * Pure Java; the platforms implement {@link Column}.
 */
public final class StabQueue {

    /** One column in a world. */
    public interface Column {
        /** The block y levels (top-down) that get TNT; walked when the column starts unless taken earlier. */
        int[] levels();

        /** Spawns the TNT of one level. @return TNT spawned (0 when the level is gone already) */
        int spawn(int y);

        int perBlock();
    }

    private static final class Entry {
        final long due;
        final Column col;
        final int cap;
        final boolean atomic;
        int[] levels;
        int next;

        Entry(long due, Column col, int cap, boolean atomic) {
            this.due = due;
            this.col = col;
            this.cap = cap;
            this.atomic = atomic;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    /** @param cap TNT per tick for the whole server while this column waits (0 = unlimited) */
    public void add(long dueTick, Column col, int cap, boolean atomic) {
        entries.add(new Entry(dueTick, col, cap, atomic));
    }

    /** True while columns wait or run. */
    public boolean busy() {
        return !entries.isEmpty();
    }

    public int pending() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }

    /** Runs the columns due at {@code now} within the budget. @return TNT spawned */
    public int tick(long now) {
        return tick(now, 0);
    }

    /**
     * @param adaptive budget from {@link StabBudget} (0 = none); the smaller of it and the column's cap applies
     * @return TNT spawned
     */
    public int tick(long now, int adaptive) {
        if (entries.isEmpty()) return 0;
        int spawned = 0;
        long budget = -1;
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (e.due > now) continue;
            if (budget < 0) {
                budget = e.cap <= 0 ? Long.MAX_VALUE : e.cap;
                if (adaptive > 0) budget = Math.min(budget, adaptive);
            }
            int per = Math.max(1, e.col.perBlock());
            if (e.levels == null) {
                if (e.atomic && spawned > 0 && spawned >= budget) break;
                e.levels = e.col.levels();
            }
            if (e.atomic) {
                long need = (long) (e.levels.length - e.next) * per;
                if (spawned > 0 && spawned + need > budget) break;
                while (e.next < e.levels.length) spawned += e.col.spawn(e.levels[e.next++]);
            } else {
                while (e.next < e.levels.length) {
                    if (spawned > 0 && spawned + per > budget) break;
                    spawned += e.col.spawn(e.levels[e.next++]);
                }
            }
            if (e.next >= e.levels.length) {
                it.remove();
            } else {
                break; // out of budget: later columns wait for this one
            }
            if (spawned >= budget) break;
        }
        return spawned;
    }
}
