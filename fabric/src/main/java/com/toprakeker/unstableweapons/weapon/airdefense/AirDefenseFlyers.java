package com.toprakeker.unstableweapons.weapon.airdefense;

import com.toprakeker.unstableweapons.compat.Entities;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/**
 * Op test helper ({@code /orbital debug flyers}): players (Carpet fake players in CI) glide back and forth over a
 * spot on straight lanes with an elytra and a totem kept in the off hand, so an Air Defense fountain has real
 * elytra flyers to hit. Moved with a plain position update every tick (a teleport would pin them on the ground).
 */
public final class AirDefenseFlyers {

    private static final class Flyer {
        int lane;
        double t;
        int passes;
    }

    private static final Map<UUID, Flyer> FLYERS = new LinkedHashMap<>();
    private static ServerWorld world;
    private static BlockPos centre;
    private static double speed = 1.6;

    private AirDefenseFlyers() {
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(AirDefenseFlyers::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> FLYERS.clear());
    }

    static int add(ServerWorld w, BlockPos c, Iterable<ServerPlayerEntity> players, double blocksPerTick) {
        world = w;
        centre = c;
        speed = blocksPerTick;
        int n = 0;
        for (ServerPlayerEntity p : players) {
            Flyer f = FLYERS.computeIfAbsent(p.getUuid(), k -> new Flyer());
            f.lane = new ArrayList<>(FLYERS.keySet()).indexOf(p.getUuid());
            f.t = (f.lane * 0.37) % 1.0;
            n++;
        }
        return n;
    }

    static int clear() {
        int n = FLYERS.size();
        FLYERS.clear();
        return n;
    }

    static String report(MinecraftServer server) {
        StringBuilder b = new StringBuilder();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Flyer f = FLYERS.get(p.getUuid());
            if (f == null) continue;
            b.append(b.isEmpty() ? "" : ", ").append(p.getName().getString()).append(" lane ").append(f.lane)
                    .append(" passes ").append(f.passes).append(p.isGliding() ? " gliding" : " not gliding")
                    .append(" y ").append(Math.round(p.getY()));
        }
        return b.isEmpty() ? "no flyers" : b.toString();
    }

    private static void tick(MinecraftServer server) {
        if (FLYERS.isEmpty() || world == null || centre == null) return;
        double half = 60;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Flyer f = FLYERS.get(p.getUuid());
            if (f == null || !p.isAlive()) continue;
            if (!p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) p.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            if (!p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) p.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            int lane = f.lane;
            double alt = centre.getY() + 4 * (lane % 4);
            double off = ((lane % 3) - 1) * 7;
            boolean east = lane % 2 == 0;
            f.t += speed / (2 * half);
            if (f.t >= 1) {
                f.t -= 1;
                f.passes++;
            }
            double along = -half + f.t * 2 * half;
            double x = centre.getX() + 0.5 + (east ? along : -along);
            double z = centre.getZ() + 0.5 + off;
            float yaw = east ? -90f : 90f;
            if (p.getEntityWorld() != world) Entities.teleport(p, world, x, alt, z, yaw, 10f);
            else p.refreshPositionAndAngles(x, alt, z, yaw, 10f);
            p.setHeadYaw(yaw);
            p.setVelocity((east ? 1 : -1) * speed, 0, 0);
            p.setOnGround(false);
            p.fallDistance = 0;
            if (!p.isGliding()) p.startGliding();
        }
    }
}
