package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.wither.DomePath;
import com.toprakeker.unstableweapons.common.wither.WitherParams;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * One wither cannon strike (Orbital Wither Cannon 1.0.8 Strike): {@code shots} salvos at the same target,
 * overlapping in time. Each salvo leaves one apex above the target; directions come from the {@link WitherType}
 * (default: even and deterministic; scatter: random azimuths, no extra blast).
 */
public final class WitherStrike {

    private final ServerWorld world;
    private final Vec3d target;
    private final UUID ownerId;
    private final WitherParams cfg;
    private final WitherType type;
    private final int count;
    private int interval;
    private final double speed;
    private final double height;
    private final int shots;
    private final List<Salvo> salvos = new ArrayList<>();
    private int fired;
    private int age;
    private int detonated;
    private int spawnedTotal;
    private int firstLandTick = -1;
    private int strays;
    private int extraBlasts;
    private double offSum, offMax;

    public WitherStrike(ServerWorld world, Vec3d target, PlayerEntity owner, WitherParams cfg, WitherType type,
                        double radius, int shots) {
        this.world = world;
        this.target = target;
        this.ownerId = owner == null ? null : owner.getUuid();
        this.cfg = cfg;
        this.type = type;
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

    /** Skulls spawned so far (all salvos). */
    public int spawned() {
        return spawnedTotal;
    }

    /** @return false once every salvo has landed */
    public boolean tick() {
        if (fired < shots && age % interval == 0) {
            salvos.add(new Salvo());
            fired++;
        }
        salvos.removeIf(s -> !s.tick());
        age++;
        boolean running = fired < shots || !salvos.isEmpty();
        if (!running) {
            UnstableWeapons.LOG.info("wither cannon strike done ({}): {} salvos, {} skulls spawned, {} exploded ({} extra blasts), "
                    + "{} left their lane, impact off-lane avg {} max {} blocks, first impact at tick {}, salvo interval {} ticks, "
                    + "total {} ticks", type.id(), fired, spawnedTotal, detonated, extraBlasts, strays,
                    String.format("%.2f", detonated == 0 ? 0 : offSum / detonated), String.format("%.2f", offMax),
                    firstLandTick, interval, age);
        }
        return running;
    }

    public void cancel() {
        for (Salvo s : salvos) s.discardAll();
        salvos.clear();
        fired = shots;
    }

    /**
     * One salvo. Only the spawn is artificial: every skull starts at the apex, aimed along its lane, with the speed
     * and push that keep it flying straight at constant speed. Then it is a normal wither skull.
     */
    private final class Salvo {
        private final List<WitherSkullEntity> skulls = new ArrayList<>();
        private final List<Vec3d> dirs = new ArrayList<>();
        private final Set<WitherSkullEntity> strayed = new HashSet<>();
        private int t;
        private final int maxTicks = interval + WitherParams.LEAD_TICKS + 200;

        Salvo() {
            Vec3d apex = target.add(0, height, 0);
            PlayerEntity owner = ownerId == null ? null : world.getPlayerByUuid(ownerId);
            List<DomePath.Lane> lanes = type.lanes(count, WitherParams.MAX_ANGLE_DEG, ThreadLocalRandom.current());
            int n = lanes.size();
            int budget = Math.max(0, cfg.maxLiveSkulls() - WitherCannonAccess.LIVE.size());
            float drag = 0.73f; // blue skull drag
            double push = speed * (1 - drag) / drag; // v = (v + dir * push) * drag keeps the speed constant
            for (int i = 0; i < n; i++) {
                // over the server-wide cap, spawn an even subset of the lanes
                if (budget < n && (long) (i + 1) * budget / n == (long) i * budget / n) continue;
                DomePath.Lane lane = lanes.get(i);
                Vec3d dir = new Vec3d(lane.x(), lane.y(), lane.z()).normalize();
                WitherSkullEntity skull = new WitherSkullEntity(EntityType.WITHER_SKULL, world);
                skull.refreshPositionAndAngles(apex.x, apex.y, apex.z, 0f, 0f);
                skull.setCharged(true); // blue skulls: break obsidian like a Wither's
                skull.addCommandTag(ArsenalIds.WITHER_SKULL_TAG);
                if (owner != null) skull.setOwner(owner); // a real hit: 8 damage like a Wither's skull
                skull.setVelocity(dir.multiply(speed));
                skull.accelerationPower = push;
                WitherCannonAccess.LIVE.add(skull.getUuid());
                WitherCannonAccess.CLIENT_STILL.add(skull.getId());
                world.spawnEntity(skull);
                skulls.add(skull);
                dirs.add(dir);
            }
            spawnedTotal += skulls.size();
            world.playSound(null, apex.x, apex.y, apex.z, SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 4.0f, 0.8f);
        }

        boolean tick() {
            t++;
            boolean alive = false;
            for (int k = 0; k < skulls.size(); k++) {
                WitherSkullEntity s = skulls.get(k);
                if (!s.isRemoved() && !strayed.contains(s)) {
                    Vec3d v = s.getVelocity();
                    if (v.lengthSquared() > 1.0e-6 && v.normalize().dotProduct(dirs.get(k)) < 0.996) {
                        strayed.add(s);
                        strays++;
                    }
                }
                if (s.isRemoved()) {
                    WitherCannonAccess.CLIENT_STILL.remove(s.getId());
                    if (WitherCannonAccess.LIVE.remove(s.getUuid())) {
                        Vec3d rel = s.getEntityPos().subtract(target.add(0, height, 0));
                        Vec3d d = dirs.get(k);
                        double off = rel.subtract(d.multiply(rel.dotProduct(d))).length();
                        offSum += off;
                        offMax = Math.max(offMax, off);
                        extraBlast(s.getEntityPos());
                        detonated++;
                        if (firstLandTick < 0) firstLandTick = age;
                    }
                } else {
                    alive = true;
                    world.getChunkManager().sendToOtherNearbyPlayers(s, EntityPositionSyncS2CPacket.create(s));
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

    /** The extra explosion where one skull exploded (no source: deaths read "X blew up"). Default type only. */
    private void extraBlast(Vec3d at) {
        if (!type.extraBlast() || cfg.extraBlastPower() <= 0) return;
        extraBlasts++;
        world.createExplosion(null, at.x, at.y, at.z, cfg.extraBlastPower(), World.ExplosionSourceType.TNT);
    }
}
