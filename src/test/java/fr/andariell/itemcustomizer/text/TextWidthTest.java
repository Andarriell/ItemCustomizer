package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les largeurs attendues ont été lues dans le client 26.2. */
class TextWidthTest {

    private static int width(String miniMessage) {
        return TextWidth.of(MiniMessage.miniMessage().deserialize(miniMessage));
    }

    @Test
    void lettersAndSymbols() {
        assertEquals(36, width("Actions"));
        assertEquals(43, width("<bold>Actions"), "un pixel de plus par lettre en gras");
        assertEquals(8 + 4 + 6 * 4, width("<#6CCB4A>✦ Rare"));
        assertEquals(6 + 4, width("◆ "));
        assertEquals(0, width(""));
    }

    @Test
    void boldIsInherited() {
        assertEquals(7 + 6 + 7, width("<bold>a<!bold>a</!bold>a"));
    }

    @Test
    void whatDependsOnTheClientCountsForNothing() {
        assertEquals(0, TextWidth.of(Component.translatable("item.minecraft.stick")));
        assertEquals(6, TextWidth.of(Component.text("a").append(Component.text("bbb").font(Key.key("autre:police")))));
    }

    @Test
    void rowsInAWindow() {
        assertEquals(1, TextWidth.rows(Component.empty(), 100));
        assertEquals(3, TextWidth.rows(Component.text("a\n\nb"), 100), "une ligne vide compte");
        assertEquals(1 + 2, TextWidth.rows(Component.text("a\n").append(Component.text("Actions Actions")), 70), "trop large : deux lignes");
    }

    /** Les textes écrits par la charte d'origine doivent tous pouvoir être centrés. */
    @Test
    void knownText() {
        for (String text : new String[]{"— Objet mythique —", "✦✦✦ Légendaire", "◆ Événement", "Épée du roi, l'œuvre « unique » ⚔", ""}) {
            assertTrue(TextWidth.known(Component.text(text)), text);
        }
        assertTrue(TextWidth.known(Component.text("a").append(Component.text("b"))));
        assertFalse(TextWidth.known(Component.translatable("item.minecraft.stone")));
        assertFalse(TextWidth.known(Component.text("a").append(Component.text("Меч"))));
        assertFalse(TextWidth.known(Component.text("deux\nlignes")));
        assertFalse(TextWidth.known(Component.text("a").font(Key.key("monpack:police"))));
    }
}
