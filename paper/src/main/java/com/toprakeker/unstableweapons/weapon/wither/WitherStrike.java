package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.wither.DomePath;
import com.toprakeker.unstableweapons.common.wither.WitherParams;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import com.toprakeker.unstableweapons.weapon.CombatListener;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkull;
import org.bukkit.util.Vector;

/** One wither cannon strike (Orbital Wither Cannon 1.0.8 Paper Strike) with a {@link WitherType}. */
public final class WitherStrike {

    private final World world;
    private final Vector target;
    private final Player owner;
    private final WitherParams cfg;
    private final WitherType type;
    private final Logger log;
    private final int count;
    private final double height;
    private final double speed;
    private final int shots;
    private int interval;
    private final List<Salvo> salvos = new ArrayList<>();
    private int fired;
    private int age;
    private int detonated;
    private int spawnedTotal;
    private int firstLandTick = -1;
    private int strays;
    private int extraBlasts;

    public WitherStrike(World world, Vector target, Player owner, WitherParams cfg, WitherType type, double radius,
                        int shots, Logger log) {
        this.world = world;
        this.target = target;
        this.owner = owner;
        this.cfg = cfg;
        this.type = type;
        this.log = log;
        this.shots = shots;
        this.height = cfg.heightFor(radius);
        this.count = cfg.skullsFor(radius);
        this.speed = cfg.speed();
        this.interval = cfg.intervalFor(radius);
    }

    /** Overrides the salvo interval (withercannon interval setting; 0 keeps the automatic one). */
    public WitherStrike interval(int ticks) {
        if (ticks > 0) this.interval = ticks;
        return this;
    }

    public int spawned() {
        return spawnedTotal;
    }

    public boolean tick() {
        if (fired < shots && age % interval == 0) {
            salvos.add(new Salvo());
            fired++;
        }
        salvos.removeIf(s -> !s.tick());
        age++;
        boolean running = fired < shots || !salvos.isEmpty();
        if (!running) {
            log.info(String.format("wither cannon strike done (%s): %d salvos, %d skulls spawned, %d exploded (%d extra blasts), "
                    + "%d left their lane, first impact at tick %d, salvo interval %d ticks, total %d ticks, push via %s",
                    type.id(), fired, spawnedTotal, detonated, extraBlasts, strays, firstLandTick, interval, age, SkullPush.mode));
        }
        return running;
    }

    /** The extra explosion where one skull exploded (default type only): no source, breaks blocks. */
    private void extraBlast(Location at) {
        if (!type.extraBlast() || cfg.extraBlastPower() <= 0) return;
        double r = cfg.extraBlastPower() * 2.0 + 2.0;
        for (Entity en : world.getNearbyEntities(at, r, r, r)) {
            if (en instanceof LivingEntity le) CombatListener.skipCooldown(le);
        }
        extraBlasts++;
        world.createExplosion(at, cfg.extraBlastPower(), false, true);
        CombatListener.restoreLanes(at, r);
    }

    public void cancel() {
        for (Salvo s : salvos) s.discardAll();
        salvos.clear();
        fired = shots;
    }

    private final class Salvo {
        private final List<WitherSkull> skulls = new ArrayList<>();
        private final List<Vector> dirs = new ArrayList<>();
        private final Set<WitherSkull> strayed = new HashSet<>();
        private int t;
        private final int maxTicks = interval + WitherParams.LEAD_TICKS + 200;

        Salvo() {
            Location apex = target.clone().add(new Vector(0, height, 0)).toLocation(world);
            List<DomePath.Lane> lanes = type.lanes(count, WitherParams.MAX_ANGLE_DEG, ThreadLocalRandom.current());
            int n = lanes.size();
            int budget = Math.max(0, cfg.maxLiveSkulls() - WitherCannonAccess.LIVE.size());
            double drag = 0.73; // blue skull drag
            double push = speed * (1 - drag) / drag; // v = (v + push) * drag keeps the speed constant
            for (int i = 0; i < n; i++) {
                if (budget < n && (long) (i + 1) * budget / n == (long) i * budget / n) continue;
                DomePath.Lane lane = lanes.get(i);
                Vector dir = new Vector(lane.x(), lane.y(), lane.z()).normalize();
                WitherSkull skull = world.spawn(apex, WitherSkull.class, s -> {
                    s.setCharged(true);
                    SkullPush.apply(s, dir, push); // may reset the motion, so set the velocity after it
                    s.setVelocity(dir.clone().multiply(speed));
                    s.setIsIncendiary(false);
                    s.setYield(0f);
                    s.addScoreboardTag(ArsenalIds.WITHER_SKULL_TAG);
                    s.setPersistent(false);
                    if (owner != null && owner.isValid()) s.setShooter(owner);
                });
                WitherCannonAccess.LIVE.add(skull.getUniqueId());
                WitherCannonAccess.LANE.put(skull.getUniqueId(), dir.clone().multiply(speed));
                skulls.add(skull);
                dirs.add(dir);
            }
            spawnedTotal += skulls.size();
            world.playSound(apex, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 4.0f, 0.8f);
        }

        boolean tick() {
            t++;
            boolean alive = false;
            for (int k = 0; k < skulls.size(); k++) {
                WitherSkull s = skulls.get(k);
                if (s.isValid()) {
                    Vector v = s.getVelocity();
                    if (v.lengthSquared() > 1.0e-6 && v.clone().normalize().dot(dirs.get(k)) < 0.996) {
                        if (strayed.add(s)) strays++;
                        s.setVelocity(dirs.get(k).clone().multiply(speed));
                    }
                }
                if (!s.isValid()) {
                    WitherCannonAccess.LANE.remove(s.getUniqueId());
                    if (WitherCannonAccess.LIVE.remove(s.getUniqueId())) {
                        extraBlast(s.getLocation());
                        detonated++;
                        if (firstLandTick < 0) firstLandTick = age;
                    }
                } else {
                    alive = true;
                    s.setVelocity(s.getVelocity()); // resync clients every tick (cosmetic)
                }
            }
            if (alive && t > maxTicks) {
                discardAll();
                return false;
            }
            return alive;
        }

        void discardAll() {
            for (WitherSkull s : skulls) {
                WitherCannonAccess.LIVE.remove(s.getUniqueId());
                WitherCannonAccess.LANE.remove(s.getUniqueId());
                if (s.isValid()) s.remove();
            }
        }
    }
}
