package fr.andariell.itemcustomizer.integration;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ItemOriginsTest {

    /** Plugins « installés » pour le test, cherchés comme le fait le serveur (casse ignorée). */
    private static Function<String, String> installed(String... names) {
        return n -> {
            for (String p : names) if (p.equalsIgnoreCase(n)) return p;
            return null;
        };
    }

    @Test
    void namespaceIsMatchedToTheInstalledPlugin() {
        assertEquals(new ItemOrigins.Origin("oraxen", "Oraxen"),
                ItemOrigins.resolve(List.of("oraxen"), Set.of(), installed("Oraxen", "Vault")));
    }

    @Test
    void breweryKeysBelongToWhicheverBreweryIsInstalled() {
        assertEquals("TheBrewingProject",
                ItemOrigins.resolve(List.of("brewery"), Set.of(), installed("TheBrewingProject")).plugin());
        assertEquals("BreweryX", ItemOrigins.resolve(List.of("brewery"), Set.of(), installed("BreweryX")).plugin());
        assertEquals("BreweryRecipes", ItemOrigins.resolve(List.of("brewery_recipes"), Set.of(),
                installed("TheBrewingProject", "BreweryRecipes")).plugin());
        // Plus aucun Brewery : la catégorie garde l'espace de noms.
        assertEquals(new ItemOrigins.Origin("brewery", null),
                ItemOrigins.resolve(List.of("brewery"), Set.of(), installed()));
    }

    @Test
    void gameAndItemCustomizerKeysAreNeverAnOrigin() {
        assertNull(ItemOrigins.resolve(List.of("itemcustomizer", "minecraft"), Set.of(), installed("ItemCustomizer")));
        // Une boisson personnalisée ici reste une boisson de Brewery.
        assertEquals("TheBrewingProject", ItemOrigins.resolve(List.of("itemcustomizer", "brewery"), Set.of(),
                installed("TheBrewingProject", "ItemCustomizer")).plugin());
    }

    @Test
    void installedPluginWinsThenAlphabeticalOrder() {
        assertEquals("Nexo", ItemOrigins.resolve(List.of("ancien", "nexo"), Set.of(), installed("Nexo")).plugin());
        assertEquals("aaa", ItemOrigins.resolve(List.of("zzz", "aaa"), Set.of(), installed()).namespace());
    }

    @Test
    void ignoredNamespacesAreSkipped() {
        Map<String, String> none = Map.of();
        assertNull(ItemOrigins.resolve(List.of("antidupe"), Set.of("antidupe"), none::get));
        assertEquals("Oraxen", ItemOrigins.resolve(List.of("antidupe", "oraxen"), Set.of("antidupe"),
                installed("AntiDupe", "Oraxen")).plugin());
    }
}
