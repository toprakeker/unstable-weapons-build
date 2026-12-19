package com.toprakeker.unstableweapons.command;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.rod.GiveArgs;
import com.toprakeker.unstableweapons.common.rod.PlayerProfile;
import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.rod.RodItems;
import com.toprakeker.unstableweapons.rod.UnstableRodMode;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/**
 * Rod and item management branches of /orbital (rods agent):
 * <pre>
 * give &lt;targets&gt; &lt;type&gt; [variant] [amount] [infinite] [key=value ...]   any weapon; variant baked in; infinite = never breaks
 * give &lt;targets&gt; stasis|stasisTotem [&lt;pos&gt; [amount] [infinite]]  linked coordinates (none: the bobber / totem spot)
 * give &lt;targets&gt; thorns|nullTotem &lt;victims&gt; [amount] [infinite]   linked victims
 * link &lt;type&gt; [variant] | link thorns &lt;victims&gt; | link stasis [&lt;pos&gt;] | link stasisTotem [&lt;pos&gt;]   the held item
 * rods list [&lt;player&gt;] | count | arm &lt;pos&gt; &lt;type&gt; [id] | fire &lt;id&gt; | clear [&lt;player&gt;]   armed Unstable rods
 * settings feedback|displayName &lt;type&gt; [value] | list | reset   personal settings
 * settings preset save|apply|remove &lt;name&gt; | preset list                         personal presets
 * permissions trust &lt;player&gt; | untrust &lt;name&gt; | list          (op only)  trusted non-ops may use /orbital
 * </pre>
 * Items get uses (= the weapon system's "durability" setting or a durability=N override, 1-64) and the giver's
 * personal display name for the type.
 */
public final class RodCommands {

    private RodCommands() {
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

    private static final SuggestionProvider<ServerCommandSource> WEAPONS =
            (c, b) -> SettingsCommands.suggestMatching(mod().weapons().ids(), b);
    private static final SuggestionProvider<ServerCommandSource> GIVE_TAIL =
            (c, b) -> SettingsCommands.suggestMatching(List.of("true", "false", "infinite"), b);

    /** Adds every branch; called from OrbitalCommand.register. */
    public static void register(LiteralArgumentBuilder<ServerCommandSource> root) {
        root.then(give());
        root.then(link());
        root.then(rods());
        root.then(settings());
        root.then(CommandManager.literal("permissions").requires(RodCommands::admin)
                .then(CommandManager.literal("list").executes(c -> trustList(c.getSource())))
                .then(CommandManager.literal("trust").then(CommandManager.argument("player", EntityArgumentType.players())
                        .executes(c -> trust(c.getSource(), EntityArgumentType.getPlayers(c, "player")))))
                .then(CommandManager.literal("untrust").then(CommandManager.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(trustedNames(c.getSource()), b))
                        .executes(c -> untrust(c.getSource(), StringArgumentType.getString(c, "name"))))));
    }

    // ------------------------------------------------------------------ give

    /** Weapon by id, accepting the camelCase / alias spellings of the command literals. */
    static Weapon weapon(String... ids) {
        for (String id : ids) {
            Weapon w = mod().weapons().get(id.toLowerCase(Locale.ROOT));
            if (w != null) return w;
            w = mod().weapons().get(id.replace("_", "").toLowerCase(Locale.ROOT));
            if (w != null) return w;
        }
        return null;
    }

    private static final String[] STASIS_TOTEM = {"stasisTotem", "stasis_totem", "totemStasis", "totem_stasis"};
    private static final String[] NULL_TOTEM = {"nullTotem", "null_totem", "totemOfNull", "totem_of_null"};

