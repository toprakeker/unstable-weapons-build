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
import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.FinePosition;
import io.papermc.paper.math.Position;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;

/**
 * x y z with vanilla's ~ (relative) and ^ (local, left up forwards) notation, resolved against the command source.
 * Block positions take whole numbers unless relative; fine positions are not centred (like Paper's finePosition()).
 */
public final class PositionArgument implements ArgumentType<PositionArgument.Input> {

    private static final SimpleCommandExceptionType INCOMPLETE =
            new SimpleCommandExceptionType(new LiteralMessage("Incomplete (expected 3 coordinates)"));
    private static final SimpleCommandExceptionType MIXED =
            new SimpleCommandExceptionType(new LiteralMessage("Cannot mix world & local coordinates (everything must either use ^ or not)"));

    private final boolean block;

    public PositionArgument(boolean block) {
        this.block = block;
    }

    public boolean block() {
        return block;
    }

    record Coord(boolean relative, double value) {
        double at(double base) {
            return relative ? base + value : value;
        }
    }

    public record Input(Coord x, Coord y, Coord z, boolean local) {

        public FinePosition fine(CommandSource src) {
            Location base = src.getLocation();
            if (!local) return Position.fine(x.at(base.getX()), y.at(base.getY()), z.at(base.getZ()));
            // vanilla LocalCoordinates: x = left, y = up, z = forwards, from the source's rotation
            double yaw = Math.toRadians(base.getYaw() + 90f);
            double pitch = Math.toRadians(-base.getPitch());
            double pitchUp = Math.toRadians(-base.getPitch() + 90f);
            double[] fwd = {Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch)};
            double[] up = {Math.cos(yaw) * Math.cos(pitchUp), Math.sin(pitchUp), Math.sin(yaw) * Math.cos(pitchUp)};
            double[] left = {
                    -(fwd[1] * up[2] - fwd[2] * up[1]),
                    -(fwd[2] * up[0] - fwd[0] * up[2]),
                    -(fwd[0] * up[1] - fwd[1] * up[0])};
            double[] d = new double[3];
            for (int i = 0; i < 3; i++) d[i] = fwd[i] * z.value + up[i] * y.value + left[i] * x.value;
            return Position.fine(base.getX() + d[0], base.getY() + d[1], base.getZ() + d[2]);
        }

        public BlockPosition block(CommandSource src) {
            FinePosition f = fine(src);
            return Position.block((int) Math.floor(f.x()), (int) Math.floor(f.y()), (int) Math.floor(f.z()));
        }
    }

    @Override
    public Input parse(StringReader r) throws CommandSyntaxException {
        int start = r.getCursor();
        boolean local = r.canRead() && r.peek() == '^';
        Coord[] c = new Coord[3];
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                if (!r.canRead() || r.peek() != ' ') {
                    r.setCursor(start);
                    throw INCOMPLETE.createWithContext(r);
                }
                r.skip();
            }
            if (!r.canRead()) {
                r.setCursor(start);
                throw INCOMPLETE.createWithContext(r);
            }
            boolean caret = r.peek() == '^';
            if (caret != local) {
                r.setCursor(start);
                throw MIXED.createWithContext(r);
            }
            boolean relative = caret || r.peek() == '~';
            if (relative) r.skip();
            double v = 0;
            if (r.canRead() && r.peek() != ' ') {
                v = block && !relative ? r.readInt() : r.readDouble();
            } else if (!relative) {
                r.setCursor(start);
                throw INCOMPLETE.createWithContext(r);
            }
            c[i] = new Coord(relative, v);
        }
        return new Input(c[0], c[1], c[2], local);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder b) {
        String typed = b.getRemaining();
        for (String s : List.of("~ ~ ~", "^ ^ ^")) if (s.startsWith(typed)) b.suggest(s);
        return b.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("0 0 0", "~ ~ ~", "^ ^ ^", "~1 ~-2 ~");
    }
}
