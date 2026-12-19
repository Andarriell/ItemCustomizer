package fr.andariell.itemcustomizer.integration;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Plugin d'origine d'un item, lu dans les clés de ses données de plugin : un plugin qui fabrique des items custom les
 * marque avec des clés à son espace de noms (« brewery:tag » pour une boisson, « oraxen:id »...). Un item que rien
 * ne marque (vanilla, ou créé avec ItemCustomizer) n'a pas d'origine. Aucune dépendance : marche avec tout plugin.
 * <p>
 * Limites : un plugin qui range ses données ailleurs (certains anciens plugins écrivent directement dans les données
 * brutes de l'item) n'est pas reconnu ; un plugin qui marque tous les items qui passent (anti-duplication, verrous...)
 * serait pris pour leur origine : son espace de noms s'ignore dans config.yml (origines.ignorer).
 */
public final class ItemOrigins {

    /**
     * @param namespace espace de noms des clés trouvées sur l'item
     * @param plugin    nom du plugin installé qui lui correspond, null s'il n'est pas (ou plus) installé
     */
    public record Origin(String namespace, String plugin) {

        /** Nom à afficher : le plugin s'il est installé, sinon l'espace de noms tel quel. */
        public String label() {
            return plugin != null ? plugin : namespace;
        }
    }

    /** Espace de noms des données posées par ItemCustomizer (texte source, pouvoirs, certificat, bibliothèque). */
    public static final String OWN = "itemcustomizer";
    /** Jamais une origine : le jeu lui-même, et ItemCustomizer. */
    private static final Set<String> NEVER = Set.of(NamespacedKey.MINECRAFT, OWN);

    /**
     * Plugins dont l'espace de noms n'est pas leur nom : les différentes versions de Brewery écrivent toutes
     * « brewery », BreweryRecipes écrit « brewery_recipes ». Le premier installé de la liste l'emporte.
     */
    private static final Map<String, List<String>> ALIASES = Map.of(
            "brewery", List.of("TheBrewingProject", "BreweryX", "Brewery"),
            "brewery_recipes", List.of("BreweryRecipes"));

    /** Espaces de noms à ne jamais prendre pour une origine (config.yml, relu après /ic reload). */
    private final Supplier<Set<String>> ignored;

    public ItemOrigins(Supplier<Set<String>> ignored) {
        this.ignored = ignored;
    }

    /** Origine de l'item, ou null s'il n'en a pas. */
    public Origin of(ItemStack item) {
        if (item == null || item.isEmpty()) return null;
        Set<NamespacedKey> keys = item.getPersistentDataContainer().getKeys();
        if (keys.isEmpty()) return null;
        return resolve(keys.stream().map(NamespacedKey::getNamespace).toList(), ignored.get(), ItemOrigins::installed);
    }

    /** L'item est-il une boisson d'un plugin de brassage (TheBrewingProject, BreweryX...) ? */
    public static boolean isBrew(ItemStack item) {
        return has(item, "brewery");
    }

    /**
     * L'item porte-t-il des données d'ItemCustomizer (nom ou description réglés ici, pouvoirs, certificat, identifiant
     * de bibliothèque) ? Un plugin qui refabrique l'item les ferait disparaître.
     */
    public static boolean touchedByItemCustomizer(ItemStack item) {
        return has(item, OWN);
    }

    /**
     * L'item ne porte-t-il que des données d'ItemCustomizer ? On peut alors en ajouter sans gêner un autre plugin, qui
     * ne reconnaîtrait peut-être plus son item (une clé de coffre comparée à l'identique), ni marquer un item ordinaire.
     */
    public static boolean madeHere(ItemStack item) {
        if (item == null || item.isEmpty()) return false;
        Set<NamespacedKey> keys = item.getPersistentDataContainer().getKeys();
        return !keys.isEmpty() && keys.stream().allMatch(k -> k.getNamespace().equals(OWN));
    }

    private static boolean has(ItemStack item, String namespace) {
        if (item == null || item.isEmpty()) return false;
        for (NamespacedKey k : item.getPersistentDataContainer().getKeys()) {
            if (k.getNamespace().equals(namespace)) return true;
        }
        return false;
    }

    /**
     * Choisit l'origine parmi les espaces de noms trouvés : de préférence celui d'un plugin installé, sinon le premier
     * par ordre alphabétique, pour qu'un même item soit toujours rangé au même endroit.
     *
     * @param pluginFor nom exact du plugin installé qui porte ce nom (casse ignorée), ou null
     */
    static Origin resolve(Collection<String> namespaces, Set<String> ignored, Function<String, String> pluginFor) {
        Origin fallback = null;
        for (String ns : new TreeSet<>(namespaces)) {
            if (NEVER.contains(ns) || ignored.contains(ns)) continue;
            String plugin = pluginOf(ns, pluginFor);
            if (plugin != null) return new Origin(ns, plugin);
            if (fallback == null) fallback = new Origin(ns, null);
        }
        return fallback;
    }

    private static String pluginOf(String namespace, Function<String, String> pluginFor) {
        for (String alias : ALIASES.getOrDefault(namespace, List.of())) {
            String p = pluginFor.apply(alias);
            if (p != null) return p;
        }
        return pluginFor.apply(namespace);
    }

    /**
     * Nom exact du plugin installé appelé {@code name}, casse ignorée : une clé créée avec
     * {@code new NamespacedKey(plugin, ...)} a pour espace de noms le nom du plugin en minuscules.
     */
    private static String installed(String name) {
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (p.getName().equalsIgnoreCase(name)) return p.getName();
        }
        return null;
    }
}
