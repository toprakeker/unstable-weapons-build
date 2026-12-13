package com.toprakeker.unstableweapons.common.weapon;

/** Where mafia rod / totem of null victims are sent: same x, z, {@code depth} blocks below the world bottom. */
public final class VoidRule {

    private VoidRule() {
    }

    /** Orbital+: y = -83 in a world whose bottom is -64 (depth 19). */
    public static double voidY(int worldBottomY, int depth) {
        return worldBottomY - depth;
    }

    /** Wind charges of the totem of null: around the victim (+-1 block), 1 block below the bottom, moving down. */
    public static double[][] windChargeOffsets(int count, java.util.random.RandomGenerator rng) {
        double[][] out = new double[count][];
        for (int i = 0; i < count; i++) out[i] = new double[] {rng.nextDouble() * 2 - 1, 0, rng.nextDouble() * 2 - 1};
        return out;
    }

    public static final double WIND_CHARGE_VY = -4.0;
}
