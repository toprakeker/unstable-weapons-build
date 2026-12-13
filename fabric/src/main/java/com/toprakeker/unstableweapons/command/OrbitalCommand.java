package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.Recipe;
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
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * The /orbital tree. Each branch is built by its own method; later agents add branches (magazine, wolf summon,
 * permissions trust, nullTotem, settings displayName/preset, ...) by adding a method and one {@code root.then(...)}
 * line in {@link #register}. Weapon systems get their settings commands automatically from ArsenalSchemas.
 * <pre>
 * /orbital strike &lt;pos&gt; &lt;weapon&gt;            (op)    fire at a block with the current settings
 * /orbital strike crosshair &lt;weapon&gt;       (trusted) fire at the block you look at
 * /orbital give &lt;targets&gt; &lt;weapon&gt; [amount] [key=value ...]   (op) one-use weapon items, optional overrides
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
        root.then(strike());
        root.then(give());
        root.then(link());
        root.then(settings());
        root.then(CommandManager.literal("wither").requires(OrbitalCommand::admin)
                .then(CommandManager.literal("stop").executes(c -> {
                    int n = ((WitherCannonWeapon) mod().weapons().get("wither")).stopAll();
                    return Msg.ok(c.getSource(), "Stopped " + n + " wither cannon strike(s)");
                })));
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

    // ---------------------------------------------------------------- strike

    private static LiteralArgumentBuilder<ServerCommandSource> strike() {
        return CommandManager.literal("strike").requires(OrbitalCommand::user)
                .then(CommandManager.literal("crosshair").then(CommandManager.argument("weapon", StringArgumentType.word())
                        .suggests(WEAPONS).executes(c -> {
                            ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                            BlockPos target = Targeting.lookedAtBlock(p);
                            if (target == null) return Msg.fail(c.getSource(), "No block in crosshair!");
                            return strike(c, target);
                        })))
                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos()).requires(OrbitalCommand::admin)
                        .then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                .executes(c -> strike(c, BlockPosArgumentType.getBlockPos(c, "pos")))));
    }

    private static int strike(CommandContext<ServerCommandSource> c, BlockPos target) {
        ServerCommandSource src = c.getSource();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(src, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        var weapons = mod().weapons();
        FireResult r = weapons.fire(w, new FireRequest(src.getWorld(), target, FireRequest.topCentre(target),
                src.getEntity(), weapons.settingsFor(w, new NbtCompound()), new NbtCompound(), FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(src, r.message());
        Msg.ok(src, "Orbital " + w.id() + " fired at " + target.getX() + " " + target.getY() + " " + target.getZ()
                + " (" + r.message() + ")");
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- give / link

    private static LiteralArgumentBuilder<ServerCommandSource> give() {
        return CommandManager.literal("give").requires(OrbitalCommand::admin)
                .then(CommandManager.argument("targets", EntityArgumentType.players())
                        .then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                .executes(c -> give(c, 1, ""))
                                .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> give(c, IntegerArgumentType.getInteger(c, "amount"), ""))
                                        .then(CommandManager.argument("overrides", StringArgumentType.greedyString())
                                                .executes(c -> give(c, IntegerArgumentType.getInteger(c, "amount"),
                                                        StringArgumentType.getString(c, "overrides")))))));
    }

    private static int give(CommandContext<ServerCommandSource> c, int amount, String overridesText)
            throws CommandSyntaxException {
        ServerCommandSource src = c.getSource();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(src, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        Map<String, String> overrides = new LinkedHashMap<>();
        String err = parseOverrides(w, overridesText, overrides);
        if (err != null) return Msg.fail(src, err);
        Collection<ServerPlayerEntity> targets = EntityArgumentType.getPlayers(c, "targets");
        for (ServerPlayerEntity p : targets) {
            for (int i = 0; i < amount; i++) {
                ItemStack stack = ItemData.create(w, data -> ItemData.putOverrides(data, overrides));
                com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(stack, p); // orbitalOwnership
                if (!p.getInventory().insertStack(stack)) p.dropItem(stack, false);
            }
        }
        return Msg.ok(src, "Gave " + amount + " " + w.info().displayName() + " to " + targets.size() + " player(s)"
                + (overrides.isEmpty() ? "" : " with " + overrides));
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
            if (k == null) return "Unknown " + schema.id() + " setting '" + key + "'";
            try {
                out.put(key, k.format(k.parse(value)));
            } catch (IllegalArgumentException e) {
                return e.getMessage();
            }
        }
        return null;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> link() {
        return CommandManager.literal("link").requires(OrbitalCommand::admin)
                .then(CommandManager.literal("stasis")
                        .executes(c -> linkStasis(c.getSource(), null))
                        .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                .executes(c -> linkStasis(c.getSource(), BlockPosArgumentType.getBlockPos(c, "pos")))))
                .then(CommandManager.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                        .executes(c -> link(c.getSource(), StringArgumentType.getString(c, "weapon"))));
    }

    private static int link(ServerCommandSource src, String weaponId) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        Weapon w = mod().weapons().get(weaponId);
        if (w == null) return Msg.fail(src, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        ItemStack held = p.getMainHandStack();
        Item base = switch (w.info().item()) {
            case CROSSBOW -> Items.CROSSBOW;
            case TOTEM -> Items.TOTEM_OF_UNDYING;
            default -> Items.FISHING_ROD;
        };
        if (!held.isOf(base)) return Msg.fail(src, "Hold a " + Registries.ITEM.getId(base).getPath() + " in your main hand!");
        ItemStack fresh = ItemData.create(w, d -> { });
        ItemData.edit(held, d -> {
            NbtCompound made = ItemData.read(fresh);
            for (String k : made.getKeys()) d.put(k, made.get(k));
        });
        com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(held, p); // orbitalOwnership
        if (!held.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) {
            held.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, Text.literal(w.info().displayName()));
        }
        return Msg.ok(src, "Linked the held item to " + w.id());
    }

    private static int linkStasis(ServerCommandSource src, BlockPos pos) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        int r = link(src, "stasis");
        if (r == 0) return 0;
        BlockPos dest = pos != null ? pos : p.getBlockPos();
        ItemData.edit(p.getStackInHand(Hand.MAIN_HAND), d -> {
            d.putInt(ArsenalIds.ITEM_STASIS_X, dest.getX());
            d.putInt(ArsenalIds.ITEM_STASIS_Y, dest.getY());
            d.putInt(ArsenalIds.ITEM_STASIS_Z, dest.getZ());
        });
        return Msg.ok(src, "Stasis linked to " + dest.toShortString());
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
            systems.then(sys);
        }
        return CommandManager.literal("settings").requires(OrbitalCommand::admin).then(systems);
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
