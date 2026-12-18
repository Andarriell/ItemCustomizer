package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/** Base des menus qui modifient l'item en cours d'édition (en main ou brouillon), dont l'aperçu est en haut. */
abstract class EditorMenu extends ButtonMenu {

    protected final EditTarget target;

    protected EditorMenu(ItemCustomizerPlugin plugin, EditTarget target, String title) {
        super(plugin, target.player(), title);
        this.target = target;
    }

    /** Place les boutons du menu avec {@link #button}. {@code item} est l'item édité : ne pas le modifier. */
    protected abstract void draw(ItemStack item);

    /** Menu ouvert par « Retour » (null : pas de bouton). Par défaut, le menu principal. */
    protected EditorMenu parent() {
        return new HubMenu(plugin, target);
    }

    @Override
    protected final void draw() {
        plugin.drafts().opened(target);
        draw(target.current());
    }

    @Override
    protected final boolean available() {
        return target.current() != null;
    }

    @Override
    protected final void explainGone() {
        plugin.editor().itemChanged(player);
    }

    @Override
    protected final ItemStack preview() {
        return target.current().asOne();
    }

    @Override
    protected Runnable onBack() {
        EditorMenu parent = parent();
        return parent == null ? null : parent::open;
    }

    /** Modifie l'item édité (permission du menu revérifiée, erreurs du serveur expliquées) puis redessine. */
    protected final void edit(Predicate<ItemStack> change) {
        plugin.editor().apply(target, change);
        refresh();
    }

    /** Comme {@link #adjust}, pour une modification directe de l'item (comme {@link #edit}). */
    protected final void adjustItem(String title, List<ValueMenu.Field> fields,
                                    Function<long[], Predicate<ItemStack>> change) {
        adjust(title, fields, v -> plugin.editor().apply(target, change.apply(v)));
    }

    /**
     * Réglage d'un effet de potion déjà choisi : durée (ou infinie), niveau et, si {@code withChance}, chance en %.
     * {@code apply} l'applique et renvoie true si c'est accepté.
     */
    protected final void adjustEffect(PotionEffectType type, boolean withChance, Predicate<Values.EffectSpec> apply) {
        List<ValueMenu.Field> fields = new ArrayList<>(List.of(
                ValueMenu.field("Durée", Material.CLOCK, 1, Values.MAX_EFFECT_SECONDS * 20L, Values::ticks, 20, 200, 1200)
                        .special(-1, "Infini", Material.ENDER_EYE, 600).value(600),
                ValueMenu.field("Niveau", Material.GLOWSTONE_DUST, 1, Values.MAX_EFFECT_LEVEL, String::valueOf, 1, 10)
                        .value(1)));
        if (withChance) fields.add(ValueMenu.field("Chance", Material.RABBIT_FOOT, 1, 100, v -> v + " %", 1, 10).value(100));
        adjust("<dark_aqua><bold>Réglage de l'effet", fields,
                v -> Icons.effect(player, type, Pickers.effectName(type), List.of(
                        Msg.item("<gray>Niveau <white>" + v[1] + "<gray>, " + (v[0] < 0 ? "infini" : Values.ticks(v[0]))
                                + (withChance ? ", " + v[2] + " % de chance" : "")))),
                null, v -> apply.test(new Values.EffectSpec((int) v[0], (int) v[1] - 1, withChance ? v[2] / 100f : 1f)));
    }
}
