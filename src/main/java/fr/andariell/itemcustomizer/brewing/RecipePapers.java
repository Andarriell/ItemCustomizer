package fr.andariell.itemcustomizer.brewing;

import org.bukkit.inventory.ItemStack;

/**
 * Ce que la case « Indices » demande au plugin qui donne des bouts de recettes aux joueurs (papiers et livre de
 * recettes). Aucun type de ce plugin ici : voir Integrations, qui fournit le connecteur. Thread du jeu uniquement.
 */
public interface RecipePapers {

    /** Façon dont un papier est abîmé. */
    enum Damage {NONE, ENCRYPTED, UNCERTAIN, DRUNK}

    /** Le plugin connaît-il cette recette ? Sinon un papier ne servirait à rien au joueur. Jamais une recette en test. */
    boolean knows(String recipe);

    /**
     * Papier lisible. Les passages abîmés sont tirés au sort à chaque appel ; {@code percent} (1 à 100) en règle la
     * force, sans effet pour {@link Damage#NONE}. Null si la recette n'est pas connue.
     */
    ItemStack readable(String recipe, Damage damage, int percent);

    /** Papier dont le contenu reste caché jusqu'au clic droit du joueur, tiré au sort à ce moment ; null si inconnue. */
    ItemStack sealed(String recipe, Damage damage);

    /** Le livre de recettes, où les papiers se rangent. */
    ItemStack book();

    /** Un papier lisible entre-t-il dans le livre par un clic droit ? Sinon il faut passer par un établi. */
    boolean redeemOnRightClick();

    /** Relit les recettes du plugin de brassage : il en garde une copie. Faux s'il n'a pas répondu. */
    boolean reload();
}
