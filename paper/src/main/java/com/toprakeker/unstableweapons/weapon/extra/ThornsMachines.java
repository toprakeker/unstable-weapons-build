package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.ThornsSchedule;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

/** Running thorns machines (Paper twin; not persisted). */
public final class ThornsMachines {

    private static final class Machine {
        final UUID attacker;
        final Set<UUID> targets;
        final ThornsSchedule schedule;
        final double min, max;
        final int x, y, z;
        int hits;
        double total;

        Machine(UUID attacker, Set<UUID> targets, ThornsSchedule schedule, double min, double max, int x, int y, int z) {
            this.attacker = attacker;
            this.targets = targets;
            this.schedule = schedule;
            this.min = min;
            this.max = max;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final List<Machine> MACHINES = new ArrayList<>();

    private ThornsMachines() {
    }

    public static void start(Entity attacker, List<UUID> targets, Settings s, int x, int y, int z) {
        MACHINES.add(new Machine(attacker == null ? null : attacker.getUniqueId(), new LinkedHashSet<>(targets),
                new ThornsSchedule(s.getInt("delay"), s.getInt("interval"), s.getInt("duration")),
                s.getDouble("damage.min"), s.getDouble("damage.max"), x, y, z));
    }

    /** A target died (death event): every machine lets go of it, even if it respawns before the next hit. */
    public static void onDeath(UUID id) {
        for (Machine m : MACHINES) m.targets.remove(id);
    }

    public static int stopAll() {
        int n = MACHINES.size();
        for (Machine m : MACHINES) finish(m, "stopped");
        MACHINES.clear();
        return n;
    }

    public static void tick() {
        if (MACHINES.isEmpty()) return;
        for (Iterator<Machine> it = MACHINES.iterator(); it.hasNext(); ) {
            Machine m = it.next();
            if (m.schedule.tick()) {
                Entity attacker = WeaponSupport.entity(m.attacker);
                // iterate a copy: a killing hit fires the death event, which removes the target (onDeath)
                for (UUID id : new ArrayList<>(m.targets)) {
                    Entity e = WeaponSupport.entity(id);
                    if (!(e instanceof LivingEntity le) || le.isDead() || !le.isValid()) {
                        m.targets.remove(id);
                        continue;
                    }
                    DamageSource src = attacker != null
                            ? DamageSource.builder(DamageType.THORNS).withCausingEntity(attacker).withDirectEntity(attacker).build()
                            : DamageSource.builder(DamageType.MAGIC).build();
                    float dmg = ThornsSchedule.damage(m.min, m.max, ThreadLocalRandom.current().nextDouble());
                    le.setNoDamageTicks(0);
                    double before = le.getHealth();
                    org.bukkit.util.Vector vel = le.getVelocity();
                    le.damage(dmg, src);
                    if (!le.isDead()) pull(le, attacker, vel);
                    if (le.getHealth() < before || le.isDead()) {
                        m.hits++;
                        m.total += dmg;
                    }
                    if (le.isDead()) m.targets.remove(id);
                }
            }
            if (m.targets.isEmpty() || m.schedule.expired()) {
                finish(m, m.targets.isEmpty() ? "targets dead" : "duration over");
                it.remove();
            }
        }
    }

    /** Orbital+: a small knockback TOWARDS the user instead of vanilla's push away from it. */
    private static void pull(LivingEntity le, Entity attacker, org.bukkit.util.Vector before) {
        double dx = attacker == null ? 0 : attacker.getLocation().getX() - le.getLocation().getX();
        double dz = attacker == null ? 0 : attacker.getLocation().getZ() - le.getLocation().getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double px = h < 1e-3 ? 0 : dx / h * PULL, pz = h < 1e-3 ? 0 : dz / h * PULL;
        le.setVelocity(new org.bukkit.util.Vector(before.getX() + px, before.getY() + (h < 1e-3 ? 0 : 0.1), before.getZ() + pz));
    }

    public static final double PULL = 0.12;

    private static void finish(Machine m, String why) {
        WeaponSupport.done("thorns", "default", m.x, m.y, m.z,
                m.hits + " hits, " + String.format(Locale.ROOT, "%.1f", m.total) + " HP, " + why);
    }
}
