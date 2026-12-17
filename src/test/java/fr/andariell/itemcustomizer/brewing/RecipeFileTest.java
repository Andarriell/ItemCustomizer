package fr.andariell.itemcustomizer.brewing;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Modifier une recette ne doit toucher à rien d'autre dans le fichier d'un autre plugin. */
class RecipeFileTest {

    private static final String FILE = """
            # Documentation
            #   name: Exemple

            recipes:
              beer: # la bière
                brew-difficulty: 1
                potion-attributes:
                  color: ffd333
                  name: Skunky Beer/Beer/Fine Beer
                steps:
                  - cauldron-type: water
                    cook-time: 8
                    ingredients:
                      - Wheat/6
                    type: cook
              # Boissons mélangées
              gin_and_tonic:
                potion-attributes:
                  color: '650013'
                  name: Gin
                steps:
                  - type: mix
                    mix-time: 3
                    ingredients: [ 'brewery:gin/3', '#brewery:grass/6' ]

              # Dernière
              wine:
                potion-attributes: {color: RED, name: Vin}
                steps:
                  - {type: cook, cook-time: 5, ingredients: [Sweet_Berries/5]}
            # Fin
            """;

    private static Map<String, Object> recipe(String name) {
        return BrewRecipe.blank("x", name).data();
    }

    @Test
    void replacesOnlyTheLinesOfTheRecipe() throws Exception {
        String after = RecipeFile.parse(FILE).with("gin_and_tonic", recipe("Gin tonic")).text();
        int from = FILE.indexOf("  gin_and_tonic:"), to = FILE.indexOf("\n  # Dernière");
        assertTrue(after.startsWith(FILE.substring(0, from)), after);
        assertTrue(after.endsWith(FILE.substring(to)), after);
        assertEquals("Gin tonic", new BrewRecipe("x", RecipeFile.parse(after).recipe("gin_and_tonic"))
                .text(BrewRecipe.NAME).good());
    }

    @Test
    void addsAfterTheLastRecipe() throws Exception {
        RecipeFile after = RecipeFile.parse(FILE).with("noel", recipe("<red>Noël à 50 : « fête » #1"));
        assertEquals(List.of("beer", "gin_and_tonic", "wine", "noel"), List.copyOf(after.recipes().keySet()));
        assertTrue(after.text().endsWith("\n# Fin\n"), after.text());
        assertTrue(after.text().contains("Sweet_Berries/5]}\n  noel:\n    brew-difficulty: 1\n"), after.text());
    }

    @Test
    void addThenRemoveGivesBackTheSameFile() throws Exception {
        RecipeFile file = RecipeFile.parse(FILE);
        assertEquals(FILE, file.with("noel", recipe("Noël")).without("noel").text());
        assertEquals(FILE, file.text());
    }

    @Test
    void removesTheRecipeButNotTheCommentsAround() throws Exception {
        String after = RecipeFile.parse(FILE).without("gin_and_tonic").text();
        assertTrue(after.contains("# Boissons mélangées") && after.contains("# Dernière"), after);
        assertFalse(after.contains("brewery:gin"), after);
    }

    /** « recipes: » sans contenu ferait échouer le démarrage de TheBrewingProject. */
    @Test
    void emptySection() throws Exception {
        RecipeFile one = RecipeFile.parse("recipes:\n  a:\n    steps: []\n# fin\n");
        RecipeFile none = one.without("a");
        assertEquals("recipes: {}\n# fin\n", none.text());
        assertEquals(List.of("b"), List.copyOf(none.with("b", recipe("B")).recipes().keySet()));
        assertEquals(List.of("b"), List.copyOf(RecipeFile.parse("recipes:\n").with("b", recipe("B")).recipes().keySet()));
        assertEquals(List.of("b"), List.copyOf(RecipeFile.parse("# rien\n").with("b", recipe("B")).recipes().keySet()));
    }

