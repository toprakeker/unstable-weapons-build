package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.common.weapon.Magazine;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import com.toprakeker.unstableweapons.common.weapon.UuidList;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.common.weapon.WolfEffects;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import com.toprakeker.unstableweapons.weapon.extra.Magazines;
import com.toprakeker.unstableweapons.weapon.extra.ThornsMachines;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.BlockPositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.EntitySelectorArgumentResolver;
import io.papermc.paper.math.BlockPosition;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;

/** /orbital branches of the weapons agent on Paper (same grammar as the Fabric class). */
public final class WeaponCommands {

    private WeaponCommands() {
    }

    private static UnstableWeaponsPlugin mod() {
        return UnstableWeaponsPlugin.get();
    }

    private static boolean admin(CommandSourceStack s) {
        return Permissions.isAdmin(s);
    }

    private static boolean user(CommandSourceStack s) {
        return mod().permissions().canUse(s);
    }

    private static Entity executor(CommandSourceStack s) {
        return s.getExecutor() != null ? s.getExecutor() : s.getSender() instanceof Entity e ? e : null;
    }

    private static List<Entity> entities(CommandContext<CommandSourceStack> c, String name) throws CommandSyntaxException {
        return c.getArgument(name, EntitySelectorArgumentResolver.class).resolve(c.getSource());
    }

