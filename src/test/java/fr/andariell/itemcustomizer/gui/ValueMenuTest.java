package fr.andariell.itemcustomizer.gui;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ValueMenuTest {

    private static ValueMenu.Field ticks() {
        return ValueMenu.field("Durée", Material.CLOCK, 1, 1200, String::valueOf, 1, 20, 200);
    }

    @Test
    void stepsFromMinimumLandOnMultiples() {
        ValueMenu.Field f = ticks().value(1);
        f.step(20);
        assertEquals(20, f.current()); // 1 s, pas 1,05 s
        f.step(20);
        assertEquals(40, f.current());
        f.step(-200);
        assertEquals(1, f.current()); // ramené au minimum
    }

    @Test
    void valuesStayWithinBounds() {
        assertEquals(1200, ticks().value(99_999).current());
        assertEquals(1, ticks().value(-5).current());
        ValueMenu.Field f = ticks().value(1190);
        f.step(200);
        assertEquals(1200, f.current());
    }

    @Test
    void specialValueIsKeptAndLeftForTheLastRegularOne() {
        ValueMenu.Field f = ticks().special(-1, "Infini", Material.ENDER_EYE, 600).value(-1);
        assertEquals(-1, f.current());
        f.toggleSpecial();
        assertEquals(600, f.current());
        f.step(20);
        assertEquals(620, f.current());
        f.toggleSpecial();
        assertEquals(-1, f.current());
        f.step(-20); // un pas depuis « infini » repart de la dernière valeur choisie
        assertEquals(600, f.current());
    }

    @Test
    void negativeRangesStepNormally() {
        ValueMenu.Field f = ValueMenu.field("Valeur", Material.IRON_SWORD, -10_000, 10_000, String::valueOf, 10, 100)
                .value(-2400);
        f.step(10);
        assertEquals(-2390, f.current());
        f.step(-100);
        assertEquals(-2490, f.current());
    }
}
