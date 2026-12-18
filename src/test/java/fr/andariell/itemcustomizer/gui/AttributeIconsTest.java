package fr.andariell.itemcustomizer.gui;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AttributeIconsTest {

    /** Deux attributs avec la même image se confondraient dans le menu. */
    @Test
    void everyIconIsDifferent() {
        assertEquals(40, AttributeIcons.LOOKS.size());
        assertEquals(40, AttributeIcons.LOOKS.values().stream().map(AttributeIcons.Look::item).distinct().count());
        long effects = AttributeIcons.LOOKS.values().stream().map(AttributeIcons.Look::effect).filter(Objects::nonNull).count();
        assertEquals(effects, AttributeIcons.LOOKS.values().stream().map(AttributeIcons.Look::effect).filter(Objects::nonNull).distinct().count());
        assertFalse(AttributeIcons.LOOKS.values().stream().anyMatch(l -> l.item() == Material.PAPER || l.item() == AttributeIcons.of("inconnu").item()));
    }
}
