package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextStyleTest {

    private static final TextColor RED = TextColor.fromHexString("#ff0000");
    private static final TextColor BLUE = TextColor.fromHexString("#0000ff");

    @Test
    void prefixIsWrittenInAFixedOrder() {
        TextStyle s = new TextStyle(List.of(RED), true, false, true, false);
        assertEquals("<bold><underlined><color:#ff0000>Épée", s.apply("Épée"));
        assertEquals("<gradient:#ff0000:#0000ff>Épée", TextStyle.NONE.withColors(List.of(RED, BLUE)).apply("Épée"));
        assertEquals("Épée", TextStyle.NONE.apply("Épée"));
    }

    @Test
    void stylesWrittenByTheMenuAreReadBackExactly() {
        List<TextStyle> styles = List.of(TextStyle.NONE,
                new TextStyle(List.of(RED), true, true, true, true),
                new TextStyle(List.of(RED, BLUE), false, true, false, false),
                new TextStyle(List.of(RED, BLUE, RED, BLUE, RED, BLUE), true, false, false, false));
        for (TextStyle s : styles) {
            for (String plain : List.of("Épée de feu", "Cadeau de {joueur} n°{numero}", "a<b> \\ c")) {
                String source = s.apply(plain);
                assertEquals(s, TextStyle.read(source, plain), source);
                // Le texte visible ne change jamais : balises et variables restent du texte.
                assertEquals(plain, ItemText.plain(ItemText.parse(source)), source);
            }
        }
    }

    @Test
    void textFormattedByHandIsNotMistakenForAMenuStyle() {
        assertNull(TextStyle.read("&6Épée", "Épée"));
        assertNull(TextStyle.read("<gold>Épée", "Épée"));
        assertNull(TextStyle.read("<bold><color:#ff0000>Autre", "Épée"));
        assertNull(TextStyle.read("<color:#ff0000>Épée</color> !", "Épée !"));
        assertNull(TextStyle.read(null, "Épée"));
    }

    @Test
    void styleOfHandFormattedTextIsGuessed() {
        TextStyle gold = TextStyle.guess(ItemText.parse("&6&lÉpée"));
        assertEquals(List.of(NamedTextColor.GOLD), gold.colors().stream().map(NamedTextColor::nearestTo).toList());
        assertTrue(gold.bold());
        assertFalse(gold.italic()); // ItemText.parse retire l'italique ajouté par Minecraft

        TextStyle gradient = TextStyle.guess(ItemText.parse("<gradient:#ff0000:#0000ff>Épée</gradient>"));
        assertEquals(2, gradient.colors().size());
        assertEquals(RED, gradient.colors().getFirst());

        TextStyle mixed = TextStyle.guess(ItemText.parse("<bold>Un</bold> deux"));
        assertFalse(mixed.bold()); // le gras ne couvre pas tout le texte
        assertEquals(TextStyle.NONE, TextStyle.guess(ItemText.parse("Épée")));
    }

    @Test
    void decorationsCanBeToggled() {
        TextStyle s = TextStyle.NONE.with(TextDecoration.BOLD, true).with(TextDecoration.STRIKETHROUGH, true);
        assertTrue(s.has(TextDecoration.BOLD));
        assertTrue(s.has(TextDecoration.STRIKETHROUGH));
        assertFalse(s.with(TextDecoration.BOLD, false).has(TextDecoration.BOLD));
    }
}
