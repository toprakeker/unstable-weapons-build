package com.toprakeker.unstableweapons.common.rod;

/**
 * The block a player looks at when casting an Unstable rod: a voxel walk (Amanatides-Woo) from the eye along the look
 * vector that stops at the first block that is not air (water surface and plants included). Pure logic; the platform
 * supplies the block probe (which may load chunks on the way).
 */
public final class RodAim {

    /** Answer of a block probe. */
    public enum Cell {
        AIR,
        SOLID,
        /** Not known (chunk could not be loaded): stop, nothing hit. */
        UNKNOWN
    }

    @FunctionalInterface
    public interface Probe {
        Cell at(int x, int y, int z);
    }

    private RodAim() {
    }

    /**
     * @param range max distance in blocks (<= 0: no trace)
     * @param minY  lowest block y of the world (inclusive)
     * @param maxY  highest block y of the world (inclusive)
     * @return {x, y, z} of the first non-air block, or null (sky, void, out of range, unknown chunk)
     */
    public static int[] trace(double ox, double oy, double oz, double dx, double dy, double dz, double range,
                              int minY, int maxY, Probe probe) {
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (range <= 0 || len < 1e-9 || Double.isNaN(len)) return null;
        dx /= len;
        dy /= len;
        dz /= len;
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz);
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0, sy = dy > 0 ? 1 : dy < 0 ? -1 : 0, sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double tdx = sx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dx);
        double tdy = sy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dy);
        double tdz = sz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dz);
        double tmx = sx == 0 ? Double.POSITIVE_INFINITY : (sx > 0 ? (x + 1 - ox) : (ox - x)) * tdx;
        double tmy = sy == 0 ? Double.POSITIVE_INFINITY : (sy > 0 ? (y + 1 - oy) : (oy - y)) * tdy;
        double tmz = sz == 0 ? Double.POSITIVE_INFINITY : (sz > 0 ? (z + 1 - oz) : (oz - z)) * tdz;
        double t = 0;
        boolean first = true;
        while (t <= range) {
            if (!first) {
                if (y < minY && sy <= 0) return null; // below the world, going down
                if (y > maxY && sy >= 0) return null; // above the build limit, going up
            }
            if (!first && y >= minY && y <= maxY) {
                Cell c = probe.at(x, y, z);
                if (c == Cell.SOLID) return new int[] {x, y, z};
                if (c == Cell.UNKNOWN) return null;
            }
            first = false; // the eye's own block never counts (standing in water / tall grass)
            if (tmx <= tmy && tmx <= tmz) {
                t = tmx;
                tmx += tdx;
                x += sx;
            } else if (tmy <= tmz) {
                t = tmy;
                tmy += tdy;
                y += sy;
            } else {
                t = tmz;
                tmz += tdz;
                z += sz;
            }
        }
        return null;
    }

    /** Look vector of a yaw / pitch in degrees (Minecraft convention: yaw 0 = +Z, pitch +90 = straight down). */
    public static double[] direction(float yawDeg, float pitchDeg) {
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double cp = Math.cos(pitch);
        return new double[] {-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp};
    }
}
