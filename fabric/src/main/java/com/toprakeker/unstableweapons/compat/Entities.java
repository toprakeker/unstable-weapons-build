package com.toprakeker.unstableweapons.compat;

import java.util.Set;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.Item;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Entities {

    private Entities() {
    }

    /** A bobber owned by {@code owner} (the caller restores owner.fishHook). */
    public static FishingBobberEntity bobber(PlayerEntity owner, World world) {
        return new FishingBobberEntity(owner, world, 0, 0);
    }

    /** Vanilla use of {@code item} (e.g. a fishing rod cast). */
    public static ActionResult use(Item item, World world, PlayerEntity player, Hand hand) {
        return item.use(world, player, hand);
    }

    /** The creaking, or null on versions without it. */
    public static EntityType<?> creaking() {
        return EntityType.CREAKING;
    }

    /** New entity of {@code type} (null type or a failed create: null). */
    public static <T extends Entity> T create(EntityType<T> type, ServerWorld world, SpawnReason reason) {
        return type == null ? null : type.create(world, reason);
    }

    /** Teleport keeping the given rotation, no relative flags. */
    public static void teleport(Entity e, ServerWorld world, double x, double y, double z, float yaw, float pitch) {
        e.teleport(world, x, y, z, Set.of(), yaw, pitch, false);
    }

    public static boolean damage(LivingEntity e, ServerWorld world, DamageSource source, float amount) {
        return e.damage(world, source, amount);
    }

    /** Explosive projectile push along its flight (1.21+: one power along the current velocity). */
    public static void accelerate(ExplosiveProjectileEntity p, Vec3d dir, double push) {
        p.accelerationPower = push;
    }

    /** Packet with the exact position of {@code e} for its watchers. */
    public static Packet<ClientPlayPacketListener> exactPosition(Entity e) {
        return EntityPositionSyncS2CPacket.create(e);
    }
}
