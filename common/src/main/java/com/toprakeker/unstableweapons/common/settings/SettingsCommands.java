package com.toprakeker.unstableweapons.common.settings;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Builds Brigadier sub-trees from a {@link SettingsSchema}; generic in the command source so the same code serves
 * Fabric (ServerCommandSource) and Paper (CommandSourceStack). Dotted keys become literal chains:
 * key "nuke.size" under {@code parent} gives {@code parent nuke size [<value>]} (no value: show the current one).
 * Every parent also gets {@code list} and {@code reset}.
 */
public final class SettingsCommands {

    private SettingsCommands() {
    }

    /**
     * @param settings resolves the value set to edit (global config, a weapon system, a player's preset, ...)
     * @param onChange called after every successful change / reset (save the config here)
     */
    public static <S> void attach(ArgumentBuilder<S, ?> parent, SettingsSchema schema,
                                  Function<CommandContext<S>, Settings> settings, Feedback<S> fb,
                                  Consumer<CommandContext<S>> onChange) {
        Node root = new Node("");
        for (SettingKey k : schema.keys()) {
            Node n = root;
            for (String part : k.path().split("\\.")) n = n.children.computeIfAbsent(part, Node::new);
            n.key = k;
        }
        parent.then(LiteralArgumentBuilder.<S>literal("list").executes(c -> {
            fb.info(c.getSource(), "--- " + schema.id() + " ---");
            for (String line : settings.apply(c).describe()) fb.info(c.getSource(), line);
            return 1;
        }));
        parent.then(LiteralArgumentBuilder.<S>literal("reset").executes(c -> {
            settings.apply(c).reset();
            onChange.accept(c);
            fb.ok(c.getSource(), schema.id() + " settings reset to defaults");
            return 1;
        }));
        if (!schema.presets().isEmpty()) {
            LiteralArgumentBuilder<S> pre = LiteralArgumentBuilder.<S>literal("preset").executes(c -> {
                Settings s = settings.apply(c);
                for (SettingsSchema.Preset p : schema.presets()) {
                    fb.info(c.getSource(), p.name() + (schema.matches(p, s) ? " (active)" : "") + ": " + p.summary());
                }
                return 1;
            });
            for (SettingsSchema.Preset p : schema.presets()) {
                pre.then(LiteralArgumentBuilder.<S>literal(p.name()).executes(c -> {
                    String err = settings.apply(c).applyPreset(p.name());
                    if (err != null) {
                        fb.fail(c.getSource(), err);
                        return 0;
                    }
                    onChange.accept(c);
                    fb.ok(c.getSource(), schema.id() + " preset " + p.name() + " set: " + p.summary());
                    return 1;
                }));
            }
            parent.then(pre);
        }
        for (Node child : root.children.values()) parent.then(build(child, settings, fb, onChange));
    }

    private static final class Node {
        final String name;
        SettingKey key;
        final Map<String, Node> children = new LinkedHashMap<>();

        Node(String name) {
            this.name = name;
        }
    }

    private static <S> LiteralArgumentBuilder<S> build(Node node, Function<CommandContext<S>, Settings> settings,
                                                       Feedback<S> fb, Consumer<CommandContext<S>> onChange) {
        LiteralArgumentBuilder<S> lit = LiteralArgumentBuilder.literal(node.name);
        SettingKey k = node.key;
        if (k != null) {
            lit.executes(c -> {
                fb.info(c.getSource(), k.path() + " = " + settings.apply(c).format(k.path())
                        + (k.description() == null ? "" : "  (" + k.description() + ")"));
                return 1;
            });
            RequiredArgumentBuilder<S, ?> arg = RequiredArgumentBuilder.<S, Object>argument("value", argType(k))
                    .suggests(suggest(k))
                    .executes(c -> {
                        String raw = String.valueOf(c.getArgument("value", Object.class));
                        Settings s = settings.apply(c);
                        String err = s.set(k.path(), raw);
                        if (err != null) {
                            fb.fail(c.getSource(), err);
                            return 0;
                        }
                        onChange.accept(c);
                        fb.ok(c.getSource(), k.path() + " set to: " + s.format(k.path()));
                        return 1;
                    });
            lit.then(arg);
        }
        for (Node child : node.children.values()) lit.then(build(child, settings, fb, onChange));
        return lit;
    }

    @SuppressWarnings("unchecked")
    private static ArgumentType<Object> argType(SettingKey k) {
        ArgumentType<?> t = switch (k.type()) {
            case INT -> IntegerArgumentType.integer((int) k.min(), (int) k.max());
            case DOUBLE -> DoubleArgumentType.doubleArg(k.min(), k.max());
            case STRING -> StringArgumentType.greedyString();
            case BOOL, CHOICE -> StringArgumentType.word();
        };
        return (ArgumentType<Object>) t;
    }

    private static <S> SuggestionProvider<S> suggest(SettingKey k) {
        return (c, b) -> suggestMatching(k.suggestions(), b);
    }

    /** Offers every option that starts with what was typed (case-insensitive). */
    public static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestMatching(
            List<String> options, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        String typed = b.getRemaining().toLowerCase(Locale.ROOT);
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(typed)) b.suggest(o);
        return b.buildFuture();
    }
}
