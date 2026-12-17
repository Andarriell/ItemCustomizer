package fr.andariell.itemcustomizer.edit;

import org.bukkit.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ValuesTest {

    @Test
    void integersAreBounded() {
        assertEquals(12, Values.integer(" 12 ", 1, 99));
        assertNull(Values.integer("0", 1, 99));
        assertNull(Values.integer("100", 1, 99));
        assertNull(Values.integer("douze", 1, 99));
        assertNull(Values.integer("99999999999", 1, 99));
    }

    @Test
    void decimalsAcceptCommaAndRejectInfinity() {
        assertEquals(1.5, Values.decimal("1,5", 0, 10));
        assertEquals(-2.0, Values.decimal("-2", -10, 10));
        assertNull(Values.decimal("NaN", -10, 10));
        assertNull(Values.decimal("Infinity", -1e9, 1e9));
        assertNull(Values.decimal("11", 0, 10));
    }

    @Test
    void keysDefaultToMinecraftNamespace() {
        assertEquals("minecraft:diamond", Values.key("Diamond").asString());
        assertEquals("monpack:epee_feu", Values.key("monpack:epee_feu").asString());
        assertEquals("monpack:armes/epee", Values.key("monpack:armes/epee").asString());
        assertNull(Values.key("../../etc"));
        assertNull(Values.key("avec espace"));
        assertNull(Values.key("#minecraft:is_fire"));
        assertNull(Values.key("a:b:c"));
    }

    @Test
    void colorsInSeveralFormats() {
        assertEquals(Color.fromRGB(0xff8800), Values.color("#FF8800"));
        assertEquals(Color.fromRGB(0xff8800), Values.color("ff8800"));
        assertEquals(Color.fromRGB(255, 136, 0), Values.color("255 136 0"));
        assertEquals(Color.fromRGB(255, 136, 0), Values.color("255, 136, 0"));
        assertNull(Values.color("256 0 0"));
        assertNull(Values.color("#ff88"));
        assertEquals("#ff8800", Values.hex(Color.fromRGB(0xff8800)));
    }

    @Test
    void times() {
        assertEquals("0 s", Values.time(0));
        assertEquals("0.5 s", Values.time(0.5));
        assertEquals("45 s", Values.time(45));
        assertEquals("1 min", Values.time(60));
        assertEquals("2 min 30 s", Values.time(150));
        assertEquals("1 h 05 min", Values.time(3900));
        assertEquals("24 h", Values.time(86_400));
        assertEquals("1 s", Values.ticks(20));
        assertEquals("0.05 s", Values.ticks(1));
    }

    @Test
    void numbersWithoutUselessDecimals() {
        assertEquals("2", Values.number(2.0));
        assertEquals("1.5", Values.number(1.5));
        assertEquals("-3", Values.number(-3));
    }
}
