package fr.andariell.itemcustomizer.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextDialogTest {

    /** Le champ du jeu ne laisse rien écrire de tout cela : seul un client modifié peut l'envoyer. */
    @Test
    void whatTheFieldForbidsIsRemoved() {
        assertEquals("Épée", TextDialog.clean("§cÉp\u0000é\ne\u007f", false));
        assertEquals("&cÉpée « 1 » ✦ \uD83D\uDD25", TextDialog.clean("&cÉpée « 1 » ✦ \uD83D\uDD25", false));
        assertEquals("1│ a\n2│ b", TextDialog.clean("1│ a\r\n2│ §\uD83D\uDD25\tb", true), "les lignes restent");
    }

    /** Aide d'une ligne et rendu : au-delà de 8 lignes, les boutons sortiraient de l'écran. */
    @Test
    void buttonsStayOnScreen() {
        Component help = Component.text("Entrée : ajouter une ligne. Chaque ligne garde ses effets.");
        assertTrue(TextDialog.fits(List.of(help)));
        assertTrue(TextDialog.fits(List.of(render(8), help)));
        assertFalse(TextDialog.fits(List.of(render(9), help)));
        assertTrue(TextDialog.fits(List.of(render(11))), "sans l'aide");
        assertFalse(TextDialog.fits(List.of(Component.text("mot ".repeat(200)), help)), "une ligne trop large en prend plusieurs");
    }

    private static Component render(int lines) {
        return Component.join(JoinConfiguration.newlines(), Collections.nCopies(lines, Component.text("Forgée la nuit")));
    }
}
