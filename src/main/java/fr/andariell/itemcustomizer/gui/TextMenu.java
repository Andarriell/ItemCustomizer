package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Rarities;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.NumberedText;
import fr.andariell.itemcustomizer.text.TextWidth;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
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

    private static final int NAME = 10, STYLE = 11, ADD = 12, WHOLE = 13, CLEAR = 16, INFO = 49;
    /** Une feuille par ligne de description, sur 3 rangées (= {@link ItemText#MAX_LORE_LINES}). */
    private static final int LINES_START = 18, LINES_SHOWN = ItemText.MAX_LORE_LINES;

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
                Msg.item("<yellow>Clic gauche <gray>: écrire le nom"),
                Msg.item("<yellow>Clic droit <gray>: reprendre le nom d'origine"))), click -> {
            if (click.isRightClick()) {
                texts.setName(target, null);
                refresh();
            } else if (click.isLeftClick()) {
                writeName();
            }
        });

        button(STYLE, name == null
                ? Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Style du nom", "<gray>Donne d'abord un nom à l'item.")
                : Icons.of(Material.BRUSH, "<white><bold>Style du nom",
                "<gray>Couleur, dégradé, gras, italique...",
                "<gray>sans rien écrire.",
                "",
                "<yellow>Clic : ouvrir"), name == null ? null : c -> TextStyleMenu.name(plugin, target, this::open).open());

        boolean full = lore.size() >= max;
        button(ADD, Icons.of(Material.FEATHER, "<white><bold>Ajouter une ligne",
                "<gray>Lignes : <white>" + lore.size() + "/" + max,
                "",
                full ? "<red>Description complète." : "<yellow>Clic gauche <gray>: écrire une ligne",
                full ? "" : "<yellow>Clic droit <gray>: ajouter une ligne vide"), click -> {
            if (click.isRightClick()) {
                texts.addLine(target, -1, "");
                refresh();
            } else if (click.isLeftClick()) {
                ask(newLine("Nouvelle ligne, à la fin"), text -> texts.addLine(target, -1, text));
            }
        });

        button(WHOLE, Icons.of(Material.WRITABLE_BOOK, "<white><bold>Tout écrire",
                "<gray>Toute la description dans une seule",
                "<gray>fenêtre, une ligne par ligne, avec les",
                "<gray>numéros. Chaque ligne garde ses effets.",
                tier.isEmpty() ? "" : "<gray>Celles de la rareté ne bougent pas.",
                "",
                "<yellow>Clic : ouvrir"), click -> writeLore());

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
                "<gray>Le texte s'écrit dans une fenêtre, une",
                "<gray>ligne à la fois ou toutes ensemble",
                "<gray>(« Tout écrire »). Couleur, dégradé et",
                "<gray>gras se règlent sans balises : « Style »",
                "<gray>pour le nom, clic droit pour une ligne.",
                "<dark_gray>Les balises restent possibles :",
                Question.COLORS,
                "<gray>Seules les couleurs et la mise en forme",
                "<gray>sont gardées (pas de clic ni de survol).",
                "",
                "<dark_gray>Appliqué tout de suite à l'item édité."), null);
    }

    private static Question newLine(String title) {
        return Question.colored(title, "Texte de la ligne", null, NamedTextColor.DARK_PURPLE);
    }

    private void lineClick(ItemStack item, int line, ClickType click) {
        TextEditor texts = plugin.texts();
        if (click.isShiftClick() && click.isRightClick()) {
            ask(newLine("Nouvelle ligne, au-dessus de la ligne " + (line + 1)), text -> texts.addLine(target, line, text));
        } else if (click.isShiftClick()) {
            texts.removeLine(target, line);
            refresh();
        } else if (click.isRightClick()) {
            if (TextEditor.style(item, line) != null) TextStyleMenu.item(plugin, target, line, l -> open()).open();
        } else if (click.isLeftClick()) {
            writeLine(line);
        }
    }

    // ------------------------------------------------------------------ les fenêtres

    private static final String KEEPS = "<yellow>Le texte garde ses effets ; le bouton « Effets » les change.";

    private void writeName() {
        ItemStack item = target.current().clone(); // tel que la fenêtre le montre, même s'il change entre-temps
        TextColor color = TextStyleMenu.nameColor(item);
        ask(Question.rendered("Nom de l'item", "Nom", TextEditor.shownName(item),
                        typed -> TextEditor.previewName(item, typed).colorIfAbsent(color), KEEPS),
                text -> plugin.texts().writeName(target, text), this::open,
                List.of(new AskDialog.Go("Effets", () -> TextStyleMenu.name(plugin, target, this::writeName).open())));
    }

    private void writeLine(int line) {
        ItemStack item = target.current().clone();
        Rarities.Layout body = TextEditor.body(item);
        if (line < 0 || line >= ItemText.lore(item.getItemMeta()).size()) {
            open();
            return;
        }
        List<AskDialog.Go> more = new ArrayList<>();
        for (int other : new int[]{line - 1, line + 1}) {
            if (other < body.start() || other >= body.end()) continue; // la rareté a son propre menu
            more.add(new AskDialog.Go(other < line ? "« Ligne précédente" : "Ligne suivante »", () -> writeLine(other)));
        }
        more.add(new AskDialog.Go("Effets", () -> TextStyleMenu.item(plugin, target, line,
                l -> writeLine(l == TextStyleMenu.ALL ? line : l)).open()));
        ask(Question.rendered("Ligne " + (line + 1) + " de la description", "Texte de la ligne", TextEditor.shownLine(item, line),
                        typed -> TextEditor.previewLine(item, line, typed).colorIfAbsent(NamedTextColor.DARK_PURPLE), KEEPS),
                text -> plugin.texts().writeLine(target, line, text), this::open, more);
    }

    private void writeLore() {
        ItemStack item = target.current().clone();
        Rarities.Layout body = TextEditor.body(item);
        int tier = ItemText.lore(item.getItemMeta()).size() - (body.end() - body.start());
        ask(Question.block("Description", "Texte", TextEditor.shownLore(item),
                        Math.max(ItemText.MAX_LORE_LINES - tier, body.end() - body.start()),
                        typed -> numbered(TextEditor.previewLore(item, typed)),
                        "<yellow>Une ligne par ligne. Chaque ligne garde ses effets ; une ligne ajoutée n'a pas besoin de numéro."),
                text -> plugin.texts().writeLore(target, text), this::open,
                List.of(new AskDialog.Go("Effets", this::styleLore)));
    }

    /** Effets de la description, en commençant par la première ligne. « Retour » revient à « Tout écrire ». */
    private void styleLore() {
        List<Integer> own = TextEditor.ownLines(target.current());
        TextStyleMenu.item(plugin, target, own.isEmpty() ? TextStyleMenu.ALL : own.getFirst(), l -> writeLore()).open();
    }

    /**
     * La description, numérotée et alignée à gauche. Le client centre chaque ligne d'une fenêtre : on les complète avec des
     * espaces jusqu'à la même largeur.
     */
    private static Component numbered(List<Component> lore) {
        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < lore.size(); i++) {
            lines.add(Component.text(NumberedText.number(i + 1), NamedTextColor.DARK_GRAY)
                    .append(lore.get(i).colorIfAbsent(NamedTextColor.DARK_PURPLE)));
        }
        int space = TextWidth.of(" ", false);
        int widest = Math.min(lines.stream().mapToInt(TextWidth::of).max().orElse(0), TextDialog.WIDE - 2 * space);
        return Component.join(JoinConfiguration.newlines(), lines.stream().map(line -> line.append(
                Component.text(" ".repeat(Math.max(0, widest - TextWidth.of(line)) / space)))).toList());
    }

    /** {@code tier} : ligne ajoutée par la rareté, signalée pour ne pas être supprimée par mégarde. */
    private static ItemStack lineIcon(Component line, int i, boolean tier) {
        boolean blank = ItemText.isBlank(line);
        Component name = blank ? Msg.item("<dark_gray>(ligne vide)") : line;
        List<Component> lore = new ArrayList<>(List.of(
                Msg.item("<dark_gray>Ligne " + (i + 1) + (tier ? " <gold>— ajoutée par la rareté" : "")),
                Component.empty(),
                Msg.item("<yellow>Clic gauche <gray>: modifier le texte")));
        if (!blank) lore.add(Msg.item("<yellow>Clic droit <gray>: effets (couleur, gras...)"));
        lore.add(Msg.item("<yellow>Maj + clic droit <gray>: insérer une ligne au-dessus"));
        lore.add(Msg.item("<yellow>Maj + clic gauche <gray>: supprimer"));
        ItemStack it = Icons.of(Material.PAPER, name, lore);
        return Icons.numbered(it, i + 1); // le numéro de ligne se lit sur la pile
    }
}
