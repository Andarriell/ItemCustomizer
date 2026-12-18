package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.edit.DraftItem;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.pack.MenuButton;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Case « Item en cours » : ramène d'un clic au menu principal de l'item que le joueur créait ou modifiait, sans
 * remonter les menus un par un. Elle est toujours l'avant-dernière case du bas, pour se trouver sans la chercher, et
 * n'apparaît que s'il y a un item à reprendre.
 */
final class ResumeButton {

    /** Sa place dans un menu de 54 cases. */
    static final int SLOT = 52;

    private ResumeButton() {
    }

    /** La case pour l'item en cours du joueur, ou null s'il n'y a rien à reprendre (ou plus le droit de modifier). */
    static ItemStack icon(ItemCustomizerPlugin plugin, Player player) {
        return player.hasPermission(Perms.STAFF) ? icon(plugin.drafts().inProgress(player)) : null;
    }

    /** La case pour cet item précis, ou null s'il n'y en a pas ou qu'il n'est plus là. */
    static ItemStack icon(EditTarget target) {
        ItemStack current = target == null ? null : target.current();
        if (current == null) return null;
        List<Component> lore = new ArrayList<>();
        if (target instanceof DraftItem draft) {
            lore.add(draft.libraryId() == null ? Msg.item("<gray>Nouvel objet, en brouillon.")
                    : Msg.item("<gray>« <white><id></white> » de la bibliothèque.", Msg.ph("id", draft.libraryId())));
            if (draft.isCustomized()) {
                lore.add(Msg.item("<gold>Changements pas encore enregistrés :"));
                lore.add(Msg.item("<gold>perdus à la déconnexion."));
            }
        } else {
            lore.add(Msg.item("<gray>Item de ton inventaire."));
        }
        lore.add(Component.empty());
        lore.add(Msg.item("<yellow>Clic : revenir à cet item"));
        Component name = Msg.item("<gold><bold>Item en cours :</bold> <white><n>", Msg.ph("n", current.effectiveName()));
        ItemStack it = MenuButton.mark(Icons.bare(current.asOne()));
        it.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
        });
        return Icons.glow(it, true);
    }

    /** Clic sur la case. L'item est recherché à nouveau : il a pu quitter l'inventaire depuis l'affichage. */
    static void open(ItemCustomizerPlugin plugin, Player player) {
        if (!player.hasPermission(Perms.STAFF)) return; // case vide pour lui
        EditTarget target = plugin.drafts().inProgress(player);
        if (target == null) {
            plugin.msg().send(player, "<red>Tu n'as plus d'item en cours.");
        } else {
            new HubMenu(plugin, target).open();
        }
    }

    /**
     * Premier clic sur un item qui remplacerait un brouillon modifié : prévient, et fait de ce brouillon l'item en
     * cours pour que la case y ramène bien (le joueur a pu ouvrir un autre item depuis).
     */
    static void warnReplace(ItemCustomizerPlugin plugin, DraftItem draft) {
        plugin.drafts().opened(draft);
        plugin.msg().send(draft.player(), "<yellow>Tu as un brouillon avec des changements non enregistrés : clique une "
                + "seconde fois pour le remplacer, <gray>ou reviens-y avec la case « Item en cours », en bas.");
    }
}
