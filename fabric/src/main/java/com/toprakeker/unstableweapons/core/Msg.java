package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.common.settings.Feedback;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Command feedback: green on success, red on error, white for listings (TOS style). */
public final class Msg {

    public static final Feedback<ServerCommandSource> FEEDBACK = new Feedback<>() {
        @Override
        public void ok(ServerCommandSource src, String message) {
            Msg.ok(src, message);
        }

        @Override
        public void fail(ServerCommandSource src, String message) {
            Msg.fail(src, message);
        }

        @Override
        public void info(ServerCommandSource src, String message) {
            src.sendFeedback(() -> Text.literal(message), false);
        }
    };

    private Msg() {
    }

    public static int ok(ServerCommandSource src, String text) {
        src.sendFeedback(() -> Text.literal(text).formatted(Formatting.GREEN), false);
        return 1;
    }

    public static int fail(ServerCommandSource src, String text) {
        src.sendError(Text.literal(text).formatted(Formatting.RED));
        return 0;
    }
}
