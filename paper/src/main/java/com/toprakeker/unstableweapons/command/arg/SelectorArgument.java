package com.toprakeker.unstableweapons.command.arg;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.toprakeker.unstableweapons.command.CommandSource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * A player name or a vanilla selector (@a, @p[distance=..5], ...), resolved by the server's own selector parser
 * (Bukkit.selectEntities). Used where Paper's native entity arguments are missing (before 1.20.6).
 */
public final class SelectorArgument implements ArgumentType<SelectorArgument.Input> {

    public enum Kind {
        PLAYER(true, true), PLAYERS(false, true), ENTITY(true, false), ENTITIES(false, false);

        final boolean single;
        final boolean playersOnly;

        Kind(boolean single, boolean playersOnly) {
            this.single = single;
            this.playersOnly = playersOnly;
        }
    }

    private final Kind kind;

    public SelectorArgument(Kind kind) {
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public record Input(String text, Kind kind) {

        public List<Entity> entities(CommandSource src) throws CommandSyntaxException {
            List<Entity> found;
            try {
                found = Bukkit.selectEntities(src.getSender(), text);
            } catch (IllegalArgumentException e) {
                throw error(e.getMessage() == null ? "Invalid selector " + text : e.getMessage());
            }
            if (kind.playersOnly) {
                for (Entity e : found) {
                    if (!(e instanceof Player)) {
                        throw error("Only players may be affected by this command, but the provided selector includes entities");
                    }
                }
            }
            if (found.isEmpty()) throw error(kind.playersOnly ? "No player was found" : "No entity was found");
            if (kind.single && found.size() > 1) {
                throw error(kind.playersOnly ? "Only one player is allowed, but the provided selector allows more than one"
                        : "Only one entity is allowed, but the provided selector allows more than one");
            }
            return found;
        }

        public List<Player> players(CommandSource src) throws CommandSyntaxException {
            List<Player> out = new ArrayList<>();
            for (Entity e : entities(src)) if (e instanceof Player p) out.add(p);
            return out;
        }
    }

    static CommandSyntaxException error(String message) {
        return new SimpleCommandExceptionType(new LiteralMessage(message)).create();
    }

    @Override
    public Input parse(StringReader r) throws CommandSyntaxException {
        int start = r.getCursor();
        if (r.canRead() && r.peek() == '@') {
            r.skip();
            if (r.canRead()) r.skip();
            if (r.canRead() && r.peek() == '[') {
                int depth = 0;
                boolean quoted = false;
                while (r.canRead()) {
                    char ch = r.read();
                    if (ch == '"') quoted = !quoted;
                    else if (!quoted && ch == '[') depth++;
                    else if (!quoted && ch == ']' && --depth == 0) break;
                }
                if (depth != 0) {
                    r.setCursor(start);
                    throw new SimpleCommandExceptionType(new LiteralMessage("Expected end of options")).createWithContext(r);
                }
            }
        } else {
            while (r.canRead() && r.peek() != ' ') r.skip();
        }
        String text = r.getString().substring(start, r.getCursor());
        if (text.isEmpty()) {
            throw new SimpleCommandExceptionType(new LiteralMessage("Expected a player name or selector")).createWithContext(r);
        }
        return new Input(text, kind);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder b) {
        String typed = b.getRemaining().toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>(kind.single ? List.of("@p", "@r", "@s") : List.of("@a", "@p", "@r", "@s"));
        if (!kind.playersOnly) options.add("@e");
        for (Player p : Bukkit.getOnlinePlayers()) options.add(p.getName());
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(typed)) b.suggest(o);
        return b.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("Player", "@a", "@p");
    }
}
