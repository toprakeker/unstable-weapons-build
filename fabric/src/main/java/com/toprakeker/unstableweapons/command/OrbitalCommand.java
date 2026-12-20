package com.toprakeker.unstableweapons.command;

import com.toprakeker.unstableweapons.compat.Texts;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.toprakeker.unstableweapons.UnstableWeapons;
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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * The /orbital tree. Each branch is built by its own method; later agents add branches (magazine, wolf summon,
 * permissions trust, nullTotem, settings displayName/preset, ...) by adding a method and one {@code root.then(...)}
 * line in {@link #register}. Weapon systems get their settings commands automatically from ArsenalSchemas.
 * <pre>
 * /orbital [help [&lt;page&gt;|&lt;weapon&gt;]]       (everyone) clickable chat guide
 * /orbital strike &lt;pos&gt; &lt;weapon&gt; [variant]  (op)    fire at a block with the current settings
 * /orbital strike crosshair &lt;weapon&gt; [variant] (trusted) fire at the block you look at
 * /orbital give &lt;targets&gt; &lt;weapon&gt; [variant] [amount] [infinite] [key=value ...]   one-use weapon items
 * /orbital link &lt;weapon&gt; | link stasis [&lt;pos&gt;]   (op) turn the held rod / crossbow into a weapon
 * /orbital settings systems &lt;system&gt; &lt;key...&gt; [value] | list | reset   (op)
 * /orbital wither stop                    (op) stop every running wither cannon strike
 * /orbital reload                         (op) re-read config/unstableweapons.json
 * /orbital recipes | craft &lt;nuke|stab&gt;  (everyone, when the "recipe" setting is on; TOS /craftr /craftf)
 * /orbital permissions auth &lt;player&gt; &lt;seconds&gt;  (op) timed access (TOS /osauth)
 * </pre>
 */
public final class OrbitalCommand {

    private OrbitalCommand() {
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

    static SuggestionProvider<ServerCommandSource> options(java.util.function.Supplier<List<String>> values) {
        return (c, b) -> SettingsCommands.suggestMatching(values.get(), b);
    }

    private static final SuggestionProvider<ServerCommandSource> WEAPONS = options(() -> mod().weapons().ids());

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal("orbital");
        root.executes(c -> bare(c.getSource()));
        root.then(CommandManager.literal("help").executes(c -> help(c.getSource(), "1"))
                .then(CommandManager.argument("topic", StringArgumentType.word())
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
        com.toprakeker.unstableweapons.weapon.airdefense.AirDefenseCommands.register(root); // airdefense stop|stats, debug flyers
        root.then(wither());
        root.then(CommandManager.literal("reload").requires(OrbitalCommand::admin).executes(c -> {
            mod().configFile().load();
            return Msg.ok(c.getSource(), ArsenalIds.MOD_ID + ".json reloaded");
        }));
        root.then(CommandManager.literal("recipes").executes(c -> recipes(c.getSource())));
        root.then(CommandManager.literal("craft").then(CommandManager.argument("weapon", StringArgumentType.word())
                .suggests(options(() -> List.of("nuke", "stab")))
                .executes(c -> craft(c.getSource(), StringArgumentType.getString(c, "weapon")))));
        root.then(CommandManager.literal("permissions").requires(OrbitalCommand::admin)
                .then(CommandManager.literal("auth").then(CommandManager.argument("player", StringArgumentType.word())
                        .suggests((c, b) -> SettingsCommands.suggestMatching(List.copyOf(c.getSource().getPlayerNames()), b))
                        .then(CommandManager.argument("seconds", IntegerArgumentType.integer(1)).executes(c -> {
                            String name = StringArgumentType.getString(c, "player");
                            int seconds = IntegerArgumentType.getInteger(c, "seconds");
                            mod().permissions().grant(name, seconds);
                            return Msg.ok(c.getSource(), "Authorized " + name + " for " + seconds + " seconds");
                        })))));
        d.register(root);
    }

    // ---------------------------------------------------------------- wither (Orbital Wither Cannon 1.0.8 commands)

    /**
     * {@code /orbital wither give [targets] [amount] [radius] [shots] | fire <pos> [radius] [shots] | reload | stop}:
     * the /withercannon commands of Orbital Wither Cannon 1.0.8 with the same arguments (0 = the server setting).
     * give = the same rods as {@code /orbital give <targets> wither [amount] radius=R shots=S}.
     */
    private static LiteralArgumentBuilder<ServerCommandSource> wither() {
        return CommandManager.literal("wither").requires(OrbitalCommand::admin)
                .then(CommandManager.literal("give")
                        .executes(c -> witherGive(c.getSource(), List.of(c.getSource().getPlayerOrThrow()), 1, 0, 0))
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(c -> witherGive(c.getSource(), EntityArgumentType.getPlayers(c, "targets"), 1, 0, 0))
                                .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> witherGive(c.getSource(), EntityArgumentType.getPlayers(c, "targets"),
                                                IntegerArgumentType.getInteger(c, "amount"), 0, 0))
                                        .then(CommandManager.argument("radius", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0, 200))
                                                .executes(c -> witherGive(c.getSource(), EntityArgumentType.getPlayers(c, "targets"),
                                                        IntegerArgumentType.getInteger(c, "amount"),
                                                        com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"), 0))
                                                .then(CommandManager.argument("shots", IntegerArgumentType.integer(0, 100))
                                                        .executes(c -> witherGive(c.getSource(), EntityArgumentType.getPlayers(c, "targets"),
                                                                IntegerArgumentType.getInteger(c, "amount"),
                                                                com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"),
                                                                IntegerArgumentType.getInteger(c, "shots"))))))))
                .then(CommandManager.literal("fire")
                        .then(CommandManager.argument("pos", net.minecraft.command.argument.Vec3ArgumentType.vec3())
                                .executes(c -> witherFire(c, 0, 0))
                                .then(CommandManager.argument("radius", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0, 200))
                                        .executes(c -> witherFire(c, com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"), 0))
                                        .then(CommandManager.argument("shots", IntegerArgumentType.integer(0, 100))
                                                .executes(c -> witherFire(c, com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "radius"),
                                                        IntegerArgumentType.getInteger(c, "shots")))))))
                .then(CommandManager.literal("reload").executes(c -> {
                    mod().configFile().load();
                    return Msg.ok(c.getSource(), ArsenalIds.MOD_ID + ".json reloaded");
                }))
                .then(CommandManager.literal("stop").executes(c -> {
                    int n = ((WitherCannonWeapon) mod().weapons().get("wither")).stopAll();
                    return Msg.ok(c.getSource(), "Stopped " + n + " wither cannon strike(s)");
                }));
    }

    /** radius=R shots=S overrides as Wither Cannon 1.0.8 stored them on the rod: 0 = the server value, radius >= 4. */
    static String witherOverrides(double radius, int shots) {
        Settings sys = mod().config().system(ArsenalSchemas.WITHER_CANNON);
        double r = radius <= 0 ? sys.getDouble("radius") : Math.max(4, radius);
        int s = shots <= 0 ? sys.getInt("shots") : shots;
        return "radius=" + r + " shots=" + s;
    }

    private static int witherGive(ServerCommandSource src, Collection<ServerPlayerEntity> targets, int amount, double radius,
                                  int shots) {
        Weapon w = mod().weapons().get("wither");
        GiveService.Result r = GiveService.give(targets, src.getPlayer(), w, null, amount, false,
                witherOverrides(radius, shots), null);
        return r.ok() ? Msg.ok(src, r.message()) : Msg.fail(src, r.message());
    }

    private static int witherFire(CommandContext<ServerCommandSource> c, double radius, int shots) {
        ServerCommandSource src = c.getSource();
        net.minecraft.util.math.Vec3d pos = net.minecraft.command.argument.Vec3ArgumentType.getVec3(c, "pos");
        Weapon w = mod().weapons().get("wither");
        Map<String, String> ov = new LinkedHashMap<>();
        String err = parseOverrides(w, witherOverrides(radius, shots), ov);
        if (err != null) return Msg.fail(src, err);
        NbtCompound data = new NbtCompound();
        ItemData.putOverrides(data, ov);
        // the exact point, like /withercannon fire <x> <y> <z> (not snapped to a block's top face)
        FireResult r = mod().weapons().fire(w, new FireRequest(src.getWorld(), BlockPos.ofFloored(pos), pos,
                src.getEntity(), mod().weapons().settingsFor(w, data), data, FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(src, r.message());
        return Msg.ok(src, "wither cannon fired at " + pos + " (" + r.message() + ")");
    }

    // ---------------------------------------------------------------- strike

    private static LiteralArgumentBuilder<ServerCommandSource> strike() {
        return CommandManager.literal("strike").requires(OrbitalCommand::user)
                .then(CommandManager.literal("crosshair").then(CommandManager.argument("weapon", StringArgumentType.word())
                        .suggests(WEAPONS).executes(c -> crosshair(c, null))
                        .then(CommandManager.argument("variant", StringArgumentType.word()).suggests(RodCommands.VARIANTS)
                                .executes(c -> crosshair(c, StringArgumentType.getString(c, "variant"))))))
                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos()).requires(OrbitalCommand::admin)
                        .then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                .executes(c -> strike(c, BlockPosArgumentType.getBlockPos(c, "pos"), null))
                                .then(CommandManager.argument("variant", StringArgumentType.word()).suggests(RodCommands.VARIANTS)
                                        .executes(c -> strike(c, BlockPosArgumentType.getBlockPos(c, "pos"),
                                                StringArgumentType.getString(c, "variant"))))));
    }

    private static int crosshair(CommandContext<ServerCommandSource> c, String variant) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        BlockPos target = Targeting.lookedAtBlock(p);
        if (target == null) return Msg.fail(c.getSource(), "No block in crosshair!");
        return strike(c, target, variant);
    }

    private static int strike(CommandContext<ServerCommandSource> c, BlockPos target, String variantWord) {
        ServerCommandSource src = c.getSource();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(src, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        NbtCompound data = new NbtCompound();
        if (variantWord != null) {
            String variant = WeaponVariants.resolve(WeaponVariants.ids(w.id()), variantWord);
            if (variant == null) return Msg.fail(src, WeaponVariants.unknown(w.id(), variantWord));
            ItemData.putOverrides(data, Map.of(WeaponVariants.key(w.id()), variant)); // this strike only
        }
        var weapons = mod().weapons();
        FireResult r = weapons.fire(w, new FireRequest(src.getWorld(), target, FireRequest.topCentre(target),
                src.getEntity(), weapons.settingsFor(w, data), data, FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(src, r.message());
        Msg.ok(src, "Orbital " + w.id() + " fired at " + target.getX() + " " + target.getY() + " " + target.getZ()
                + " (" + r.message() + ")");
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- help

    /** Bare {@code /orbital}: the chest menu for players (menu.Menus), help page 1 for the console. */
    static int bare(ServerCommandSource src) {
        return com.toprakeker.unstableweapons.menu.MenuCommands.open(src);
    }

    /** {@code /orbital help [<page>|<weapon>]}. */
    public static int help(ServerCommandSource src, String topic) {
        ServerPlayerEntity p = src.getPlayer();
        HelpText.Viewer v = new HelpText.Viewer(p == null ? null : p.getName().getString(), admin(src), user(src));
        List<HelpText.Line> lines;
        if (topic.matches("\\d+")) {
            lines = HelpText.page(Integer.parseInt(topic), mod().weapons().ids(), v);
        } else {
            Weapon w = RodCommands.weapon(topic);
            if (w == null) return Msg.fail(src, "Unknown help topic '" + topic + "'! Use a page number or one of: "
                    + String.join(", ", mod().weapons().ids()));
            if (!v.user() && !v.admin()) {
                lines = HelpText.guest();
            } else {
                Settings sys = mod().config().system(w.info().system());
                lines = HelpText.weapon(w.id(), w.info().displayName(), sys == null ? null : sys.schema(),
                        k -> sys == null ? null : sys.format(k), v);
            }
        }
        for (HelpText.Line line : lines) src.sendFeedback(() -> render(line), false);
        return lines.size();
    }

    static Text render(HelpText.Line line) {
        net.minecraft.text.MutableText out = Text.empty();
        for (HelpText.Seg s : line.segs()) {
            Formatting color = Formatting.byName(s.color());
            out.append(Text.literal(s.text()).styled(st -> {
                var r = st.withColor(color == null ? Formatting.WHITE : color);
                if (s.suggest() != null) r = r.withClickEvent(Texts.suggest(s.suggest()));
                if (s.hover() != null) r = r.withHoverEvent(Texts.showText(Text.literal(s.hover())));
                return r;
            }));
        }
        return out;
    }

    /** "nuke.size=5 shots=3" checked against the weapon's system schema. @return error or null */
    public static String parseOverrides(Weapon w, String text, Map<String, String> out) {
        if (text == null || text.isBlank()) return null;
        SettingsSchema schema = ArsenalSchemas.SYSTEMS.get(w.info().system());
        for (String pair : text.trim().split("\\s+")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) return "Expected key=value, got '" + pair + "'";
            String key = pair.substring(0, eq), value = pair.substring(eq + 1);
            if (key.equalsIgnoreCase("preset") && !schema.presets().isEmpty()) { // preset=heavy: the group, single keys win
                SettingsSchema.Preset pre = schema.preset(value);
                if (pre == null) return "Unknown " + schema.id() + " preset '" + value + "'";
                out.put("preset", pre.name());
                continue;
            }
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

    private static LiteralArgumentBuilder<ServerCommandSource> settings() {
        LiteralArgumentBuilder<ServerCommandSource> systems = CommandManager.literal("systems")
                .executes(c -> {
                    Msg.FEEDBACK.info(c.getSource(), "Systems: " + String.join(", ", ArsenalSchemas.SYSTEMS.keySet()));
                    return 1;
                });
        for (SettingsSchema schema : ArsenalSchemas.SYSTEMS.values()) {
            LiteralArgumentBuilder<ServerCommandSource> sys = CommandManager.literal(schema.id());
            Settings live = mod().config().system(schema.id());
            sys.executes(c -> {
                for (String line : live.describe()) Msg.FEEDBACK.info(c.getSource(), line);
                return 1;
            });
            SettingsCommands.attach(sys, schema, c -> mod().config().system(schema.id()), Msg.FEEDBACK,
                    c -> mod().configFile().save());
            WeaponCommands.extendSystem(schema.id(), sys); // wolf effects list|add|remove
            systems.then(sys);
        }
        return CommandManager.literal("settings").requires(OrbitalCommand::user).then(systems);
    }

    // ---------------------------------------------------------------- crafting (TOS /craftr, /craftf)

    private static int recipes(ServerCommandSource src) {
        Settings g = mod().config().global();
        Msg.ok(src, "=== Orbital Strike Crafting Recipes ===");
        Msg.ok(src, "Nuke Shot: " + Recipe.describe(Recipe.parse(g.getString("recipe.nuke"))) + "  (/orbital craft nuke)");
        Msg.ok(src, "Stab Shot: " + Recipe.describe(Recipe.parse(g.getString("recipe.stab"))) + "  (/orbital craft stab)");
        return 1;
    }

    private static int craft(ServerCommandSource src, String weaponId) throws CommandSyntaxException {
        String id = weaponId.toLowerCase(Locale.ROOT);
        if (!id.equals("nuke") && !id.equals("stab")) return Msg.fail(src, "Invalid payload!");
        Settings g = mod().config().global();
        if (!g.getBool("recipe")) return Msg.fail(src, "Crafting Disabled!");
        ServerPlayerEntity player = src.getPlayerOrThrow();
        List<Recipe.Ingredient> recipe = Recipe.parse(g.getString("recipe." + id));
        for (Recipe.Ingredient need : recipe) {
            Item item = itemOf(need.id());
            if (item == null || countOf(player, item) < need.amount()) return Msg.fail(src, "You do not have enough materials!");
        }
        for (Recipe.Ingredient need : recipe) takeFrom(player, itemOf(need.id()), need.amount());
        Weapon w = mod().weapons().get(id);
        ItemStack rod = ItemData.create(w, d -> { });
        if (!player.getInventory().insertStack(rod)) player.dropItem(rod, false);
        return Msg.ok(src, "Successfully crafted " + w.info().displayName() + "!");
    }

    private static Item itemOf(String id) {
        Identifier parsed = Identifier.tryParse(id);
        return parsed == null ? null : Registries.ITEM.getOptionalValue(parsed).orElse(null);
    }

    private static int countOf(ServerPlayerEntity player, Item item) {
        int n = 0;
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (s.isOf(item)) n += s.getCount();
        }
        return n;
    }

    private static void takeFrom(ServerPlayerEntity player, Item item, int amount) {
        for (int i = 0; i < player.getInventory().size() && amount > 0; i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (!s.isOf(item)) continue;
            int take = Math.min(amount, s.getCount());
            s.decrement(take);
            amount -= take;
        }
    }
}
