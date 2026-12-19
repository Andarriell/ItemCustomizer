package fr.andariell.itemcustomizer.edit;

import fr.andariell.itemcustomizer.text.ItemText;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RaritiesTest {

    @Test
    void lignesDuPalierPrecedentRetirees() {
        layout(List.of("H", "a", "b", "", "F"), List.of("H"), List.of("", "F"), 1, 3, 0, 3, 4);
        layout(List.of("a", "b"), List.of(), List.of(), 0, 2);
        // Description vide : en-tête et pied seulement.
        layout(List.of("H", "F"), List.of("H"), List.of("F"), 1, 1, 0, 1);
        // Description vidée autour de la ligne vide de séparation.
        layout(List.of("H", "", "F"), List.of("H"), List.of("", "F"), 1, 1, 0, 1, 2);
    }

    /** Des lignes mises au-dessus ou au-dessous depuis ne doivent pas faire oublier celles du palier. */
    @Test
    void lignesDeplaceesReconnues() {
        layout(List.of("a", "H", "F"), List.of("H"), List.of("F"), 0, 1, 1, 2);
        layout(List.of("a", "H", "b", "F"), List.of("H"), List.of("F"), 0, 3, 1, 3);
        layout(List.of("a", "", "F", "b"), List.of(), List.of("", "F"), 0, 4, 1, 2);
        // Séparation remplie à la main : elle appartient à l'item, le pied reste celui du palier.
        layout(List.of("a", "x", "F"), List.of(), List.of("", "F"), 0, 2, 2);
        // Même texte écrit dans la description : c'est le dernier qui est le pied.
        layout(List.of("F", "a", "", "F"), List.of(), List.of("", "F"), 0, 2, 2, 3);
    }

    /** Pied d'un palier et d'un ajout : deux lignes, chacune reconnue même si l'autre a été retirée, modifiée ou déplacée. */
    @Test
    void piedDeDeuxLignes() {
        List<String> foot = List.of("", "P", "M");
        layout(List.of("H", "a", "", "P", "M"), List.of("H"), foot, 1, 2, 0, 2, 3, 4);
        layout(List.of("P", "M"), List.of(), List.of("P", "M"), 0, 0, 0, 1);
        layout(List.of("a", "", "P"), List.of(), foot, 0, 1, 1, 2);
        layout(List.of("a", "", "M"), List.of(), foot, 0, 1, 1, 2);
        // Ligne du palier modifiée à la main : elle et la ligne vide au-dessus sont à l'item.
        layout(List.of("a", "", "P modifié", "M"), List.of(), foot, 0, 3, 3);
        layout(List.of("a", "", "P", "M modifié"), List.of(), foot, 0, 4, 1, 2);
        // Ajout déplacé tout en haut : la ligne vide reste celle du palier.
        layout(List.of("M", "a", "", "P"), List.of(), foot, 0, 2, 0, 2, 3);
        // Deux en-têtes.
        layout(List.of("H", "J", "a"), List.of("H", "J"), List.of(), 2, 3, 0, 1);
    }

    private static void layout(List<String> lore, List<String> top, List<String> bottom, int start, int end, int... added) {
        Rarities.Layout l = Rarities.layout(lore, top, bottom);
        assertArrayEquals(added, l.added().stream().toArray(), lore.toString());
        assertEquals(List.of(start, end), List.of(l.start(), l.end()), lore.toString());
    }

    /** Une ligne modifiée à la main depuis appartient à l'item : elle n'est jamais retirée. */
    @Test
    void lignesModifieesGardees() {
        layout(List.of("H modifié", "a", "", "F"), List.of("H"), List.of("", "F"), 0, 2, 2, 3);
        layout(List.of("a", "", "F modifié"), List.of(), List.of("", "F"), 0, 3);
        // Les lignes du haut et du bas ne se chevauchent jamais.
        layout(List.of("X"), List.of("X"), List.of("X"), 1, 1, 0);
        layout(List.of("H"), List.of("H"), List.of("", "F"), 1, 1, 0);
        // Un en-tête sans texte (balises seules) ne désigne aucune ligne vide de l'item.
        layout(List.of("a", "", "b"), List.of(""), List.of(), 0, 3);
    }

    @Test
    void charteParDefautValide(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("raretes.yml");
        try (InputStream in = RaritiesTest.class.getResourceAsStream("/raretes.yml")) {
            Files.copy(in, file);
        }
        List<String> warnings = new ArrayList<>();
        List<Rarities.Tier> tiers = Rarities.load(file.toFile(), collecting(warnings));
        assertEquals(List.of(), warnings);
        assertEquals(List.of("commun", "peu-commun", "rare", "epique", "legendaire", "mythique", "celeste",
                        "divin", "primordial", "astral", "unique", "evenement", "maudit"),
                tiers.stream().map(Rarities.Tier::id).toList());
        assertNull(tiers.getFirst().glint());
        assertEquals(Boolean.TRUE, tiers.get(4).glint());
        // Chaque palier livré colore lui-même le nom : la rareté Minecraft (d'autres couleurs) n'y sert jamais.
        for (Rarities.Tier t : tiers) {
            assertNull(t.rarity(), t.id());
            assertTrue(ItemText.hasColor(ItemText.parse(t.style() + "x")), t.id());
        }
        // Une étoile de plus à chaque niveau, les quatre du sommet à égalité ; aucune pour les paliers à part.
        assertEquals(List.of(0L, 1L, 2L, 3L, 4L, 5L, 6L, 6L, 6L, 6L, 0L, 0L, 0L), tiers.stream()
                .map(t -> Rarities.plain(t.footer()).chars().filter(c -> c == '✦').count()).toList());
        assertEquals(List.of("unique", "evenement", "maudit"),
                tiers.stream().filter(Rarities.Tier::extra).map(Rarities.Tier::id).toList());
    }

    private static Rarities.Tier tier(String id, boolean extra, Boolean glint) {
        return new Rarities.Tier(id, id, "", "", "", glint, null, extra);
    }

    /** Un palier, un ajout ou les deux ; un ajout seul est noté comme un palier, la seule forme d'avant la 0.39.0. */
    @Test
    void palierEtAjout() {
        Rarities.Tier rare = tier("rare", false, null), divin = tier("divin", false, true);
        Rarities.Tier unique = tier("unique", true, true), terne = tier("terne", true, false);
        List<Rarities.Tier> charter = List.of(rare, divin, unique, terne);
        assertEquals(Rarities.Choice.NONE, Rarities.choice(charter, null, null));
        assertEquals(new Rarities.Choice(rare, null), Rarities.choice(charter, "rare", null));
        assertEquals(new Rarities.Choice(null, unique), Rarities.choice(charter, "unique", null));
        assertEquals(new Rarities.Choice(rare, unique), Rarities.choice(charter, "rare", "unique"));
        // Charte changée depuis : ce qui n'y est plus est laissé de côté, et un palier n'est pas un ajout.
        assertEquals(new Rarities.Choice(null, unique), Rarities.choice(charter, "disparu", "unique"));
        assertEquals(new Rarities.Choice(rare, null), Rarities.choice(charter, "rare", "disparu"));
        assertEquals(new Rarities.Choice(rare, null), Rarities.choice(charter, "rare", "divin"));
        assertEquals(new Rarities.Choice(null, terne), Rarities.choice(charter, "unique", "terne"));

        Rarities.Choice both = Rarities.Choice.NONE.with(unique).with(rare);
        assertEquals(List.of(rare, unique), both.parts());
        assertEquals(List.of(divin, unique), both.with(divin).parts());
        assertEquals(List.of(rare, terne), both.with(terne).parts());
        assertEquals(List.of(rare), both.withoutExtra().parts());
        assertNull(Rarities.Choice.NONE.with(rare).glint());
        assertEquals(true, both.glint());
        assertEquals(false, both.with(divin).with(terne).glint(), "l'ajout l'emporte");
    }

    @Test
    void tropDePaliersOuDAjouts(@TempDir Path dir) throws Exception {
        StringBuilder yaml = new StringBuilder("raretes:\n");
        for (int i = 1; i <= 16; i++) {
            yaml.append("  p").append(i).append(": {pied: P}\n  a").append(i).append(": {pied: A, en-plus: true}\n");
        }
        Path file = dir.resolve("raretes.yml");
        Files.writeString(file, yaml);
        List<String> warnings = new ArrayList<>();
        List<Rarities.Tier> tiers = Rarities.load(file.toFile(), collecting(warnings));
        assertEquals(Rarities.MAX_EXTRAS, tiers.stream().filter(Rarities.Tier::extra).count());
        assertEquals(Rarities.MAX_TIERS, tiers.stream().filter(t -> !t.extra()).count());
        assertEquals(1, warnings.size(), warnings.toString());
    }

    /**
     * Les lignes d'un palier se reconnaissent à leur texte : une nouvelle charte peut changer les couleurs, mais un
     * texte changé laisserait l'ancienne ligne dans les items déjà créés, à côté de la nouvelle.
     */
    @Test
    void textesDesPaliersConserves(@TempDir Path dir) throws Exception {
        List<List<Rarities.Tier>> charters = new ArrayList<>();
        for (String name : List.of("/raretes-0.27.yml", "/raretes-0.28.0.yml", "/raretes-0.38.yml", "/raretes.yml")) {
            Path file = dir.resolve("raretes.yml");
            try (InputStream in = RaritiesTest.class.getResourceAsStream(name)) {
                Files.copy(in, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            charters.add(Rarities.load(file.toFile(), collecting(new ArrayList<>())));
        }
        List<Rarities.Tier> before = new ArrayList<>(charters.getFirst());
        before.addAll(charters.get(1));
        before.addAll(charters.get(2));
        assertEquals(6 + 10 + 13, before.size());
        for (Rarities.Tier old : before) {
            Rarities.Tier now = Rarities.find(charters.getLast(), old.id());
            assertEquals(Rarities.plain(old.header()), Rarities.plain(now.header()), old.id());
            assertEquals(Rarities.plain(old.footer()), Rarities.plain(now.footer()), old.id());
        }
    }

    /** Seule la charte d'une ancienne version, intacte, peut être remplacée par une mise à jour. */
    @ParameterizedTest
    @ValueSource(strings = {"/raretes-0.12.yml", "/raretes-0.17.yml", "/raretes-0.23.yml", "/raretes-0.27.yml",
            "/raretes-0.28.0.yml", "/raretes-0.38.yml"})
    void ancienneCharteIntacteReconnue(String name, @TempDir Path dir) throws Exception {
        String old;
        try (InputStream in = RaritiesTest.class.getResourceAsStream(name)) {
            old = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
        Path file = dir.resolve("raretes.yml");
        Files.writeString(file, old);
        assertTrue(Rarities.isOldDefault(file.toFile()));
        Files.writeString(file, old.replace("\n", "\r\n"));
        assertTrue(Rarities.isOldDefault(file.toFile()), "réenregistrée avec des fins de ligne Windows");
        Files.writeString(file, old.replace("Légendaire", "Légende"));
        assertFalse(Rarities.isOldDefault(file.toFile()), "modifiée : elle appartient au serveur");
        try (InputStream in = RaritiesTest.class.getResourceAsStream("/raretes.yml")) {
            Files.copy(in, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        assertFalse(Rarities.isOldDefault(file.toFile()));
        assertFalse(Rarities.isOldDefault(dir.resolve("absent.yml").toFile()));
    }

    @Test
    void palierInvalideIgnore(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("raretes.yml");
        Files.writeString(file, """
                raretes:
                  "Mauvais id":
                    style-nom: "<red>"
                  bon:
                    style-nom: "<red>"
                    rarete: super
                    brillance: peut-etre
                """);
        List<String> warnings = new ArrayList<>();
        List<Rarities.Tier> tiers = Rarities.load(file.toFile(), collecting(warnings));
        assertEquals(1, tiers.size());
        assertNull(tiers.getFirst().rarity());
        assertNull(tiers.getFirst().glint());
        assertEquals("", tiers.getFirst().footer());
        assertEquals(2, warnings.size(), warnings.toString());
    }

    static Logger collecting(List<String> sink) {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                if (r.getLevel().intValue() >= Level.WARNING.intValue()) sink.add(r.getMessage());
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
