package fr.andariell.itemcustomizer.edit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.inventory.ItemStack;

/**
 * Règles que Minecraft impose à un item pour pouvoir l'enregistrer. Une combinaison interdite n'est pas toujours
 * refusée sur le moment : l'item est accepté puis disparaît à la sauvegarde suivante (joueur ou coffre). Vérifiées par
 * {@link ItemEditor} après chaque modification, quel que soit le menu qui l'a faite.
 */
public final class ItemRules {

    private ItemRules() {
    }

    /** Problème qui empêcherait d'enregistrer l'item, ou null s'il est valide. */
    public static String problem(ItemStack it) {
        int maxStack = it.getMaxStackSize();
        if (it.hasData(DataComponentTypes.MAX_DAMAGE) && maxStack > 1) {
            return "un item qui s'use ne peut pas s'empiler : mets sa taille de pile à 1 (menu Apparence) ou retire "
                    + "sa durabilité (menu Enchantements et durabilité)";
        }
        if (it.getAmount() > maxStack) {
            return "tu tiens " + it.getAmount() + " items, plus que la taille de pile (" + maxStack
                    + ") : sépare d'abord la pile";
        }
        return null;
    }
}
