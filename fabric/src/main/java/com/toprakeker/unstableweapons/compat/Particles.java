package com.toprakeker.unstableweapons.compat;

import net.minecraft.particle.DustColorTransitionParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.TintedParticleEffect;
import net.minecraft.server.world.ServerWorld;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Particles {

    private Particles() {
    }

    /** Flash particle, tinted where the game supports it. */
    public static ParticleEffect flash(int argb) {
        return TintedParticleEffect.create(ParticleTypes.FLASH, argb);
    }

    /** Particles shown to every player in range, at any distance setting (force + important). */
    public static void spawn(ServerWorld w, ParticleEffect e, double x, double y, double z, int count,
                             double dx, double dy, double dz, double speed) {
        w.spawnParticles(e, true, true, x, y, z, count, dx, dy, dz, speed);
    }

    public static ParticleEffect dust(int rgb, float scale) {
        return new DustParticleEffect(rgb, scale);
    }

    public static ParticleEffect dustFade(int from, int to, float scale) {
        return new DustColorTransitionParticleEffect(from, to, scale);
    }
}
