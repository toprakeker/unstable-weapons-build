package com.toprakeker.unstableweapons.weapon.resonator;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost;
import com.toprakeker.unstableweapons.common.resonator.ResonatorRules;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustColorTransitionParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SculkChargeParticleEffect;
import net.minecraft.particle.ShriekParticleEffect;
import net.minecraft.particle.TintedParticleEffect;
import net.minecraft.particle.VibrationParticleEffect;
import net.minecraft.scoreboard.AbstractTeam;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.event.BlockPositionSource;

/** Fabric side of a Sonic Resonator strike: vanilla particles / sounds, targets, sonic_boom damage. */
final class FabricResonatorHost implements ResonatorHost {

    private final ServerWorld w;
    private final Entity shooter;
    private final UUID shooterId;
    private final ResonatorSettings.Params p;
    private final BlockState ground;
    private final Map<Particle, ParticleEffect> cache = new HashMap<>();

    FabricResonatorHost(ServerWorld w, double x, double y, double z, Entity shooter, ResonatorSettings.Params p) {
        this.w = w;
        this.shooter = shooter;
        this.shooterId = shooter == null ? null : shooter.getUuid();
        this.p = p;
        BlockState g = w.getBlockState(BlockPos.ofFloored(x, y - 0.5, z));
        this.ground = g.isAir() ? Blocks.GRASS_BLOCK.getDefaultState() : g;
    }

    private ParticleEffect effect(Particle pe) {
        return cache.computeIfAbsent(pe, k -> switch (k.kind()) {
            case SONIC_BOOM -> ParticleTypes.SONIC_BOOM;
            case SCULK_SOUL -> ParticleTypes.SCULK_SOUL;
            case SCULK_CHARGE_POP -> ParticleTypes.SCULK_CHARGE_POP;
            case EXPLOSION -> ParticleTypes.EXPLOSION;
            case EXPLOSION_EMITTER -> ParticleTypes.EXPLOSION_EMITTER;
            case SCULK_CHARGE -> new SculkChargeParticleEffect(0f);
            case BLOCK_GROUND -> new BlockStateParticleEffect(ParticleTypes.BLOCK, ground);
            case BLOCK_SCULK -> new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.SCULK.getDefaultState());
            case PILLAR_GROUND -> new BlockStateParticleEffect(ParticleTypes.DUST_PILLAR, ground);
            case DUST -> new DustParticleEffect(k.rgb(), k.scale());
            case DUST_FADE -> new DustColorTransitionParticleEffect(k.rgb(), k.rgb2(), k.scale());
            case FLASH -> TintedParticleEffect.create(ParticleTypes.FLASH, 0xFF000000 | k.rgb());
            case SHRIEK -> new ShriekParticleEffect(k.data());
            case VIBRATION -> new VibrationParticleEffect(new BlockPositionSource(new BlockPos(k.tx(), k.ty(), k.tz())), k.data());
        });
    }

    @Override
    public void particle(Particle pe, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        w.spawnParticles(effect(pe), true, true, x, y, z, count, dx, dy, dz, speed);
    }

    @Override
    public void sound(Sound s, double x, double y, double z, float volume, float pitch) {
        SoundEvent e = switch (s) {
            case HEARTBEAT -> SoundEvents.ENTITY_WARDEN_HEARTBEAT;
            case SONIC_CHARGE -> SoundEvents.ENTITY_WARDEN_SONIC_CHARGE;
            case SONIC_BOOM -> SoundEvents.ENTITY_WARDEN_SONIC_BOOM;
            case SHRIEK -> SoundEvents.BLOCK_SCULK_SHRIEKER_SHRIEK;
            case ROAR -> SoundEvents.ENTITY_WARDEN_ROAR;
            case CATALYST_BLOOM -> SoundEvents.BLOCK_SCULK_CATALYST_BLOOM;
            case SCULK_SPREAD -> SoundEvents.BLOCK_SCULK_SPREAD;
            case EXPLODE -> SoundEvents.ENTITY_GENERIC_EXPLODE.value();
        };
        w.playSound(null, x, y, z, e, SoundCategory.PLAYERS, volume, pitch);
    }

    @Override
    public List<? extends Target> scan(double cx, double cz, double radius, double ringY) {
        // everyone under the ring: the circle, feet below the ring, down to the bottom; the shooter and its team too
        Box column = new Box(cx - radius, ResonatorRules.COLUMN_MIN_Y, cz - radius, cx + radius, ringY, cz + radius);
        List<LivingEntity> found = w.getEntitiesByClass(LivingEntity.class, column,
                e -> e.isAlive() && ResonatorRules.hits(e.getX(), e.getY(), e.getZ(), cx, cz, radius, ringY));
        AbstractTeam team = shooter == null ? null : shooter.getScoreboardTeam();
        List<Target> out = new ArrayList<>(found.size());
        for (LivingEntity e : found) {
            boolean isShooter = e == shooter || (shooterId != null && shooterId.equals(e.getUuid()));
            AbstractTeam t = e.getScoreboardTeam();
            boolean sameTeam = team != null && t != null && team.getName().equals(t.getName());
            out.add(new Hit(e, ResonatorRules.blameShooter(e instanceof PlayerEntity, isShooter, sameTeam)));
        }
        return out;
    }

    @Override
    public void log(String line) {
        UnstableWeapons.LOG.info(line);
    }

    private static int deaths(LivingEntity e) {
        return e instanceof ServerPlayerEntity sp ? sp.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.DEATHS)) : 0;
    }

    private final class Hit implements Target {
        final LivingEntity e;
        final boolean blame;

        Hit(LivingEntity e, boolean blame) {
            this.e = e;
            this.blame = blame;
        }

        @Override
        public boolean valid() {
            return !e.isRemoved() && e.isAlive() && e.getEntityWorld() == w;
        }

        @Override
        public double x() {
            return e.getX();
        }

        @Override
        public double y() {
            return e.getY();
        }

        @Override
        public double z() {
            return e.getZ();
        }

        @Override
        public Object key() {
            return e.getUuid();
        }

        @Override
        public Outcome hit() {
            Entity attacker = blame && shooter != null && !shooter.isRemoved() ? shooter : null;
            int deaths = deaths(e);
            boolean applied = e.damage(w, w.getDamageSources().sonicBoom(attacker), (float) p.damage());
            // players: the death statistic (a Carpet fake player is healed back to 20 inside its own death)
            if (!e.isAlive() || e.isRemoved() || deaths(e) > deaths) return Outcome.DEATH;
            return applied ? Outcome.SURVIVED : Outcome.BLOCKED;
        }
    }
}
