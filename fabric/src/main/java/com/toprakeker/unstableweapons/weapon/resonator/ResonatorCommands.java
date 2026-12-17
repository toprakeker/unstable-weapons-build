package com.toprakeker.unstableweapons.weapon.resonator;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.common.resonator.TestArmy;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Unit;
import net.minecraft.util.math.BlockPos;

/**
 * {@code /orbital resonator stop} and the op test army (sonic-proto's):
 * {@code /orbital debug army <pos> <count> <spacing> | army clear | army stats}.
 * The army is NoAI zombies in unbreakable netherite with Protection IV and 0-3 totems ({@link TestArmy}), tagged
 * {@code uw_army} + {@code uw_army_t<totems>}; stats logs the living ones per totem class.
 */
public final class ResonatorCommands {

    private ResonatorCommands() {
    }

    public static void register(LiteralArgumentBuilder<ServerCommandSource> root) {
        root.then(CommandManager.literal("resonator").requires(Permissions::isAdmin)
                .then(CommandManager.literal("stop").executes(c -> Msg.ok(c.getSource(), "Stopped " + Resonators.stopAll() + " resonator strike(s)."))));
        root.then(CommandManager.literal("debug").requires(Permissions::isAdmin)
                .then(CommandManager.literal("army")
                        .then(CommandManager.literal("clear").executes(c -> clear(c.getSource())))
                        .then(CommandManager.literal("stats").executes(c -> stats(c.getSource())))
                        .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 4000))
                                        .then(CommandManager.argument("spacing", FloatArgumentType.floatArg(0.6f, 10f))
                                                .executes(ResonatorCommands::army))))));
    }

    private static int army(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerWorld w = c.getSource().getWorld();
        BlockPos pos = BlockPosArgumentType.getBlockPos(c, "pos");
        int count = IntegerArgumentType.getInteger(c, "count");
        float spacing = FloatArgumentType.getFloat(c, "spacing");
        List<TestArmy.Member> layout = TestArmy.layout(count, spacing);
        var prot = w.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        int[] per = new int[4];
        int made = 0;
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
        for (TestArmy.Member m : layout) {
            ZombieEntity zb = EntityType.ZOMBIE.create(w, SpawnReason.COMMAND);
            if (zb == null) continue;
            zb.refreshPositionAndAngles(cx + m.dx(), pos.getY(), cz + m.dz(), 180f + m.yawJitter(), 0);
            zb.setHeadYaw(zb.getYaw());
            zb.setBodyYaw(zb.getYaw());
            zb.setAiDisabled(true);
            zb.setPersistent();
            zb.addCommandTag(ResonatorSettings.ARMY_TAG);
            zb.addCommandTag(ResonatorSettings.ARMY_TOTEM_TAG + m.totems());
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack st = new ItemStack(switch (slot) {
                    case HEAD -> Items.NETHERITE_HELMET;
                    case CHEST -> Items.NETHERITE_CHESTPLATE;
                    case LEGS -> Items.NETHERITE_LEGGINGS;
                    default -> Items.NETHERITE_BOOTS;
                });
                st.addEnchantment(prot, 4);
                st.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
                zb.equipStack(slot, st);
                zb.setEquipmentDropChance(slot, 0f);
            }
            if (m.totems() > 0) {
                ItemStack t = new ItemStack(Items.TOTEM_OF_UNDYING, m.totems());
                if (m.totems() > 1) t.set(DataComponentTypes.MAX_STACK_SIZE, m.totems());
                zb.equipStack(EquipmentSlot.MAINHAND, t);
            }
            zb.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0f);
            per[m.totems()]++;
            if (w.spawnEntity(zb)) made++;
        }
        String msg = "army: " + made + " zombies (totems 0/1/2/3: " + per[0] + "/" + per[1] + "/" + per[2] + "/" + per[3] + ")";
        UnstableWeapons.LOG.info(msg);
        Msg.ok(c.getSource(), msg);
        return made;
    }

    private static int clear(ServerCommandSource src) {
        int n = 0;
        for (ServerWorld w : src.getServer().getWorlds()) {
            List<Entity> rm = new ArrayList<>();
            for (Entity e : w.iterateEntities()) if (e.getCommandTags().contains(ResonatorSettings.ARMY_TAG)) rm.add(e);
            for (Entity e : rm) e.discard();
            n += rm.size();
        }
        UnstableWeapons.LOG.info("army clear: {} removed", n);
        return Msg.ok(src, "Removed " + n + " army zombies.");
    }

    private static int stats(ServerCommandSource src) {
        int[] alive = new int[4];
        for (ServerWorld w : src.getServer().getWorlds()) {
            for (Entity e : w.iterateEntities()) {
                if (!e.getCommandTags().contains(ResonatorSettings.ARMY_TAG) || !e.isAlive()) continue;
                for (int i = 0; i < 4; i++) if (e.getCommandTags().contains(ResonatorSettings.ARMY_TOTEM_TAG + i)) alive[i]++;
            }
        }
        String msg = "army alive by totems 0/1/2/3: " + alive[0] + "/" + alive[1] + "/" + alive[2] + "/" + alive[3]
                + " (running resonator strikes " + Resonators.active() + ")";
        UnstableWeapons.LOG.info(msg);
        Msg.ok(src, msg);
        return alive[0] + alive[1] + alive[2] + alive[3];
    }
}
