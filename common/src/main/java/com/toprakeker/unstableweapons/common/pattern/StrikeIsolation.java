package com.toprakeker.unstableweapons.common.pattern;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Keeps overlapping nuke strikes apart. Every nuke strike gets an id; its TNT carry it as a {@code uw_strike=<id>}
 * tag. A TNT of one strike is not pushed by the explosion of a TNT of ANOTHER strike (OSC {@code nuke
 * isolateStrikes}, on by default), so a second nuke fired before the first one went off keeps its shape. Explosions
 * of the TNT's own strike push it as in vanilla (the measured ring / mushroom shapes include that), and everything
 * else about the blast (blocks, damage to mobs and players) is untouched.
 *
 * <p>Without it: a nuke's TNT lie on the ground (or fall through the last blocks above it) for up to a second
 * before their fuse ends. Blasts of an older strike in the same place throw them around, up to tens of blocks.
 */
public final class StrikeIsolation {

    /** OSC key: TNT of a nuke strike ignore the knockback of other nuke strikes' explosions. */
    public static final String ISOLATE = "nuke.isolateStrikes";
    /** OSC key (debug / tests): one "strike audit" log line per nuke strike. */
    public static final String AUDIT = "nuke.audit";
    public static final String TAG_PREFIX = "uw_strike=";

    // starts at a value that differs per server start, so TNT saved in a chunk before a restart does not share
    // an id with a strike fired after it
    private static final AtomicInteger NEXT = new AtomicInteger((int) (System.currentTimeMillis() / 1000 % 1_000_000) * 1000 + 1);

    private StrikeIsolation() {
    }

    /** A new strike id (never 0). */
    public static int nextId() {
        int id = NEXT.getAndIncrement();
        if (id <= 0) {
            NEXT.set(2);
            return 1;
        }
        return id;
    }

    public static String tag(int strikeId) {
        return TAG_PREFIX + strikeId;
    }

    /** The strike id among an entity's tags, 0 when it has none. */
    public static int idOf(Iterable<String> tags) {
        for (String t : tags) {
            if (t.startsWith(TAG_PREFIX)) {
                try {
                    return Integer.parseInt(t.substring(TAG_PREFIX.length()));
                } catch (NumberFormatException e) {
                    return 0;
                }
            }
        }
        return 0;
    }

    /**
     * @param target strike id of the TNT inside the blast (0 = none)
     * @param source strike id of the TNT that explodes (0 = none)
     * @return true when the blast must not push the target: both belong to a strike, and not to the same one
     */
    public static boolean shields(int target, int source) {
        return target != 0 && source != 0 && target != source;
    }
}
