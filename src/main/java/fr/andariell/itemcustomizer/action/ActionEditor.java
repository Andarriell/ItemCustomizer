package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.action.ItemBehavior.Action;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.ItemEditor;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Modification du comportement signé de l'item édité (actions, protections, effets passifs). Règles de sécurité
 * appliquées ici, au moment d'écrire :
 * <ul>
 *   <li>un comportement à la signature invalide n'est jamais repris (sinon modifier l'item le validerait) ;</li>
 *   <li>une commande console a tous les droits : qui l'a mise dans un item est noté dans la console.</li>
 * </ul>
 */
public final class ActionEditor {

    private final ItemEditor editor;
    private final ActionStore store;
    private final Msg msg;
    private final Logger log;

    public ActionEditor(ItemEditor editor, ActionStore store, Msg msg, Logger log) {
        this.editor = editor;
        this.store = store;
        this.msg = msg;
        this.log = log;
    }

    public ActionStore store() {
        return store;
    }

    /**
     * Modifie le comportement signé de l'item. {@code change} renvoie le nouveau comportement, ou null pour refuser
     * (message déjà envoyé).
     */
    public boolean change(EditTarget target, Function<ItemBehavior, ItemBehavior> change) {
        Player p = target.player();
        if (!store.available()) {
            msg.send(p, "<red>Les pouvoirs des items sont désactivés : la clé du serveur est illisible (voir la console).");
            return false;
        }
        List<Action> before = commands(target);
        boolean applied = editor.apply(target, it -> {
            ActionStore.Read read = store.read(it);
            // Signature invalide : on repart de zéro, pour ne jamais signer ce que le serveur n'a pas créé.
            ItemBehavior current = read.status() == ActionStore.Status.VALID ? read.behavior() : ItemBehavior.empty();
            ItemBehavior next = change.apply(current);
            if (next == null) return false;
            if (next.actions().size() > ItemBehavior.MAX_ACTIONS) {
                msg.send(p, "<red>" + ItemBehavior.MAX_ACTIONS + " actions au maximum par item.");
                return false;
            }
            if (next.passives().size() > ItemBehavior.MAX_PASSIVES) {
                msg.send(p, "<red>" + ItemBehavior.MAX_PASSIVES + " effets passifs au maximum par item.");
                return false;
            }
            store.write(it, next);
            return true;
        });
        if (applied) logCommands(p, before, commands(target));
        return applied;
    }

    private List<Action> commands(EditTarget target) {
        ItemBehavior b = store.behavior(target.current());
        return b == null ? List.of() : b.commandActions();
    }

    private void logCommands(Player p, List<Action> before, List<Action> after) {
        if (after.equals(before)) return;
        log.info(p.getName() + " a changé les commandes d'un item : " + (after.isEmpty() ? "plus aucune" : after.stream()
                .map(a -> a.type().code + " (" + a.trigger().code + ") « " + a.value() + " »")
                .collect(Collectors.joining(", "))));
    }
}
