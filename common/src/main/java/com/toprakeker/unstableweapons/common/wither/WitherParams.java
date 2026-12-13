package com.toprakeker.unstableweapons.common.wither;

/**
 * Wither cannon numbers from the "withercannon" settings (was CannonConfig / CannonSettings in Orbital Wither
 * Cannon 1.0.8), with the derived height / speed / skull count maths.
 *
 * @param shots           salvos per strike
 * @param skulls          skulls per salvo at the default radius
 * @param radius          default rim landing radius
 * @param flightTicks     ticks for the rim to land at the default radius (sets the skull speed)
 * @param maxLiveSkulls   most cannon skulls flying at once, server wide
 * @param extraBlastPower extra explosion where each skull explodes (0 = off; the "scatter" type forces 0)
 */
public record WitherParams(int shots, int skulls, double radius, int flightTicks, int maxLiveSkulls,
                           float extraBlastPower) {

    /** Bowl opening: angle of the outer edge from straight down (degrees). Fixed, the shape is tuned to it. */
    public static final double MAX_ANGLE_DEG = 55.0;
    /** The next salvo fires this many ticks before the previous one lands. */
    public static final int LEAD_TICKS = 6;

    /** Apex height that makes the rim land at {@code r}. */
    public double heightFor(double r) {
        return r / Math.tan(Math.toRadians(MAX_ANGLE_DEG));
    }

    /** Skull speed (blocks/tick), fixed by the default radius and flightTicks. */
    public double speed() {
        return DomePath.speedFor(heightFor(radius), MAX_ANGLE_DEG, flightTicks);
    }

    /** Skulls per salvo for radius {@code r}, keeping the default density. */
    public int skullsFor(double r) {
        double scaled = skulls * (r / radius) * (r / radius);
        return (int) Math.max(20, Math.min(2500, Math.round(scaled)));
    }

    /** Ticks between salvos for a strike of rim radius {@code r}. */
    public int intervalFor(double r) {
        int rimTicks = (int) Math.ceil(DomePath.speedFor(heightFor(r), MAX_ANGLE_DEG, 1) / speed());
        return DomePath.salvoInterval(rimTicks, LEAD_TICKS);
    }

    /**
     * Params for one strike. The reference radius (which fixes skull speed and density, as in Wither Cannon 1.0.8
     * where a rod's radius only changed the bowl size) always comes from the system settings; every other value,
     * and the strike radius itself ({@code effective.getDouble("radius")}), may carry per-item overrides.
     */
    public static WitherParams of(com.toprakeker.unstableweapons.common.settings.Settings system,
                                  com.toprakeker.unstableweapons.common.settings.Settings effective) {
        return new WitherParams(effective.getInt("shots"), effective.getInt("skulls"), system.getDouble("radius"),
                effective.getInt("flightTicks"), effective.getInt("maxLiveSkulls"), effective.getFloat("extraBlastPower"));
    }

    public WitherParams withExtraBlastPower(float power) {
        return new WitherParams(shots, skulls, radius, flightTicks, maxLiveSkulls, power);
    }
}
