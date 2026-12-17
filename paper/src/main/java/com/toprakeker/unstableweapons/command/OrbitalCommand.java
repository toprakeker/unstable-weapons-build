package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.HelpText;
import com.toprakeker.unstableweapons.common.Recipe;
import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.core.Targeting;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import com.toprakeker.unstableweapons.weapon.WitherCannonWeapon;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.BlockPositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.math.BlockPosition;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

/**
 * The /orbital tree on Paper (Brigadier through LifecycleEvents.COMMANDS), same grammar as Fabric:
 * [help [&lt;page&gt;|&lt;weapon&gt;]] | strike &lt;pos&gt; &lt;weapon&gt; [variant] | strike crosshair &lt;weapon&gt; [variant]
 * | give &lt;targets&gt; &lt;weapon&gt; [variant] [amount] [infinite] [key=value ...] | link &lt;weapon&gt; [variant] | link stasis [&lt;pos&gt;] | settings systems &lt;system&gt; ... | wither stop | reload | recipes
 * | craft &lt;nuke|stab&gt; | permissions auth &lt;player&gt; &lt;seconds&gt;. Add branches in {@link #build}.
 */
public final class OrbitalCommand {

    private OrbitalCommand() {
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

    static SuggestionProvider<CommandSourceStack> options(java.util.function.Supplier<List<String>> values) {
        return (c, b) -> SettingsCommands.suggestMatching(values.get(), b);
    }

    private static final SuggestionProvider<CommandSourceStack> WEAPONS = options(() -> mod().weapons().ids());

    private static Player player(CommandSourceStack src) {
        return src.getExecutor() instanceof Player p ? p : src.getSender() instanceof Player p2 ? p2 : null;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("orbital");
        root.executes(c -> bare(c.getSource()));
        root.then(Commands.literal("help").executes(c -> help(c.getSource(), "1"))
                .then(Commands.argument("topic", StringArgumentType.word())
                        .suggests((c, b) -> {
                            List<String> topics = new java.util.ArrayList<>();
                            for (int i = 1; i <= HelpText.PAGES; i++) topics.add(String.valueOf(i));
                            if (user(c.getSource())) topics.addAll(mod().weapons().ids());
                            return SettingsCommands.suggestMatching(topics, b);
                        })
                        .executes(c -> help(c.getSource(), StringArgumentType.getString(c, "topic")))));
        root.then(strike());
        RodCommands.register(root); // give, link, rods, personal settings + presets, permissions trust (rods agent)
        com.toprakeker.unstableweapons.menu.MenuCommands.register(root); // menu, give <targets> menu (chest GUI)
        root.then(settings());
        WeaponCommands.register(root); // magazine, debug fire, wolf summon/kill, thorns, nullTotem
        com.toprakeker.unstableweapons.weapon.resonator.ResonatorCommands.register(root); // resonator stop, debug army
        root.then(wither());
        root.then(Commands.literal("reload").requires(OrbitalCommand::admin).executes(c -> {
            mod().configFile().load();
            return Msg.ok(c.getSource().getSender(), "config.yml reloaded");
        }));
        root.then(Commands.literal("recipes").executes(c -> recipes(c.getSource())));
        root.then(Commands.literal("craft").then(Commands.argument("weapon", StringArgumentType.word())
                .suggests(options(() -> List.of("nuke", "stab")))
                .executes(c -> craft(c.getSource(), StringArgumentType.getString(c, "weapon")))));
        root.then(Commands.literal("permissions").requires(OrbitalCommand::admin)
                .then(Commands.literal("auth").then(Commands.argument("player", StringArgumentType.word())
                        .suggests(options(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1)).executes(c -> {
                            String name = StringArgumentType.getString(c, "player");
                            int seconds = IntegerArgumentType.getInteger(c, "seconds");
                            mod().permissions().grant(name, seconds);
                            return Msg.ok(c.getSource().getSender(), "Authorized " + name + " for " + seconds + " seconds");
                        })))));
        return root;
    }

    // ---------------------------------------------------------------- strike

