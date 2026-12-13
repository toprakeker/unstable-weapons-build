package com.toprakeker.unstableweapons.common.weapon;

import java.util.List;

/** Boss cannon types (setting boss.type) and their entity ids. */
public final class BossTypes {

    public static final List<String> IDS = List.of("wither", "warden", "creaking");

    private BossTypes() {
    }

    /** Minecraft entity id of a boss type. @throws IllegalArgumentException for unknown types */
    public static String entityId(String type) {
        return switch (type) {
            case "wither" -> "minecraft:wither";
            case "warden" -> "minecraft:warden";
            case "creaking" -> "minecraft:creaking";
            default -> throw new IllegalArgumentException("unknown boss type " + type);
        };
    }

    /** Spawn point of every boss: the target block's column, one block above the target (Orbital+). */
    public static double[] spawnPoint(int x, int y, int z) {
        return new double[] {x + 0.5, y + 1.0, z + 0.5};
    }
}
