package fr.andariell.itemcustomizer.edit;

import fr.andariell.itemcustomizer.library.ItemLibrary;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Item tenu en main : l'emplacement de la main au moment où le joueur a commencé, et une copie de l'item. Entre
 * l'ouverture du menu et la réponse à une question, le menu est fermé et le joueur a pu changer d'item : sans cette
 * vérification, le texte prévu pour une épée serait appliqué à ce qu'il tient à ce moment-là.
 */
public final class HeldItem extends EditTarget {

    private final int slot;
    private ItemStack snapshot;

    private HeldItem(Player player, int slot, ItemStack snapshot) {
        super(player);
        this.slot = slot;
        this.snapshot = snapshot;
    }

    /** L'item en main du joueur, ou null s'il n'a rien en main. */
    public static HeldItem of(Player player) {
        int slot = player.getInventory().getHeldItemSlot();
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null || item.getType().isAir()) return null;
        return new HeldItem(player, slot, item.clone());
    }

    /**
     * L'item s'il est toujours à sa place et identique ; null sinon. La quantité peut avoir changé, et l'enregistrer dans
     * la bibliothèque lui a peut-être donné son identifiant.
     */
    @Override
    public ItemStack current() {
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null || item.getType().isAir() || !ItemLibrary.sameOrMarked(item, snapshot)) return null;
        return item;
    }

    @Override
    public boolean isDraft() {
        return false;
    }

    @Override
    void replace(ItemStack modified) {
        player.getInventory().setItem(slot, modified);
        snapshot = modified.clone();
    }
}
