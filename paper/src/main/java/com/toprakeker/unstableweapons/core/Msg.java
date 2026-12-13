package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.common.settings.Feedback;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

/** Command feedback: green on success, red on error, white for listings. */
public final class Msg {

    public static final Feedback<CommandSourceStack> FEEDBACK = new Feedback<>() {
        @Override
        public void ok(CommandSourceStack src, String message) {
            Msg.ok(src.getSender(), message);
        }

        @Override
        public void fail(CommandSourceStack src, String message) {
            Msg.fail(src.getSender(), message);
        }

        @Override
        public void info(CommandSourceStack src, String message) {
            src.getSender().sendMessage(Component.text(message));
        }
    };

    private Msg() {
    }

    public static int ok(CommandSender s, String text) {
        s.sendMessage(Component.text(text, NamedTextColor.GREEN));
        return 1;
    }

    public static int fail(CommandSender s, String text) {
        s.sendMessage(Component.text(text, NamedTextColor.RED));
        return 0;
    }
}
