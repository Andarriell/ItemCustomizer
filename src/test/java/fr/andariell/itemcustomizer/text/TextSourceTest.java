package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextSourceTest {

    @Test
    void sourceIsOfferedWhileItStillMatches() {
        String raw = "<gradient:red:gold>Épée légendaire";
        assertEquals(raw, TextSource.editable(raw, ItemText.parse(raw)));
    }

    /** Renommé à l'enclume depuis : la source ne correspond plus, on repart de ce qui est affiché. */
    @Test
    void staleSourceFallsBackToCurrentText() {
        String offered = TextSource.editable("<red>Ancien nom", ItemText.parse("Nouveau nom"));
        assertEquals("Nouveau nom", ItemText.plain(ItemText.parse(offered)));
    }

    @Test
    void reconstructionKeepsColorsAndText() {
        Component original = ItemText.parse("&cRouge &lgras");
        String mini = ItemText.toMiniMessage(original);
        assertEquals(ItemText.plain(original), ItemText.plain(ItemText.parse(mini)));
        assertTrue(mini.contains("red"), mini);
        assertTrue(!mini.contains("italic"), "l'italique retiré par le plugin ne doit pas apparaître : " + mini);
    }

    /**
     * Un dégradé relu depuis l'item fait une balise par lettre : c'est pour ça qu'on garde la source. L'aller-retour
     * JSON simule l'enregistrement dans l'item (juste après la saisie, Adventure se souvient encore du dégradé).
     */
    @Test
    void gradientSourceIsMuchShorterThanReconstruction() {
        String raw = "<gradient:red:gold>Une très belle épée légendaire";
        GsonComponentSerializer gson = GsonComponentSerializer.gson();
        Component stored = gson.deserialize(gson.serialize(ItemText.parse(raw)));
        String rebuilt = ItemText.toMiniMessage(stored);
        assertTrue(rebuilt.length() > 3 * raw.length(), rebuilt);
        assertEquals(ItemText.plain(stored), ItemText.plain(ItemText.parse(rebuilt)));
    }

    @Test
    void nothingToEditWithoutText() {
        assertNull(TextSource.editable("peu importe", null));
    }

    @Test
    void weightCountsSources() {
        assertEquals(7, TextSource.weight("abc", List.of("de", "fg")));
        assertEquals(0, TextSource.weight(null, List.of()));
    }
}
