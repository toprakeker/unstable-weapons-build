package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.UnstableWeapons; // UW: was WitherCannonMod.LOG
import com.toprakeker.unstableweapons.common.ArsenalIds; // UW: skull tag
import com.toprakeker.unstableweapons.common.wither.DefaultWither; // UW: cannon type
import com.toprakeker.unstableweapons.common.wither.DomePath; // UW: DomePath lives in common (same code)
import com.toprakeker.unstableweapons.common.wither.WitherType; // UW: cannon type

import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One rod use: {@code shots} salvos fired at the same target, overlapping in time.
 * Copied from Orbital Wither Cannon 1.0.8 (fabric/.../withercannon/Strike.java); every changed line is marked UW.
 */
final class Strike {

    private final ServerWorld world;
    private final Vec3d target;
    private final UUID ownerId;
    private final CannonConfig cfg;
    private final List<DomePath.Lane> lanes;
    private final int interval;
    private final double speed;
    private final List<Salvo> salvos = new ArrayList<>();
    private int fired;
    private int age;
    private int detonated;
    private int firstLandTick = -1;
    private int strays;
    private int extraBlasts;
    private double offSum, offMax;

    private final double height;
    private final int shots;
    private final WitherType type; // UW: default (= 1.0.8) or scatter

    Strike(ServerWorld world, Vec3d target, PlayerEntity owner, CannonConfig cfg, double radius, int shots,
           WitherType type) { // UW: + type
        this.world = world;
        this.target = target;
        this.ownerId = owner == null ? null : owner.getUuid();
        this.cfg = cfg;
        this.shots = shots;
        this.type = type; // UW
        this.height = cfg.heightFor(radius);
        this.lanes = DomePath.lanes(cfg.skullsFor(radius), CannonConfig.MAX_ANGLE_DEG);
        this.speed = cfg.speed();
        int rimTicks = (int) Math.ceil(DomePath.speedFor(height, CannonConfig.MAX_ANGLE_DEG, 1) / speed);
        this.interval = DomePath.salvoInterval(rimTicks, CannonConfig.LEAD_TICKS);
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
            UnstableWeapons.LOG.info("wither cannon strike done: {} salvos, {} skulls exploded ({} extra blasts), {} left their lane, impact off-lane avg {} max {} blocks, " // UW: logger (was WitherCannonMod.LOG)
                    + "first impact at tick {}, salvo interval {} ticks, total {} ticks",
                    fired, detonated, extraBlasts, strays,
                    String.format("%.2f", detonated == 0 ? 0 : offSum / detonated), String.format("%.2f", offMax), firstLandTick, interval, age);
        }
        return running;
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
        private final List<WitherSkullEntity> skulls = new ArrayList<>();
        private final List<Vec3d> dirs = new ArrayList<>();
        private final java.util.Set<WitherSkullEntity> strayed = new java.util.HashSet<>();
        private int t;
        private final int maxTicks = interval + CannonConfig.LEAD_TICKS + 200;

        Salvo() {
            Vec3d apex = target.add(0, height, 0);
            // UW: scatter draws new random azimuths every salvo; default uses the 1.0.8 lanes unchanged
            List<DomePath.Lane> lanes = type instanceof DefaultWither ? Strike.this.lanes
                    : type.lanes(Strike.this.lanes.size(), CannonConfig.MAX_ANGLE_DEG, java.util.concurrent.ThreadLocalRandom.current());
            PlayerEntity owner = ownerId == null ? null : world.getPlayerByUuid(ownerId);
            int n = lanes.size();
            int budget = Math.max(0, cfg.maxLiveSkulls - WitherCannonAccess.LIVE.size());
            // vanilla flight: v = (v + dir * push) * drag; this push keeps the start speed constant
            float drag = 0.73f; // blue skull drag
            double push = speed * (1 - drag) / drag;
            for (int i = 0; i < n; i++) {
                // over the server-wide cap, spawn an even subset of the lanes
                if (budget < n && (long) (i + 1) * budget / n == (long) i * budget / n) continue;
                DomePath.Lane lane = lanes.get(i);
                Vec3d dir = new Vec3d(lane.x(), lane.y(), lane.z()).normalize();
                WitherSkullEntity skull = new WitherSkullEntity(EntityType.WITHER_SKULL, world);
                skull.refreshPositionAndAngles(apex.x, apex.y, apex.z, 0f, 0f);
                skull.setCharged(true); // blue skulls: break obsidian like a Wither's
                skull.addCommandTag(ArsenalIds.WITHER_SKULL_TAG); // UW: own tag (was CannonItem.TAG "nexus_wither_cannon")
                if (owner != null) skull.setOwner(owner); // a real hit: 8 damage like a Wither's skull
                skull.setVelocity(dir.multiply(speed));
                Entities.accelerate(skull, dir, push);
                WitherCannonAccess.LIVE.add(skull.getUuid());
                WitherCannonAccess.CLIENT_STILL.add(skull.getId());
                world.spawnEntity(skull);
                skulls.add(skull);
                dirs.add(dir);
            }
            world.playSound(null, apex.x, apex.y, apex.z, SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 4.0f, 0.8f);
        }

        /** @return false once every skull of this salvo is gone (exploded) */
        boolean tick() {
            t++;
            boolean alive = false;
            for (int k = 0; k < skulls.size(); k++) {
                WitherSkullEntity s = skulls.get(k);
                if (!s.isRemoved() && !strayed.contains(s)) {
                    Vec3d v = s.getVelocity();
                    // off its bowl lane by more than ~5 degrees: something pushed it
                    if (v.lengthSquared() > 1.0e-6 && v.normalize().dotProduct(dirs.get(k)) < 0.996) {
                        strayed.add(s);
                        strays++;
                    }
                }
                if (s.isRemoved()) {
                    WitherCannonAccess.CLIENT_STILL.remove(s.getId());
                    if (WitherCannonAccess.LIVE.remove(s.getUuid())) {
                        // how far from its straight lane did it explode? (diagnostic)
                        Vec3d rel = s.getEntityPos().subtract(target.add(0, height, 0));
                        Vec3d d = dirs.get(k);
                        double off = rel.subtract(d.multiply(rel.dotProduct(d))).length();
                        offSum += off;
                        offMax = Math.max(offMax, off);
                        extraBlast(s.getEntityPos()); // this skull just exploded: add its own extra blast
                        detonated++;
                        if (firstLandTick < 0) firstLandTick = age;
                    }
                } else {
                    alive = true;
                    // exact position to every watcher each tick (clients get no velocity to guess with)
                    world.getChunkManager().sendToOtherNearbyPlayers(s,
                            Entities.exactPosition(s));
                }
            }
            if (alive && t > maxTicks) { // stuck in an unloaded chunk or flew off: clean up
                discardAll();
                return false;
            }
            return alive;
        }

        void discardAll() {
            for (WitherSkullEntity s : skulls) {
                WitherCannonAccess.LIVE.remove(s.getUuid());
                WitherCannonAccess.CLIENT_STILL.remove(s.getId());
                if (!s.isRemoved()) s.discard();
            }
        }
    }

    /** The extra explosion where one skull exploded (no source, so deaths read "X blew up"). */
    private void extraBlast(Vec3d at) {
        if (!type.extraBlast() || cfg.extraBlastPower <= 0) return; // UW: scatter has no extra blast
        extraBlasts++;
        world.createExplosion(null, at.x, at.y, at.z, cfg.extraBlastPower,
                net.minecraft.world.World.ExplosionSourceType.TNT);
    }
}
