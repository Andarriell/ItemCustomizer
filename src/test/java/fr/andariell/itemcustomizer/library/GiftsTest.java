package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.text.ItemText;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GiftsTest {

    @Test
    void variablesRemplacees() {
        String out = Gifts.fill("<gold>Remportée par {joueur} le {date} — n°{numero}/{max} {autre}", Map.of(
                Gifts.PLAYER, "Steve", Gifts.DATE, "04/12/2026", Gifts.NUMBER, "3", Gifts.MAX, "50"));
        assertEquals("<gold>Remportée par Steve le 04/12/2026 — n°3/50 {autre}", out);
    }

    /** Brouillon pris dans l'éditeur : le numéro n'existe pas encore, sa variable reste en place. */
    @Test
    void variableSansValeurGardee() {
        String out = Gifts.fill("Cuvée du {date} n°{numero}/{max}", Map.of(Gifts.PLAYER, "Steve", Gifts.DATE, "12/12/2026"));
        assertEquals("Cuvée du 12/12/2026 n°{numero}/{max}", out);
    }

    /** Une valeur ne peut pas introduire de mise en forme (ni fermer celle du texte autour). */
    @Test
    void valeursEchappees() {
        String out = Gifts.fill("<gold>Par {joueur}", Map.of(Gifts.PLAYER, "<red><bold>Pirate</gold>"));
        assertEquals("Par <red><bold>Pirate</gold>", ItemText.plain(ItemText.parse(out)));
    }
}
