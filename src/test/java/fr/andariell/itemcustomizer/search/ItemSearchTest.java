package fr.andariell.itemcustomizer.search;

import fr.andariell.itemcustomizer.search.ItemSearch.Kind;
import fr.andariell.itemcustomizer.search.ItemSearch.Result;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La recherche, sur les vrais identifiants de cette version de Minecraft et avec le dictionnaire livré. */
class ItemSearchTest {

    private static final Set<String> ITEMS = items();
    private static final Set<String> LISTED = Set.of("bow", "bowl", "crossbow", "archer_pottery_sherd", "stone_sword", "stone_axe",
            "diamond_sword", "golden_sword", "iron_sword", "diamond_helmet", "golden_apple", "mace");
    private static final Map<String, List<String>> GROUPS = Map.of("swords", List.of("wooden_sword", "iron_sword", "diamond_sword"),
            "axes", List.of("stone_axe"), "enchantable/sword", List.of("diamond_sword"), "mon-pack:epees", List.of("mace"),
            "vide", List.of());

    private final ItemSearch search = new ItemSearch(ITEMS, LISTED, words(), new ItemSearch.Groups() {
        @Override
        public Collection<String> names() {
            return GROUPS.keySet();
        }

        @Override
        public Collection<String> items(String name) {
            return GROUPS.get(name);
        }
    });

