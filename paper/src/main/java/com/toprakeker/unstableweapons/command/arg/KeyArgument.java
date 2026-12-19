package com.toprakeker.unstableweapons.command.arg;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import org.bukkit.NamespacedKey;

/** A namespaced id such as minecraft:speed (no namespace = minecraft). */
public final class KeyArgument implements ArgumentType<NamespacedKey> {

    private static final SimpleCommandExceptionType INVALID = new SimpleCommandExceptionType(new LiteralMessage("Invalid ID"));

    @Override
    public NamespacedKey parse(StringReader r) throws CommandSyntaxException {
        int start = r.getCursor();
        while (r.canRead() && allowed(r.peek())) r.skip();
        NamespacedKey key = NamespacedKey.fromString(r.getString().substring(start, r.getCursor()));
        if (key == null) {
            r.setCursor(start);
            throw INVALID.createWithContext(r);
        }
        return key;
    }

    private static boolean allowed(char c) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || c == ':' || c == '/';
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("foo", "foo:bar", "012");
    }
}
