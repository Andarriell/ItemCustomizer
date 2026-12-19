package fr.andariell.itemcustomizer;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackSettingsTest {

    private static final String SHA1 = "a5".repeat(20);
    private final List<String> warnings = new ArrayList<>();

    private Settings.Pack read(String url, String sha1) {
        YamlConfiguration c = new YamlConfiguration();
        c.set("commandes-permises", List.of("give"));
        if (url != null) c.set("pack.adresse", url);
        if (sha1 != null) c.set("pack.sha1", sha1);
        return read(c);
    }

    private Settings.Pack read(YamlConfiguration c) {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                if (r.getMessage().startsWith("pack.")) warnings.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return Settings.load(c, log).pack();
    }

    @Test
    void offByDefault() {
        assertNull(read(null, null));
        assertNull(read("", ""));
        assertNull(read("  ", SHA1));
        assertEquals(List.of(), warnings, "éteint n'est pas une erreur");
    }

    @Test
    void goodPack() {
        Settings.Pack pack = read(" https://exemple.fr/pack.zip ", SHA1.toUpperCase());
        assertNotNull(pack);
        assertEquals("https://exemple.fr/pack.zip", pack.url().toString());
        assertEquals(SHA1, pack.sha1());
        assertEquals(List.of(), warnings);
        // L'identifiant suit le fichier : changé, le jeu doit le reprendre ; déplacé, non.
        assertEquals(pack.id(), read("https://ailleurs.fr/pack.zip", SHA1).id());
        assertNotEquals(pack.id(), read("https://exemple.fr/pack.zip", SHA1.replace('5', '6')).id());
    }

    /** Le cadre d'un palier avec un ajout n'est demandé au jeu que si le pack dit l'avoir. */
    @Test
    void combinedFramesAreOffByDefault() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("pack.adresse", "https://exemple.fr/pack.zip");
        c.set("pack.sha1", SHA1);
        c.set("pack.infobulles", List.of("rare", "maudit"));
        assertFalse(read(c).combined());
        c.set("pack.infobulles-combinees", true);
        assertTrue(read(c).combined());
        assertEquals(Set.of("rare", "maudit"), read(c).frames());
    }

    @Test
    void indentIsBounded() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("pack.adresse", "https://exemple.fr/pack.zip");
        c.set("pack.sha1", SHA1);
        assertEquals(8, read(c).indent(), "d'origine si le réglage manque");
        c.set("pack.retrait", 0);
        assertEquals(0, read(c).indent());
        assertEquals(List.of(), warnings);
        c.set("pack.retrait", 500);
        assertEquals(40, read(c).indent());
        c.set("pack.retrait", -3);
        assertEquals(0, read(c).indent());
        assertEquals(2, warnings.size(), warnings.toString());
    }

    @Test
    void itemTexturesAreForEveryone() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("pack.adresse", "https://exemple.fr/pack.zip");
        c.set("pack.sha1", SHA1);
        c.set("pack.menus", true);
        assertFalse(read(c).forEveryone(), "menus seuls : réservés à ceux qui les ouvrent");
        c.set("pack.objets", true);
        assertTrue(read(c).items() && read(c).forEveryone());
        assertEquals(List.of(), warnings);
    }

    @Test
    void badSettingsAreExplained() {
        for (String url : List.of("pack.zip", "file:///C:/pack.zip", "ftp://exemple.fr/pack.zip", "https:///pack.zip", "https://a b/")) {
            assertNull(read(url, SHA1), url);
        }
        assertEquals(5, warnings.size());
        for (String sha1 : new String[]{null, "", "abc", SHA1 + "0", SHA1.replace('5', 'g')}) {
            assertNull(read("https://exemple.fr/pack.zip", sha1), sha1);
        }
        assertEquals(10, warnings.size());
    }

    @Test
    void contentIsDescribed() {
        Settings.Pack bare = read("https://exemple.fr/pack.zip", SHA1);
        assertFalse(bare.required() || bare.menus() || bare.effects() || bare.centered() || bare.items() || bare.forEveryone());
        assertEquals(Set.of(), bare.frames());
        assertEquals(List.of(), bare.frameWidths());
        assertEquals(List.of(), bare.menuFrames());

        YamlConfiguration c = new YamlConfiguration();
        c.set("commandes-permises", List.of("give"));
        c.set("pack.adresse", "https://exemple.fr/pack.zip");
        c.set("pack.sha1", SHA1);
        c.set("pack.obligatoire", true);
        c.set("pack.menus", true);
        c.set("pack.infobulles", List.of("rare", "peu-commun", "Épique", "../../x"));
        c.set("pack.largeurs", List.of(200, 170, 170, 0, "large", 5000));
        Settings.Pack full = read(c);
        assertTrue(full.required() && full.menus());
        assertEquals(Set.of("rare", "peu-commun"), full.frames());
        assertTrue(full.forEveryone(), "les cadres se voient sur les objets de tous");
        assertEquals(List.of(170, 200), full.frameWidths(), "triées, sans doublon");
        assertEquals(5, warnings.size(), warnings.toString());

        warnings.clear();
        assertEquals("#F3E2C0", full.titleColor().asHexString(), "couleur d'origine si le réglage manque");
        c.set("pack.couleur-titre", "#3B2414");
        assertEquals("#3B2414", read(c).titleColor().asHexString());
        assertEquals(5, warnings.size(), "seuls les avertissements d'avant : " + warnings);
        for (String bad : List.of("", "brun", "#12", "#GGGGGG", "3B2414")) {
            warnings.clear();
            c.set("pack.couleur-titre", bad);
            assertEquals("#F3E2C0", read(c).titleColor().asHexString(), bad);
            assertTrue(warnings.stream().anyMatch(w -> w.startsWith("pack.couleur-titre")), bad + " : " + warnings);
        }
        c.set("pack.couleur-titre", "#3B2414");

        c.set("pack.effets", true);
        c.set("pack.titre-centre", true);
        assertTrue(read(c).effects() && read(c).centered());
        warnings.clear();
        c.set("pack.largeurs", List.of());
        assertFalse(read(c).centered(), "sans largeur, pas de milieu");
        assertTrue(warnings.stream().anyMatch(w -> w.startsWith("pack.titre-centre")), warnings.toString());
        warnings.clear();
        c.set("pack.infobulle-menus", List.of(240, "x", 100));
        assertEquals(List.of(100, 240), read(c).menuFrames());
        assertTrue(read(c).centered(), "les largeurs des menus suffisent");
        assertTrue(warnings.stream().anyMatch(w -> w.startsWith("pack.infobulle-menus")), warnings.toString());
    }
}
