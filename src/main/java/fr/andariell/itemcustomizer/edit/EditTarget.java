package fr.andariell.itemcustomizer.edit;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.function.Consumer;

/**
 * Item en cours de modification, où qu'il soit : dans la main du joueur ({@link HeldItem}) ou en brouillon dans le
 * menu ({@link DraftItem}). Les menus et les éditeurs ne connaissent que cette classe : chaque modification relit
 * {@link #current()}, qui dit si l'item est toujours là et inchangé.
 */
public abstract sealed class EditTarget permits HeldItem, DraftItem {

    protected final Player player;

    EditTarget(Player player) {
        this.player = player;
    }

    public final Player player() {
        return player;
    }

    /**
     * L'item s'il est toujours disponible et inchangé ; null sinon (message à envoyer par l'appelant). Ne pas modifier
     * l'objet renvoyé : passer par {@link #edit} ou {@link ItemEditor#apply}.
     */
    public abstract ItemStack current();

    /** true pour un brouillon : l'item n'existe que dans le menu, pas dans l'inventaire. */
    public abstract boolean isDraft();

    /** Remplace l'item par sa version modifiée (à appeler juste après avoir vérifié {@link #current()}). */
    abstract void replace(ItemStack modified);

    /** Applique la modification à l'item et le réécrit ; false si l'item a changé entre-temps. */
    public final boolean edit(Consumer<ItemMeta> change) {
        ItemStack item = current();
        if (item == null) return false;
        item = item.clone();
        item.editMeta(change);
        replace(item);
        return true;
    }
}
