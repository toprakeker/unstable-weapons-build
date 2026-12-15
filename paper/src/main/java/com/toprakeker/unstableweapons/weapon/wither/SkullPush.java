package com.toprakeker.unstableweapons.weapon.wither;

import org.bukkit.entity.Fireball;
import org.bukkit.util.Vector;

import java.lang.reflect.Field;

/**
 * Sets the per-tick push of a fireball (the vanilla "acceleration") so it keeps its speed against drag.
 * The API cannot set the push length (setDirection normalizes / setAcceleration resets motion), so the
 * entity's power fields are written by reflection.
 */
public final class SkullPush {

    /** Which path worked, for the log. */
    public static String mode = "unknown";

    private SkullPush() {
    }

    public static void apply(Fireball f, Vector dir, double push) {
        Object handle = handle(f);
        // 1.21.2+: one scalar, applied along the current movement
        if (handle != null && setDouble(handle, "accelerationPower", push)) {
            mode = "accelerationPower";
            return;
        }
        Vector acc = dir.clone().multiply(push);
        // up to 1.21.1: a push vector
        if (handle != null && writeFields(handle, acc)) {
            mode = "xyzPower";
            return;
        }
        // obfuscated field names (Paper before 1.20.5): the three doubles of the hurting-projectile class
        if (handle != null && writeByType(handle, acc) && Math.abs(f.getDirection().length() - push) <= push * 0.02) {
            mode = "obfuscated xyzPower";
            return;
        }
        // last resort: the API, and report the length it keeps
        f.setDirection(acc);
        double got = f.getDirection().length();
        mode = Math.abs(got - push) <= push * 0.02 ? "setDirection" : "setDirection(length " + got + " instead of " + push + ")";
    }

    private static Object handle(Fireball f) {
        try {
            return f.getClass().getMethod("getHandle").invoke(f);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Field field(Class<?> c, String name) {
        for (; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException | RuntimeException ignored) {
                // look in the superclass
            }
        }
        return null;
    }

    private static boolean setDouble(Object o, String name, double v) {
        Field f = field(o.getClass(), name);
        if (f == null || f.getType() != double.class) return false;
        try {
            f.setDouble(o, v);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Pre-1.20.5 Paper: the handle's parent class (AbstractHurtingProjectile) declares exactly xPower, yPower, zPower as doubles. */
    private static boolean writeByType(Object handle, Vector acc) {
        try {
            Field[] ds = handle.getClass().getSuperclass().getDeclaredFields();
            java.util.List<Field> doubles = new java.util.ArrayList<>();
            for (Field d : ds) if (d.getType() == double.class && !java.lang.reflect.Modifier.isStatic(d.getModifiers())) doubles.add(d);
            if (doubles.size() != 3) return false;
            double[] v = {acc.getX(), acc.getY(), acc.getZ()};
            for (int i = 0; i < 3; i++) {
                doubles.get(i).setAccessible(true);
                doubles.get(i).setDouble(handle, v[i]);
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** xPower/yPower/zPower of AbstractHurtingProjectile. */
    private static boolean writeFields(Object handle, Vector acc) {
        Field x = field(handle.getClass(), "xPower");
        Field y = field(handle.getClass(), "yPower");
        Field z = field(handle.getClass(), "zPower");
        if (x == null || y == null || z == null) return false;
        try {
            x.setDouble(handle, acc.getX());
            y.setDouble(handle, acc.getY());
            z.setDouble(handle, acc.getZ());
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
