package com.toprakeker.unstableweapons.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.MinecraftServer;

/** Runs tasks at the end of a given server tick (from Tovek Orbital Strike). Not persisted. */
public final class Scheduler {

    private record Task(long dueTick, Runnable action) {
    }

    private final List<Task> tasks = new ArrayList<>();

    public void after(MinecraftServer server, int ticks, Runnable action) {
        tasks.add(new Task(server.getTicks() + Math.max(0, ticks), action));
    }

    public void tick(MinecraftServer server) {
        if (tasks.isEmpty()) return;
        long now = server.getTicks();
        List<Runnable> due = new ArrayList<>();
        for (Iterator<Task> it = tasks.iterator(); it.hasNext(); ) {
            Task t = it.next();
            if (t.dueTick <= now) {
                due.add(t.action);
                it.remove();
            }
        }
        due.forEach(Runnable::run);
    }

    public void clear() {
        tasks.clear();
    }
}
