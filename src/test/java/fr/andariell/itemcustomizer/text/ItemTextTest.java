package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemTextTest {

    @Test
    void legacyCodesBecomeTags() {
        assertEquals("<reset><red><bold>Épée", ItemText.legacyToMini("&c&lÉpée"));
        assertEquals("<reset><#FF8800>Orange", ItemText.legacyToMini("&#FF8800Orange"));
        assertEquals("<reset><gold>Or", ItemText.legacyToMini("§6Or"));
    }

    @Test
    void ampersandWithoutCodeIsKept() {
        assertEquals("Pain & beurre", ItemText.legacyToMini("Pain & beurre"));
        assertEquals("fin &", ItemText.legacyToMini("fin &"));
        assertEquals("&#12zz56 pas hexa", ItemText.legacyToMini("&#12zz56 pas hexa"));
    }

    /** Le client avale toujours la paire « § + caractère », même inconnue : on la retire aussi, pour enregistrer ce qu'il affiche. */
    @Test
    void strayLegacySectionSignIsDropped() {
        assertEquals("ab", ItemText.legacyToMini("a§zb"));
        assertEquals("fin", ItemText.legacyToMini("fin§"));
    }

    @Test
    void parseKeepsColorsWithoutItalic() {
        Component c = ItemText.parse("&cRouge");
        assertEquals("Rouge", ItemText.plain(c));
        assertEquals(TextDecoration.State.FALSE, c.decoration(TextDecoration.ITALIC));
        assertTrue(containsColor(c, NamedTextColor.RED), "la couleur rouge doit être appliquée");
    }

    /** Une balise de clic ne doit jamais devenir un vrai clic : elle reste du texte visible. */
    @Test
    void interactiveTagsStayLiteral() {
        Component c = ItemText.parse("<click:run_command:/op moi>Clique</click>");
        assertTrue(ItemText.plain(c).contains("<click:run_command:/op moi>"));
        assertFalse(hasClick(c), "aucun ClickEvent ne doit être créé");
        assertTrue(ItemText.plain(ItemText.parse("<hover:show_text:x>a")).startsWith("<hover"));
        assertTrue(ItemText.plain(ItemText.parse("<font:uniform>a")).startsWith("<font"));
    }

    @Test
    void invisibleCharactersAreRemoved() {
        assertEquals("Diamant", ItemText.clean("Dia​mant"));    // espace de largeur nulle
        assertEquals("ab", ItemText.clean("a‮b"));             // inversion du sens d'écriture
        assertEquals("ab", ItemText.clean("a\nb"));                 // contrôle
        assertEquals("Épée ✦ 🗡", ItemText.clean("Épée ✦ 🗡"));       // le reste est intact
    }

    @Test
    void visibleLengthIgnoresColors() {
        assertEquals(5, ItemText.visibleLength(ItemText.parse("<gradient:red:gold>Salut</gradient>")));
        assertEquals(3, ItemText.visibleLength(ItemText.parse("&c&lÉpé")));
        assertEquals(1, ItemText.visibleLength(ItemText.parse("🗡")));   // un caractère, deux unités UTF-16
    }

    @Test
    void gradientWeighsMoreThanPlainText() {
        Component plain = ItemText.parse("&6Une ligne de description assez longue");
        Component gradient = ItemText.parse("<rainbow>Une ligne de description assez longue");
        assertTrue(ItemText.weight(gradient) > 5 * ItemText.weight(plain),
                "un arc-en-ciel enregistre une couleur par lettre : " + ItemText.weight(gradient)
                        + " contre " + ItemText.weight(plain));
        assertEquals(ItemText.weight(plain) * 2, ItemText.weight(plain, List.of(plain)));
        assertEquals(0, ItemText.weight(null, new ArrayList<>()));
    }

    @Test
    void metaHelpersAcceptNull() {
        assertTrue(ItemText.lore(null).isEmpty());
        assertNull(ItemText.name(null));
    }

    private static boolean containsColor(Component c, NamedTextColor color) {
        if (color.equals(c.color())) return true;
        for (Component child : c.children()) if (containsColor(child, color)) return true;
        return false;
    }

    private static boolean hasClick(Component c) {
        if (c.clickEvent() != null) return true;
        for (Component child : c.children()) if (hasClick(child)) return true;
        return false;
    }
}
