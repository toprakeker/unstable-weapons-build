package com.toprakeker.unstableweapons.weapon.airdefense;

import com.toprakeker.unstableweapons.common.TotemLockout;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseField;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseMath;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings;
import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.compat.Particles;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.scoreboard.AbstractTeam;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Fabric side of a fountain. TNT entities fly without block collision (no-clip: in the open sky this changes
 * nothing, and it skips the collision work of thousands of entities); the blast is our own, cheaper than a vanilla
 * explosion: no block rays at all (blocks never break), only living entities near the blast that the hurt rule
 * picks get vanilla explosion damage (exposure, distance, times damageScale) and knockback. Damage has no attacker,
 * like nuke TNT. The shooter (protectShooter) and its team (protectTeam) are skipped; inside an entity's pop
 * interval it gets knockback only.
 */
final class FabricAirDefenseHost implements AirDefenseField.Host {

    private final ServerWorld world;
    private final AirDefenseSettings.Params p;
    private final BlockPos target;
    private final Random rng = new Random();
    private final Entity shooter;
    private final UUID shooterId;
    private DamageSource source;

    FabricAirDefenseHost(ServerWorld world, AirDefenseSettings.Params p, BlockPos target, Entity shooter) {
        this.world = world;
        this.p = p;
        this.target = target;
        this.shooter = shooter;
        this.shooterId = shooter == null ? null : shooter.getUuid();
    }

    @Override
    public Object spawnTnt(double x, double y, double z, double vx, double vy, double vz, int fuse) {
        TntEntity tnt = new TntEntity(world, x, y, z, null);
        tnt.setFuse(fuse);
        tnt.setVelocity(vx, vy, vz);
        tnt.noClip = true;
        tnt.addCommandTag(AirDefenseSettings.TNT_TAG);
        AirDefenses.LIVE.add(tnt);
        if (!world.spawnEntity(tnt)) {
            AirDefenses.LIVE.remove(tnt);
            return null;
        }
        return tnt;
    }

    @Override
    public boolean gone(Object tnt) {
        boolean gone = ((TntEntity) tnt).isRemoved();
        if (gone) AirDefenses.LIVE.remove(tnt);
        return gone;
    }

    @Override
    public void discard(Object tnt) {
        AirDefenses.LIVE.remove(tnt);
        ((TntEntity) tnt).discard();
    }

    @Override
    public void spark(double x, double y, double z, double vx, double vy, double vz) {
        Particles.spawn(world, ParticleTypes.FIREWORK, x, y, z, 0, vx, vy, vz, 1.0);
    }

    @Override
    public void launchFx(double x, double y, double z, boolean smoke, boolean sound) {
        if (smoke) {
            Particles.spawn(world, ParticleTypes.LARGE_SMOKE, x, y, z, 3, 0.3, 0.3, 0.3, 0.02);
            Particles.spawn(world, ParticleTypes.FLAME, x, y, z, 4, 0.2, 0.2, 0.2, 0.05);
        }
        if (sound) world.playSound(null, x, y, z, SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.BLOCKS, 2.0f, 0.8f + rng.nextFloat() * 0.4f);
    }

    @Override
    public void blast(AirDefenseField field, double x, double y, double z, boolean sound) {
        Particles.spawn(world, p.largeParticle() ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, x, y, z, 1, 0, 0, 0, 0);
        if (p.smoke() > 0) Particles.spawn(world, ParticleTypes.LARGE_SMOKE, x, y, z, p.smoke(), 0.6, 0.6, 0.6, 0.01);
        if (sound) world.playSound(null, x, y, z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.BLOCKS, 4.0f,
                (1.0f + (rng.nextFloat() - rng.nextFloat()) * 0.2f) * 0.7f);
        if (p.hurt().equals("none") || p.power() <= 0) return;
        double r = AirDefenseMath.reach(p.power());
        Box box = new Box(x - r - 1, y - r - 1, z - r - 1, x + r + 1, y + r + 1, z + r + 1);
        List<LivingEntity> near = world.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator());
        if (near.isEmpty()) return;
        Vec3d at = new Vec3d(x, y, z);
        AbstractTeam team = p.protectTeam() && shooter != null ? shooter.getScoreboardTeam() : null;
        for (LivingEntity le : near) {
            if (!AirDefenseMath.hurts(p.hurt(), le.isGliding(), le.isOnGround(), le.isTouchingWater())) continue;
            boolean isShooter = shooterId != null && shooterId.equals(le.getUuid());
            AbstractTeam t = team == null ? null : le.getScoreboardTeam();
            boolean sameTeam = team != null && t != null && team.getName().equals(t.getName());
            if (AirDefenseMath.shielded(p.protectShooter(), p.protectTeam(), isShooter, sameTeam)) continue;
            double dist = Math.sqrt(le.squaredDistanceTo(x, y, z));
            if (dist > r) continue;
            Box b = le.getBoundingBox();
            double exposure = AirDefenseMath.exposure(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, x, y, z,
                    (ax, ay, az, tx, ty, tz) -> world.raycast(new RaycastContext(new Vec3d(ax, ay, az), at,
                            RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, le)).getType() == HitResult.Type.MISS);
            float damage = AirDefenseMath.scaledDamage(p.power(), dist, exposure, p.damageScale());
            if (damage > 0 && !field.spares(le.getUuid().toString())) {
                if (p.ignoreCooldown() && !TotemLockout.locked(le.getUuid())) le.timeUntilRegen = 0;
                if (source == null) source = world.getDamageSources().explosion(null, null);
                if (Entities.damage(le, world, source, damage)) field.hit(le.getName().getString());
            }
            double kb = AirDefenseMath.knockback(p.power(), dist, exposure, p.knockback());
            if (kb > 0) {
                double dx = le.getX() - x, dy = le.getEyeY() - y, dz = le.getZ() - z;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len > 1e-6) {
                    le.setVelocity(le.getVelocity().add(dx / len * kb, dy / len * kb, dz / len * kb));
                    le.velocityDirty = true; // send the new velocity (players)
                }
            }
        }
    }

    @Override
    public void done(AirDefenseField field, String summary) {
        AirDefenses.finished(summary);
        WeaponSupport.done(AirDefenseSettings.WEAPON, "default", target.getX(), target.getY(), target.getZ(), summary);
    }
}
