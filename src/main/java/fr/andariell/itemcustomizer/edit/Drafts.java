package fr.andariell.itemcustomizer.edit;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Brouillon de chaque joueur (un seul à la fois), et dernier item qu'il a ouvert dans l'éditeur. Utilisé uniquement depuis le thread principal (menus,
 * et réponses aux fenêtres, ramenées sur ce thread par TextDialog). Gardé en mémoire : perdu à la déconnexion ou à l'arrêt du
 * serveur, ce que les menus rappellent au joueur.
 */
public final class Drafts implements Listener {

    private final Map<UUID, DraftItem> drafts = new HashMap<>();
    /** Dernier item ouvert dans l'éditeur, en main ou brouillon : celui auquel on propose de revenir. */
    private final Map<UUID, EditTarget> last = new HashMap<>();

    /** Démarre un nouveau brouillon à partir de {@code base} (une seule unité), en remplaçant le précédent. */
    public DraftItem create(Player player, ItemStack base) {
        return create(player, base, null);
    }

    /** Brouillon d'un item de la bibliothèque ({@code libraryId}), à remettre à jour une fois modifié. */
    public DraftItem create(Player player, ItemStack base, String libraryId) {
        DraftItem draft = new DraftItem(this, player, base.asOne(), libraryId);
        drafts.put(player.getUniqueId(), draft);
        return draft;
    }

    /** Le brouillon du joueur, ou null s'il n'en a pas. */
    public DraftItem get(Player player) {
        return drafts.get(player.getUniqueId());
    }

    /** L'éditeur affiche cet item : c'est lui que {@link #inProgress} rend désormais. */
    public void opened(EditTarget target) {
        last.put(target.player().getUniqueId(), target);
    }

    /**
     * L'item auquel revenir : le dernier ouvert s'il est toujours là, sinon le brouillon ; null s'il n'y a ni l'un ni
     * l'autre.
     */
    public EditTarget inProgress(Player player) {
        EditTarget target = last.get(player.getUniqueId());
        return target != null && target.current() != null ? target : get(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        drafts.remove(e.getPlayer().getUniqueId());
        last.remove(e.getPlayer().getUniqueId());
    }
}
