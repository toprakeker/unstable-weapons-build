package com.toprakeker.unstableweapons.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.potion.PotionEffectType;

/**
 * Paper API differences between 1.20.1 (the version this plugin compiles against) and the newest servers.
 * Everything newer than 1.20.1 goes through here: a small reflective lookup when it is one field or method, or a
 * class from the {@code modern} source set (compiled against the newest paper-api) that is only loaded when the
 * running server has the API it needs. On servers that have the API the result is the same call as before.
 */
public final class Compat {

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.publicLookup();

    /** World.spawn(Location, Class, java.util.function.Consumer): 1.20.2+ (1.20.1 takes org.bukkit.util.Consumer). */
    private static final MethodHandle SPAWN = virtual(World.class, "spawn",
            MethodType.methodType(Entity.class, Location.class, Class.class, Consumer.class));
    /** World.spawn(Location, Class, boolean randomizeData, java.util.function.Consumer): 1.20.2+. */
    private static final MethodHandle SPAWN_RANDOMIZE = virtual(World.class, "spawn",
            MethodType.methodType(Entity.class, Location.class, Class.class, boolean.class, Consumer.class));
    private static final Method GLINT = method(ItemMeta.class, "setEnchantmentGlintOverride", Boolean.class); // 1.20.5
    private static final Method MAX_STACK = method(ItemMeta.class, "setMaxStackSize", Integer.class); // 1.20.5
    private static final Method PDC_COPY = method(PersistentDataContainer.class, "copyTo",
            PersistentDataContainer.class, boolean.class); // 1.20.5
    private static final Method TICK_MANAGER = method(Bukkit.class, "getServerTickManager"); // 1.20.4

    /** Sonic boom / thorns damage types, data components and the Brigadier command API, null where missing. */
    private static final DamageApi DAMAGE = load("DamageApiImpl", "org.bukkit.damage.DamageSource");
    private static final ComponentApi COMPONENTS = load("ComponentApiImpl",
            "io.papermc.paper.datacomponent.DataComponentTypes");

    private Compat() {
    }

    // ------------------------------------------------------------------ newer API groups

    /** Damage sources (1.20.4+). Null on older servers: callers fall back to plain / attacker damage. */
    public static DamageApi damage() {
        return DAMAGE;
    }

    /** Item data components (1.21.4+). Null on older servers. */
    public static ComponentApi components() {
        return COMPONENTS;
    }

    /** Paper's Brigadier command API (1.20.6+): LifecycleEvents.COMMANDS and the native argument types. */
    public static boolean brigadierCommands() {
        return present("io.papermc.paper.command.brigadier.CommandSourceStack")
                && present("io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents");
    }

    /** Creates a class of the modern source set; only call it when {@link #present} said its API is there. */
    public static <T> T modern(String simpleName, Class<T> type) {
        try {
            Class<?> c = Class.forName("com.toprakeker.unstableweapons.modern." + simpleName);
            return type.cast(c.getDeclaredConstructor().newInstance());
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException("cannot load " + simpleName + " on this server version", e);
        }
    }

    private static <T> T load(String simpleName, String... requiredClasses) {
        for (String c : requiredClasses) if (!present(c)) return null;
        try {
            return (T) Class.forName("com.toprakeker.unstableweapons.modern." + simpleName)
                    .getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            Logger.getLogger("UnstableWeapons").warning("newer API " + simpleName + " not usable here: " + e);
            return null;
        }
    }

