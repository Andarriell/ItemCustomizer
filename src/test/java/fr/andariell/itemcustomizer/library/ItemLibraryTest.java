package fr.andariell.itemcustomizer.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemLibraryTest {

    private static Logger quiet() {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        return log;
    }

    @Test
    void suggestedIdsComeFromTheName() {
        assertEquals("epee_de_feu", ItemLibrary.slug("Épée de feu"));
        assertEquals("baton_joueur", ItemLibrary.slug("  ★ Bâton {joueur} ! "));
        assertEquals("", ItemLibrary.slug("★★★"));
        String longName = ItemLibrary.slug("Une très longue épée forgée dans les flammes du Nether");
        assertTrue(longName.length() <= 32 && !longName.endsWith("_"), longName);
        assertNotNull(ItemLibrary.normalize(longName)); // toujours un identifiant valide

        ItemLibrary lib = new ItemLibrary(new File("inexistant.yml"), quiet());
        assertEquals("epee_de_feu", lib.suggestId("Épée de feu", "diamond_sword"));
        assertEquals("diamond_sword", lib.suggestId("", "diamond_sword"));
        assertEquals("item", lib.suggestId("★", "★"));
    }

    @Test
    void idsAreValidatedAndLowercased() {
        assertEquals("epee_feu", ItemLibrary.normalize(" Epee_Feu "));
        assertEquals("a-1", ItemLibrary.normalize("a-1"));
        assertNull(ItemLibrary.normalize("epee.feu"));       // un point casserait la clé YAML
        assertNull(ItemLibrary.normalize("../secret"));
        assertNull(ItemLibrary.normalize("épée"));
        assertNull(ItemLibrary.normalize(""));
        assertNull(ItemLibrary.normalize("a".repeat(33)));
        assertNull(ItemLibrary.normalize(null));
    }

    @Test
    void missingFileIsAnEmptyWritableLibrary(@TempDir Path dir) {
        ItemLibrary lib = new ItemLibrary(dir.resolve("bibliotheque.yml").toFile(), quiet());
        lib.load();
        assertFalse(lib.isBroken());
        assertTrue(lib.ids().isEmpty());
    }

    /** Un fichier illisible passe en lecture seule : aucune écriture ne doit pouvoir l'écraser. */
    @Test
    void unreadableFileIsNeverOverwritten(@TempDir Path dir) throws Exception {
        File file = dir.resolve("bibliotheque.yml").toFile();
        String broken = "items:\n  epee: [pas: fermé\n";
        Files.writeString(file.toPath(), broken, StandardCharsets.UTF_8);
        ItemLibrary lib = new ItemLibrary(file, quiet());
        lib.load();
        assertTrue(lib.isBroken());
        assertThrows(IllegalStateException.class, () -> lib.remove("epee"));
        lib.shutdown();
        assertEquals(broken, Files.readString(file.toPath(), StandardCharsets.UTF_8));
    }

    /** Une entrée abîmée est ignorée sans empêcher le reste de charger (et sans rendre le fichier illisible). */
    @Test
    void badEntryIsSkipped(@TempDir Path dir) throws Exception {
        File file = dir.resolve("bibliotheque.yml").toFile();
        Files.writeString(file.toPath(), "version: 1\nitems:\n  abime:\n    item: 'pas du base64 !'\n"
                + "  \"mauvais.id\":\n    item: 'AAAA'\n", StandardCharsets.UTF_8);
        ItemLibrary lib = new ItemLibrary(file, quiet());
        lib.load();
        assertFalse(lib.isBroken());
        assertTrue(lib.ids().isEmpty());
    }
}
