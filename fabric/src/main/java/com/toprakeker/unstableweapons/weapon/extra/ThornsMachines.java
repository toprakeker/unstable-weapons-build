package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.ThornsSchedule;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Running thorns machines (not persisted: a restart stops them). Ticked by the mod every server tick. */
public final class ThornsMachines {

    private static final class Machine {
        final UUID attacker;
        final Set<UUID> targets;
        final ThornsSchedule schedule;
        final double min, max;
        final BlockPos at;
        int hits;
        float total;

        Machine(UUID attacker, Set<UUID> targets, ThornsSchedule schedule, double min, double max, BlockPos at) {
            this.attacker = attacker;
            this.targets = targets;
            this.schedule = schedule;
            this.min = min;
            this.max = max;
            this.at = at;
        }
    }

    private static final List<Machine> MACHINES = new ArrayList<>();

    private ThornsMachines() {
    }

    public static void start(MinecraftServer server, Entity attacker, List<UUID> targets, Settings s, BlockPos at) {
        MACHINES.add(new Machine(attacker == null ? null : attacker.getUuid(), new LinkedHashSet<>(targets),
                new ThornsSchedule(s.getInt("delay"), s.getInt("interval"), s.getInt("duration")),
                s.getDouble("damage.min"), s.getDouble("damage.max"), at));
    }

    /** A target died (death event): every machine lets go of it, even if it respawns before the next hit. */
    public static void onDeath(UUID id) {
        for (Machine m : MACHINES) m.targets.remove(id);
    }

    public static int running() {
        return MACHINES.size();
    }

    /** @return machines stopped */
    public static int stopAll() {
        int n = MACHINES.size();
        for (Machine m : MACHINES) finish(m, "stopped");
        MACHINES.clear();
        return n;
    }

    public static void tick(MinecraftServer server) {
        if (MACHINES.isEmpty()) return;
        for (Iterator<Machine> it = MACHINES.iterator(); it.hasNext(); ) {
            Machine m = it.next();
            boolean hit = m.schedule.tick();
            if (hit) {
                Entity attacker = WeaponSupport.entity(server, m.attacker);
                // iterate a copy: a killing hit fires the death event, which removes the target (onDeath)
                for (UUID id : new ArrayList<>(m.targets)) {
                    Entity e = WeaponSupport.entity(server, id);
                    if (!(e instanceof LivingEntity le) || !le.isAlive()) {
                        m.targets.remove(id); // dead, gone or offline: the machine lets go
                        continue;
                    }
                    ServerWorld w = (ServerWorld) le.getEntityWorld();
                    DamageSource src = attacker != null ? w.getDamageSources().thorns(attacker) : w.getDamageSources().magic();
                    float dmg = ThornsSchedule.damage(m.min, m.max, ThreadLocalRandom.current().nextDouble());
                    le.timeUntilRegen = 0;
                    net.minecraft.util.math.Vec3d before = le.getVelocity();
                    if (Entities.damage(le, w, src, dmg)) {
                        m.hits++;
                        m.total += dmg;
                    }
                    if (le.isAlive()) pull(le, attacker, before);
                    if (!le.isAlive()) m.targets.remove(id);
                }
            }
            if (m.targets.isEmpty() || m.schedule.expired()) {
                finish(m, m.targets.isEmpty() ? "targets dead" : "duration over");
                it.remove();
            }
        }
    }

    /** Orbital+: a small knockback TOWARDS the user instead of vanilla's push away from it. */
    private static void pull(LivingEntity le, Entity attacker, net.minecraft.util.math.Vec3d before) {
        double dx = attacker == null ? 0 : attacker.getX() - le.getX(), dz = attacker == null ? 0 : attacker.getZ() - le.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double px = h < 1e-3 ? 0 : dx / h * PULL, pz = h < 1e-3 ? 0 : dz / h * PULL;
        le.setVelocity(before.x + px, before.y + (h < 1e-3 ? 0 : 0.1), before.z + pz);
        le.velocityDirty = true; // send the new velocity (players)
    }

    /** Horizontal speed of the pull towards the user per thorns hit (blocks/tick). */
    public static final double PULL = 0.12;

    private static void finish(Machine m, String why) {
        WeaponSupport.done("thorns", "default", m.at.getX(), m.at.getY(), m.at.getZ(),
                m.hits + " hits, " + String.format(java.util.Locale.ROOT, "%.1f", m.total) + " HP, " + why);
    }
}
