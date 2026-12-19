package com.toprakeker.unstableweapons.compat;

import java.util.Optional;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

/**
 * NbtCompound reads in the 1.21.5+ shape (Optional / default value). This is the 1.21.11 version, a plain
 * pass-through; fabric-&lt;version&gt;/ folders for older games replace it with type-checked reads that answer the same.
 */
public final class Nbt {

    private Nbt() {
    }

    public static Optional<String> string(NbtCompound c, String key) {
        return c.getString(key);
    }

    public static String string(NbtCompound c, String key, String def) {
        return c.getString(key, def);
    }

    public static Optional<Integer> integer(NbtCompound c, String key) {
        return c.getInt(key);
    }

    public static int integer(NbtCompound c, String key, int def) {
        return c.getInt(key, def);
    }

    public static double decimal(NbtCompound c, String key, double def) {
        return c.getDouble(key, def);
    }

    public static boolean bool(NbtCompound c, String key, boolean def) {
        return c.getBoolean(key, def);
    }

    public static Optional<NbtCompound> compound(NbtCompound c, String key) {
        return c.getCompound(key);
    }

    public static Optional<String> asString(NbtElement e) {
        return e.asString();
    }

    public static Optional<Byte> asByte(NbtElement e) {
        return e.asByte();
    }

    public static Optional<Integer> asInt(NbtElement e) {
        return e.asInt();
    }

    public static Optional<Long> asLong(NbtElement e) {
        return e.asLong();
    }

    public static Optional<Number> asNumber(NbtElement e) {
        return e.asNumber();
    }
}
