package fr.andariell.itemcustomizer.edit;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Item créé de zéro dans le menu : il n'existe qu'en mémoire tant que le joueur ne l'a pas pris ou enregistré dans la
 * bibliothèque. Un seul brouillon par joueur ({@link Drafts}) : dès qu'il est remplacé par un nouveau, l'ancien n'est
 * plus modifiable (une réponse à une question posée avant ne s'applique pas à un item que le joueur ne voit plus).
 * <p>
 * Un brouillon ouvert depuis la bibliothèque, ou qu'on vient d'y enregistrer ({@link #link}), y est lié
 * ({@link #libraryId}) : on le remet à jour au lieu d'en créer un nouveau, et on n'en prend pas une simple copie (un
 * exemplaire doit sortir de la bibliothèque, identifié, compté et certifié, sinon une édition limitée se contournerait).
 */
public final class DraftItem extends EditTarget {

    private final Drafts drafts;
    /** Identifiant de l'item de bibliothèque modifié, ou null pour un item créé de zéro et pas encore enregistré. */
    private String libraryId;
    /** L'item tel qu'il a été créé ou enregistré : sert à savoir si le joueur a des changements non enregistrés. */
    private ItemStack original;
    private ItemStack item;

    DraftItem(Drafts drafts, Player player, ItemStack item, String libraryId) {
        super(player);
        this.drafts = drafts;
        this.libraryId = libraryId;
        this.original = item.clone();
        this.item = item.clone();
    }

    /** Identifiant de l'item de bibliothèque que ce brouillon modifie, ou null. */
    public String libraryId() {
        return libraryId;
    }

    /** À appeler après l'enregistrement dans la bibliothèque : plus rien à perdre en le remplaçant. */
    public void markSaved() {
        original = item.clone();
    }

    /** Vient d'être enregistré sous cet identifiant : ce brouillon est désormais celui de l'item de la bibliothèque. */
    public void link(String id, ItemStack saved) {
        libraryId = id;
        item = saved.asOne();
        markSaved();
    }

    /** Une copie de l'item (le brouillon ne se modifie que par {@link #edit} ou {@link ItemEditor#apply}). */
    @Override
    public ItemStack current() {
        return drafts.get(player) == this ? item.clone() : null;
    }

    @Override
    public boolean isDraft() {
        return true;
    }

    @Override
    void replace(ItemStack modified) {
        item = modified.clone();
    }

    /** true si le joueur l'a modifié depuis sa création ou son enregistrement (le remplacer ferait perdre ce travail). */
    public boolean isCustomized() {
        return !item.isSimilar(original);
    }
}
