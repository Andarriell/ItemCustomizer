package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.Graded;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Base des listes d'une recette (description, effets) : chaque ligne vaut pour toutes les boissons ou pour une seule
 * qualité.
 */
abstract class RecipeLinesMenu extends RecipeEditMenu {

    private static final int ADD = 13, FIRST = 18, SHOWN = 27, INFO = 49;

    private final String path;
    private final int max;

    /** {@code path} : champ de la recette ; {@code max} : nombre de lignes au plus. */
    RecipeLinesMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, String title, String path, int max,
                    Runnable back) {
        super(plugin, player, draft, title, back);
        this.path = path;
        this.max = Math.min(max, SHOWN);
    }

    protected abstract ItemStack addIcon(boolean full);

    protected abstract void add();

    protected abstract Material icon();

    protected abstract Component name(Graded line);

    protected abstract void edit(int index, Graded line);

    /** Ce que fait Maj + clic droit sur une ligne, ou null si rien. */
    protected String extraHint() {
        return null;
    }

    protected void extra(int index, Graded line) {
    }

    protected abstract ItemStack infoIcon();

    protected final List<Graded> lines() {
        return recipe.lines(path);
    }

    /** Remplace la ligne ; {@code line} null la retire, {@code index} = taille de la liste ajoute à la fin. */
    protected final void set(int index, Graded line) {
        List<Graded> all = lines();
        if (index < 0 || index > all.size()) return;
        if (index < all.size()) {
            if (line == null) all.remove(index);
            else all.set(index, line);
        } else if (line != null && all.size() < max) {
            all.add(line);
        }
        recipe.lines(path, all);
    }

    @Override
    protected final void draw() {
        List<Graded> all = lines();
        boolean full = all.size() >= max;
        button(ADD, addIcon(full), full ? null : c -> add());
        for (int i = 0; i < SHOWN; i++) {
            if (i >= all.size()) {
                button(FIRST + i, null, null);
                continue;
            }
            int index = i;
            Graded line = all.get(i);
            List<Component> lore = new ArrayList<>(List.of(
                    Msg.item("<gray>Pour : " + Grade.show(line.grade())),
                    Component.empty(),
                    Msg.item("<yellow>Clic gauche <gray>: modifier"),
                    Msg.item("<yellow>Clic droit <gray>: autre qualité")));
            if (extraHint() != null) lore.add(Msg.item("<yellow>Maj + clic droit <gray>: " + extraHint()));
            lore.add(Msg.item("<yellow>Maj + clic gauche <gray>: supprimer"));
            button(FIRST + i, Icons.numbered(Icons.of(icon(), name(line), lore), i + 1), c -> click(index, line, c));
        }
        button(INFO, infoIcon(), null);
    }

    private void click(int index, Graded line, ClickType click) {
        if (click.isShiftClick() && click.isRightClick()) {
            if (extraHint() != null) extra(index, line);
        } else if (click.isShiftClick()) {
            set(index, null);
            refresh();
        } else if (click.isRightClick()) {
            Grade next = switch (line.grade()) {
                case null -> Grade.BAD;
                case BAD -> Grade.GOOD;
                case GOOD -> Grade.EXCELLENT;
                case EXCELLENT -> null;
            };
            set(index, new Graded(next, line.text()));
            refresh();
        } else if (click.isLeftClick()) {
            edit(index, line);
        }
    }
}
