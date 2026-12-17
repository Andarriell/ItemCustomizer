package fr.andariell.itemcustomizer.integration;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * Catalogue d'items custom d'un autre plugin, proposé dans « Créer un objet » (bouton « Items des plugins »). Un
 * connecteur par plugin l'implémente ; aucun type du plugin externe n'apparaît ici, pour que cette interface se
 * charge même quand il est absent (voir {@link Integrations}).
 * <p>
 * Les items sont toujours fabriqués par le plugin d'origine, jamais imités : ils gardent ce qui les fait marcher
 * (recette et qualité d'une boisson, par exemple).
 */
public interface ItemProvider {

    /** Une version proposée de chaque item (qualité d'une boisson...). */
    record Variant(String key, String label) {
    }

    /** Nom du plugin, tel que dans son plugin.yml. */
    String plugin();

    /** Nom de l'onglet. */
    String title();

    /** Icône de l'onglet. */
    Material icon();

    /** Le plugin est-il utilisable maintenant ? Il a pu être désactivé depuis le démarrage. */
    boolean available();

    /** Identifiants des items proposés, triés ; vide tant que le plugin n'a pas fini de charger les siens. */
    List<String> ids();

    /** Versions proposées, la première par défaut ; vide si chaque item n'existe qu'en une version. */
    List<Variant> variants();

    /**
     * Ce que ce plugin sait de l'item (pour une boisson : recette, qualité, score), en lignes prêtes à afficher dans
     * /ic info, la bibliothèque et l'éditeur. Vide si l'item n'est pas l'un des siens.
     */
    default List<Component> describe(ItemStack item) {
        return List.of();
    }

    /** Sait fabriquer ses items « scellés » (voir {@link #create(String, String, String)}). */
    default boolean sealable() {
        return false;
    }

    /**
     * Comme {@link #create(String, String)}, scellé si {@code seal} n'est pas null : pour une boisson, le détail de la
     * recette est caché et {@code seal} (MiniMessage, vide pour aucun) s'affiche comme étiquette.
     */
    default ItemStack create(String id, String variant, String seal) {
        return create(id, variant);
    }

    /**
     * Ce qu'il faut savoir avant de personnaliser un de ses items (lignes MiniMessage, affichées dans l'éditeur sous
     * l'aperçu).
     */
    default List<String> editNotes() {
        return List.of();
    }

    /**
     * Items de la bibliothèque cités comme ingrédients par ce plugin (voir {@link BrewingIngredients}) : identifiant →
     * noms des recettes.
     */
    default Map<String, List<String>> libraryIngredients() {
        return Map.of();
    }

    /** Ce que les versions représentent, affiché sur le bouton qui les fait défiler. */
    default String variantTitle() {
        return "Version";
    }

    /**
     * Fabrique l'item {@code id} dans la version {@code variant} (une clé de {@link #variants}, ou null pour celle par
     * défaut). Null si cet item n'existe plus (configuration du plugin rechargée entre-temps).
     */
    ItemStack create(String id, String variant);
}
