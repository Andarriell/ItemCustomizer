package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.Perms;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Menu coffre du plugin. {@link MenuListener} annule tous les clics et glisser quand il est ouvert, revérifie la
 * permission, puis appelle {@link #onClick} au tick suivant pour les clics faits dans le menu lui-même.
 */
public interface Menu extends InventoryHolder {

    /** Permission sans laquelle un clic ferme le menu : par défaut, celle de créer et modifier. */
    default String permission() {
        return Perms.STAFF;
    }

    /** Clic dans le menu (inventaire du haut), déjà décalé au tick suivant. */
    void onClick(int slot, ClickType click);

    /**
     * Clic sur un item de son propre inventaire pendant que le menu est ouvert, décalé au tick suivant. L'item ne
     * bouge pas : {@code item} est une copie, qui ne sert qu'à le désigner. Par défaut, rien.
     */
    default void onOwnItemClick(ItemStack item, ClickType click) {
    }
}
