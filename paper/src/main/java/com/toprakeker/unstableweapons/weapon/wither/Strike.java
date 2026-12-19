package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.common.ArsenalIds; // UW: skull tag
import com.toprakeker.unstableweapons.common.wither.DefaultWither; // UW: cannon type
import com.toprakeker.unstableweapons.common.wither.DomePath; // UW: DomePath lives in common (same code)
import com.toprakeker.unstableweapons.common.wither.WitherType; // UW: cannon type
import com.toprakeker.unstableweapons.weapon.CombatListener; // UW: was WitherCannonPlugin (skipCooldown, restoreLanes)

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkull;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * One rod use: {@code shots} salvos fired at the same target, overlapping in time.
 * Copied from Orbital Wither Cannon 1.0.8 (paper/.../withercannon/Strike.java); every changed line is marked UW.
 */
final class Strike {

    private final World world;
    private final Vector target;
    private final Player owner;
    private final CannonSettings cfg;
    private final Logger log;
    private final List<DomePath.Lane> lanes;
    private final double height;
    private final double speed;
    private final int shots;
    private final int interval;
    private final List<Salvo> salvos = new ArrayList<>();
    private int fired;
    private int age;
    private int detonated;
    private int firstLandTick = -1;
    private int strays;
    private int extraBlasts;
    private final WitherType type; // UW: default (= 1.0.8) or scatter

    Strike(World world, Vector target, Player owner, CannonSettings cfg, double radius, int shots, Logger log,
           WitherType type) { // UW: + type
        this.world = world;
        this.target = target;
        this.owner = owner;
        this.cfg = cfg;
        this.log = log;
        this.shots = shots;
        this.type = type; // UW
        this.height = cfg.heightFor(radius);
        this.lanes = DomePath.lanes(cfg.skullsFor(radius), CannonSettings.MAX_ANGLE_DEG);
        this.speed = cfg.speed();
        int rimTicks = (int) Math.ceil(DomePath.speedFor(height, CannonSettings.MAX_ANGLE_DEG, 1) / speed);
        this.interval = DomePath.salvoInterval(rimTicks, CannonSettings.LEAD_TICKS);
    }

    /** @return false once every salvo has landed */
    boolean tick() {
        if (fired < shots && age % interval == 0) {
            salvos.add(new Salvo());
            fired++;
        }
        salvos.removeIf(s -> !s.tick());
        age++;
        boolean running = fired < shots || !salvos.isEmpty();
        if (!running) {
            log.info(String.format("wither cannon strike done: %d salvos, %d skulls exploded (%d extra blasts), %d left their lane, "
                    + "first impact at tick %d, salvo interval %d ticks, total %d ticks, push via %s",
                    fired, detonated, extraBlasts, strays, firstLandTick, interval, age, SkullPush.mode));
        }
        return running;
    }

    /** The extra explosion where one skull exploded: no source (deaths read "X blew up"), breaks blocks. */
    private void extraBlast(Location at) {
        if (!type.extraBlast() || cfg.extraBlastPower <= 0) return; // UW: scatter has no extra blast
        double r = cfg.extraBlastPower * 2.0 + 2.0;
        for (Entity en : world.getNearbyEntities(at, r, r, r)) {
            if (en instanceof LivingEntity le) CombatListener.skipCooldown(le); // UW: same method, moved // every blast counts
        }
        extraBlasts++;
        CannonLimits.extraBlast = true;
        try {
            world.createExplosion(at, cfg.extraBlastPower, false, true);
        } finally {
            CannonLimits.extraBlast = false;
        }
        CombatListener.restoreLanes(at, r); // UW: same method, moved
    }

    void cancel() {
        for (Salvo s : salvos) s.discardAll();
        salvos.clear();
        fired = shots;
    }

    /**
     * One salvo. The only artificial part is the spawn: every skull starts at the apex, aimed along its
     * bowl lane, with the speed and push that keep it flying straight at a constant speed. From then on
     * it is a normal wither skull: vanilla moves it, and when it hits a block or an entity it explodes
     * and damages exactly like a skull fired by a Wither.
     */
    private final class Salvo {
        private final List<WitherSkull> skulls = new ArrayList<>();
        private final List<Vector> dirs = new ArrayList<>();
        private final java.util.Set<WitherSkull> strayed = new java.util.HashSet<>();
        private int t;
        private final int maxTicks = interval + CannonSettings.LEAD_TICKS + 200;

