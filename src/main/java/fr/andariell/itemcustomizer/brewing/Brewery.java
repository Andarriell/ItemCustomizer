package fr.andariell.itemcustomizer.brewing;

import org.bukkit.inventory.ItemStack;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Ce que l'éditeur de recettes demande au plugin de brassage installé. Aucun type de ce plugin ici : voir
 * Integrations, qui fournit le connecteur (et l'enveloppe pour qu'aucune de ses erreurs n'arrive jusqu'ici).
 */
public interface Brewery {

    /** Dossier du plugin, où se trouvent ses fichiers de recettes ; null s'il ne répond pas. */
    Path folder();

    BrewTime.Units units();

    /** Bois de tonneau acceptés, en minuscules (any, oak...). */
    List<String> barrels();

    /** Effets sur l'ivresse acceptés (alcohol, toxins...). */
    List<String> modifiers();

    /** Recettes actuellement chargées, par identifiant, celles en test comprises. */
    Set<String> recipes();

    /**
     * Réserve ces recettes (et elles seules) aux testeurs : pour tous les autres, elles n'existent pas. Appelable
     * depuis n'importe quel thread. {@code reloaded} : le plugin de brassage vient de relire ses recettes. Faux s'il
     * n'a pas répondu : elles sont alors peut-être ouvertes à tous.
     */
    boolean reserve(Set<String> ids, boolean reloaded);

    /** Montre les recettes réservées, le temps de l'action d'un testeur, puis les cache à nouveau. */
    void testing(boolean on);

    /** Ingrédient que le chaudron verrait dans cet item (sugar, brewery:gin, itemcustomizer:larme...), ou null. */
    String ingredient(ItemStack item);

    /** Une recette peut-elle citer cet ingrédient ? Sinon elle serait refusée. */
    boolean knows(String ingredient);

    /** La boisson finie de cette recette, fabriquée par le plugin de brassage ; null si la recette n'est pas chargée. */
    ItemStack drink(String recipe, Grade quality);

    /** Un exemplaire de l'ingrédient, pour l'afficher ; null s'il n'est pas connu ou n'a pas d'item à lui. */
    ItemStack icon(String ingredient);
}
