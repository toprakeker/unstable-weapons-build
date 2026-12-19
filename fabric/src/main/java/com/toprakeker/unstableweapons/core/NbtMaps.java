package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.compat.Nbt;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

/** Plain nested maps (common code's persistence format) to and from NBT compounds. */
public final class NbtMaps {

    private NbtMaps() {
    }

    public static NbtCompound toNbt(Map<String, ?> map) {
        NbtCompound c = new NbtCompound();
        if (map == null) return c;
        map.forEach((k, v) -> {
            if (v instanceof Map<?, ?> m) {
                @SuppressWarnings("unchecked")
                Map<String, ?> inner = (Map<String, ?>) m;
                c.put(k, toNbt(inner));
            } else if (v instanceof Boolean b) {
                c.putBoolean(k, b);
            } else if (v instanceof Integer i) {
                c.putInt(k, i);
            } else if (v instanceof Long l) {
                c.putLong(k, l);
            } else if (v instanceof Number n) {
                c.putDouble(k, n.doubleValue());
            } else if (v != null) {
                c.putString(k, v.toString());
            }
        });
        return c;
    }

    public static Map<String, Object> fromNbt(NbtCompound c) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (c == null) return m;
        for (String k : c.getKeys()) {
            NbtElement e = c.get(k);
            if (e == null) continue;
            if (e instanceof NbtCompound inner) {
                m.put(k, fromNbt(inner));
            } else if (e.getType() == NbtElement.STRING_TYPE) {
                Nbt.asString(e).ifPresent(s -> m.put(k, s));
            } else if (e.getType() == NbtElement.BYTE_TYPE) {
                Nbt.asByte(e).ifPresent(b -> m.put(k, b != 0));
            } else if (e.getType() == NbtElement.INT_TYPE) {
                Nbt.asInt(e).ifPresent(i -> m.put(k, i));
            } else if (e.getType() == NbtElement.LONG_TYPE) {
                Nbt.asLong(e).ifPresent(l -> m.put(k, l));
            } else {
                Nbt.asNumber(e).ifPresent(n -> m.put(k, n.doubleValue()));
            }
        }
        return m;
    }

    /** Replaces the whole content of a live compound (an ArsenalState section) with {@code map}. */
    public static void replace(NbtCompound live, Map<String, ?> map) {
        for (String k : java.util.List.copyOf(live.getKeys())) live.remove(k);
        NbtCompound fresh = toNbt(map);
        for (String k : fresh.getKeys()) live.put(k, fresh.get(k));
    }
}
