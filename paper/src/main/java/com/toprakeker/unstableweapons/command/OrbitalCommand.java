package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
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
 * strike &lt;pos&gt; &lt;weapon&gt; | strike crosshair &lt;weapon&gt; | give &lt;targets&gt; &lt;weapon&gt; [amount] [key=value ...]
 * | link &lt;weapon&gt; | link stasis [&lt;pos&gt;] | settings systems &lt;system&gt; ... | wither stop | reload | recipes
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
        root.then(strike());
        root.then(give());
        root.then(link());
        root.then(settings());
        root.then(Commands.literal("wither").requires(OrbitalCommand::admin).then(Commands.literal("stop").executes(c -> {
            int n = ((WitherCannonWeapon) mod().weapons().get("wither")).stopAll();
            return Msg.ok(c.getSource().getSender(), "Stopped " + n + " wither cannon strike(s)");
        })));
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
                        .suggests(WEAPONS).executes(c -> {
                            Player p = player(c.getSource());
                            if (p == null) return Msg.fail(c.getSource().getSender(), "A player is required to run this command here");
                            Block target = Targeting.lookedAtBlock(p);
                            if (target == null) return Msg.fail(c.getSource().getSender(), "No block in crosshair!");
                            return strike(c, target);
                        })))
                .then(Commands.argument("pos", ArgumentTypes.blockPosition()).requires(OrbitalCommand::admin)
                        .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS).executes(c -> {
                            BlockPosition pos = c.getArgument("pos", BlockPositionResolver.class).resolve(c.getSource());
                            World world = c.getSource().getLocation().getWorld();
                            return strike(c, world.getBlockAt(pos.blockX(), pos.blockY(), pos.blockZ()));
                        })));
    }

    private static int strike(CommandContext<CommandSourceStack> c, Block target) {
        var sender = c.getSource().getSender();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(sender, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        var weapons = mod().weapons();
        ItemData.Snapshot none = new ItemData.Snapshot();
        FireResult r = weapons.fire(w, FireRequest.at(target, c.getSource().getExecutor(), weapons.settingsFor(w, none), none,
                FireRequest.Source.COMMAND));
        if (!r.fired()) return Msg.fail(sender, r.message());
        Msg.ok(sender, "Orbital " + w.id() + " fired at " + target.getX() + " " + target.getY() + " " + target.getZ()
                + " (" + r.message() + ")");
        return Math.max(1, r.spawned());
    }

    // ---------------------------------------------------------------- give / link

    private static LiteralArgumentBuilder<CommandSourceStack> give() {
        return Commands.literal("give").requires(OrbitalCommand::admin)
                .then(Commands.argument("targets", ArgumentTypes.players())
                        .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                .executes(c -> give(c, 1, ""))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> give(c, IntegerArgumentType.getInteger(c, "amount"), ""))
                                        .then(Commands.argument("overrides", StringArgumentType.greedyString())
                                                .executes(c -> give(c, IntegerArgumentType.getInteger(c, "amount"),
                                                        StringArgumentType.getString(c, "overrides")))))));
    }

    private static int give(CommandContext<CommandSourceStack> c, int amount, String overridesText) throws CommandSyntaxException {
        var sender = c.getSource().getSender();
        Weapon w = mod().weapons().get(StringArgumentType.getString(c, "weapon"));
        if (w == null) return Msg.fail(sender, "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        Map<String, String> overrides = new LinkedHashMap<>();
        String err = parseOverrides(w, overridesText, overrides);
        if (err != null) return Msg.fail(sender, err);
        List<Player> targets = c.getArgument("targets", PlayerSelectorArgumentResolver.class).resolve(c.getSource());
        for (Player p : targets) {
            for (int i = 0; i < amount; i++) {
                ItemStack stack = ItemData.create(w, pdc -> ItemData.putOverrides(pdc, overrides));
                com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(stack, p); // orbitalOwnership
                for (ItemStack rest : p.getInventory().addItem(stack).values()) p.getWorld().dropItem(p.getLocation(), rest);
            }
        }
        return Msg.ok(sender, "Gave " + amount + " " + w.info().displayName() + " to " + targets.size() + " player(s)"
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

    private static LiteralArgumentBuilder<CommandSourceStack> link() {
        return Commands.literal("link").requires(OrbitalCommand::admin)
                .then(Commands.literal("stasis")
                        .executes(c -> linkStasis(c.getSource(), null))
                        .then(Commands.argument("pos", ArgumentTypes.blockPosition()).executes(c -> linkStasis(c.getSource(),
                                c.getArgument("pos", BlockPositionResolver.class).resolve(c.getSource())))))
                .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                        .executes(c -> link(c.getSource(), StringArgumentType.getString(c, "weapon"))));
    }

    private static int link(CommandSourceStack src, String weaponId) {
        Player p = player(src);
        if (p == null) return Msg.fail(src.getSender(), "A player is required to run this command here");
        Weapon w = mod().weapons().get(weaponId);
        if (w == null) return Msg.fail(src.getSender(), "Unknown weapon! Use one of: " + String.join(", ", mod().weapons().ids()));
        ItemStack held = p.getInventory().getItemInMainHand();
        Material base = switch (w.info().item()) {
            case CROSSBOW -> Material.CROSSBOW;
            case TOTEM -> Material.TOTEM_OF_UNDYING;
            default -> Material.FISHING_ROD;
        };
        if (held.getType() != base) return Msg.fail(src.getSender(), "Hold a " + base.getKey().getKey() + " in your main hand!");
        ItemData.edit(held, pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_WEAPON), PersistentDataType.STRING, w.id());
            pdc.set(ItemData.key(ArsenalIds.ITEM_UUID), PersistentDataType.STRING, java.util.UUID.randomUUID().toString());
        });
        com.toprakeker.unstableweapons.global.OwnerBinding.setOwner(held, p); // orbitalOwnership
        held.editMeta(m -> {
            if (!m.hasDisplayName()) m.displayName(Component.text(w.info().displayName()));
        });
        return Msg.ok(src.getSender(), "Linked the held item to " + w.id());
    }

    private static int linkStasis(CommandSourceStack src, BlockPosition pos) {
        if (link(src, "stasis") == 0) return 0;
        Player p = player(src);
        int x = pos != null ? pos.blockX() : p.getLocation().getBlockX();
        int y = pos != null ? pos.blockY() : p.getLocation().getBlockY();
        int z = pos != null ? pos.blockZ() : p.getLocation().getBlockZ();
        ItemData.edit(p.getInventory().getItemInMainHand(), pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_X), PersistentDataType.INTEGER, x);
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_Y), PersistentDataType.INTEGER, y);
            pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_Z), PersistentDataType.INTEGER, z);
        });
        return Msg.ok(src.getSender(), "Stasis linked to " + x + ", " + y + ", " + z);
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
            systems.then(sys);
        }
        return Commands.literal("settings").requires(OrbitalCommand::admin).then(systems);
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
