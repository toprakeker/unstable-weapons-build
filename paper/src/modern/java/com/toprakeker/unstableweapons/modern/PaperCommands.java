package com.toprakeker.unstableweapons.modern;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedArgument;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.toprakeker.unstableweapons.command.Args;
import com.toprakeker.unstableweapons.command.CommandPlatform;
import com.toprakeker.unstableweapons.command.CommandSource;
import com.toprakeker.unstableweapons.command.arg.KeyArgument;
import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.command.arg.PositionArgument;
import com.toprakeker.unstableweapons.command.arg.SelectorArgument;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import io.papermc.paper.command.brigadier.argument.resolvers.BlockPositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.FinePositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.EntitySelectorArgumentResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.FinePosition;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper 1.20.6+: registers the trees through LifecycleEvents.COMMANDS. Each node is copied onto Paper's source type
 * and our server-side argument types become Paper's native ones (client-side selector / position syntax).
 */
public final class PaperCommands implements CommandPlatform, Args.Native {

    /** ArgumentTypes.finePosition: 1.21+ (not in 1.20.6). */
    private static final boolean FINE_POSITION =
            Compat.present("io.papermc.paper.command.brigadier.argument.resolvers.FinePositionResolver");

    /** Our argument type parsed on the server, shown to the client as a native one. */
    private record ServerParsed<T, N>(ArgumentType<T> ours, ArgumentType<N> nativeType) implements CustomArgumentType<T, N> {
        @Override
        public T parse(StringReader reader) throws CommandSyntaxException {
            return ours.parse(reader);
        }

        @Override
        public ArgumentType<N> getNativeType() {
            return nativeType;
        }
    }

    @Override
    public void register(JavaPlugin plugin, List<Tree> trees) {
        Args.useNative(this);
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            for (Tree t : trees) {
                event.registrar().register(convertLiteral(t.root()), t.description(), List.of());
            }
        });
    }

    // ------------------------------------------------------------------ tree copy

    private static LiteralCommandNode<CommandSourceStack> convertLiteral(LiteralCommandNode<CommandSource> node) {
        return (LiteralCommandNode<CommandSourceStack>) convert(node).build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ArgumentBuilder<CommandSourceStack, ?> convert(CommandNode<CommandSource> node) {
        ArgumentBuilder<CommandSourceStack, ?> b;
        if (node instanceof LiteralCommandNode<CommandSource> lit) {
            b = Commands.literal(lit.getLiteral());
        } else {
            ArgumentCommandNode<CommandSource, ?> arg = (ArgumentCommandNode<CommandSource, ?>) node;
            RequiredArgumentBuilder<CommandSourceStack, ?> rb = Commands.argument(arg.getName(), nativeType(arg.getType()));
            SuggestionProvider<CommandSource> ours = arg.getCustomSuggestions();
            if (ours != null) rb.suggests((c, sb) -> ours.getSuggestions(context(c), sb));
            b = rb;
        }
        var requirement = node.getRequirement();
        b.requires(s -> requirement.test(new Source(s)));
        var command = node.getCommand();
        if (command != null) b.executes(c -> command.run(context(c)));
        for (CommandNode<CommandSource> child : node.getChildren()) b.then((ArgumentBuilder) convert(child));
        return b;
    }

    private static ArgumentType<?> nativeType(ArgumentType<?> t) {
        if (t instanceof SelectorArgument s) {
            return switch (s.kind()) {
                case PLAYER -> ArgumentTypes.player();
                case PLAYERS -> ArgumentTypes.players();
                case ENTITY -> ArgumentTypes.entity();
                case ENTITIES -> ArgumentTypes.entities();
            };
        }
        if (t instanceof PositionArgument p) {
            if (p.block()) return ArgumentTypes.blockPosition();
            // finePosition(false) = finePosition() of newer Paper. 1.20.6 has no fine position argument: our parser
            // runs on the server, the client sees a block position (decimals are still accepted)
            if (FINE_POSITION) return ArgumentTypes.finePosition(false);
            return new ServerParsed<>(p, ArgumentTypes.blockPosition());
        }
        if (t instanceof KeyArgument) return ArgumentTypes.namespacedKey();
        return t; // Brigadier's own types
    }

    /** The same context on our source type: the parsed argument values are carried over by name. */
    private static CommandContext<CommandSource> context(CommandContext<CommandSourceStack> c) {
        Map<String, ParsedArgument<CommandSource, ?>> args = new LinkedHashMap<>();
        for (ParsedCommandNode<CommandSourceStack> pn : c.getNodes()) {
            if (pn.getNode() instanceof ArgumentCommandNode<CommandSourceStack, ?> a) {
                args.put(a.getName(), new ParsedArgument<>(pn.getRange().getStart(), pn.getRange().getEnd(),
                        c.getArgument(a.getName(), Object.class)));
            }
        }
        return new CommandContext<>(new Source(c.getSource()), c.getInput(), args, null, null, List.of(), c.getRange(),
                null, null, false);
    }

    /** Paper's source stack seen as our command source. */
    record Source(CommandSourceStack stack) implements CommandSource {
        @Override
        public CommandSender getSender() {
            return stack.getSender();
        }

        @Override
        public Location getLocation() {
            return stack.getLocation();
        }

        @Override
        public Entity getExecutor() {
            return stack.getExecutor();
        }
    }

    private static CommandSourceStack stack(CommandSource src) {
        return ((Source) src).stack();
    }

    // ------------------------------------------------------------------ native values

    @Override
    public List<Player> players(Object value, CommandSource src) throws CommandSyntaxException {
        return ((PlayerSelectorArgumentResolver) value).resolve(stack(src));
    }

    @Override
    public List<Entity> entities(Object value, CommandSource src) throws CommandSyntaxException {
        return ((EntitySelectorArgumentResolver) value).resolve(stack(src));
    }

    @Override
    public BlockPosition blockPosition(Object value, CommandSource src) throws CommandSyntaxException {
        return ((BlockPositionResolver) value).resolve(stack(src));
    }

    @Override
    public FinePosition finePosition(Object value, CommandSource src) throws CommandSyntaxException {
        return ((FinePositionResolver) value).resolve(stack(src));
    }
}
