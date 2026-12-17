package fr.andariell.itemcustomizer.brewing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeBookTest {

    @TempDir
    Path dir;
    private Path file, backups;
    private RecipeBook book;

    @BeforeEach
    void setUp() throws Exception {
        file = dir.resolve("recipes.yml");
        backups = dir.resolve("sauvegardes");
        Files.writeString(file, "# à garder\nrecipes:\n  a:\n    brew-difficulty: 1\n");
        book = new RecipeBook(file, backups);
    }

    private List<Path> saved() throws Exception {
        if (!Files.exists(backups)) return List.of();
        try (Stream<Path> s = Files.list(backups)) {
            return s.sorted().toList();
        }
    }

    @Test
    void keepsThePreviousFile() throws Exception {
        String before = Files.readString(file);
        book.save("b", Map.of("brew-difficulty", 2), null, false);
        assertEquals(2, book.read().recipe("b").get("brew-difficulty"));
        assertEquals(1, saved().size());
        assertEquals(before, Files.readString(saved().getFirst()));
        book.save("b", Map.of("brew-difficulty", 2), Map.of("brew-difficulty", 2), false);
        assertEquals(1, saved().size(), "rien n'a changé : pas de nouvelle sauvegarde");
    }

    @Test
    void oldBackupsAreRemovedButNothingElse() throws Exception {
        Files.createDirectories(backups);
        Files.writeString(backups.resolve("note.txt"), "à moi");
        for (int i = 0; i < RecipeBook.BACKUPS + 5; i++) {
            Files.writeString(backups.resolve("recipes_2020-01-01_00-00-00-0" + (10 + i) + ".yml"), "vieux");
        }
        book.delete("a");
        assertEquals(RecipeBook.BACKUPS + 1, saved().size());
        assertTrue(Files.exists(backups.resolve("note.txt")));
        assertTrue(saved().stream().anyMatch(p -> !p.getFileName().toString().contains("2020-01-01")
                && !p.endsWith("note.txt")), "la sauvegarde du jour est gardée");
    }

    /** La recette a été changée à la main pendant que le joueur l'avait ouverte. */
    @Test
    void conflictIsNotOverwrittenSilently() throws Exception {
        Map<String, Object> opened = book.read().recipe("a");
        Files.writeString(file, Files.readString(file).replace("1", "7"));
        assertThrows(RecipeBook.Conflict.class, () -> book.save("a", Map.of("brew-difficulty", 3), opened, false));
        assertEquals(7, book.read().recipe("a").get("brew-difficulty"));
        assertThrows(RecipeBook.Conflict.class, () -> book.save("a", Map.of(), null, false), "nouvelle, mais déjà prise");
        book.save("a", Map.of("brew-difficulty", 3), opened, true);
        assertEquals(3, book.read().recipe("a").get("brew-difficulty"));
    }

    @Test
    void unreadableFilesAreLeftAlone() throws Exception {
        byte[] latin1 = "recipes:\n  a:\n    name: Café\n".getBytes(StandardCharsets.ISO_8859_1);
        Files.write(file, latin1);
        assertThrows(RecipeFileException.class, () -> book.delete("a"));
        assertEquals(latin1.length, Files.size(file));
        Files.delete(file);
        assertThrows(RecipeFileException.class, () -> book.save("b", Map.of(), null, false));
        assertFalse(Files.exists(file));
    }
}
