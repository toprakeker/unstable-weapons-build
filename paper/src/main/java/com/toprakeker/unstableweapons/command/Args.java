package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.command.arg.KeyArgument;
import com.toprakeker.unstableweapons.command.arg.PositionArgument;
import com.toprakeker.unstableweapons.command.arg.SelectorArgument;
import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.FinePosition;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * Argument types that need the server (selectors, positions, keys). The trees use these types; with Paper's
 * Brigadier API they are swapped for the native ones when registered, and the values come back as Paper resolvers,
 * which {@link Native} turns into players / positions. Without it the types here parse the input themselves.
 */
public final class Args {

    /** Resolves values of Paper's native argument types (set by the Brigadier command platform). */
    public interface Native {
        List<Player> players(Object value, CommandSource src) throws CommandSyntaxException;

        List<Entity> entities(Object value, CommandSource src) throws CommandSyntaxException;

        BlockPosition blockPosition(Object value, CommandSource src) throws CommandSyntaxException;

        FinePosition finePosition(Object value, CommandSource src) throws CommandSyntaxException;
    }

    private static Native nativeArgs;

    private Args() {
    }

    public static void useNative(Native n) {
        nativeArgs = n;
    }

    public static ArgumentType<SelectorArgument.Input> player() {
        return new SelectorArgument(SelectorArgument.Kind.PLAYER);
    }

    public static ArgumentType<SelectorArgument.Input> players() {
        return new SelectorArgument(SelectorArgument.Kind.PLAYERS);
    }

    public static ArgumentType<SelectorArgument.Input> entity() {
        return new SelectorArgument(SelectorArgument.Kind.ENTITY);
    }

    public static ArgumentType<SelectorArgument.Input> entities() {
        return new SelectorArgument(SelectorArgument.Kind.ENTITIES);
    }

    public static ArgumentType<PositionArgument.Input> blockPosition() {
        return new PositionArgument(true);
    }

    public static ArgumentType<PositionArgument.Input> finePosition() {
        return new PositionArgument(false);
    }

    public static ArgumentType<NamespacedKey> namespacedKey() {
        return new KeyArgument();
    }

    // ------------------------------------------------------------------ values

    public static List<Player> players(CommandContext<CommandSource> c, String name) throws CommandSyntaxException {
        Object v = c.getArgument(name, Object.class);
        if (v instanceof SelectorArgument.Input in) return in.players(c.getSource());
        return nativeArgs.players(v, c.getSource());
    }

    public static List<Entity> entities(CommandContext<CommandSource> c, String name) throws CommandSyntaxException {
        Object v = c.getArgument(name, Object.class);
        if (v instanceof SelectorArgument.Input in) return in.entities(c.getSource());
        return nativeArgs.entities(v, c.getSource());
    }

    public static BlockPosition blockPosition(CommandContext<CommandSource> c, String name) throws CommandSyntaxException {
        Object v = c.getArgument(name, Object.class);
        if (v instanceof PositionArgument.Input in) return in.block(c.getSource());
        return nativeArgs.blockPosition(v, c.getSource());
    }

    public static FinePosition finePosition(CommandContext<CommandSource> c, String name) throws CommandSyntaxException {
        Object v = c.getArgument(name, Object.class);
        if (v instanceof PositionArgument.Input in) return in.fine(c.getSource());
        return nativeArgs.finePosition(v, c.getSource());
    }

    public static NamespacedKey namespacedKey(CommandContext<CommandSource> c, String name) {
        return c.getArgument(name, NamespacedKey.class);
    }
}
