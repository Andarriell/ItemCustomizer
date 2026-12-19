package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.Graded;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Description de la boisson, ligne par ligne. */
final class RecipeLoreMenu extends RecipeLinesMenu {

    RecipeLoreMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, Runnable back) {
        super(plugin, player, draft, "<dark_aqua><bold>Description de la boisson", BrewRecipe.LORE,
                ItemText.MAX_LORE_LINES, back);
    }

    @Override
    protected ItemStack addIcon(boolean full) {
        return Icons.of(Material.FEATHER, "<white><bold>Ajouter une ligne", "",
                full ? "<red>Description complète." : "<yellow>Clic : écrire la ligne");
    }

    @Override
    protected void add() {
        ask(Question.colored("Nouvelle ligne", "Texte de la ligne", null, NamedTextColor.DARK_PURPLE), raw -> {
            String text = text(raw);
            if (text != null) set(lines().size(), new Graded(null, text));
            return text != null;
        });
    }

    @Override
    protected ItemStack icon(Graded line, List<Component> lore) {
        return Icons.of(Material.PAPER, name(line), lore);
    }

    @Override
    protected Component name(Graded line) {
        Component text = ItemText.parse(line.text());
        return ItemText.isBlank(text) ? Msg.item("<dark_gray>(ligne vide)") : text;
    }

    @Override
    protected void edit(int index, Graded line) {
        ask(Question.colored("Ligne " + (index + 1), "Texte de la ligne", line.text(), NamedTextColor.DARK_PURPLE), raw -> {
            String text = text(raw);
            if (text != null) set(index, new Graded(line.grade(), text));
            return text != null;
        });
    }

    @Override
    protected String extraHint() {
        return "style (couleur, gras...)";
    }

    @Override
    protected void extra(int index, Graded line) {
        style("Style de la ligne " + (index + 1), false, () -> {
            List<Graded> all = lines();
            return index < all.size() ? all.get(index).text() : null;
        }, text -> set(index, new Graded(line.grade(), text)));
    }

    @Override
    protected ItemStack infoIcon() {
        return Icons.of(Material.BOOK, "<gold><bold>Description",
                "<gray>Une ligne peut n'apparaître que sur",
                "<gray>les boissons ratées, bonnes ou",
                "<gray>excellentes (clic droit).");
    }
}
