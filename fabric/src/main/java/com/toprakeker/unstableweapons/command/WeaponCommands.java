package com.toprakeker.unstableweapons.command;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeapons;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * /orbital branches of the weapons agent (one line in OrbitalCommand#register):
 * <pre>
 * strike magazine add &lt;pos&gt; &lt;weapon&gt; | list | remove slot &lt;n&gt; | all (clear) | clear
 *                 | fire all | fire sequence | sequence kill            (trusted)
 * debug fire &lt;weapon&gt; &lt;pos&gt; [as &lt;entity&gt;] [key=value ...]          (op; console / command blocks)
 * wolf summon &lt;amount&gt; | wolf kill                                   (op)
 * thorns &lt;targets&gt; | thorns stop                                    (op)
 * nullTotem list | tag &lt;targets&gt; | untag &lt;targets&gt;                 (trusted, held totem)
 * settings systems wolf effects list | add &lt;effect&gt; &lt;ticks|infinite&gt; &lt;amplifier&gt; &lt;hideParticles&gt; | remove &lt;effect&gt;
 * </pre>
 */
public final class WeaponCommands {

    private WeaponCommands() {
    }

    private static UnstableWeapons mod() {
        return UnstableWeapons.get();
    }

    private static boolean admin(ServerCommandSource s) {
        return Permissions.isAdmin(s);
    }

    private static boolean user(ServerCommandSource s) {
        return mod().permissions().canUse(s);
    }

    public static void register(LiteralArgumentBuilder<ServerCommandSource> root) {
        root.then(CommandManager.literal("strike").requires(WeaponCommands::user).then(magazine()));
        root.then(CommandManager.literal("debug").requires(WeaponCommands::admin).then(debugFire()));
        root.then(CommandManager.literal("wolf").requires(WeaponCommands::admin)
                .then(CommandManager.literal("summon").then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 500))
                        .executes(c -> wolfSummon(c.getSource(), IntegerArgumentType.getInteger(c, "amount")))))
                .then(CommandManager.literal("kill").executes(c -> wolfKill(c.getSource()))));
        root.then(CommandManager.literal("thorns").requires(WeaponCommands::admin)
                .then(CommandManager.literal("stop").executes(c ->
                        Msg.ok(c.getSource(), "Stopped " + ThornsMachines.stopAll() + " thorns machine(s)")))
                .then(CommandManager.argument("targets", EntityArgumentType.entities())
                        .executes(c -> thorns(c.getSource(), EntityArgumentType.getEntities(c, "targets")))));
        root.then(nullTotem("nullTotem"));
        root.then(nullTotem("nulltotem"));
    }

    // ---------------------------------------------------------------- magazine

    private static LiteralArgumentBuilder<ServerCommandSource> magazine() {
        return CommandManager.literal("magazine")
                .then(CommandManager.literal("add").then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                        .then(CommandManager.argument("weapon", StringArgumentType.word())
                                .suggests(OrbitalCommand.options(() -> mod().weapons().ids().stream()
                                        .filter(id -> !id.equals(WeaponKeys.MAGAZINE)).toList()))
                                .executes(c -> magAdd(c, BlockPosArgumentType.getBlockPos(c, "pos"))))))
                .then(CommandManager.literal("list").executes(c -> magList(c.getSource())))
                .then(CommandManager.literal("remove").then(CommandManager.literal("slot")
                        .then(CommandManager.argument("slot", IntegerArgumentType.integer(1))
                                .executes(c -> magRemove(c.getSource(), IntegerArgumentType.getInteger(c, "slot"))))))
                .then(CommandManager.literal("all").executes(c -> magClear(c.getSource())))
                .then(CommandManager.literal("clear").executes(c -> magClear(c.getSource())))
                .then(CommandManager.literal("fire")
                        .then(CommandManager.literal("all").executes(c -> magFire(c.getSource(), true)))
                        .then(CommandManager.literal("sequence").executes(c -> magFire(c.getSource(), false))))
                .then(CommandManager.literal("sequence").then(CommandManager.literal("kill").executes(c -> {
                    int n = Magazines.kill(Magazines.key(c.getSource().getEntity()));
                    return n > 0 ? Msg.ok(c.getSource(), "Sequence killed (" + n + ")") : Msg.fail(c.getSource(), "No sequence is firing.");
                })));
    }

    private static int magAdd(CommandContext<ServerCommandSource> c, BlockPos pos) {
        ServerCommandSource src = c.getSource();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null || w.id().equals(WeaponKeys.MAGAZINE)) return Msg.fail(src, "Unknown weapon! Use one of: "
                + String.join(", ", mod().weapons().ids()));
        String key = Magazines.key(src.getEntity());
        Magazine m = Magazines.load(src.getServer(), key);
        int slot = m.add(new MagazineEntry(src.getWorld().getRegistryKey().getValue().toString(), pos.getX(), pos.getY(), pos.getZ(), w.id()));
        if (slot < 0) return Msg.fail(src, "Magazine is full!");
        Magazines.save(src.getServer(), key, m);
        return Msg.ok(src, "Loaded " + w.id() + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " into slot " + slot);
    }

    private static int magList(ServerCommandSource src) {
        Magazine m = Magazines.load(src.getServer(), Magazines.key(src.getEntity()));
        if (m.isEmpty()) return Msg.fail(src, "Magazine is empty.");
        Msg.FEEDBACK.info(src, "--- Magazine (" + m.size() + ") ---");
        int i = 1;
        for (MagazineEntry e : m.entries()) Msg.FEEDBACK.info(src, (i++) + ". " + e.describe());
        return m.size();
    }

    private static int magRemove(ServerCommandSource src, int slot) {
        String key = Magazines.key(src.getEntity());
        Magazine m = Magazines.load(src.getServer(), key);
        MagazineEntry e = m.remove(slot);
        if (e == null) return Msg.fail(src, "No shot in slot " + slot + "!");
        Magazines.save(src.getServer(), key, m);
        return Msg.ok(src, "Removed slot " + slot + " (" + e.describe() + ")");
    }

    private static int magClear(ServerCommandSource src) {
        String key = Magazines.key(src.getEntity());
        Magazine m = Magazines.load(src.getServer(), key);
        int n = m.clear();
        Magazines.save(src.getServer(), key, m);
        return Msg.ok(src, "Magazine cleared (" + n + " shots)");
    }

    private static int magFire(ServerCommandSource src, boolean all) {
        FireResult r = Magazines.fire(src.getServer(), Magazines.key(src.getEntity()), src.getEntity(), all);
        if (!r.fired()) return Msg.fail(src, r.message());
        Msg.ok(src, "Magazine: " + r.message());
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- debug fire

    private static LiteralArgumentBuilder<ServerCommandSource> debugFire() {
        return CommandManager.literal("fire").then(CommandManager.argument("weapon", StringArgumentType.word())
                .suggests(OrbitalCommand.options(() -> mod().weapons().ids()))
                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                        .executes(c -> debug(c, null, ""))
                        .then(CommandManager.literal("as").then(CommandManager.argument("entity", EntityArgumentType.entity())
                                .executes(c -> debug(c, EntityArgumentType.getEntity(c, "entity"), ""))
                                .then(CommandManager.argument("overrides", StringArgumentType.greedyString())
                                        .executes(c -> debug(c, EntityArgumentType.getEntity(c, "entity"),
                                                StringArgumentType.getString(c, "overrides"))))))
                        .then(CommandManager.argument("overrides", StringArgumentType.greedyString())
                                .executes(c -> debug(c, null, StringArgumentType.getString(c, "overrides"))))));
    }

    /**
     * Fires any weapon without an item: at &lt;pos&gt;, with the system settings plus key=value overrides. {@code as}
     * names the entity the weapon acts on (stasis / stasisTotem teleport it, mafia / nullTotem void it, thorns
     * hurts it, magazine fires its magazine) and is also the shooter.
     */
    private static int debug(CommandContext<ServerCommandSource> c, Entity as, String overridesText) throws CommandSyntaxException {
        ServerCommandSource src = c.getSource();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(src, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        Map<String, String> overrides = new LinkedHashMap<>();
        String err = OrbitalCommand.parseOverrides(w, overridesText, overrides);
        if (err != null) return Msg.fail(src, err);
        BlockPos pos = BlockPosArgumentType.getBlockPos(c, "pos");
        NbtCompound data = new NbtCompound();
        ItemData.putOverrides(data, overrides);
        if (as != null) data.putString(WeaponKeys.SUBJECT, as.getUuidAsString());
        Entity shooter = as != null ? as : src.getEntity();
        ServerWorld world = as != null && w.id().equals("stasis") ? src.getWorld() : src.getWorld();
        var weapons = mod().weapons();
        FireResult r = weapons.fire(w, new FireRequest(world, pos, FireRequest.topCentre(pos), shooter,
                weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(src, r.message());
        Msg.ok(src, "Debug fire " + w.id() + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                + (as != null ? " as " + as.getName().getString() : "") + ": " + r.message());
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- wolf

    private static int wolfSummon(ServerCommandSource src, int amount) {
        Weapon w = mod().weapons().get("wolf");
        var weapons = mod().weapons();
        NbtCompound data = new NbtCompound();
        ItemData.putOverrides(data, Map.of("amount", String.valueOf(amount)));
        BlockPos block = BlockPos.ofFloored(src.getPosition());
        FireResult r = weapons.fire(w, new FireRequest(src.getWorld(), block, src.getPosition(), src.getEntity(),
                weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(src, r.message());
        return Msg.ok(src, "Summoning " + amount + " wolves");
    }

    private static int wolfKill(ServerCommandSource src) {
        int n = 0;
        for (ServerWorld world : src.getServer().getWorlds()) {
            List<Entity> wolves = new ArrayList<>();
            for (Entity e : world.iterateEntities()) if (e.getCommandTags().contains(ArsenalIds.WOLF_TAG)) wolves.add(e);
            for (Entity e : wolves) e.discard();
            n += wolves.size();
        }
        UnstableWeapons.LOG.info("wolf kill: {} wolves removed", n);
        return Msg.ok(src, "Eliminated " + n + " Wolves.");
    }

    // ---------------------------------------------------------------- thorns

    private static int thorns(ServerCommandSource src, Collection<? extends Entity> targets) {
        Weapon w = mod().weapons().get(WeaponKeys.THORNS);
        var weapons = mod().weapons();
        int started = 0;
        for (Entity t : targets) {
            NbtCompound data = new NbtCompound();
            data.putString(WeaponKeys.SUBJECT, t.getUuidAsString());
            BlockPos at = t.getBlockPos();
            FireResult r = weapons.fire(w, new FireRequest((ServerWorld) t.getEntityWorld(), at, t.getEntityPos(),
                    src.getEntity(), weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND));
            if (r.fired()) started++;
        }
        return started > 0 ? Msg.ok(src, "Thorns machine linked to " + started + " target(s)") : Msg.fail(src, "No target");
    }

    // ---------------------------------------------------------------- totem of null

    private static LiteralArgumentBuilder<ServerCommandSource> nullTotem(String name) {
        return CommandManager.literal(name).requires(WeaponCommands::user)
                .then(CommandManager.literal("list").executes(c -> nullList(c.getSource())))
                .then(CommandManager.literal("tag").then(CommandManager.argument("targets", EntityArgumentType.entities())
                        .executes(c -> nullTag(c.getSource(), EntityArgumentType.getEntities(c, "targets"), true))))
                .then(CommandManager.literal("untag").then(CommandManager.argument("targets", EntityArgumentType.entities())
                        .executes(c -> nullTag(c.getSource(), EntityArgumentType.getEntities(c, "targets"), false))));
    }

    /** The held Totem of Null (a plain held totem becomes one). */
    private static ItemStack heldNullTotem(ServerPlayerEntity p, boolean convert) {
        for (Hand h : Hand.values()) {
            ItemStack s = p.getStackInHand(h);
            if (!s.isOf(Items.TOTEM_OF_UNDYING)) continue;
            String id = ItemData.weaponId(s);
            if (WeaponKeys.NULL_TOTEM.equals(id)) return s;
            if (id == null && convert) {
                ItemData.edit(s, d -> {
                    d.putString(ArsenalIds.ITEM_WEAPON, WeaponKeys.NULL_TOTEM);
                    d.putString(ArsenalIds.ITEM_UUID, java.util.UUID.randomUUID().toString());
                });
                if (!s.contains(DataComponentTypes.CUSTOM_NAME)) s.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Totem of Null"));
                return s;
            }
        }
        return null;
    }

    private static int nullList(ServerCommandSource src) throws CommandSyntaxException {
        ItemStack t = heldNullTotem(src.getPlayerOrThrow(), false);
        if (t == null) return Msg.fail(src, "Hold a Totem of Null!");
        String tags = Nbt.string(ArsenalState.get(src.getServer()).section(ArsenalState.SECTION_NULL_TOTEMS),
                ItemData.uuid(ItemData.read(t))).orElse("");
        List<UuidList.Entry> l = UuidList.parse(tags);
        if (l.isEmpty()) return Msg.ok(src, "No players are tagged to this Totem of Null.");
        Msg.FEEDBACK.info(src, "Tagged to this Totem of Null: " + String.join(", ", l.stream()
                .map(e -> e.name().isEmpty() ? e.id().toString() : e.name()).toList()));
        return l.size();
    }

    private static int nullTag(ServerCommandSource src, Collection<? extends Entity> targets, boolean add) throws CommandSyntaxException {
        ItemStack t = heldNullTotem(src.getPlayerOrThrow(), add);
        if (t == null) return Msg.fail(src, "Hold a Totem of Null" + (add ? " or a Totem of Undying" : "") + "!");
        String totem = ItemData.uuid(ItemData.read(t));
        ArsenalState st = ArsenalState.get(src.getServer());
        NbtCompound sec = st.section(ArsenalState.SECTION_NULL_TOTEMS);
        String tags = Nbt.string(sec, totem).orElse("");
        int changed = 0;
        boolean[] flag = new boolean[1];
        for (Entity e : targets) {
            tags = add ? UuidList.add(tags, e.getUuid(), e.getName().getString(), flag) : UuidList.remove(tags, e.getUuid(), flag);
            if (flag[0]) changed++;
        }
        if (tags.isEmpty()) sec.remove(totem);
        else sec.putString(totem, tags);
        st.markDirty();
        return Msg.ok(src, (add ? "Tagged " : "Untagged ") + changed + " target(s) " + (add ? "to" : "from") + " the Totem of Null");
    }

    // ---------------------------------------------------------------- settings extras

    /** Extra sub-commands under /orbital settings systems &lt;system&gt; (merged into the generated tree). */
    public static void extendSystem(String system, LiteralArgumentBuilder<ServerCommandSource> sys) {
        if (!system.equals("wolf")) return;
        sys.then(CommandManager.literal("effects")
                .then(CommandManager.literal("list").executes(c -> {
                    List<WolfEffects.Effect> l = WolfEffects.parse(wolf().getString("effects"));
                    if (l.isEmpty()) return Msg.ok(c.getSource(), "Wolves get no potion effects.");
                    Msg.FEEDBACK.info(c.getSource(), "--- wolf effects ---");
                    for (WolfEffects.Effect e : l) Msg.FEEDBACK.info(c.getSource(), e.describe());
                    return l.size();
                }))
                .then(CommandManager.literal("add").then(CommandManager.argument("effect", IdentifierArgumentType.identifier())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(Registries.STATUS_EFFECT.getIds().stream()
                                .map(Identifier::toString).sorted().toList(), b))
                        .then(CommandManager.argument("duration", StringArgumentType.word())
                                .suggests((c, b) -> SettingsCommands.suggestMatching(List.of("infinite", "600", "3600"), b))
                                .then(CommandManager.argument("amplifier", IntegerArgumentType.integer(0, 255))
                                        .then(CommandManager.argument("hideParticles", BoolArgumentType.bool())
                                                .executes(WeaponCommands::effectAdd))))))
                .then(CommandManager.literal("remove").then(CommandManager.argument("effect", IdentifierArgumentType.identifier())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(WolfEffects.parse(wolf().getString("effects"))
                                .stream().map(WolfEffects.Effect::id).toList(), b))
                        .executes(c -> {
                            String id = IdentifierArgumentType.getIdentifier(c, "effect").toString();
                            String next = WolfEffects.remove(wolf().getString("effects"), id);
                            if (next == null) return Msg.fail(c.getSource(), id + " is not in the wolf effects");
                            wolf().set("effects", next);
                            mod().configFile().save();
                            return Msg.ok(c.getSource(), "Removed " + id + " from the wolf effects");
                        }))));
    }

    private static Settings wolf() {
        return mod().config().system("wolf");
    }

    private static int effectAdd(CommandContext<ServerCommandSource> c) {
        Identifier id = IdentifierArgumentType.getIdentifier(c, "effect");
        if (!Registries.STATUS_EFFECT.containsId(id)) return Msg.fail(c.getSource(), "Unknown effect " + id);
        int duration;
        try {
            duration = WolfEffects.parseDuration(StringArgumentType.getString(c, "duration"));
        } catch (IllegalArgumentException e) {
            return Msg.fail(c.getSource(), e.getMessage());
        }
        WolfEffects.Effect ef = new WolfEffects.Effect(id.toString(), duration, IntegerArgumentType.getInteger(c, "amplifier"),
                BoolArgumentType.getBool(c, "hideParticles"));
        String err = wolf().set("effects", WolfEffects.add(wolf().getString("effects"), ef));
        if (err != null) return Msg.fail(c.getSource(), err);
        mod().configFile().save();
        return Msg.ok(c.getSource(), "Wolves now get " + ef.describe());
    }
}
