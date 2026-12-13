package com.toprakeker.unstableweapons.common;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DurationParserTest {

    @Test
    void specialValues() {
        assertEquals(DurationParser.Kind.KICK, DurationParser.parse("-2").kind());
        assertEquals(DurationParser.Kind.PERMANENT, DurationParser.parse("-1").kind());
        assertEquals("Kick (no ban)", DurationParser.parse("-2").describe());
        assertEquals("Permanent", DurationParser.parse("-1").describe());
    }

    @Test
    void unitsAndSeconds() {
        assertEquals(45, DurationParser.parse("45s").seconds());
        assertEquals(1800, DurationParser.parse("30m").seconds());
        assertEquals(7200, DurationParser.parse("2h").seconds());
        assertEquals(7 * 86400, DurationParser.parse("7d").seconds());
        assertEquals(60, DurationParser.parse("1M").seconds());
    }

    @Test
    void descriptions() {
        assertEquals("1 Hour", DurationParser.parse("1h").describe());
        assertEquals("2 Hours", DurationParser.parse("2h").describe());
        assertEquals("1 Day", DurationParser.parse("1d").describe());
        assertEquals("7 Days", DurationParser.parse("7d").describe());
        assertEquals("30 Minutes", DurationParser.parse("30m").describe());
        assertEquals("45 Seconds", DurationParser.parse("45s").describe());
    }

    @Test
    void invalid() {
        for (String bad : new String[] {"", "s", "abc", "10", "0s", "-5s", "1.5h", "1w", "-3", null, "99999999999s"}) {
            assertNull(DurationParser.parse(bad), String.valueOf(bad));
        }
    }

    @Test
    void timedOnly() {
        assertNull(DurationParser.parseTimed("-1"));
        assertNotNull(DurationParser.parseTimed("4s"));
    }
}
