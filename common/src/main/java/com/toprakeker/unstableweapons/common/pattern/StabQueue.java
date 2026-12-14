package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Server-wide spawn queue for stab columns, so a 261-column spiral down to bedrock is spread over ticks instead of
 * stalling the server (Orbital+ froze / hit the watchdog there).
 *
 * <p>Columns run in the order they were added once their due tick is reached; a column that has not run (or not
 * finished) keeps the queue, later columns wait for it.
 *
 * <p>{@code atomic} columns (every stab column: the default stab and each column of a shaped stab) go off whole in
 * one tick, exactly like the default stab, so each column of a shape digs the same shaft a default stab digs there.
 * They are never split. All due columns start together (a shaped stab starts {@code stab.columnsPerTick} columns
 * every {@code stab.columnInterval} ticks) as long as they fit the column's {@code cap} (the
 * {@code stab.maxTntPerTick} safety cap; the first column of a tick always goes). Pacing: while the server still
 * pays back the excess of ticks slower than {@code stab.targetMspt} ({@code atomicReady} false, see
 * {@link StabBudget#atomicReady()}), due columns wait, at most {@value #MAX_ATOMIC_WAIT} ticks each, so a strike
 * always progresses on a busy server. Every tick a due column waits (for the time debt or the cap), the whole
 * schedule slips by one tick: the columns behind it keep their spacing instead of piling up and going off together
 * once the server has caught up.
 *
 * <p>Non-atomic columns are spawned top-down level by level, as many whole levels per tick as the TNT budget allows
 * (the first level of a tick always goes). Pure Java; the platforms implement {@link Column}.
 */
public final class StabQueue {

    /** Longest wait (ticks, once due) of an atomic column for the server to catch up. */
    public static final int MAX_ATOMIC_WAIT = 60;

    /** One column in a world. */
    public interface Column {
        /** The block y levels (top-down) that get TNT; walked when the column starts unless taken earlier. */
        int[] levels();

        /** Spawns the TNT of one level. @return TNT spawned (0 when its chunk is not loaded) */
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
        int waited;

        Entry(long due, Column col, int cap, boolean atomic) {
            this.due = due;
            this.col = col;
            this.cap = cap;
            this.atomic = atomic;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    /** Ticks the schedule has slipped (due columns that had to wait); entries store their due tick minus this. */
    private long slip;
    private long columnsDone;
    private long tntSpawned;

    /** @param cap TNT per tick for the whole server while this column waits (0 = unlimited) */
    public void add(long dueTick, Column col, int cap, boolean atomic) {
        if (entries.isEmpty()) slip = 0;
        entries.add(new Entry(dueTick - slip, col, cap, atomic));
    }

    /** Ticks the schedule has slipped so far (a due column waited for the time debt or the cap). */
    public long slip() {
        return slip;
    }

    /** True while columns wait or run. */
    public boolean busy() {
        return !entries.isEmpty();
    }

    public int pending() {
        return entries.size();
    }

    /** Columns finished since the last {@link #resetStats()}. */
    public long columnsDone() {
        return columnsDone;
    }

    /** TNT spawned since the last {@link #resetStats()}. */
    public long tntSpawned() {
        return tntSpawned;
    }

    public void resetStats() {
        columnsDone = 0;
        tntSpawned = 0;
    }

    public void clear() {
        entries.clear();
        slip = 0;
    }

    /** Runs the columns due at {@code now} within the budget, no time pacing. @return TNT spawned */
    public int tick(long now) {
        return tick(now, 0, true);
    }

    /** {@link #tick(long, int, boolean)} without time pacing. */
    public int tick(long now, int adaptive) {
        return tick(now, adaptive, true);
    }

    /**
     * @param adaptive    TNT budget from {@link StabBudget} (0 = none); the smaller of it and the column's cap applies
     * @param atomicReady false while the server still pays back the tick time of earlier blasts: atomic columns wait
     *                    (at most {@value #MAX_ATOMIC_WAIT} ticks once due)
     * @return TNT spawned
     */
    public int tick(long now, int adaptive, boolean atomicReady) {
        if (entries.isEmpty()) return 0;
        int spawned = 0;
        long budget = -1;
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (e.due + slip > now) continue;
            if (budget < 0) {
                budget = e.cap <= 0 ? Long.MAX_VALUE : e.cap;
                if (adaptive > 0) budget = Math.min(budget, adaptive);
            }
            int per = Math.max(1, e.col.perBlock());
            if (e.atomic) {
                if (!atomicReady && e.waited < MAX_ATOMIC_WAIT) {
                    e.waited++;
                    slip++; // the columns behind it keep their spacing
                    break;
                }
                if (e.levels == null) e.levels = e.col.levels();
                long need = (long) (e.levels.length - e.next) * per;
                long hardCap = e.cap <= 0 ? Long.MAX_VALUE : e.cap; // whole columns: only the safety cap, no TNT budget
                if (spawned > 0 && spawned + need > hardCap) { // a further column only when it fits this tick
                    slip++;
                    break;
                }
                int n = 0;
                while (e.next < e.levels.length) n += e.col.spawn(e.levels[e.next++]);
                spawned += n;
                tntSpawned += n;
            } else {
                if (e.levels == null) e.levels = e.col.levels();
                while (e.next < e.levels.length) {
                    if (spawned > 0 && spawned + per > budget) break;
                    int n = e.col.spawn(e.levels[e.next++]);
                    spawned += n;
                    tntSpawned += n;
                }
            }
            if (e.next >= e.levels.length) {
                it.remove();
                columnsDone++;
            } else {
                break; // out of budget: later columns wait for this one
            }
            if (!e.atomic && spawned >= budget) break; // whole columns are bounded by the safety cap above
        }
        return spawned;
    }
}
