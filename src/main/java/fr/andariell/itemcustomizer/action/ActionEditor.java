package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ItemBehavior.Action;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.ItemEditor;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Modification du comportement signé de l'item édité (actions, protections, effets passifs). Règles de sécurité
 * appliquées ici, au moment d'écrire :
 * <ul>
 *   <li>un comportement à la signature invalide n'est jamais repris (sinon modifier l'item le validerait) ;</li>
 *   <li>seules les commandes permises par config.yml entrent dans un item (voir {@link AllowedCommands}) ;</li>
 *   <li>qui a mis une commande dans un item, ou essayé, est noté dans la console.</li>
 * </ul>
 */
public final class ActionEditor {

    private final ItemEditor editor;
    private final ActionStore store;
    private final Supplier<AllowedCommands> allowed;
    private final Msg msg;
    private final Logger log;

    public ActionEditor(ItemEditor editor, ActionStore store, Supplier<AllowedCommands> allowed, Msg msg, Logger log) {
        this.editor = editor;
        this.store = store;
        this.allowed = allowed;
        this.msg = msg;
        this.log = log;
    }

    public ActionStore store() {
        return store;
    }

    public AllowedCommands allowed() {
        return allowed.get();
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
            if (refusesCommand(p, current, next)) return false;
            store.write(it, next);
            return true;
        });
        if (applied) logCommands(p, before, commands(target));
        return applied;
    }

    /**
     * Une commande ajoutée est-elle hors de la liste ? Celles qui étaient déjà dans l'item ne bloquent pas ses autres
     * réglages : elles ne se lanceront pas de toute façon (voir ActionListener).
     */
    private boolean refusesCommand(Player p, ItemBehavior before, ItemBehavior next) {
        List<Action> added = new ArrayList<>(next.commandActions());
        before.commandActions().forEach(added::remove);
        List<Action> refused = allowed.get().refused(added);
        if (refused.isEmpty()) return false;
        Action a = refused.getFirst();
        log.warning(p.getName() + " a voulu mettre dans un item une commande non permise : " + a.type().code + " « "
                + a.value() + " »");
        msg.send(p, "<red>Refusé : <why>.", Msg.ph("why", allowed.get().problem(a)));
        return true;
    }

    /** Ce que ce serveur permet, et, pour qui peut recharger le plugin, où ça se change. */
    public void explainAllowed(Player p) {
        List<String> list = allowed.get().list();
        msg.send(p, list.isEmpty() ? "<gray>Aucune commande n'est permise dans les items de ce serveur."
                : "<gray>Commandes permises : <white><list></white>.", Msg.ph("list", String.join(", ", list)));
        if (p.hasPermission(Perms.ADMIN)) {
            msg.send(p, "<gray>Pour en ajouter une : son nom dans <white>config.yml</white>, sous <white>"
                    + AllowedCommands.PATH + "</white>, puis <white>" + msg.command() + " reload</white>.");
        }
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