    @Test
    void keepsWindowsLineEndingsAndMissingFinalNewline() throws Exception {
        String windows = FILE.replace("\n", "\r\n");
        String after = RecipeFile.parse(windows).with("noel", recipe("Noël")).text();
        assertFalse(after.replace("\r\n", "").contains("\n"), "fins de ligne mélangées");
        // Fichier déjà mélangé (modifié à la main sous Windows) : chaque ligne garde la sienne.
        String mixed = "# a\r\n# b\nrecipes:\n  a:\r\n    steps: []\r\n# c\n";
        assertEquals(mixed, RecipeFile.parse(mixed).with("noel", recipe("Noël")).without("noel").text());
        String cut = "recipes:\n  a:\n    steps: []";
        assertEquals(List.of("a", "b"), List.copyOf(RecipeFile.parse(RecipeFile.parse(cut).with("b", recipe("B")).text())
                .recipes().keySet()));
    }

    /** Des noms qui ressemblent à un nombre ou à un booléen restent des textes. */
    @Test
    void ambiguousNamesAreQuoted() throws Exception {
        for (String id : List.of("75", "no", "1e3", "null", "on")) {
            RecipeFile after = RecipeFile.parse(RecipeFile.parse(FILE).with(id, recipe(id)).text());
            assertEquals(id, new BrewRecipe(id, after.recipe(id)).text(BrewRecipe.NAME).good());
        }
        Map<String, Object> dark = recipe("Noire");
        BrewRecipe r = new BrewRecipe("x", dark);
        r.text(BrewRecipe.COLOR, Quality.same("001122"));
        assertEquals("001122", new BrewRecipe("x", RecipeFile.parse(RecipeFile.parse(FILE).with("x", r.data()).text())
                .recipe("x")).text(BrewRecipe.COLOR).bad());
    }

    @Test
    void textBlocksAndIndentation() throws Exception {
        String text = "recipes:\n    a:\n        note: |\n            # pas un commentaire\n            fin\n\n    # après\n"
                + "    b:\n        steps: []\n";
        RecipeFile after = RecipeFile.parse(text).with("a", Map.of("note", "x\ny\n"));
        assertEquals("x\ny\n", after.recipe("a").get("note"));
        assertTrue(after.text().contains("\n\n    # après\n    b:\n"), after.text());
    }

    /** Le fichier livré avec TheBrewingProject 3.3.3 : chaque recette se réécrit sans toucher au reste. */
    @Test
    void realFile() throws Exception {
        String text;
        try (var in = getClass().getResourceAsStream("/brewing/recipes.yml")) {
            text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        RecipeFile file = RecipeFile.parse(text);
        assertEquals(29, file.recipes().size());
        for (var e : file.recipes().entrySet()) {
            RecipeFile same = file.with(e.getKey(), new BrewRecipe(e.getKey(), e.getValue()).data());
            assertEquals(comments(text), comments(same.text()), e.getKey());
            assertEquals(28, same.without(e.getKey()).recipes().size());
            for (String path : List.of(BrewRecipe.NAME, BrewRecipe.COLOR)) {
                Quality<String> q = new BrewRecipe(e.getKey(), e.getValue()).text(path);
                assertEquals(q, QualityText.read(QualityText.write(q)), e.getKey());
            }
        }
    }

    private static List<String> comments(String text) {
        return text.lines().filter(l -> l.strip().startsWith("#")).toList();
    }

    @Test
    void refusesWhatItCannotDoSafely() throws Exception {
        assertThrows(RecipeFileException.class, () -> RecipeFile.parse("recipes:\n  a: {}\n  a: {}\n"));
        assertThrows(RecipeFileException.class, () -> RecipeFile.parse("recipes:\n\ta: b\n"));
        assertThrows(RecipeFileException.class, () -> RecipeFile.parse("recipes: [a, b]\n"));
        assertThrows(RecipeFileException.class, () -> RecipeFile.parse("a: !!java.io.File [x]\n"));
        RecipeFile inline = RecipeFile.parse("recipes: {a: {steps: []}, b: {steps: []}}\n");
        assertThrows(RecipeFileException.class, () -> inline.with("a", recipe("A")));
        // Une ancre réutilisée plus bas disparaîtrait avec la recette : refusé, le fichier n'est pas touché.
        RecipeFile anchored = RecipeFile.parse("recipes:\n  a: &base\n    steps: []\n  b: *base\n");
        assertThrows(RecipeFileException.class, () -> anchored.without("a"));
        assertNull(inline.recipe("absente"));
    }
}
