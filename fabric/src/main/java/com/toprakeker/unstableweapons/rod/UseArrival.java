package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.common.rod.RodUseGate;

/**
 * When the "use item" packet being handled arrived. The packet is stamped on the network thread as it is decoded
 * ({@code UseItemArrivalMixin}); the handler puts the stamp here for the duration of the use, and RodHandler takes it.
 * A held use button repeats every 4 client ticks, so arrival gaps tell a repeat from a new click even when a lag
 * tick made the server handle several uses in one burst.
 */
public final class UseArrival {

    /** Implemented by PlayerInteractItemC2SPacket through the mixin. */
    public interface Stamped {
        long uw$arrivalMs();
    }

    private static final ThreadLocal<long[]> CURRENT = ThreadLocal.withInitial(() -> new long[] {RodUseGate.UNKNOWN});

    private UseArrival() {
    }

    public static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    public static void set(long arrivalMs) {
        CURRENT.get()[0] = arrivalMs;
    }

    /** The arrival of the use being handled on this thread, or {@link RodUseGate#UNKNOWN} (fake players, other paths). */
    public static long take() {
        long[] c = CURRENT.get();
        long v = c[0];
        c[0] = RodUseGate.UNKNOWN;
        return v;
    }
}
