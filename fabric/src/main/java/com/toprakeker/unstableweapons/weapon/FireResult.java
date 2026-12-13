package com.toprakeker.unstableweapons.weapon;

/**
 * @param fired   false when the weapon refused (wrong dimension, no shooter, ...)
 * @param spawned entities spawned right now (-1 when scheduled for later)
 * @param message short human readable summary / reason
 */
public record FireResult(boolean fired, int spawned, String message) {

    public static FireResult ok(int spawned, String message) {
        return new FireResult(true, spawned, message);
    }

    public static FireResult fail(String message) {
        return new FireResult(false, 0, message);
    }
}