        Salvo() {
            Location apex = target.clone().add(new Vector(0, height, 0)).toLocation(world);
            // UW: scatter draws new random azimuths every salvo; default uses the 1.0.8 lanes unchanged
            List<DomePath.Lane> lanes = type instanceof DefaultWither ? Strike.this.lanes
                    : type.lanes(Strike.this.lanes.size(), CannonSettings.MAX_ANGLE_DEG, java.util.concurrent.ThreadLocalRandom.current());
            int n = lanes.size();
            int budget = Math.max(0, cfg.maxLiveSkulls - CannonLimits.LIVE.size());
            // vanilla flight: v = (v + push) * drag; this push keeps the start speed constant
            double drag = 0.73; // blue skull drag
            double push = speed * (1 - drag) / drag;
            for (int i = 0; i < n; i++) {
                // over the server-wide cap, spawn an even subset of the lanes
                if (budget < n && (long) (i + 1) * budget / n == (long) i * budget / n) continue;
                DomePath.Lane lane = lanes.get(i);
                Vector dir = new Vector(lane.x(), lane.y(), lane.z()).normalize();
                WitherSkull skull = Compat.spawn(world, apex, WitherSkull.class, s -> {
                    s.setCharged(true); // blue skulls break obsidian like a Wither's
                    SkullPush.apply(s, dir, push); // may reset the motion, so set the velocity after it
                    Compat.setMotion(s, dir.clone().multiply(speed)); // UW: Paper 1.20.2 fireball velocity (was s.setVelocity)
                    s.setIsIncendiary(false);
                    s.setYield(0f);
                    s.addScoreboardTag(ArsenalIds.WITHER_SKULL_TAG); // UW: own tag (was CannonItem.TAG "nexus_wither_cannon")
                    s.setPersistent(false);
                    if (owner != null) s.setShooter(owner);
                });
                CannonLimits.LIVE.add(skull.getUniqueId());
                CannonLimits.LANE.put(skull.getUniqueId(), dir.clone().multiply(speed));
                skulls.add(skull);
                dirs.add(dir);
            }
            world.playSound(apex, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 4.0f, 0.8f);
        }

        /** @return false once every skull of this salvo is gone (exploded) */
        boolean tick() {
            t++;
            boolean alive = false;
            for (int k = 0; k < skulls.size(); k++) {
                WitherSkull s = skulls.get(k);
                if (s.isValid()) {
                    Vector v = s.getVelocity();
                    // off its bowl lane by more than ~5 degrees: an explosion pushed it. Count it and put it back
                    if (v.lengthSquared() > 1.0e-6 && v.clone().normalize().dot(dirs.get(k)) < 0.996) {
                        if (strayed.add(s)) strays++;
                        Compat.setMotion(s, dirs.get(k).clone().multiply(speed)); // UW: was s.setVelocity
                    }
                }
                if (!s.isValid()) {
                    CannonLimits.LANE.remove(s.getUniqueId());
                    if (CannonLimits.LIVE.remove(s.getUniqueId())) {
                        extraBlast(s.getLocation());
                        detonated++;
                        if (firstLandTick < 0) firstLandTick = age;
                    }
                } else {
                    alive = true;
                    // Cosmetic: Paper API has no position packets, so resync the velocity every tick (motion
                    // unchanged); vanilla only does it every 10 ticks and clients guess in between.
                    Compat.setMotion(s, s.getVelocity()); // UW: was s.setVelocity
                }
            }
            if (alive && t > maxTicks) { // stuck in an unloaded chunk or flew off: clean up
                discardAll();
                return false;
            }
            return alive;
        }

        void discardAll() {
            for (WitherSkull s : skulls) {
                CannonLimits.LIVE.remove(s.getUniqueId());
                CannonLimits.LANE.remove(s.getUniqueId());
                if (s.isValid()) s.remove();
            }
        }
    }
}
