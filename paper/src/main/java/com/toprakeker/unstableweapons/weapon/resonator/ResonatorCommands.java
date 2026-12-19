package com.toprakeker.unstableweapons.weapon.resonator;

import com.toprakeker.unstableweapons.compat.Compat;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.common.resonator.TestArmy;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.command.CommandSource;
import com.toprakeker.unstableweapons.command.Cmd;
import com.toprakeker.unstableweapons.command.Args;
import io.papermc.paper.math.BlockPosition;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Paper twin of the Fabric ResonatorCommands: {@code /orbital resonator stop}, {@code /orbital debug army ...}. */
public final class ResonatorCommands {

    private ResonatorCommands() {
    }

    public static void register(LiteralArgumentBuilder<CommandSource> root) {
        root.then(Cmd.literal("resonator").requires(Permissions::isAdmin)
                .then(Cmd.literal("stop").executes(c -> Msg.ok(c.getSource().getSender(),
                        "Stopped " + Resonators.stopAll() + " resonator strike(s)."))));
        root.then(Cmd.literal("debug").requires(Permissions::isAdmin)
                .then(Cmd.literal("army")
                        .then(Cmd.literal("clear").executes(c -> clear(c.getSource())))
                        .then(Cmd.literal("stats").executes(c -> stats(c.getSource())))
                        .then(Cmd.argument("pos", Args.blockPosition())
                                .then(Cmd.argument("count", IntegerArgumentType.integer(1, 4000))
                                        .then(Cmd.argument("spacing", FloatArgumentType.floatArg(0.6f, 10f))
                                                .executes(ResonatorCommands::army))))));
    }

    private static ItemStack armor(Material m) {
        ItemStack st = new ItemStack(m);
        ItemMeta meta = st.getItemMeta();
        meta.addEnchant(Compat.enchantment("protection"), 4, true);
        meta.setUnbreakable(true);
        st.setItemMeta(meta);
        return st;
    }

    private static int army(CommandContext<CommandSource> c) throws CommandSyntaxException {
        BlockPosition pos = Args.blockPosition(c, "pos");
        World w = c.getSource().getLocation().getWorld();
        int count = IntegerArgumentType.getInteger(c, "count");
        float spacing = FloatArgumentType.getFloat(c, "spacing");
        List<TestArmy.Member> layout = TestArmy.layout(count, spacing);
        int[] per = new int[4];
        int made = 0;
        double cx = pos.blockX() + 0.5, cz = pos.blockZ() + 0.5;
        for (TestArmy.Member m : layout) {
            Location at = new Location(w, cx + m.dx(), pos.blockY(), cz + m.dz(), 180f + m.yawJitter(), 0f);
            Zombie zb = Compat.spawn(w, at, Zombie.class, false, z -> {
                z.setAdult();
                z.setAI(false);
                z.setPersistent(true);
                z.setRemoveWhenFarAway(false);
                z.setCanPickupItems(false);
                z.addScoreboardTag(ResonatorSettings.ARMY_TAG);
                z.addScoreboardTag(ResonatorSettings.ARMY_TOTEM_TAG + m.totems());
                EntityEquipment eq = z.getEquipment();
                eq.setHelmet(armor(Material.NETHERITE_HELMET));
                eq.setChestplate(armor(Material.NETHERITE_CHESTPLATE));
                eq.setLeggings(armor(Material.NETHERITE_LEGGINGS));
                eq.setBoots(armor(Material.NETHERITE_BOOTS));
                eq.setHelmetDropChance(0f);
                eq.setChestplateDropChance(0f);
                eq.setLeggingsDropChance(0f);
                eq.setBootsDropChance(0f);
                if (m.totems() > 0) {
                    ItemStack t = new ItemStack(Material.TOTEM_OF_UNDYING);
                    if (m.totems() > 1) {
                        ItemMeta meta = t.getItemMeta();
                        Compat.maxStackSize(meta, m.totems());
                        t.setItemMeta(meta);
                    }
                    t.setAmount(m.totems());
                    eq.setItemInMainHand(t);
                }
                eq.setItemInMainHandDropChance(0f);
            });
            per[m.totems()]++;
            if (zb.isValid()) made++;
        }
        String msg = "army: " + made + " zombies (totems 0/1/2/3: " + per[0] + "/" + per[1] + "/" + per[2] + "/" + per[3] + ")";
        UnstableWeaponsPlugin.get().getLogger().info(msg);
        Msg.ok(c.getSource().getSender(), msg);
        return made;
    }

    private static int clear(CommandSource src) {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            List<Entity> rm = new ArrayList<>();
            for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(ResonatorSettings.ARMY_TAG)) rm.add(e);
            for (Entity e : rm) e.remove();
            n += rm.size();
        }
        UnstableWeaponsPlugin.get().getLogger().info("army clear: " + n + " removed");
        return Msg.ok(src.getSender(), "Removed " + n + " army zombies.");
    }

    private static int stats(CommandSource src) {
        int[] alive = new int[4];
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (!e.getScoreboardTags().contains(ResonatorSettings.ARMY_TAG) || e.isDead() || !e.isValid()) continue;
                for (int i = 0; i < 4; i++) if (e.getScoreboardTags().contains(ResonatorSettings.ARMY_TOTEM_TAG + i)) alive[i]++;
            }
        }
        String msg = "army alive by totems 0/1/2/3: " + alive[0] + "/" + alive[1] + "/" + alive[2] + "/" + alive[3]
                + " (running resonator strikes " + Resonators.active() + ")";
        UnstableWeaponsPlugin.get().getLogger().info(msg);
        Msg.ok(src.getSender(), msg);
        return alive[0] + alive[1] + alive[2] + alive[3];
    }
}
