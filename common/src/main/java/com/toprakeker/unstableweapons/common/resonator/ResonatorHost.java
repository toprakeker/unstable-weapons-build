package com.toprakeker.unstableweapons.common.resonator;

import java.util.List;

/**
 * What a {@link ResonatorSequence} needs from the platform (Fabric / Paper): particles, sounds, targets, a log.
 * Particles and sounds are described here with platform-neutral specs; each platform maps them to its own types.
 */
public interface ResonatorHost {

    /** The particle types the sequence uses (vanilla only; no resource pack). */
    enum Kind {
        SONIC_BOOM, SCULK_SOUL, SCULK_CHARGE_POP, EXPLOSION, EXPLOSION_EMITTER,
        /** sculk_charge with roll 0. */
        SCULK_CHARGE,
        /** block particles of the ground block (grass if the target is air). */
        BLOCK_GROUND,
        /** block particles of sculk. */
        BLOCK_SCULK,
        /** dust_pillar of the ground block. */
        PILLAR_GROUND,
        /** dust: rgb, scale. */
        DUST,
        /** dust_color_transition: rgb -> rgb2, scale. */
        DUST_FADE,
        /** tinted flash: rgb. */
        FLASH,
        /** shriek: data = delay ticks. */
        SHRIEK,
        /** vibration to block (tx, ty, tz): data = arrival ticks. */
        VIBRATION
    }

    /** One particle type with its options. Records compare by value, so platforms may cache the conversion. */
    record Particle(Kind kind, int rgb, int rgb2, float scale, int data, int tx, int ty, int tz) {
        public static Particle of(Kind k) {
            return new Particle(k, 0, 0, 0, 0, 0, 0, 0);
        }

        public static Particle dust(int rgb, float scale) {
            return new Particle(Kind.DUST, rgb, 0, scale, 0, 0, 0, 0);
        }

        public static Particle fade(int from, int to, float scale) {
            return new Particle(Kind.DUST_FADE, from, to, scale, 0, 0, 0, 0);
        }

        public static Particle flash(int rgb) {
            return new Particle(Kind.FLASH, rgb, 0, 0, 0, 0, 0, 0);
        }

        public static Particle shriek(int delay) {
            return new Particle(Kind.SHRIEK, 0, 0, 0, delay, 0, 0, 0);
        }

        public static Particle vibration(int bx, int by, int bz, int ticks) {
            return new Particle(Kind.VIBRATION, 0, 0, 0, ticks, bx, by, bz);
        }
    }

    enum Sound { HEARTBEAT, SONIC_CHARGE, SONIC_BOOM, SHRIEK, ROAR, CATALYST_BLOOM, SCULK_SPREAD, EXPLODE }

    /** A living entity the dome may hit. */
    interface Target {
        /** Still loaded and alive. */
        boolean valid();

        double x();

        double y();

        double z();

        /** Identity across pulses (uuid). */
        Object key();

        /** Applies the sonic_boom damage now. */
        Outcome hit();
    }

    enum Outcome { DEATH, SURVIVED, BLOCKED }

    /**
     * Force-shown particle(s) at a point: {@code count} particles spread by (dx, dy, dz); count 0 = one particle
     * moving along (dx, dy, dz) at {@code speed} (vanilla semantics).
     */
    void particle(Particle p, double x, double y, double z, int count, double dx, double dy, double dz, double speed);

    void sound(Sound s, double x, double y, double z, float volume, float pitch);

    /**
     * Every living entity under the ring: {@link ResonatorRules#hits} (horizontal distance to (cx, cz) at most
     * {@code radius}, feet below {@code ringY}), from {@link ResonatorRules#COLUMN_MIN_Y} up to the ring. No selection:
     * the shooter, its team, players and mobs alike (vanilla damage decides about creative / spectator players and
     * armor stands).
     */
    List<? extends Target> scan(double cx, double cz, double radius, double ringY);

    void log(String line);
}
