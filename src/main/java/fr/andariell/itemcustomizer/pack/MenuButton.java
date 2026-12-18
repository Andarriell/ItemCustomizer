package fr.andariell.itemcustomizer.pack;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Marque invisible des boutons de menu : elle dit à {@link TooltipFrames} lesquels prennent le cadre des menus. Un objet montré pour
 * lui-même (celui qu'on édite, ceux de la bibliothèque) n'est pas marqué : son infobulle reste celle que verront les joueurs.
 */
public final class MenuButton {

    private static final NamespacedKey MARK = new NamespacedKey("itemcustomizer", "bouton");

    private MenuButton() {
    }

    /** Marque cette icône, et la renvoie. */
    public static ItemStack mark(ItemStack icon) {
        icon.editPersistentDataContainer(pdc -> pdc.set(MARK, PersistentDataType.BOOLEAN, true));
        return icon;
    }

    static boolean marked(ItemStack item) {
        return item.getPersistentDataContainer().has(MARK);
    }
}