    public static boolean present(String className) {
        try {
            Class.forName(className, false, Compat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ entities

    /** world.spawn(at, type, init): init runs before the entity is added to the world, on every version. */
    @SuppressWarnings({"unchecked", "deprecation"})
    public static <T extends Entity> T spawn(World world, Location at, Class<T> type, Consumer<? super T> init) {
        if (SPAWN != null) {
            try {
                return (T) (Entity) SPAWN.invoke(world, at, type, init);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        return world.spawn(at, type, (org.bukkit.util.Consumer<T>) init::accept);
    }

    /** Paper's spawn with randomizeData (false = no random equipment / variants). */
    @SuppressWarnings({"unchecked", "deprecation"})
    public static <T extends Entity> T spawn(World world, Location at, Class<T> type, boolean randomize,
                                             Consumer<? super T> init) {
        if (SPAWN_RANDOMIZE != null) {
            try {
                return (T) (Entity) SPAWN_RANDOMIZE.invoke(world, at, type, randomize, init);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        return world.spawn(at, type, randomize, (org.bukkit.util.Consumer<T>) init::accept);
    }

    /** An entity class by its Bukkit name (e.g. Creaking, 1.21.4+), null when the server does not have it. */
    @SuppressWarnings("unchecked")
    public static <T extends Entity> Class<? extends T> entityClass(String simpleName, Class<T> bound) {
        try {
            Class<?> c = Class.forName("org.bukkit.entity." + simpleName);
            return bound.isAssignableFrom(c) ? (Class<? extends T>) c : null;
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static final Method SET_ACCELERATION = method(org.bukkit.entity.Fireball.class, "setAcceleration",
            org.bukkit.util.Vector.class); // 1.20.6

    /** A fireball that keeps only the velocity it is given (no acceleration). */
    public static void stopAcceleration(org.bukkit.entity.Fireball f) {
        if (SET_ACCELERATION != null) invoke(SET_ACCELERATION, f, new org.bukkit.util.Vector(0, 0, 0));
    }

    private static volatile MethodHandle entitySetVelocity; // CraftEntity.setVelocity, called non-virtually
    private static volatile Boolean fireballVelocityIsPush;

    /**
     * entity.setVelocity(v) as motion. Paper 1.20.2 only: CraftFireball.setVelocity writes the fireball's push
     * (power) instead of its motion, so there the plain CraftEntity.setVelocity is called on the fireball.
     */
    public static void setMotion(Entity e, org.bukkit.util.Vector v) {
        if (e instanceof org.bukkit.entity.Fireball && fireballPush(e)) {
            try {
                entitySetVelocity.invoke(e, v);
                return;
            } catch (Throwable t) {
                fireballVelocityIsPush = false; // keep the API call from now on
            }
        }
        e.setVelocity(v);
    }

    private static boolean fireballPush(Entity e) {
        Boolean known = fireballVelocityIsPush;
        if (known != null) return known;
        boolean push = false;
        try {
            Class<?> declaring = e.getClass().getMethod("setVelocity", org.bukkit.util.Vector.class).getDeclaringClass();
            if (declaring.getSimpleName().equals("CraftFireball")) {
                Class<?> craftEntity = declaring;
                while (craftEntity != null && !craftEntity.getSimpleName().equals("CraftEntity")) {
                    craftEntity = craftEntity.getSuperclass();
                }
                if (craftEntity != null) {
                    entitySetVelocity = MethodHandles.privateLookupIn(declaring, MethodHandles.lookup())
                            .findSpecial(craftEntity, "setVelocity",
                                    MethodType.methodType(void.class, org.bukkit.util.Vector.class), declaring);
                    push = true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            push = false;
        }
        fireballVelocityIsPush = push;
        return push;
    }

    /** max_health (generic.max_health before 1.21.2). */
    public static Attribute maxHealth() {
        Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("max_health"));
        return a != null ? a : Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic.max_health"));
    }

    /** The wolf/horse armor slot (1.20.5+), null before. */
    public static EquipmentSlot bodySlot() {
        for (EquipmentSlot s : EquipmentSlot.values()) if (s.name().equals("BODY")) return s;
        return null;
    }

    // ------------------------------------------------------------------ registries / renamed constants

    @SuppressWarnings({"unchecked", "deprecation"})
    private static Registry<PotionEffectType> effectRegistry() {
        try {
            return (Registry<PotionEffectType>) Registry.class.getField("EFFECT").get(null); // 1.20.3+
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    public static PotionEffectType effect(NamespacedKey key) {
        Registry<PotionEffectType> r = effectRegistry();
        return r != null ? r.get(key) : PotionEffectType.getByKey(key);
    }

    @SuppressWarnings("deprecation")
    public static List<String> effectIds() {
        List<String> out = new ArrayList<>();
        Registry<PotionEffectType> r = effectRegistry();
        if (r != null) {
            for (PotionEffectType t : r) out.add(t.getKey().toString());
        } else {
            for (PotionEffectType t : PotionEffectType.values()) if (t != null) out.add(t.getKey().toString());
        }
        out.sort(null);
        return out;
    }

    public static Enchantment enchantment(String key) {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
    }

    /** The first of the given names the running server's Particle enum has (names changed in 1.20.5). */
    public static Particle particle(String... names) {
        for (String n : names) for (Particle p : Particle.values()) if (p.name().equals(n)) return p;
        return null;
    }

    /** The data a particle takes on this version: null when it takes none (FLASH got a colour in 1.21.9). */
    public static Object particleData(Particle p, Object data) {
        Class<?> t = p.getDataType();
        if (t == Void.class || data == null) return null;
        return t.isInstance(data) ? data : null;
    }

    public static ItemFlag[] itemFlags(String... names) {
        List<ItemFlag> out = new ArrayList<>();
        for (String n : names) for (ItemFlag f : ItemFlag.values()) if (f.name().equals(n)) out.add(f);
        return out.toArray(ItemFlag[]::new);
    }

    public static Material material(String name) {
        return Material.matchMaterial(name);
    }

    public static <T extends Keyed> String key(T t) {
        return t.getKey().toString();
    }

    // ------------------------------------------------------------------ items

    /** setEnchantmentGlintOverride(true) on 1.20.5+; older servers get a hidden enchantment instead. */
    public static void glint(ItemMeta meta) {
        if (GLINT != null) {
            invoke(GLINT, meta, Boolean.TRUE);
            return;
        }
        Enchantment e = enchantment("unbreaking");
        if (e != null) meta.addEnchant(e, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
    }

    /** setMaxStackSize (1.20.5+); a no-op before, where the item keeps its vanilla stack size. */
    public static void maxStackSize(ItemMeta meta, int size) {
        if (MAX_STACK != null) invoke(MAX_STACK, meta, size);
    }

    /** from.copyTo(to, true) (1.20.5+); older servers merge the serialized container (same result). */
    public static void copyData(PersistentDataContainer from, PersistentDataContainer to) {
        if (PDC_COPY != null) {
            invoke(PDC_COPY, from, to, true);
            return;
        }
        try {
            to.readFromBytes(from.serializeToBytes(), false);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ server

    /** Server tick rate (/tick rate, 1.20.3+); 20 before. */
    public static double tickRate() {
        if (TICK_MANAGER == null) return 20.0;
        Object m = invoke(TICK_MANAGER, null);
        try {
            return ((Number) m.getClass().getMethod("getTickRate").invoke(m)).doubleValue();
        } catch (ReflectiveOperationException e) {
            return 20.0;
        }
    }

    /** The ender_pearls_vanish_on_death game rule (1.20.2+), null where the server does not have it. */
    @SuppressWarnings("unchecked")
    public static GameRule<Boolean> pearlsVanishRule() {
        try {
            return (GameRule<Boolean>) GameRule.class.getField("ENDER_PEARLS_VANISH_ON_DEATH").get(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ reflection helpers

    private static MethodHandle virtual(Class<?> owner, String name, MethodType type) {
        try {
            return LOOKUP.findVirtual(owner, name, type);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            return null;
        }
    }

    private static Method method(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Object invoke(Method m, Object target, Object... args) {
        try {
            return m.invoke(target, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
