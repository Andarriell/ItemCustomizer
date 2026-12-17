package fr.andariell.itemcustomizer.brewing;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrewRecipeTest {

    private static final BrewRecipe.Known KNOWN = new BrewRecipe.Known(BrewTime.Units.DEFAULT, Set.of("any", "oak"),
            Set.of("alcohol", "toxins"), e -> Set.of("speed", "instant_health").contains(e),
            i -> Set.of("sugar", "wheat").contains(Amount.id(i)));

    /** Ce qu'on écrit est relu pareil, même avec des « / », des balises ou des antislashs. */
    @Test
    void qualityTextRoundTrips() {
        for (Quality<String> q : List.of(Quality.same("Bière"), Quality.same("50/50"), Quality.same(""),
                new Quality<>("<red>a</red>", "b/c", "<gradient:red:gold>d</gradient>"),
                new Quality<>("", "x", ""), new Quality<>("\\<red>", "/", "a\\"), new Quality<>("a <", "b>", "c"))) {
            Quality<String> back = QualityText.read(QualityText.write(q));
            assertEquals(q.map(String::strip), back.map(String::strip), QualityText.write(q));
        }
        assertEquals("<red>a</red>/b/c", QualityText.write(new Quality<>("<red>a</red>", "b", "c")));
        assertEquals(new Quality<>("Poor Absinthe", "Absinthe", "Strong"), QualityText.read("Poor Absinthe/Absinthe/Strong"));
        assertNull(QualityText.read("a/b"));
    }

    @Test
    void gradedLines() {
        assertEquals(new Graded(Grade.EXCELLENT, "x"), Graded.read("+++x"));
        assertEquals(new Graded(null, "x"), Graded.read("x"));
        for (Grade g : new Grade[]{null, Grade.BAD, Grade.GOOD, Grade.EXCELLENT}) {
            Graded read = Graded.read(new Graded(g, "+5 de force").raw());
            assertEquals(g, read.grade());
            assertEquals("<!italic>+5 de force", read.text());
        }
    }

    @Test
    void replacingLinesOfOneQualityKeepsTheOthersInPlace() {
        BrewRecipe r = new BrewRecipe("x", Map.of("effects", List.of("a", "+b", "c", "+++d")));
        r.lines("effects", null, List.of("1", "2", "3"));
        assertEquals(List.of("1", "+b", "2", "3", "+++d"), r.lines("effects").stream().map(Graded::raw).toList());
        r.lines("effects", Grade.BAD, List.of());
        r.lines("effects", Grade.GOOD, List.of("n"));
        assertEquals(List.of("1", "2", "3", "+++d", "++n"), r.lines("effects").stream().map(Graded::raw).toList());
    }

    @Test
    void times() {
        BrewTime.Units u = new BrewTime.Units(600, 24000);
        assertEquals(2.5, BrewTime.read(2.5, 600, u));
        assertEquals(11, BrewTime.read("5min 30s", 600, u));
        assertEquals(3, BrewTime.read("3cmin", 600, u));
        assertEquals(2, BrewTime.read("2ay", 24000, u));
        assertNull(BrewTime.read("demain", 600, u));
        assertNull(BrewTime.read(-1, 600, u));
    }

    @Test
    void unknownFieldsAreKeptAndDottedKeysUnderstood() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("modifiers.alcohol", "3/6/10");
        raw.put("events", List.of("puke"));
        raw.put("potion-attributes", new LinkedHashMap<>(Map.of("item-model", "a:b")));
        BrewRecipe r = new BrewRecipe("x", raw);
        assertEquals(new Quality<>(3d, 6d, 10d), r.numbers("modifiers.alcohol"));
        r.numbers("modifiers.alcohol", Quality.same(4.5));
        r.text(BrewRecipe.NAME, Quality.same("Nom"));
        assertEquals(List.of("events", "potion-attributes.item-model"), r.kept());
        assertEquals(Map.of("modifiers", Map.of("alcohol", 4.5), "events", List.of("puke"),
                "potion-attributes", Map.of("item-model", "a:b", "name", "Nom")), r.data());
        r.numbers("modifiers.alcohol", null);
        assertEquals(Set.of("events", "potion-attributes"), r.data().keySet());
    }

    @Test
    void ingredientsIgnoreCaseAndMinecraftPrefix() {
        BrewRecipe r = BrewRecipe.blank("x", "X");
        BrewStep s = r.steps().getFirst();
        s.amount("Sugar_Cane", 2);
        s.amount("minecraft:sugar_cane", 5);
        s.amount("itemcustomizer:larme", 1);
        assertEquals(List.of("Sugar_Cane/5", "itemcustomizer:larme/1"), s.ingredients().stream().map(Amount::raw).toList());
        s.amount("sugar_cane", 0);
        assertEquals(1, s.ingredients().size());
        r.changeStep(0, BrewStep.Kind.MIX);
        assertEquals(1, r.steps().getFirst().amount("itemcustomizer:larme"));
    }

    @Test
    void effects() {
        assertEquals(new BrewEffect("speed", 0, 1, 30, 60), BrewEffect.read("SPEED/0-1/30;60"));
        assertEquals(new BrewEffect("poison", 0, 0, 15, 25), BrewEffect.read("POISON/15-25"));
        assertEquals(new BrewEffect("instant_health", 0, 1, 0, 0), BrewEffect.read("instant_health/0-1"));
        assertEquals("instant_health/1", new BrewEffect("instant_health", 1, 1, 0, 0).raw());
        assertEquals("speed/0/30-60", new BrewEffect("speed", 0, 0, 30, 60).raw());
        assertNull(BrewEffect.read("speed/2-1/5"));
        // Vu dans de vraies recettes : chargées par TheBrewingProject, mais la boisson plante quand on la boit.
        assertEquals("poison/0-1/0-20", BrewEffect.reversed("poison/1-0/20-0").raw());
        assertEquals("poison/1-3/5-20", BrewEffect.reversed("poison/3-1/20-5").raw());
        assertEquals("speed/1-2/5", BrewEffect.reversed("speed/2-1/5").raw());
        assertNull(BrewEffect.reversed("speed/0-1/30-60"), "déjà à l'endroit");
        assertNull(BrewEffect.reversed("speed/x"));
        assertNull(BrewEffect.read("speed/x"));
    }

    @Test
    void blankRecipeOnlyMissesAnIngredient() {
        BrewRecipe r = BrewRecipe.blank("x", "X");
        assertEquals(1, r.problems(KNOWN).size(), r.problems(KNOWN).toString());
        r.steps().getFirst().amount("sugar", 2);
        assertEquals(List.of(), r.problems(KNOWN));
    }

    /** Chaque cas est refusé par TheBrewingProject : il ne doit jamais être écrit. */
    @Test
    void problemsAreFound() {
        check(r -> r.text(BrewRecipe.NAME, null));
        check(r -> r.text(BrewRecipe.COLOR, Quality.same("rougeâtre")));
        check(r -> r.numbers("modifiers.joie", Quality.same(3d)));
        check(r -> r.lines(BrewRecipe.EFFECTS, List.of(new Graded(null, "vol/1/30"))));
        check(r -> r.steps().getFirst().amount("caillou", 1));
        check(r -> r.steps().getFirst().cauldron("jus"));
        check(r -> {
            r.addStep(BrewStep.Kind.DISTILL);
            r.steps().get(1).runs(0);
        });
        check(r -> {
            r.addStep(BrewStep.Kind.AGE);
            r.steps().get(1).time(0.5);
        });
        check(r -> {
            r.addStep(BrewStep.Kind.AGE);
            r.steps().get(1).barrel("carton");
        });
        check(r -> {
            r.addStep(BrewStep.Kind.DISTILL);
            r.moveUp(1);
        });
        check(r -> r.removeStep(0));
        check(r -> r.text("potion-attributes.custom-model-data", new Quality<>("1", "x", "3")));
    }

    private static void check(java.util.function.Consumer<BrewRecipe> breakIt) {
        BrewRecipe r = BrewRecipe.blank("x", "X");
        r.steps().getFirst().amount("sugar", 2);
        assertEquals(List.of(), r.problems(KNOWN));
        breakIt.accept(r);
        assertTrue(!r.problems(KNOWN).isEmpty(), "problème non vu : " + r.data());
    }
}