    private static LiteralArgumentBuilder<CommandSourceStack> strike() {
        return Commands.literal("strike").requires(OrbitalCommand::user)
                .then(Commands.literal("crosshair").then(Commands.argument("weapon", StringArgumentType.word())
                        .suggests(WEAPONS).executes(c -> crosshair(c, null))
                        .then(Commands.argument("variant", StringArgumentType.word()).suggests(RodCommands.VARIANTS)
                                .executes(c -> crosshair(c, StringArgumentType.getString(c, "variant"))))))
                .then(Commands.argument("pos", ArgumentTypes.blockPosition()).requires(OrbitalCommand::admin)
                        .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                .executes(c -> strikeAt(c, null))
                                .then(Commands.argument("variant", StringArgumentType.word()).suggests(RodCommands.VARIANTS)
                                        .executes(c -> strikeAt(c, StringArgumentType.getString(c, "variant"))))));
    }

    private static int crosshair(CommandContext<CommandSourceStack> c, String variant) {
        Player p = player(c.getSource());
        if (p == null) return Msg.fail(c.getSource().getSender(), "A player is required to run this command here");
        Block target = Targeting.lookedAtBlock(p);
        if (target == null) return Msg.fail(c.getSource().getSender(), "No block in crosshair!");
        return strike(c, target, variant);
    }

    private static int strikeAt(CommandContext<CommandSourceStack> c, String variant) throws CommandSyntaxException {
        BlockPosition pos = c.getArgument("pos", BlockPositionResolver.class).resolve(c.getSource());
        World world = c.getSource().getLocation().getWorld();
        return strike(c, world.getBlockAt(pos.blockX(), pos.blockY(), pos.blockZ()), variant);
    }

    // ---------------------------------------------------------------- wither (Orbital Wither Cannon 1.0.8 commands)

    /**
     * {@code /orbital wither give [targets] [amount] [radius] [shots] | fire <x y z> [radius] [shots] | reload | stop}:
     * the /withercannon commands of Orbital Wither Cannon 1.0.8 with the same arguments (0 = the server setting).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> wither() {
        return Commands.literal("wither").requires(OrbitalCommand::admin)
                .then(Commands.literal("give")
                        .executes(c -> c.getSource().getExecutor() instanceof Player p
                                ? witherGive(c, List.of(p), 1, 0, 0)
                                : Msg.fail(c.getSource().getSender(), "Give a player name from the console."))
                        .then(Commands.argument("targets", ArgumentTypes.players())
                                .executes(c -> witherGive(c, players(c), 1, 0, 0))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> witherGive(c, players(c), IntegerArgumentType.getInteger(c, "amount"), 0, 0))
                                        .then(Commands.argument("radius", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0, 200))
                                                .executes(c -> witherGive(c, players(c), IntegerArgumentType.getInteger(c, "amount"),
                                                        com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"), 0))
                                                .then(Commands.argument("shots", IntegerArgumentType.integer(0, 100))
                                                        .executes(c -> witherGive(c, players(c), IntegerArgumentType.getInteger(c, "amount"),
                                                                com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"),
                                                                IntegerArgumentType.getInteger(c, "shots"))))))))
                .then(Commands.literal("fire")
                        .then(Commands.argument("pos", ArgumentTypes.finePosition())
                                .executes(c -> witherFire(c, 0, 0))
                                .then(Commands.argument("radius", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0, 200))
                                        .executes(c -> witherFire(c, com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"), 0))
                                        .then(Commands.argument("shots", IntegerArgumentType.integer(0, 100))
                                                .executes(c -> witherFire(c, com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"),
                                                        IntegerArgumentType.getInteger(c, "shots")))))))
                .then(Commands.literal("reload").executes(c -> {
                    mod().configFile().load();
                    return Msg.ok(c.getSource().getSender(), "config.yml reloaded");
                }))
                .then(Commands.literal("stop").executes(c -> {
                    int n = ((WitherCannonWeapon) mod().weapons().get("wither")).stopAll();
                    return Msg.ok(c.getSource().getSender(), "Stopped " + n + " wither cannon strike(s)");
                }));
    }

    private static List<Player> players(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return c.getArgument("targets", PlayerSelectorArgumentResolver.class).resolve(c.getSource());
    }

    /** radius=R shots=S overrides as Wither Cannon 1.0.8 stored them on the rod: 0 = the server value, 4-200. */
    static String witherOverrides(double radius, int shots) {
        Settings sys = mod().config().system(ArsenalSchemas.WITHER_CANNON);
        double r = radius <= 0 ? sys.getDouble("radius") : Math.max(4, Math.min(200, radius));
        int s = shots <= 0 ? sys.getInt("shots") : Math.max(1, Math.min(100, shots));
        return "radius=" + r + " shots=" + s;
    }

    private static int witherGive(CommandContext<CommandSourceStack> c, List<Player> targets, int amount, double radius,
                                  int shots) {
        var sender = c.getSource().getSender();
        Weapon w = mod().weapons().get("wither");
        GiveService.Result r = GiveService.give(new java.util.ArrayList<>(targets), sender instanceof Player p ? p : null, w,
                null, amount, false, witherOverrides(radius, shots), null);
        return r.ok() ? Msg.ok(sender, r.message()) : Msg.fail(sender, r.message());
    }

    private static int witherFire(CommandContext<CommandSourceStack> c, double radius, int shots) throws CommandSyntaxException {
        var sender = c.getSource().getSender();
        io.papermc.paper.math.FinePosition pos = c.getArgument("pos",
                io.papermc.paper.command.brigadier.argument.resolvers.FinePositionResolver.class).resolve(c.getSource());
        World world = c.getSource().getLocation().getWorld();
        Weapon w = mod().weapons().get("wither");
        Map<String, String> parsed = new LinkedHashMap<>();
        String err = parseOverrides(w, witherOverrides(radius, shots), parsed);
        if (err != null) return Msg.fail(sender, err);
        ItemData.Snapshot data = new ItemData.Snapshot();
        Map<String, Object> ov = new LinkedHashMap<>();
        parsed.forEach((k, v) -> ov.put(k.toLowerCase(Locale.ROOT), v));
        data.put(ArsenalIds.ITEM_OVERRIDES, ov);
        var weapons = mod().weapons();
        // the exact point, like /withercannon fire <x> <y> <z> (not snapped to a block's top face)
        org.bukkit.util.Vector point = new org.bukkit.util.Vector(pos.x(), pos.y(), pos.z());
        FireResult r = weapons.fire(w, new FireRequest(world, pos.blockX(), pos.blockY(), pos.blockZ(), point,
                c.getSource().getExecutor(), weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(sender, r.message());
        return Msg.ok(sender, "wither cannon fired at " + point + " (" + r.message() + ")");
    }

    private static int strike(CommandContext<CommandSourceStack> c, Block target, String variantWord) {
        var sender = c.getSource().getSender();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(sender, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        var weapons = mod().weapons();
        ItemData.Snapshot data = new ItemData.Snapshot();
        if (variantWord != null) {
            String variant = WeaponVariants.resolve(WeaponVariants.ids(w.id()), variantWord);
            if (variant == null) return Msg.fail(sender, WeaponVariants.unknown(w.id(), variantWord));
            data.put(ArsenalIds.ITEM_OVERRIDES, new LinkedHashMap<>(Map.of(WeaponVariants.key(w.id()), variant))); // this strike only
        }
        FireResult r = weapons.fire(w, FireRequest.at(target, c.getSource().getExecutor(), weapons.settingsFor(w, data), data,
                FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(sender, r.message());
        Msg.ok(sender, "Orbital " + w.id() + " fired at " + target.getX() + " " + target.getY() + " " + target.getZ()
                + " (" + r.message() + ")");
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- help

    /** Bare {@code /orbital}: the chest menu for players (menu.Menus), help page 1 for the console. */
    static int bare(CommandSourceStack src) {
        return com.toprakeker.unstableweapons.menu.MenuCommands.open(src);
    }

    /** {@code /orbital help [<page>|<weapon>]}. */
    public static int help(CommandSourceStack src, String topic) {
        var sender = src.getSender();
        Player p = player(src);
        HelpText.Viewer v = new HelpText.Viewer(p == null ? null : p.getName(), admin(src), user(src));
        List<HelpText.Line> lines;
        if (topic.matches("\\d+")) {
            lines = HelpText.page(Integer.parseInt(topic), mod().weapons().ids(), v);
        } else {
            Weapon w = RodCommands.weapon(topic);
            if (w == null) return Msg.fail(sender, "Unknown help topic '" + topic + "'! Use a page number or one of: "
                    + String.join(", ", mod().weapons().ids()));
            if (!v.user() && !v.admin()) {
                lines = HelpText.guest();
            } else {
                Settings sys = mod().config().system(w.info().system());
                lines = HelpText.weapon(w.id(), w.info().displayName(), sys == null ? null : sys.schema(),
                        k -> sys == null ? null : sys.format(k), v);
            }
        }
        for (HelpText.Line line : lines) sender.sendMessage(render(line));
        return lines.size();
    }

    static Component render(HelpText.Line line) {
        var out = Component.text();
        for (HelpText.Seg s : line.segs()) {
            net.kyori.adventure.text.format.NamedTextColor color = net.kyori.adventure.text.format.NamedTextColor.NAMES.value(s.color());
            var part = Component.text(s.text(), color == null ? net.kyori.adventure.text.format.NamedTextColor.WHITE : color);
            if (s.suggest() != null) part = part.clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand(s.suggest()));
            if (s.hover() != null) part = part.hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Component.text(s.hover())));
            out.append(part);
        }
        return out.build();
    }

    /** "nuke.size=5 shots=3" checked against the weapon's system schema. @return error or null */
    public static String parseOverrides(Weapon w, String text, Map<String, String> out) {
        if (text == null || text.isBlank()) return null;
        SettingsSchema schema = ArsenalSchemas.SYSTEMS.get(w.info().system());
        for (String pair : text.trim().split("\\s+")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) return "Expected key=value, got '" + pair + "'";
            String key = pair.substring(0, eq), value = pair.substring(eq + 1);
            SettingKey k = schema.get(key);
            if (k == null) k = schema.keys().stream().filter(c -> c.path().equalsIgnoreCase(key)).findFirst().orElse(null);
            if (k == null) return "Unknown " + schema.id() + " setting '" + key + "'";
            try {
                out.put(schema.get(key) != null ? key : k.path(), k.format(k.parse(value)));
            } catch (IllegalArgumentException e) {
                return e.getMessage();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- settings

    private static LiteralArgumentBuilder<CommandSourceStack> settings() {
        LiteralArgumentBuilder<CommandSourceStack> systems = Commands.literal("systems").executes(c -> {
            Msg.FEEDBACK.info(c.getSource(), "Systems: " + String.join(", ", ArsenalSchemas.SYSTEMS.keySet()));
            return 1;
        });
        for (SettingsSchema schema : ArsenalSchemas.SYSTEMS.values()) {
            LiteralArgumentBuilder<CommandSourceStack> sys = Commands.literal(schema.id());
            sys.executes(c -> {
                for (String line : mod().config().system(schema.id()).describe()) Msg.FEEDBACK.info(c.getSource(), line);
                return 1;
            });
            SettingsCommands.attach(sys, schema, c -> mod().config().system(schema.id()), Msg.FEEDBACK,
                    c -> mod().configFile().save());
            WeaponCommands.extendSystem(schema.id(), sys); // wolf effects list|add|remove
            systems.then(sys);
        }
        return Commands.literal("settings").requires(OrbitalCommand::user).then(systems);
    }

    // ---------------------------------------------------------------- crafting

    private static int recipes(CommandSourceStack src) {
        Settings g = mod().config().global();
        Msg.ok(src.getSender(), "=== Orbital Strike Crafting Recipes ===");
        Msg.ok(src.getSender(), "Nuke Shot: " + Recipe.describe(Recipe.parse(g.getString("recipe.nuke"))) + "  (/orbital craft nuke)");
        Msg.ok(src.getSender(), "Stab Shot: " + Recipe.describe(Recipe.parse(g.getString("recipe.stab"))) + "  (/orbital craft stab)");
        return 1;
    }

    private static int craft(CommandSourceStack src, String weaponId) {
        String id = weaponId.toLowerCase(Locale.ROOT);
        var sender = src.getSender();
        if (!id.equals("nuke") && !id.equals("stab")) return Msg.fail(sender, "Invalid payload!");
        Settings g = mod().config().global();
        if (!g.getBool("recipe")) return Msg.fail(sender, "Crafting Disabled!");
        Player player = player(src);
        if (player == null) return Msg.fail(sender, "A player is required to run this command here");
        List<Recipe.Ingredient> recipe = Recipe.parse(g.getString("recipe." + id));
        for (Recipe.Ingredient need : recipe) {
            Material m = Material.matchMaterial(need.id());
            if (m == null || countOf(player, m) < need.amount()) return Msg.fail(sender, "You do not have enough materials!");
        }
        for (Recipe.Ingredient need : recipe) takeFrom(player, Material.matchMaterial(need.id()), need.amount());
        Weapon w = mod().weapons().get(id);
        ItemStack rod = ItemData.create(w, pdc -> { });
        for (ItemStack rest : player.getInventory().addItem(rod).values()) player.getWorld().dropItem(player.getLocation(), rest);
        return Msg.ok(sender, "Successfully crafted " + w.info().displayName() + "!");
    }

    private static int countOf(Player player, Material m) {
        int n = 0;
        for (ItemStack s : player.getInventory().getContents()) if (s != null && s.getType() == m) n += s.getAmount();
        return n;
    }

    private static void takeFrom(Player player, Material m, int amount) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize() && amount > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s == null || s.getType() != m) continue;
            int take = Math.min(amount, s.getAmount());
            if (take == s.getAmount()) inv.setItem(i, null);
            else s.setAmount(s.getAmount() - take);
            amount -= take;
        }
    }
}