    private static SearchWords words() {
        try {
            return new SearchWords(SearchWords.bundled());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Identifiants des items, lus dans les constantes de l'API sans démarrer de serveur. */
    private static Set<String> items() {
        try {
            Class<?> type = Class.forName("org.bukkit.inventory.ItemType", false, ItemSearchTest.class.getClassLoader());
            Set<String> names = new TreeSet<>();
            for (Field f : type.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) && Modifier.isPublic(f.getModifiers())) names.add(f.getName().toLowerCase(Locale.ROOT));
            }
            names.remove("air");
            assertTrue(names.size() > 1400, "identifiants introuvables : " + names.size());
            return names;
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }

    private Result find(String text) {
        return search.find(text, item -> true);
    }

    private List<String> first(int count, String text) {
        return find(text).items().stream().limit(count).toList();
    }

    @Test
    void exactIdGivesThatItemAlone() {
        for (String text : List.of("minecraft:bow", " Minecraft:BOW ", "minecraft:[bow]")) {
            Result r = find(text);
            assertEquals(Kind.EXACT, r.kind(), text);
            assertEquals(List.of("bow"), r.items(), text);
        }
        assertEquals(List.of("stone"), find("minecraft:stone").items(), "même hors de la liste");
        assertEquals(List.of("diamond_sword"), find("minecraft:diamond sword").items());
    }

    @Test
    void wrongIdBecomesASearch() {
        Result r = find("minecraft:epee");
        assertEquals(Kind.WORDS, r.kind());
        assertTrue(r.items().contains("diamond_sword"));
        assertEquals(Kind.WORDS, find("minecraft:air").kind(), "l'air n'est pas un objet");
    }

    @Test
    void bestResultsComeFirst() {
        assertEquals(List.of("bow", "bowl", "crossbow"), find("bow").items());
        // Le nom exact, puis la liste, puis le reste du jeu.
        assertEquals(List.of("stone", "stone_axe", "stone_sword"), first(3, "stone"));
        assertTrue(find("stone").items().contains("end_stone"));
        assertEquals("bow", first(1, "arc").getFirst());
        assertEquals("diamond_sword", first(1, "diamond sw").getFirst(), "un mot pas fini");
    }

    @Test
    void frenchWords() {
        assertEquals(List.of("diamond_sword"), find("épée en diamant").items());
        assertEquals(List.of("diamond_sword"), find("ÉPÉES DIAMANTS").items());
        assertEquals(List.of("iron_helmet"), find("casque de fer").items());
        assertEquals(List.of("lava_bucket"), find("seau de lave").items());
        assertTrue(find("laine blanche").items().contains("white_wool"));
        assertEquals("diamond_helmet", first(1, "casque").getFirst(), "celui de la liste d'abord");
        Result gold = find("or");
        assertTrue(gold.items().containsAll(List.of("golden_apple", "gold_ingot")));
        assertTrue(gold.items().stream().allMatch(i -> i.contains("gold")), "ni « orange » ni « sword » : " + gold.items());
        assertEquals(List.of("epee → sword", "diamant → diamond"), find("épée en diamant").notes());
        assertEquals(List.of(), find("diamond").notes());
    }

    @Test
    void groups() {
        Result r = find("#swords");
        assertEquals(Kind.GROUP, r.kind());
        assertEquals(List.of("diamond_sword", "iron_sword", "wooden_sword"), r.items(), "la liste d'abord");
        assertEquals(List.of("minecraft:swords"), r.notes());
        assertEquals(r.items(), find("#minecraft:swords").items());
        assertEquals(List.of("mace"), find("#mon-pack:epees").items(), "groupe d'un datapack");
        assertEquals(Kind.GROUP, find("#vide").kind());

        Result unknown = find("#sword");
        assertEquals(Kind.UNKNOWN_GROUP, unknown.kind());
        assertEquals(List.of(), unknown.items());
        assertEquals(List.of("swords", "enchantable/sword"), unknown.notes());
        assertTrue(find("#épée").notes().contains("swords"), "traduit aussi");
        assertEquals(List.of(), find("#").notes());
    }

    /** Un item que le monde n'active pas n'est jamais proposé, même par son identifiant. */
    @Test
    void disabledItemsAreNeverFound() {
        assertEquals(List.of("bowl", "crossbow"), search.find("bow", item -> !item.equals("bow")).items());
        assertFalse(search.find("minecraft:bow", item -> !item.equals("bow")).items().contains("bow"));
        assertEquals(List.of("diamond_sword"), search.find("#swords", "diamond_sword"::equals).items());
        assertNull(search.exact("bow", item -> false));
    }

    @Test
    void exactForTheCommand() {
        for (String text : List.of("minecraft:mace", "mace", "MACE")) assertEquals("mace", search.exact(text, i -> true), text);
        assertEquals("diamond_sword", search.exact("diamond sword", i -> true));
        for (String text : List.of("", "minecraft:", "air", "masse", "#swords", "other:mace")) assertNull(search.exact(text, i -> true), text);
        assertNull(search.exact(null, i -> true));
    }

    /** Texte d'un joueur : rien ne doit planter, ni ressortir avec un code de couleur ou un saut de ligne. */
    @Test
    void hostileText() {
        for (String text : new String[]{null, "", "   ", "minecraft:", "-", "l'", "de la", "§c§l", "\n\0"}) {
            Result r = find(text);
            assertEquals(Kind.EMPTY, r.kind(), text);
            assertEquals(List.of(), r.items(), text);
        }
        for (String text : List.of("../stone", "(((", "[a-z", "\\", "%s", "a".repeat(5000), "#" + "a".repeat(5000), "# #", "#:", "#a:b:c",
                "\uD83D\uDDE1", "\uD83D", "<red>xyz", "é ".repeat(60))) {
            Result r = find(text);
            assertNotNull(r, text);
            assertTrue(r.text().length() <= ItemSearch.MAX_LENGTH, r.text());
        }
        assertEquals("a b", ItemSearch.clean(" a\n\nb§c "));
        assertEquals("a".repeat(63), ItemSearch.clean("a".repeat(63) + "\uD83D\uDDE1"), "un caractère n'est pas coupé en deux");
    }

    /** Un mot livré qui ne mène nulle part serait pire qu'un mot inconnu : la recherche ne trouverait plus rien. */
    @Test
    void bundledWordsExist() throws IOException {
        Map<String, List<String>> bundled = SearchWords.bundled();
        assertTrue(bundled.size() > 500, "dictionnaire mal lu : " + bundled.size());
        List<String> wrong = new ArrayList<>();
        bundled.forEach((word, targets) -> {
            if (!word.equals(SearchWords.plain(word)) || !word.matches("[a-z0-9]+")) wrong.add(word);
            for (String target : targets) if (!ItemSearch.known(ITEMS, target)) wrong.add(word + " : " + target);
        });
        assertEquals(List.of(), wrong);
    }

    @Test
    void wordsOfTheServer() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                mots:
                  Gourdin: "mace"
                  relique: [nether_star, "minecraft:heart_of_the_sea"]
                  tranchant: "sword, axe"
                  pomme de terre: "potato"
                  faute: "swrod"
                  moitie: "sword swrod"
                  vide:
                """);
        List<String> warnings = new ArrayList<>();
        Map<String, List<String>> own = SearchWords.own(yaml, word -> ItemSearch.known(ITEMS, word), collecting(warnings));
        assertEquals(Map.of("gourdin", List.of("mace"), "relique", List.of("nether_star", "heart_of_the_sea"),
                "tranchant", List.of("sword", "axe"), "moitie", List.of("sword")), own);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("« pomme de terre »") && warnings.getFirst().contains("« swrod » pour « faute »"),
                warnings.toString());

        ItemSearch mine = new ItemSearch(ITEMS, LISTED, new SearchWords(own), null);
        assertEquals(List.of("mace"), mine.find("gourdins", i -> true).items());
        assertEquals(List.of("nether_star", "heart_of_the_sea"), mine.find("relique", i -> true).items(), "identifiants entiers");
    }

    /** Le fichier livré n'ajoute rien et n'avertit de rien ; ses exemples, une fois activés, sont tous valables. */
    @Test
    void shippedFile() throws Exception {
        String text;
        try (InputStream in = ItemSearchTest.class.getResourceAsStream("/recherche.yml")) {
            assertNotNull(in, "recherche.yml absent des ressources");
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> warnings = new ArrayList<>();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        assertEquals(Map.of(), SearchWords.own(yaml, word -> ItemSearch.known(ITEMS, word), collecting(warnings)));

        YamlConfiguration enabled = new YamlConfiguration();
        enabled.loadFromString(text.replaceAll("(?m)^#  ", "  ")); // le seul geste que le fichier demande
        assertEquals(3, SearchWords.own(enabled, word -> ItemSearch.known(ITEMS, word), collecting(warnings)).size());
        assertEquals(List.of(), warnings);
    }

    private static Logger collecting(List<String> warnings) {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                warnings.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return log;
    }
}
