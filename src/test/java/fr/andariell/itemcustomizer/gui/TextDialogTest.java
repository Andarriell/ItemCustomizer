package fr.andariell.itemcustomizer.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextDialogTest {

    /** Le champ du jeu ne laisse rien écrire de tout cela : seul un client modifié peut l'envoyer. */
    @Test
    void whatTheFieldForbidsIsRemoved() {
        assertEquals("Épée", TextDialog.clean("§cÉp\u0000é\ne\u007f", false));
        assertEquals("&cÉpée « 1 » ✦ \uD83D\uDD25", TextDialog.clean("&cÉpée « 1 » ✦ \uD83D\uDD25", false));
        assertEquals("1│ a\n2│ b", TextDialog.clean("1│ a\r\n2│ §\uD83D\uDD25\tb", true), "les lignes restent");
    }
}
