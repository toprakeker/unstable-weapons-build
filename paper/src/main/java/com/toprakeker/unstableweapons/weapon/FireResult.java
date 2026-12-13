package com.toprakeker.unstableweapons.weapon;

/** @param spawned entities spawned right now (-1 when scheduled) */
public record FireResult(boolean fired, int spawned, String message) {

    public static FireResult ok(int spawned, String message) {
        return new FireResult(true, spawned, message);
    }

    public static FireResult fail(String message) {
        return new FireResult(false, 0, message);
    }
}
