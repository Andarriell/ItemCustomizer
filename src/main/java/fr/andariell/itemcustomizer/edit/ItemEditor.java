package fr.andariell.itemcustomizer.edit;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Applique une modification à l'item en main, pour tous les menus et commandes : la permission et l'item sont
 * revérifiés au moment d'appliquer (la permission a pu être retirée, l'item a pu changer pendant une saisie).
 */
public final class ItemEditor {

    private final Msg msg;
    private final Logger log;

    public ItemEditor(Msg msg, Logger log) {
        this.msg = msg;
        this.log = log;
    }

    public boolean allowed(Player p) {
        return Perms.check(p, Perms.STAFF, msg);
    }

    public void itemChanged(Player p) {
        msg.send(p, "<red>L'item en cours d'édition a changé (ou n'est plus en main) : modification annulée.");
    }

    /**
     * Applique {@code change} à une copie de l'item puis la remet à sa place si {@code change} renvoie true (false =
     * refusé, le message est déjà envoyé). Renvoie true si l'item a été modifié.
     */
    public boolean apply(EditTarget target, Predicate<ItemStack> change) {
        Player p = target.player();
        if (!allowed(p)) return false;
        ItemStack item = target.current();
        if (item == null) {
            itemChanged(p);
            return false;
        }
        ItemStack copy = item.clone();
        try {
            if (!change.test(copy)) return false;
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Le serveur refuse certaines combinaisons de composants : on l'explique au lieu de laisser l'erreur
            // remonter (rien n'a été écrit, l'item est intact).
            msg.send(p, "<red>Modification refusée par le serveur : <white><e>", Msg.ph("e", String.valueOf(e.getMessage())));
            log.log(Level.FINE, "Modification refusée pour " + p.getName(), e);
            return false;
        } catch (RuntimeException e) {
            // Inattendu (bug, registre modifié par un datapack...) : l'item n'a pas été touché, on le dit et on
            // garde la trace complète en console pour pouvoir corriger.
            msg.send(p, "<red>Erreur inattendue : rien n'a été modifié (détails dans la console).");
            log.log(Level.WARNING, "Erreur en modifiant l'item de " + p.getName(), e);
            return false;
        }
        String problem = ItemRules.problem(copy);
        if (problem != null) {
            msg.send(p, "<red>Modification refusée : <gray><problem>", Msg.ph("problem", problem));
            return false;
        }
        target.replace(copy);
        return true;
    }
}