    private static LiteralArgumentBuilder<ServerCommandSource> give() {
        var targets = CommandManager.argument("targets", EntityArgumentType.players());
        targets.then(coordsGive("stasis", new String[] {"stasis"}));
        targets.then(coordsGive("stasisTotem", STASIS_TOTEM));
        targets.then(victimsGive("thorns", new String[] {"thorns"}));
        targets.then(victimsGive("nullTotem", NULL_TOTEM));
        targets.then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                .executes(c -> giveWeapon(c, ""))
                .then(CommandManager.argument("args", StringArgumentType.greedyString()).suggests(RodCommands::suggestGiveTail)
                        .executes(c -> giveWeapon(c, StringArgumentType.getString(c, "args")))));
        return CommandManager.literal("give").requires(RodCommands::user).then(targets);
    }

    /** Variants of the typed weapon, then amount / infinite / key= of its system (GiveArgs.suggest). */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestGiveTail(
            CommandContext<ServerCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        Weapon w = weapon(StringArgumentType.getString(c, "weapon"));
        List<String> variants = w == null ? List.of() : WeaponVariants.ids(w.id());
        List<String> keys = new ArrayList<>();
        if (w != null && ArsenalSchemas.SYSTEMS.get(w.info().system()) != null) {
            for (var k : ArsenalSchemas.SYSTEMS.get(w.info().system()).keys()) keys.add(k.path());
        }
        GiveArgs.Suggest s = GiveArgs.suggest(b.getRemaining(), variants, keys);
        var at = b.createOffset(b.getStart() + s.start());
        for (String o : s.options()) at.suggest(o);
        return at.buildFuture();
    }

    /** /orbital give &lt;targets&gt; &lt;weapon&gt; [variant] [amount] [infinite] [key=value ...] */
    private static int giveWeapon(CommandContext<ServerCommandSource> c, String tail) throws CommandSyntaxException {
        ServerCommandSource src = c.getSource();
        String id = StringArgumentType.getString(c, "weapon");
        Weapon w = weapon(id);
        if (w == null) return Msg.fail(src, "Unknown weapon '" + id + "'! Use one of: " + String.join(", ", mod().weapons().ids()));
        GiveArgs args = GiveArgs.parse(tail, w.id(), WeaponVariants.ids(w.id()));
        if (args.error() != null) return Msg.fail(src, args.error());
        return give(c, w.id(), args, d -> { });
    }

    @FunctionalInterface
    private interface Filler {
        Consumer<NbtCompound> make(CommandContext<ServerCommandSource> c) throws CommandSyntaxException;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> coordsGive(String literal, String[] ids) {
        Filler at = c -> coords(c.getSource(), BlockPosArgumentType.getBlockPos(c, "pos"));
        return CommandManager.literal(literal)
                .executes(c -> give(c, ids[0], 1, "", d -> { }, ids))
                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                        .executes(c -> give(c, ids[0], 1, "", at.make(c), ids))
                        .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 64))
                                .executes(c -> give(c, ids[0], IntegerArgumentType.getInteger(c, "amount"), "", at.make(c), ids))
                                .then(CommandManager.argument("rest", StringArgumentType.greedyString()).suggests(GIVE_TAIL)
                                        .executes(c -> give(c, ids[0], IntegerArgumentType.getInteger(c, "amount"),
                                                StringArgumentType.getString(c, "rest"), at.make(c), ids)))));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> victimsGive(String literal, String[] ids) {
        Filler vs = c -> victims(EntityArgumentType.getPlayers(c, "victims"));
        return CommandManager.literal(literal)
                .then(CommandManager.argument("victims", EntityArgumentType.players())
                        .executes(c -> give(c, ids[0], 1, "", vs.make(c), ids))
                        .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 64))
                                .executes(c -> give(c, ids[0], IntegerArgumentType.getInteger(c, "amount"), "", vs.make(c), ids))
                                .then(CommandManager.argument("rest", StringArgumentType.greedyString()).suggests(GIVE_TAIL)
                                        .executes(c -> give(c, ids[0], IntegerArgumentType.getInteger(c, "amount"),
                                                StringArgumentType.getString(c, "rest"), vs.make(c), ids)))));
    }

    static Consumer<NbtCompound> coords(ServerCommandSource src, BlockPos pos) {
        String dim = src.getWorld().getRegistryKey().getValue().toString();
        return d -> {
            d.putInt(ArsenalIds.ITEM_STASIS_X, pos.getX());
            d.putInt(ArsenalIds.ITEM_STASIS_Y, pos.getY());
            d.putInt(ArsenalIds.ITEM_STASIS_Z, pos.getZ());
            d.putString(ArsenalIds.ITEM_STASIS_DIM, dim);
        };
    }

    static Consumer<NbtCompound> victims(Collection<ServerPlayerEntity> players) {
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        for (ServerPlayerEntity p : players) {
            ids.add(p.getUuidAsString());
            names.add(p.getName().getString());
        }
        return d -> {
            d.putString(ArsenalIds.ITEM_TARGETS, String.join(",", ids));
            d.putString(ArsenalIds.ITEM_TARGET_NAMES, String.join(",", names));
        };
    }

    private static int give(CommandContext<ServerCommandSource> c, String weaponId, int amount, String rest,
                            Consumer<NbtCompound> fill, String... aliases) throws CommandSyntaxException {
        GiveArgs tail = GiveArgs.parse(rest);
        return give(c, weaponId, amount, tail, fill, aliases);
    }

    private static int give(CommandContext<ServerCommandSource> c, String weaponId, GiveArgs args, Consumer<NbtCompound> fill)
            throws CommandSyntaxException {
        return give(c, weaponId, args.amount(), args, fill);
    }

    private static int give(CommandContext<ServerCommandSource> c, String weaponId, int amount, GiveArgs args,
                            Consumer<NbtCompound> fill, String... aliases) throws CommandSyntaxException {
        ServerCommandSource src = c.getSource();
        Weapon w = aliases.length > 0 ? weapon(aliases) : weapon(weaponId);
        if (w == null) {
            return Msg.fail(src, "Unknown weapon '" + weaponId + "'! Use one of: " + String.join(", ", mod().weapons().ids()));
        }
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(c, "targets");
        GiveService.Result r = GiveService.give(targets, src.getPlayer(), w, args.variant(), amount, args.infinite(),
                args.overrides(), fill);
        return r.ok() ? Msg.ok(src, r.message()) : Msg.fail(src, r.message());
    }

    /** Uses of a new rod: the weapon system's "durability" setting with the item's overrides (durability=N). */
    static int durability(Weapon w, Map<String, String> overrides) {
        Settings sys = mod().config().system(w.info().system());
        if (sys == null || sys.schema().get("durability") == null) return com.toprakeker.unstableweapons.common.rod.RodUses.DEFAULT;
        return com.toprakeker.unstableweapons.common.rod.RodUses.clamp(sys.withOverrides(overrides).getInt("durability"));
    }

    // ------------------------------------------------------------------ link

    private static LiteralArgumentBuilder<ServerCommandSource> link() {
        return CommandManager.literal("link").requires(RodCommands::user)
                .then(CommandManager.literal("thorns").then(CommandManager.argument("victims", EntityArgumentType.players())
                        .executes(c -> link(c.getSource(), new String[] {"thorns"},
                                victims(EntityArgumentType.getPlayers(c, "victims"))))))
                .then(CommandManager.literal("stasis")
                        .executes(c -> link(c.getSource(), new String[] {"stasis"}, d -> { }))
                        .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                .executes(c -> link(c.getSource(), new String[] {"stasis"},
                                        coords(c.getSource(), BlockPosArgumentType.getBlockPos(c, "pos"))))))
                .then(CommandManager.literal("stasisTotem")
                        .executes(c -> link(c.getSource(), STASIS_TOTEM, d -> { }))
                        .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                .executes(c -> link(c.getSource(), STASIS_TOTEM,
                                        coords(c.getSource(), BlockPosArgumentType.getBlockPos(c, "pos"))))))
                .then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                        .executes(c -> link(c.getSource(), new String[] {StringArgumentType.getString(c, "weapon")}, d -> { }))
                        .then(CommandManager.argument("variant", StringArgumentType.word()).suggests(VARIANTS)
                                .executes(c -> link(c.getSource(), new String[] {StringArgumentType.getString(c, "weapon")}, d -> { },
                                        StringArgumentType.getString(c, "variant")))));
    }

    /** Variants of the weapon typed in the "weapon" argument. */
    static final SuggestionProvider<ServerCommandSource> VARIANTS = (c, b) -> {
        Weapon w = weapon(StringArgumentType.getString(c, "weapon"));
        return SettingsCommands.suggestMatching(w == null ? List.of() : WeaponVariants.ids(w.id()), b);
    };

    private static int link(ServerCommandSource src, String[] ids, Consumer<NbtCompound> fill) throws CommandSyntaxException {
        return link(src, ids, fill, null);
    }

    private static int link(ServerCommandSource src, String[] ids, Consumer<NbtCompound> fill, String variantWord)
            throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        Weapon w = weapon(ids);
        if (w == null) return Msg.fail(src, "Unknown weapon '" + ids[0] + "'! Use one of: " + String.join(", ", mod().weapons().ids()));
        String variant = null;
        if (variantWord != null) {
            variant = WeaponVariants.resolve(WeaponVariants.ids(w.id()), variantWord);
            if (variant == null) return Msg.fail(src, WeaponVariants.unknown(w.id(), variantWord));
        }
        String baked = variant;
        Consumer<NbtCompound> userFill = fill;
        fill = d -> {
            userFill.accept(d);
            if (baked != null) ItemData.putOverrides(d, Map.of(WeaponVariants.key(w.id()), baked));
        };
        ItemStack held = p.getMainHandStack();
        Item base = RodItems.baseItem(w.info());
        if (!held.isOf(base)) return Msg.fail(src, "Hold a " + Registries.ITEM.getId(base).getPath() + " in your main hand!");
        PlayerProfile prof = mod().profiles().of(p);
        int uses = durability(w, Map.of());
        ItemStack fresh = RodItems.create(w, uses, false, null, fill);
        NbtCompound made = ItemData.read(fresh);
        ItemData.edit(held, d -> {
            for (String k : List.copyOf(d.getKeys())) d.remove(k); // a re-link starts clean (new uuid, no old bobber)
            for (String k : made.getKeys()) d.put(k, made.get(k));
        });
        RodItems.applyUses(held, uses, false);
        com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(held, p); // orbitalOwnership
        String name = prof.displayName(w.id());
        if (name != null) held.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name));
        else if (!held.contains(DataComponentTypes.CUSTOM_NAME)) held.set(DataComponentTypes.CUSTOM_NAME, Text.literal(w.info().displayName()));
        RodItems.applyVariant(held, w, variant, name);
        String extra = Nbt.string(made, ArsenalIds.ITEM_TARGET_NAMES).map(s -> " -> " + s)
                .or(() -> Nbt.integer(made, ArsenalIds.ITEM_STASIS_X).map(x -> " -> " + x + " " + Nbt.integer(made, ArsenalIds.ITEM_STASIS_Y, 0)
                        + " " + Nbt.integer(made, ArsenalIds.ITEM_STASIS_Z, 0)))
                .orElse("");
        return Msg.ok(src, "Linked the held item to " + w.id() + (variant == null ? "" : " " + variant) + extra
                + " (" + uses + " use(s))");
    }

    // ------------------------------------------------------------------ armed rods

    private static UnstableRodMode unstable() {
        return (UnstableRodMode) mod().rodModes().get(UnstableRodMode.ID);
    }

    private static LiteralArgumentBuilder<ServerCommandSource> rods() {
        return CommandManager.literal("rods").requires(RodCommands::user)
                .then(CommandManager.literal("list")
                        .executes(c -> list(c.getSource(), admin(c.getSource()) ? null : ownUuid(c.getSource())))
                        .then(CommandManager.argument("player", EntityArgumentType.player()).requires(RodCommands::admin)
                                .executes(c -> list(c.getSource(), EntityArgumentType.getPlayer(c, "player").getUuidAsString()))))
                .then(CommandManager.literal("count").executes(c -> {
                    int n = unstable().book().size();
                    Msg.FEEDBACK.info(c.getSource(), n + " armed rod(s)");
                    return n;
                }))
                .then(CommandManager.literal("arm").requires(RodCommands::admin)
                        .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                .then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                        .executes(c -> arm(c, UUID.randomUUID().toString()))
                                        .then(CommandManager.argument("id", StringArgumentType.word())
                                                .executes(c -> arm(c, StringArgumentType.getString(c, "id")))))))
                .then(CommandManager.literal("fire").requires(RodCommands::admin)
                        .then(CommandManager.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SettingsCommands.suggestMatching(
                                        unstable().book().all().stream().map(ArmedRod::id).toList(), b))
                                .executes(c -> fireId(c.getSource(), StringArgumentType.getString(c, "id")))))
                .then(CommandManager.literal("clear").requires(RodCommands::admin)
                        .executes(c -> clear(c.getSource(), null))
                        .then(CommandManager.argument("player", EntityArgumentType.player())
                                .executes(c -> clear(c.getSource(), EntityArgumentType.getPlayer(c, "player").getUuidAsString()))));
    }

    private static String ownUuid(ServerCommandSource src) {
        ServerPlayerEntity p = src.getPlayer();
        return p == null ? "" : p.getUuidAsString();
    }

    private static int list(ServerCommandSource src, String owner) {
        List<ArmedRod> rods = new ArrayList<>();
        for (ArmedRod r : unstable().book().all()) if (owner == null || owner.equals(r.owner())) rods.add(r);
        Msg.FEEDBACK.info(src, rods.size() + " armed rod(s)");
        for (ArmedRod r : rods) {
            Msg.FEEDBACK.info(src, " " + r.id().substring(0, Math.min(8, r.id().length())) + "  " + r.weapon() + "  "
                    + r.blockX() + " " + (int) Math.floor(r.y()) + " " + r.blockZ() + "  " + r.dim()
                    + (r.ownerName() == null ? "" : "  by " + r.ownerName()) + (r.landed() ? "" : "  (flying)")
                    + (r.hooked() == null ? "" : "  hooked")
                    + (r.hasAim() ? "  aim " + r.aimBlock()[0] + " " + r.aimBlock()[1] + " " + r.aimBlock()[2] : ""));
        }
        return rods.size();
    }

    private static int arm(CommandContext<ServerCommandSource> c, String id) throws CommandSyntaxException {
        ServerCommandSource src = c.getSource();
        Weapon w = weapon(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(src, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        BlockPos pos = BlockPosArgumentType.getBlockPos(c, "pos");
        ArmedRod r = unstable().armVirtual(id, w.id(), src.getWorld(), pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                src.getPlayer());
        return Msg.ok(src, "Armed rod " + r.id() + " (" + w.id() + ") at " + pos.toShortString());
    }

    private static int fireId(ServerCommandSource src, String id) {
        ArmedRod r = unstable().book().get(id);
        if (r == null) {
            for (ArmedRod a : unstable().book().all()) if (a.id().startsWith(id)) r = a;
        }
        if (r == null) return Msg.fail(src, "No armed rod '" + id + "'");
        FireResult res = unstable().fire(r, src.getEntity(), null, null);
        if (!res.fired()) return Msg.fail(src, res.message());
        Msg.ok(src, "Rod " + r.id() + " fired " + r.weapon() + " at " + r.blockX() + " " + (int) Math.floor(r.y()) + " " + r.blockZ());
        return 1;
    }

    private static int clear(ServerCommandSource src, String owner) {
        int n = unstable().clear(owner).size();
        return Msg.ok(src, "Disarmed " + n + " rod(s)") * Math.max(1, n);
    }

    // ------------------------------------------------------------------ personal settings + presets

    private static LiteralArgumentBuilder<ServerCommandSource> settings() {
        LiteralArgumentBuilder<ServerCommandSource> s = CommandManager.literal("settings").requires(RodCommands::user);
        SettingsCommands.attach(s, mod().profiles().schema(), c -> personal(c.getSource()), Msg.FEEDBACK,
                c -> mod().profiles().save(c.getSource().getPlayer()));
        s.then(CommandManager.literal("preset")
                .then(CommandManager.literal("list").executes(c -> presetList(c.getSource())))
                .then(CommandManager.literal("save").then(presetName(false).executes(c -> presetSave(c.getSource(), name(c)))))
                .then(CommandManager.literal("apply").then(presetName(true).executes(c -> presetApply(c.getSource(), name(c)))))
                .then(CommandManager.literal("remove").then(presetName(true).executes(c -> presetRemove(c.getSource(), name(c))))));
        return s;
    }

    private static String name(CommandContext<ServerCommandSource> c) {
        return StringArgumentType.getString(c, "name");
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<ServerCommandSource, String> presetName(boolean existing) {
        var a = CommandManager.argument("name", StringArgumentType.word());
        if (existing) a.suggests((c, b) -> SettingsCommands.suggestMatching(
                mod().profiles().of(c.getSource().getPlayer()).presetNames(), b));
        return a;
    }

    private static Settings personal(ServerCommandSource src) {
        return mod().profiles().of(src.getPlayer()).settings();
    }

    private static int presetList(ServerCommandSource src) throws CommandSyntaxException {
        List<String> names = mod().profiles().of(src.getPlayerOrThrow()).presetNames();
        Msg.FEEDBACK.info(src, names.isEmpty() ? "No presets saved" : "Presets: " + String.join(", ", names));
        return names.size();
    }

    private static int presetSave(ServerCommandSource src, String name) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        Map<String, Map<String, Object>> systems = new LinkedHashMap<>();
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) systems.put(sys, mod().config().system(sys).toMap());
        String err = mod().profiles().of(p).savePreset(name, systems);
        if (err != null) return Msg.fail(src, err);
        mod().profiles().save(p);
        return Msg.ok(src, "Preset '" + name.toLowerCase(Locale.ROOT) + "' saved");
    }

    private static int presetApply(ServerCommandSource src, String name) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        PlayerProfile.Preset preset = mod().profiles().of(p).applyPreset(name);
        if (preset == null) return Msg.fail(src, "No preset '" + name + "'");
        mod().profiles().save(p);
        if (admin(src)) {
            List<String> warnings = new ArrayList<>();
            preset.systems().forEach((sys, values) -> {
                Settings live = mod().config().system(sys);
                if (live != null) warnings.addAll(live.load(values));
            });
            mod().configFile().save();
            for (String w : warnings) Msg.FEEDBACK.info(src, w);
            return Msg.ok(src, "Preset '" + name + "' applied (personal + weapon system settings)");
        }
        return Msg.ok(src, "Preset '" + name + "' applied (personal settings; weapon systems need an op)");
    }

    private static int presetRemove(ServerCommandSource src, String name) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        if (!mod().profiles().of(p).removePreset(name)) return Msg.fail(src, "No preset '" + name + "'");
        mod().profiles().save(p);
        return Msg.ok(src, "Preset '" + name + "' removed");
    }

    // ------------------------------------------------------------------ trust

    private static NbtCompound trustSection(ServerCommandSource src) {
        return ArsenalState.get(src.getServer()).section(ArsenalState.SECTION_TRUST);
    }

    private static List<String> trustedNames(ServerCommandSource src) {
        NbtCompound t = trustSection(src);
        List<String> out = new ArrayList<>();
        for (String k : t.getKeys()) out.add(Nbt.string(t, k, k));
        return out;
    }

    private static int trustList(ServerCommandSource src) {
        List<String> names = trustedNames(src);
        Msg.FEEDBACK.info(src, names.isEmpty() ? "No trusted players" : "Trusted: " + String.join(", ", names));
        return names.size();
    }

    private static int trust(ServerCommandSource src, Collection<ServerPlayerEntity> players) {
        NbtCompound t = trustSection(src);
        for (ServerPlayerEntity p : players) {
            t.putString(p.getUuidAsString(), p.getName().getString());
            src.getServer().getCommandManager().sendCommandTree(p);
        }
        ArsenalState.get(src.getServer()).markDirty();
        return Msg.ok(src, "Trusted " + players.stream().map(p -> p.getName().getString()).toList()
                + ": they can use /orbital (not permissions, not /oconfig)");
    }

    private static int untrust(ServerCommandSource src, String name) {
        NbtCompound t = trustSection(src);
        String hit = null;
        for (String k : t.getKeys()) {
            if (k.equalsIgnoreCase(name) || Nbt.string(t, k, "").equalsIgnoreCase(name)) hit = k;
        }
        if (hit == null) return Msg.fail(src, name + " is not trusted");
        t.remove(hit);
        ArsenalState.get(src.getServer()).markDirty();
        try {
            ServerPlayerEntity p = src.getServer().getPlayerManager().getPlayer(UUID.fromString(hit));
            if (p != null) src.getServer().getCommandManager().sendCommandTree(p);
        } catch (IllegalArgumentException ignored) {
            // not a uuid key
        }
        return Msg.ok(src, "Untrusted " + name);
    }
}
