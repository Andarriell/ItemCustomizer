package fr.andariell.itemcustomizer.brewing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestRecipesTest {

    @TempDir
    Path dir;
    private Path file;
    private TestRecipes tests;

    @BeforeEach
    void setUp() {
        file = dir.resolve("recettes-en-test.yml");
        tests = fresh();
    }

    private TestRecipes fresh() {
        Logger quiet = Logger.getAnonymousLogger();
        quiet.setUseParentHandlers(false);
        TestRecipes t = new TestRecipes(file, quiet);
        t.load();
        return t;
    }

    @Test
    void survivesARestart() {
        assertTrue(tests.ids().isEmpty());
        assertTrue(tests.set("harissa", true));
        assertTrue(tests.set("Vin.de Noël", true), "les recettes écrites à la main ont des noms libres");
        assertEquals(Set.of("harissa", "Vin.de Noël"), fresh().ids());
        assertTrue(tests.set("harissa", false));
        assertEquals(Set.of("Vin.de Noël"), fresh().ids());
        assertTrue(tests.set("Vin.de Noël", false));
        assertTrue(fresh().ids().isEmpty());
    }

    @Test
    void nothingIsWrittenWithoutAChange() {
        assertTrue(tests.set("harissa", false));
        assertFalse(Files.exists(file));
    }

    /** Fichier cassé pendant que le serveur tourne : la liste connue reste en vigueur, le fichier n'est pas écrasé. */
    @Test
    void brokenFileKeepsRecipesClosed() throws Exception {
        tests.set("harissa", true);
        Files.writeString(file, "en-test: [harissa");
        tests.load();
        assertEquals(Set.of("harissa"), tests.ids());
        assertFalse(tests.set("harissa", false));
        assertTrue(tests.contains("harissa"));
        assertEquals("en-test: [harissa", Files.readString(file));

        Files.writeString(file, "en-test:\n- autre\n");
        tests.load();
        assertEquals(Set.of("autre"), tests.ids());
        assertTrue(tests.set("autre", false));
    }

    /** Le changement n'est pas pris en compte s'il ne peut pas être gardé : il serait perdu au redémarrage. */
    @Test
    void failedWriteChangesNothing() throws Exception {
        Files.createDirectories(dir.resolve("recettes-en-test.yml.tmp")); // prend la place du fichier temporaire
        assertFalse(tests.set("harissa", true));
        assertFalse(tests.contains("harissa"));
    }
}
