package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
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
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.BlockPositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.math.BlockPosition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Rod and item management branches of /orbital on Paper (rods agent); same grammar as the Fabric RodCommands:
 * give (any type, stasis|stasisTotem [pos], thorns|nullTotem &lt;victims&gt;, [amount] [infinite] [key=value ...]),
 * link, rods list|count|arm|fire|clear, personal settings (feedback, displayName, list, reset),
 * settings preset save|apply|remove|list, permissions trust|untrust|list (op only).
 */
public final class RodCommands {

    private RodCommands() {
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

    private static Player player(CommandSourceStack src) {
        return src.getExecutor() instanceof Player p ? p : src.getSender() instanceof Player p2 ? p2 : null;
    }

    private static final SuggestionProvider<CommandSourceStack> WEAPONS =
            (c, b) -> SettingsCommands.suggestMatching(mod().weapons().ids(), b);
    private static final SuggestionProvider<CommandSourceStack> GIVE_TAIL =
            (c, b) -> SettingsCommands.suggestMatching(List.of("true", "false", "infinite"), b);

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(give());
        root.then(link());
        root.then(rods());
        root.then(settings());
        root.then(Commands.literal("permissions").requires(RodCommands::admin)
                .then(Commands.literal("list").executes(c -> trustList(c.getSource())))
                .then(Commands.literal("trust").then(Commands.argument("player", ArgumentTypes.players())
                        .executes(c -> trust(c.getSource(), players(c, "player")))))
                .then(Commands.literal("untrust").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(trustedNames(), b))
                        .executes(c -> untrust(c.getSource(), StringArgumentType.getString(c, "name"))))));
    }

    private static List<Player> players(CommandContext<CommandSourceStack> c, String arg) throws CommandSyntaxException {
        return c.getArgument(arg, PlayerSelectorArgumentResolver.class).resolve(c.getSource());
    }

    private static BlockPosition pos(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return c.getArgument("pos", BlockPositionResolver.class).resolve(c.getSource());
    }

    // ------------------------------------------------------------------ give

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

    @FunctionalInterface
    private interface Filler {
        Consumer<PersistentDataContainer> make(CommandContext<CommandSourceStack> c) throws CommandSyntaxException;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> give() {
        var targets = Commands.argument("targets", ArgumentTypes.players());
        targets.then(coordsGive("stasis", new String[] {"stasis"}));
        targets.then(coordsGive("stasisTotem", STASIS_TOTEM));
        targets.then(victimsGive("thorns", new String[] {"thorns"}));
        targets.then(victimsGive("nullTotem", NULL_TOTEM));
        targets.then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                .executes(c -> giveWeapon(c, ""))
                .then(Commands.argument("args", StringArgumentType.greedyString()).suggests(RodCommands::suggestGiveTail)
                        .executes(c -> giveWeapon(c, StringArgumentType.getString(c, "args")))));
        return Commands.literal("give").requires(RodCommands::user).then(targets);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> tail(java.util.function.Function<CommandContext<CommandSourceStack>, String> weapon,
                                                               Filler fill, String... aliases) {
        return Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                .executes(c -> give(c, weapon.apply(c), IntegerArgumentType.getInteger(c, "amount"), "", fill.make(c), aliases))
                .then(Commands.argument("rest", StringArgumentType.greedyString()).suggests(GIVE_TAIL)
                        .executes(c -> give(c, weapon.apply(c), IntegerArgumentType.getInteger(c, "amount"),
                                StringArgumentType.getString(c, "rest"), fill.make(c), aliases)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> coordsGive(String literal, String[] ids) {
        Filler at = c -> coords(c.getSource(), pos(c));
        return Commands.literal(literal)
                .executes(c -> give(c, ids[0], 1, "", d -> { }, ids))
                .then(Commands.argument("pos", ArgumentTypes.blockPosition())
                        .executes(c -> give(c, ids[0], 1, "", at.make(c), ids))
                        .then(tail(c -> ids[0], at, ids)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> victimsGive(String literal, String[] ids) {
        Filler vs = c -> victims(players(c, "victims"));
        return Commands.literal(literal)
                .then(Commands.argument("victims", ArgumentTypes.players())
                        .executes(c -> give(c, ids[0], 1, "", vs.make(c), ids))
                        .then(tail(c -> ids[0], vs, ids)));
    }

    static Consumer<PersistentDataContainer> coords(CommandSourceStack src, BlockPosition pos) {
        World w = src.getLocation().getWorld();
        String dim = w == null ? "minecraft:overworld" : w.getKey().toString();
        return pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_X), PersistentDataType.INTEGER, pos.blockX());
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_Y), PersistentDataType.INTEGER, pos.blockY());
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_Z), PersistentDataType.INTEGER, pos.blockZ());
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_DIM), PersistentDataType.STRING, dim);
        };
    }

    static Consumer<PersistentDataContainer> victims(List<Player> players) {
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        for (Player p : players) {
            ids.add(p.getUniqueId().toString());
            names.add(p.getName());
        }
        return pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_TARGETS), PersistentDataType.STRING, String.join(",", ids));
            pdc.set(ItemData.key(ArsenalIds.ITEM_TARGET_NAMES), PersistentDataType.STRING, String.join(",", names));
        };
    }

    private static int give(CommandContext<CommandSourceStack> c, String weaponId, int amount, String rest,
                            Consumer<PersistentDataContainer> fill, String... aliases) throws CommandSyntaxException {
        GiveArgs tail = GiveArgs.parse(rest);
        return give(c, weaponId, amount, tail, fill, aliases);
    }

    private static int give(CommandContext<CommandSourceStack> c, String weaponId, int amount, GiveArgs args,
                            Consumer<PersistentDataContainer> fill, String... aliases) throws CommandSyntaxException {
        CommandSender sender = c.getSource().getSender();
        Weapon w = aliases.length > 0 ? weapon(aliases) : weapon(weaponId);
        if (w == null) return Msg.fail(sender, "Unknown weapon '" + weaponId + "'! Use one of: " + String.join(", ", mod().weapons().ids()));
        List<Player> targets = players(c, "targets");
        GiveService.Result r = GiveService.give(targets, player(c.getSource()), w, args.variant(), amount, args.infinite(),
                args.overrides(), fill);
        return r.ok() ? Msg.ok(sender, r.message()) : Msg.fail(sender, r.message());
    }

    /** Variants of the typed weapon, then amount / infinite / key= of its system (GiveArgs.suggest). */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestGiveTail(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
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
    private static int giveWeapon(CommandContext<CommandSourceStack> c, String tail) throws CommandSyntaxException {
        CommandSender sender = c.getSource().getSender();
        String id = StringArgumentType.getString(c, "weapon");
        Weapon w = weapon(id);
        if (w == null) return Msg.fail(sender, "Unknown weapon '" + id + "'! Use one of: " + String.join(", ", mod().weapons().ids()));
        GiveArgs args = GiveArgs.parse(tail, w.id(), WeaponVariants.ids(w.id()));
        if (args.error() != null) return Msg.fail(sender, args.error());
        return give(c, w.id(), args.amount(), args, d -> { });
    }

    /** Variants of the weapon typed in the "weapon" argument. */
    static final SuggestionProvider<CommandSourceStack> VARIANTS = (c, b) -> {
        Weapon w = weapon(StringArgumentType.getString(c, "weapon"));
        return SettingsCommands.suggestMatching(w == null ? List.of() : WeaponVariants.ids(w.id()), b);
    };

    /** Uses of a new rod: the weapon system's "durability" setting with the item's overrides (durability=N). */
    static int durability(Weapon w, Map<String, String> overrides) {
        Settings sys = mod().config().system(w.info().system());
        if (sys == null || sys.schema().get("durability") == null) return com.toprakeker.unstableweapons.common.rod.RodUses.DEFAULT;
        return com.toprakeker.unstableweapons.common.rod.RodUses.clamp(sys.withOverrides(overrides).getInt("durability"));
    }

    // ------------------------------------------------------------------ link

    private static LiteralArgumentBuilder<CommandSourceStack> link() {
        return Commands.literal("link").requires(RodCommands::user)
                .then(Commands.literal("thorns").then(Commands.argument("victims", ArgumentTypes.players())
                        .executes(c -> link(c.getSource(), new String[] {"thorns"}, victims(players(c, "victims"))))))
                .then(Commands.literal("stasis")
                        .executes(c -> link(c.getSource(), new String[] {"stasis"}, d -> { }))
                        .then(Commands.argument("pos", ArgumentTypes.blockPosition())
                                .executes(c -> link(c.getSource(), new String[] {"stasis"}, coords(c.getSource(), pos(c))))))
                .then(Commands.literal("stasisTotem")
                        .executes(c -> link(c.getSource(), STASIS_TOTEM, d -> { }))
                        .then(Commands.argument("pos", ArgumentTypes.blockPosition())
                                .executes(c -> link(c.getSource(), STASIS_TOTEM, coords(c.getSource(), pos(c))))))
                .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                        .executes(c -> link(c.getSource(), new String[] {StringArgumentType.getString(c, "weapon")}, d -> { }))
                        .then(Commands.argument("variant", StringArgumentType.word()).suggests(VARIANTS)
                                .executes(c -> link(c.getSource(), new String[] {StringArgumentType.getString(c, "weapon")}, d -> { },
                                        StringArgumentType.getString(c, "variant")))));
    }

    private static int link(CommandSourceStack src, String[] ids, Consumer<PersistentDataContainer> fill) {
        return link(src, ids, fill, null);
    }

    private static int link(CommandSourceStack src, String[] ids, Consumer<PersistentDataContainer> fill, String variantWord) {
        CommandSender sender = src.getSender();
        Player p = player(src);
        if (p == null) return Msg.fail(sender, "A player is required to run this command here");
        Weapon w = weapon(ids);
        if (w == null) return Msg.fail(sender, "Unknown weapon '" + ids[0] + "'! Use one of: " + String.join(", ", mod().weapons().ids()));
        String variant = null;
        if (variantWord != null) {
            variant = WeaponVariants.resolve(WeaponVariants.ids(w.id()), variantWord);
            if (variant == null) return Msg.fail(sender, WeaponVariants.unknown(w.id(), variantWord));
        }
        String baked = variant;
        Consumer<PersistentDataContainer> userFill = fill;
        fill = pdc -> {
            userFill.accept(pdc);
            if (baked != null) ItemData.putOverrides(pdc, Map.of(WeaponVariants.key(w.id()), baked));
        };
        ItemStack held = p.getInventory().getItemInMainHand();
        Material base = RodItems.baseItem(w.info());
        if (held.getType() != base) return Msg.fail(sender, "Hold a " + base.getKey().getKey() + " in your main hand!");
        PlayerProfile prof = mod().profiles().of(p);
        int uses = durability(w, Map.of());
        String ns = mod().getName().toLowerCase(Locale.ROOT);
        ItemStack fresh = RodItems.create(w, uses, false, null, fill);
        held.editMeta(meta -> {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            for (NamespacedKey k : List.copyOf(pdc.getKeys())) if (k.getNamespace().equals(ns)) pdc.remove(k);
            fresh.getItemMeta().getPersistentDataContainer().copyTo(pdc, true);
        });
        RodItems.applyUses(held, uses, false);
        com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(held, p); // orbitalOwnership
        String name = prof.displayName(w.id());
        held.editMeta(m -> {
            if (name != null) m.displayName(Component.text(name).decoration(TextDecoration.ITALIC, true).color(NamedTextColor.WHITE));
            else if (!m.hasDisplayName()) m.displayName(Component.text(w.info().displayName()));
        });
        RodItems.applyVariant(held, w, variant, name);
        p.getInventory().setItemInMainHand(held);
        ItemData.Snapshot made = ItemData.read(held);
        String extra = made.getString(ArsenalIds.ITEM_TARGET_NAMES) != null ? " -> " + made.getString(ArsenalIds.ITEM_TARGET_NAMES)
                : made.getString(ArsenalIds.ITEM_STASIS_X) != null ? " -> " + made.getString(ArsenalIds.ITEM_STASIS_X) + " "
                + made.getString(ArsenalIds.ITEM_STASIS_Y) + " " + made.getString(ArsenalIds.ITEM_STASIS_Z) : "";
        return Msg.ok(sender, "Linked the held item to " + w.id() + (variant == null ? "" : " " + variant) + extra
                + " (" + uses + " use(s))");
    }

    // ------------------------------------------------------------------ armed rods

    private static UnstableRodMode unstable() {
        return (UnstableRodMode) mod().rodModes().get(UnstableRodMode.ID);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> rods() {
        return Commands.literal("rods").requires(RodCommands::user)
                .then(Commands.literal("list")
                        .executes(c -> list(c.getSource(), admin(c.getSource()) ? null : ownUuid(c.getSource())))
                        .then(Commands.argument("player", ArgumentTypes.player()).requires(RodCommands::admin)
                                .executes(c -> list(c.getSource(), players(c, "player").get(0).getUniqueId().toString()))))
                .then(Commands.literal("count").executes(c -> {
                    int n = unstable().book().size();
                    Msg.FEEDBACK.info(c.getSource(), n + " armed rod(s)");
                    return n;
                }))
                .then(Commands.literal("arm").requires(RodCommands::admin)
                        .then(Commands.argument("pos", ArgumentTypes.blockPosition())
                                .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                        .executes(c -> arm(c, UUID.randomUUID().toString()))
                                        .then(Commands.argument("id", StringArgumentType.word())
                                                .executes(c -> arm(c, StringArgumentType.getString(c, "id")))))))
                .then(Commands.literal("fire").requires(RodCommands::admin)
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SettingsCommands.suggestMatching(
                                        unstable().book().all().stream().map(ArmedRod::id).toList(), b))
                                .executes(c -> fireId(c.getSource(), StringArgumentType.getString(c, "id")))))
                .then(Commands.literal("clear").requires(RodCommands::admin)
                        .executes(c -> clear(c.getSource(), null))
                        .then(Commands.argument("player", ArgumentTypes.player())
                                .executes(c -> clear(c.getSource(), players(c, "player").get(0).getUniqueId().toString()))));
    }

    private static String ownUuid(CommandSourceStack src) {
        Player p = player(src);
        return p == null ? "" : p.getUniqueId().toString();
    }

    private static int list(CommandSourceStack src, String owner) {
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

    private static int arm(CommandContext<CommandSourceStack> c, String id) throws CommandSyntaxException {
        CommandSender sender = c.getSource().getSender();
        Weapon w = weapon(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(sender, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        BlockPosition pos = pos(c);
        World world = c.getSource().getLocation().getWorld();
        ArmedRod r = unstable().armVirtual(id, w.id(), world, pos.blockX() + 0.5, pos.blockY() + 1.0, pos.blockZ() + 0.5,
                player(c.getSource()));
        return Msg.ok(sender, "Armed rod " + r.id() + " (" + w.id() + ") at " + pos.blockX() + " " + pos.blockY() + " " + pos.blockZ());
    }

    private static int fireId(CommandSourceStack src, String id) {
        ArmedRod r = unstable().book().get(id);
        if (r == null) {
            for (ArmedRod a : unstable().book().all()) if (a.id().startsWith(id)) r = a;
        }
        if (r == null) return Msg.fail(src.getSender(), "No armed rod '" + id + "'");
        FireResult res = unstable().fire(r, src.getExecutor(), null, null);
        if (!res.fired()) return Msg.fail(src.getSender(), res.message());
        Msg.ok(src.getSender(), "Rod " + r.id() + " fired " + r.weapon() + " at " + r.blockX() + " " + (int) Math.floor(r.y()) + " " + r.blockZ());
        return 1;
    }

    private static int clear(CommandSourceStack src, String owner) {
        int n = unstable().clear(owner).size();
        return Msg.ok(src.getSender(), "Disarmed " + n + " rod(s)") * Math.max(1, n);
    }

    // ------------------------------------------------------------------ personal settings + presets

    private static LiteralArgumentBuilder<CommandSourceStack> settings() {
        LiteralArgumentBuilder<CommandSourceStack> s = Commands.literal("settings").requires(RodCommands::user);
        SettingsCommands.attach(s, mod().profiles().schema(), c -> mod().profiles().of(player(c.getSource())).settings(),
                Msg.FEEDBACK, c -> mod().profiles().save(player(c.getSource())));
        s.then(Commands.literal("preset")
                .then(Commands.literal("list").executes(c -> presetList(c.getSource())))
                .then(Commands.literal("save").then(presetName(false).executes(c -> presetSave(c.getSource(), name(c)))))
                .then(Commands.literal("apply").then(presetName(true).executes(c -> presetApply(c.getSource(), name(c)))))
                .then(Commands.literal("remove").then(presetName(true).executes(c -> presetRemove(c.getSource(), name(c))))));
        return s;
    }

    private static String name(CommandContext<CommandSourceStack> c) {
        return StringArgumentType.getString(c, "name");
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> presetName(boolean existing) {
        RequiredArgumentBuilder<CommandSourceStack, String> a = Commands.argument("name", StringArgumentType.word());
        if (existing) a.suggests((c, b) -> SettingsCommands.suggestMatching(mod().profiles().of(player(c.getSource())).presetNames(), b));
        return a;
    }

    private static int presetList(CommandSourceStack src) {
        Player p = player(src);
        if (p == null) return Msg.fail(src.getSender(), "A player is required to run this command here");
        List<String> names = mod().profiles().of(p).presetNames();
        Msg.FEEDBACK.info(src, names.isEmpty() ? "No presets saved" : "Presets: " + String.join(", ", names));
        return names.size();
    }

    private static int presetSave(CommandSourceStack src, String name) {
        Player p = player(src);
        if (p == null) return Msg.fail(src.getSender(), "A player is required to run this command here");
        Map<String, Map<String, Object>> systems = new LinkedHashMap<>();
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) systems.put(sys, mod().config().system(sys).toMap());
        String err = mod().profiles().of(p).savePreset(name, systems);
        if (err != null) return Msg.fail(src.getSender(), err);
        mod().profiles().save(p);
        return Msg.ok(src.getSender(), "Preset '" + name.toLowerCase(Locale.ROOT) + "' saved");
    }

    private static int presetApply(CommandSourceStack src, String name) {
        Player p = player(src);
        if (p == null) return Msg.fail(src.getSender(), "A player is required to run this command here");
        PlayerProfile.Preset preset = mod().profiles().of(p).applyPreset(name);
        if (preset == null) return Msg.fail(src.getSender(), "No preset '" + name + "'");
        mod().profiles().save(p);
        if (admin(src)) {
            List<String> warnings = new ArrayList<>();
            preset.systems().forEach((sys, values) -> {
                Settings live = mod().config().system(sys);
                if (live != null) warnings.addAll(live.load(values));
            });
            mod().configFile().save();
            for (String w : warnings) Msg.FEEDBACK.info(src, w);
            return Msg.ok(src.getSender(), "Preset '" + name + "' applied (personal + weapon system settings)");
        }
        return Msg.ok(src.getSender(), "Preset '" + name + "' applied (personal settings; weapon systems need an op)");
    }

    private static int presetRemove(CommandSourceStack src, String name) {
        Player p = player(src);
        if (p == null) return Msg.fail(src.getSender(), "A player is required to run this command here");
        if (!mod().profiles().of(p).removePreset(name)) return Msg.fail(src.getSender(), "No preset '" + name + "'");
        mod().profiles().save(p);
        return Msg.ok(src.getSender(), "Preset '" + name + "' removed");
    }

    // ------------------------------------------------------------------ trust

    private static ConfigurationSection trustSection() {
        return mod().state().section(ArsenalState.SECTION_TRUST);
    }

    private static List<String> trustedNames() {
        ConfigurationSection t = trustSection();
        List<String> out = new ArrayList<>();
        for (String k : t.getKeys(false)) out.add(t.getString(k, k));
        return out;
    }

    private static int trustList(CommandSourceStack src) {
        List<String> names = trustedNames();
        Msg.FEEDBACK.info(src, names.isEmpty() ? "No trusted players" : "Trusted: " + String.join(", ", names));
        return names.size();
    }

    private static int trust(CommandSourceStack src, List<Player> players) {
        ConfigurationSection t = trustSection();
        for (Player p : players) {
            t.set(p.getUniqueId().toString(), p.getName());
            p.updateCommands();
        }
        mod().state().markDirty();
        return Msg.ok(src.getSender(), "Trusted " + players.stream().map(Player::getName).toList()
                + ": they can use /orbital (not permissions, not /oconfig)");
    }

    private static int untrust(CommandSourceStack src, String name) {
        ConfigurationSection t = trustSection();
        String hit = null;
        for (String k : t.getKeys(false)) {
            if (k.equalsIgnoreCase(name) || t.getString(k, "").equalsIgnoreCase(name)) hit = k;
        }
        if (hit == null) return Msg.fail(src.getSender(), name + " is not trusted");
        t.set(hit, null);
        mod().state().markDirty();
        try {
            Player p = Bukkit.getPlayer(UUID.fromString(hit));
            if (p != null) p.updateCommands();
        } catch (IllegalArgumentException ignored) {
            // not a uuid key
        }
        return Msg.ok(src.getSender(), "Untrusted " + name);
    }
}
