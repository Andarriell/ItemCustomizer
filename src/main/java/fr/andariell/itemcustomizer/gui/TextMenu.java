package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Nom et description (lore) en couleur de l'item édité (en main ou brouillon). Chaque changement est appliqué tout
 * de suite à l'item ; le menu n'en montre qu'une copie.
 */
final class TextMenu extends EditorMenu {

    private static final int NAME = 10, STYLE = 11, ADD = 12, CLEAR = 16, INFO = 49;
    /** Une feuille par ligne de description, sur 3 rangées (= {@link ItemText#MAX_LORE_LINES}). */
    private static final int LINES_START = 18, LINES_SHOWN = ItemText.MAX_LORE_LINES;
    static final String COLORS_HELP = "<gray>Couleurs : <white>\\<red>\\<bold>Texte</white>, "
            + "<white>\\<gradient:red:gold>Texte</white> ou <white>&c&lTexte";

    private boolean warnedLongLore;

    TextMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Nom et description");
    }

    @Override
    protected void draw(ItemStack item) {
        TextEditor texts = plugin.texts();
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = ItemText.lore(meta);
        Component name = ItemText.name(meta);
        int max = ItemText.MAX_LORE_LINES;
        BitSet tier = TextEditor.rarityLines(meta);
        int own = lore.size() - tier.cardinality();
        if (lore.size() > LINES_SHOWN && !warnedLongLore) {
            // Item venu d'un autre plugin avec une très longue description : le reste est gardé tel quel.
            warnedLongLore = true;
            plugin.msg().send(player, "<gray>Seules les " + LINES_SHOWN + " premières lignes sont modifiables ici ; "
                    + "les autres sont conservées.");
        }

        button(NAME, Icons.of(Material.NAME_TAG, Msg.item("<white><bold>Nom de l'item"), List.of(
                name == null ? Msg.item("<gray>Actuel : <dark_gray>(nom d'origine)")
                        : Msg.item("<gray>Actuel : <n>", Msg.ph("n", name)),
                Component.empty(),
                Msg.item("<yellow>Clic gauche <gray>: écrire le nom (chat)"),
                Msg.item("<yellow>Clic droit <gray>: reprendre le nom d'origine"))), click -> {
            if (click.isRightClick()) {
                texts.setName(target, null);
                refresh();
            } else if (click.isLeftClick()) {
                ask("<yellow>Écris le nom de l'item. <gray>Le texte seul suffit : couleur, dégradé et gras se règlent "
                        + "ensuite avec le bouton « Style du nom ». " + COLORS_HELP, TextEditor.editableName(item),
                        text -> texts.setName(target, text));
            }
        });

        button(STYLE, name == null
                ? Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Style du nom", "<gray>Donne d'abord un nom à l'item.")
                : Icons.of(Material.BRUSH, "<white><bold>Style du nom",
                "<gray>Couleur, dégradé, gras, italique...",
                "<gray>sans rien écrire.",
                "",
                "<yellow>Clic : ouvrir"), name == null ? null : c -> TextStyleMenu.item(plugin, target, -1).open());

        boolean full = lore.size() >= max;
        button(ADD, Icons.of(Material.FEATHER, "<white><bold>Ajouter une ligne",
                "<gray>Lignes : <white>" + lore.size() + "/" + max,
                "",
                full ? "<red>Description complète." : "<yellow>Clic gauche <gray>: écrire une ligne (chat)",
                full ? "" : "<yellow>Clic droit <gray>: ajouter une ligne vide"), click -> {
            if (click.isRightClick()) {
                texts.addLine(target, -1, "");
                refresh();
            } else if (click.isLeftClick()) {
                ask("<yellow>Écris la ligne à ajouter à la fin de la description. " + COLORS_HELP, null,
                        text -> texts.addLine(target, -1, text));
            }
        });

        if (own > 0) {
            button(CLEAR, Icons.of(Material.BUCKET, "<red><bold>Vider la description",
                    "<gray>Retire " + (own > 1 ? "les " + own + " lignes." : "la ligne."),
                    tier.isEmpty() ? "" : "<gray>La rareté reste (menu Rareté).",
                    "",
                    "<yellow>Maj + clic <gray>: confirmer"), click -> {
                if (click.isShiftClick()) {
                    texts.clearLore(target);
                    refresh();
                }
            });
        }

        for (int i = 0; i < LINES_SHOWN; i++) {
            if (i >= lore.size()) {
                button(LINES_START + i, null, null);
                continue;
            }
            int line = i;
            button(LINES_START + i, lineIcon(lore.get(i), i, tier.get(i)), click -> lineClick(item, line, click));
        }

        button(INFO, Icons.of(Material.BOOK, "<gold><bold>Nom et description",
                "<gray>Le texte s'écrit dans le chat ; la",
                "<gray>couleur et le gras se règlent ensuite",
                "<gray>avec « Style » (nom) ou Maj + clic",
                "<gray>droit (ligne), sans balises.",
                "<dark_gray>Les balises restent possibles :",
                COLORS_HELP,
                "<gray>Seules les couleurs et la mise en forme",
                "<gray>sont gardées (pas de clic ni de survol).",
                "",
                "<dark_gray>Appliqué tout de suite à l'item édité."), null);
    }

    private void lineClick(ItemStack item, int line, ClickType click) {
        TextEditor texts = plugin.texts();
        if (click.isShiftClick() && click.isRightClick()) {
            if (TextEditor.style(item, line) != null) TextStyleMenu.item(plugin, target, line).open();
        } else if (click.isShiftClick()) {
            texts.removeLine(target, line);
            refresh();
        } else if (click.isRightClick()) {
            ask("<yellow>Écris la ligne à insérer au-dessus de la ligne " + (line + 1) + ". " + COLORS_HELP, null,
                    text -> texts.addLine(target, line, text));
        } else if (click.isLeftClick()) {
            ask("<yellow>Écris le nouveau texte de la ligne " + (line + 1) + ". " + COLORS_HELP,
                    TextEditor.editableLine(item, line), text -> texts.setLine(target, line, text));
        }
    }

    /** {@code tier} : ligne ajoutée par la rareté, signalée pour ne pas être supprimée par mégarde. */
    private static ItemStack lineIcon(Component line, int i, boolean tier) {
        boolean blank = ItemText.isBlank(line);
        Component name = blank ? Msg.item("<dark_gray>(ligne vide)") : line;
        List<Component> lore = new ArrayList<>(List.of(
                Msg.item("<dark_gray>Ligne " + (i + 1) + (tier ? " <gold>— ajoutée par la rareté" : "")),
                Component.empty(),
                Msg.item("<yellow>Clic gauche <gray>: modifier le texte (chat)"),
                Msg.item("<yellow>Clic droit <gray>: insérer une ligne au-dessus")));
        if (!blank) lore.add(Msg.item("<yellow>Maj + clic droit <gray>: style (couleur, gras...)"));
        lore.add(Msg.item("<yellow>Maj + clic gauche <gray>: supprimer"));
        ItemStack it = Icons.of(Material.PAPER, name, lore);
        return Icons.numbered(it, i + 1); // le numéro de ligne se lit sur la pile
    }
}
