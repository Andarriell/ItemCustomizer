package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.BrewEffect;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.Graded;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.edit.Values;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Effets de potion donnés à celui qui boit : niveau et durée fixes, ou tirés au hasard entre deux bornes. */
final class RecipeEffectsMenu extends RecipeLinesMenu {

    RecipeEffectsMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, Runnable back) {
        super(plugin, player, draft, "<dark_aqua><bold>Effets de la boisson", BrewRecipe.EFFECTS, BrewRecipe.MAX_EFFECTS, back);
    }

    @Override
    protected ItemStack addIcon(boolean full) {
        return Icons.of(Material.BREWING_STAND, "<white><bold>Ajouter un effet", "",
                full ? "<red>" + BrewRecipe.MAX_EFFECTS + " effets au maximum." : "<yellow>Clic : choisir l'effet");
    }

    @Override
    protected void add() {
        Pickers.effect(player, type -> adjustEffect(lines().size(),
                new Graded(null, new BrewEffect(type.getKey().value(), 0, 0, 30, 60).raw()), this::add), this::open);
    }

    @Override
    protected ItemStack icon(Graded line, List<Component> lore) {
        return BrewIcons.effectIcon(player, line.text(), lore);
    }

    @Override
    protected Component name(Graded line) {
        return BrewIcons.effect(line.text());
    }

    @Override
    protected void edit(int index, Graded line) {
        adjustEffect(index, line, this::open);
    }

    private void adjustEffect(int index, Graded line, Runnable onBack) {
        BrewEffect read = BrewEffect.read(line.text());
        BrewEffect e = read != null ? read : BrewEffect.reversed(line.text()); // à l'envers : proposé à l'endroit
        if (e == null) {
            plugin.msg().send(player, "<red>Cet effet ne se lit pas : <gray>supprime-le, puis ajoute-le à nouveau.");
            return;
        }
        List<ValueMenu.Field> fields = new ArrayList<>(List.of(
                level("Niveau au moins", e.minAmplifier()), level("Niveau au plus", e.maxAmplifier())));
        if (!BrewEffect.isInstant(e.type())) {
            fields.add(duration("Durée au moins", e.minSeconds()));
            fields.add(duration("Durée au plus", e.maxSeconds()));
        }
        adjust("<dark_aqua><bold>Réglage de l'effet", fields, v ->
                BrewIcons.effectIcon(player, effect(e.type(), v).raw(), List.of()), null, v -> {
            set(index, new Graded(line.grade(), effect(e.type(), v).raw()));
            return true;
        }, onBack);
    }

    private static ValueMenu.Field level(String label, int amplifier) {
        return ValueMenu.field(label, Material.GLOWSTONE_DUST, 1, Values.MAX_EFFECT_LEVEL, String::valueOf, 1, 10)
                .value(amplifier + 1);
    }

    private static ValueMenu.Field duration(String label, int seconds) {
        return ValueMenu.field(label, Material.CLOCK, 1, Values.MAX_EFFECT_SECONDS, Values::time, 1, 10, 60).value(seconds);
    }

    /** Bornes remises dans l'ordre : inversées, TheBrewingProject refuserait la recette. */
    private static BrewEffect effect(String type, long[] v) {
        int a = (int) v[0] - 1, b = (int) v[1] - 1;
        int from = v.length > 2 ? (int) v[2] : 0, to = v.length > 2 ? (int) v[3] : 0;
        return new BrewEffect(type, Math.min(a, b), Math.max(a, b), Math.min(from, to), Math.max(from, to));
    }

    @Override
    protected ItemStack infoIcon() {
        return Icons.of(Material.BOOK, "<gold><bold>Effets de potion",
                "<gray>Donnés en buvant. Si le minimum et le",
                "<gray>maximum diffèrent, le niveau et la",
                "<gray>durée sont tirés au hasard entre les deux.",
                "",
                "<gray>Un effet peut être réservé à une",
                "<gray>qualité : un poison pour les ratées,",
                "<gray>une récompense pour les excellentes.");
    }
}
