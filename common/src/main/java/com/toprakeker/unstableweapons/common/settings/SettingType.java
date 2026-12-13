package com.toprakeker.unstableweapons.common.settings;

/** Value kinds a {@link SettingKey} can hold; decides parsing, persistence and the Brigadier argument type. */
public enum SettingType {
    /** Boolean; accepts enabled/disabled, true/false, on/off. */
    BOOL,
    /** Integer with inclusive min/max. */
    INT,
    /** Double with inclusive min/max. */
    DOUBLE,
    /** Free text (greedy argument), optionally validated. */
    STRING,
    /** One word out of a (possibly dynamic) list, e.g. the ids of a pattern registry. */
    CHOICE
}