    private static Block block(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPosition pos = c.getArgument("pos", BlockPositionResolver.class).resolve(c.getSource());
        World world = c.getSource().getLocation().getWorld();
        return world.getBlockAt(pos.blockX(), pos.blockY(), pos.blockZ());
    }

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("strike").requires(WeaponCommands::user).then(magazine()));
        root.then(Commands.literal("debug").requires(WeaponCommands::admin).then(debugFire()));
        root.then(Commands.literal("wolf").requires(WeaponCommands::admin)
                .then(Commands.literal("summon").then(Commands.argument("amount", IntegerArgumentType.integer(1, 500))
                        .executes(c -> wolfSummon(c.getSource(), IntegerArgumentType.getInteger(c, "amount")))))
                .then(Commands.literal("kill").executes(c -> wolfKill(c.getSource().getSender()))));
        root.then(Commands.literal("thorns").requires(WeaponCommands::admin)
                .then(Commands.literal("stop").executes(c ->
                        Msg.ok(c.getSource().getSender(), "Stopped " + ThornsMachines.stopAll() + " thorns machine(s)")))
                .then(Commands.argument("targets", ArgumentTypes.entities())
                        .executes(c -> thorns(c.getSource(), entities(c, "targets")))));
        root.then(nullTotem("nullTotem"));
        root.then(nullTotem("nulltotem"));
    }

    // ---------------------------------------------------------------- magazine

    private static LiteralArgumentBuilder<CommandSourceStack> magazine() {
        return Commands.literal("magazine")
                .then(Commands.literal("add").then(Commands.argument("pos", ArgumentTypes.blockPosition())
                        .then(Commands.argument("weapon", StringArgumentType.word())
                                .suggests(OrbitalCommand.options(() -> mod().weapons().ids().stream()
                                        .filter(id -> !id.equals(WeaponKeys.MAGAZINE)).toList()))
                                .executes(WeaponCommands::magAdd))))
                .then(Commands.literal("list").executes(c -> magList(c.getSource())))
                .then(Commands.literal("remove").then(Commands.literal("slot")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(1))
                                .executes(c -> magRemove(c.getSource(), IntegerArgumentType.getInteger(c, "slot"))))))
                .then(Commands.literal("all").executes(c -> magClear(c.getSource())))
                .then(Commands.literal("clear").executes(c -> magClear(c.getSource())))
                .then(Commands.literal("fire")
                        .then(Commands.literal("all").executes(c -> magFire(c.getSource(), true)))
                        .then(Commands.literal("sequence").executes(c -> magFire(c.getSource(), false))))
                .then(Commands.literal("sequence").then(Commands.literal("kill").executes(c -> {
                    int n = Magazines.kill(Magazines.key(executor(c.getSource())));
                    return n > 0 ? Msg.ok(c.getSource().getSender(), "Sequence killed (" + n + ")")
                            : Msg.fail(c.getSource().getSender(), "No sequence is firing.");
                })));
    }

    private static int magAdd(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommandSender sender = c.getSource().getSender();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null || w.id().equals(WeaponKeys.MAGAZINE)) return Msg.fail(sender, "Unknown weapon! Use one of: "
                + String.join(", ", mod().weapons().ids()));
        Block b = block(c);
        String key = Magazines.key(executor(c.getSource()));
        Magazine m = Magazines.load(key);
        int slot = m.add(new MagazineEntry(b.getWorld().getKey().toString(), b.getX(), b.getY(), b.getZ(), w.id()));
        if (slot < 0) return Msg.fail(sender, "Magazine is full!");
        Magazines.save(key, m);
        return Msg.ok(sender, "Loaded " + w.id() + " at " + b.getX() + " " + b.getY() + " " + b.getZ() + " into slot " + slot);
    }

    private static int magList(CommandSourceStack src) {
        Magazine m = Magazines.load(Magazines.key(executor(src)));
        if (m.isEmpty()) return Msg.fail(src.getSender(), "Magazine is empty.");
        Msg.FEEDBACK.info(src, "--- Magazine (" + m.size() + ") ---");
        int i = 1;
        for (MagazineEntry e : m.entries()) Msg.FEEDBACK.info(src, (i++) + ". " + e.describe());
        return m.size();
    }

    private static int magRemove(CommandSourceStack src, int slot) {
        String key = Magazines.key(executor(src));
        Magazine m = Magazines.load(key);
        MagazineEntry e = m.remove(slot);
        if (e == null) return Msg.fail(src.getSender(), "No shot in slot " + slot + "!");
        Magazines.save(key, m);
        return Msg.ok(src.getSender(), "Removed slot " + slot + " (" + e.describe() + ")");
    }

    private static int magClear(CommandSourceStack src) {
        String key = Magazines.key(executor(src));
        Magazine m = Magazines.load(key);
        int n = m.clear();
        Magazines.save(key, m);
        return Msg.ok(src.getSender(), "Magazine cleared (" + n + " shots)");
    }

    private static int magFire(CommandSourceStack src, boolean all) {
        Entity ex = executor(src);
        FireResult r = Magazines.fire(Magazines.key(ex), ex, all);
        if (!r.fired()) return Msg.fail(src.getSender(), r.message());
        Msg.ok(src.getSender(), "Magazine: " + r.message());
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- debug fire

    private static LiteralArgumentBuilder<CommandSourceStack> debugFire() {
        return Commands.literal("fire").then(Commands.argument("weapon", StringArgumentType.word())
                .suggests(OrbitalCommand.options(() -> mod().weapons().ids()))
                .then(Commands.argument("pos", ArgumentTypes.blockPosition())
                        .executes(c -> debug(c, null, ""))
                        .then(Commands.literal("as").then(Commands.argument("entity", ArgumentTypes.entity())
                                .executes(c -> debug(c, entities(c, "entity").get(0), ""))
                                .then(Commands.argument("overrides", StringArgumentType.greedyString())
                                        .executes(c -> debug(c, entities(c, "entity").get(0),
                                                StringArgumentType.getString(c, "overrides"))))))
                        .then(Commands.argument("overrides", StringArgumentType.greedyString())
                                .executes(c -> debug(c, null, StringArgumentType.getString(c, "overrides"))))));
    }

    private static int debug(CommandContext<CommandSourceStack> c, Entity as, String overridesText) throws CommandSyntaxException {
        CommandSender sender = c.getSource().getSender();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(sender, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        Map<String, String> overrides = new LinkedHashMap<>();
        String err = OrbitalCommand.parseOverrides(w, overridesText, overrides);
        if (err != null) return Msg.fail(sender, err);
        Block b = block(c);
        ItemData.Snapshot data = new ItemData.Snapshot();
        Map<String, Object> ov = new LinkedHashMap<>();
        overrides.forEach((k, v) -> ov.put(k.toLowerCase(java.util.Locale.ROOT), v));
        if (!ov.isEmpty()) data.put(ArsenalIds.ITEM_OVERRIDES, ov);
        if (as != null) data.put(WeaponKeys.SUBJECT, as.getUniqueId().toString());
        Entity shooter = as != null ? as : executor(c.getSource());
        var weapons = mod().weapons();
        FireResult r = weapons.fire(w, FireRequest.at(b, shooter, weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(sender, r.message());
        Msg.ok(sender, "Debug fire " + w.id() + " at " + b.getX() + " " + b.getY() + " " + b.getZ()
                + (as != null ? " as " + as.getName() : "") + ": " + r.message());
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- wolf

    private static int wolfSummon(CommandSourceStack src, int amount) {
        Weapon w = mod().weapons().get("wolf");
        var weapons = mod().weapons();
        ItemData.Snapshot data = new ItemData.Snapshot();
        data.put(ArsenalIds.ITEM_OVERRIDES, new LinkedHashMap<>(Map.of("amount", String.valueOf(amount))));
        Location at = src.getLocation();
        FireRequest req = new FireRequest(at.getWorld(), at.getBlockX(), at.getBlockY(), at.getBlockZ(), at.toVector(),
                executor(src), weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND);
        FireResult r = weapons.fire(w, req);
        if (!r.fired()) return Msg.fail(src.getSender(), r.message());
        return Msg.ok(src.getSender(), "Summoning " + amount + " wolves");
    }

    private static int wolfKill(CommandSender sender) {
        int n = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getScoreboardTags().contains(ArsenalIds.WOLF_TAG)) {
                    e.remove();
                    n++;
                }
            }
        }
        mod().getLogger().info("wolf kill: " + n + " wolves removed");
        return Msg.ok(sender, "Eliminated " + n + " Wolves.");
    }

    // ---------------------------------------------------------------- thorns

    private static int thorns(CommandSourceStack src, List<Entity> targets) {
        Weapon w = mod().weapons().get(WeaponKeys.THORNS);
        var weapons = mod().weapons();
        int started = 0;
        for (Entity t : targets) {
            ItemData.Snapshot data = new ItemData.Snapshot();
            data.put(WeaponKeys.SUBJECT, t.getUniqueId().toString());
            FireResult r = weapons.fire(w, FireRequest.at(t.getLocation().getBlock(), executor(src), weapons.settingsFor(w, data),
                    data, FireRequest.Source.COMMAND));
            if (r.fired()) started++;
        }
        return started > 0 ? Msg.ok(src.getSender(), "Thorns machine linked to " + started + " target(s)")
                : Msg.fail(src.getSender(), "No target");
    }

    // ---------------------------------------------------------------- totem of null

    private static LiteralArgumentBuilder<CommandSourceStack> nullTotem(String name) {
        return Commands.literal(name).requires(WeaponCommands::user)
                .then(Commands.literal("list").executes(c -> nullList(c.getSource())))
                .then(Commands.literal("tag").then(Commands.argument("targets", ArgumentTypes.entities())
                        .executes(c -> nullTag(c.getSource(), entities(c, "targets"), true))))
                .then(Commands.literal("untag").then(Commands.argument("targets", ArgumentTypes.entities())
                        .executes(c -> nullTag(c.getSource(), entities(c, "targets"), false))));
    }

    private static ItemStack heldNullTotem(Player p, boolean convert) {
        for (EquipmentSlot h : new EquipmentSlot[] {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            ItemStack s = p.getInventory().getItem(h);
            if (s.getType() != Material.TOTEM_OF_UNDYING) continue;
            String id = ItemData.weaponId(s);
            if (WeaponKeys.NULL_TOTEM.equals(id)) return s;
            if (id == null && convert) {
                ItemData.edit(s, pdc -> {
                    pdc.set(ItemData.key(ArsenalIds.ITEM_WEAPON), PersistentDataType.STRING, WeaponKeys.NULL_TOTEM);
                    pdc.set(ItemData.key(ArsenalIds.ITEM_UUID), PersistentDataType.STRING, UUID.randomUUID().toString());
                });
                s.editMeta(m -> {
                    if (!m.hasDisplayName()) m.displayName(Component.text("Totem of Null"));
                });
                return s;
            }
        }
        return null;
    }

    private static int nullList(CommandSourceStack src) {
        if (!(executor(src) instanceof Player p)) return Msg.fail(src.getSender(), "A player is required to run this command here");
        ItemStack t = heldNullTotem(p, false);
        if (t == null) return Msg.fail(src.getSender(), "Hold a Totem of Null!");
        String tags = mod().state().section(ArsenalState.SECTION_NULL_TOTEMS).getString(ItemData.read(t).getString(ArsenalIds.ITEM_UUID));
        List<UuidList.Entry> l = UuidList.parse(tags);
        if (l.isEmpty()) return Msg.ok(src.getSender(), "No players are tagged to this Totem of Null.");
        Msg.FEEDBACK.info(src, "Tagged to this Totem of Null: " + String.join(", ", l.stream()
                .map(e -> e.name().isEmpty() ? e.id().toString() : e.name()).toList()));
        return l.size();
    }

    private static int nullTag(CommandSourceStack src, List<Entity> targets, boolean add) {
        if (!(executor(src) instanceof Player p)) return Msg.fail(src.getSender(), "A player is required to run this command here");
        ItemStack t = heldNullTotem(p, add);
        if (t == null) return Msg.fail(src.getSender(), "Hold a Totem of Null" + (add ? " or a Totem of Undying" : "") + "!");
        String totem = ItemData.read(t).getString(ArsenalIds.ITEM_UUID);
        var sec = mod().state().section(ArsenalState.SECTION_NULL_TOTEMS);
        String tags = sec.getString(totem, "");
        int changed = 0;
        boolean[] flag = new boolean[1];
        for (Entity e : targets) {
            tags = add ? UuidList.add(tags, e.getUniqueId(), e.getName(), flag) : UuidList.remove(tags, e.getUniqueId(), flag);
            if (flag[0]) changed++;
        }
        sec.set(totem, tags.isEmpty() ? null : tags);
        mod().state().markDirty();
        return Msg.ok(src.getSender(), (add ? "Tagged " : "Untagged ") + changed + " target(s) " + (add ? "to" : "from")
                + " the Totem of Null");
    }

    // ---------------------------------------------------------------- settings extras

    public static void extendSystem(String system, LiteralArgumentBuilder<CommandSourceStack> sys) {
        if (!system.equals("wolf")) return;
        sys.then(Commands.literal("effects")
                .then(Commands.literal("list").executes(c -> {
                    List<WolfEffects.Effect> l = WolfEffects.parse(wolf().getString("effects"));
                    if (l.isEmpty()) return Msg.ok(c.getSource().getSender(), "Wolves get no potion effects.");
                    Msg.FEEDBACK.info(c.getSource(), "--- wolf effects ---");
                    for (WolfEffects.Effect e : l) Msg.FEEDBACK.info(c.getSource(), e.describe());
                    return l.size();
                }))
                .then(Commands.literal("add").then(Commands.argument("effect", ArgumentTypes.namespacedKey())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(Registry.EFFECT.stream()
                                .map(t -> t.getKey().toString()).sorted().toList(), b))
                        .then(Commands.argument("duration", StringArgumentType.word())
                                .suggests((c, b) -> SettingsCommands.suggestMatching(List.of("infinite", "600", "3600"), b))
                                .then(Commands.argument("amplifier", IntegerArgumentType.integer(0, 255))
                                        .then(Commands.argument("hideParticles", BoolArgumentType.bool())
                                                .executes(WeaponCommands::effectAdd))))))
                .then(Commands.literal("remove").then(Commands.argument("effect", ArgumentTypes.namespacedKey())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(WolfEffects.parse(wolf().getString("effects"))
                                .stream().map(WolfEffects.Effect::id).toList(), b))
                        .executes(c -> {
                            String id = c.getArgument("effect", NamespacedKey.class).toString();
                            String next = WolfEffects.remove(wolf().getString("effects"), id);
                            if (next == null) return Msg.fail(c.getSource().getSender(), id + " is not in the wolf effects");
                            wolf().set("effects", next);
                            mod().configFile().save();
                            return Msg.ok(c.getSource().getSender(), "Removed " + id + " from the wolf effects");
                        }))));
    }

    private static Settings wolf() {
        return mod().config().system("wolf");
    }

    private static int effectAdd(CommandContext<CommandSourceStack> c) {
        CommandSender sender = c.getSource().getSender();
        NamespacedKey id = c.getArgument("effect", NamespacedKey.class);
        PotionEffectType type = Registry.EFFECT.get(id);
        if (type == null) return Msg.fail(sender, "Unknown effect " + id);
        int duration;
        try {
            duration = WolfEffects.parseDuration(StringArgumentType.getString(c, "duration"));
        } catch (IllegalArgumentException e) {
            return Msg.fail(sender, e.getMessage());
        }
        WolfEffects.Effect ef = new WolfEffects.Effect(id.toString(), duration, IntegerArgumentType.getInteger(c, "amplifier"),
                BoolArgumentType.getBool(c, "hideParticles"));
        String err = wolf().set("effects", WolfEffects.add(wolf().getString("effects"), ef));
        if (err != null) return Msg.fail(sender, err);
        mod().configFile().save();
        return Msg.ok(sender, "Wolves now get " + ef.describe());
    }
}
