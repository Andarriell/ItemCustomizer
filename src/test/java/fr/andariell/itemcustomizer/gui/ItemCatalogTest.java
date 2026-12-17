package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.edit.Values;
import net.kyori.adventure.key.Key;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemCatalogTest {

    /** Recherche du sélecteur : texte saisi dans le chat par un joueur, donc à nettoyer. */
    @Test
    void rechercheNormalisee() {
        assertEquals("diamond sword", ItemCatalog.normalize("Diamond Sword"));
        assertEquals("oak log", ItemCatalog.normalize("   oak    log  "));
        assertEquals("diamond_sword", ItemCatalog.normalize("diamond-sword"));
        assertEquals("stone", ItemCatalog.normalize("minecraft:stone"));
        assertEquals("a".repeat(32), ItemCatalog.normalize("a".repeat(32)));
    }

    @Test
    void rechercheRefusee() {
        assertNull(ItemCatalog.normalize(null));
        assertNull(ItemCatalog.normalize(""));
        assertNull(ItemCatalog.normalize("   "));
        assertNull(ItemCatalog.normalize("épée")); // les identifiants sont en anglais, sans accent
        assertNull(ItemCatalog.normalize("../stone"));
        assertNull(ItemCatalog.normalize("<red>stone"));
        assertNull(ItemCatalog.normalize("a".repeat(33)));
    }

    /**
     * Le creation.yml livré ne doit contenir que des items et des tags de cette version de Paper : sinon chaque serveur
     * qui installe le plugin aurait un avertissement en console dès le premier démarrage. Les noms sont comparés aux
     * constantes de l'API (lues par réflexion, sans démarrer de serveur).
     */
    @Test
    void creationParDefautValide() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream in = ItemCatalogTest.class.getResourceAsStream("/creation.yml")) {
            assertNotNull(in, "creation.yml absent des ressources");
            yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        ConfigurationSection tabs = yaml.getConfigurationSection("onglets");
        assertNotNull(tabs, "section onglets absente");
        assertTrue(tabs.getKeys(false).size() <= ItemCatalog.MAX_TABS, "trop d'onglets");

        Set<String> items = constants("org.bukkit.inventory.ItemType");
        Set<String> tags = constants("io.papermc.paper.registry.keys.tags.ItemTypeTagKeys");
        for (String id : tabs.getKeys(false)) {
            ConfigurationSection t = tabs.getConfigurationSection(id);
            assertNotNull(t, id + " n'est pas un onglet");
            assertNotNull(t.getString("nom"), id + " : nom manquant");
            List<String> entries = new ArrayList<>(t.getStringList("items"));
            assertFalse(entries.isEmpty(), id + " : aucun item");
            assertEquals(entries.size(), Set.copyOf(entries).size(), id + " : item en double");
            String icon = t.getString("icone");
            assertNotNull(icon, id + " : icone manquante");
            assertFalse(icon.startsWith("#"), id + " : l'icône doit être un item, pas un tag");
            entries.add(icon);
            for (String raw : entries) {
                boolean tag = raw.startsWith("#");
                Key key = Values.key(tag ? raw.substring(1) : raw);
                assertNotNull(key, id + " : identifiant invalide " + raw);
                assertEquals("minecraft", key.namespace(), id + " : " + raw);
                String constant = key.value().toUpperCase(Locale.ROOT);
                assertTrue((tag ? tags : items).contains(constant), id + " : " + raw + " n'existe pas dans cette version");
            }
        }
    }

    /** Noms des constantes publiques d'une classe de l'API, sans l'initialiser (elle demanderait un serveur). */
    private static Set<String> constants(String className) throws ClassNotFoundException {
        Class<?> c = Class.forName(className, false, ItemCatalogTest.class.getClassLoader());
        Set<String> names = new HashSet<>();
        for (Field f : c.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && Modifier.isPublic(f.getModifiers())) names.add(f.getName());
        }
        return names;
    }
}
